import { upgradeWebSocket } from "@hono/bun";
import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { z } from "zod";
import { timingSafeEqual } from "node:crypto";
import { Bank } from "./bank";
import { Coach } from "./coach";
import type { Config } from "./config";
import { Dietitian } from "./diet";
import { food } from "./food";
import { LINES, PICKS } from "./lines";
import { CHAT_MODEL, MAX_REPLY_TOKENS } from "./mistral";
import { Push } from "./push";
import { Quota } from "./quota";
import { Sessions } from "./session";
import { speak } from "./speech";
import { Store } from "./store";
import { sprites, training } from "./training";
import { VOICE_NAMES } from "./voices";

const LISTEN_MODEL = "voxtral-mini-transcribe-realtime-3-1";

const MAX_LISTEN_SECONDS = 180;
/** 16 kHz, 16 bits, one channel. */
const AUDIO_BYTES_PER_SECOND = 32_000;

const Phone = z.object({ token: z.string().min(1).max(4096) });
const Notice = z.object({ title: z.string().min(1).max(100), body: z.string().min(1).max(500) });

function same(given: string, secret: string) {
  const [a, b] = [Buffer.from(given), Buffer.from(secret)];
  return a.length === b.length && timingSafeEqual(a, b);
}

const Login = z.union([z.object({ googleIdToken: z.string() }), z.object({ dev: z.literal(true) })]);

// Unknown fields are dropped, so the phone cannot pick another model or turn on paid extras.
const Call = z.object({ id: z.string(), type: z.literal("function"), function: z.object({ name: z.string(), arguments: z.string() }) });
const Chat = z
  .object({
    messages: z
      .array(
        z.object({
          role: z.enum(["system", "user", "assistant", "tool"]),
          content: z.string(),
          tool_calls: z.array(Call).optional(),
          tool_call_id: z.string().optional(),
          name: z.string().optional(),
        }),
      )
      .min(1),
    // Only functions: Mistral's own tools, like web search, cost extra.
    tools: z.array(z.object({ type: z.literal("function"), function: z.record(z.string(), z.unknown()) })).optional(),
    tool_choice: z.enum(["auto", "any", "none"]).optional(),
    parallel_tool_calls: z.boolean().optional(),
    // Names what requests have in common, and it stays with Mistral, so nothing about a person fits in it.
    prompt_cache_key: z.enum(["gymmr-notes", "gymmr-speech"]).optional().catch(undefined),
    // What the app used before tools. Phones that have not updated still send it.
    response_format: z.record(z.string(), z.unknown()).optional(),
  })
  .refine((chat) => chat.tools || chat.response_format);
const Speech = z.object({ input: z.string().min(1).max(4_000), voice: z.enum(VOICE_NAMES) });

/**
 * Stands between the app and the AI: Mistral thinks and listens, Fish Audio speaks. Nothing anybody says is
 * stored or logged here, since what goes through may be about somebody's health. The bank only has our own lines.
 *
 * What is kept is under `/v1/training` and `/v1/food`: what the plans and the diet are made of, for each account.
 */
export function createApp(
  config: Config,
  sessions = new Sessions(config),
  store = new Store(config.DATA_FILE),
  now = () => new Date(),
  bank = new Bank(config, LINES),
) {
  const turns = new Quota(config.DAILY_TURNS);
  const speech = new Quota(config.DAILY_SPEECH_CHARS);
  const listening = new Quota(config.DAILY_LISTEN_SECONDS);
  const push = new Push(config);
  const coach = new Coach(config, store, (person, title, body) => push.send(title, body, person), now);

  const dietitian = new Dietitian(config, store, (person, title, body) => push.send(title, body, person), now);

  const app = new Hono<{ Variables: { person: string } }>();

  app.use(async (c, next) => {
    const start = performance.now();
    await next();
    console.log(`${c.req.method} ${c.req.path} ${c.res.status} ${Math.round(performance.now() - start)}ms`);
  });
  app.use(bodyLimit({ maxSize: 8 * 1024 * 1024 }));

  app.get("/health", (c) => c.json({ ok: true }));

  app.post("/v1/session", async (c) => {
    const login = Login.safeParse(await c.req.json().catch(() => null));
    if (!login.success) return c.json({ error: "bad_request" }, 400);
    const token = "dev" in login.data
      ? await sessions.dev()
      : await sessions.fromGoogle(login.data.googleIdToken);
    return token ? c.json({ token }) : c.json({ error: "unauthorized" }, 401);
  });

  // Outside /v1: whoever sends has the secret, not a session.
  app.post("/push/send", async (c) => {
    const given = c.req.header("authorization")?.match(/^Bearer (.+)$/)?.[1];
    if (!config.PUSH_SECRET || !given || !same(given, config.PUSH_SECRET)) return c.json({ error: "unauthorized" }, 401);
    if (!push.on) return c.json({ error: "push_off" }, 503);
    const notice = Notice.safeParse(await c.req.json().catch(() => null));
    if (!notice.success) return c.json({ error: "bad_request" }, 400);
    return c.json(await push.send(notice.data.title, notice.data.body));
  });

  app.use("/v1/*", async (c, next) => {
    const token = c.req.header("authorization")?.match(/^Bearer (.+)$/)?.[1];
    const person = token && (await sessions.person(token));
    if (!person) return c.json({ error: "unauthorized" }, 401);
    c.set("person", person);
    await next();
  });

  app.post("/v1/push/token", async (c) => {
    if (!push.on) return c.json({ error: "push_off" }, 503);
    const phone = Phone.safeParse(await c.req.json().catch(() => null));
    if (!phone.success) return c.json({ error: "bad_request" }, 400);
    push.register(phone.data.token, c.var.person);
    return c.json({ ok: true });
  });

  app.route("/v1/training", training(store, coach, new Quota(config.DAILY_PLANS), {
    changed: (person, athlete) => dietitian.learned(person, athlete),
    forget: (person) => {
      dietitian.forget(person);
      push.forget(person);
    },
  }));
  app.route("/v1/food", food(store, dietitian, new Quota(config.DAILY_MEALS), new Quota(config.DAILY_DIETS)));
  app.route("/v1/exercises", sprites(config.SPRITES));

  /** Sends a request on and streams the answer back as it comes. */
  async function forward(path: string, body: object, signal: AbortSignal): Promise<Response> {
    const answer = await fetch(config.MISTRAL_URL + path, {
      method: "POST",
      headers: { authorization: `Bearer ${config.MISTRAL_API_KEY}`, "content-type": "application/json" },
      body: JSON.stringify(body),
      signal,
    });
    if (!answer.ok) {
      // Mistral's message may quote the request, so only the status is logged.
      console.error(`mistral ${path} ${answer.status}`);
      await answer.body?.cancel();
      return Response.json({ error: "upstream" }, { status: answer.status === 429 ? 429 : 502 });
    }
    return new Response(answer.body, { headers: { "content-type": "text/event-stream", "cache-control": "no-store" } });
  }

  app.post("/v1/chat/completions", async (c) => {
    const chat = Chat.safeParse(await c.req.json().catch(() => null));
    if (!chat.success) return c.json({ error: "bad_request" }, 400);
    if (!turns.take(c.var.person, 1)) return c.json({ error: "quota" }, 429);
    return forward(
      "/v1/chat/completions",
      { ...chat.data, model: CHAT_MODEL, reasoning_effort: "low", max_tokens: MAX_REPLY_TOKENS, stream: true },
      c.req.raw.signal,
    );
  });

  /** What the app can pick from without knowing the words, by moment. */
  app.get("/v1/audio/lines", (c) => c.json(PICKS));

  /** One of our own lines comes as MP3 and is kept. Anything else is PCM as it is made. The content type says which. */
  app.post("/v1/audio/speech", async (c) => {
    const say = Speech.safeParse(await c.req.json().catch(() => null));
    if (!say.success) return c.json({ error: "bad_request" }, 400);
    const { input: text, voice } = say.data;
    const recording = bank.find(text, voice);
    if (recording) return new Response(Bun.file(recording), { headers: { "content-type": "audio/mpeg" } });

    if (!config.OPENROUTER_API_KEY) return c.json({ error: "speech_off" }, 503);
    if (!speech.take(c.var.person, text.length)) return c.json({ error: "quota" }, 429);
    const refuse = (status: number) => {
      console.error(`openrouter speech ${status}`);
      return c.json({ error: "upstream" }, status === 429 ? 429 : 502);
    };
    if (bank.knows(text)) {
      const made = await bank.record(text, voice);
      return typeof made === "number" ? refuse(made) : new Response(made, { headers: { "content-type": "audio/mpeg" } });
    }
    const answer = await speak(config, { text, voice, format: "pcm" }, c.req.raw.signal);
    if (!answer.ok) {
      await answer.body?.cancel();
      return refuse(answer.status);
    }
    // It carries the sample rate: audio/pcm;rate=44100;channels=1
    const type = answer.headers.get("content-type") ?? "application/octet-stream";
    return new Response(answer.body, { headers: { "content-type": type, "cache-control": "no-store" } });
  });

  app.get(
    "/v1/audio/transcriptions/realtime",
    upgradeWebSocket((c) => {
      const person = c.get("person") as string;
      const url = `${config.MISTRAL_URL.replace(/^http/, "ws")}/v1/audio/transcriptions/realtime?model=${LISTEN_MODEL}`;
      const waiting: string[] = [];
      let mistral: WebSocket | undefined;
      let heard = 0;
      return {
        onOpen(_, phone) {
          if (!listening.take(person, 0)) return phone.close(1013, "quota");
          mistral = new WebSocket(url, { headers: { authorization: `Bearer ${config.MISTRAL_API_KEY}` } } as never);
          mistral.onopen = () => waiting.splice(0).forEach((message) => mistral?.send(message));
          mistral.onmessage = (event) => phone.send(String(event.data));
          mistral.onclose = () => phone.close(1000);
          mistral.onerror = () => phone.close(1011, "upstream");
        },
        onMessage(event, phone) {
          const message = String(event.data);
          if (message.startsWith('{"type":"input_audio.append"')) {
            const seconds = (message.length * 0.75) / AUDIO_BYTES_PER_SECOND;
            heard += seconds;
            if (heard > MAX_LISTEN_SECONDS || !listening.take(person, seconds)) return phone.close(1013, "quota");
          }
          if (mistral?.readyState === WebSocket.OPEN) mistral.send(message);
          else waiting.push(message);
        },
        onClose: () => mistral?.close(),
      };
    }),
  );

  app.onError((error, c) => {
    console.error(`${c.req.path} ${error.name}`);
    return c.json({ error: "upstream" }, 502);
  });

  return Object.assign(app, { coach });
}

import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { streamSSE } from "hono/streaming";
import { z } from "zod";
import { timingSafeEqual } from "node:crypto";
import { Ai, AiError, forPhone, nameOf, refusal, troubleOf } from "./ai";
import { Bank } from "./bank";
import { Coach } from "./coach";
import type { Config } from "./config";
import { Dietitian } from "./diet";
import { food } from "./food";
import { LINES, PICKS } from "./lines";
import { Push } from "./push";
import { Quota } from "./quota";
import { Sessions } from "./session";
import { secondsOf, speak, transcribe } from "./speech";
import { Store } from "./store";
import { sprites, training } from "./training";
import { VOICE_NAMES } from "./voices";

/** OpenRouter takes up to 25 MB, and the recording grows by a third on the way there. */
const MAX_LISTEN_SECONDS = 570;
/** Longer than any answer should take, with somebody waiting for it. Now and then the AI writes and never stops. */
const PATIENCE_MS = 90_000;
/** Under a minute, which is when phones and proxies give up on a silent connection. */
const HEARTBEAT_MS = 15_000;

/** The longest the coach may think with somebody waiting between two sets. */
const THINK_MS = 12_000;

const Phone = z.object({ token: z.string().min(1).max(4096) });
const Notice = z.object({ title: z.string().min(1).max(100), body: z.string().min(1).max(500) });

function same(given: string, secret: string) {
  const [a, b] = [Buffer.from(given), Buffer.from(secret)];
  return a.length === b.length && timingSafeEqual(a, b);
}

const Login = z.union([z.object({ googleIdToken: z.string() }), z.object({ dev: z.literal(true) })]);

// Unknown fields are dropped, so the phone cannot pick another model or turn on paid extras.
const Call = z.object({ id: z.string(), type: z.literal("function"), function: z.object({ name: z.string(), arguments: z.string() }) });
const Chat = z.object({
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
  // Only functions: OpenRouter's own tools, like web search, cost extra.
  tools: z
    .array(z.object({ type: z.literal("function"), function: z.object({ name: z.string(), description: z.string().optional(), parameters: z.record(z.string(), z.unknown()).optional() }) }))
    .default([]),
  // Phones that have not updated still say it the way Mistral did.
  tool_choice: z.enum(["auto", "any", "required", "none"]).default("auto").transform((choice) => (choice === "any" ? "required" : choice)),
  parallel_tool_calls: z.boolean().default(false),
  // Whether it is worth thinking first. Free to turn on, and it only costs time.
  think: z.boolean().default(false),
}).refine((chat) => chat.tools.length || chat.tool_choice === "none");
const Speech = z.object({ input: z.string().min(1).max(40_000), voice: z.enum(VOICE_NAMES) });

/**
 * Stands between the app and the AI: Agnes thinks, and OpenRouter takes the rest to whoever listens and speaks. Nothing
 * anybody says is stored or logged here, since what goes through may be about somebody's health. The bank only has our own lines.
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
  const ai = new Ai(config, () => now().getTime());
  const turns = new Quota(config.DAILY_TURNS);
  const speech = new Quota(config.DAILY_SPEECH_CHARS);
  const listening = new Quota(config.DAILY_LISTEN_SECONDS);
  const push = new Push(config);
  const coach = new Coach(ai, store, (person, title, body) => push.send(title, body, person), now);

  const dietitian = new Dietitian(ai, store, (person, title, body) => push.send(title, body, person), now);

  const app = new Hono<{ Variables: { person: string } }>();

  app.use(async (c, next) => {
    const start = performance.now();
    await next();
    console.log(`${c.req.method} ${c.req.path} ${c.res.status} ${Math.round(performance.now() - start)}ms`);
  });
  app.use(bodyLimit({ maxSize: 100 * 1024 * 1024 }));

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

  /** Tells the phone which kind of trouble it was. OpenRouter's message may quote the request, so it stays here. */
  function refuse(what: string, error: unknown) {
    console.error(`${what} ${nameOf(error)}`);
    const trouble = troubleOf(error);
    return Response.json({ error: trouble }, { status: trouble === "upstream" ? 502 : 429 });
  }

  app.post("/v1/chat/completions", async (c) => {
    const chat = Chat.safeParse(await c.req.json().catch(() => null));
    if (!chat.success) return c.json({ error: "bad_request" }, 400);
    if (!turns.take(c.var.person, 1)) return c.json({ error: "quota" }, 429);
    const { messages, tools, tool_choice: choice, parallel_tool_calls: parallel, think } = chat.data;
    const signal = AbortSignal.any([c.req.raw.signal, AbortSignal.timeout(PATIENCE_MS)]);
    let answer: Awaited<ReturnType<typeof forPhone>>;
    try {
      // Asked to, it thinks before it touches a workout or says something. Notes come out worse and slower with it.
      answer = await forPhone(ai, messages, tools.map((tool) => tool.function), { effort: think ? "medium" : choice === "none" ? "none" : "low", choice, parallel, signal, patience: think ? THINK_MS : undefined });
    } catch (error) {
      return refuse("chat", error);
    }
    return streamSSE(c, async (stream) => {
      const beat = setInterval(() => void stream.write(": still here\n\n"), HEARTBEAT_MS);
      const send = (data: object) => stream.writeSSE({ data: JSON.stringify(data) });
      // One after the other, or the end could get there before the words.
      let sent: Promise<unknown> = Promise.resolve();
      try {
        const calls = await answer((content) => (sent = sent.then(() => send({ choices: [{ delta: { content } }] }))));
        await sent;
        if (calls.length) {
          await send({ choices: [{ delta: { tool_calls: calls.map((call, index) => ({ index, id: call.id, type: "function", function: { name: call.name, arguments: call.arguments } })) } }] });
        }
        await stream.writeSSE({ data: "[DONE]" });
      } catch (error) {
        if (!c.req.raw.signal.aborted) console.error(`chat ${nameOf(error)}`);
        await sent.catch(() => {});
        await send({ error: troubleOf(error) });
      } finally {
        clearInterval(beat);
      }
    });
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

    if (!speech.take(c.var.person, text.length)) return c.json({ error: "quota" }, 429);
    if (bank.knows(text)) {
      const made = await bank.record(text, voice);
      return made instanceof AiError ? refuse("speech", made) : new Response(made, { headers: { "content-type": "audio/mpeg" } });
    }
    const answer = await speak(config, { text, voice, format: "pcm" }, c.req.raw.signal);
    if (!answer.ok) {
      await answer.body?.cancel();
      return refuse("speech", refusal(answer.status, answer.headers));
    }
    // It carries the sample rate: audio/pcm;rate=44100;channels=1
    const type = answer.headers.get("content-type") ?? "application/octet-stream";
    return new Response(answer.body, { headers: { "content-type": type, "cache-control": "no-store" } });
  });

  /** Writes down a recording, which comes as a WAV once the person is done talking. */
  app.post("/v1/audio/transcriptions", async (c) => {
    const wav = Buffer.from(await c.req.arrayBuffer());
    const seconds = secondsOf(wav);
    if (seconds === null || seconds > MAX_LISTEN_SECONDS) return c.json({ error: "bad_request" }, 400);
    if (!listening.take(c.var.person, seconds)) return c.json({ error: "quota" }, 429);
    try {
      return c.json({ text: await transcribe(config, wav, AbortSignal.any([c.req.raw.signal, AbortSignal.timeout(PATIENCE_MS)])) });
    } catch (error) {
      return refuse("listening", error);
    }
  });

  app.onError((error, c) => {
    console.error(`${c.req.path} ${error.name}`);
    return c.json({ error: "upstream" }, 502);
  });

  return Object.assign(app, { coach });
}

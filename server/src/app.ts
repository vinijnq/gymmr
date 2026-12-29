import { type Context, Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { streamSSE } from "hono/streaming";
import { z } from "zod";
import { timingSafeEqual } from "node:crypto";
import { Access, type State, type Who } from "./accounts";
import { Ai, AiError, forPhone, nameOf, troubleOf } from "./ai";
import { Bank } from "./bank";
import { Coach } from "./coach";
import type { Config } from "./config";
import { Dietitian } from "./diet";
import { feed } from "./feed";
import { food } from "./food";
import { LINES, PICKS } from "./lines";
import { Mouth } from "./live";
import { panel } from "./panel";
import { Push } from "./push";
import { Quota } from "./quota";
import { ranking, rerank } from "./rank";
import { Sessions } from "./session";
import { secondsOf, transcribe } from "./speech";
import { Store } from "./store";
import { sprites, training } from "./training";
import { website } from "./website";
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

const Login = z.object({ googleIdToken: z.string() });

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
const MOST_SPEECH = 40_000;
const Speech = z.object({ input: z.string().min(1).max(MOST_SPEECH), voice: z.enum(VOICE_NAMES) });
/** What the phone sends while an answer is being written: whose voice, each piece, and the end. */
const Live = z.union([z.object({ voice: z.enum(VOICE_NAMES) }), z.object({ text: z.string().min(1).max(MOST_SPEECH) }), z.object({ end: z.literal(true) })]);
/** No answer takes longer than this to be thought of, written and heard. */
const LONGEST_LIVE_MS = 5 * 60_000;

/** What whoever cannot get in reads as if the coach had said it, in an app from before it had a screen for this. */
const barred = (state: Exclude<State, "ok">, host: string) =>
  state === "no_account"
    ? `Crie uma conta em ${host}/cadastro e escolha um plano. Depois, envie a mensagem novamente.`
    : `Escolha um plano em ${host}/plano e envie a mensagem novamente.`;

const tell = (c: Context, content: string) =>
  streamSSE(c, async (stream) => {
    await stream.writeSSE({ data: JSON.stringify({ choices: [{ delta: { content } }] }) });
    await stream.writeSSE({ data: "[DONE]" });
  });

type Line = { onMessage: (data: string, ws: Bun.ServerWebSocket<Line>) => void; onClose: () => void };

/** For `Bun.serve`, next to the app itself. Each line that is open brings what to do with it. */
export const websocket: Bun.WebSocketHandler<Line> = {
  message: (ws, data) => ws.data.onMessage(String(data), ws),
  close: (ws) => ws.data.onClose(),
};

/**
 * Stands between the app and the AI, which `Ai` picks, and whoever listens and speaks, by way of OpenRouter. Nothing
 * anybody says is stored or logged here, since what goes through may be about somebody's health. The bank only has our own lines.
 *
 * What is kept is under `/v1/training` and `/v1/food`: what the plans and the diet are made of, for each account.
 */
export function createApp(
  config: Config,
  sessions = new Sessions(config),
  store = new Store(config.DATA_FILE),
  now = () => new Date(),
  mouth = new Mouth(config, () => now().getTime()),
  bank = new Bank(config, LINES, mouth),
) {
  const ai = new Ai(config, () => now().getTime());
  const turns = new Quota(config.DAILY_TURNS);
  const speech = new Quota(config.DAILY_SPEECH_CHARS);
  const listening = new Quota(config.DAILY_LISTEN_SECONDS);
  store.audience = config.FEED_AUDIENCE;
  const push = new Push(config);
  const access = new Access(config, store.accounts, store.gyms);
  const coach = new Coach(ai, store, (person, title, body) => push.send(title, body, person), now, access.app);

  const dietitian = new Dietitian(ai, store, (person, title, body) => push.send(title, body, person), now);

  /** Everything of somebody, wherever they asked for it. First goes whatever may still write something. */
  function erase(person: string) {
    dietitian.forget(person);
    push.forget(person);
    coach.erase(person);
  }

  const app = new Hono<{ Variables: { person: string; who: Who } }>();

  app.use(async (c, next) => {
    const start = performance.now();
    await next();
    console.log(`${c.req.method} ${c.req.path} ${c.res.status} ${Math.round(performance.now() - start)}ms`);
  });
  app.route("/", website(store, config.SPRITES));
  app.route("/painel/api", panel(config, sessions, store, access, dietitian, erase, now, (person) => coach.stop(person)));
  app.use(bodyLimit({ maxSize: 100 * 1024 * 1024 }));

  app.get("/health", (c) => c.json({ ok: true }));

  app.post("/v1/session", async (c) => {
    const login = Login.safeParse(await c.req.json().catch(() => null));
    if (!login.success) return c.json({ error: "bad_request" }, 400);
    const who = await sessions.google(login.data.googleIdToken);
    if (!who) return c.json({ error: "unauthorized" }, 401);
    // It only says who somebody is. Whether the app opens for them is asked again on every request.
    return c.json({ token: await sessions.issue(who) });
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
    const who = token && (await sessions.read(token));
    if (!who) return c.json({ error: "unauthorized" }, 401);
    const state = access.state(who);
    // Whoever lost the app may still erase what they left here.
    if (state !== "ok" && !(c.req.method === "DELETE" && c.req.path === "/v1/training")) {
      // A phone that says its version knows what to do with the reason. The ones from before only show what the coach says.
      if (!c.req.header("x-app") && c.req.path === "/v1/chat/completions") {
        const chat = Chat.safeParse(await c.req.json().catch(() => null));
        if (chat.data?.tool_choice === "none") return tell(c, barred(state, c.req.header("host") ?? ""));
      }
      return c.json({ error: state }, 403);
    }
    store.knownAs(who.person, who.email);
    c.set("person", who.person);
    c.set("who", who);
    await next();
  });

  /** Whether the app opens for them. The answer is in the check above. */
  app.get("/v1/access", (c) => c.json({ ok: true }));

  app.post("/v1/push/token", async (c) => {
    if (!push.on) return c.json({ error: "push_off" }, 503);
    const phone = Phone.safeParse(await c.req.json().catch(() => null));
    if (!phone.success) return c.json({ error: "bad_request" }, 400);
    push.register(phone.data.token, c.var.person);
    return c.json({ ok: true });
  });

  app.route("/v1/training", training(store, coach, new Quota(config.DAILY_PLANS), {
    changed: (person, athlete) => dietitian.learned(person, athlete),
    recorded: (person) => rerank(store, person, now()),
    erase,
  }));
  app.route("/v1/food", food(store, dietitian, new Quota(config.DAILY_MEALS), new Quota(config.DAILY_DIETS)));
  app.route("/v1/rank", ranking(store, now));
  app.route("/v1/social", feed(store, access.admin, now));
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

  /**
   * One of our own lines comes from the bank, and anything else as it is made. The content type says how to play it,
   * and `x-voice` who made it: a phone that keeps sounds must not mix the two.
   */
  app.post("/v1/audio/speech", async (c) => {
    const say = Speech.safeParse(await c.req.json().catch(() => null));
    if (!say.success) return c.json({ error: "bad_request" }, 400);
    const { input: text, voice } = say.data;
    const kept = bank.find(text, voice);
    if (kept) return new Response(kept.audio, { headers: { "content-type": kept.type, "x-voice": kept.by } });

    if (!speech.take(c.var.person, text.length)) return c.json({ error: "quota" }, 429);
    if (bank.knows(text)) {
      const made = await bank.record(text, voice);
      return made instanceof AiError ? refuse("speech", made) : new Response(made.audio, { headers: { "content-type": made.type, "x-voice": made.by } });
    }
    try {
      const { by, type, audio } = await mouth.say(text, voice, c.req.raw.signal);
      return new Response(audio, { headers: { "content-type": type, "x-voice": by, "cache-control": "no-store" } });
    } catch (error) {
      return refuse("speech", error);
    }
  });

  /**
   * Speaks while the answer is still being written, all of it in one session. The phone sends `{"voice"}`, then each
   * `{"text"}` and `{"end":true}`, and gets `{"by","rate"}` and the samples. Hanging up cuts the coach short.
   */
  app.get("/v1/audio/live", (c) => {
    const { person } = c.var;
    let telling: ReturnType<Mouth["tell"]> | undefined;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const line: Line = {
      onMessage(message, ws) {
        let sent: ReturnType<typeof Live.safeParse> | undefined;
        try {
          sent = Live.safeParse(JSON.parse(message));
        } catch {
          // Not something this phone would send.
        }
        if (!sent?.success || "voice" in sent.data === Boolean(telling)) return ws.close(4400, "bad_request");
        const { data } = sent;
        if ("voice" in data) {
          timer = setTimeout(() => ws.close(4408, "too_long"), LONGEST_LIVE_MS);
          telling = mouth.tell(data.voice, {
            onStart: (by, rate) => void ws.send(JSON.stringify({ by, rate })),
            onAudio: (samples) => void ws.send(samples),
            onOver: (error) => {
              if (error) console.error(`live ${error.message}`);
              if (error) ws.close(4502, error.trouble);
              else ws.close(1000);
            },
          });
        } else if ("text" in data) {
          if (!speech.take(person, data.text.length)) return ws.close(4429, "quota");
          telling!.say(data.text);
        } else telling!.end();
      },
      onClose() {
        clearTimeout(timer);
        telling?.cancel();
      },
    };
    // Bun hands its server over as what Hono calls the environment.
    const server = c.env as Bun.Server<Line> | undefined;
    if (!server?.upgrade?.(c.req.raw, { data: line })) return c.json({ error: "bad_request" }, 426);
    return new Response(null);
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

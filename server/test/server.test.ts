import { afterAll, beforeAll, beforeEach, expect, test } from "bun:test";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createLocalJWKSet, exportJWK, exportPKCS8, generateKeyPair, SignJWT } from "jose";
import { Ai, forPhone } from "../src/ai";
import { createApp } from "../src/app";
import { type Config, paid, readConfig } from "../src/config";
import { Push } from "../src/push";
import { Quota } from "../src/quota";
import { Sessions } from "../src/session";

type Seen = { path: string; key: string | null; body?: any };
type Chunk = Record<string, unknown>;
let seen: Seen[] = [];
/** What OpenRouter says to each request, in order. Then it says "oi" to everything. */
let answers: (Chunk[] | { status: number; headers?: Record<string, string> })[] = [];
/** How many milliseconds the next answer takes to start. Only that one. */
let hold = 0;

const says = (...pieces: string[]): Chunk[] => pieces.map((content) => ({ choices: [{ delta: { content } }] }));
const calls = (...all: [name: string, input: string][]): Chunk[] => all.map(([name, input], index) => ({
  choices: [{ delta: { content: null, tool_calls: [{ index, id: `c${index}`, type: "function", function: { name, arguments: input } }] } }],
}));

/** Plays the part of OpenRouter. */
const openrouter = Bun.serve({
  port: 0,
  async fetch(request) {
    const { pathname } = new URL(request.url);
    seen.push({ path: pathname, key: request.headers.get("authorization"), body: await request.json() });
    const wait = hold;
    hold = 0;
    if (wait) await Bun.sleep(wait);
    const answer = answers.shift() ?? says("o", "i");
    if (!Array.isArray(answer)) return new Response("secret details", answer);
    if (pathname.endsWith("/transcriptions")) return Response.json(answer[0]);
    return new Response([": OPENROUTER PROCESSING\n\n", ...answer.map((one) => `data: ${JSON.stringify(one)}\n\n`), ...(answer.at(-1)?.error ? [] : ["data: [DONE]\n\n"])].join(""));
  },
});

const env = {
  OPENROUTER_API_KEY: "secret-key",
  SESSION_SECRET: "x".repeat(32),
  DEV_LOGIN: "true",
  GOOGLE_WEB_CLIENT_ID: "gymmr-web",
  OPENROUTER_URL: openrouter.url.origin,
  BANK_FOLDER: mkdtempSync(join(tmpdir(), "voice-")),
  DATA_FILE: ":memory:",
  // Only one model, so that whatever fails is not asked again somewhere else.
  CHAT_MODEL: "particle-ai/particle-1:free",
  VISION_MODEL: "particle-ai/particle-1:free",
};
/** What a server starts with when nobody picks the models. */
const { CHAT_MODEL: _, VISION_MODEL: __, ...unset } = env;
const servers: ReturnType<typeof Bun.serve>[] = [];
function start(changes: Partial<Record<keyof Config, string>> = {}, sessions?: Sessions) {
  const config = readConfig({ ...env, ...changes });
  const server = Bun.serve({ port: 0, fetch: createApp(config, sessions).fetch });
  servers.push(server);
  return server.url.origin;
}

let api: string;
let token: string;
const post = (url: string, body: unknown, bearer?: string) =>
  fetch(url, {
    method: "POST",
    headers: { "content-type": "application/json", ...(bearer && { authorization: `Bearer ${bearer}` }) },
    body: JSON.stringify(body),
  });
const devToken = async (url: string) => ((await (await post(`${url}/v1/session`, { dev: true })).json()) as { token: string }).token;
const chat = {
  messages: [{ role: "user", content: "oi" }],
  tools: [{ type: "function", function: { name: "anotar", parameters: { type: "object" } } }],
  tool_choice: "auto",
};

beforeAll(async () => {
  api = start();
  token = await devToken(api);
});
beforeEach(() => {
  seen = [];
  answers = [];
});
afterAll(() => [openrouter, ...servers].forEach((server) => server.stop(true)));

test("nothing goes through without a session", async () => {
  expect((await post(`${api}/v1/chat/completions`, chat)).status).toBe(401);
  expect((await post(`${api}/v1/audio/speech`, { input: "oi", voice: "feminina" }, "made-up")).status).toBe(401);
  expect((await fetch(`${api}/v1/audio/transcriptions`, { method: "POST" })).status).toBe(401);
  expect(seen).toEqual([]);
});

test("dev login only exists when it is turned on", async () => {
  expect((await post(`${start({ DEV_LOGIN: "false" })}/v1/session`, { dev: true })).status).toBe(401);
});

async function googleAccounts() {
  const { publicKey, privateKey } = await generateKeyPair("RS256");
  const keys = createLocalJWKSet({ keys: [{ ...(await exportJWK(publicKey)), alg: "RS256" }] });
  const serverFor = (allowed: string) => {
    const changes = { ALLOWED_EMAILS: allowed };
    return start(changes, new Sessions(readConfig({ ...env, ...changes }), keys));
  };
  const google = (audience: string, email = "me@example.com", verified = true) =>
    new SignJWT({ email, email_verified: verified }).setProtectedHeader({ alg: "RS256" }).setSubject("42")
      .setAudience(audience).setIssuer("https://accounts.google.com").setExpirationTime("1h").sign(privateKey);
  return { serverFor, google };
}

test("a Google token opens a session only if it was made for this app", async () => {
  const { serverFor, google } = await googleAccounts();
  const url = serverFor("me@example.com");

  expect((await post(`${url}/v1/session`, { googleIdToken: await google("another-app") })).status).toBe(401);
  const opened = await post(`${url}/v1/session`, { googleIdToken: await google("gymmr-web") });
  const session = ((await opened.json()) as { token: string }).token;
  expect((await post(`${url}/v1/chat/completions`, chat, session)).status).toBe(200);
});

test("only the accounts on the list get in", async () => {
  const { serverFor, google } = await googleAccounts();
  const url = serverFor(" Me@Example.com , friend@example.com");
  const status = async (email: string, verified = true) =>
    (await post(`${url}/v1/session`, { googleIdToken: await google("gymmr-web", email, verified) })).status;

  expect(await status("stranger@example.com")).toBe(401);
  expect(await status("me@example.com", false)).toBe(401);
  expect(await status("ME@example.com")).toBe(200);
  expect(await status("friend@example.com")).toBe(200);
  expect((await post(`${serverFor("")}/v1/session`, { googleIdToken: await google("gymmr-web") })).status).toBe(401);
});

test("a session stops working once its account leaves the list", async () => {
  const { serverFor, google } = await googleAccounts();
  const opened = await post(`${serverFor("me@example.com")}/v1/session`, { googleIdToken: await google("gymmr-web") });
  const session = ((await opened.json()) as { token: string }).token;
  expect((await post(`${serverFor("friend@example.com")}/v1/chat/completions`, chat, session)).status).toBe(401);
});

test("dev login does not get past the list", async () => {
  const url = start({ DEV_LOGIN: "true", ALLOWED_EMAILS: "me@example.com" });
  expect((await post(`${url}/v1/session`, { dev: true })).status).toBe(401);
  expect((await post(`${url}/v1/chat/completions`, chat, token)).status).toBe(401);
});

const MUSE = "meta/muse-ember-1.1";
const AGNES = "agnes-3.0-flash";
const PARTICLE = "particle-ai/particle-1:free";
/** Everything the phone gets, line by line. */
const lines = async (answer: Response) => (await answer.text()).split("\n").filter((line) => line.startsWith("data:")).map((line) => line.slice(6));
const ask = (body: object, session = token, url = api) => post(`${url}/v1/chat/completions`, body, session);
const notes = {
  ...chat, tool_choice: "required",
  tools: [{ type: "function", function: { name: "anotar", parameters: {
    type: "object", required: ["idade", "dores"], additionalProperties: false,
    properties: { idade: { type: "integer", minimum: 14 }, dores: { type: "array", items: { type: "string" } } },
  } } }],
};

test("the server picks the models, not the phone, and only Muse is paid for", async () => {
  const answer = await ask({ ...chat, model: "openai/gpt-7", models: ["openai/gpt-7"], max_tokens: 1e6, reasoning: { effort: "max" }, provider: {} });
  expect(await lines(answer)).toEqual(['{"choices":[{"delta":{"content":"o"}}]}', '{"choices":[{"delta":{"content":"i"}}]}', "[DONE]"]);
  expect(seen).toEqual([{ path: "/api/v1/chat/completions", key: "Bearer secret-key", body: {
    models: [PARTICLE], reasoning: { effort: "low" }, max_tokens: 256_000, stream: true, messages: chat.messages,
    tools: [{ type: "function", function: { ...chat.tools[0]!.function, strict: true } }], tool_choice: "auto", parallel_tool_calls: false,
  } }]);
  const { CHAT_MODEL, VISION_MODEL, FALLBACK_MODEL, LISTEN_MODEL, SPEECH_MODEL } = readConfig(unset);
  expect([CHAT_MODEL, VISION_MODEL]).toEqual([MUSE, MUSE]);
  for (const model of [FALLBACK_MODEL, LISTEN_MODEL, SPEECH_MODEL]) expect(model).toEndWith(":free");
  expect(paid(readConfig(unset))).toEqual([MUSE]);
  // Agnes steps in with its key, unless it is the one that did not answer.
  expect(readConfig({ ...unset, AGNES_API_KEY: "k" }).FALLBACK_MODEL).toBe(AGNES);
  expect(readConfig({ ...unset, AGNES_API_KEY: "k", CHAT_MODEL: AGNES }).FALLBACK_MODEL).toBe(PARTICLE);
  expect(paid(readConfig({ ...env, CHAT_MODEL: "particle-ai/particle-1" }))).toEqual(["particle-ai/particle-1"]);
});

test("another model is a matter of configuration", async () => {
  const url = start({ CHAT_MODEL: "a/b", FALLBACK_MODEL: "a/b" });
  await ask(chat, await devToken(url), url);
  expect(seen[0]!.body.models).toEqual(["a/b"]);
});

test("Muse always thinks and is told in words when to use a tool, and never goes to who keeps what it gets", async () => {
  const ai = new Ai(readConfig(unset));
  const [signal, messages] = [AbortSignal.timeout(5_000), [{ role: "user", content: "oi" }]];
  const tools = [{ name: "anotar", parameters: { type: "object" } }];
  for (const choice of ["required", "auto", "none"] as const) {
    answers.push(says("oi"));
    await ai.ask(messages, tools, { effort: choice === "none" ? "none" : "medium", choice, signal });
  }
  answers.push(says("oi"));
  await ai.ask(messages, [], { effort: "none", choice: "none", signal });
  const [must, may, mute, words] = seen.map((one) => one.body);
  for (const body of [must, may, mute]) expect(body).toMatchObject({ models: [MUSE], tool_choice: "auto", provider: { data_collection: "deny" }, max_tokens: 65_536 });
  expect([must, may, mute, words].map((body) => body.reasoning.effort)).toEqual(["medium", "medium", "minimal", "minimal"]);
  expect(must.messages.at(-1).content).toStartWith("Responde só chamando uma ferramenta");
  expect(mute.messages.at(-1).content).toStartWith("Agora só fala");
  expect([may.messages, words.messages]).toEqual([messages, messages]);
});

test("Muse speaks when it is time to speak, even if it calls something first", async () => {
  const url = start({ CHAT_MODEL: MUSE });
  answers = [calls(["anotar", '{"idade":30,"dores":[]}']), says("Bora")];
  const got = await lines(await ask({ ...notes, tool_choice: "none" }, await devToken(url), url));
  expect(got.join("")).toContain("Bor");
  expect(got.join("")).not.toContain("tool_calls");
  expect(seen).toHaveLength(2);
});

test("with the credits gone Agnes takes over, asked in its own way", async () => {
  const url = start({ CHAT_MODEL: MUSE, AGNES_API_KEY: "agnes-key", AGNES_URL: env.OPENROUTER_URL });
  answers = [{ status: 402 }, calls(["anotar", '{"idade":30,"dores":[]}'])];
  expect((await lines(await ask(notes, await devToken(url), url)))[0]).toContain("anotar");
  expect(seen.map((one) => one.body.model ?? one.body.models[0])).toEqual([MUSE, AGNES]);
  expect(seen[1]!.body).toMatchObject({ tool_choice: "required", messages: notes.messages });
  expect(seen[1]!.body).not.toHaveProperty("provider");
});

test("with its key Agnes answers, and only thinks at length when it is told to", async () => {
  const url = start({ CHAT_MODEL: AGNES, AGNES_API_KEY: "agnes-key", AGNES_URL: env.OPENROUTER_URL });
  await ask(chat, await devToken(url), url);
  expect(seen).toHaveLength(1);
  expect(seen[0]).toMatchObject({ path: "/v1/chat/completions", key: "Bearer agnes-key", body: { model: AGNES, max_tokens: 65_536, chat_template_kwargs: { enable_thinking: false }, stream: true, tool_choice: "auto" } });
  for (const key of ["models", "reasoning"]) expect(seen[0]!.body).not.toHaveProperty(key);

  // What it thought goes back under the name it knows, and the empty lines before what it says stay behind.
  seen = [];
  answers = [[{ choices: [{ delta: { reasoning_content: "hm" } }] }, ...says("\n\n", "Boa")]];
  const ai = new Ai(readConfig({ ...env, CHAT_MODEL: AGNES, AGNES_API_KEY: "k", AGNES_URL: env.OPENROUTER_URL }));
  const signal = AbortSignal.timeout(5_000);
  const said = await ai.ask([{ role: "assistant", content: "a", reasoning: "antes" }], [], { effort: "medium", choice: "none", signal });
  expect(said).toMatchObject({ text: "Boa", thought: "hm" });
  expect(seen[0]!.body).toMatchObject({ chat_template_kwargs: { enable_thinking: true }, messages: [{ role: "assistant", content: "a", reasoning_content: "antes" }] });
});

test("the free Particle answers when Agnes does not, once each", async () => {
  const url = start({ CHAT_MODEL: AGNES, AGNES_API_KEY: "agnes-key", AGNES_URL: env.OPENROUTER_URL });
  const session = await devToken(url);
  answers = [{ status: 429 }, says("oi")];
  expect(await lines(await ask(chat, session, url))).toContain("[DONE]");
  expect(seen.map((one) => one.body.model ?? one.body.models[0])).toEqual([AGNES, PARTICLE]);
  expect(seen.map((one) => one.key)).toEqual(["Bearer agnes-key", "Bearer secret-key"]);

  // Agnes is back in a minute and Particle only tomorrow, so the person is told to try again soon.
  answers = [{ status: 429 }, { status: 429, headers: inHours(5) }, says("oi")];
  expect(await (await ask(chat, session, url)).json()).toEqual({ error: "ai_busy" });
  // With the free requests of OpenRouter gone, Agnes goes on by itself.
  expect((await ask(chat, session, url)).status).toBe(200);
  expect(seen).toHaveLength(5);
});

test("only our own functions go through, and words alone need no thinking", async () => {
  expect((await ask({ ...chat, tools: [{ type: "web_search" }] })).status).toBe(400);
  expect((await ask({ messages: chat.messages })).status).toBe(400);
  const call = { id: "a", type: "function", function: { name: "anotar", arguments: "{}" } };
  const messages = [...chat.messages, { role: "assistant", content: "", tool_calls: [call] }, { role: "tool", tool_call_id: "a", name: "anotar", content: "ok" }];
  await ask({ messages, tool_choice: "none" });
  expect(seen).toHaveLength(1);
  expect(seen[0]!.body).toEqual({ models: [PARTICLE], reasoning: { effort: "none" }, max_tokens: 256_000, stream: true, messages });
});

test("a call comes whole, put right where it can be, and without the thinking", async () => {
  answers = [[
    { choices: [{ delta: { content: "", reasoning: "ela tem dor" } }] },
    { choices: [{ delta: { tool_calls: [{ index: 0, id: "x", function: { name: "anotar", arguments: '{"idade":"28",' } }] } }] },
    { choices: [{ delta: { tool_calls: [{ index: 0, function: { arguments: '"dores":"Joelho","extra":1}' } }] }, finish_reason: "tool_calls" }] },
  ]];
  // "any" is how phones from before OpenRouter say it.
  const got = await lines(await ask({ ...notes, tool_choice: "any" }));
  expect(seen[0]!.body.tool_choice).toBe("required");
  expect(got).toHaveLength(2);
  expect(JSON.parse(got[0]!).choices[0].delta.tool_calls).toEqual([{ index: 0, id: "x", type: "function", function: { name: "anotar", arguments: '{"idade":28,"dores":["Joelho"]}' } }]);
  expect(seen).toHaveLength(1);
});

test("a call made over and over counts once, and the rest is not waited for", async () => {
  const again = (index: number) => ({ choices: [{ delta: { tool_calls: [{ index, id: `c${index}`, function: { name: "anotar", arguments: '{"idade":28,"dores":[]}' } }] } }] });
  answers = [Array.from({ length: 200 }, (_, index) => again(index))];
  const got = await lines(await ask({ ...notes, parallel_tool_calls: true }));
  expect(JSON.parse(got[0]!).choices[0].delta.tool_calls).toHaveLength(1);
});

test("the coach thinks first when it is asked to, but not for longer than somebody can wait", async () => {
  await ask({ ...chat, think: true });
  expect(seen[0]!.body.reasoning).toEqual({ effort: "medium" });

  // The first one is still thinking when its time is up.
  seen = [];
  hold = 300;
  const said: string[] = [];
  answers = [says("na hora"), says("tarde demais")];
  const done = await forPhone(new Ai(readConfig(env)), [{ role: "user", content: "oi" }], [], { effort: "medium", choice: "none", signal: AbortSignal.timeout(5_000), patience: 50 });
  await done((text) => said.push(text));
  expect(said.join("")).toBe("na hora");
  expect(seen.map((one) => one.body.reasoning.effort)).toEqual(["medium", "none"]);
});

test("a call that does not fit goes back once, saying what is wrong, and never twice", async () => {
  answers = [calls(["anotar", '{"idade":3,"dores":[]}']), calls(["anotar", '{"idade":30,"dores":[]}'])];
  expect((await lines(await ask(notes)))[0]).toContain('{\\"idade\\":30');
  expect(seen).toHaveLength(2);
  const [said, wrong] = seen[1]!.body.messages.slice(-3);
  expect(said.tool_calls[0].function.arguments).toBe('{"idade":3,"dores":[]}');
  expect(wrong).toEqual({ role: "tool", tool_call_id: "c0", name: "anotar", content: "ERRO: idade: o mínimo é 14." });

  // Words instead of a call, and then JSON cut in half.
  answers = [says("Anotei!"), calls(["anotar", '{"idade":'])];
  expect(await lines(await ask(notes))).toEqual(['{"error":"upstream"}']);
  expect(seen).toHaveLength(4);

  // Agnes refuses a question that has a call cut in half in it, so it does not go back like that.
  answers = [calls(["anotar", '{"idade":']), calls(["anotar", '{"idade":30,"dores":[]}'])];
  expect((await lines(await ask(notes)))[0]).toContain('{\\"idade\\":30');
  expect(seen.at(-1)!.body.messages.at(-3).tool_calls[0].function.arguments).toBe("{}");
});

const inHours = (hours: number) => ({ "x-ratelimit-reset": String(Date.now() + hours * 3_600_000) });

test("once the free requests of the day are gone, nobody asks again until they are back", async () => {
  const url = start();
  const session = await devToken(url);
  answers = [{ status: 429, headers: inHours(5) }];
  for (let i = 0; i < 3; i++) {
    const answer = await ask(chat, session, url);
    expect([answer.status, await answer.json()]).toEqual([429, { error: "ai_quota" }]);
  }
  expect(seen).toHaveLength(1);
});

test("a model that is paid for goes on without the free ones", async () => {
  const url = start({ CHAT_MODEL: "particle-ai/particle-1" });
  const session = await devToken(url);
  answers = [{ status: 429, headers: inHours(5) }];
  await ask(chat, session, url);
  expect((await ask(chat, session, url)).status).toBe(200);
  expect(seen[1]!.body.models).toEqual(["particle-ai/particle-1"]);
});

test("what passes in a minute is told apart from what does not, and nothing is tried again", async () => {
  const why = async (answer: (typeof answers)[number]) => {
    const url = start();
    answers = [answer];
    const got = await ask(chat, await devToken(url), url);
    return [got.status, await got.json()];
  };
  expect(await why({ status: 429, headers: inHours(0.01) })).toEqual([429, { error: "ai_busy" }]);
  // The provider is full, which says nothing about when it will not be.
  expect(await why({ status: 429 })).toEqual([429, { error: "ai_busy" }]);
  expect(await why({ status: 402 })).toEqual([429, { error: "ai_quota" }]);
  expect(await why({ status: 503 })).toEqual([502, { error: "upstream" }]);
  expect(seen).toHaveLength(4);
});

test("an error halfway is told, after whatever was already said", async () => {
  answers = [[...says("Boa"), { error: { code: 429, message: "secret" }, choices: [{ delta: { content: "" }, finish_reason: "error" }] }]];
  expect(await lines(await ask(chat))).toEqual(['{"choices":[{"delta":{"content":"Boa"}}]}', '{"error":"ai_busy"}']);
});

test("quotas run out", async () => {
  const url = start({ DAILY_TURNS: "2" });
  const session = await devToken(url);
  const statuses = [];
  for (let i = 0; i < 3; i++) statuses.push((await post(`${url}/v1/chat/completions`, chat, session)).status);
  expect(statuses).toEqual([200, 200, 429]);
});

test("a quota starts over the next day", () => {
  let day = "2027-01-01";
  const quota = new Quota(1, () => day);
  expect([quota.take("a", 1), quota.take("a", 1), quota.take("b", 1)]).toEqual([true, false, true]);
  day = "2027-01-02";
  expect(quota.take("a", 1)).toBe(true);
});

test("OpenRouter's errors do not leak", async () => {
  answers = [{ status: 401 }];
  const answer = await post(`${api}/v1/chat/completions`, chat, token);
  expect(answer.status).toBe(502);
  expect(await answer.json()).toEqual({ error: "upstream" });
});

/** A recording like the ones the app makes. */
function wav(seconds: number, rate = 16_000) {
  const header = Buffer.alloc(44);
  header.write("RIFF", 0, "latin1");
  header.write("WAVEfmt ", 8, "latin1");
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20);
  header.writeUInt16LE(1, 22);
  header.writeUInt32LE(rate, 24);
  header.writeUInt16LE(16, 34);
  return Buffer.concat([header, Buffer.alloc(seconds * 32_000, 1)]);
}
const hear = (url: string, audio: Buffer, session: string) => fetch(`${url}/v1/audio/transcriptions`, { method: "POST", headers: { authorization: `Bearer ${session}` }, body: new Uint8Array(audio) });

test("a recording comes back in words, without what nobody said", async () => {
  answers = [[{ text: "<|speaker:0|>Fiz supino [laughter] com 60 quilos. " }]];
  const audio = wav(1);
  const answer = await hear(api, audio, token);
  expect(await answer.json()).toEqual({ text: "Fiz supino com 60 quilos." });
  expect(seen).toEqual([{ path: "/api/v1/audio/transcriptions", key: "Bearer secret-key", body: {
    model: "fish-audio/transcribe-2-pro:free", language: "pt", input_audio: { data: audio.toString("base64"), format: "wav" },
  } }]);
});

test("only recordings of ours, and not too long, are listened to", async () => {
  for (const audio of [Buffer.from("oi"), wav(1, 44_100), wav(571)]) expect((await hear(api, audio, token)).status).toBe(400);
  expect(seen).toEqual([]);
  answers = [{ status: 429, headers: inHours(5) }];
  expect(await (await hear(api, wav(1), token)).json()).toEqual({ error: "ai_quota" });
});

test("listening stops when the seconds run out", async () => {
  const url = start({ DAILY_LISTEN_SECONDS: "1" });
  const session = await devToken(url);
  answers = [[{ text: "a" }], [{ text: "b" }]];
  expect([(await hear(url, wav(1), session)).status, (await hear(url, wav(1), session)).status]).toEqual([200, 429]);
});

/** Plays the part of Firebase, which does not know the phone called "gone". Says what it was sent, and how to reach it. */
async function firebase() {
  const { privateKey } = await generateKeyPair("RS256", { extractable: true });
  const sent: any[] = [];
  const google = Bun.serve({
    port: 0,
    async fetch(request) {
      if (new URL(request.url).pathname === "/token") return Response.json({ access_token: "for-fcm" });
      const body = (await request.json()) as { message: { token: string }; validate_only?: boolean };
      sent.push([request.headers.get("authorization"), body.message, body.validate_only ?? false]);
      return new Response(null, { status: body.message.token === "gone" ? 404 : 200 });
    },
  });
  servers.push(google);
  const account = {
    project_id: "gymmr", client_email: "push@example.com", private_key: await exportPKCS8(privateKey),
    token_uri: `${google.url.origin}/token`,
  };
  const changes = {
    FCM_SERVICE_ACCOUNT: Buffer.from(JSON.stringify(account)).toString("base64"),
    FCM_URL: google.url.origin, PUSH_SECRET: "s".repeat(32), PUSH_FILE: join(mkdtempSync(join(tmpdir(), "push-")), "phones.json"),
  };
  return { sent, changes };
}

test("a notification reaches the phones that registered, for whoever has the secret", async () => {
  const { sent, changes } = await firebase();
  const url = start(changes);
  const session = await devToken(url);

  expect((await post(`${url}/v1/push/token`, { token: "phone" })).status).toBe(401);
  for (const phone of ["phone", "gone", "phone"]) await post(`${url}/v1/push/token`, { token: phone }, session);
  const notice = { title: "Treino", body: "Bora" };
  expect((await post(`${url}/push/send`, notice, "wrong")).status).toBe(401);
  expect((await post(`${url}/push/send`, notice, session)).status).toBe(401);

  // A restart keeps the phones, and an address that Firebase no longer knows is dropped.
  const after = start(changes);
  const send = async () => (await post(`${after}/push/send`, notice, "s".repeat(32))).json();
  expect(await send()).toEqual({ sent: 1, failed: 1 });
  expect(await send()).toEqual({ sent: 1, failed: 0 });
  expect(sent[0][0]).toBe("Bearer for-fcm");
  expect(sent[0][1].notification).toEqual(notice);
});

test("a test reaches only the phone that asked, later, and one at a time", async () => {
  const { sent, changes } = await firebase();
  const push = new Push(readConfig({ ...env, ...changes }), 150);
  for (const [phone, person] of [["mine", "ana"], ["tablet", "ana"], ["other", "bia"], ["gone", "caio"]] as const) push.register(phone, person);

  expect(await push.test("other", "ana")).toEqual({ error: "unknown_phone" });
  expect(await push.test("nobody", "ana")).toEqual({ error: "unknown_phone" });
  expect(sent).toEqual([]);

  // However fast somebody presses, only the first one counts.
  const pressed = await Promise.all([push.test("mine", "ana"), push.test("mine", "ana"), push.test("tablet", "ana")]);
  expect(pressed).toEqual([{ seconds: 1 }, { error: "waiting", seconds: 1 }, { error: "waiting", seconds: 1 }]);
  const phones = () => sent.map(([, message, dry]) => [message.token, dry]);
  expect(phones()).toEqual([["mine", true]]);
  await Bun.sleep(400);
  expect(phones()).toEqual([["mine", true], ["mine", false]]);

  // Firebase says no at once, and that does not keep them from trying again.
  expect(await push.test("gone", "caio")).toEqual({ error: "firebase" });
  expect(await push.test("gone", "caio")).toEqual({ error: "unknown_phone" });

  // Whoever erased everything meanwhile gets nothing.
  expect(await push.test("other", "bia")).toEqual({ seconds: 1 });
  push.forget("bia");
  await Bun.sleep(400);
  expect(phones().filter(([phone]) => phone === "other")).toEqual([["other", true]]);
});

test("asking for a test takes a session, and says what is in the way", async () => {
  const { sent, changes } = await firebase();
  const url = start(changes);
  const session = await devToken(url);
  const ask = async (body: unknown, bearer?: string) => {
    const answer = await post(`${url}/v1/push/test`, body, bearer);
    return [answer.status, await answer.json()];
  };
  expect(await ask({ token: "phone" })).toEqual([401, { error: "unauthorized" }]);
  expect(await ask({ token: "phone" }, "s".repeat(32))).toEqual([401, { error: "unauthorized" }]);
  expect(await ask({}, session)).toEqual([400, { error: "bad_request" }]);
  expect(await ask({ token: "phone" }, session)).toEqual([409, { error: "unknown_phone" }]);
  for (const token of ["phone", "gone"]) await post(`${url}/v1/push/token`, { token }, session);
  expect(await ask({ token: "gone" }, session)).toEqual([502, { error: "firebase" }]);
  expect(await ask({ token: "phone" }, session)).toEqual([200, { seconds: 30 }]);
  expect(await ask({ token: "phone" }, session)).toEqual([429, { error: "waiting", seconds: 30 }]);
  // Nothing was delivered yet, only checked.
  expect(sent.every(([, , dry]) => dry)).toBe(true);
});

test("push is off without an account", async () => {
  expect((await post(`${api}/v1/push/token`, { token: "phone" }, token)).status).toBe(503);
  expect((await post(`${api}/v1/push/test`, { token: "phone" }, token)).status).toBe(503);
  expect((await post(`${api}/push/send`, { title: "a", body: "b" }, "s".repeat(32))).status).toBe(401);
});

test("a missing key is caught at the start", () => {
  expect(() => readConfig({ ...env, OPENROUTER_API_KEY: "" })).toThrow("OPENROUTER_API_KEY");
});

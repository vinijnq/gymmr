import { afterAll, beforeAll, beforeEach, expect, test } from "bun:test";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { websocket } from "@hono/bun";
import { createLocalJWKSet, exportJWK, exportPKCS8, generateKeyPair, SignJWT } from "jose";
import { createApp } from "../src/app";
import { type Config, readConfig } from "../src/config";
import { Quota } from "../src/quota";
import { Sessions } from "../src/session";

type Seen = { path: string; key: string | null; body?: any };
let seen: Seen[] = [];
let status = 200;

/** Plays the part of Mistral. */
const mistral = Bun.serve({
  port: 0,
  async fetch(request, server) {
    const { pathname, search } = new URL(request.url);
    const key = request.headers.get("authorization");
    if (pathname.endsWith("/realtime")) {
      seen.push({ path: pathname + search, key });
      return server.upgrade(request) ? undefined : new Response(null, { status: 400 });
    }
    seen.push({ path: pathname, key, body: await request.json() });
    return new Response('data: {"ok":true}\n\ndata: [DONE]\n\n', { status });
  },
  websocket: {
    open: (ws) => void ws.send('{"type":"session.created"}'),
    message: (ws, message) => void ws.send(`echo:${message}`),
  },
});

const env = {
  MISTRAL_API_KEY: "secret-key",
  SESSION_SECRET: "x".repeat(32),
  DEV_LOGIN: "true",
  GOOGLE_WEB_CLIENT_ID: "gymmr-web",
  MISTRAL_URL: mistral.url.origin,
};
const servers: ReturnType<typeof Bun.serve>[] = [];
function start(changes: Partial<Record<keyof Config, string>> = {}, sessions?: Sessions) {
  const config = readConfig({ ...env, ...changes });
  const server = Bun.serve({ port: 0, fetch: createApp(config, sessions).fetch, websocket });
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
  status = 200;
});
afterAll(() => [mistral, ...servers].forEach((server) => server.stop(true)));

test("nothing goes through without a session", async () => {
  expect((await post(`${api}/v1/chat/completions`, chat)).status).toBe(401);
  expect((await post(`${api}/v1/audio/speech`, { input: "oi", voice_id: "voice_480" }, "made-up")).status).toBe(401);
  expect((await fetch(`${api}/v1/audio/transcriptions/realtime`)).status).toBe(401);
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

test("the server picks the model, not the phone", async () => {
  const answer = await post(`${api}/v1/chat/completions`, { ...chat, model: "mistral-large-4", max_tokens: 1e6, reasoning_effort: "max" }, token);
  expect(await answer.text()).toContain("[DONE]");
  expect(seen[0]?.key).toBe("Bearer secret-key");
  expect(seen[0]?.body).toEqual({ ...chat, model: "mistral-5-flash", reasoning_effort: "low", max_tokens: 256_000, stream: true });
});

test("only our own functions go through, and phones from before them still work", async () => {
  const url = `${api}/v1/chat/completions`;
  expect((await post(url, { ...chat, tools: [{ type: "web_search" }] }, token)).status).toBe(400);
  expect((await post(url, { messages: chat.messages }, token)).status).toBe(400);
  expect((await post(url, { messages: chat.messages, response_format: { type: "json_schema" } }, token)).status).toBe(200);
  const call = { id: "a", type: "function", function: { name: "anotar", arguments: "{}" } };
  const messages = [...chat.messages, { role: "assistant", content: "", tool_calls: [call] }, { role: "tool", tool_call_id: "a", name: "anotar", content: "ok" }];
  await post(url, { ...chat, messages, tool_choice: "none" }, token);
  expect(seen.at(-1)?.body).toMatchObject({ messages, tool_choice: "none" });
});

test("the name of a cache goes through, and one that could be about a person does not", async () => {
  const url = `${api}/v1/chat/completions`;
  await post(url, { ...chat, prompt_cache_key: "gymmr-notes" }, token);
  expect(seen.at(-1)?.body).toMatchObject({ prompt_cache_key: "gymmr-notes" });
  expect((await post(url, { ...chat, prompt_cache_key: "rafa@example.com" }, token)).status).toBe(200);
  expect(JSON.stringify(seen.at(-1)?.body)).not.toContain("rafa");
});

test("speech is short, in Portuguese and in a preset voice", async () => {
  expect((await post(`${api}/v1/audio/speech`, { input: "a".repeat(4_001), voice_id: "voice_480" }, token)).status).toBe(400);
  expect((await post(`${api}/v1/audio/speech`, { input: "oi", voice_id: "someone-elses" }, token)).status).toBe(400);
  await post(`${api}/v1/audio/speech`, { input: "Bora", voice_id: "voice_480" }, token);
  expect(seen[0]?.body).toMatchObject({ model: "voxtral-mini-tts-3-1", language: "pt", response_format: "pcm" });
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

test("Mistral's errors do not leak", async () => {
  status = 401;
  const answer = await post(`${api}/v1/chat/completions`, chat, token);
  expect(answer.status).toBe(502);
  expect(await answer.json()).toEqual({ error: "upstream" });
});

test("listening relays both ways and keeps what came before Mistral answered", async () => {
  const phone = new WebSocket(`${api.replace("http", "ws")}/v1/audio/transcriptions/realtime`, {
    headers: { authorization: `Bearer ${token}` },
  } as never);
  const got: string[] = [];
  await new Promise<void>((resolve, reject) => {
    phone.onopen = () => phone.send('{"type":"session.update"}');
    phone.onmessage = (event) => got.push(event.data) === 2 && resolve();
    phone.onerror = reject;
  });
  phone.close();
  expect(got.sort()).toEqual(['echo:{"type":"session.update"}', '{"type":"session.created"}'].sort());
  expect(seen[0]).toEqual({
    path: "/v1/audio/transcriptions/realtime?model=voxtral-mini-transcribe-realtime-3-1",
    key: "Bearer secret-key",
  });
});

test("listening stops when the seconds run out", async () => {
  const url = start({ DAILY_LISTEN_SECONDS: "1" });
  const phone = new WebSocket(`${url.replace("http", "ws")}/v1/audio/transcriptions/realtime`, {
    headers: { authorization: `Bearer ${await devToken(url)}` },
  } as never);
  const second = JSON.stringify({ type: "input_audio.append", audio: Buffer.alloc(32_000).toString("base64") });
  const code = await new Promise((resolve) => {
    phone.onopen = () => [second, second, second].forEach((message) => phone.send(message));
    phone.onclose = (event) => resolve(event.code);
  });
  expect(code).toBe(1013);
});

test("a notification reaches the phones that registered, for whoever has the secret", async () => {
  const { privateKey } = await generateKeyPair("RS256", { extractable: true });
  const sent: any[] = [];
  const google = Bun.serve({
    port: 0,
    async fetch(request) {
      if (new URL(request.url).pathname === "/token") return Response.json({ access_token: "for-fcm" });
      const { message } = (await request.json()) as { message: { token: string } };
      sent.push([request.headers.get("authorization"), message]);
      return new Response(null, { status: message.token === "gone" ? 404 : 200 });
    },
  });
  servers.push(google);
  const account = {
    project_id: "gymmr", client_email: "push@example.com", private_key: await exportPKCS8(privateKey),
    token_uri: `${google.url.origin}/token`,
  };
  const file = join(mkdtempSync(join(tmpdir(), "push-")), "phones.json");
  const changes = {
    FCM_SERVICE_ACCOUNT: Buffer.from(JSON.stringify(account)).toString("base64"),
    FCM_URL: google.url.origin, PUSH_SECRET: "s".repeat(32), PUSH_FILE: file,
  };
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

test("push is off without an account", async () => {
  expect((await post(`${api}/v1/push/token`, { token: "phone" }, token)).status).toBe(503);
  expect((await post(`${api}/push/send`, { title: "a", body: "b" }, "s".repeat(32))).status).toBe(401);
});

test("a missing key is caught at the start", () => {
  expect(() => readConfig({ ...env, MISTRAL_API_KEY: "" })).toThrow("MISTRAL_API_KEY");
});

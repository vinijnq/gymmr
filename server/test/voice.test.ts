import { consentingStore } from "./session";
import { testAccount, testToken } from "./session";
import { afterAll, beforeEach, expect, test } from "bun:test";
import { mkdtempSync, readdirSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createApp } from "../src/app";
import { Bank } from "../src/bank";
import { CATALOG } from "../src/catalog";
import { readConfig } from "../src/config";
import { GROUPS, LINES, PICKS } from "../src/lines";
import { Mouth } from "../src/live";
import { kilos, time, words } from "../src/lines/words";
import { Sessions } from "../src/session";
import { VOICES } from "../src/voices";

const MP3 = new Uint8Array(4_000).fill(7);
let asked: { key: string | null; body: any }[] = [];
let answers: (() => Response | Promise<Response>)[] = [];

/** Plays the part of OpenRouter: the answers lined up first, and then whatever was asked for. */
const openrouter = Bun.serve({
  port: 0,
  async fetch(request) {
    const body = (await request.json()) as { response_format: string };
    asked.push({ key: request.headers.get("authorization"), body });
    const next = answers.shift();
    if (next) return next();
    return body.response_format === "mp3"
      ? new Response(MP3, { headers: { "content-type": "audio/mpeg" } })
      : new Response("samples", { headers: { "content-type": "audio/pcm;rate=44100;channels=1" } });
  },
});
const servers: ReturnType<typeof Bun.serve>[] = [openrouter];
afterAll(() => servers.forEach((server) => server.stop(true)));
beforeEach(() => {
  asked = [];
  answers = [];
});

function setUp(lines: string[], changes: Record<string, string> = {}) {
  const config = readConfig({
    DATA_FILE: ":memory:", ...testAccount, OPENROUTER_API_KEY: "voice-key",
    OPENROUTER_URL: openrouter.url.origin, BANK_FOLDER: mkdtempSync(join(tmpdir(), "voice-")), LIVE_SPEECH_MODEL: "off", ...changes,
  });
  return { config, bank: new Bank(config, lines) };
}

async function open(setup: ReturnType<typeof setUp>) {
  const server = Bun.serve({ port: 0, fetch: createApp(setup.config, new Sessions(setup.config), consentingStore(setup.config.DATA_FILE), undefined, new Mouth(setup.config), setup.bank).fetch });
  servers.push(server);
  const post = (path: string, body: unknown, token = "") =>
    fetch(server.url.origin + path, { method: "POST", headers: { authorization: `Bearer ${token}` }, body: JSON.stringify(body) });
  const token = await testToken();
  return {
    say: (body: unknown) => post("/v1/audio/speech", body, token),
    get: (path: string, bearer = token) => fetch(server.url.origin + path, { headers: { authorization: `Bearer ${bearer}` } }),
  };
}

test("what is made up goes to the free model as it comes, in one of our voices", async () => {
  const { say } = await open(setUp([]));
  expect((await say({ input: "a".repeat(40_001), voice: "feminina" })).status).toBe(400);
  expect((await say({ input: "oi", voice: VOICES.feminina.fish })).status).toBe(400);
  const answer = await say({ input: "[warm] Bora", voice: "masculina1", model: "something-dear" });
  expect(answer.headers.get("content-type")).toBe("audio/pcm;rate=44100;channels=1");
  expect(await answer.text()).toBe("samples");
  expect(asked).toEqual([{
    key: "Bearer voice-key",
    body: { model: "fish-audio/s3-pro:free", input: "[warm] Bora", voice: VOICES.masculina1.fish, response_format: "pcm" },
  }]);
});

test("the first sound does not wait for the last", async () => {
  let finish = () => {};
  answers.push(() => new Response(new ReadableStream({
    start(stream) {
      stream.enqueue(new Uint8Array([1, 2]));
      finish = () => stream.close();
    },
  }), { headers: { "content-type": "audio/pcm;rate=44100;channels=1" } }));
  const { say } = await open(setUp([]));
  const reader = (await say({ input: "Bora", voice: "feminina" })).body!.getReader();
  expect([...(await reader.read()).value!]).toEqual([1, 2]);
  finish();
  expect((await reader.read()).done).toBe(true);
});

test("another model is a matter of configuration", async () => {
  const { say } = await open(setUp(["Boa!"], { SPEECH_MODEL: "fish-audio/s3-pro" }));
  for (const input of ["Boa!", "Bora"]) await say({ input, voice: "feminina" });
  expect(asked.map(({ body }) => body.model)).toEqual(["fish-audio/s3-pro", "fish-audio/s3-pro"]);
});

test("errors do not leak", async () => {
  const { say } = await open(setUp([]));
  answers.push(() => Response.json({ error: { message: "secret" } }, { status: 401 }), () => new Response(null, { status: 429 }));
  const wrong = await say({ input: "Bora", voice: "feminina" });
  expect([wrong.status, await wrong.json()]).toEqual([502, { error: "upstream" }]);
  expect((await say({ input: "Bora", voice: "feminina" })).status).toBe(429);
});

test("a line of ours is generated the first time it is heard, and then plays for everybody", async () => {
  const setup = setUp(["[firm] Boa!", "Isso!"], { DAILY_SPEECH_CHARS: "11" });
  const { say } = await open(setup);
  // Starting the server asks for nothing.
  expect(asked).toEqual([]);
  const { say: later } = await open({ ...setup, bank: new Bank(setup.config, ["[firm] Boa!"]) });
  for (const hear of [say, say, later]) {
    const answer = await hear({ input: "[firm] Boa!", voice: "masculina2" });
    expect(answer.headers.get("content-type")).toBe("audio/mpeg");
    expect(new Uint8Array(await answer.arrayBuffer())).toEqual(MP3);
  }
  expect(asked.map(({ body }) => [body.input, body.voice, body.response_format])).toEqual([["[firm] Boa!", VOICES.masculina2.fish, "mp3"]]);
  // Only the first time counted, and it took all of today's.
  expect((await say({ input: "Isso!", voice: "masculina2" })).status).toBe(429);
});

test("two phones asking for the same line at once make one request", async () => {
  const { say } = await open(setUp(["Boa!"]));
  answers.push(async () => {
    await Bun.sleep(50);
    return new Response(MP3, { headers: { "content-type": "audio/mpeg" } });
  });
  const both = await Promise.all([1, 2].map(async () => (await say({ input: "Boa!", voice: "feminina" })).arrayBuffer()));
  expect(both.map((audio) => audio.byteLength)).toEqual([MP3.length, MP3.length]);
  expect(asked.length).toBe(1);
});

test("what is made up is never kept on the server", async () => {
  const { config, bank } = setUp(["Boa!"]);
  const { say } = await open({ config, bank });
  for (let i = 0; i < 2; i++) await (await say({ input: "Seu joelho melhorou?", voice: "feminina" })).text();
  expect(asked.length).toBe(2);
  expect(readdirSync(config.BANK_FOLDER, { recursive: true })).toEqual([]);
});

test("a broken or refused recording is not kept, and the next one who asks gets another try", async () => {
  const { config, bank } = setUp(["Boa!"]);
  const { say } = await open({ config, bank });
  answers.push(
    () => new Response("oops", { headers: { "content-type": "audio/mpeg" } }),
    () => new Response(null, { status: 404 }),
    () => new Response(null, { status: 429 }),
  );
  const heard = [];
  for (let i = 0; i < 4; i++) heard.push((await say({ input: "Boa!", voice: "feminina" })).status);
  expect(heard).toEqual([502, 502, 429, 200]);
  expect(readdirSync(join(config.BANK_FOLDER, VOICES.feminina.fish)).every((file) => file.endsWith(".mp3"))).toBe(true);
});

test("a disk that takes nothing does not silence the coach", async () => {
  const { say } = await open(setUp(["Boa!"], { BANK_FOLDER: "/dev/null/voice" }));
  expect((await say({ input: "Boa!", voice: "feminina" })).status).toBe(200);
});

test("the lines need a session", async () => {
  const { get } = await open(setUp([]));
  expect((await get("/v1/audio/lines", "")).status).toBe(401);
  expect(await (await get("/v1/audio/lines")).json()).toEqual(PICKS);
});

test("numbers are said like at the gym", () => {
  expect([21, 100, 101, 122, 300].map(words)).toEqual(["vinte e um", "cem", "cento e um", "cento e vinte e dois", "trezentos"]);
  expect([1, 2.5, 62.5, 20].map(kilos)).toEqual(["um quilo", "dois quilos e meio", "sessenta e dois quilos e meio", "vinte quilos"]);
  expect([45, 60, 90, 75, 180].map(time)).toEqual(["quarenta e cinco segundos", "um minuto", "um minuto e meio", "um minuto e quinze segundos", "três minutos"]);
});

test("the coach and exercise tips use the same form of address as the app", () => {
  for (const line of LINES) expect(line).not.toMatch(/\b(?:tu|teus?|tuas?|contigo|ti)\b/i);
});

test("every line can be read", () => {
  for (const line of LINES) expect(line).toMatch(/^(\[[a-z ,]+\] ?)?[^[\]<>{}—]*(\[[a-z ,]+\][^[\]<>{}—]*)*$/);
  expect(Object.values(GROUPS).every((group) => group.length > 0)).toBe(true);
  for (const { id } of CATALOG) for (const what of ["exercise", "next", "tip"]) expect(PICKS).toHaveProperty([`${what}:${id}`]);
  // The names the app asks for by itself, in `Announcer.kt` and `SessionCoach.kt`.
  for (const tone of ["hard", "calm"]) for (const what of ["start", "done", "rest.over", "end"]) expect(PICKS).toHaveProperty([`${what}.${tone}`]);
  for (const name of ["rest.ten", "set.last", "set:2", "rest:90", "load:62.5"]) expect(PICKS).toHaveProperty([name]);
  expect(PICKS.thinking!.length).toBeGreaterThanOrEqual(6);
});

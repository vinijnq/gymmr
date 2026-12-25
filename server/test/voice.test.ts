import { afterAll, beforeEach, expect, test } from "bun:test";
import { mkdtempSync, readdirSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createApp } from "../src/app";
import { Bank } from "../src/bank";
import { readConfig } from "../src/config";
import { GROUPS, LINES, PICKS } from "../src/lines";
import { EXERCISES } from "../src/lines/exercises";
import { kilos, time, words } from "../src/lines/words";
import { Sessions } from "../src/session";
import { VOICE_NAMES, VOICES } from "../src/voices";

const MP3 = new Uint8Array(4_000).fill(7);
let asked: { key: string | null; body: any }[] = [];
let answers: (() => Response | Promise<Response>)[] = [];
let remaining = 1_000;

/** Plays the part of OpenRouter: the answers lined up first, and then whatever was asked for. */
const openrouter = Bun.serve({
  port: 0,
  async fetch(request) {
    if (new URL(request.url).pathname === "/api/v1/key") {
      return Response.json({ data: { free_model_daily_requests: { used: 0, limit: 1_000, remaining } } });
    }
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
  remaining = 1_000;
});

function setUp(lines: string[], changes: Record<string, string> = {}) {
  const config = readConfig({
    MISTRAL_API_KEY: "m", SESSION_SECRET: "x".repeat(32), DEV_LOGIN: "true", OPENROUTER_API_KEY: "voice-key",
    OPENROUTER_URL: openrouter.url.origin, BANK_FOLDER: mkdtempSync(join(tmpdir(), "voice-")), ...changes,
  });
  const naps: number[] = [];
  const bank = new Bank(config, lines, async (ms) => void naps.push(ms));
  return { config, bank, naps };
}

async function open(setup: ReturnType<typeof setUp>) {
  const server = Bun.serve({ port: 0, fetch: createApp(setup.config, new Sessions(setup.config), setup.bank).fetch });
  servers.push(server);
  const post = (path: string, body: unknown, token = "") =>
    fetch(server.url.origin + path, { method: "POST", headers: { authorization: `Bearer ${token}` }, body: JSON.stringify(body) });
  const { token } = (await (await post("/v1/session", { dev: true })).json()) as { token: string };
  return {
    say: (body: unknown) => post("/v1/audio/speech", body, token),
    get: (path: string, bearer = token) => fetch(server.url.origin + path, { headers: { authorization: `Bearer ${bearer}` } }),
  };
}

test("what is made up goes to the free model as it comes, in one of our voices", async () => {
  const { say } = await open(setUp([]));
  expect((await say({ input: "a".repeat(4_001), voice: "feminina" })).status).toBe(400);
  expect((await say({ input: "oi", voice: VOICES.feminina })).status).toBe(400);
  const answer = await say({ input: "[warm] Bora", voice: "masculina1", model: "something-dear" });
  expect(answer.headers.get("content-type")).toBe("audio/pcm;rate=44100;channels=1");
  expect(await answer.text()).toBe("samples");
  expect(asked).toEqual([{
    key: "Bearer voice-key",
    body: { model: "fish-audio/s3-pro:free", input: "[warm] Bora", voice: VOICES.masculina1, response_format: "pcm" },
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

test("another model is a matter of configuration, and does not change the bank's", async () => {
  const setup = setUp(["Boa!"], { SPEECH_MODEL: "fish-audio/s3-pro" });
  await setup.bank.record();
  expect(asked.at(-1)!.body.model).toBe("fish-audio/s3-pro:free");
  await (await open(setup)).say({ input: "Bora", voice: "feminina" });
  expect(asked.at(-1)!.body.model).toBe("fish-audio/s3-pro");
});

test("errors do not leak, and without a key there is no voice", async () => {
  const { say } = await open(setUp([]));
  answers.push(() => Response.json({ error: { message: "secret" } }, { status: 401 }), () => new Response(null, { status: 429 }));
  const wrong = await say({ input: "Bora", voice: "feminina" });
  expect([wrong.status, await wrong.json()]).toEqual([502, { error: "upstream" }]);
  expect((await say({ input: "Bora", voice: "feminina" })).status).toBe(429);
  const silent = await open(setUp([], { OPENROUTER_API_KEY: "" }));
  expect((await silent.say({ input: "Bora", voice: "feminina" })).status).toBe(503);
});

test("recordings play without asking anybody and cost no quota", async () => {
  const setup = setUp(["[firm] Boa!"], { DAILY_SPEECH_CHARS: "1" });
  await setup.bank.record();
  const { say } = await open(setup);
  asked = [];
  for (let i = 0; i < 3; i++) {
    const answer = await say({ input: "[firm] Boa!", voice: "masculina2" });
    expect(answer.headers.get("content-type")).toBe("audio/mpeg");
    expect(new Uint8Array(await answer.arrayBuffer())).toEqual(MP3);
  }
  expect(asked).toEqual([]);
});

test("the bank records each line in every voice, one at a time, and a new start skips what is there", async () => {
  const first = setUp(["Um.", "Dois."]);
  await first.bank.record();
  expect(asked.map(({ body }) => [body.input, body.voice])).toEqual(
    ["Um.", "Dois."].flatMap((text) => VOICE_NAMES.map((voice) => [text, VOICES[voice]])),
  );
  // Never faster than 15 a minute.
  expect(first.naps).toEqual(Array(6).fill(4_000));
  expect(first.bank.progress()).toMatchObject({ state: "done", done: 6, total: 6, percent: 100, voices: { feminina: 2 } });
  expect(readdirSync(join(first.config.BANK_FOLDER, VOICES.feminina)).every((file) => file.endsWith(".mp3"))).toBe(true);

  asked = [];
  const again = new Bank(first.config, ["Um.", "Dois.", "Três."], async () => {});
  expect(again.progress()).toMatchObject({ state: "off", done: 6, total: 9 });
  await again.record();
  expect(asked.map(({ body }) => body.input)).toEqual(["Três.", "Três.", "Três."]);
});

test("the bank waits as long as it is told to and then goes slower", async () => {
  answers.push(() => new Response(null, { status: 429, headers: { "retry-after": "90" } }));
  const { bank, naps } = setUp(["Um."]);
  await bank.record();
  expect(naps.slice(0, 3)).toEqual([4_000, 90_000, 8_000]);
  expect(bank.progress().done).toBe(3);
});

test("the bank leaves some of the day's requests for the coach and carries on the next day", async () => {
  remaining = 102;
  const { config } = setUp([]);
  const naps: number[] = [];
  const bank = new Bank(config, ["Um."], async (ms) => {
    naps.push(ms);
    if (ms > 60_000) {
      expect(asked.length).toBe(2);
      expect(bank.progress()).toMatchObject({ state: "waiting", done: 2 });
      remaining = 1_000;
    }
  });
  await bank.record();
  expect(naps.filter((ms) => ms > 60_000).length).toBe(1);
  expect(bank.progress()).toMatchObject({ state: "done", done: 3 });
});

test("when the free model ends the bank says so and what is recorded stays", async () => {
  const { bank, naps } = setUp(["Um."]);
  answers.push(() => new Response(MP3, { headers: { "content-type": "audio/mpeg" } }), () => {
    return new Response(null, { status: 404 });
  });
  await bank.record();
  expect(naps).toContain(3_600_000);
  expect(bank.find("Um.", "feminina")).not.toBeNull();
});

test("a broken answer is not kept, a bad line does not stop the rest and a voice that is gone is given up on", async () => {
  const lines = Array.from({ length: 12 }, (_, i) => `Fala ${i}.`);
  const { bank } = setUp(lines);
  answers.push(
    () => new Response("oops", { headers: { "content-type": "audio/mpeg" } }),
    ...lines.slice(0, 10).flatMap(() => [
      () => new Response(null, { status: 400 }),
      () => new Response(MP3, { headers: { "content-type": "audio/mpeg" } }),
      () => new Response(MP3, { headers: { "content-type": "audio/mpeg" } }),
    ]),
  );
  await bank.record();
  expect(bank.progress()).toMatchObject({ refused: 10, done: 24, voices: { feminina: 0, masculina1: 12, masculina2: 12 } });
  expect(asked.length).toBe(1 + 34);
});

test("progress is open and shows no key, and the lines need a session", async () => {
  const { get } = await open(setUp(["Um."]));
  const progress = await (await get("/voice-bank", "")).text();
  expect(JSON.parse(progress)).toMatchObject({ state: "off", done: 0, total: 3 });
  expect(progress).not.toContain("voice-key");
  expect((await get("/v1/audio/lines", "")).status).toBe(401);
  expect(await (await get("/v1/audio/lines")).json()).toEqual(PICKS);
});

test("numbers are said like at the gym", () => {
  expect([21, 100, 101, 122, 300].map(words)).toEqual(["vinte e um", "cem", "cento e um", "cento e vinte e dois", "trezentos"]);
  expect([1, 2.5, 62.5, 20].map(kilos)).toEqual(["um quilo", "dois quilos e meio", "sessenta e dois quilos e meio", "vinte quilos"]);
  expect([45, 60, 90, 75, 180].map(time)).toEqual(["quarenta e cinco segundos", "um minuto", "um minuto e meio", "um minuto e quinze segundos", "três minutos"]);
});

test("every line can be read, and the whole bank fits in the free days", () => {
  for (const line of LINES) expect(line).toMatch(/^(\[[a-z ,]+\] ?)?[^[\]<>{}—]*(\[[a-z ,]+\][^[\]<>{}—]*)*$/);
  expect(Object.values(GROUPS).every((group) => group.length > 0)).toBe(true);
  for (const name of Object.keys(EXERCISES)) expect(PICKS).toHaveProperty([`tip:${name.toLowerCase()}`]);
  // Five days at 900 a day, in three voices.
  expect(LINES.length * VOICE_NAMES.length).toBeLessThan(4_500);
});

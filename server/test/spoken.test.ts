import { afterAll, beforeEach, expect, test } from "bun:test";
import { mkdtempSync, readdirSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createApp, websocket } from "../src/app";
import { Bank } from "../src/bank";
import { readConfig } from "../src/config";
import { Mouth } from "../src/live";
import { forInworld } from "../src/manner";
import { Sessions } from "../src/session";

/** What Inworld was told, what Fish Audio was asked, and what Inworld does. */
let told: any[] = [];
let asked: any[] = [];
let sessions = 0;
let mood: "fine" | "refuses" | "breaks" | "dies" = "fine";
const SOUND = new Uint8Array(2_001).fill(1);

/** Plays the part of OpenRouter: Inworld makes a sound for each sentence as it comes, as its documentation says. */
const openrouter = Bun.serve<undefined>({
  port: 0,
  async fetch(request, server) {
    const url = new URL(request.url);
    if (url.pathname === "/api/alpha/realtime") {
      sessions++;
      expect(url.searchParams.get("model")).toBe("inworld/inworld-tts-2-realtime:free");
      expect(request.headers.get("authorization")).toBe("Bearer voice-key");
      if (mood === "refuses") return new Response(null, { status: 402 });
      return server.upgrade(request) ? undefined : new Response(null, { status: 400 });
    }
    const body = (await request.json()) as any;
    asked.push(body);
    return body.response_format === "mp3"
      ? new Response(new Uint8Array(4_000).fill(7), { headers: { "content-type": "audio/mpeg" } })
      : new Response("fish", { headers: { "content-type": "audio/pcm;rate=44100;channels=1" } });
  },
  websocket: {
    message(ws, data) {
      const event = JSON.parse(String(data));
      told.push(event);
      const say = (result: object) => ws.send(JSON.stringify({ result: { contextId: "default", ...result } }));
      if (event.create) {
        ws.send(JSON.stringify({ type: "openrouter.session.started" }));
        say({ contextCreated: {}, status: { code: 0 } });
      }
      if (event.sendText) {
        if (mood === "breaks") return ws.close(1011);
        say({ audioChunk: { audioContent: Buffer.from(SOUND).toString("base64") } });
        if (mood === "dies") return ws.close(1011);
        say({ flushCompleted: {} });
      }
      if (event.closeContext) say({ contextClosed: {} });
    },
  },
});
const servers: { stop: (now?: boolean) => unknown }[] = [openrouter];
afterAll(() => servers.forEach((server) => server.stop(true)));
beforeEach(() => {
  [told, asked, sessions, mood] = [[], [], 0, "fine"];
});

async function open(lines: string[] = [], changes: Record<string, string> = {}) {
  const config = readConfig({
    DATA_FILE: ":memory:", SESSION_SECRET: "x".repeat(32), DEV_LOGIN: "true", OPENROUTER_API_KEY: "voice-key",
    OPENROUTER_URL: openrouter.url.origin, BANK_FOLDER: mkdtempSync(join(tmpdir(), "voice-")), ...changes,
  });
  const clock = { now: 1_000_000 };
  const mouth = new Mouth(config, () => clock.now);
  const server = Bun.serve({ port: 0, fetch: createApp(config, new Sessions(config), undefined, undefined, mouth, new Bank(config, lines, mouth)).fetch, websocket });
  servers.push(server);
  const { token } = (await (await fetch(`${server.url.origin}/v1/session`, { method: "POST", body: JSON.stringify({ dev: true }) })).json()) as { token: string };
  /** A phone on the line: what it heard so far and how it ended. */
  const line = (bearer = token) => {
    const socket = new WebSocket(`${server.url.origin.replace("http", "ws")}/v1/audio/live`, { headers: { authorization: `Bearer ${bearer}` } } as any);
    socket.binaryType = "arraybuffer";
    const heard: { start?: any; bytes: number; text: string } = { bytes: 0, text: "" };
    let hear = () => {};
    const first = new Promise<void>((resolve) => (hear = resolve));
    socket.onmessage = ({ data }) => {
      if (typeof data === "string") heard.start = JSON.parse(data);
      else {
        heard.bytes += data.byteLength;
        heard.text += Buffer.from(data).toString("latin1");
        hear();
      }
    };
    const over = new Promise<number>((resolve) => (socket.onclose = ({ code }) => resolve(code)));
    const ready = new Promise<void>((resolve) => (socket.onopen = () => resolve()));
    return { heard, first, over, ready, send: (data: object) => socket.send(JSON.stringify(data)), hang: () => socket.close() };
  };
  const say = (input: string, voice = "feminina") =>
    fetch(`${server.url.origin}/v1/audio/speech`, { method: "POST", headers: { authorization: `Bearer ${token}` }, body: JSON.stringify({ input, voice }) });
  return { line, say, clock, config };
}

test("it speaks before the answer is all there, in a single session", async () => {
  const { line } = await open();
  const phone = line();
  await phone.ready;
  phone.send({ voice: "livia" });
  phone.send({ text: "[warm, upbeat] Boa, 80 quilos é carga." });
  await phone.first;
  expect(phone.heard.start).toEqual({ by: "inworld", rate: 24_000 });
  phone.send({ text: "Dói <emphasis>quando</emphasis>?" });
  phone.send({ end: true });
  expect(await phone.over).toBe(1000);
  // Half a sample waits for its other half.
  expect(phone.heard.bytes).toBe(4_002);
  expect([sessions, asked.length]).toEqual([1, 0]);
  expect(told[0].create).toMatchObject({ voiceId: "Lívia", language: "pt-BR", audioConfig: { audioEncoding: "PCM", sampleRateHertz: 24_000 }, autoMode: true, autoModeStrategy: "SENTENCE_BOUNDARY" });
  expect(told.slice(1)).toEqual([
    { sendText: { text: "[say in a warm upbeat tone] Boa, 80 quilos é carga. " } }, { sendText: { text: "Dói QUANDO? " } }, { closeContext: {} },
  ]);
});

for (const trouble of ["refuses", "breaks"] as const) {
  test(`when Inworld ${trouble}, Fish Audio says all of it in one request, and goes on until nobody was heard for a while`, async () => {
    mood = trouble;
    const { line, say, clock } = await open(["Bora!"]);
    const phone = line();
    await phone.ready;
    for (const data of [{ voice: "masculina1" }, { text: "[warm] Boa." }, { text: "Dói quando?" }, { end: true }]) phone.send(data);
    expect(await phone.over).toBe(1000);
    expect(phone.heard).toMatchObject({ start: { by: "fish", rate: 44_100 }, text: "fish" });
    expect(asked.map((one) => one.input)).toEqual(["[warm] Boa. Dói quando?"]);

    // Even when Inworld is back, and our own lines too.
    mood = "fine";
    for (let minutes = 0; minutes < 60; minutes += 20) {
      clock.now += 20 * 60_000;
      expect((await say("Bora!", "masculina1")).headers.get("x-voice")).toBe("fish");
    }
    expect(sessions).toBe(1);
    clock.now += 31 * 60_000;
    expect((await say("Bora!", "masculina1")).headers.get("x-voice")).toBe("inworld");
  });
}

test("an answer that was half heard is not started over by somebody else", async () => {
  mood = "dies";
  const { line } = await open();
  const phone = line();
  await phone.ready;
  for (const data of [{ voice: "feminina" }, { text: "Boa." }, { end: true }]) phone.send(data);
  expect(await phone.over).toBe(4502);
  expect(asked).toEqual([]);
});

test("hanging up cuts it short, and nothing to say costs nothing", async () => {
  const { line } = await open();
  const phone = line();
  await phone.ready;
  phone.send({ voice: "feminina" });
  phone.send({ text: "Boa." });
  await phone.first;
  phone.hang();
  await phone.over;
  for (let i = 0; i < 50 && !told.at(-1).cancelContext; i++) await Bun.sleep(5);
  expect(told.at(-1)).toEqual({ cancelContext: {} });

  const quiet = line();
  await quiet.ready;
  quiet.send({ voice: "feminina" });
  quiet.send({ end: true });
  expect(await quiet.over).toBe(1000);
  expect([quiet.heard.bytes, asked.length]).toEqual([0, 0]);
});

test("the line takes a session, a voice of ours and no more than there is for a day", async () => {
  const { line } = await open([], { DAILY_SPEECH_CHARS: "10" });
  expect(await line("nobody").over).not.toBe(1000);
  for (const wrong of [{ text: "Oi" }, { voice: "Hana" }, { nothing: 1 }]) {
    const phone = line();
    await phone.ready;
    phone.send(wrong);
    expect(await phone.over).toBe(4400);
  }
  const phone = line();
  await phone.ready;
  phone.send({ voice: "feminina" });
  phone.send({ text: "Dez letras" });
  phone.send({ text: "E mais uma." });
  expect(await phone.over).toBe(4429);
});

test("our own lines are kept in the voice that says the rest", async () => {
  const { say, config } = await open(["[firm] Boa!"]);
  for (let i = 0; i < 2; i++) {
    const answer = await say("[firm] Boa!", "davi");
    expect([answer.headers.get("content-type"), answer.headers.get("x-voice")]).toEqual(["audio/pcm;rate=24000;channels=1", "inworld"]);
    expect((await answer.arrayBuffer()).byteLength).toBe(2_000);
  }
  expect(sessions).toBe(1);
  expect(readdirSync(join(config.BANK_FOLDER, "Davi"))).toHaveLength(1);
  // What the AI made up is not.
  const made = await say("Teu joelho melhorou?", "davi");
  expect(made.headers.get("x-voice")).toBe("inworld");
  await made.arrayBuffer();
  expect(readdirSync(config.BANK_FOLDER)).toEqual(["Davi"]);
});

test("the marks for Fish Audio turn into the ones Inworld takes", () => {
  expect(forInworld("[calm, slow, reassuring] Respira. [curious] Dói?")).toEqual({ text: "[say in a calm slow reassuring tone] Respira. [say in a curious tone] Dói?", mood: "[say in a curious tone]" });
  // The mood comes back after something was whispered in between, and also when it is from a piece before.
  expect(forInworld("Só <whisper>entre nós</whisper>, tá?", "[say in a warm tone]").text).toBe("Só [whisper] entre nós [say in a warm tone], tá?");
  expect(forInworld("Só <soft>isso</soft>.").text).toBe("Só [very quiet] isso [reset].");
  expect(forInworld("[break] <emphasis>72 quilos</emphasis>, né <b>?").text).toBe("72 QUILOS, né?");
  // It would sigh instead of sounding like it.
  expect(forInworld("[sigh] Bora").text).toBe("[say in a sigh tone] Bora");
});

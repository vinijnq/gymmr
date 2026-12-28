import { afterAll, beforeEach } from "bun:test";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createLocalJWKSet, exportJWK, generateKeyPair, SignJWT } from "jose";
import { createApp } from "../src/app";
import { readConfig } from "../src/config";
import { Sessions } from "../src/session";
import { Store } from "../src/store";

// --- Somebody to play OpenRouter: each answer is a list of tool calls, or what it says ---

export type Turn = [name: string, input: unknown][] | string | number | { status: number; headers: Record<string, string> };
/** 2027-01-04 is a Monday. */
export const MONDAY = "2027-01-04";
/** What the pretend model will answer, what it was asked, and what time it is. */
export const world = { turns: [] as Turn[], asked: [] as any[], hold: undefined as Promise<void> | undefined, clock: new Date(`${MONDAY}T12:00:00Z`) };

const openrouter = Bun.serve({
  port: 0,
  async fetch(request) {
    world.asked.push(await request.json());
    await world.hold;
    const turn = world.turns.shift();
    if (turn === undefined || typeof turn === "number") return new Response(null, { status: turn ?? 500 });
    if (typeof turn === "object" && "status" in turn) return new Response(null, turn);
    const events = [
      { choices: [{ delta: { content: "", reasoning: "pensando", reasoning_details: [{ type: "reasoning.text", text: "pensando", index: 0 }] } }] },
      // Arguments may come in pieces, and so does what it says.
      ...(typeof turn === "string" ? [turn.slice(0, 5), turn.slice(5)].map((content) => ({ choices: [{ delta: { content } }] })) : turn.flatMap(([name, input], index) => {
        const text = JSON.stringify(input);
        return [text.slice(0, 20), text.slice(20)].map((part, at) => ({
          choices: [{ delta: { tool_calls: [{ index, ...(!at && { id: `call${index}` }), function: { ...(!at && { name }), arguments: part } }] } }],
        }));
      })),
    ];
    return new Response([": OPENROUTER PROCESSING\n\n", ...events.map((event) => `data: ${JSON.stringify(event)}\n\n`), "data: [DONE]\n\n"].join(""));
  },
});
// It is shared by every file, so it stays up until the tests are over.
openrouter.unref();
const servers: ReturnType<typeof Bun.serve>[] = [];

/** Each file of tests calls this once: every test starts with nothing answered and nothing asked. */
export function fresh() {
  afterAll(() => servers.splice(0).forEach((server) => void server.stop(true)));
  beforeEach(() => {
    world.turns = [];
    world.asked = [];
    world.hold = undefined;
  });
}

const { publicKey, privateKey } = await generateKeyPair("RS256");
const keys = createLocalJWKSet({ keys: [{ ...(await exportJWK(publicKey)), alg: "RS256" }] });

/** What Google says about somebody who signs in. */
export const google = (who: string, claims: Record<string, unknown> = {}, audience = "gymmr") =>
  new SignJWT({ email: `${who}@example.com`, email_verified: true, ...claims }).setProtectedHeader({ alg: "RS256" }).setSubject(who)
    .setAudience(audience).setIssuer("https://accounts.google.com").setExpirationTime("1h").sign(privateKey);

export function start(changes: Record<string, string> = {}, store?: Store) {
  const config = readConfig({
    OPENROUTER_API_KEY: "key", SESSION_SECRET: "x".repeat(32), GOOGLE_WEB_CLIENT_ID: "gymmr", ALLOWED_EMAILS: "ana@example.com,bia@example.com",
    // Only one model, so that whatever fails is not asked again somewhere else.
    CHAT_MODEL: "particle-ai/particle-1:free", VISION_MODEL: "particle-ai/particle-1:free",
    OPENROUTER_URL: openrouter.url.origin, DATA_FILE: ":memory:", PUSH_FILE: join(mkdtempSync(join(tmpdir(), "push-")), "phones.json"), ...changes,
  });
  store ??= new Store(config.DATA_FILE);
  for (const id of ["ana", "bia", "admin"]) {
    if (config.ALLOWED_EMAILS.has(id + "@example.com")) store.accounts.accept("google:" + id, world.clock);
  }
  const app = createApp(config, new Sessions(config, keys), store, () => world.clock);
  const server = Bun.serve({ port: 0, idleTimeout: 60, fetch: app.fetch });
  servers.push(server);
  const url = server.url.origin;
  const as = async (who: string) => {
    const googleIdToken = await google(who);
    const { token } = (await (await fetch(`${url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken }) })).json()) as { token: string };
    return (method: string, path = "", body?: unknown, under = "training") =>
      fetch(`${url}/v1/${under}${path}`, { method, headers: { authorization: `Bearer ${token}` }, ...(body !== undefined && { body: JSON.stringify(body) }) });
  };
  return { url, as, coach: app.coach };
}

/** What came through a line that tells how something is going. */
export const steps = async (answer: Response) => (await answer.text()).split("\n").filter((line) => line.startsWith("data:")).map((line) => JSON.parse(line.slice(5)));

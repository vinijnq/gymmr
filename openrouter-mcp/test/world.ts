import { afterAll, beforeEach } from "bun:test";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StreamableHTTPClientTransport } from "@modelcontextprotocol/sdk/client/streamableHttp.js";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createApp } from "../src/app";
import { readConfig } from "../src/config";

export const CALLBACK = "https://claude.ai/api/mcp/auth_callback";
export const KEY = "sk-or-very-secret";
const random = () => randomBytes(24).toString("base64url");
export const sha = (text: string) => createHash("sha256").update(text).digest("base64url");
export const sound = (name: string) => Bun.file(join(import.meta.dir, "sounds", `${name}.mp3`));

const servers: ReturnType<typeof Bun.serve>[] = [];
const serve = (fetch: (request: Request) => Response | Promise<Response>) => {
  const server = Bun.serve({ port: 0, fetch });
  servers.push(server);
  return server.url.origin;
};

// --- Somebody to play the CRM, which answers the way packages/core/src/mcp/auth.ts of Venduá does ---

export const crm = {
  clients: new Map<string, string[]>(), codes: new Map<string, Record<string, string>>(), tokens: new Set<string>(),
  /** What it was asked for, and what it was given back. */
  asked: [] as URL[], revoked: [] as string[], down: false,
};
export const crmUrl: string = serve(async (request) => {
  const url = new URL(request.url);
  if (crm.down) return new Response(null, { status: 503 });
  if (url.pathname === "/oauth/register") {
    const { redirect_uris } = (await request.json()) as { redirect_uris: string[] };
    const client_id = `vmcp_cli_${random()}`;
    crm.clients.set(client_id, redirect_uris);
    return Response.json({ client_id }, { status: 201 });
  }
  if (url.pathname === "/oauth/authorize") {
    crm.asked.push(url);
    const asked = Object.fromEntries(url.searchParams);
    if (!crm.clients.get(asked.client_id!)?.includes(asked.redirect_uri!)) return Response.json({ error: "invalid_client" }, { status: 400 });
    return asked.code_challenge_method === "S256" && asked.code_challenge?.length === 43 ? new Response("<form>") : new Response(null, { status: 302 });
  }
  const form = Object.fromEntries(new URLSearchParams(await request.text()));
  if (url.pathname === "/oauth/revoke") {
    crm.revoked.push(form.token!);
    crm.tokens.delete(form.token!);
    return Response.json({ ok: true });
  }
  const code = crm.codes.get(form.code!);
  crm.codes.delete(form.code!);
  if (!code || code.client_id !== form.client_id || code.redirect_uri !== form.redirect_uri || code.code_challenge !== sha(form.code_verifier!) || code.resource !== form.resource) {
    return Response.json({ error: "invalid_grant" }, { status: 400 });
  }
  const access_token = `vmcp_at_${random()}`;
  crm.tokens.add(access_token);
  return Response.json({ access_token, token_type: "Bearer", expires_in: 3600, refresh_token: `vmcp_rt_${random()}` });
});

/** What the CRM does when the person signs in and presses yes, or no. */
export function atTheCrm(page: string, yes = true): string {
  const asked = Object.fromEntries(new URL(page).searchParams) as Record<string, string>;
  const back = new URL(asked.redirect_uri!);
  if (yes) {
    const code = random();
    crm.codes.set(code, asked);
    back.searchParams.set("code", code);
  } else back.searchParams.set("error", "access_denied");
  back.searchParams.set("state", asked.state!);
  back.searchParams.set("iss", crmUrl);
  return back.toString();
}

// --- Somebody to play OpenRouter ---

const model = (id: string, out: string[], price: string, more: object = {}) => ({
  id, name: id, description: "", created: 1, context_length: 1000, supported_parameters: [], supported_voices: null,
  architecture: { input_modalities: ["text"], output_modalities: out }, pricing: { prompt: price, completion: price }, ...more,
});
export const MODELS = [
  model("fish-audio/s3-pro:free", ["speech"], "0", { supported_voices: ["a"] }), model("fish-audio/s3-pro", ["speech"], "0.000015"),
  model("acme/chat:free", ["text"], "0", { created: 5 }), model("acme/chat", ["text"], "0.001", { architecture: { input_modalities: ["text", "image", "file"], output_modalities: ["text"] } }),
  // It says it is free, and is not.
  model("acme/trick:free", ["text"], "0", { pricing: { prompt: "0", completion: "0", request: "0.01" } }),
  model("acme/draw", ["image", "text"], "0.0001"), model("acme/film", ["video"], "0"), model("acme/hear:free", ["transcription"], "0"),
  model("acme/sing", ["audio", "text"], "0.0001"), model("acme/embed:free", ["embeddings"], "0"), model("acme/rank:free", ["rerank"], "0"), model("acme/judge:free", ["decisions"], "0"),
];

type Asked = { path: string; body: any; key: string | null };
export const router = { asked: [] as Asked[], answers: {} as Record<string, (asked: Asked, times: number) => Response | Promise<Response>>, calls: () => router.asked.filter(({ body }) => body) };
const openrouterUrl = serve(async (request) => {
  const url = new URL(request.url);
  const path = url.pathname.replace("/api/v1/", "") + url.search;
  const asked: Asked = { path, body: request.method === "POST" ? await request.json() : null, key: request.headers.get("authorization") };
  router.asked.push(asked);
  const answer = router.answers[path] ?? router.answers[path.split("?")[0]!];
  if (answer) return answer(asked, router.asked.filter((one) => one.path === path).length);
  if (path.startsWith("models?")) return Response.json({ data: MODELS });
  return Response.json({ error: { code: 404, message: `nothing at ${path}` } }, { status: 404 });
});

// Those two are shared by every file, so they stay up until the tests are over.
servers.splice(0).forEach((server) => server.unref());

/** Each file of tests calls this once: every test starts with nothing asked and nothing to answer. */
export function fresh() {
  afterAll(() => servers.splice(0).forEach((server) => void server.stop(true)));
  beforeEach(() => {
    Object.assign(crm, { asked: [], revoked: [], down: false });
    Object.assign(router, { asked: [], answers: {} });
  });
}

// --- The server, and somebody to play Claude ---

export const folder = () => mkdtempSync(join(tmpdir(), "mcp-"));

export function start(changes: Record<string, string> = {}) {
  let app: ReturnType<typeof createApp> | undefined;
  const origin = serve((request) => app!.fetch(request));
  const config = readConfig({ PUBLIC_URL: origin, CRM_URL: crmUrl, OPENROUTER_URL: openrouterUrl, OPENROUTER_API_KEY: KEY, SESSION_SECRET: "x".repeat(32), DATA: folder(), ...changes });
  app = createApp(config);
  app.openrouter.pace = { video: 5, cost: [1, 1] };
  app.runner.waits = [5, 5];
  return { origin, app, config };
}

const form = (values: Record<string, string>) => ({ method: "POST", body: new URLSearchParams(values) });
export const token = (origin: string, values: Record<string, string>) => fetch(`${origin}/oauth/token`, form(values));

/** Goes as far as the page of the CRM, in a browser that keeps its cookie. */
export async function leave(origin: string, changes: Record<string, string> = {}) {
  const registered = await fetch(`${origin}/oauth/register`, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ client_name: "Claude", redirect_uris: [CALLBACK] }) });
  const { client_id: client } = (await registered.json()) as { client_id: string };
  const verifier = random() + random();
  const page = await fetch(`${origin}/oauth/authorize?${new URLSearchParams({
    response_type: "code", client_id: client, redirect_uri: CALLBACK, state: "s1", code_challenge: sha(verifier), code_challenge_method: "S256", resource: `${origin}/mcp`, ...changes,
  })}`, { redirect: "manual" });
  return { client, verifier, page, there: page.headers.get("location") ?? "", cookie: page.headers.get("set-cookie")?.split(";")[0] ?? "" };
}
export const comeBack = (url: string, cookie: string) => fetch(url, { redirect: "manual", headers: { cookie } });

export async function signIn(origin: string) {
  const { client, verifier, there, cookie } = await leave(origin);
  const back = new URL((await comeBack(atTheCrm(there), cookie)).headers.get("location")!);
  const code = back.searchParams.get("code")!;
  const exchange = { grant_type: "authorization_code", code, redirect_uri: CALLBACK, client_id: client, code_verifier: verifier };
  const tokens = (await (await token(origin, exchange)).json()) as { access_token: string; refresh_token: string; expires_in: number };
  return { back, exchange, ...tokens };
}

/** The tools, called by the real MCP client. Each answers what Claude would read. */
export async function claude(origin: string) {
  const { access_token } = await signIn(origin);
  const client = new Client({ name: "test", version: "1" });
  await client.connect(new StreamableHTTPClientTransport(new URL(`${origin}/mcp`), { requestInit: { headers: { authorization: `Bearer ${access_token}` } } }));
  const call = async (name: string, input: Record<string, unknown> = {}): Promise<any> => {
    const { content, isError } = (await client.callTool({ name, arguments: input })) as { content: { text: string }[]; isError?: boolean };
    return isError ? { erro: content[0]!.text } : JSON.parse(content[0]!.text);
  };
  /** Makes tasks and waits for them. */
  const run = async (...tarefas: Record<string, unknown>[]) => {
    const made = await call("criar_tarefas", { tarefas });
    if (made.erro) return made;
    return (await call("ver_tarefas", { ids: made.tarefas.map(({ id }: { id: string }) => id) })).tarefas;
  };
  return { client, call, run };
}

import { WebStandardStreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/webStandardStreamableHttp.js";
import { type Context, Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import type { Config } from "./config";
import { extensionOf, typeOf } from "./media";
import { OAuth } from "./oauth";
import { OpenRouter } from "./openrouter";
import { Runner } from "./runner";
import { Signer, Store } from "./store";
import { Links, toolsFor } from "./tools";

const MOST_UPLOAD = 25 * 1024 * 1024;

export function createApp(config: Config, store = new Store(config.DATA)) {
  const signer = new Signer(config.SESSION_SECRET);
  const openrouter = new OpenRouter(config, store);
  const runner = new Runner(config, store, openrouter);
  const links = new Links(config.PUBLIC_URL, signer);
  const oauth = new OAuth(config, store, signer);
  const makeServer = toolsFor({ config, store, openrouter, runner, links });

  const app = new Hono();
  app.onError((error, c) => {
    // Never the whole address, which for a file is a key to it.
    console.error(`${c.req.method} /${c.req.path.split("/")[1]} ${error.name}`);
    return c.text("Deu erro no servidor.", 500);
  });
  app.use(async (c, next) => {
    await next();
    c.header("x-content-type-options", "nosniff");
    c.header("x-robots-tag", "noindex");
    c.header("referrer-policy", "no-referrer");
  });
  app.get("/health", (c) => c.text("ok"));
  app.route("/", oauth.routes());

  app.use("/mcp", async (c, next) => {
    const header = c.req.header("authorization");
    if (oauth.allows(header)) return next();
    c.header("www-authenticate", oauth.challenge(!!header));
    return c.json({ error: "unauthorized" }, 401);
  });
  app.post("/mcp", bodyLimit({ maxSize: 25 * 1024 * 1024 }), async (c) => {
    // Nothing is kept between one request and the next, so each has a server and a transport to itself.
    const transport = new WebStandardStreamableHTTPServerTransport({ enableJsonResponse: true });
    const server = makeServer();
    await server.connect(transport);
    try {
      return await transport.handleRequest(c.req.raw);
    } finally {
      await server.close();
    }
  });
  app.all("/mcp", (c) => c.text("", 405, { allow: "POST" }));

  const file = (c: Context) => {
    const name = links.read("arquivos", c.req.param("last")!);
    const found = name && store.file(name);
    if (!found) return c.text("Esse link venceu ou não existe. Pede um novo no Claude.", 404);
    const headers: Record<string, string> = {
      "content-type": typeOf(extensionOf(name)), "accept-ranges": "bytes", "cache-control": "private, no-store",
      // A drawing in SVG can have code in it, which has no business running here.
      "content-security-policy": "sandbox; default-src 'none'; style-src 'unsafe-inline'; img-src data:; media-src 'self'",
    };
    // Phones only play a sound from a server that can give them a part of it.
    const [, first, last] = /^bytes=(\d*)-(\d*)$/.exec(c.req.header("range") ?? "") ?? [];
    if (!first && !last) return c.body(found.stream(), 200, { ...headers, "content-length": String(found.size) });
    const start = first ? Number(first) : Math.max(0, found.size - Number(last));
    const end = first && last ? Math.min(Number(last), found.size - 1) : found.size - 1;
    if (start > end) return c.body(null, 416, { "content-range": `bytes */${found.size}` });
    return c.body(found.slice(start, end + 1).stream(), 206, { ...headers, "content-range": `bytes ${start}-${end}/${found.size}`, "content-length": String(end - start + 1) });
  };
  app.get("/arquivos/:last", file);

  app.put("/envios/:last", bodyLimit({ maxSize: MOST_UPLOAD, onError: (c) => c.text("O arquivo passa de 25 MB.", 413) }), async (c) => {
    const name = links.read("envios", c.req.param("last"));
    if (!name || store.file(name)) return c.text("Esse endereço de envio venceu ou já foi usado. Pede outro com enviar_arquivo.", 404);
    const bytes = await c.req.arrayBuffer();
    if (!bytes.byteLength) return c.text("O arquivo veio vazio.", 400);
    await Bun.write(store.path(name), bytes);
    return c.json({ arquivo: links.file(name).url });
  });

  return Object.assign(app, { runner, openrouter, store });
}

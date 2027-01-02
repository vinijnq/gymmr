import { createHash } from "node:crypto";
import { type Context, Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { deleteCookie, getCookie, setCookie } from "hono/cookie";
import type { Config } from "./config";
import { random, type Signer, type Store } from "./store";

const MINUTE = 60_000;
const ACCESS_MS = 60 * MINUTE;
const REFRESH_MS = 90 * 24 * 60 * MINUTE;
const CODE_MS = 5 * MINUTE;
const LOGIN_MS = 15 * MINUTE;
/** Claude waits ten seconds for anything about signing in. */
const CRM_MS = 8_000;
/** The same answer may be lost on the way and asked for again. After this, an old token in use is a stolen one. */
const REPEAT_MS = MINUTE;
const COOKIE = "__Host-login";

const hash = (text: string) => createHash("sha256").update(text).digest("base64url");

/** What Claude asked for, which waits in the person's own browser while they are at the CRM. */
type Login = { redirect: string; client: string; challenge: string; state?: string; ours: string; verifier: string; until: number };

/**
 * Who may use the tools. Claude sees an OAuth server here, which sends the person to sign in at Venduá's CRM, as one
 * more client of it. Nothing of the CRM is ever read: the token it gives is only proof that they got in, is made out
 * to this server, which the CRM itself then refuses, and is given back at once.
 */
export class OAuth {
  readonly resource: string;
  private readonly callback: string;

  constructor(private readonly config: Config, private readonly store: Store, private readonly signer: Signer) {
    this.resource = `${config.PUBLIC_URL}/mcp`;
    this.callback = `${config.PUBLIC_URL}/oauth/callback`;
  }

  /** Whether a request to the tools brings a token that is still good. */
  allows(header: string | undefined): boolean {
    const token = /^Bearer (\S+)$/i.exec(header ?? "")?.[1];
    return !!token && !!this.store.db.query("SELECT 1 FROM session WHERE access = ? AND access_until > ?").get(this.signer.sign("access", token), Date.now());
  }

  readonly challenge = (given: boolean) =>
    `Bearer resource_metadata="${this.config.PUBLIC_URL}/.well-known/oauth-protected-resource/mcp"${given ? ', error="invalid_token"' : ""}`;

  routes() {
    const { PUBLIC_URL, REDIRECT_URIS } = this.config;
    const app = new Hono();
    app.use("/oauth/*", bodyLimit({ maxSize: 64 * 1024 }));
    app.use("/oauth/*", async (c, next) => {
      await next();
      c.header("cache-control", "no-store");
    });

    const resource = (c: Context) => c.json({ resource: this.resource, authorization_servers: [PUBLIC_URL], bearer_methods_supported: ["header"], resource_name: "OpenRouter" });
    app.get("/.well-known/oauth-protected-resource", resource);
    app.get("/.well-known/oauth-protected-resource/mcp", resource);
    app.get("/.well-known/oauth-authorization-server", (c) => c.json({
      issuer: PUBLIC_URL,
      authorization_endpoint: `${PUBLIC_URL}/oauth/authorize`,
      token_endpoint: `${PUBLIC_URL}/oauth/token`,
      registration_endpoint: `${PUBLIC_URL}/oauth/register`,
      response_types_supported: ["code"],
      grant_types_supported: ["authorization_code", "refresh_token"],
      token_endpoint_auth_methods_supported: ["none"],
      code_challenge_methods_supported: ["S256"],
      authorization_response_iss_parameter_supported: true,
    }));

    // Anybody may register, and it is worth nothing by itself: people are only ever sent back to the addresses in the
    // settings. The name is the registration, signed, so there is nothing to store.
    app.post("/oauth/register", async (c) => {
      const body: any = await c.req.json().catch(() => null);
      const redirects: unknown = body?.redirect_uris;
      if (!Array.isArray(redirects) || !redirects.length || !redirects.every((uri) => REDIRECT_URIS.includes(uri))) {
        return c.json({ error: "invalid_redirect_uri", error_description: "this server only signs in Claude" }, 400);
      }
      return c.json({
        client_id: this.signer.seal("client", { redirects, at: Date.now() }),
        client_id_issued_at: Math.floor(Date.now() / 1000),
        client_name: typeof body.client_name === "string" ? body.client_name.slice(0, 200) : "Claude",
        redirect_uris: redirects,
        grant_types: ["authorization_code", "refresh_token"],
        response_types: ["code"],
        token_endpoint_auth_method: "none",
      }, 201);
    });

    app.get("/oauth/authorize", async (c) => {
      const asked = c.req.query();
      const client = this.signer.open<{ redirects: string[] }>("client", asked.client_id ?? "");
      const redirect = asked.redirect_uri ?? "";
      if (!client) return c.text("Esse pedido de login não é daqui, ou é antigo. Tira o conector do Claude e conecta de novo.", 400);
      if (!client.redirects.includes(redirect) || !REDIRECT_URIS.includes(redirect)) return c.text("Esse login voltaria pra um endereço que não é do Claude.", 400);
      const no = (error: string) => c.redirect(this.back(redirect, { error, state: asked.state }));
      if (asked.response_type !== "code") return no("unsupported_response_type");
      if (asked.code_challenge_method !== "S256" || !/^[\w-]{43}$/.test(asked.code_challenge ?? "")) return no("invalid_request");
      if (asked.resource && asked.resource.replace(/\/$/, "") !== this.resource && asked.resource.replace(/\/$/, "") !== PUBLIC_URL) return no("invalid_target");
      // It has to fit in a cookie.
      if ((asked.state?.length ?? 0) > 1000) return no("invalid_request");

      const login: Login = {
        redirect, client: hash(asked.client_id!), challenge: asked.code_challenge!, state: asked.state,
        ours: random(), verifier: random(), until: Date.now() + LOGIN_MS,
      };
      const there = await this.crm(login);
      if (!there) return c.text("Não consegui falar com o CRM da Venduá pra fazer o login. Tenta de novo daqui a pouco.", 502);
      // Whoever comes back has to be in the browser that left, so nobody can finish a login that somebody else started.
      setCookie(c, COOKIE, this.signer.seal("login", login), { httpOnly: true, secure: true, sameSite: "Lax", path: "/", maxAge: LOGIN_MS / 1000 });
      return c.redirect(there);
    });

    app.get("/oauth/callback", async (c) => {
      const login = this.signer.open<Login>("login", getCookie(c, COOKIE) ?? "");
      const { state, code, error, iss } = c.req.query();
      if (!login || login.until < Date.now() || !state || hash(state) !== hash(login.ours)) return c.text("Esse login venceu ou começou em outro navegador. Conecta de novo pelo Claude.", 400);
      deleteCookie(c, COOKIE, { path: "/", secure: true });
      const no = (why: string) => c.redirect(this.back(login.redirect, { error: why, state: login.state }));
      if (iss !== this.config.CRM_URL) return no("server_error");
      if (error || !code) return no("access_denied");
      if (!(await this.proven(code, login.verifier))) return no("access_denied");

      const ours = random();
      this.store.db.query("INSERT INTO code (hash, redirect, client, challenge, until) VALUES (?, ?, ?, ?, ?)")
        .run(this.signer.sign("code", ours), login.redirect, login.client, login.challenge, Date.now() + CODE_MS);
      console.log("login through the CRM");
      return c.redirect(this.back(login.redirect, { code: ours, state: login.state }));
    });

    app.post("/oauth/token", async (c) => {
      const form = Object.fromEntries(new URLSearchParams(await c.req.text()));
      c.header("pragma", "no-cache");
      const no = (error: string) => c.json({ error }, 400);
      if (form.grant_type === "authorization_code") {
        // It is gone once it is used, whatever comes next.
        const code = this.store.db.query<{ redirect: string; client: string; challenge: string }, [string, number]>("DELETE FROM code WHERE hash = ? AND until > ? RETURNING redirect, client, challenge")
          .get(this.signer.sign("code", form.code ?? ""), Date.now());
        if (!code || code.redirect !== form.redirect_uri || code.client !== hash(form.client_id ?? "") || code.challenge !== hash(form.code_verifier ?? "")) return no("invalid_grant");
        return c.json(this.issue());
      }
      if (form.grant_type === "refresh_token") {
        const tokens = this.refresh(form.refresh_token ?? "");
        return tokens ? c.json(tokens) : no("invalid_grant");
      }
      return no("unsupported_grant_type");
    });
    return app;
  }

  private back(redirect: string, more: Record<string, string | undefined>) {
    const url = new URL(redirect);
    for (const [name, value] of Object.entries({ ...more, iss: this.config.PUBLIC_URL })) if (value !== undefined) url.searchParams.set(name, value);
    return url.toString();
  }

  // --- Tokens ---

  /** New tokens, for a new login or in place of the ones of [id]. Only what they sign to is stored. */
  private issue(id = random(9), previous: string | null = null) {
    const [access, refresh, now] = [random(), random(), Date.now()];
    this.store.db.query(`INSERT OR REPLACE INTO session (id, access, access_until, refresh, refresh_until, previous, rotated) VALUES (?, ?, ?, ?, ?, ?, ?)`)
      .run(id, this.signer.sign("access", access), now + ACCESS_MS, this.signer.sign("refresh", refresh), now + REFRESH_MS, previous, now);
    return { access_token: access, token_type: "Bearer", expires_in: ACCESS_MS / 1000, refresh_token: refresh };
  }

  private refresh(token: string) {
    const given = this.signer.sign("refresh", token);
    const session = this.store.db.query<{ id: string; refresh: string; rotated: number }, [string, string, number]>(
      "SELECT id, refresh, rotated FROM session WHERE (refresh = ? OR previous = ?) AND refresh_until > ?").get(given, given, Date.now());
    if (!session) return null;
    if (session.refresh === given || Date.now() - session.rotated < REPEAT_MS) return this.issue(session.id, given);
    this.store.db.query("DELETE FROM session WHERE id = ?").run(session.id);
    console.warn("a refresh token was used twice, so that login is over");
    return null;
  }

  // --- The CRM ---

  private ask(path: string, init: RequestInit = {}) {
    return fetch(`${this.config.CRM_URL}${path}`, { ...init, redirect: "manual", signal: AbortSignal.timeout(CRM_MS) });
  }

  /** The CRM's own page to sign in and say yes, or null if it does not answer. */
  private async crm(login: Login): Promise<string | null> {
    try {
      const known = this.store.db.query<{ client: string }, [string, string]>("SELECT client FROM crm_client WHERE crm = ? AND callback = ?").get(this.config.CRM_URL, this.callback)?.client;
      for (const client of [known, undefined]) {
        const url = this.page(client ?? (await this.register()), login);
        const page = await this.ask(url);
        await page.body?.cancel();
        if (page.ok) return this.config.CRM_URL + url;
        // Cleaning up the CRM forgets its clients, and then this one has to introduce itself again.
        if (!client || page.status !== 400) throw new Error(`the page answered ${page.status}`);
      }
    } catch (error) {
      console.error(`crm ${(error as Error).message}`);
    }
    return null;
  }

  private page(client: string, { ours, verifier }: Login) {
    return `/oauth/authorize?${new URLSearchParams({
      response_type: "code", client_id: client, redirect_uri: this.callback, state: ours, code_challenge: hash(verifier), code_challenge_method: "S256",
      // The least it has, and for this address, so that the CRM itself does not take the token.
      scope: "crm:read", resource: this.resource,
    })}`;
  }

  private async register(): Promise<string> {
    const answer = await this.ask("/oauth/register", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ client_name: `OpenRouter no Claude (${new URL(this.callback).host})`, redirect_uris: [this.callback], token_endpoint_auth_method: "none" }),
    });
    if (!answer.ok) throw new Error(`registering answered ${answer.status}`);
    const { client_id } = (await answer.json()) as { client_id: string };
    this.store.db.query("INSERT OR REPLACE INTO crm_client (crm, callback, client) VALUES (?, ?, ?)").run(this.config.CRM_URL, this.callback, client_id);
    return client_id;
  }

  /** Whether the CRM says that whoever came back did sign in. */
  private async proven(code: string, verifier: string): Promise<boolean> {
    try {
      const { client } = this.store.db.query<{ client: string }, [string, string]>("SELECT client FROM crm_client WHERE crm = ? AND callback = ?").get(this.config.CRM_URL, this.callback)!;
      const answer = await this.ask("/oauth/token", { method: "POST", body: new URLSearchParams({ grant_type: "authorization_code", code, code_verifier: verifier, redirect_uri: this.callback, client_id: client, resource: this.resource }) });
      const { access_token: token } = (await answer.json()) as { access_token?: string };
      if (!answer.ok || !token) throw new Error(`the token answered ${answer.status}`);
      // It did what it was for.
      await this.ask("/oauth/revoke", { method: "POST", body: new URLSearchParams({ token }) }).catch((error: Error) => console.warn(`crm did not take the token back: ${error.name}`));
      return true;
    } catch (error) {
      console.error(`crm ${(error as Error).message}`);
      return false;
    }
  }
}

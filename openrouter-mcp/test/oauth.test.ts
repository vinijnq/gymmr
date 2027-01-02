import { expect, test } from "bun:test";
import { atTheCrm, CALLBACK, comeBack, crm, fresh, leave, signIn, start, token } from "./world";

fresh();

const ping = (origin: string, access?: string) => fetch(`${origin}/mcp`, {
  method: "POST", body: JSON.stringify({ jsonrpc: "2.0", id: 1, method: "ping" }),
  headers: { "content-type": "application/json", accept: "application/json, text/event-stream", ...(access && { authorization: `Bearer ${access}` }) },
});

test("without a login it says where to get one, the way Claude looks for it", async () => {
  const { origin } = start();
  const refused = await ping(origin);
  expect(refused.status).toBe(401);
  const metadata = /resource_metadata="([^"]+)"/.exec(refused.headers.get("www-authenticate")!)![1]!;
  const resource: any = await (await fetch(metadata)).json();
  expect(resource).toMatchObject({ resource: `${origin}/mcp`, authorization_servers: [origin] });
  const server: any = await (await fetch(`${resource.authorization_servers[0]}/.well-known/oauth-authorization-server`)).json();
  expect(server).toMatchObject({ issuer: origin, code_challenge_methods_supported: ["S256"], token_endpoint_auth_methods_supported: ["none"], registration_endpoint: `${origin}/oauth/register` });
});

test("signing in at the CRM opens the tools, and nothing of the CRM stays here", async () => {
  const { origin, config } = start();
  const { back, access_token, expires_in } = await signIn(origin);
  expect(back.origin + back.pathname).toBe(CALLBACK);
  expect(Object.fromEntries(back.searchParams)).toMatchObject({ state: "s1", iss: origin });
  expect(expires_in).toBe(3600);
  expect((await ping(origin, access_token)).status).toBe(200);
  // The least there is, made out to this server, and given back.
  expect(crm.asked[0]!.searchParams.get("scope")).toBe("crm:read");
  expect(crm.asked[0]!.searchParams.get("resource")).toBe(`${origin}/mcp`);
  expect(crm.tokens.size).toBe(0);
  const files = await Promise.all(["mcp.db", "mcp.db-wal"].map((name) => Bun.file(`${config.DATA}/${name}`).text()));
  for (const secret of ["vmcp_at_", "vmcp_rt_", access_token]) expect(files.join("")).not.toContain(secret);
});

test("only people who get in at the CRM get in here", async () => {
  const { origin } = start();
  const { there, cookie } = await leave(origin);
  const denied = new URL((await comeBack(atTheCrm(there, false), cookie)).headers.get("location")!);
  expect(denied.searchParams.get("error")).toBe("access_denied");
  expect(denied.searchParams.has("code")).toBe(false);

  const again = await leave(origin);
  const forged = new URL(atTheCrm(again.there));
  forged.searchParams.set("code", "made-up");
  expect(new URL((await comeBack(forged.toString(), again.cookie)).headers.get("location")!).searchParams.get("error")).toBe("access_denied");

  const other = await leave(origin);
  const elsewhere = new URL(atTheCrm(other.there));
  elsewhere.searchParams.set("iss", "https://evil.example");
  expect(new URL((await comeBack(elsewhere.toString(), other.cookie)).headers.get("location")!).searchParams.get("error")).toBe("server_error");
});

test("a login ends in the browser it started in", async () => {
  const { origin } = start();
  const mine = await leave(origin);
  const theirs = await leave(origin);
  const back = atTheCrm(mine.there);
  expect((await comeBack(back, "")).status).toBe(400);
  expect((await comeBack(back, theirs.cookie)).status).toBe(400);
  expect((await comeBack(back, mine.cookie.slice(0, -2) + "xx")).status).toBe(400);
  expect((await comeBack(back, mine.cookie)).status).toBe(302);
});

test("nobody is sent anywhere that is not Claude", async () => {
  const { origin } = start();
  const register = (redirect_uris: string[]) => fetch(`${origin}/oauth/register`, { method: "POST", body: JSON.stringify({ redirect_uris }) });
  expect((await register(["https://evil.example/cb"])).status).toBe(400);
  expect((await register([CALLBACK, "https://evil.example/cb"])).status).toBe(400);
  expect((await register([])).status).toBe(400);
  expect((await leave(origin, { redirect_uri: "https://evil.example/cb" })).page.status).toBe(400);
  expect((await leave(origin, { client_id: "made.up" })).page.status).toBe(400);
  for (const wrong of [{ code_challenge_method: "plain" }, { response_type: "token" }, { resource: "https://other.example/mcp" }] as Record<string, string>[]) {
    const { there } = await leave(origin, wrong);
    expect(there).toStartWith(`${CALLBACK}?error=`);
  }
});

test("a code works once, for whoever asked for it", async () => {
  const { origin } = start();
  const { exchange } = await signIn(origin);
  expect(await (await token(origin, exchange)).json()).toEqual({ error: "invalid_grant" });
  for (const wrong of [{ code_verifier: "x".repeat(43) }, { client_id: "other" }, { redirect_uri: "https://claude.ai/other" }]) {
    const { client, verifier, there, cookie } = await leave(origin);
    const code = new URL((await comeBack(atTheCrm(there), cookie)).headers.get("location")!).searchParams.get("code")!;
    const answer = await token(origin, { grant_type: "authorization_code", code, redirect_uri: CALLBACK, client_id: client, code_verifier: verifier, ...wrong });
    expect([answer.status, await answer.json()]).toEqual([400, { error: "invalid_grant" }]);
  }
});

test("tokens are renewed, and an old one in use again ends the login", async () => {
  const { origin, app } = start();
  const first = await signIn(origin);
  const renew = async (refresh_token: string) => {
    const answer = await token(origin, { grant_type: "refresh_token", refresh_token });
    return { status: answer.status, ...((await answer.json()) as any) };
  };
  const second = await renew(first.refresh_token);
  expect((await ping(origin, second.access_token)).status).toBe(200);
  expect((await ping(origin, first.access_token)).status).toBe(401);
  // The answer was lost on the way, so it asks again.
  const third = await renew(first.refresh_token);
  expect(third.status).toBe(200);
  app.store.db.run("UPDATE session SET rotated = 0");
  expect(await renew(first.refresh_token)).toEqual({ status: 400, error: "invalid_grant" });
  expect((await ping(origin, third.access_token)).status).toBe(401);
  expect(await renew(third.refresh_token)).toEqual({ status: 400, error: "invalid_grant" });
});

test("a token is over when its time is", async () => {
  const { origin, app } = start();
  const { access_token, refresh_token } = await signIn(origin);
  app.store.db.run("UPDATE session SET access_until = 1");
  const refused = await ping(origin, access_token);
  expect(refused.status).toBe(401);
  expect(refused.headers.get("www-authenticate")).toContain('error="invalid_token"');
  app.store.db.run("UPDATE session SET refresh_until = 1");
  expect((await token(origin, { grant_type: "refresh_token", refresh_token })).status).toBe(400);
});

test("it introduces itself to the CRM once, and again if the CRM forgets", async () => {
  const { origin } = start();
  const before = crm.clients.size;
  await signIn(origin);
  await signIn(origin);
  expect(crm.clients.size).toBe(before + 1);
  crm.clients.clear();
  await signIn(origin);
  expect(crm.clients.size).toBe(1);
});

test("with the CRM down it says so", async () => {
  const { origin } = start();
  crm.down = true;
  const { page } = await leave(origin);
  expect([page.status, await page.text()]).toEqual([502, expect.stringContaining("CRM")]);
});

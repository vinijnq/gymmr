import { legal } from "../src/legal";
const consent = { version: legal.version, terms: true, health: true, ai: true };
import { Database } from "bun:sqlite";
import { expect, spyOn, test } from "bun:test";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { addDays, NOTICE } from "../src/data";
import { progress } from "../src/mine";
import { plans } from "../src/plans";
import { Store } from "../src/store";
import { website } from "../src/website";
import { fresh, google, MONDAY, start, world } from "./world";

fresh();

const ADMIN = { ALLOWED_EMAILS: "admin@example.com" };
const OURS = { "content-type": "application/json", "sec-fetch-site": "same-origin" };
const cookiesOf = (answer: Response) => Object.fromEntries(answer.headers.getSetCookie().map((line) => line.split(";")[0]!.split("=") as [string, string]));
const jar = (cookies: Record<string, string>) => Object.entries(cookies).map(([name, value]) => `${name}=${value}`).join("; ");

type Call = (method: string, path: string, body?: unknown) => Promise<Response>;

/** The site, with a way to sign in as a browser does. */
function site(store = new Store(":memory:"), changes: Record<string, string> = ADMIN) {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const server = start(changes, store);
  const api = `${server.url}/painel/api`;
  const send = (path: string, method: string, headers: Record<string, string>, body?: unknown) =>
    fetch(api + path, { method, headers, ...(body !== undefined && { body: JSON.stringify(body) }) });
  /** @param claims what is different in what Google says. */
  async function login(who: string, claims: Record<string, unknown> = {}, audience?: string, signup?: boolean) {
    const page = await send("/login", "GET", {});
    const { nonce } = (await page.json()) as { nonce: string };
    const cookie = jar(cookiesOf(page));
    const credential = await google(who, { nonce, ...claims }, audience);
    return { answer: await send("/login", "POST", { ...OURS, cookie }, { credential, signup }), cookie, credential };
  }
  async function enter(who: string, signup?: boolean): Promise<Call & { cookie: string }> {
    const { answer } = await login(who, {}, undefined, signup);
    expect(answer.status).toBe(200);
    const cookie = `__Host-gymmr=${cookiesOf(answer)["__Host-gymmr"]}`;
    if (signup) expect((await send("/account", "POST", { ...OURS, cookie }, consent)).status).toBe(200);
    return Object.assign((method: string, path: string, body?: unknown) => send(path, method, { ...OURS, cookie }, body), { cookie });
  }
  /** The app with a session of its own, saying its version as it does since there are accounts. */
  const phone = async (who: string) => {
    const opened = await fetch(`${server.url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken: await google(who) }) });
    const { token } = (await opened.json()) as { token: string };
    return (method: string, path: string, body?: unknown, headers: Record<string, string> = { "x-app": "200" }) =>
      fetch(`${server.url}/v1${path}`, { method, headers: { ...headers, authorization: `Bearer ${token}` }, ...(body !== undefined && { body: JSON.stringify(body) }) });
  };
  return { ...server, store, gyms: store.gyms, send, login, enter, phone };
}

/** Somebody who signed up, on the plan they chose or on none. */
const sign = (store: Store, who: string, plan: string | null = null) => {
  store.accounts.accept(`google:${who}`, world.clock);
  store.accounts.create({ person: `google:${who}`, email: `${who}@example.com` });
  store.accounts.choose(`google:${who}`, plan);
};

/** Two gyms that have nothing to do with each other. Everybody in Atlas has signed up, and nobody in Vila. */
function two() {
  const all = site();
  const { gyms } = all;
  const atlas = gyms.create("Atlas", "dona@example.com");
  const vila = gyms.create("Vila", "marcos@example.com");
  gyms.enroll(atlas, ["ana@example.com", "bia@example.com"]);
  gyms.enroll(vila, ["caio@example.com"]);
  for (const who of ["ana", "bia"]) sign(all.store, who);
  const student = (gym: string, who: string) => gyms.students(gym).find(({ email }) => email === `${who}@example.com`)!;
  return { ...all, atlas, vila, student };
}

const json = async <T = any>(answer: Promise<Response>) => (await (await answer).json()) as T;
const status = async (answer: Promise<Response>) => (await answer).status;

const day = (id: string, date: string, kg: number) => ({
  id, workout: null, week: MONDAY, day: date, title: "MarcaTitulo", minutes: 50, end: "Done" as const, pains: [{ place: "MarcaDor" }], changes: ["MarcaMudanca"],
  entries: [{ id: "db-bench-press", planned: { sets: 1, reps: 10, kg }, sets: [{ kg, reps: 10, feel: "Good" as const }] }],
});
const athlete = (facts: Record<string, unknown> = {}) => ({
  notice: NOTICE, profile: { id: "p", facts: Object.fromEntries(Object.entries(facts).map(([id, value]) => [id, { value: value as string, sure: true, by: "Athlete" }])), skipped: [] },
  gym: { id: "g", name: "", equipment: {}, saved: true }, zone: "America/Sao_Paulo",
});

// --- Signing in ---

test("signing in takes a Google answer made for that very page, once", async () => {
  const { login, send, gyms } = site();
  gyms.create("Atlas", "dona@example.com");
  const { answer, cookie, credential } = await login("dona");
  expect(answer.status).toBe(200);
  const [session, spent] = ["__Host-gymmr=", "__Host-gymmr-login="].map((name) => answer.headers.getSetCookie().find((line) => line.startsWith(name))!);
  for (const flag of ["HttpOnly", "Secure", "SameSite=Strict", "Path=/"]) expect(session).toContain(flag);
  expect(session).not.toContain("Domain");
  expect(spent).toContain("Max-Age=0");

  // Without the cookie of the page, or with the one of another page, it is good for nothing.
  expect(await status(send("/login", "POST", OURS, { credential }))).toBe(401);
  const other = jar(cookiesOf(await send("/login", "GET", {})));
  expect(other).not.toBe(cookie);
  expect(await status(send("/login", "POST", { ...OURS, cookie: other }, { credential }))).toBe(401);
  expect((await login("dona", { nonce: undefined })).answer.status).toBe(401);
  expect((await login("dona", {}, "another-app")).answer.status).toBe(401);
  expect((await login("dona", { email_verified: false })).answer.status).toBe(401);
});

test("anybody Google vouches for gets in, and that alone is no account and opens nothing", async () => {
  const { enter, store } = two();
  const stranger = await enter("stranger");
  expect(await json(stranger("GET", "/me"))).toEqual({
    legal: { ...legal, accepted: null }, email: "stranger@example.com", admin: false, state: "no_account", account: false, plan: null, plans: [{ id: "individual", name: "Individual", cents: 1990 }], kept: false, gyms: [], memberships: [],
  });
  expect(await json(stranger("GET", "/mine"))).toEqual({ error: "no_account" });
  expect(store.accounts.of("google:stranger")).toBeNull();
});

test("without the Google client nobody gets in", async () => {
  const { login, send } = site(undefined, { ...ADMIN, GOOGLE_WEB_CLIENT_ID: "" });
  expect(await json(send("/login", "GET", {}))).toMatchObject({ clientId: "" });
  expect((await login("admin")).answer.status).toBe(401);
});

test("leaving ends the session on the server, and so does a week", async () => {
  const { enter } = site();
  const [one, other] = [await enter("admin"), await enter("admin")];
  expect(await status(one("POST", "/logout"))).toBe(200);
  // The cookie is the same as before. It is the session that is gone.
  expect(await status(one("GET", "/me"))).toBe(401);
  expect(await status(one("POST", "/logout"))).toBe(200);
  expect(await status(other("GET", "/me"))).toBe(200);
  world.clock = new Date(world.clock.getTime() + 7 * 86_400_000);
  expect(await status(other("GET", "/me"))).toBe(401);
});

test("the file does not hold what a session opens with", async () => {
  const folder = mkdtempSync(join(tmpdir(), "panel-"));
  try {
    const file = join(folder, "test.db");
    const { cookie } = await site(new Store(file)).enter("admin");
    const db = new Database(file, { readonly: true });
    const [row] = db.query("SELECT * FROM web_session").all() as { hash: string }[];
    db.close();
    expect(JSON.stringify(row)).not.toContain(cookie.split("=")[1]!);
    expect(row!.hash).toHaveLength(64);
  } finally {
    rmSync(folder, { recursive: true });
  }
});

test("another site cannot do anything with somebody's session", async () => {
  const { enter, send, gyms, url } = site();
  const { cookie } = await enter("admin");
  const body = { name: "Atlas", owner: "dona@example.com" };
  const plain = { "content-type": "application/json", cookie };
  const tries: Record<string, string>[] = [
    { ...plain, "sec-fetch-site": "cross-site" }, { ...plain, "sec-fetch-site": "same-site" }, { ...plain, "sec-fetch-site": "none" },
    { ...plain, origin: "https://evil.example" }, { ...plain, origin: "null" }, plain,
  ];
  for (const headers of tries) expect(await status(send("/admin/gyms", "POST", headers, body))).toBe(403);
  expect(await status(send("/logout", "POST", { ...plain, "sec-fetch-site": "cross-site" }))).toBe(403);
  // A form cannot send JSON.
  expect(await status(send("/admin/gyms", "POST", { ...OURS, cookie, "content-type": "text/plain" }, body))).toBe(415);
  expect(gyms.all()).toEqual([]);
  // A browser that does not say where it comes from still says the origin.
  expect(await status(send("/admin/gyms", "POST", { ...plain, origin: url }, body))).toBe(200);
});

test("the public pages hear where somebody goes on to, and nothing about them", async () => {
  const { enter, send, login, store, gyms } = site();
  const vila = gyms.create("Vila", "marcos@example.com");
  gyms.enroll(vila, ["caio@example.com", "ana@example.com"]);
  sign(store, "leo", "individual");
  sign(store, "bia");
  sign(store, "ana");
  /** What the script leaves on a page that said something else before. */
  const way = async (headers: Record<string, string>) => {
    const answer = await send("/way", "GET", headers);
    const text = await answer.text();
    expect([answer.status, answer.headers.get("cache-control"), answer.headers.get("cross-origin-resource-policy")]).toEqual([200, "no-store", "same-origin"]);
    expect(answer.headers.get("content-type")).toStartWith("text/javascript");
    expect(text).not.toContain("@");
    const page = { documentElement: { dataset: { way: "before" } as { way?: string } } };
    new Function("document", text)(page);
    return page.documentElement.dataset.way;
  };
  const found: Record<string, string | undefined> = {};
  for (const who of ["admin", "marcos", "leo", "ana", "bia", "caio", "stranger"]) found[who] = await way({ cookie: (await enter(who)).cookie });
  // Marcos owns a gym and has no account, Ana's gym pays for her, and Caio is on its list and never signed up.
  expect(found).toEqual({ admin: "painel", marcos: "painel", leo: "painel", ana: "painel", bia: "plano", caio: "cadastro", stranger: "cadastro" });

  expect(await way({})).toBeUndefined();
  expect(await way({ cookie: "__Host-gymmr=wrong" })).toBeUndefined();
  // Being on the way to Google is not being in.
  expect(await way({ cookie: (await login("leo")).cookie })).toBeUndefined();
  const [out, late] = [await enter("leo"), await enter("leo")];
  await out("POST", "/logout");
  expect(await way({ cookie: out.cookie })).toBeUndefined();
  expect(await way({ cookie: late.cookie })).toBe("painel");
  world.clock = new Date(world.clock.getTime() + 7 * 86_400_000);
  expect(await way({ cookie: late.cookie })).toBeUndefined();
});

// --- Who may do what ---

test("each account only opens what is its own", async () => {
  const { enter, send, atlas, vila, student } = two();
  const who = { admin: await enter("admin"), dona: await enter("dona"), marcos: await enter("marcos"), ana: await enter("ana") };
  const nobody: Call = (method, path, body) => send(path, method, OURS, body);
  const caio = student(vila, "caio").id;
  // What each one gets: the admin, the owner of Atlas, the owner of Vila, a student of Atlas and nobody at all.
  const routes: [string, string, unknown, number[]][] = [
    ["GET", "/me", undefined, [200, 200, 200, 200, 401]],
    ["GET", "/admin/gyms", undefined, [200, 403, 403, 403, 401]],
    ["GET", "/admin/contacts", undefined, [200, 403, 403, 403, 401]],
    ["GET", "/admin/accounts", undefined, [200, 403, 403, 403, 401]],
    ["POST", "/admin/gyms", { name: "Nova", owner: "x@example.com" }, [200, 403, 403, 403, 401]],
    ["PATCH", `/admin/gyms/${vila}`, { name: "Vila Nova" }, [200, 403, 403, 403, 401]],
    ["GET", `/gyms/${atlas}`, undefined, [404, 200, 404, 404, 401]],
    ["GET", `/gyms/${vila}`, undefined, [404, 404, 200, 404, 401]],
    ["GET", "/gyms/nothing", undefined, [404, 404, 404, 404, 401]],
    ["POST", `/gyms/${atlas}/students`, { emails: ["new@example.com"] }, [404, 200, 404, 404, 401]],
    // Another gym's student, by way of their gym and by way of one's own.
    ["DELETE", `/gyms/${vila}/students/${caio}`, undefined, [404, 404, 200, 404, 401]],
    ["DELETE", `/gyms/${atlas}/students/${student(atlas, "bia").id}`, undefined, [404, 200, 404, 404, 401]],
    ["GET", "/mine", undefined, [200, 403, 403, 200, 401]],
    ["PUT", `/mine/gyms/${atlas}`, { mine: true }, [404, 403, 403, 200, 401]],
    ["PUT", `/mine/gyms/${vila}`, { mine: true }, [404, 403, 403, 404, 401]],
    ["PUT", `/mine/presence/${atlas}`, { shares: true }, [404, 403, 403, 200, 401]],
    ["PUT", `/mine/presence/${vila}`, { shares: true }, [404, 403, 403, 404, 401]],
    // Anybody may sign up, and close what is their own.
    ["PUT", "/account/plan", { plan: "individual" }, [403, 403, 403, 200, 401]],
    ["POST", "/account", consent, [200, 200, 200, 200, 401]],
    ["DELETE", "/account", undefined, [200, 200, 200, 200, 401]],
  ];
  for (const [method, path, body, expected] of routes) {
    // Whoever may goes last, or there would be nothing left for the others to try.
    const calls = [who.admin, who.dona, who.marcos, who.ana, nobody];
    const order = calls.map((_, i) => i).sort((a, b) => Number(expected[a] === 200) - Number(expected[b] === 200));
    const found: number[] = [];
    for (const i of order) found[i] = await status(calls[i]!(method, path, body));
    expect([method, path, found]).toEqual([method, path, expected]);
  }
});

test("an owner cannot reach another gym's student through their own gym", async () => {
  const { enter, atlas, vila, student, gyms } = two();
  const dona = await enter("dona");
  expect(await status(dona("DELETE", `/gyms/${atlas}/students/${student(vila, "caio").id}`))).toBe(404);
  expect(gyms.students(vila)).toHaveLength(1);
});

test("a role that is gone is gone on the next request", async () => {
  const { enter, gyms, atlas, student, store } = two();
  const [admin, dona, ana, bia] = [await enter("admin"), await enter("dona"), await enter("ana"), await enter("bia")];
  expect(await status(dona("GET", `/gyms/${atlas}`))).toBe(200);
  expect(await status(admin("PATCH", `/admin/gyms/${atlas}`, { owner: "nova@example.com" }))).toBe(200);
  expect(await status(dona("GET", `/gyms/${atlas}`))).toBe(404);
  const nova = await enter("nova");
  expect(await status(ana("GET", "/mine"))).toBe(200);
  expect(await status(nova("DELETE", `/gyms/${atlas}/students/${student(atlas, "ana").id}`))).toBe(200);
  expect(await status(ana("GET", "/mine"))).toBe(403);
  expect(await status(bia("GET", "/mine"))).toBe(200);
  gyms.enroll(atlas, ["ana@example.com"]);
  expect(await status(ana("GET", "/mine"))).toBe(200);
  // The admin's list is on the server, which starts again when it changes.
  const later = site(store, { ALLOWED_EMAILS: "other@example.com" });
  expect(await status(later.send("/admin/gyms", "GET", { cookie: admin.cookie }))).toBe(403);
});

test("nobody becomes the admin through the site", async () => {
  const { enter, atlas } = two();
  const dona = await enter("dona", true);
  expect(await status(dona("PATCH", `/admin/gyms/${atlas}`, { name: "Minha" }))).toBe(403);
  await dona("POST", `/gyms/${atlas}/students`, { emails: ["dona@example.com"], admin: true });
  await dona("PUT", "/account/plan", { plan: "individual", admin: true });
  await dona("POST", "/account", { admin: true, email: "admin@example.com" });
  expect(await json(dona("GET", "/me"))).toMatchObject({ email: "dona@example.com", admin: false });
});

// --- The gym ---

test("the admin makes gyms, sees who wrote and who signed up", async () => {
  const { enter, store, gyms } = site();
  const admin = await enter("admin");
  store.saveContact("academia", "Maria", "m@example.org", "Atlas");
  expect((await json(admin("GET", "/admin/contacts"))).contacts).toMatchObject([{ name: "Maria", gym: "Atlas", email: "m@example.org" }]);
  const { id } = await json(admin("POST", "/admin/gyms", { name: " Atlas ", owner: " Dona@Example.com " }));
  expect(await json(admin("GET", "/admin/gyms"))).toEqual({ gyms: [{ id, name: "Atlas", owner: "dona@example.com", students: 0, joined: 0 }] });
  expect(await status(admin("PATCH", `/admin/gyms/${id}`, { name: "Atlas Centro" }))).toBe(200);
  expect((await json(admin("GET", "/admin/gyms"))).gyms[0]).toMatchObject({ name: "Atlas Centro", owner: "dona@example.com" });
  for (const wrong of [{ name: "A", owner: "dona@example.com" }, { name: "Atlas", owner: "dona" }, {}]) expect(await status(admin("POST", "/admin/gyms", wrong))).toBe(400);
  expect(await status(admin("PATCH", "/admin/gyms/nothing", { name: "Atlas" }))).toBe(404);

  sign(store, "leo", "individual");
  sign(store, "ana");
  gyms.enroll(id, ["ana@example.com"]);
  const { accounts } = await json(admin("GET", "/admin/accounts"));
  expect(accounts).toEqual([
    { email: "ana@example.com", created: expect.any(String), plan: null, gyms: ["Atlas Centro"] },
    { email: "leo@example.com", created: expect.any(String), plan: "Individual", gyms: [] },
  ]);
});

test("a list of students goes in at once, and the owner is told only about it", async () => {
  const { enter, atlas, vila } = two();
  const dona = await enter("dona");
  // Caio is in the other gym, and there is no telling.
  expect(await json(dona("POST", `/gyms/${atlas}/students`, { emails: [" Caio@Example.com", "caio@example.com", "ana@example.com", "wrong@"] }))).toEqual({ added: 1, repeated: 1, wrong: ["wrong@"] });
  const { students } = await json(dona("GET", `/gyms/${atlas}`));
  expect(students.map((one: any) => [one.email, one.joined, one.presence])).toEqual([["ana@example.com", null, null], ["bia@example.com", null, null], ["caio@example.com", null, null]]);
  expect((await json((await enter("marcos"))("GET", `/gyms/${vila}`))).students).toHaveLength(1);
  expect(await status(dona("POST", `/gyms/${atlas}/students`, { emails: Array.from({ length: 1001 }, (_, i) => `a${i}@example.com`) }))).toBe(400);
});

test("a gym learns that somebody uses gymmr only from them", async () => {
  const { enter, phone, atlas, gyms } = two();
  const [dona, ana] = [await enter("dona"), await enter("ana")];
  const seen = async () => (await json(dona("GET", `/gyms/${atlas}`))).students.map(({ email, joined, presence }: any) => [email, joined, presence]);
  const nothing = [["ana@example.com", null, null], ["bia@example.com", null, null]];
  // Ana has an account, trains and comes back. Bia could be nobody at all, and the gym cannot tell one from the other.
  await (await phone("ana"))("PUT", "/training/athlete", athlete());
  await ana("GET", "/mine");
  expect(await seen()).toEqual(nothing);
  // Sharing comes after saying that it is theirs.
  expect(await status(ana("PUT", `/mine/presence/${atlas}`, { shares: true }))).toBe(404);
  await ana("PUT", `/mine/gyms/${atlas}`, { mine: true });
  expect(await seen()).toEqual([["ana@example.com", expect.any(String), null], nothing[1]!]);
  await ana("PUT", `/mine/presence/${atlas}`, { shares: true });
  // A no takes everything back, looks like no answer at all and takes the plan along.
  await ana("PUT", `/mine/gyms/${atlas}`, { mine: false });
  expect(await seen()).toEqual(nothing);
  expect(gyms.students(atlas)[0]!.shares).toBeNull();
  expect(await json(ana("GET", "/me"))).toMatchObject({ state: "no_plan", memberships: [] });
});

test("a gym sees the days somebody trains only while they want it to, and nothing else ever", async () => {
  const { enter, atlas, store, student, gyms } = two();
  const [dona, ana] = [await enter("dona"), await enter("ana")];
  store.saveAthlete("google:ana", athlete({ weightKg: 71, injuries: ["MarcaDor"] }));
  store.saveWeights("google:ana", [{ day: MONDAY, kg: 71.3 }]);
  for (const [id, date] of [["a", "2026-12-30"], ["b", "2027-01-02"], ["c", MONDAY], ["d", MONDAY], ["e", "2027-01-05"]] as const) store.saveLog("google:ana", day(id, date, 14));
  const seen = async () => (await json(dona("GET", `/gyms/${atlas}`))).students.find((one: any) => one.email === "ana@example.com");

  expect((await seen()).presence).toBeNull();
  await ana("PUT", `/mine/gyms/${atlas}`, { mine: true });
  await ana("PUT", `/mine/presence/${atlas}`, { shares: true });
  // Only this month, up to today, and a day with two workouts is one day.
  expect(await seen()).toEqual({ id: student(atlas, "ana").id, email: "ana@example.com", joined: expect.any(String), presence: { days: 2, last: MONDAY } });
  // An id or a time can have any number in it by chance.
  const all = (await (await dona("GET", `/gyms/${atlas}`)).text()).replace(/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}|\d{4}-\d\d-\d\dT[\d:.]+Z/g, "");
  for (const secret of ["Marca", "db-bench-press", "71", "google:", "shares"]) expect(all).not.toContain(secret);
  await ana("PUT", `/mine/presence/${atlas}`, { shares: false });
  expect((await seen()).presence).toBeNull();

  // Taking somebody off takes back what they said, and keeps what they did.
  await ana("PUT", `/mine/presence/${atlas}`, { shares: true });
  gyms.remove(atlas, student(atlas, "ana").id);
  gyms.enroll(atlas, ["ana@example.com"]);
  expect((await seen()).presence).toBeNull();
  expect(store.logs("google:ana")).toHaveLength(5);
});

// --- Signing up ---

test("signing up is an account, then a plan, and only then the app opens", async () => {
  const { enter, phone, url } = site();
  const app = await phone("leo");
  const opens = async () => [await status(app("GET", "/access")), (await json(app("GET", "/training"))).error];
  expect(await opens()).toEqual([403, "no_account"]);

  const leo = await enter("leo", true);
  expect(await json(leo("GET", "/me"))).toMatchObject({ state: "no_plan", account: true, plan: null });
  expect(await opens()).toEqual([403, "no_plan"]);
  for (const plan of ["", "gratis", "toString", null, undefined]) expect(await status(leo("PUT", "/account/plan", { plan }))).toBe(400);
  expect(await opens()).toEqual([403, "no_plan"]);
  expect(await status(leo("PUT", "/account/plan", { plan: "individual" }))).toBe(200);
  expect(await json(leo("GET", "/me"))).toMatchObject({ state: "ok", account: true, plan: "Individual" });
  // The same session of the app, which did not have to start over.
  expect(await opens()).toEqual([200, undefined]);
  expect(await status(leo("GET", "/mine"))).toBe(200);
  // Signing up twice, or signing in from now on, takes nothing away.
  await enter("leo", true);
  expect(await opens()).toEqual([200, undefined]);
  // It is about who Google says it is, and not about the address.
  const other = await fetch(`${url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken: await google("someone", { email: "leo@example.com" }) }) });
  const { token } = (await other.json()) as { token: string };
  expect(await status(fetch(`${url}/v1/access`, { headers: { authorization: `Bearer ${token}` } }))).toBe(403);
});

test("whoever came in with no account makes one, and a plan does not come before it", async () => {
  const { enter } = site();
  const leo = await enter("leo");
  expect(await json(leo("PUT", "/account/plan", { plan: "individual" }))).toEqual({ error: "no_account" });
  expect(await status(leo("POST", "/account", consent))).toBe(200);
  expect(await status(leo("PUT", "/account/plan", { plan: "individual" }))).toBe(200);
  expect(await json(leo("GET", "/me"))).toMatchObject({ state: "ok" });
});

test("the plan is the one on the public pages", async () => {
  const [{ cents }] = plans;
  const price = `R$ ${(cents / 100).toFixed(2).replace(".", ",")}`;
  const { pages } = await import("../web/pages");
  expect(Object.values(pages).map(({ description }) => description).join(" ")).toContain(price);
  expect(await Bun.file("web/Students.tsx").text()).toContain(price);
});

// --- The app ---

const everything = [
  ["GET", "/access"], ["GET", "/training"], ["PUT", "/training/athlete", athlete()], ["POST", "/training/month"], ["POST", "/training/logs", { logs: [day("b", MONDAY, 20)] }],
  ["GET", "/food"], ["POST", "/food/talk", {}], ["DELETE", "/food/meals/r1"], ["POST", "/push/token", { token: "t" }], ["GET", "/exercises/bench/open"],
  ["GET", "/audio/lines"], ["GET", "/audio/live"], ["POST", "/audio/speech", { input: "oi", voice: "x" }], ["POST", "/audio/transcriptions", {}],
  ["POST", "/chat/completions", { messages: [{ role: "user", content: "oi" }], tool_choice: "none" }], ["GET", "/anything"],
] as const;

test("without an account or a plan nothing of the app answers or spends, and it says which one is missing", async () => {
  const { phone, store } = site();
  sign(store, "bia");
  for (const [who, error] of [["leo", "no_account"], ["bia", "no_plan"]] as const) {
    const app = await phone(who);
    for (const [method, path, body] of everything) {
      const answer = await app(method, path, body);
      expect([who, path, answer.status, await answer.json()]).toEqual([who, path, 403, { error }]);
    }
    expect(store.athlete(`google:${who}`)).toBeNull();
    expect(store.logs(`google:${who}`)).toEqual([]);
  }
  expect(world.asked).toEqual([]);
});

test("an app from before there were accounts reads what to do in the coach's words", async () => {
  const { phone, store, url } = site();
  sign(store, "bia");
  const chat = { messages: [{ role: "user", content: "oi" }], tool_choice: "none" };
  const host = new URL(url).host;
  for (const [who, page] of [["leo", "cadastro"], ["bia", "plano"]] as const) {
    const app = await phone(who);
    const answer = await app("POST", "/chat/completions", chat, {});
    expect(answer.status).toBe(200);
    const said = (await answer.text()).split("\n").filter((line) => line.startsWith("data:")).map((line) => line.slice(6));
    expect(JSON.parse(said[0]!).choices[0].delta.content).toContain(`${host}/${page}`);
    expect(said[1]).toBe("[DONE]");
    // It had nowhere to put words when it asked for something else.
    const tools = [{ type: "function", function: { name: "anotar" } }];
    expect(await status(app("POST", "/chat/completions", { ...chat, tools, tool_choice: "required" }, {}))).toBe(403);
    expect(await status(app("GET", "/training", undefined, {}))).toBe(403);
  }
  expect(world.asked).toEqual([]);
});

test("a gym's list is a plan for whoever signed up, while it lasts", async () => {
  const { phone, enter, gyms, atlas, vila, student, store } = two();
  const [ana, caio] = [await phone("ana"), await phone("caio")];
  expect(await status(ana("GET", "/training"))).toBe(200);
  // On a list with no account of his own, which is his to make.
  expect(await json(caio("GET", "/training"))).toEqual({ error: "no_account" });
  await enter("caio", true);
  expect(await status(caio("GET", "/training"))).toBe(200);

  store.saveLog("google:ana", day("a", MONDAY, 14));
  gyms.remove(atlas, student(atlas, "ana").id);
  expect(await json(ana("GET", "/training"))).toEqual({ error: "no_plan" });
  expect(store.logs("google:ana")).toHaveLength(1);
  // A plan of her own opens it again, with everything still there.
  await (await enter("ana"))("PUT", "/account/plan", { plan: "individual" });
  expect((await json(ana("GET", "/training"))).logs).toHaveLength(1);
  // And whoever has one does not lose it with the gym.
  await (await enter("caio"))("PUT", "/account/plan", { plan: "individual" });
  gyms.remove(vila, student(vila, "caio").id);
  expect(await status(caio("GET", "/training"))).toBe(200);
});

test("the admin needs no account and no plan", async () => {
  const { enter, phone, store } = site();
  expect(await status((await phone("admin"))("GET", "/training"))).toBe(200);
  expect(await json((await enter("admin"))("GET", "/me"))).toMatchObject({ admin: true, state: "ok", account: false });
  expect(store.accounts.all()).toEqual([]);
});

// --- Erasing ---

/** Somebody who trained with the app and then lost it. */
async function gone() {
  const all = two();
  sign(all.store, "leo", "individual");
  const [app, web] = [await all.phone("leo"), await all.enter("leo")];
  await app("PUT", "/training/athlete", athlete({ weightKg: 71 }));
  for (const who of ["leo", "ana"]) all.store.saveLog(`google:${who}`, day("a", MONDAY, 14));
  all.store.saveWeights("google:leo", [{ day: MONDAY, kg: 71.3 }]);
  all.store.accounts.choose("google:leo", null);
  const left = () => [all.store.athlete("google:leo"), all.store.logs("google:leo"), all.store.weights("google:leo")];
  return { ...all, app, web, left };
}
const nothingLeft = [null, [], []];

test("whoever lost the plan can still erase everything on the site, and sees nothing else there", async () => {
  const { enter, store, atlas, web, app, left } = await gone();
  for (const leo of [web, await enter("leo")]) {
    expect(await json(leo("GET", "/me"))).toMatchObject({ state: "no_plan", kept: true, admin: false, gyms: [], memberships: [] });
    for (const [method, path, body] of [
      ["GET", "/mine"], ["GET", "/admin/gyms"], ["GET", "/admin/contacts"], ["GET", "/admin/accounts"], ["PUT", `/mine/presence/${atlas}`, { shares: true }], ["PUT", `/mine/gyms/${atlas}`, { mine: true }],
    ] as const) expect([path, await status(leo(method, path, body))]).toEqual([path, 403]);
    expect(await status(leo("GET", `/gyms/${atlas}`))).toBe(404);
  }
  expect(await status(web("DELETE", "/account"))).toBe(200);
  expect(left()).toEqual(nothingLeft);
  // Only theirs, with the account and every session along.
  expect(store.logs("google:ana")).toHaveLength(1);
  expect(store.accounts.of("google:leo")).toBeNull();
  expect(await status(web("GET", "/me"))).toBe(401);
  expect(await json(app("GET", "/access"))).toEqual({ error: "no_account" });
});

test("whoever lost the plan can still erase from the phone, and the account stays", async () => {
  const { app, phone, store, left } = await gone();
  // With the token from before, and with a new one.
  for (const one of [app, await phone("leo")]) {
    store.saveLog("google:leo", day("a", MONDAY, 14));
    expect(await status(one("DELETE", "/training/logs"))).toBe(403);
    expect(await status(one("DELETE", "/training"))).toBe(200);
    expect(left()).toEqual(nothingLeft);
  }
  expect(store.accounts.of("google:leo")).not.toBeNull();
});

test("whoever never signed up erases what is from before there were accounts", async () => {
  const { phone, enter, store } = site();
  store.saveLog("google:leo", day("a", MONDAY, 14));
  expect(await status((await phone("leo"))("DELETE", "/training"))).toBe(200);
  expect(store.logs("google:leo")).toEqual([]);
  store.saveLog("google:leo", day("a", MONDAY, 14));
  expect(await status((await enter("leo"))("DELETE", "/account"))).toBe(200);
  expect(store.logs("google:leo")).toEqual([]);
});

test("a phone that still had something to send cannot put it back once the account is closed", async () => {
  const { enter, phone, store, gyms, atlas } = two();
  const [ana, app] = [await enter("ana"), await phone("ana")];
  await ana("PUT", `/mine/gyms/${atlas}`, { mine: true });
  await ana("PUT", `/mine/presence/${atlas}`, { shares: true });
  await app("PUT", "/training/athlete", athlete());
  await ana("DELETE", "/account");
  expect(await json(app("PUT", "/training/athlete", athlete()))).toEqual({ error: "no_account" });
  expect(await json(app("POST", "/training/logs", { logs: [day("a", MONDAY, 14)] }))).toEqual({ error: "no_account" });
  expect([store.athlete("google:ana"), store.logs("google:ana")]).toEqual([null, []]);
  // The gym keeps its list, and is back to knowing nothing.
  expect(gyms.students(atlas)[0]).toMatchObject({ email: "ana@example.com", joined: null, shares: null });
});

test("from outside, somebody with an account, somebody on a list and somebody who never was here look the same", async () => {
  const { send, url } = await gone();
  const outside = async (who: string) => {
    // Knowing the address is not being the person: this is all there is without Google's word.
    const forged = await google(who, {}, "another-app");
    const web = await send("/login", "POST", OURS, { credential: forged, signup: true });
    const phone = await fetch(`${url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken: forged }) });
    const erase = await fetch(`${url}/v1/training`, { method: "DELETE", headers: { authorization: `Bearer ${forged}` } });
    return Promise.all([web, phone, erase].map(async (one) => [one.status, await one.text()]));
  };
  const [left, listed, never] = [await outside("leo"), await outside("caio"), await outside("nobody")];
  expect(left).toEqual(never);
  expect(listed).toEqual(never);
  expect(never.map(([code]) => code)).toEqual([401, 401, 401]);
});

test("a session of the site does not open the app", async () => {
  const { enter, url } = site();
  const { cookie } = await enter("admin");
  expect(await status(fetch(`${url}/v1/training`, { headers: { authorization: `Bearer ${cookie.split("=")[1]}` } }))).toBe(401);
  expect(await status(fetch(`${url}/v1/training`, { headers: { cookie } }))).toBe(401);
});

test("on Sundays nothing is spent on whoever lost the app", async () => {
  const { as, coach, gyms, atlas, student, store } = two();
  const ana = await as("ana");
  await ana("PUT", "/athlete", { ...athlete(), gym: { id: "g", equipment: { Dumbbells: "Yes" }, saved: true } });
  await ana("GET");
  store.saveMonth("google:ana", { id: "m", number: 1, start: MONDAY, title: "", why: "", weeks: [1, 2, 3, 4].map((number) => ({ number, start: addDays(MONDAY, (number - 1) * 7), focus: "", workouts: [] })) });
  store.markPlanned("google:ana", MONDAY);
  store.saveLog("google:ana", day("a", MONDAY, 14));
  world.clock = new Date("2027-01-10T23:30:00Z");
  gyms.remove(atlas, student(atlas, "ana").id);
  await coach.tick();
  expect(world.asked).toHaveLength(0);
  gyms.enroll(atlas, ["ana@example.com"]);
  await coach.tick();
  expect(world.asked.length).toBeGreaterThan(0);
});

// --- Whoever trains ---

test("people see what is theirs, and what the app hides for their health is hidden here too", async () => {
  const { enter, store } = two();
  const [ana, bia] = [await enter("ana"), await enter("bia")];
  store.saveAthlete("google:ana", athlete({ age: 30 }));
  store.saveWeights("google:ana", [{ day: MONDAY, kg: 71.3 }]);
  store.saveLog("google:ana", day("a", MONDAY, 14));
  store.saveDiet("google:ana", { fullDays: [], goals: { fase: "cut", manutencao_kcal: 2300, kcal: 2000, proteina_g: 140, carbo_g: 220, gordura_g: 60, fibra_g: 30, ritmo_kg_semana: -0.3, semanas: 8 } });
  const mine = await json(ana("GET", "/mine"));
  expect(mine).toMatchObject({ today: MONDAY, month: null, numbersOff: false, weight: { now: { kg: 71.3 } }, diet: { goals: { kcal: 2000 } }, progress: [{ id: "db-bench-press", last: 14 }] });
  expect(await json(bia("GET", "/mine"))).toEqual({ today: MONDAY, month: null, progress: [], numbersOff: false, weight: null, diet: null });
  store.saveAthlete("google:ana", athlete({ age: 30, eating: "Disorder" }));
  expect(await json(ana("GET", "/mine"))).toMatchObject({ numbersOff: true, weight: null, diet: null });
});

test("the numbers of an exercise are the ones of the app", () => {
  const all = progress([day("a", "2027-01-01", 20), day("b", "2027-01-02", 26), day("c", "2027-01-03", 24), day("d", "2027-01-04", 22), day("e", "2027-01-05", 21)]);
  // The best of the last three times, and not the best ever.
  expect(all).toEqual([{ id: "db-bench-press", name: expect.any(String), measure: "kg", times: 5, first: 20, last: 24, day: "2027-01-05" }]);
});

test("erasing everything in the app also ends the site's session and what a gym could see", async () => {
  const { as, enter, gyms, atlas, store } = two();
  const [app, web] = [await as("ana"), await enter("ana")];
  await web("PUT", `/mine/gyms/${atlas}`, { mine: true });
  await web("PUT", `/mine/presence/${atlas}`, { shares: true });
  store.saveLog("google:ana", day("a", MONDAY, 14));
  expect(await status(app("DELETE"))).toBe(200);
  expect(await status(web("GET", "/me"))).toBe(401);
  expect(gyms.students(atlas)[0]).toMatchObject({ email: "ana@example.com", shares: null });
  expect(store.logs("google:ana")).toEqual([]);
});

// --- What is kept and what is told ---

test("a file from before keeps everything in it", () => {
  const folder = mkdtempSync(join(tmpdir(), "panel-"));
  const file = join(folder, "test.db");
  try {
    // The tables as they were on December 27, 2026.
    const old = new Database(file, { create: true });
    old.run("CREATE TABLE athlete (person TEXT PRIMARY KEY, body TEXT NOT NULL, planned TEXT NOT NULL DEFAULT '')");
    old.run("CREATE TABLE workout (person TEXT NOT NULL, id TEXT NOT NULL, week TEXT NOT NULL, day TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY (person, id))");
    old.run("CREATE TABLE weight (person TEXT NOT NULL, day TEXT NOT NULL, kg REAL NOT NULL, PRIMARY KEY (person, day))");
    old.run("CREATE TABLE contact (email TEXT NOT NULL, audience TEXT NOT NULL, name TEXT NOT NULL, gym TEXT, created TEXT NOT NULL, PRIMARY KEY (email, audience))");
    old.query("INSERT INTO athlete VALUES (?, ?, ?)").run("google:ana", JSON.stringify(athlete()), MONDAY);
    old.query("INSERT INTO workout VALUES (?, ?, ?, ?, ?)").run("google:ana", "a", MONDAY, MONDAY, JSON.stringify(day("a", MONDAY, 14)));
    old.query("INSERT INTO weight VALUES (?, ?, ?)").run("google:ana", MONDAY, 71.3);
    old.query("INSERT INTO contact VALUES (?, ?, ?, ?, ?)").run("m@example.org", "academia", "Maria", "Atlas", "2026-12-27T00:00:00Z");
    old.close();
    // Twice, since the server starts again now and then.
    for (let i = 0; i < 2; i++) {
      const store = new Store(file);
      expect(store.athlete("google:ana")).toEqual(athlete());
      expect(store.people()).toEqual([{ person: "google:ana", planned: MONDAY, email: "" }]);
      expect(store.logs("google:ana")).toEqual([day("a", MONDAY, 14)]);
      expect(store.weights("google:ana")).toEqual([{ dia: MONDAY, kg: 71.3 }]);
      expect(store.contacts()).toHaveLength(1);
      expect(store.gyms.all()).toEqual([]);
      expect(store.accounts.all()).toEqual([]);
      store.close();
    }
    // The version from before still writes to it, in case it has to come back.
    const back = new Database(file);
    back.query("INSERT INTO athlete (person, body) VALUES (?, ?)").run("google:bia", "{}");
    back.close();
  } finally {
    rmSync(folder, { recursive: true });
  }
});

test("the log never says who", async () => {
  const lines: string[] = [];
  const spies = [spyOn(console, "log"), spyOn(console, "error")].map((spy) => spy.mockImplementation((...all: unknown[]) => void lines.push(all.join(" "))));
  try {
    const { enter, login, atlas, student } = two();
    const dona = await enter("dona");
    await login("stranger");
    await dona("POST", `/gyms/${atlas}/students`, { emails: ["new@example.com", "wrong@"] });
    await dona("DELETE", `/gyms/${atlas}/students/${student(atlas, "ana").id}`);
    expect(lines.length).toBeGreaterThan(4);
    expect(lines.join("\n")).not.toMatch(/@|google:|dona|__Host/);
  } finally {
    for (const spy of spies) spy.mockRestore();
  }
});

test("the pages behind the sign-in run only what is ours", async () => {
  const app = website(new Store(":memory:"));
  for (const path of ["/entrar", "/cadastro", "/plano", "/app", "/painel"]) {
    const answer = await app.request(path);
    const policy = answer.headers.get("content-security-policy")!;
    expect(policy).toStartWith("default-src 'none'; script-src 'self'; style-src 'self';");
    expect(policy).toContain("frame-ancestors 'none'");
    expect(policy).not.toMatch(/http|unsafe|data:/);
    expect((await app.request(path + "/")).headers.get("location")).toBe(path);
  }
});

test("Google alone cannot sign up, old accounts must accept and withdrawal closes access", async () => {
  const { enter, phone, store, url } = site();
  const web = await enter("lucas");
  const app = await phone("lucas");
  for (const body of [undefined, ...["ai", "terms", "health"].map(key => ({ ...consent, [key]: false })), { ...consent, version: "old" }]) {
    expect(await status(web("POST", "/account", body))).toBe(400);
  }
  const who = { person: "google:lucas", email: "lucas@example.com" };
  expect(store.accounts.of(who.person)).toBeNull();
  store.accounts.create(who);
  store.accounts.choose(who.person, "individual");
  expect(await status(app("GET", "/access"))).toBe(403);
  expect(await status(web("GET", "/mine"))).toBe(403);
  expect(await status(web("POST", "/account", consent))).toBe(200);
  expect(store.accounts.accepted(who.person)).toBe(world.clock.toISOString());
  expect(await status(app("GET", "/access"))).toBe(200);
  expect(await status(web("DELETE", "/consent"))).toBe(200);
  expect(await status(app("GET", "/access"))).toBe(403);
  expect(await status(web("GET", "/mine"))).toBe(403);
  expect(await status(web("DELETE", "/account"))).toBe(200);
  for (const slug of ["termos", "privacidade"]) {
    expect(await (await fetch(url + "/" + slug)).text()).toContain(legal.version.slice(0, 12));
  }
});

test("signup flag on the Google callback never creates an account", async () => {
  const { login, store } = site();
  const { answer } = await login("new", {}, undefined, true);
  expect(answer.status).toBe(200);
  expect(store.accounts.of("google:new")).toBeNull();
  expect(store.accounts.accepted("google:new")).toBeNull();
});

import { Database } from "bun:sqlite";
import { expect, spyOn, test } from "bun:test";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { addDays, NOTICE } from "../src/data";
import { progress } from "../src/mine";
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
  async function login(who: string, claims: Record<string, unknown> = {}, audience?: string) {
    const page = await send("/login", "GET", {});
    const { nonce } = (await page.json()) as { nonce: string };
    const cookie = jar(cookiesOf(page));
    const credential = await google(who, { nonce, ...claims }, audience);
    return { answer: await send("/login", "POST", { ...OURS, cookie }, { credential }), cookie, credential };
  }
  async function enter(who: string): Promise<Call & { cookie: string }> {
    const { answer } = await login(who);
    expect(answer.status).toBe(200);
    const cookie = `__Host-gymmr=${cookiesOf(answer)["__Host-gymmr"]}`;
    return Object.assign((method: string, path: string, body?: unknown) => send(path, method, { ...OURS, cookie }, body), { cookie });
  }
  return { ...server, store, gyms: store.gyms, send, login, enter };
}

/** Two gyms that have nothing to do with each other. */
function two() {
  const all = site();
  const { gyms } = all;
  const atlas = gyms.create("Atlas", "dona@example.com");
  const vila = gyms.create("Vila", "marcos@example.com");
  gyms.enroll(atlas, ["ana@example.com", "bia@example.com"]);
  gyms.enroll(vila, ["caio@example.com"]);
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

test("only who has a place here gets in, and nobody else is told why", async () => {
  const { login, gyms } = site();
  const gym = gyms.create("Atlas", "dona@example.com");
  gyms.enroll(gym, ["ana@example.com"]);
  for (const who of ["admin", "dona", "ana"]) expect((await login(who)).answer.status).toBe(200);
  expect((await login("DONA")).answer.status).toBe(200);
  const { answer } = await login("stranger");
  expect(answer.status).toBe(403);
  expect(await answer.json()).toEqual({ error: "no_access" });
  expect(cookiesOf(answer)["__Host-gymmr"]).toBeUndefined();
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
    ["POST", "/admin/gyms", { name: "Nova", owner: "x@example.com" }, [200, 403, 403, 403, 401]],
    ["PATCH", `/admin/gyms/${vila}`, { app: false }, [200, 403, 403, 403, 401]],
    ["GET", `/gyms/${atlas}`, undefined, [404, 200, 404, 404, 401]],
    ["GET", `/gyms/${vila}`, undefined, [404, 404, 200, 404, 401]],
    ["GET", "/gyms/nothing", undefined, [404, 404, 404, 404, 401]],
    ["POST", `/gyms/${atlas}/students`, { emails: ["new@example.com"] }, [404, 200, 404, 404, 401]],
    // Another gym's student, by way of their gym and by way of one's own.
    ["DELETE", `/gyms/${vila}/students/${caio}`, undefined, [404, 404, 200, 404, 401]],
    ["DELETE", `/gyms/${atlas}/students/${student(atlas, "bia").id}`, undefined, [404, 200, 404, 404, 401]],
    ["GET", "/mine", undefined, [200, 403, 403, 200, 401]],
    ["PUT", `/mine/presence/${atlas}`, { shares: true }, [404, 404, 404, 200, 401]],
    ["PUT", `/mine/presence/${vila}`, { shares: true }, [404, 404, 404, 404, 401]],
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
  expect(await status(dona("GET", `/gyms/${atlas}`))).toBe(401);
  const nova = await enter("nova");
  expect(await status(ana("GET", "/mine"))).toBe(200);
  expect(await status(nova("DELETE", `/gyms/${atlas}/students/${student(atlas, "ana").id}`))).toBe(200);
  expect(await status(ana("GET", "/mine"))).toBe(401);
  expect(await status(bia("GET", "/mine"))).toBe(200);
  // Being back on the list does not bring the old session back.
  gyms.enroll(atlas, ["ana@example.com"]);
  expect(await status(ana("GET", "/mine"))).toBe(401);
  // The admin's list is on the server, which starts again when it changes.
  const later = site(store, { ALLOWED_EMAILS: "other@example.com" });
  expect(await status(later.send("/admin/gyms", "GET", { cookie: admin.cookie }))).toBe(401);
});

test("nobody becomes the admin through the site", async () => {
  const { enter, atlas } = two();
  const dona = await enter("dona");
  expect(await status(dona("PATCH", `/admin/gyms/${atlas}`, { app: true }))).toBe(403);
  await dona("POST", `/gyms/${atlas}/students`, { emails: ["dona@example.com"], app: true, admin: true });
  expect(await json(dona("GET", "/me"))).toMatchObject({ admin: false, app: false });
});

// --- The gym ---

test("the admin makes gyms that start with the app off, and sees who wrote", async () => {
  const { enter, store } = site();
  const admin = await enter("admin");
  store.saveContact("academia", "Maria", "m@example.org", "Atlas");
  expect((await json(admin("GET", "/admin/contacts"))).contacts).toMatchObject([{ name: "Maria", gym: "Atlas", email: "m@example.org" }]);
  const { id } = await json(admin("POST", "/admin/gyms", { name: " Atlas ", owner: " Dona@Example.com " }));
  expect(await json(admin("GET", "/admin/gyms"))).toEqual({ gyms: [{ id, name: "Atlas", owner: "dona@example.com", app: false, students: 0, joined: 0 }] });
  expect(await status(admin("PATCH", `/admin/gyms/${id}`, { app: true }))).toBe(200);
  expect((await json(admin("GET", "/admin/gyms"))).gyms[0]).toMatchObject({ name: "Atlas", owner: "dona@example.com", app: true });
  for (const wrong of [{ name: "A", owner: "dona@example.com" }, { name: "Atlas", owner: "dona" }, {}]) expect(await status(admin("POST", "/admin/gyms", wrong))).toBe(400);
  expect(await status(admin("PATCH", "/admin/gyms/nothing", { app: true }))).toBe(404);
});

test("a list of students goes in at once, and the owner is told only about it", async () => {
  const { enter, atlas, vila } = two();
  const dona = await enter("dona");
  // Caio is in the other gym, and there is no telling.
  expect(await json(dona("POST", `/gyms/${atlas}/students`, { emails: [" Caio@Example.com", "caio@example.com", "ana@example.com", "wrong@"] }))).toEqual({ added: 1, repeated: 1, wrong: ["wrong@"] });
  const { students } = await json(dona("GET", `/gyms/${atlas}`));
  expect(students.map((one: any) => [one.email, one.joined, one.presence])).toEqual([["ana@example.com", null, null], ["bia@example.com", null, null], ["caio@example.com", null, null]]);
  await enter("ana");
  expect((await json(dona("GET", `/gyms/${atlas}`))).students[0].joined).toBeString();
  expect((await json((await enter("marcos"))("GET", `/gyms/${vila}`))).students).toHaveLength(1);
  expect(await status(dona("POST", `/gyms/${atlas}/students`, { emails: Array.from({ length: 1001 }, (_, i) => `a${i}@example.com`) }))).toBe(400);
});

test("a gym sees the days somebody trains only while they want it to, and nothing else ever", async () => {
  const { enter, atlas, store, student, gyms } = two();
  const [dona, ana] = [await enter("dona"), await enter("ana")];
  store.saveAthlete("google:ana", athlete({ weightKg: 71, injuries: ["MarcaDor"] }));
  store.saveWeights("google:ana", [{ day: MONDAY, kg: 71.3 }]);
  for (const [id, date] of [["a", "2026-12-30"], ["b", "2027-01-02"], ["c", MONDAY], ["d", MONDAY], ["e", "2027-01-05"]] as const) store.saveLog("google:ana", day(id, date, 14));
  const seen = async () => (await json(dona("GET", `/gyms/${atlas}`))).students.find((one: any) => one.email === "ana@example.com");

  expect((await seen()).presence).toBeNull();
  await ana("PUT", `/mine/presence/${atlas}`, { shares: true });
  // Only this month, up to today, and a day with two workouts is one day.
  expect(await seen()).toEqual({ id: student(atlas, "ana").id, email: "ana@example.com", joined: expect.any(String), presence: { days: 2, last: MONDAY } });
  const all = await (await dona("GET", `/gyms/${atlas}`)).text();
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

// --- The app ---

test("being on a gym's list opens the app only while the gym has it", async () => {
  const { url, gyms, atlas, student, store } = two();
  const open = async () => fetch(`${url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken: await google("ana") }) });
  expect((await open()).status).toBe(401);
  gyms.change(atlas, { app: true });
  const { token } = (await (await open()).json()) as { token: string };
  const use = () => status(fetch(`${url}/v1/training`, { headers: { authorization: `Bearer ${token}` } }));
  expect(await use()).toBe(200);
  // A token of the app is not one of the site, nor the other way around.
  expect(await status(fetch(`${url}/painel/api/me`, { headers: { cookie: `__Host-gymmr=${token}` } }))).toBe(401);
  gyms.change(atlas, { app: false });
  expect(await use()).toBe(401);
  gyms.change(atlas, { app: true });
  expect(await use()).toBe(200);
  store.saveLog("google:ana", day("a", MONDAY, 14));
  gyms.remove(atlas, student(atlas, "ana").id);
  expect([await use(), (await open()).status]).toEqual([401, 401]);
  expect(store.logs("google:ana")).toHaveLength(1);
});

test("a session of the site does not open the app", async () => {
  const { enter, url } = site();
  const { cookie } = await enter("admin");
  expect(await status(fetch(`${url}/v1/training`, { headers: { authorization: `Bearer ${cookie.split("=")[1]}` } }))).toBe(401);
  expect(await status(fetch(`${url}/v1/training`, { headers: { cookie } }))).toBe(401);
});

test("on Sundays nothing is spent on whoever lost the app", async () => {
  const { as, coach, gyms, atlas, store } = two();
  gyms.change(atlas, { app: true });
  const ana = await as("ana");
  await ana("PUT", "/athlete", { ...athlete(), gym: { id: "g", equipment: { Dumbbells: "Yes" }, saved: true } });
  await ana("GET");
  store.saveMonth("google:ana", { id: "m", number: 1, start: MONDAY, title: "", why: "", weeks: [1, 2, 3, 4].map((number) => ({ number, start: addDays(MONDAY, (number - 1) * 7), focus: "", workouts: [] })) });
  store.markPlanned("google:ana", MONDAY);
  store.saveLog("google:ana", day("a", MONDAY, 14));
  world.clock = new Date("2027-01-10T23:30:00Z");
  gyms.change(atlas, { app: false });
  await coach.tick();
  expect(world.asked).toHaveLength(0);
  gyms.change(atlas, { app: true });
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
  gyms.change(atlas, { app: true });
  const [app, web] = [await as("ana"), await enter("ana")];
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

test("the pages behind the sign-in run only what is ours, and Google's button only where it is", async () => {
  const app = website(new Store(":memory:"));
  const policy = async (path: string) => (await app.request(path)).headers.get("content-security-policy")!;
  expect(await policy("/painel")).toContain("script-src 'self';");
  expect(await policy("/painel")).not.toContain("google");
  expect(await policy("/entrar")).toContain("script-src 'self' https://accounts.google.com/gsi/client;");
  for (const path of ["/painel", "/entrar"]) expect(await policy(path)).toContain("frame-ancestors 'none'");
});

import { expect, test } from "bun:test";
import { rulesVersion } from "../src/legal";
import { ENOUGH_REPORTS, shown } from "../src/social";
import { Store } from "../src/store";
import { fresh, MONDAY, start, world } from "./world";

fresh();

const entry = (id: string, ...sets: [kg: number, reps: number][]) => ({
  id, planned: { sets: 1, reps: 10, kg: 40 }, sets: sets.map(([kg, reps]) => ({ kg, reps, feel: "Hard" as const })),
});
const log = (id: string, day: string, entries: ReturnType<typeof entry>[], title = "Peito e tríceps") => ({
  id, workout: null, week: MONDAY, day, title, minutes: 50, end: "Done" as const, pains: [{ place: "MarcaDor" }], changes: ["MarcaMudanca"], entries,
});
const FIRST = log("one", "2027-01-04", [entry("db-bench-press", [20, 10], [22, 8])]);
const SECOND = log("two", "2027-01-05", [entry("db-bench-press", [24, 10])], "Treino com joelho machucado");

const json = async <T = any>(answer: Promise<Response>) => (await (await answer).json()) as T;
/** What was refused, and why. */
const why = async (answer: Promise<Response>) => { const got = await answer; return [got.status, ((await got.json()) as { error?: string }).error]; };
const photo = async () => Buffer.from(await Bun.file("web/assets/hero.webp").bytes()).toString("base64");

/** @param who of these has the profile on. The others only have an account. */
async function town(who: string[], changes: Record<string, string> = {}) {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const store = new Store(":memory:");
  for (const one of ["ana", "bia", "caio", "duda", "eva"]) {
    store.accounts.accept(`google:${one}`, world.clock);
    store.accounts.create({ person: `google:${one}`, email: `${one}@example.com` });
    store.accounts.choose(`google:${one}`, "individual");
  }
  const server = start({ ALLOWED_EMAILS: "admin@example.com", ...changes }, store);
  const all: Record<string, Awaited<ReturnType<typeof server.as>>> = {};
  const ids: Record<string, string> = {};
  const call = (one: string) => (method: string, path = "", body?: unknown) => all[one]!(method, path, body, "social");
  for (const one of ["ana", "bia", "caio", "duda", "eva", "admin"]) all[one] = await server.as(one);
  for (const one of who) ids[one] = (await json(call(one)("PUT", "/me", about(one)))).me.id;
  const post = async (one: string, workout = FIRST, more = {}) => {
    await all[one]!("POST", "/logs", { logs: [workout] });
    return json(call(one)("POST", "/posts", { workout: workout.id, ...more }));
  };
  return { store, call, ids, post, training: (one: string) => all[one]! };
}
const about = (one: string, more = {}) => ({ name: one[0]!.toUpperCase() + one.slice(1), handle: `${one}.treina`, rules: rulesVersion, ...more });
const later = () => { world.clock = new Date(world.clock.getTime() + 60_000); };
const feedOf = async (call: Promise<Response>) => (await json<{ posts: { by: { handle: string } }[] }>(call)).posts.map((post) => post.by.handle.split(".")[0]);

test("nobody is in it before they say so, and nothing they did before shows up", async () => {
  const { call, training } = await town(["bia"]);
  await training("ana")("POST", "/logs", { logs: [FIRST] });
  expect((await json(call("ana")("GET"))).me).toBeNull();
  expect((await json(call("bia")("GET", "/people"))).people).toEqual([]);
  expect((await json(call("bia")("GET", "/people?q=ana"))).people).toEqual([]);
  for (const [method, path] of [["GET", "/feed"], ["GET", "/people"], ["GET", "/news"], ["POST", "/posts"]] as const) expect(await why(call("ana")(method, path))).toEqual([409, "off"]);
  // The rules have to be the ones of today.
  expect(await why(call("ana")("PUT", "/me", about("ana", { rules: "old" })))).toEqual([409, "rules"]);
  await call("ana")("PUT", "/me", about("ana"));
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual([]);
  expect((await json(call("bia")("GET", "/people?q=áNA"))).people).toMatchObject([{ name: "Ana", handle: "ana.treina" }]);
});

test("a handle is one person's, and cannot pass for us", async () => {
  const { call } = await town(["bia"]);
  const save = (more: object) => why(call("ana")("PUT", "/me", about("ana", more)));
  expect(await save({ handle: "BIA.treina" })).toEqual([409, "taken"]);
  for (const handle of ["ab", "gymmr", "su_porte", "a b", "1234", "ana@x", "x".repeat(21)]) expect(await save({ handle })).toEqual([409, "handle"]);
  for (const name of ["", "  ", "a\u202eb", "a\nb", "\u200d", "...", "x".repeat(41)]) expect(await save({ name })).toEqual([409, "name"]);
  expect((await call("ana")("PUT", "/me", about("ana", { bio: "Força 👨‍👩‍👧 ❤️" }))).status).toBe(200);
});

test("a post says what was lifted, and nothing about pain, feelings, the body or what was said", async () => {
  const { call, post, training } = await town(["ana", "bia"]);
  await post("ana");
  const { post: second } = await post("ana", SECOND, { caption: "  Bora\n\n\n\nmais  ", scene: "Night" });
  expect(second.workout).toEqual({ title: "Peito", day: "2027-01-05", minutes: 50, kilos: 480, lines: [{ id: "db-bench-press", sets: [{ kg: 24, reps: 10 }], best: true }] });
  expect(second).toMatchObject({ caption: "Bora\n\nmais", scene: "Night", mine: true, cheers: {}, comments: 0 });
  const text = await (await call("bia")("GET", "/feed")).text();
  for (const secret of ["Marca", "joelho", "feel", "Hard", "google:", "example.com", "planned"]) expect(text).not.toContain(secret);
  // The same one does not go up twice, and one that is not kept here does not go up at all.
  expect(await why(call("ana")("POST", "/posts", { workout: "two" }))).toEqual([409, "posted"]);
  expect(await why(call("ana")("POST", "/posts", { workout: "three" }))).toEqual([409, "no_workout"]);
  expect(await why(call("bia")("POST", "/posts", { workout: "one" }))).toEqual([409, "no_workout"]);
  // Put right on the phone, it is put right here.
  await training("ana")("POST", "/logs", { logs: [{ ...SECOND, entries: [entry("db-bench-press", [21, 10])] }] });
  expect((await json(call("bia")("GET", `/posts/${second.id}`))).post.workout).toMatchObject({ kilos: 420, lines: [{ best: false }] });
});

test("what the body weighs cannot be worked out", () => {
  const body = log("x", MONDAY, [entry("push-up", [78, 10])], "Peito");
  expect(shown(body, [body])).toMatchObject({ kilos: 0, lines: [{ sets: [{ kg: 0, reps: 10 }] }] });
  expect(shown(log("y", MONDAY, []), [])).toBeNull();
});

test("everybody sees everybody, or only who follow each other, by one setting", async () => {
  const open = await town(["ana", "bia"]);
  await open.post("ana");
  expect(await feedOf(open.call("bia")("GET", "/feed"))).toEqual(["ana"]);
  expect(await feedOf(open.call("bia")("GET", "/feed?of=following"))).toEqual([]);

  const { call, ids, post } = await town(["ana", "bia"], { FEED_AUDIENCE: "mutual" });
  later();
  const { post: made } = await post("ana");
  const seen = () => feedOf(call("bia")("GET", "/feed"));
  expect(await seen()).toEqual([]);
  await call("bia")("PUT", `/people/${ids.ana}/follow`);
  expect(await seen()).toEqual([]);
  expect(await why(call("bia")("GET", `/posts/${made.id}`))).toEqual([409, "gone"]);
  expect((await json(call("bia")("GET", `/people/${ids.ana}`))).posts).toEqual([]);
  expect((await json(call("ana")("GET", "/news"))).news).toMatchObject([{ kind: "follow", fresh: true, follows: false, by: { name: "Bia" } }]);
  await call("ana")("PUT", `/people/${ids.bia}/follow`);
  expect(await seen()).toEqual(["ana"]);
});

test("cheers and comments are counted once, and told to whoever posted", async () => {
  const { call, post } = await town(["ana", "bia"]);
  const { post: made } = await post("ana");
  const bia = call("bia");
  later();
  await bia("PUT", `/posts/${made.id}/cheer`, { kind: "strong" });
  await bia("PUT", `/posts/${made.id}/cheer`, { kind: "beast" });
  await bia("POST", `/posts/${made.id}/comments`, { text: "Monstro" });
  expect(await why(bia("POST", `/posts/${made.id}/comments`, { text: "  " }))).toEqual([400, "bad_request"]);
  const got = await json(bia("GET", `/posts/${made.id}`));
  expect(got.post).toMatchObject({ cheers: { beast: 1 }, cheered: "beast", comments: 1, mine: false });
  expect((await json(call("ana")("GET"))).news).toBe(2);
  expect((await json(call("ana")("GET", "/news"))).news.map((one: any) => [one.kind, one.fresh]).sort()).toEqual([["cheer", true], ["comment", true]]);
  later();
  expect((await json(call("ana")("GET"))).news).toBe(0);
  // Whoever posted may take a comment off, and a stranger may not.
  const [comment] = got.comments;
  await call("caio")("PUT", "/me", about("caio"));
  expect(await why(call("caio")("DELETE", `/comments/${comment.id}`))).toEqual([409, "gone"]);
  expect(await why(call("caio")("DELETE", `/posts/${made.id}`))).toEqual([409, "gone"]);
  expect((await call("ana")("DELETE", `/comments/${comment.id}`)).status).toBe(200);
  await bia("PUT", `/posts/${made.id}/cheer`, { kind: null });
  expect((await json(bia("GET", `/posts/${made.id}`))).post).toMatchObject({ cheers: {}, cheered: null, comments: 0 });
});

test("blocking makes two people strangers, both ways", async () => {
  const { call, ids, post } = await town(["ana", "bia", "caio"]);
  const { post: made } = await post("ana", FIRST, { photo: await photo() });
  await call("bia")("PUT", `/people/${ids.ana}/follow`);
  await call("bia")("POST", `/posts/${made.id}/comments`, { text: "oi" });
  await call("ana")("PUT", `/people/${ids.bia}/block`);
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual([]);
  expect((await json(call("bia")("GET", "/people?q=ana"))).people).toEqual([]);
  for (const path of [`/people/${ids.ana}`, `/posts/${made.id}`, `/pictures/${made.photo}`, `/people/${ids.ana}/followers`]) expect(await why(call("bia")("GET", path))).toEqual([409, "gone"]);
  expect(await why(call("bia")("PUT", `/people/${ids.ana}/follow`))).toEqual([409, "gone"]);
  expect((await json(call("ana")("GET", `/posts/${made.id}`))).comments).toEqual([]);
  expect((await json(call("caio")("GET", `/posts/${made.id}`))).comments).toHaveLength(1);
  // Bia going away and coming back does not get around it.
  await call("bia")("DELETE", "/me");
  await call("bia")("PUT", "/me", about("bia"));
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual([]);
  const { people } = await json(call("ana")("GET", "/blocked"));
  expect(people).toMatchObject([{ name: "Bia" }]);
  await call("ana")("DELETE", `/people/${people[0].id}/block`);
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual(["ana"]);
});

test("a picture is made again, and only goes to who may see it", async () => {
  const { call, post } = await town(["ana", "bia"]);
  const { post: made } = await post("ana", FIRST, { photo: await photo() });
  const got = await call("bia")("GET", `/pictures/${made.photo}`);
  expect([got.status, got.headers.get("content-type"), got.headers.get("cache-control")]).toEqual([200, "image/webp", "private, max-age=86400"]);
  expect(await why(call("caio")("GET", `/pictures/${made.photo}`))).toEqual([409, "gone"]);
  expect(await why(call("ana")("PUT", "/me", about("ana", { photo: Buffer.from("<svg/>").toString("base64") })))).toEqual([409, "picture"]);
  const { me } = await json(call("ana")("PUT", "/me", about("ana", { photo: await photo() })));
  expect((await call("bia")("GET", `/pictures/${me.photo}`)).status).toBe(200);
  // Not saying anything about it leaves it, and taking it off erases it.
  expect((await json(call("ana")("PUT", "/me", about("ana")))).me.photo).toBe(me.photo);
  expect((await json(call("ana")("PUT", "/me", about("ana", { photo: null })))).me.photo).toBeNull();
  expect(await why(call("bia")("GET", `/pictures/${me.photo}`))).toEqual([409, "gone"]);
});

test("what enough people report is out of sight until the admin decides", async () => {
  const { call, ids, post, store } = await town(["ana", "bia", "caio", "duda", "eva"]);
  const { post: made } = await post("ana");
  const report = (one: string) => call(one)("POST", "/reports", { kind: "post", id: made.id, reason: "abuse" });
  await report("bia");
  await report("bia");
  await report("caio");
  expect(await feedOf(call("eva")("GET", "/feed"))).toEqual(["ana"]);
  await report("duda");
  expect(ENOUGH_REPORTS).toBe(3);
  expect(await feedOf(call("eva")("GET", "/feed"))).toEqual([]);
  expect((await json(call("ana")("GET", "/feed"))).posts).toMatchObject([{ hidden: true }]);
  expect(await why(call("ana")("GET", "/reports/open"))).toEqual([409, "gone"]);
  expect((await json(call("ana")("GET"))).reports).toBeUndefined();
  const admin = call("admin");
  expect((await json(admin("GET"))).reports).toBe(1);
  const open = await admin("GET", "/reports/open");
  const text = await open.text();
  expect(JSON.parse(text).reports).toMatchObject([{ kind: "post", id: made.id, reasons: { abuse: 3 }, hidden: true, by: { name: "Ana", barred: false } }]);
  expect(text).not.toContain("Bia");
  await admin("PUT", "/reports/open", { kind: "post", id: made.id, how: "keep" });
  expect(await feedOf(call("eva")("GET", "/feed"))).toEqual(["ana"]);

  await call("bia")("POST", "/reports", { kind: "profile", id: ids.ana, reason: "fake" });
  await admin("PUT", "/reports/open", { kind: "profile", id: ids.ana, how: "bar" });
  expect(await feedOf(call("eva")("GET", "/feed"))).toEqual([]);
  expect(await why(call("ana")("GET", "/feed"))).toEqual([409, "barred"]);
  // Starting over does not get them back in.
  await call("ana")("DELETE", "/me");
  expect(await why(call("ana")("PUT", "/me", about("ana")))).toEqual([409, "barred"]);
  expect(store.log("google:ana", "one")).not.toBeNull();
});

test("the admin takes any post down", async () => {
  const { call, post } = await town(["ana", "bia"]);
  const { post: made } = await post("ana");
  await call("admin")("PUT", "/me", about("chefe"));
  expect((await call("admin")("DELETE", `/posts/${made.id}`)).status).toBe(200);
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual([]);
});

test("hiding keeps everything out of sight, and erasing leaves nothing", async () => {
  const { call, ids, post, store, training } = await town(["ana", "bia"]);
  const { post: made } = await post("ana", FIRST, { photo: await photo() });
  await post("bia");
  const [other] = (await json(call("ana")("GET", `/people/${ids.bia}`))).posts;
  await call("ana")("POST", `/posts/${other.id}/comments`, { text: "boa" });
  await call("ana")("PUT", `/posts/${other.id}/cheer`, { kind: "respect" });
  await call("ana")("PUT", `/people/${ids.bia}/follow`);
  await call("bia")("PUT", `/posts/${made.id}/cheer`, { kind: "respect" });

  await call("ana")("PUT", "/me/shown", { shown: false });
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual(["bia"]);
  expect((await json(call("bia")("GET", `/posts/${other.id}`))).post).toMatchObject({ comments: 0, cheers: {} });
  expect(await why(call("ana")("GET", "/feed"))).toEqual([409, "off"]);
  await call("ana")("PUT", "/me/shown", { shown: true });
  expect(await feedOf(call("bia")("GET", "/feed"))).toEqual(["bia", "ana"]);

  // From the app, everything goes with the training.
  await training("ana")("DELETE");
  expect(store.holds("google:ana")).toBe(false);
  const db = (store as unknown as { db: import("bun:sqlite").Database }).db;
  for (const [table, column] of [["profile", "person"], ["post", "person"], ["comment", "person"], ["cheer", "person"], ["picture", "person"], ["follow", "person"], ["report", "person"]]) {
    expect(db.query(`SELECT 1 FROM ${table} WHERE ${column} = 'google:ana'`).all()).toEqual([]);
  }
  expect(db.query("SELECT 1 FROM cheer").all()).toEqual([]);
});

test("the gym shows only while it is theirs, and goes first in who to follow", async () => {
  const { call, ids, store } = await town(["bia", "caio"]);
  const gym = store.gyms.create("Ferro", "dono@example.com");
  store.gyms.enroll(gym, ["ana@example.com", "bia@example.com"]);
  await call("bia")("PUT", "/me", about("bia", { gym }));
  expect((await json(call("caio")("GET", `/people/${ids.bia}`))).profile.gym).toBeNull();
  for (const one of ["ana", "bia"]) store.gyms.answer(gym, `${one}@example.com`, true);
  for (const one of ["ana", "bia"]) await call(one)("PUT", "/me", about(one, { gym }));
  expect((await json(call("ana")("GET"))).gyms).toEqual([{ id: gym, name: "Ferro" }]);
  expect((await json(call("ana")("GET", "/people"))).people.map((one: any) => one.name)).toEqual(["Bia", "Caio"]);
  expect((await json(call("caio")("GET", `/people/${ids.bia}`))).profile.gym).toBe("Ferro");
  store.gyms.remove(gym, store.gyms.students(gym).find((one) => one.email.startsWith("bia"))!.id);
  expect((await json(call("caio")("GET", `/people/${ids.bia}`))).profile.gym).toBeNull();
});

test("the feed comes in pages, the newest first", async () => {
  const { call, post } = await town(["ana"]);
  for (let i = 0; i < 18; i++) await post("ana", { ...FIRST, id: `w${i}` });
  const first = (await json(call("ana")("GET", "/feed"))).posts;
  const rest = (await json(call("ana")("GET", `/feed?before=${first.at(-1).at}`))).posts;
  expect([first.length, rest.length, new Set([...first, ...rest].map((one: any) => one.id)).size]).toEqual([15, 3, 18]);
});

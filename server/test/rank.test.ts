import { expect, test } from "bun:test";
import { CATALOG } from "../src/catalog";
import type { Athlete, Log } from "../src/data";
import { rulesVersion } from "../src/legal";
import { ENOUGH, rankOf } from "../src/rank";
import { Store } from "../src/store";
import { altitude, countsFor, goal, marks, nextStep, standing, starts, type Who } from "../src/strength";
import { fresh, start, world } from "./world";

fresh();

const TODAY = "2027-01-13";
const MAN: Who = { sex: "Male", kg: 78 };
const athlete = (facts: Record<string, unknown> = {}): Athlete => ({
  notice: 4, zone: "America/Sao_Paulo",
  profile: { id: "p", skipped: [], facts: Object.fromEntries(Object.entries({ sex: "Male", weightKg: 78, ...facts }).map(([id, value]) => [id, { value: value as any, sure: true, by: "Athlete" }])) },
  gym: { id: "g", name: "", saved: true, equipment: Object.fromEntries([...new Set(CATALOG.flatMap((one) => one.needs))].map((one) => [one, "Yes" as const])) },
});
type Set = [id: string, kg: number, reps: number];
let count = 0;
const log = (day: string, sets: Set[], more: Partial<Log> = {}): Log => ({
  id: `log${count++}`, workout: null, week: "2027-01-04", day, title: "", minutes: 50, end: "Done", pains: [], changes: [],
  entries: sets.map(([id, kg, reps]) => ({ id, planned: { sets: 1, reps, kg }, sets: [{ kg, reps, feel: "Good" as const }] })), ...more,
});
const chest = (logs: Log[], who = athlete()) => rankOf(who, [], logs, TODAY).muscles.find((one) => one.muscle === "Chest")!;
/** Something for more muscles than it takes. */
const WHOLE: Set[] = [["bench-press", 60, 8], ["lat-pulldown", 55, 10], ["ohp", 40, 8], ["barbell-curl", 26, 10], ["tricep-pushdown", 27.5, 12], ["squat", 80, 8], ["leg-curl", 40, 12], ["dumbbell-calf-raise", 22, 15], ["cable-crunch", 40, 15]];

test("the scale is the one of those who compete, and its top is out of reach for almost everybody", () => {
  // The middle of the table for 74 and 83 kilos, 1.58 and 1.56 times the body.
  const from = starts("bench", MAN);
  expect(Math.round(from[6]!)).toBe(123);
  expect(from[5]! / from[6]!).toBeCloseTo(1.19 / 1.56, 2);
  expect(from[7]! / from[6]!).toBeCloseTo(1.96 / 1.56, 2);
  expect(marks(MAN).at(-1)).toEqual({ division: "God", bench: 142, squat: 206, deadlift: 242 });
  for (const who of [MAN, { sex: "Female", kg: 60 }, { sex: null, kg: 70 }, { sex: "Male", kg: 180 }, { sex: "Female", kg: 38 }] as Who[]) {
    for (const lift of ["bench", "squat", "deadlift"] as const) expect(starts(lift, who)).toEqual([...starts(lift, who)].sort((a, b) => a - b));
  }
});

test("a goal is what it takes for the next step, and never a single repetition", () => {
  for (const one of CATALOG.filter(({ id }) => countsFor(id).length)) {
    for (const high of [0.1, 1.4, 3.7, 4.5, 6.9, 7.8]) {
      const next = nextStep(high)!;
      const set = goal(one.id, next, 10, MAN);
      if (!set) continue;
      expect(altitude(one.id, set.kg, set.reps, MAN)!).toBeGreaterThanOrEqual(next - 1e-6);
      if (set.kg && one.load !== "added") expect(set.reps).toBeGreaterThanOrEqual(5);
    }
  }
  expect(standing(8.4)).toEqual({ division: "God", step: 1, progress: expect.any(Number) });
  expect(standing(nextStep(7.7)!).division).toBe("God");
  expect(standing(nextStep(3.1)!)).toMatchObject({ division: "Platinum", step: 2 });
});

test("light work takes nobody past the middle, and what makes no sense counts for nothing", () => {
  expect(standing(altitude("bodyweight-squat", 0, 400, MAN)!).division).toBe("Diamond");
  expect(altitude("bench-press", 600, 8, MAN)).toBeNull();
  expect(altitude("bird-dog", 0, 30, MAN)).toBeNull();
  expect(altitude("treadmill-running", 0, 30, MAN)).toBeNull();
  // Lifting oneself counts what one weighs.
  expect(altitude("pull-up", 0, 8, MAN)!).toBeGreaterThan(altitude("pull-up", 0, 2, MAN)!);
});

test("it takes two workouts, so one wrong number changes nothing", () => {
  expect(chest([log("2027-01-05", [["bench-press", 60, 8]])])).toMatchObject({ standing: null, once: true, by: null });
  const two = chest([log("2027-01-05", [["bench-press", 60, 8]]), log("2027-01-07", [["bench-press", 62, 8]])]);
  expect(two).toMatchObject({ standing: { division: "Platinum" }, by: { exercise: "bench-press", kg: 60, reps: 8, day: "2027-01-05" }, once: false });
  // The same day twice is still one.
  expect(chest([log("2027-01-05", [["bench-press", 60, 8]]), log("2027-01-05", [["bench-press", 62, 8]])]).standing).toBeNull();
  const typo = chest([log("2027-01-05", [["bench-press", 60, 8]]), log("2027-01-07", [["bench-press", 60, 8]]), log("2027-01-09", [["bench-press", 160, 8]])]);
  expect(typo.standing).toEqual(chest([log("2027-01-05", [["bench-press", 60, 8]]), log("2027-01-07", [["bench-press", 60, 8]])]).standing);
});

test("resting takes nothing away", () => {
  const old = [log("2025-03-05", [["bench-press", 60, 8]]), log("2025-03-07", [["bench-press", 60, 8]])];
  expect(chest(old).standing).not.toBeNull();
  expect(chest([...old, log("2027-01-05", [["bench-press", 40, 8]]), log("2027-01-07", [["bench-press", 40, 8]])]).standing).toEqual(chest(old).standing);
});

test("pushing through pain earns nothing, and nobody who hurts gets a goal", () => {
  const good = [log("2026-11-05", [["bench-press", 60, 8]]), log("2026-11-07", [["bench-press", 60, 8]])];
  const heavy: Set[] = [["bench-press", 80, 8]];
  expect(chest([log("2026-11-05", heavy, { end: "Stopped" }), log("2026-11-07", heavy, { end: "Stopped" })]).standing).toBeNull();
  const hurt = { pains: [{ place: "Ombro direito", exercise: "bench-press" }] };
  expect(chest([...good, log("2026-11-10", heavy, hurt), log("2026-11-12", heavy, hurt)]).standing).toEqual(chest(good).standing);
  // A place without the exercise takes out whatever is hard on it.
  const place = { pains: [{ place: "Ombro direito" }] };
  expect(chest([...good, log("2026-11-10", heavy, place), log("2026-11-12", heavy, place)]).standing).toEqual(chest(good).standing);

  expect(chest(good).next).toEqual({ exercise: "bench-press", kg: 64, reps: 8 });
  expect(chest([...good, log("2027-01-10", [["squat", 60, 8]], { pains: [{ place: "Ombro direito", exercise: "bench-press" }] })])).toMatchObject({ next: null, hurts: true, standing: chest(good).standing });
  expect(chest(good, athlete({ injuries: ["Ombro direito, dói sempre"] }))).toMatchObject({ next: null, hurts: true });
  expect(chest(good, athlete({ clearance: "NeedsDoctor" })).next).toBeNull();
});

test("eight muscles make the division, so a leg that cannot train leaves nobody out", () => {
  const some = rankOf(athlete(), [], [log("2027-01-05", WHOLE.slice(0, 3)), log("2027-01-07", WHOLE.slice(0, 3))], TODAY);
  expect(some).toMatchObject({ overall: null, missing: ENOUGH - 3 });
  const upper: Set[] = [["bench-press", 60, 8], ["lat-pulldown", 55, 10], ["ohp", 40, 8], ["barbell-curl", 26, 10], ["tricep-pushdown", 27.5, 12], ["shrug", 80, 12], ["cable-crunch", 40, 15], ["cable-pallof-press", 20, 12]];
  expect(rankOf(athlete(), [], [log("2027-01-05", upper), log("2027-01-07", upper)], TODAY)).toMatchObject({ missing: 0, overall: { division: "Platinum" } });
});

// --- The board ---

const json = async (answer: Promise<Response>) => (await answer).json() as Promise<any>;
async function town(who: string[]) {
  world.clock = new Date(`${TODAY}T12:00:00Z`);
  const store = new Store(":memory:");
  const server = start({ ALLOWED_EMAILS: "admin@example.com" }, store);
  const call: Record<string, Awaited<ReturnType<typeof server.as>>> = {};
  const ids: Record<string, string> = {};
  for (const one of who) {
    const person = `google:${one}`;
    store.accounts.accept(person, world.clock);
    store.accounts.create({ person, email: `${one}@example.com` });
    store.accounts.choose(person, "individual");
    call[one] = await server.as(one);
    await call[one]!("PUT", "/athlete", athlete());
  }
  const train = async (one: string, more: number, days = ["2027-01-05", "2027-01-07"]) =>
    expect((await call[one]!("POST", "/logs", { logs: days.map((day) => log(day, WHOLE.map(([id, kg, reps]): Set => [id, kg + more, reps]))) })).status).toBe(200);
  const join = async (one: string) => {
    ids[one] = (await json(call[one]!("PUT", "/me", { name: one, handle: `${one}.treina`, rules: rulesVersion }, "social"))).me.id;
    expect((await call[one]!("PUT", "/shown", { shown: true }, "rank")).status).toBe(200);
  };
  const board = async (one: string, among = "everyone") => ((await json(call[one]!("GET", `/board?among=${among}`, undefined, "rank"))).people as { name: string }[]).map(({ name }) => name);
  return { store, call, ids, train, join, board };
}

test("nobody is on the board without asking, and it never says by how much", async () => {
  const { call, train, join, board } = await town(["ana", "bia", "caio"]);
  for (const [one, more] of [["ana", 0], ["bia", 10], ["caio", 20]] as const) await train(one, more);
  expect((await call.ana!("PUT", "/shown", { shown: true }, "rank")).status).toBe(409);
  expect((await call.ana!("GET", "/board", undefined, "rank")).status).toBe(409);
  await join("ana");
  expect(await board("ana")).toEqual(["ana"]);
  await join("bia");
  const { people, count } = await json(call.ana!("GET", "/board", undefined, "rank"));
  expect(count).toBe(2);
  expect(people.map((one: any) => [one.place, one.name, one.me])).toEqual([[1, "bia", false], [2, "ana", true]]);
  // With a load next to it, an exact number or a muscle would tell what somebody weighs.
  expect(Object.keys(people[0]).sort()).toEqual(["division", "handle", "id", "me", "name", "photo", "place", "step"]);
  const own = await json(call.ana!("GET", "", undefined, "rank"));
  expect(own).toMatchObject({ shown: true, missing: 0 });
  expect("high" in own).toBe(false);
  await call.bia!("PUT", "/shown", { shown: false }, "rank");
  expect(await board("ana")).toEqual(["ana"]);
});

test("the board leaves out who is gone, who is blocked and who erased everything", async () => {
  const { store, call, ids, train, join, board } = await town(["ana", "bia", "caio", "duda"]);
  await train("ana", 0);
  await train("bia", 10);
  await train("caio", 20, ["2026-11-02", "2026-11-04"]);
  await train("duda", 5);
  for (const one of ["ana", "bia", "caio", "duda"]) await join(one);
  expect(await board("ana")).toEqual(["bia", "duda", "ana"]);
  await call.ana!("PUT", `/people/${ids.duda}/follow`, undefined, "social");
  expect(await board("ana", "following")).toEqual(["duda", "ana"]);
  store.social.profiles.block("google:bia", "google:ana", true, world.clock);
  expect(await board("ana")).toEqual(["duda", "ana"]);
  await call.duda!("DELETE", "");
  expect(await board("ana")).toEqual(["ana"]);
  expect(store.ranks.shown("google:duda")).toBe(false);
  // Leaving the feed leaves the board too, and the division stays theirs.
  store.eraseSocial("google:ana");
  expect(store.ranks.shown("google:ana")).toBe(false);
  expect((await json(call.ana!("GET", "", undefined, "rank"))).overall).not.toBeNull();
});

import { expect, test } from "bun:test";
import { CATALOG, exercise } from "../src/catalog";
import { addDays, type Log, type Month, NOTICE, type Workout } from "../src/data";
import { minutesOf } from "../src/numbers";
import { chat, seated } from "./stage";
import { fresh, start, world } from "./world";

fresh();

type Call = Awaited<ReturnType<typeof seated>>;
const months = async (ana: Call) => ((await (await ana("GET")).json()) as { months: Month[] }).months;
const month = async (ana: Call) => (await months(ana))[0]!;
const [MON, TUE, THU, FRI] = ["s1-seg", "s1-ter", "s1-qui", "s1-sex"];

/** Asks for one change, and gives back the plan or why not. */
const editing = (ana: Call) => {
  let count = 0;
  return async (step: object, more: object = {}) => {
    const answer = await ana("POST", "/edit", { month: "m1", turn: `t${count++}`, step, ...more });
    const body = (await answer.json()) as any;
    if (answer.status === 200) {
      // Whatever came back is what is kept.
      expect(await month(ana)).toEqual(body);
      for (const week of body.weeks) for (const one of week.workouts) {
        expect(one.minutes).toBe(minutesOf(one.items));
        expect(one.items.some((item: any) => item.essential)).toBe(true);
        expect(new Set(one.items.map((item: any) => item.id)).size).toBe(one.items.length);
      }
    }
    return { status: answer.status, error: body.error as string | undefined, message: (body.message ?? "") as string, month: body as Month, at: (id: string) => body.weeks.flatMap((week: any) => week.workouts).find((one: Workout) => one.id === id) as Workout };
  };
};
const ids = (workout: Workout) => workout.items.map((item) => item.id);
const dose = { sets: 3, reps: 10, kg: 10, lightKg: 8, rest: 60 };
const log = (id: string, workout: string, week: string, day: string, changes: Partial<Log> = {}): Log =>
  ({ id, workout, week, day, title: "Treino", minutes: 50, end: "Done", entries: [], pains: [], changes: [], ...changes });

// --- The conversations, whose other half is in WeekCoachTest.kt ---

for (const [name, said] of Object.entries(chat.talks)) {
  test(`the server does what the app was promised, in "${name}"`, async () => {
    const ana = await seated();
    // A new workout has a new id every time.
    const known = JSON.stringify(chat.month);
    const same = (body: any) => JSON.parse(JSON.stringify(body), (key, value) => (key === "id" && typeof value === "string" && /^[0-9a-f-]{36}$/.test(value) && !known.includes(value) ? "new" : value));
    for (const { asked, status, answer } of said) {
      // What hurts and what somebody likes goes to the server before the change does.
      if (asked.step.do === "protect") await ana("PUT", "/athlete", { ...chat.athlete, zone: "America/Sao_Paulo", notice: NOTICE, profile: { ...chat.athlete.profile, facts: { ...chat.athlete.profile.facts, injuries: { value: ["Joelho, dói no treino"] } } } });
      const real = await ana("POST", "/edit", asked);
      expect(same(await real.json())).toEqual(same(answer));
      expect(real.status).toBe(status);
    }
  });
}

test("the conversation of the pictures ends with a workout that fits", () => {
  const last = chat.talks.pictures!.at(-1)!.answer as Month;
  const monday = last.weeks[0]!.workouts[0]!;
  expect(ids(monday)).toEqual(["bench-press", "incline-bench-press", "ohp", "lateral-raise", "tricep-pushdown", "overhead-tricep-extension"]);
  expect(monday.minutes).toBeLessThanOrEqual(50);
});

// --- Every step by itself ---

test("a workout fits any time there is, cutting from the end of what the AI said and giving back what is left", async () => {
  for (const minutes of [10, 20, 30, 40, 50, 55]) {
    const edit = editing(await seated());
    const all = chat.month.weeks[0].workouts[0].items.map((item: any) => ({ id: item.id, amount: item.id === "stationary-bike" ? 8 : item.sets, rest: 0 }));
    const { at } = await edit({ do: "fit", workout: MON, minutes, keep: all });
    const now = at(MON);
    expect(now.minutes).toBeLessThanOrEqual(minutes);
    expect(now.minutes).toBeGreaterThanOrEqual(minutes * 0.8);
    expect(now.items[0]).toMatchObject({ id: "bench-press", kg: 70 });
  }
  // Told to throw almost everything away, it keeps what still fits.
  const edit = editing(await seated());
  const { at } = await edit({ do: "fit", workout: MON, minutes: 50, keep: [{ id: "bench-press", amount: 1, rest: 0 }, { id: "ohp", amount: 1, rest: 0 }, ...["incline-bench-press", "lateral-raise", "tricep-pushdown", "overhead-tricep-extension", "cable-crunch"].map((id) => ({ id, amount: 1, rest: 0 })), { id: "stationary-bike", amount: 0, rest: 0 }] });
  expect(at(MON).minutes).toBeGreaterThanOrEqual(45);
  expect(ids(at(MON))).not.toContain("stationary-bike");
  // With time to spare there is nothing to cut.
  const no = await editing(await seated())({ do: "fit", workout: MON, minutes: 70, keep: chat.month.weeks[0].workouts[0].items.map((item: any) => ({ id: item.id, amount: item.id === "stationary-bike" ? 8 : item.sets, rest: 0 })) });
  expect(no.message).toContain("Não precisa cortar nada");
});

test("only what was asked for changes, as far as it was asked for", async () => {
  const ana = await seated();
  const edit = editing(ana);
  const one = await edit({ do: "remove", workout: MON, items: ["cable-crunch"], scope: "day", why: "Sem abdômen." });
  expect(ids(one.at(MON))).not.toContain("cable-crunch");
  expect(one.at(MON).why).toBe("Sem abdômen.");
  expect(ids(one.at("s2-seg"))).toContain("cable-crunch");
  expect(one.month.weeks[0]!.workouts.slice(1)).toEqual(chat.month.weeks[0].workouts.slice(1));
  const week = await edit({ do: "remove", workout: MON, items: ["cardio"], scope: "week" });
  expect(week.month.weeks[0]!.workouts.flatMap(ids).filter((id) => exercise(id)?.cardio)).toEqual([]);
  expect(week.month.weeks[1]!.workouts.flatMap(ids).filter((id) => exercise(id)?.cardio)).toHaveLength(4);
  const all = await edit({ do: "remove", workout: MON, items: ["cardio"], scope: "month" });
  expect(all.month.weeks.flatMap((one) => one.workouts).flatMap(ids).filter((id) => exercise(id)?.cardio)).toEqual([]);
  // Asked again there is nothing left to take, and it says what there is.
  const again = await edit({ do: "remove", workout: MON, items: ["cable-crunch"], scope: "day" });
  expect(again).toMatchObject({ status: 409, error: "refused" });
  expect(again.message).toContain("bench-press (Supino reto com barra)");
});

test("the weeks ahead follow the load that the AI picked, and not one of their own", async () => {
  const edit = editing(await seated());
  const { month } = await edit({ do: "set", workout: MON, scope: "month", why: "Mais leve.", changes: [{ id: "bench-press", kg: 63 }] });
  expect(month.weeks.map((week) => week.workouts[0]!.items[0]!.kg)).toEqual([63, 64, 66, 68]);
  for (const week of month.weeks) expect(week.workouts[0]!.items[0]!.lightKg).toBeLessThan(week.workouts[0]!.items[0]!.kg);
  const same = await edit({ do: "set", workout: MON, scope: "day", changes: [{ id: "bench-press", kg: 63, sets: 4 }] });
  expect(same.message).toContain("Já está assim");
});

test("what a body cannot do, a gym does not have or a pain rules out is refused with the reason", async () => {
  const ana = await seated();
  const edit = editing(ana);
  const add = (item: string, more = {}) => edit({ do: "add", workout: MON, item, after: "end", ...dose, scope: "day", ...more });
  expect((await add("nao-existe")).message).toContain("não existe no catálogo");
  expect((await add("bench-press")).message).toContain("já está nesse treino");
  expect((await add("bicep-curl", { kg: 60, lightKg: 50 })).message).toContain("halter só é demais");
  expect((await add("bicep-curl", { kg: 0, lightKg: 0 })).message).toContain("falta a carga");
  expect((await add("bicep-curl", { sets: 20 })).message).toContain("sets");
  const facts = (changes: object, gym = chat.athlete.gym) => ana("PUT", "/athlete", { ...chat.athlete, gym, zone: "America/Sao_Paulo", notice: NOTICE, profile: { ...chat.athlete.profile, facts: { ...chat.athlete.profile.facts, ...changes } } });
  await facts({ injuries: { value: ["Ombro, dói no treino"] } });
  expect((await add("arnold-press")).message).toContain("força o lugar que dói");
  await facts({ surgeries: { value: ["Cesárea"] } });
  expect((await add("crunches", { kg: 0, lightKg: 0 })).message).toContain("barriga");
  await facts({}, { ...chat.athlete.gym, equipment: { Dumbbells: "Yes" } });
  expect((await add("leg-press")).message).toContain("a academia não tem");
  // Somebody who would rather not do cardio may still ask for it.
  await facts({ hates: { value: ["Cardio"] } });
  expect(ids((await add("walking", { sets: 1, reps: 10, kg: 0, lightKg: 0, rest: 0 })).at(MON)).at(-1)).toBe("walking");
  await facts({ clearance: { value: "NeedsDoctor" } });
  expect((await add("bicep-curl")).error).toBe("needs_doctor");
});

test("what was done, what is going on and what is over stay as they were", async () => {
  const ana = await seated();
  const edit = editing(ana);
  world.clock = new Date(`${addDays(chat.today, 1)}T19:00:00Z`);
  const remove = (workout: string, item: string) => ({ do: "remove", workout, items: [item], scope: "day" });
  // Monday went by without a workout. It can only be moved.
  expect((await edit(remove(MON!, "cable-crunch"))).message).toContain("já passou");
  expect((await edit({ do: "move", moves: [{ workout: MON, week: chat.today, day: 0 }] })).message).toContain("Já está nesse dia");
  expect((await edit({ do: "move", moves: [{ workout: MON, week: chat.today, day: 2 }] })).at(MON!).day).toBe(2);
  expect((await edit(remove(MON!, "cable-crunch"))).status).toBe(200);
  expect((await edit(remove(TUE!, "face-pull"), { active: TUE })).message).toContain("rolando agora");
  await ana("POST", "/logs", { logs: [log("l1", TUE!, chat.today, addDays(chat.today, 1))] });
  expect((await edit(remove(TUE!, "face-pull"))).message).toContain("já foi feito");
  expect((await edit({ do: "move", moves: [{ workout: TUE, week: chat.today, day: 5 }] })).message).toContain("já foi feito");
  const all = await edit({ do: "remove", workout: TUE, items: ["cardio"], scope: "month" });
  expect(all.at(TUE!)).toEqual(chat.month.weeks[0].workouts[1]);
  expect(all.month.weeks[1]!.workouts.flatMap(ids).filter((id) => exercise(id)?.cardio)).toEqual([]);
  expect((await edit({ do: "undo" })).at(TUE!)).toEqual(chat.month.weeks[0].workouts[1]);
});

test("days trade places, go to the next week, and never take two workouts", async () => {
  const edit = editing(await seated());
  const next = addDays(chat.today, 7);
  const both = await edit({ do: "move", moves: [{ workout: MON, week: chat.today, day: 1 }] });
  expect(both.message).toContain("manda os dois movimentos juntos");
  expect(both.message).toContain("quarta, sábado, domingo");
  const traded = await edit({ do: "move", moves: [{ workout: MON, week: chat.today, day: 1 }, { workout: TUE, week: chat.today, day: 0 }] });
  expect(traded.month.weeks[0]!.workouts.map((one) => one.id)).toEqual([TUE!, MON!, THU!, FRI!]);
  const later = await edit({ do: "move", moves: [{ workout: FRI, week: next, day: 5 }] });
  expect(later.month.weeks.map((week) => week.workouts.length)).toEqual([3, 5, 4, 4]);
  for (const id of [MON, TUE]) expect((await edit({ do: "skip", workout: id })).status).toBe(200);
  expect((await edit({ do: "skip", workout: THU })).message).toContain("único treino dessa semana");
});

test("a whole workout is checked before any of it goes in", async () => {
  const edit = editing(await seated());
  const item = (id: string, changes = {}) => ({ id, ...dose, essential: false, ...changes });
  const wrong = await edit({ do: "build", week: chat.today, day: 5, title: "Braço", items: [item("bicep-curl"), item("nada"), item("hammer-curl", { kg: 90 })] });
  expect(wrong.message).toContain("nada não existe");
  expect(wrong.message).toContain("hammer-curl: 90kg");
  const made = await edit({ do: "build", week: chat.today, day: 5, title: "Braço", why: "Bíceps e tríceps.", items: [item("bicep-curl", { essential: true }), item("overhead-tricep-extension")] });
  expect(made.month.weeks[0]!.workouts.map((one) => one.day)).toEqual([0, 1, 3, 4, 5]);
  // In the place of another it is still that one, so that what is trained counts for it.
  const over = await edit({ do: "build", week: chat.today, day: 0, title: "Perna", why: "Perna hoje.", items: [item("db-goblet-squat", { kg: 20, essential: true }), item("dumbbell-calf-raise", { kg: 16 })] });
  expect(over.at(MON!)).toMatchObject({ day: 0, title: "Perna", why: "Perna hoje." });
});

test("taking back goes one message at a time, and a new plan leaves nothing to take back", async () => {
  const ana = await seated();
  const edit = editing(ana);
  await edit({ do: "remove", workout: MON, items: ["cable-crunch"], scope: "day" }, { turn: "a" });
  await edit({ do: "remove", workout: MON, items: ["cardio"], scope: "day" }, { turn: "b" });
  await edit({ do: "move", moves: [{ workout: TUE, week: chat.today, day: 2 }] }, { turn: "b" });
  const once = await edit({ do: "undo" });
  expect(ids(once.at(MON!))).toEqual(ids(chat.month.weeks[0].workouts[0]).filter((id) => id !== "cable-crunch"));
  expect(once.at(TUE!).day).toBe(1);
  expect((await edit({ do: "undo" })).month).toEqual(chat.month);
  expect((await edit({ do: "undo" })).message).toContain("Não tem mudança pra desfazer");
  // What fails leaves nothing behind either.
  await edit({ do: "remove", workout: MON, items: ["squat"], scope: "day" });
  expect((await edit({ do: "undo" })).status).toBe(409);
});

test("one person's plan is out of reach for another, and an old one cannot be changed", async () => {
  const ana = await seated();
  const bia = await start().as("bia");
  const step = { do: "remove", workout: MON, items: ["cable-crunch"], scope: "day" };
  expect((await bia("POST", "/edit", { month: "m1", turn: "t", step })).status).toBe(409);
  expect((await editing(ana)(step, { month: "m0" })).error).toBe("stale_week");
  world.clock = new Date(`${addDays(chat.today, 28)}T12:00:00Z`);
  expect((await editing(ana)(step)).error).toBe("stale_week");
  expect(await month(ana)).toEqual(chat.month);
});

test("phones from before still move days and change the cardio", async () => {
  const ana = await seated();
  const change = { month: "m1", start: chat.today, moves: [{ id: TUE, from: 1, to: 2 }], cardio: "remove", scope: "day", workout: MON };
  const old = await ana("POST", "/week", change);
  expect(old.status).toBe(200);
  const now = (await old.json()) as Month;
  expect(now.weeks[0]!.workouts.map((one) => one.day)).toEqual([0, 2, 3, 4]);
  expect(ids(now.weeks[0]!.workouts[0]!)).not.toContain("stationary-bike");
  expect(Object.keys(now)).toEqual(Object.keys(chat.month));
  expect(CATALOG.length).toBeGreaterThan(100);
});

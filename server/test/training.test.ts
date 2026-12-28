import { testToken } from "./session";
import { expect, spyOn, test } from "bun:test";
import { mkdtempSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import rigs from "../art/rigs.json";
import { CATALOG, exercise, limitsOf, MUSCLES, refusal } from "../src/catalog";
import { addDays, type Log, type Month, NOTICE } from "../src/data";
import { fit } from "../src/fit";
import { exerciseNumbers, muscleWeek, oneRep } from "../src/numbers";
import { considering } from "../src/planner";
import { EXAMPLE_WEEK } from "../src/rules";
import { Store } from "../src/store";
import { fresh, MONDAY, start, steps, type Turn, world } from "./world";

fresh();

const facts = (changes: Record<string, unknown> = {}) =>
  Object.fromEntries(Object.entries({
    days: ["Yes", "No", "Yes", "No", "Yes", "No", "No"], timesPerWeek: 3, minutes: 60, weightKg: 80, injuries: [], avoids: [],
    lifts: [{ exercise: "BenchPress", kg: 60, reps: 8 }], allergies: ["amendoim"], ...changes,
  }).map(([id, value]) => [id, { value }]));
const athlete = (changes: Record<string, unknown> = {}, gym: Record<string, string> = { Dumbbells: "Yes", Bench: "Yes", CableCrossover: "Unsure" }) => ({
  profile: { id: "p1", facts: facts(changes) }, gym: { id: "g1", equipment: gym, saved: true }, zone: "America/Sao_Paulo", notice: NOTICE,
});

const item = (id: string, changes = {}) => ({
  id, series: 3, repeticoes: 10, carga_kg: 14, carga_leve_kg: 12, descanso_s: 90, essencial: true, porque: "Começo leve",
  trocas: [{ id: "knee-push-ups", carga_kg: 0 }], ...changes,
});
const cardio = (minutes: number, id = "walking") => item(id, { series: 1, repeticoes: minutes, carga_kg: 0, carga_leve_kg: 0, descanso_s: 0, essencial: false, trocas: [] });
/** Four times 7.5 minutes, and 27 of walking: 58 of the 60 there are. */
const full = () => [item("db-bench-press"), ...["single-arm-db-row", "bicep-curl", "crunches"].map((id) => item(id, { trocas: [] })), cardio(27)];
const week = (semana: number, items = full()) => ({
  semana, foco: "Aprender", treinos: ["seg", "qua", "sex"].map((dia) => ({ dia, titulo: "Corpo todo", porque: "Pega tudo", exercicios: items })),
});
const HEAD: [string, unknown] = ["definir_mes", { titulo: "Base", porque: "Corpo todo três vezes" }];
/** One answer for each week, and the idea of the month along with the first. */
const goodMonth = (): [string, unknown][][] => [1, 2, 3, 4].map((number) => [...(number === 1 ? [HEAD] : []), ["salvar_semana", week(number)]]);
const goodWeek = (turn: unknown) => (turn as [string, unknown][]).at(-1)![1] as ReturnType<typeof week>;
const state = async (call: (method: string, path?: string) => Promise<Response>) =>
  (await (await call("GET")).json()) as { athlete: any; months: Month[]; logs: Log[]; muscles: any[]; making: boolean };
const log = (id: string, day: string, week: string, kg: number, changes: Partial<Log> = {}): Log => ({
  id, workout: null, week, day, title: "Corpo todo", minutes: 50, end: "Done", pains: [], changes: [],
  entries: [{ id: "db-bench-press", planned: { sets: 3, reps: 10, kg }, sets: [1, 2, 3].map(() => ({ kg, reps: 10, feel: "Easy" as const })) }], ...changes,
});

// --- The catalog ---

test("the catalog only names equipment and muscles that the app has, and every drawing with joints is in it", () => {
  const gym = readFileSync(join(import.meta.dir, "../../app/src/main/java/com/gymmr/app/gym/Gym.kt"), "utf8");
  for (const one of CATALOG) {
    for (const need of one.needs) expect(gym).toContain(`\n    ${need}("`);
    for (const muscle of [...one.main, ...one.helps]) expect(MUSCLES).toContain(muscle);
    expect(one.main.length).toBeGreaterThan(0);
  }
  expect(Object.keys(rigs).filter((id) => !exercise(id))).toEqual([]);
  expect(Object.keys(rigs)).toHaveLength(40);
});

test("pain and avoided movements take exercises out, by how much it hurts", () => {
  const all = new Set(CATALOG.flatMap((one) => one.needs));
  const out = (injuries: string[], avoids: string[] = [], surgeries: string[] = []) => {
    const limits = limitsOf(injuries, avoids, surgeries);
    return { has: (id: string) => refusal(exercise(id)!, all, limits) !== null, limits };
  };
  const light = out(["Joelho direito, incomoda de leve"]);
  expect([light.has("squat"), light.has("leg-press"), light.has("bench-press")]).toEqual([true, false, false]);
  const training = out(["Joelho direito, dói no treino"]);
  expect([training.has("leg-press"), training.has("leg-curl")]).toEqual([true, false]);
  const always = out(["Joelho direito, dói o tempo todo"]);
  expect([always.has("leg-curl"), always.has("hip-thrust")]).toEqual([true, false]);
  // Said in the chat, in the person's own words.
  const shoulder = out(["Ombro direito, dói acima da cabeça"]);
  expect([shoulder.has("lat-pulldown"), shoulder.has("db-bench-press")]).toEqual([true, false]);
  expect(out([], ["Agachamento fundo"]).has("db-goblet-squat")).toBe(true);
  expect(out([], ["Levantamento terra"]).has("romanian-deadlift")).toBe(true);
  expect(out(["Bíceps esquerdo, dói no treino"]).has("barbell-curl")).toBe(true);
  expect(out([], [], ["LCA do joelho em 2019"]).has("squat")).toBe(true);
  // "peso" is not "pé".
  expect(out(["Peso na consciência"]).limits.joints).toEqual({});
  expect(out([], ["Nadar na chuva"]).limits.unclear).toEqual(["Nadar na chuva"]);
  expect(out([]).has("squat")).toBe(false);
});

test("running is what a sore knee cannot take, and walking or pedalling it can", () => {
  const all = new Set(CATALOG.flatMap((one) => one.needs));
  const left = (injuries: string[], avoids: string[] = []) => CATALOG.filter((one) => one.cardio && !refusal(one, all, limitsOf(injuries, avoids))).map((one) => one.id);
  expect(left(["Joelho, dói no treino"])).toEqual(["walking", "incline-treadmill-walk", "stationary-bike", "elliptical-trainer"]);
  expect(left(["Joelho, incomoda de leve"])).not.toContain("treadmill-running");
  expect(left([], ["correr"])).toEqual(CATALOG.filter((one) => one.cardio && one.id !== "treadmill-running").map((one) => one.id));
  expect(left([], ["cardio"])).toEqual([]);
});

test("every muscle counts its sets, half when it only helps, and cardio is no set of any", () => {
  const ride = log("b", MONDAY, MONDAY, 0, { entries: [{ id: "stationary-bike", planned: { sets: 1, reps: 10, kg: 0 }, sets: [{ kg: 0, reps: 10, feel: "Good" }] }] });
  expect(muscleWeek([ride], () => 80)).toEqual([]);
  expect(exerciseNumbers([ride], () => 80)[0]).toStartWith("stationary-bike: 01-04: 10 min. melhor: 10 min");

  const muscles = Object.fromEntries(muscleWeek([log("a", MONDAY, MONDAY, 20)], () => 80).map((one) => [one.muscle, one]));
  expect(muscles.Chest).toMatchObject({ sets: 3, volume: 3 * 10 * 40, exercise: "db-bench-press", best: Number(oneRep(20, 10).toFixed(1)) });
  expect(muscles.Triceps).toMatchObject({ sets: 1.5, best: null });
});

// --- Making a month ---

test("the week that the rules show as an example is one that the app takes", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start().as("ana");
  const equipment = Object.fromEntries(CATALOG.flatMap((one) => one.needs).map((one) => [one, "Yes"]));
  await ana("PUT", "/athlete", athlete({ days: ["Yes", "No", "No", "No", "No", "No", "No"], timesPerWeek: 1, trainingMonths: 24 }, equipment));
  const example = JSON.parse(EXAMPLE_WEEK);
  world.turns = [1, 2, 3, 4].map((semana) => [...(semana === 1 ? [HEAD] : []), ["salvar_semana", { ...example, semana }] as [string, unknown]]);
  await steps(await ana("POST", "/month"));
  const said = world.asked[1].messages.filter((one: any) => one.role === "tool").map((one: any) => one.content);
  expect(said.filter((one: string) => one.includes("ERRO") || one.includes("- "))).toEqual([]);
  expect((await state(ana)).months[0]!.weeks[0]!.workouts[0]!.items.map((one) => one.id)).toEqual(example.treinos[0].exercicios.map((one: any) => one.id));
});

test("without a gym there is no plan, and neither before seeing a doctor", async () => {
  const ana = await start().as("ana");
  expect(await (await ana("POST", "/month")).json()).toEqual({ error: "no_profile" });
  await ana("PUT", "/athlete", { ...athlete(), gym: { id: "g", saved: false } });
  const answer = await ana("POST", "/month");
  expect([answer.status, await answer.json()]).toEqual([409, { error: "no_gym" }]);
  await ana("PUT", "/athlete", athlete({ clearance: "NeedsDoctor" }));
  expect(await (await ana("POST", "/month")).json()).toEqual({ error: "needs_doctor" });
  expect(world.asked).toEqual([]);
});

test("the AI plans the month, and what does not hold up goes back to it", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete({ injuries: ["Joelho direito, dói no treino"] }));
  const bad = week(1, [
    item("made-up"), item("lat-pulldown"), item("db-goblet-squat"), item("db-bench-press", { carga_kg: 0, carga_leve_kg: 0 }),
  ]);
  bad.treinos[2]!.dia = "dom";
  world.turns = [[HEAD], [["salvar_semana", bad]], [["salvar_semana", week(1, [item("db-bench-press", { series: 8, descanso_s: 300 }), item("hammer-curl", { series: 8, descanso_s: 300 })])]], ...goodMonth()];
  const all = await steps(await ana("POST", "/month"));
  // While it writes, the phone hears which exercise it is at.
  expect(all.filter((step) => step.step === "considering").map((step) => step.text)).toContain("knee-push-ups");
  const told = all.filter((step) => step.step !== "considering");
  expect(told[0]).toEqual({ step: "thinking" });
  expect(told[1]).toEqual({ step: "month", text: "Base" });
  expect(told.slice(2, 6).map((step) => step.week)).toEqual([1, 2, 3, 4]);
  expect(told.at(-1)).toEqual({ step: "done" });

  const errors = world.asked[2].messages.at(-2).content as string;
  for (const wrong of ["made-up: não existe", "lat-pulldown: a academia não tem", "db-goblet-squat: força o lugar que dói", "db-bench-press: falta a carga", "dom não dá pra treinar"]) {
    expect(errors).toContain(wrong);
  }
  expect(world.asked[3].messages.at(-2).content).toContain("a pessoa tem 60");

  // It thinks, keeps its train of thought, and can only name what is allowed.
  const first = world.asked[0];
  expect(first).toMatchObject({ models: ["particle-ai/particle-1:free"], reasoning: { effort: "medium" }, stream: true, tool_choice: "required" });
  expect(world.asked[1].messages.at(-1).content).toStartWith("Falta a semana 1.");
  expect(world.asked[1].messages.at(-3).reasoning).toBe("pensando");
  const ids = JSON.stringify(first.tools[1]);
  expect(ids).toContain('"db-bench-press"');
  for (const id of ["lat-pulldown", "db-goblet-squat", "cable-fly"]) expect(ids).not.toContain(`"${id}"`);
  const brief = first.messages[1].content as string;
  expect(brief).toContain("bench-press: disse 60kg x 8. Máximo estimado 76kg");
  // Each week is asked for by itself, with the ones that are ready to build on.
  expect(world.asked).toHaveLength(7);
  const last = world.asked[6].messages[1].content as string;
  for (const part of ["AGORA: semana 4.", 'definir_mes: {"titulo":"Base"', "semana 1: {", "semana 2: {", "semana 3: {"]) expect(last).toContain(part);
  expect(world.asked[6].tools.map((tool: any) => tool.function.name)).toEqual(["salvar_semana"]);
  // Neither who it is nor what has nothing to do with training.
  for (const secret of ["ana@example.com", "amendoim", "google:ana"]) expect(JSON.stringify(world.asked)).not.toContain(secret);

  const { months, making } = await state(ana);
  expect(making).toBe(false);
  expect(months[0]).toMatchObject({ number: 1, start: MONDAY, title: "Base" });
  expect(months[0]!.adaptation).toBeUndefined();
  expect(months[0]!.weeks.map((one) => one.start)).toEqual([0, 7, 14, 21].map((days) => addDays(MONDAY, days)));
  expect(months[0]!.weeks[0]!.workouts[0]!.items[0]).toMatchObject({ id: "db-bench-press", sets: 3, reps: 10, kg: 14, lightKg: 12, rest: 90, swaps: [{ id: "knee-push-ups", kg: 0 }] });
});

test("a workout takes the time there is, and cardio only what lifting leaves of it", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const answers = async (items: ReturnType<typeof item>[], changes = {}, number = 1) => {
    world.asked = [];
    const ana = await start().as("ana");
    await ana("PUT", "/athlete", athlete(changes));
    world.turns = [...goodMonth().slice(0, number - 1), [...(number === 1 ? [HEAD] : []), ["salvar_semana", week(number, items)]], 429];
    const told = await steps(await ana("POST", "/month"));
    if (told.some((step) => step.week === number)) return "OK";
    return world.asked.at(-1).messages.findLast((one: any) => one.role === "tool").content as string;
  };
  const lifts = full().slice(0, 4);
  expect(await answers(full())).toBe("OK");
  // 30 minutes is not what somebody with an hour came for, unless it is the week to recover in and even then.
  expect(await answers(lifts)).toContain("dá uns 30 minutos, e a pessoa tem 60. Faltam uns 30: soma série ou exercício pros músculos do dia, e o que sobrar vira cardio no fim");
  expect(await answers([...lifts, cardio(12)])).toContain("Faltam uns 17");
  expect(await answers([...lifts, cardio(12)], {}, 4)).toBe("OK");
  expect(await answers(lifts, { minutes: 30 })).toBe("OK");
  expect(await answers([...lifts, cardio(12)], { minutes: 35 })).toContain("Tira uns 8");
  // Somebody new who cannot stand cardio is not made to do more sets instead.
  expect(await answers(lifts, { hates: ["Cardio"] })).toBe("OK");
  expect(await answers(full(), { hates: ["Cardio"] })).toContain("pediu para ficar sem cardio");
  expect(await answers(lifts, { hates: ["Cardio"], trainingMonths: 24 })).toContain("Faltam uns 30: soma série ou exercício pros músculos do dia");

  expect(await answers([...lifts.slice(0, 2), cardio(43)])).toContain("é mais cardio que musculação");
  expect(await answers([cardio(27), ...lifts])).toContain("cardio vai no fim");
  expect(await answers([cardio(5), ...lifts, cardio(20, "walking")])).toContain("exercício repetido");
  expect(await answers([...lifts, cardio(600)])).toContain("cardio é em minutos, até 60, e veio 600");
  expect(await answers([...lifts, { ...cardio(27), trocas: [{ id: "push-up", carga_kg: 0 }] }])).toContain("cardio só troca com cardio");
  expect(await answers([...lifts, cardio(27, "stationary-bike")])).toContain("a academia não tem o aparelho (ExerciseBike)");
  // The weight of a bar does not go to each hand of somebody of 80 kg.
  expect(await answers([item("db-bench-press", { carga_kg: 76 }), ...full().slice(1)])).toContain("76kg num halter só é demais");
  expect(await answers([item("db-bench-press", { trocas: [{ id: "dumbbell-floor-press", carga_kg: 60 }] }), ...full().slice(1)])).toContain("troca dumbbell-floor-press: 60kg num halter só é demais");
  expect(await answers([item("db-bench-press", { carga_kg: 30 }), ...full().slice(1)])).toBe("OK");
  expect(await answers([item("db-bench-press", { descanso_s: 0 }), ...full().slice(1)])).toContain("descanso_s vai de 20 a 300");
});

test("a week that forgets a muscle, overdoes one or gives a bar's weight to each hand goes back", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const gym = { Dumbbells: "Yes", Barbell: "Yes", Bench: "Yes", SquatRack: "Yes" };
  const answer = async (items: ReturnType<typeof item>[], changes = {}) => {
    world.asked = [];
    const ana = await start().as("ana");
    await ana("PUT", "/athlete", athlete({ lifts: [], ...changes }, gym));
    world.turns = [[HEAD, ["salvar_semana", week(1, items)]], 429];
    const told = await steps(await ana("POST", "/month"));
    return told.some((step) => step.week === 1) ? "OK" : (world.asked[1].messages.findLast((one: any) => one.role === "tool").content as string);
  };
  const of = (id: string, kg: number, series = 3) => item(id, { carga_kg: kg, carga_leve_kg: kg, series, trocas: [] });
  const upper = [of("single-arm-db-row", 14), of("bicep-curl", 8), of("db-bench-press", 14)];
  // Three times a week with nothing for the legs.
  const forgets = await answer([...upper, of("crunches", 0), cardio(27)], { trainingMonths: 24 });
  expect(forgets).toContain("Quadríceps: só 0 séries na semana inteira. Dá pelo menos 5");
  expect(forgets).not.toContain("Peito:");
  // Somebody starting is left to the AI, and so is what gets enough.
  expect(await answer([...upper, of("crunches", 0), cardio(27)], { trainingMonths: 1 })).toBe("OK");
  expect(await answer([of("single-arm-db-row", 14), of("squat", 60), of("romanian-deadlift", 50), of("db-bench-press", 14), of("crunches", 0, 2), cardio(22)], { trainingMonths: 24 })).toBe("OK");
  expect(await answer([of("db-bench-press", 14, 5), of("incline-db-press", 12, 5), cardio(26)])).toContain("Peito: 30 séries na semana é demais");
  expect(await answer([of("bench-press", 24), of("incline-db-press", 20), of("bicep-curl", 8), of("single-arm-db-row", 14), cardio(27)]))
    .toContain("incline-db-press: 20kg em CADA mão não combina com bench-press de 24kg na barra");
});

test("the abs have a place in every week, but not for whoever should or would rather leave them out", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const plan = async (withAbs: number, changes = {}) => {
    world.asked = [];
    const ana = await start().as("ana");
    await ana("PUT", "/athlete", athlete(changes));
    const without = [...full().slice(0, 3), item("hammer-curl", { trocas: [] }), cardio(27)];
    const one = week(1);
    one.treinos.forEach((workout, at) => (workout.exercicios = at < withAbs ? full() : without));
    world.turns = [[HEAD, ["salvar_semana", one]], 429];
    const told = await steps(await ana("POST", "/month"));
    const brief = (world.asked[0].messages[1].content as string).match(/ABDÔMEN: .*/)![0];
    return { brief, answer: told.some((step) => step.week === 1) ? "OK" : (world.asked[1].messages.findLast((one: any) => one.role === "tool").content as string) };
  };
  const forgotten = await plan(0);
  expect(forgotten.answer).toContain("abdômen em 0 treinos, e esta semana pede em pelo menos 2");
  expect(forgotten.brief).toBe("ABDÔMEN: põe em pelo menos 2 treinos da semana, com 2 ou 3 séries.");
  expect((await plan(1)).answer).toContain("abdômen em 1 treinos");
  expect((await plan(2)).answer).toBe("OK");
  // A bad disc is about the back, and there is something for the abs that spares it.
  expect((await plan(0, { surgeries: ["Hérnia de disco em 2015"] })).answer).toContain("abdômen em 0 treinos");
  for (const changes of [{ avoids: ["Abdominal, por causa da diástase"] }, { surgeries: ["Cesárea em 2025"] }, { pregnancy: "Pregnant" }, { hates: ["Abdominal"] }, { injuries: ["Abdômen, dói no treino"] }]) {
    expect((await plan(0, changes)).answer).toBe("OK");
  }
  // Why it is left out is nobody else's business.
  expect((await plan(0, { pregnancy: "Pregnant" })).brief).toBe("ABDÔMEN: fica de fora deste plano, em todos os treinos e nas trocas.");
  expect((await plan(1, { loves: ["Abdômen"] })).brief).toContain("é prioridade dela");
  // Picking it says more than not liking one of the exercises.
  expect((await plan(1, { hates: ["Abdominal"], priorityMuscles: ["Chest", "Back", "Quads", "Glutes", "Abs"] })).answer).toContain("pelo menos 2");
});

test("Friday night leaves an optional Saturday before four full weeks", async () => {
  world.clock = new Date("2027-01-09T02:30:00Z"); // Friday 23:30 in São Paulo
  const { as, coach } = start();
  const ana = await as("ana");
  await ana("PUT", "/athlete", athlete({ days: ["Yes", "No", "Yes", "No", "No", "Yes", "No"] }));
  world.turns = goodMonth();
  for (const turn of world.turns) goodWeek(turn).treinos[2]!.dia = "sab";
  await steps(await ana("POST", "/month"));
  const month = (await state(ana)).months[0]!;
  expect(month.start).toBe("2027-01-11");
  expect(month.weeks.map((one) => one.workouts.length)).toEqual([3, 3, 3, 3]);
  expect(month.weeks.map((one) => one.start)).toEqual([7, 14, 21, 28].map((n) => addDays(MONDAY, n)));
  const zero = month.adaptation!;
  expect(zero).toMatchObject({ number: 0, start: MONDAY });
  expect(zero.workouts.map((one) => one.day)).toEqual([5]);
  const practice = zero.workouts[0]!;
  const saturday = month.weeks[0]!.workouts[2]!;
  expect(practice.id).not.toBe(saturday.id);
  expect(practice.minutes).toBeLessThan(saturday.minutes);
  expect(practice.items.every((item) => item.essential && item.kg === (item.id === "crunches" ? 0 : 12) && item.sets === 2)).toBe(true);
  expect(saturday.items[0]).toMatchObject({ sets: 3, kg: 14 });
  await ana("POST", "/logs", { logs: [log("practice", "2027-01-09", zero.start, 12, { workout: practice.id })] });
  world.clock = new Date("2027-01-10T23:30:00Z");
  await coach.tick();
  expect(world.asked).toHaveLength(4);
  expect((await state(ana)).months[0]).toEqual(month);

  await ana("POST", "/logs", { logs: [log("last", "2027-02-01", "2027-02-01", 14)] });
  world.clock = new Date("2027-02-07T23:30:00Z");
  world.turns = [[["fechar_mes", { texto: "Fechou." }]], ...goodMonth()];
  for (const turn of world.turns.slice(1)) goodWeek(turn).treinos[2]!.dia = "sab";
  await coach.tick();
  const [next, closed] = (await state(ana)).months;
  expect(closed!.review).toMatchObject({ done: 1, planned: 12 });
  expect(closed!.review!.muscles.find((one) => one.muscle === "Chest")).toMatchObject({ sets: 3, before: 0 });
  expect(next!.start).toBe("2027-02-08");
  expect(next!.adaptation).toBeUndefined();
});

test("a local Sunday with no training days left still has Week 0 for measurements", async () => {
  world.clock = new Date("2027-01-11T01:00:00Z");
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  await steps(await ana("POST", "/month"));
  const { months } = await state(ana);
  expect(months[0]!.start).toBe("2027-01-11");
  expect(months[0]!.adaptation).toMatchObject({ number: 0, start: MONDAY, workouts: [] });
  expect(months[0]!.weeks.map((one) => one.workouts.length)).toEqual([3, 3, 3, 3]);
});

test("a plan that fails says so, and nothing of the person is logged", async () => {
  const said: string[] = [];
  const spies = (["log", "error", "warn"] as const).map((name) => spyOn(console, name).mockImplementation((...words) => void said.push(words.join(" "))));
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete({ injuries: ["Hérnia de disco"] }));
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "error", error: "upstream" });
  await ana("PUT", "/athlete", { profile: "Hérnia" });
  spies.forEach((spy) => spy.mockRestore());
  expect((await state(ana)).months).toEqual([]);
  expect(said.join("\n")).toContain("plan failed: ai 500");
  expect(said.join("\n")).not.toMatch(/Hérnia|ana@|google:ana/);
});

test("a month that stopped halfway goes on from there, unless the person changed", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  const half = goodMonth().slice(0, 2);
  world.turns = [...half, 429, ...goodMonth().slice(2)];
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "error", error: "ai_busy" });
  // It is not asked again by itself.
  expect(world.asked).toHaveLength(3);

  const told = (await steps(await ana("POST", "/month"))).filter((step) => step.step !== "considering");
  expect(told.map((step) => step.week ?? step.step)).toEqual(["thinking", "month", 1, 2, 3, 4, "done"]);
  expect(world.asked).toHaveLength(5);
  const again = world.asked[3].messages.at(-1).content as string;
  expect(again).toContain("JÁ DEU OK\ndefinir_mes:");
  expect(again).toContain("AGORA: semana 3.");
  expect((await state(ana)).months[0]!.weeks.map((one) => one.number)).toEqual([1, 2, 3, 4]);

  world.turns = [...half, 429, ...goodMonth()];
  await steps(await ana("POST", "/month"));
  await ana("PUT", "/athlete", athlete({ injuries: ["Joelho direito, dói no treino"] }));
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "done" });
  expect(world.asked.at(-4).messages.at(-1).content).not.toContain("JÁ DEU OK");
});

test("asking again while a plan is on its way joins it, and plans run out", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start({ DAILY_PLANS: "1" }).as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  const both = await Promise.all([ana("POST", "/month"), ana("POST", "/month")]);
  const told = await Promise.all(both.map(steps));
  expect(told[0]).toEqual(told[1]!);
  expect(world.asked).toHaveLength(4);
  expect((await ana("POST", "/month")).status).toBe(429);
});

// --- What is kept ---

test("nobody sees or touches what is somebody else's", async () => {
  const server = start();
  const [ana, bia] = [await server.as("ana"), await server.as("bia")];
  await ana("PUT", "/athlete", athlete({ injuries: ["Ombro"] }));
  await ana("POST", "/logs", { logs: [log("same-id", MONDAY, MONDAY, 20)] });
  expect(await state(bia)).toMatchObject({ athlete: null, months: [], logs: [], muscles: [] });
  // Even with the same id, it is another workout.
  await bia("POST", "/logs", { logs: [log("same-id", MONDAY, MONDAY, 99)] });
  await bia("DELETE");
  const hers = await state(ana);
  expect(hers.logs[0]!.entries[0]!.planned.kg).toBe(20);
  expect(hers.athlete.profile.facts.injuries.value).toEqual(["Ombro"]);
  for (const [method, path] of [["GET", ""], ["PUT", "/athlete"], ["POST", "/logs"], ["POST", "/month"], ["DELETE", ""]] as const) {
    expect((await fetch(`${server.url}/v1/training${path}`, { method })).status).toBe(401);
  }
});

test("sending a workout twice keeps one, and its muscles are counted once", async () => {
  const ana = await start().as("ana");
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 20)] });
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 22), log("b", addDays(MONDAY, 2), MONDAY, 22)] });
  const { logs, muscles } = await state(ana);
  expect(logs.map((one) => one.id)).toEqual(["a", "b"]);
  expect(muscles.find((one) => one.muscle === "Chest")).toMatchObject({ week: MONDAY, sets: 6 });
  const unknown = log("c", MONDAY, MONDAY, 20);
  unknown.entries.push({ ...unknown.entries[0]!, id: "from-a-newer-app" });
  expect((await ana("POST", "/logs", { logs: [unknown] })).status).toBe(200);
  expect((await ana("POST", "/logs", { logs: [{ ...unknown, day: "yesterday" }] })).status).toBe(400);
});

test("erasing leaves nothing on the disk and stops a plan on its way", async () => {
  const folder = mkdtempSync(join(tmpdir(), "gymmr-"));
  const ana = await start({ DATA_FILE: join(folder, "gymmr.db") }).as("ana");
  const kept = () => readdirSync(folder).map((file) => readFileSync(join(folder, file), "latin1")).join("");
  await ana("PUT", "/athlete", athlete({ injuries: ["MarcaDeTeste no ombro"] }));
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 20)] });
  expect(kept()).toContain("MarcaDeTeste");
  let release = () => {};
  world.hold = new Promise((resolve) => (release = resolve));
  world.turns = goodMonth();
  const plan = ana("POST", "/month").then(steps);
  while (!world.asked.length) await Bun.sleep(5);
  expect((await ana("DELETE")).status).toBe(200);
  release();
  expect((await plan).at(-1)).toMatchObject({ step: "error" });
  expect(await state(ana)).toMatchObject({ athlete: null, months: [], logs: [], muscles: [] });
  expect(kept()).not.toContain("MarcaDeTeste");
  expect(kept()).not.toContain("db-bench-press");
});

// --- Sundays ---

async function withMonth() {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const server = start();
  const ana = await server.as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  await steps(await ana("POST", "/month"));
  world.asked = [];
  return { ...server, ana };
}
const { semana: _, ...adjusted } = week(2, [item("db-bench-press", { carga_kg: 16, porque: "Sobrou com 14kg" }), ...full().slice(1)]);

test("on Sunday night the coach reads the week and changes the next one, once", async () => {
  const { ana, coach } = await withMonth();
  const { months } = await state(ana);
  const planned = months[0]!.weeks[0]!.workouts;
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14, { workout: planned[0]!.id, pains: [{ place: "Ombro" }], changes: ["Trocou x por y"] })] });

  world.clock = new Date("2027-01-10T22:00:00Z"); // Seven in the evening in São Paulo.
  await coach.tick();
  expect(world.asked).toHaveLength(0);
  world.clock = new Date("2027-01-10T23:30:00Z");
  world.turns = [[["salvar_semana", { recado: "Você fez um de três e sobrou. Subi o supino.", ...adjusted }]]];
  await coach.tick();
  await coach.tick();
  expect(world.asked).toHaveLength(1);
  const told = world.asked[0].messages[1].content as string;
  for (const part of ["01-04: 14kg x 10 fácil", "doeu: Ombro", "Trocou x por y", 'Faltou: qua, "Corpo todo" | sex, "Corpo todo"', "fácil 3 e pesado 0 de 3"]) expect(told).toContain(part);
  // What hurt this week is out of the next one, without the person having to say so again.
  expect(told).not.toContain("SAIU DO CATÁLOGO");
  expect(JSON.stringify(world.asked[0].tools)).not.toContain('"lateral-raise"');
  const after = (await state(ana)).months[0]!;
  expect(after.weeks[1]).toMatchObject({ number: 2, start: addDays(MONDAY, 7), note: "Você fez um de três e sobrou. Subi o supino." });
  expect(after.weeks[1]!.workouts[0]!.items[0]!.kg).toBe(16);
  expect(after.weeks[2]!.workouts[0]!.items[0]!.kg).toBe(14);
});

test("on Sundays nothing goes to the AI of somebody who has not said yes to where the data goes now", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  const { notice: _, ...before } = athlete();
  await ana("PUT", "/athlete", before);
  world.clock = new Date("2027-01-10T23:30:00Z");
  await coach.tick();
  expect(world.asked).toHaveLength(0);
  await ana("PUT", "/athlete", athlete());
  world.turns = [[["salvar_semana", { recado: "Oi", ...adjusted }]]];
  await coach.tick();
  expect((await state(ana)).months[0]!.weeks[1]!.note).toBe("Oi");
});

test("a list written as text, and closed once too often, is still a list", async () => {
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth().map((turn) => turn.map(([name, input]: any): [string, unknown] => [name, input.treinos ? { ...input, treinos: `${JSON.stringify(input.treinos)}}` } : input]));
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "done" });
  expect(world.asked).toHaveLength(4);
});

test("a month comes out of Muse too, which nobody can make use a tool", async () => {
  const ana = await start({ CHAT_MODEL: "meta/muse-ember-1.1" }).as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "done" });
  expect(world.asked.map((one) => [one.models[0], one.tool_choice, one.reasoning.effort])).toEqual(Array(4).fill(["meta/muse-ember-1.1", "auto", "medium"]));
});

test("one that thought and wrote nothing writes it next, without thinking it all over again", async () => {
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  const [first, ...rest] = goodMonth();
  world.turns = ["", first!, ...rest];
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "done" });
  expect(world.asked.map((one) => one.reasoning.effort)).toEqual(["medium", "low", "medium", "medium", "medium"]);
});

test("a list written as text that gets lost in what it has to close is read all the same", () => {
  const list = { type: "array", items: { type: "object", properties: { a: { type: "array", items: { type: "object", properties: { t: { type: "string" } } } } } } };
  const whole = [{ a: [{ t: 'um "}]" \\ dois' }] }];
  const text = JSON.stringify(whole);
  // One missing in the middle, too many at the end, and both.
  for (const lost of [text.replace(/\}\]\}\]$/, "}}]"), `${text}}]`, text.replace(/\}\]\}\]$/, "}}]}]"), text.replace(/\}\]\}\]$/, "}}]}")]) expect(fit(list, lost)).toEqual({ value: whole, wrong: [] });
  expect(fit(list, text.slice(0, -6)).wrong).not.toEqual([]);
});

test("with the requests of the day gone, Sunday waits for them to be back", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  const back = new Date("2027-01-11T00:00:00Z").getTime();
  world.clock = new Date("2027-01-10T23:05:00Z");
  world.turns = [{ status: 429, headers: { "x-ratelimit-reset": String(back + 3_600_000) } }];
  await coach.tick();
  // An hour later, which is when it would try again if it knew nothing.
  world.clock = new Date("2027-01-11T00:30:00Z");
  await coach.tick();
  // Somebody asking for a month is told why, without another request.
  expect((await steps(await ana("POST", "/month"))).at(-1)).toEqual({ step: "error", error: "ai_quota" });
  expect(world.asked).toHaveLength(1);
  world.clock = new Date("2027-01-11T01:10:00Z");
  world.turns = [[["salvar_semana", { recado: "Oi", ...adjusted }]]];
  await coach.tick();
  expect(world.asked).toHaveLength(2);
});

test("a server that was down on Sunday catches up, but not over a week that already started", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  world.clock = new Date("2027-01-12T12:00:00Z");
  await coach.tick(); // The AI is down too, and it waits before asking again.
  await coach.tick();
  expect(world.asked).toHaveLength(1);
  world.clock = new Date("2027-01-12T13:30:00Z");
  world.turns = [[["salvar_semana", { recado: "Oi", ...adjusted }]]];
  // Tuesday: Monday is gone, so the AI has to do with the days that are left.
  adjusted.treinos.shift();
  await coach.tick();
  expect((await state(ana)).months[0]!.weeks[1]!.note).toBe("Oi");

  await ana("POST", "/logs", { logs: [log("b", "2027-01-18", "2027-01-18", 14)] });
  world.clock = new Date("2027-01-18T23:00:00Z");
  world.asked = [];
  await coach.tick();
  expect(world.asked).toHaveLength(0);
});

test("nothing is spent on somebody who stopped coming", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  world.clock = new Date("2027-01-31T23:30:00Z");
  await coach.tick();
  expect(world.asked).toHaveLength(0);
});

test("the end of the month shows how every muscle did and brings the next one", async () => {
  const { ana, coach } = await withMonth();
  const mondays = [0, 7, 14, 21].map((days) => addDays(MONDAY, days));
  await ana("POST", "/logs", { logs: mondays.map((monday, index) => log(`w${index}`, monday, monday, 14 + index * 2)) });
  world.clock = new Date("2027-01-31T23:30:00Z");
  world.turns = [[["fechar_mes", { texto: "Seu peito subiu." }]], ...goodMonth()];
  await coach.tick();
  expect(world.asked[0].messages[1].content).toContain("Peito: 12 séries (antes 0), força +42.9%");
  const { months } = await state(ana);
  expect(months.map((month) => month.number)).toEqual([2, 1]);
  expect(months[0]!.start).toBe("2027-02-01");
  expect(months[1]!.review).toMatchObject({ text: "Seu peito subiu.", done: 4, planned: 12 });
  expect(months[1]!.review!.muscles.find((one) => one.muscle === "Chest")).toEqual({ muscle: "Chest", sets: 12, before: 0, volume: 4080, strength: 42.9 });
  expect(world.asked[1].messages[1].content).toContain('Mês 1, "Base"');
});

// --- Drawings ---

test("drawings are only for whoever is signed in, and only the ones on the list", async () => {
  const folder = mkdtempSync(join(tmpdir(), "sprites-"));
  writeFileSync(join(folder, "sprites.json"), '{"squat":9}');
  writeFileSync(join(folder, "squat.png"), "png");
  writeFileSync(join(folder, "secret.png"), "secret");
  const url = start({ SPRITES: folder }).url;
  const token = await testToken();
  const get = (path: string, bearer?: string) => fetch(`${url}/v1/exercises${path}`, { headers: bearer ? { authorization: `Bearer ${bearer}` } : {} });
  expect((await get("")).status).toBe(401);
  expect((await get("/squat.png")).status).toBe(401);
  expect(await (await get("", token)).json()).toEqual({ sprites: { squat: 9 } });
  const drawing = await get("/squat.png", token);
  expect([drawing.headers.get("content-type"), await drawing.text()]).toEqual(["image/png", "png"]);
  for (const path of ["/secret.png", "/constructor.png", "/..%2fsprites.json"]) expect((await get(path, token)).status).toBe(404);
});

/** The app has the same rules in Kotlin and goes through the same file, so neither side can drift away. */
test("what hurts rules out the same exercises here and in the app", async () => {
  const everything = new Set(CATALOG.flatMap((one) => one.needs));
  for (const { injuries, avoids, surgeries, refused } of await Bun.file(join(import.meta.dir, "limits.json")).json()) {
    const limits = limitsOf(injuries, avoids, surgeries);
    expect(CATALOG.filter((one) => refusal(one, everything, limits)).map((one) => one.id)).toEqual(refused);
  }
});

test("the phone hears which exercises the AI is thinking about, and nothing else it thinks", () => {
  let time = 10_000;
  const told: unknown[] = [];
  const think = considering(CATALOG, (step) => told.push(step), () => time);
  const say = (text: string, later = 2_000) => {
    time += later;
    think(text);
  };
  say("O ombro direito dói, então nada de press. Penso em goblet-sq");
  expect(told).toEqual([]);
  say("uat ou leg-press, ");
  expect(told).toEqual([{ step: "considering", text: "leg-press" }]);
  say("lat-pulldown também ", 100);
  expect(told).toHaveLength(1);
  say("e leg-press ");
  expect(told[1]).toEqual({ step: "considering", text: "lat-pulldown" });
  say("Agora a Mesa flexora. ");
  expect(told[2]).toEqual({ step: "considering", text: "leg-curl" });
  say("Then a barbell row ");
  expect(told[3]).toEqual({ step: "considering", text: "barbell-row" });
});

test("coach edits move missed workouts and swap days atomically without changing completed or active workouts", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const app = start();
  const ana = await app.as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  await steps(await ana("POST", "/month"));
  const month = (await state(ana)).months[0]!;
  const [a, b, c] = month.weeks[0]!.workouts;
  const change = { month: month.id, start: MONDAY, cardio: "keep", scope: "week", moves: [{ id: a!.id, from: 0, to: 2 }] };
  world.clock = new Date(`${addDays(MONDAY, 1)}T12:00:00Z`);
  const edit = (data: object) => ana("POST", "/week", { ...change, ...data });
  expect((await edit({})).status).toBe(409);
  expect((await edit({ moves: [{ id: b!.id, from: 2, to: 0 }] })).status).toBe(409);
  expect((await edit({ moves: [{ id: b!.id, from: 2, to: 7 }] })).status).toBe(400);
  expect((await edit({ active: a!.id })).status).toBe(409);
  expect((await (await app.as("bia"))("POST", "/week", change)).status).toBe(409);
  expect((await state(ana)).months[0]).toEqual(month);
  await ana("POST", "/logs", { logs: [log("early", MONDAY, MONDAY, 12, { workout: c!.id, end: "Partial" })] });
  expect((await edit({ moves: [{ id: c!.id, from: 4, to: 5 }] })).status).toBe(409);
  const moves = [{ id: a!.id, from: 0, to: 1 }, { id: b!.id, from: 2, to: 3 }];
  expect((await edit({ moves })).status).toBe(200);
  expect((await edit({ moves })).status).toBe(409);
  const swap = [{ id: a!.id, from: 1, to: 3 }, { id: b!.id, from: 3, to: 1 }];
  expect((await edit({ moves: swap })).status).toBe(200);
  expect((await state(ana)).months[0]!.weeks[0]!.workouts).toEqual([{ ...b!, day: 1 }, { ...a!, day: 3 }, c!]);
  world.clock = new Date(`${addDays(MONDAY, 7)}T12:00:00Z`);
  expect((await edit({ moves: [] })).status).toBe(409);
});

test("cardio swaps use safe catalog work, recalculate time and persist with the requested scope", async () => {
  world.clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  world.turns = goodMonth();
  for (const turn of world.turns) {
    const first = goodWeek(turn).treinos[0]!;
    first.exercicios = first.exercicios.map((one) => one.id === "crunches" ? item("hammer-curl", { trocas: [] }) : one);
  }
  await steps(await ana("POST", "/month"));
  const month = (await state(ana)).months[0]!;
  const [a, b, c] = month.weeks[0]!.workouts;
  const change = { month: month.id, start: MONDAY, cardio: "abs", scope: "day", workout: a!.id, moves: [] };
  for (const restriction of [{ pregnancy: "Pregnant" }, { surgeries: ["Cesárea"] }, { clearance: "NeedsDoctor" }]) {
    await ana("PUT", "/athlete", athlete(restriction));
    expect((await ana("POST", "/week", change)).status).toBe(409);
  }
  expect((await state(ana)).months[0]).toEqual(month);
  await ana("PUT", "/athlete", athlete({ hates: ["Cardio"], loves: ["Abdômen"] }));
  expect((await ana("POST", "/week", change)).status).toBe(200);
  const edited = (await state(ana)).months[0]!.weeks[0]!.workouts;
  expect(edited[0]!.minutes).toBeLessThan(a!.minutes);
  expect(edited[0]!.items.some((one) => exercise(one.id)?.cardio)).toBe(false);
  expect(exercise(edited[0]!.items.at(-1)!.id)?.main).toContain("Abs");
  expect(edited.slice(1)).toEqual([b!, c!]);
  await ana("POST", "/logs", { logs: [log("early", MONDAY, MONDAY, 12, { workout: c!.id })] });
  expect((await ana("POST", "/week", { ...change, scope: "month", active: b!.id })).status).toBe(200);
  const weeks = (await state(ana)).months[0]!.weeks;
  expect(weeks[0]!.workouts).toEqual(edited);
  for (const week of weeks.slice(1)) for (const one of week.workouts) {
    expect(one.items.some((item) => exercise(item.id)?.cardio)).toBe(false);
    expect(one.items.filter((item) => exercise(item.id)?.main.includes("Abs"))).toHaveLength(1);
  }
});

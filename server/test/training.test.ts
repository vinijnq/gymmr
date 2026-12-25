import { afterAll, beforeEach, expect, spyOn, test } from "bun:test";
import { mkdtempSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createLocalJWKSet, exportJWK, generateKeyPair, SignJWT } from "jose";
import rigs from "../art/rigs.json";
import { createApp } from "../src/app";
import { CATALOG, exercise, limitsOf, MUSCLES, refusal } from "../src/catalog";
import { readConfig } from "../src/config";
import { addDays, type Log, type Month } from "../src/data";
import { muscleWeek, oneRep } from "../src/numbers";
import { considering } from "../src/planner";
import { Sessions } from "../src/session";
import { Store } from "../src/store";

// --- Somebody to play Mistral: each answer is a list of tool calls ---

type Turn = [name: string, input: unknown][];
let turns: Turn[] = [];
let asked: any[] = [];
let hold: Promise<void> | undefined;
const mistral = Bun.serve({
  port: 0,
  async fetch(request) {
    asked.push(await request.json());
    await hold;
    const turn = turns.shift();
    if (!turn) return new Response(null, { status: 500 });
    const events = [
      { choices: [{ delta: { content: [{ type: "thinking", thinking: [{ type: "text", text: "pensando" }] }] } }] },
      // Arguments may come in pieces.
      ...turn.flatMap(([name, input], index) => {
        const text = JSON.stringify(input);
        return [text.slice(0, 20), text.slice(20)].map((part, at) => ({
          choices: [{ delta: { tool_calls: [{ index, id: at ? "null" : `call${index}`, function: { name: at ? "" : name, arguments: part } }] } }],
        }));
      }),
    ];
    return new Response([...events.map((event) => `data: ${JSON.stringify(event)}\n\n`), "data: [DONE]\n\n"].join(""));
  },
});
const servers: ReturnType<typeof Bun.serve>[] = [mistral];
afterAll(() => servers.forEach((server) => server.stop(true)));
beforeEach(() => {
  turns = [];
  asked = [];
  hold = undefined;
});

const { publicKey, privateKey } = await generateKeyPair("RS256");
const keys = createLocalJWKSet({ keys: [{ ...(await exportJWK(publicKey)), alg: "RS256" }] });

/** 2027-01-04 is a Monday. */
const MONDAY = "2027-01-04";
let clock = new Date(`${MONDAY}T12:00:00Z`);

function start(changes: Record<string, string> = {}, store?: Store) {
  const config = readConfig({
    MISTRAL_API_KEY: "key", SESSION_SECRET: "x".repeat(32), GOOGLE_WEB_CLIENT_ID: "gymmr", ALLOWED_EMAILS: "ana@example.com,bia@example.com",
    MISTRAL_URL: mistral.url.origin, DATA_FILE: ":memory:", PUSH_FILE: join(mkdtempSync(join(tmpdir(), "push-")), "phones.json"), ...changes,
  });
  const app = createApp(config, new Sessions(config, keys), store, () => clock);
  const server = Bun.serve({ port: 0, idleTimeout: 60, fetch: app.fetch });
  servers.push(server);
  const url = server.url.origin;
  const as = async (who: string) => {
    const googleIdToken = await new SignJWT({ email: `${who}@example.com`, email_verified: true }).setProtectedHeader({ alg: "RS256" }).setSubject(who)
      .setAudience("gymmr").setIssuer("https://accounts.google.com").setExpirationTime("1h").sign(privateKey);
    const { token } = (await (await fetch(`${url}/v1/session`, { method: "POST", body: JSON.stringify({ googleIdToken }) })).json()) as { token: string };
    return (method: string, path = "", body?: unknown) =>
      fetch(`${url}/v1/training${path}`, { method, headers: { authorization: `Bearer ${token}` }, ...(body !== undefined && { body: JSON.stringify(body) }) });
  };
  return { url, as, coach: app.coach };
}

const facts = (changes: Record<string, unknown> = {}) =>
  Object.fromEntries(Object.entries({
    days: ["Yes", "No", "Yes", "No", "Yes", "No", "No"], timesPerWeek: 3, minutes: 60, weightKg: 80, injuries: [], avoids: [],
    lifts: [{ exercise: "BenchPress", kg: 60, reps: 8 }], allergies: ["amendoim"], ...changes,
  }).map(([id, value]) => [id, { value }]));
const athlete = (changes: Record<string, unknown> = {}, gym: Record<string, string> = { Dumbbells: "Yes", Bench: "Yes", CableCrossover: "Unsure" }) => ({
  profile: { id: "p1", facts: facts(changes) }, gym: { id: "g1", equipment: gym, saved: true }, zone: "America/Sao_Paulo",
});

const item = (id: string, changes = {}) => ({
  id, series: 3, repeticoes: 10, carga_kg: 14, carga_leve_kg: 12, descanso_s: 90, essencial: true, porque: "Começo leve",
  trocas: [{ id: "knee-push-ups", carga_kg: 0 }], ...changes,
});
const week = (semana: number, items = [item("db-bench-press"), item("single-arm-db-row", { trocas: [] })]) => ({
  semana, foco: "Aprender", treinos: ["seg", "qua", "sex"].map((dia) => ({ dia, titulo: "Corpo todo", porque: "Pega tudo", exercicios: items })),
});
const goodMonth = (): Turn[] => [
  [["definir_mes", { titulo: "Base", porque: "Corpo todo três vezes" }]],
  [1, 2, 3, 4].map((number) => ["salvar_semana", week(number)]),
];
const steps = async (answer: Response) => (await answer.text()).split("\n").filter((line) => line.startsWith("data:")).map((line) => JSON.parse(line.slice(5)));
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
  expect(out([], ["Correr na chuva"]).limits.unclear).toEqual(["Correr na chuva"]);
  expect(out([]).has("squat")).toBe(false);
});

test("every muscle counts its sets, half when it only helps", () => {
  const muscles = Object.fromEntries(muscleWeek([log("a", MONDAY, MONDAY, 20)], 80).map((one) => [one.muscle, one]));
  expect(muscles.Chest).toMatchObject({ sets: 3, volume: 3 * 10 * 40, exercise: "db-bench-press", best: Number(oneRep(20, 10).toFixed(1)) });
  expect(muscles.Triceps).toMatchObject({ sets: 1.5, best: null });
});

// --- Making a month ---

test("without a gym there is no plan, and neither before seeing a doctor", async () => {
  const ana = await start().as("ana");
  expect(await (await ana("POST", "/month")).json()).toEqual({ error: "no_profile" });
  await ana("PUT", "/athlete", { ...athlete(), gym: { id: "g", saved: false } });
  const answer = await ana("POST", "/month");
  expect([answer.status, await answer.json()]).toEqual([409, { error: "no_gym" }]);
  await ana("PUT", "/athlete", athlete({ clearance: "NeedsDoctor" }));
  expect(await (await ana("POST", "/month")).json()).toEqual({ error: "needs_doctor" });
  expect(asked).toEqual([]);
});

test("the AI plans the month, and what does not hold up goes back to it", async () => {
  clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete({ injuries: ["Joelho direito, dói no treino"] }));
  const bad = week(1, [
    item("made-up"), item("lat-pulldown"), item("db-goblet-squat"), item("db-bench-press", { carga_kg: 0, carga_leve_kg: 0 }),
  ]);
  bad.treinos[2]!.dia = "dom";
  const [head, weeks] = goodMonth();
  turns = [head!, [["salvar_semana", bad]], [["salvar_semana", week(1, [item("db-bench-press", { series: 8, descanso_s: 300 }), item("hammer-curl", { series: 8, descanso_s: 300 })])]], weeks!];
  const told = await steps(await ana("POST", "/month"));
  expect(told[0]).toEqual({ step: "thinking" });
  expect(told[1]).toEqual({ step: "month", text: "Base" });
  expect(told.slice(2, 6).map((step) => step.week)).toEqual([1, 2, 3, 4]);
  expect(told.at(-1)).toEqual({ step: "done" });

  const errors = asked[2].messages.at(-1).content as string;
  for (const wrong of ["made-up: não existe", "lat-pulldown: a academia não tem", "db-goblet-squat: força o lugar que dói", "db-bench-press: falta a carga", "dom não dá pra treinar"]) {
    expect(errors).toContain(wrong);
  }
  expect(asked[3].messages.at(-1).content).toContain("a pessoa tem 60");

  // It thinks hard, keeps its train of thought, and can only name what is allowed.
  const first = asked[0];
  expect(first).toMatchObject({ model: "mistral-5-flash", reasoning_effort: "high", stream: true, tool_choice: "any" });
  expect(asked[1].messages.at(-2).content[0]).toEqual({ type: "thinking", thinking: [{ type: "text", text: "pensando" }] });
  const ids = JSON.stringify(first.tools[1]);
  expect(ids).toContain('"db-bench-press"');
  for (const id of ["lat-pulldown", "db-goblet-squat", "cable-fly"]) expect(ids).not.toContain(`"${id}"`);
  const brief = first.messages[1].content as string;
  expect(brief).toContain("bench-press: disse 60kg x 8. Máximo estimado 76kg");
  // Neither who it is nor what has nothing to do with training.
  for (const secret of ["ana@example.com", "amendoim", "google:ana"]) expect(JSON.stringify(asked)).not.toContain(secret);

  const { months, making } = await state(ana);
  expect(making).toBe(false);
  expect(months[0]).toMatchObject({ number: 1, start: MONDAY, title: "Base" });
  expect(months[0]!.weeks.map((one) => one.start)).toEqual([0, 7, 14, 21].map((days) => addDays(MONDAY, days)));
  expect(months[0]!.weeks[0]!.workouts[0]!.items[0]).toMatchObject({ id: "db-bench-press", sets: 3, reps: 10, kg: 14, lightKg: 12, rest: 90, swaps: [{ id: "knee-push-ups", kg: 0 }] });
});

test("a month asked for halfway through the week only uses the days that are left", async () => {
  clock = new Date("2027-01-07T12:00:00Z"); // Thursday
  const ana = await start().as("ana");
  await ana("PUT", "/athlete", athlete());
  const [head, weeks] = goodMonth();
  (weeks![0]![1] as ReturnType<typeof week>).treinos.splice(0, 2);
  turns = [head!, weeks!];
  await steps(await ana("POST", "/month"));
  const { months } = await state(ana);
  expect(months[0]!.start).toBe(MONDAY);
  expect(months[0]!.weeks.map((one) => one.workouts.length)).toEqual([1, 3, 3, 3]);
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
  expect(said.join("\n")).toContain("plan failed: mistral 500");
  expect(said.join("\n")).not.toMatch(/Hérnia|ana@|google:ana/);
});

test("asking again while a plan is on its way joins it, and plans run out", async () => {
  clock = new Date(`${MONDAY}T12:00:00Z`);
  const ana = await start({ DAILY_PLANS: "1" }).as("ana");
  await ana("PUT", "/athlete", athlete());
  turns = goodMonth();
  const both = await Promise.all([ana("POST", "/month"), ana("POST", "/month")]);
  const told = await Promise.all(both.map(steps));
  expect(told[0]).toEqual(told[1]!);
  expect(asked).toHaveLength(2);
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
  hold = new Promise((resolve) => (release = resolve));
  turns = goodMonth();
  const plan = ana("POST", "/month").then(steps);
  while (!asked.length) await Bun.sleep(5);
  expect((await ana("DELETE")).status).toBe(200);
  release();
  expect((await plan).at(-1)).toMatchObject({ step: "error" });
  expect(await state(ana)).toMatchObject({ athlete: null, months: [], logs: [], muscles: [] });
  expect(kept()).not.toContain("MarcaDeTeste");
  expect(kept()).not.toContain("db-bench-press");
});

// --- Sundays ---

async function withMonth() {
  clock = new Date(`${MONDAY}T12:00:00Z`);
  const server = start();
  const ana = await server.as("ana");
  await ana("PUT", "/athlete", athlete());
  turns = goodMonth();
  await steps(await ana("POST", "/month"));
  asked = [];
  return { ...server, ana };
}
const { semana: _, ...adjusted } = week(2, [item("db-bench-press", { carga_kg: 16, porque: "Sobrou com 14kg" }), item("single-arm-db-row", { trocas: [] })]);

test("on Sunday night the coach reads the week and changes the next one, once", async () => {
  const { ana, coach } = await withMonth();
  const { months } = await state(ana);
  const planned = months[0]!.weeks[0]!.workouts;
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14, { workout: planned[0]!.id, pains: [{ place: "Ombro" }], changes: ["Trocou x por y"] })] });

  clock = new Date("2027-01-10T22:00:00Z"); // Seven in the evening in São Paulo.
  await coach.tick();
  expect(asked).toHaveLength(0);
  clock = new Date("2027-01-10T23:30:00Z");
  turns = [[["salvar_semana", { recado: "Tu fez um de três e sobrou. Subi o supino.", ...adjusted }]]];
  await coach.tick();
  await coach.tick();
  expect(asked).toHaveLength(1);
  const told = asked[0].messages[1].content as string;
  for (const part of ["01-04: 14kg x 10 fácil", "doeu: Ombro", "Trocou x por y", 'Faltou: qua, "Corpo todo" | sex, "Corpo todo"', "fácil 3 e pesado 0 de 3"]) expect(told).toContain(part);
  // What hurt this week is out of the next one, without the person having to say so again.
  expect(JSON.stringify(asked[0].tools)).not.toContain('"lateral-raise"');
  const after = (await state(ana)).months[0]!;
  expect(after.weeks[1]).toMatchObject({ number: 2, start: addDays(MONDAY, 7), note: "Tu fez um de três e sobrou. Subi o supino." });
  expect(after.weeks[1]!.workouts[0]!.items[0]!.kg).toBe(16);
  expect(after.weeks[2]!.workouts[0]!.items[0]!.kg).toBe(14);
});

test("a server that was down on Sunday catches up, but not over a week that already started", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  clock = new Date("2027-01-12T12:00:00Z");
  await coach.tick(); // Mistral is down too, and it waits before asking again.
  await coach.tick();
  expect(asked).toHaveLength(1);
  clock = new Date("2027-01-12T13:30:00Z");
  turns = [[["salvar_semana", { recado: "Oi", ...adjusted }]]];
  // Tuesday: Monday is gone, so the AI has to do with the days that are left.
  adjusted.treinos.shift();
  await coach.tick();
  expect((await state(ana)).months[0]!.weeks[1]!.note).toBe("Oi");

  await ana("POST", "/logs", { logs: [log("b", "2027-01-18", "2027-01-18", 14)] });
  clock = new Date("2027-01-18T23:00:00Z");
  asked = [];
  await coach.tick();
  expect(asked).toHaveLength(0);
});

test("nothing is spent on somebody who stopped coming", async () => {
  const { ana, coach } = await withMonth();
  await ana("POST", "/logs", { logs: [log("a", MONDAY, MONDAY, 14)] });
  clock = new Date("2027-01-31T23:30:00Z");
  await coach.tick();
  expect(asked).toHaveLength(0);
});

test("the end of the month shows how every muscle did and brings the next one", async () => {
  const { ana, coach } = await withMonth();
  const mondays = [0, 7, 14, 21].map((days) => addDays(MONDAY, days));
  await ana("POST", "/logs", { logs: mondays.map((monday, index) => log(`w${index}`, monday, monday, 14 + index * 2)) });
  clock = new Date("2027-01-31T23:30:00Z");
  turns = [[["fechar_mes", { texto: "Teu peito subiu." }]], ...goodMonth()];
  await coach.tick();
  expect(asked[0].messages[1].content).toContain("Peito: 12 séries (antes 0), força +42.9%");
  const { months } = await state(ana);
  expect(months.map((month) => month.number)).toEqual([2, 1]);
  expect(months[0]!.start).toBe("2027-02-01");
  expect(months[1]!.review).toMatchObject({ text: "Teu peito subiu.", done: 4, planned: 12 });
  expect(months[1]!.review!.muscles.find((one) => one.muscle === "Chest")).toEqual({ muscle: "Chest", sets: 12, before: 0, volume: 4080, strength: 42.9 });
  expect(asked[1].messages[1].content).toContain('Mês 1, "Base"');
});

// --- Drawings ---

test("drawings are only for whoever is signed in, and only the ones on the list", async () => {
  const folder = mkdtempSync(join(tmpdir(), "sprites-"));
  writeFileSync(join(folder, "sprites.json"), '{"squat":9}');
  writeFileSync(join(folder, "squat.png"), "png");
  writeFileSync(join(folder, "secret.png"), "secret");
  const url = start({ SPRITES: folder, DEV_LOGIN: "true", ALLOWED_EMAILS: "" }).url;
  const { token } = (await (await fetch(`${url}/v1/session`, { method: "POST", body: '{"dev":true}' })).json()) as { token: string };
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

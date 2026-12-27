import { expect, test } from "bun:test";
import { mkdtempSync, readdirSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { trend } from "../food/ferramentas/ferramentas";
import { addDays } from "../src/data";
import { Store } from "../src/store";
import { bodyOn, weightNow, weightWords } from "../src/weight";
import { fresh, MONDAY, start, steps, world } from "./world";

fresh();

const athlete = (changes: Record<string, unknown> = {}) => ({
  profile: { id: "p1", facts: Object.fromEntries(Object.entries({
    age: 28, sex: "Male", weightKg: 90, heightCm: 178, mealsPerDay: 1, goals: ["LoseFat"], allergies: [], willNotEat: [],
    pregnancy: "No", conditions: ["None"], medicines: ["None"], eating: "Fine", days: ["Yes", "No", "Yes", "No", "Yes", "No", "No"], ...changes,
  }).map(([id, value]) => [id, { value }])) },
  gym: { id: "g1", equipment: { Dumbbells: "Yes", Bench: "Yes" }, saved: true }, zone: "America/Sao_Paulo",
});
/** Four weeks of a morning scale, losing 400 g a week and swinging as they do. */
const scale = (until = MONDAY, count = 28) => Array.from({ length: count }, (_, index) => ({
  day: addDays(until, index - count + 1), kg: Number((82 - (0.4 / 7) * index + [0.4, -0.3, 0.1, -0.4, 0.2][index % 5]!).toFixed(1)),
}));
const item = (nome: string, alimento_id: number | null, gramas: number, certeza = "medida") => ({ nome, alimento_id, gramas, certeza, valores: null, contem: [] });
const lunch = (changes = {}) => ["registrar_comida", {
  anotar: true, fecha_o_dia: false, dia: MONDAY, refeicao: "Almoço", substitui: null, itens: [item("arroz", 3, 100), item("frango", 410, 150)], ...changes,
}] as [string, unknown];
const goals = { fase: "cut", manutencao_kcal: 2600, base: "formula", kcal: 2150, proteina_g: 170, carbo_g: 210, gordura_g: 70, fibra_g: 25, ritmo_kg_semana: -0.4, semanas: 10, revisar_em_dias: 21, porque: "Cut leve" };
const say = (text: string, changes = {}) => ({ id: crypto.randomUUID(), skill: "log", messages: [{ role: "user", text }], ...changes });

async function someone(changes: Record<string, unknown> = {}, who = "ana", server = start()) {
  world.clock = new Date(`${MONDAY}T15:00:00Z`);
  const call = await server.as(who);
  const food = (method: string, path = "", body?: unknown) => call(method, path, body, "food");
  await call("PUT", "/athlete", athlete(changes));
  return { call, food, view: async () => (await (await food("GET")).json()) as any, coach: server.coach };
}

// --- Weight ---

test("the weight now is the average of the week, and the trend is what the food tools work out", () => {
  const weights = scale().map(({ day, kg }) => ({ dia: day, kg }));
  const now = weightNow(weights, MONDAY)!;
  expect(now.kg).toBeCloseTo(weights.slice(-7).reduce((all, one) => all + one.kg, 0) / 7, 1);
  expect(now.perWeek).toBeCloseTo(-0.4, 1);
  const found = trend(weights, [], addDays(MONDAY, -27), MONDAY);
  expect(found.ok && found.kgSemana).toBe(now.perWeek!);
  expect(weightNow(weights.slice(-3), MONDAY)).toMatchObject({ perWeek: null, count: 3 });
  expect(weightNow([], MONDAY)).toBeNull();
  // Days that have not come yet are a phone with its clock wrong.
  expect(weightNow([{ dia: addDays(MONDAY, 3), kg: 80 }], MONDAY)).toBeNull();
});

test("each workout counts the body as it was then", () => {
  const body = bodyOn(null, [{ dia: "2026-12-01", kg: 90 }, { dia: "2027-01-01", kg: 80 }, { dia: "2027-01-03", kg: 82 }]);
  expect([body("2026-11-01"), body("2026-12-04"), body("2027-01-04")]).toEqual([90, 90, 81]);
  expect(bodyOn(null, [])(MONDAY)).toBe(70);
});

test("weights are kept one a day, put right and taken back, each person their own", async () => {
  const server = start();
  const ana = await someone({}, "ana", server);
  const bia = await someone({}, "bia", server);
  await ana.food("PUT", "/weights", { weights: [{ day: "2027-01-02", kg: 80.4 }, { day: "2027-01-03", kg: 85 }] });
  await ana.food("PUT", "/weights", { weights: [{ day: "2027-01-03", kg: 80 }] });
  expect((await ana.view()).weights).toEqual([{ day: "2027-01-02", kg: 80.4 }, { day: "2027-01-03", kg: 80 }]);
  await ana.food("PUT", "/weights", { weights: [{ day: "2027-01-02", kg: null }, { day: "2026-01-02", kg: null }] });
  expect((await ana.view()).weights).toEqual([{ day: "2027-01-03", kg: 80 }]);
  expect((await bia.view()).weights).toEqual([]);
  for (const wrong of [{ day: "ontem", kg: 80 }, { day: MONDAY, kg: 8 }, { day: MONDAY, kg: "80" }]) {
    expect((await ana.food("PUT", "/weights", { weights: [wrong] })).status).toBe(400);
  }
});

test("the plan is made with the weight of now and where it is going, not with what the profile said once", async () => {
  const { call, food } = await someone();
  await food("PUT", "/weights", { weights: scale() });
  await (await call("POST", "/month")).text();
  const brief = world.asked[0].messages[1].content as string;
  expect(brief).toContain("PESO: 80.");
  expect(brief).toMatch(/Tendência de 28 dias: -0\.4\d kg por semana/);
  expect(brief).not.toContain("weightKg");
});

test("before the first time on the scale the plan goes by the profile, and says that is what it is", () => {
  expect(weightWords(athlete() as never, [], MONDAY)).toStartWith("90 kg, o que disse no perfil");
  expect(weightWords(athlete() as never, [{ dia: "2026-12-01", kg: 80 }], MONDAY)).toContain("faz 34 dias");
});

test("with the numbers off the plan says nothing about the body", async () => {
  const { call, food } = await someone({ targetWeightKg: 80 });
  await food("PUT", "/weights", { weights: scale() });
  await food("PUT", "/numbers", { on: false });
  await (await call("POST", "/month")).text();
  const brief = world.asked[0].messages[1].content as string;
  expect(brief).toContain("não usa número de corpo");
  for (const word of ["Tendência", "heightCm", "targetWeightKg", " 80.", "81."]) expect(brief.split("PESSOA:")[1]!.split("CARGAS")[0]).not.toContain(word);
});

// --- Meals ---

test("the AI writes down a meal, and the phone hears it happen", async () => {
  const { food, view } = await someone();
  world.turns = [[["buscar_alimento", { termos: ["arroz", "frango"] }]], [lunch()], "Anotei uns 370 kcal."];
  const told = await steps(await food("POST", "/talk", say("almocei arroz e frango")));
  expect(told).toEqual([
    { step: "doing", text: "buscar_alimento" }, { step: "doing", text: "registrar_comida" }, { step: "meal", text: "r1" },
    { step: "text", text: "Anote", fresh: true }, { step: "text", text: "i uns 370 kcal." }, { step: "done" },
  ]);
  const [meal] = (await view()).meals;
  expect(meal).toMatchObject({ id: "r1", day: MONDAY, name: "Almoço", total: { kcal: 367, protein: 50.5 } });
  expect(meal.items.map((one: any) => one.kcal)).toEqual([128, 239]);
  const [first, , last] = world.asked;
  expect(first).toMatchObject({ reasoning: { effort: "low" }, tool_choice: "auto", stream: true, models: ["particle-ai/particle-1:free"] });
  expect(first.response_format).toBeUndefined();
  expect(first.tools.every((tool: any) => tool.function.strict)).toBe(true);
  expect(first.messages[0].content).toStartWith("# Contar calorias");
  expect(last.messages.at(-1)).toMatchObject({ role: "tool", name: "registrar_comida" });
  for (const secret of ["ana@example.com", "google:ana"]) expect(JSON.stringify(world.asked)).not.toContain(secret);
});

test("recipe ideas can use a photo and get estimates without adding a meal or closing the day", async () => {
  const { food, view } = await someone();
  world.turns = [[lunch({ fecha_o_dia: true })], "Faz o arroz com frango."];
  await (await food("POST", "/talk", say("Uma receita com isso?", { ideasOnly: true, day: MONDAY, photo: "/9j/AA==" }))).text();
  expect(world.asked[0].messages[0].content).toContain("medidas caseiras aproximadas");
  expect(JSON.stringify(world.asked[0].messages)).toContain("Registrar refeições no diário");
  expect(world.asked[1].messages.at(-1).content).toContain("SÓ A CONTA");
  expect(await view()).toMatchObject({ meals: [], full: [] });
  world.turns = [[lunch()], "Anotei."];
  await (await food("POST", "/talk", say("Comi uma porção", { day: MONDAY }))).text();
  expect((await view()).meals).toHaveLength(1);
});

test("a daily chat reads and writes its own date, including corrections", async () => {
  const { food, view } = await someone();
  const day = addDays(MONDAY, -4);
  world.turns = [[lunch()], [lunch({ dia: day })], "Anotei."];
  await (await food("POST", "/talk", say("Almocei", { day }))).text();
  expect(world.asked[1].messages.at(-1).content).toContain("só permite anotar");
  expect((await view()).meals.map((one: any) => one.day)).toEqual([day]);
  world.turns = ["Arroz e frango."];
  await (await food("POST", "/talk", say("O que comi?", { day }))).text();
  expect(world.asked.at(-1).messages[0].content).toContain("DIA SELECIONADO\nr1, Almoço");
  world.turns = [[lunch({ substitui: "r1" })], "Troca a data."];
  await (await food("POST", "/talk", say("Corrige", { day: MONDAY }))).text();
  expect((await view()).meals[0].day).toBe(day);
  expect((await food("POST", "/talk", say("oi", { day: addDays(MONDAY, 1) }))).status).toBe(400);
});

test("empty fields may come as null or as zeros", async () => {
  const { food, view } = await someone();
  const zeros = { base_g: 0, kcal: 0, proteina_g: 0, carbo_g: 0, gordura_g: 0, fibra_g: 0, alcool_g: 0 };
  const label = { base_g: 30, kcal: 120, proteina_g: 24, carbo_g: 3, gordura_g: 1.5, fibra_g: 0, alcool_g: 0 };
  world.turns = [[lunch({ substitui: "", itens: [{ ...item("arroz", 3, 100), valores: zeros }, { ...item("whey", 0, 30, "rotulo"), valores: label }] })], "Anotado."];
  await (await food("POST", "/talk", say("arroz e whey"))).text();
  expect((await view()).meals[0].total.kcal).toBe(248);
});

test("a photo goes to the AI with the message and stays nowhere", async () => {
  const file = join(mkdtempSync(join(tmpdir(), "food-")), "gymmr.db");
  const { food } = await someone({}, "ana", start({ DATA_FILE: file }));
  world.turns = [[lunch({ itens: [item("arroz", 3, 100, "foto")] })], "Anotei."];
  const photo = `/9j/${"SEGREDO".repeat(20)}==`;
  await (await food("POST", "/talk", say("foto do almoço", { photo }))).text();
  expect(world.asked[0].messages[1].content[1]).toEqual({ type: "image_url", image_url: { url: `data:image/jpeg;base64,${photo}` } });
  for (const one of readdirSync(join(file, ".."))) expect(readFileSync(join(file, "..", one), "latin1")).not.toContain("SEGREDO");
  expect((await food("POST", "/talk", say("oi", { photo: "https://example.com/a.jpg" }))).status).toBe(400);
});

test("asking again after losing the line tells the same thing and notes the meal once", async () => {
  const { food, view } = await someone();
  let release = () => {};
  world.hold = new Promise((resolve) => (release = resolve));
  world.turns = [[lunch()], "Anotei."];
  const question = say("almocei");
  const first = await food("POST", "/talk", question);
  await first.body!.cancel();
  expect(await (await food("POST", "/talk", say("e jantei"))).json()).toEqual({ error: "busy" });
  const second = food("POST", "/talk", question);
  release();
  expect((await steps(await second)).map((step) => step.step)).toEqual(["doing", "meal", "text", "text", "done"]);
  expect((await steps(await food("POST", "/talk", question))).at(-1)).toEqual({ step: "done" });
  expect((await view()).meals).toHaveLength(1);
  expect(world.asked).toHaveLength(2);
});

test("being out of credit is told apart from being down, and references only come from the folder", async () => {
  const { food } = await someone();
  world.turns = [402];
  expect(await steps(await food("POST", "/talk", say("oi")))).toEqual([{ step: "error", error: "ai_quota" }]);
  world.turns = [500];
  expect(await steps(await food("POST", "/talk", say("oi")))).toEqual([{ step: "error", error: "upstream" }]);
  world.asked = [];
  world.turns = [["references/porcoes.md", "../../../package.json", "__proto__"].map((arquivo) => ["ler_referencia", { arquivo }] as [string, unknown]), "Oi."];
  await (await food("POST", "/talk", say("oi"))).text();
  const [good, bad, worse] = world.asked[1].messages.slice(-3).map((message: any) => message.content);
  expect(good.length).toBeGreaterThan(500);
  expect([bad, worse].every((text) => text.startsWith("ERRO: só existem"))).toBe(true);
});

test("each person has so many questions a day", async () => {
  const { food } = await someone({}, "ana", start({ DAILY_MEALS: "1", DAILY_DIETS: "1" }));
  world.turns = ["Um.", "Dois."];
  await (await food("POST", "/talk", say("a"))).text();
  const refused = await food("POST", "/talk", say("b"));
  expect([refused.status, await refused.json()]).toEqual([429, { error: "quota" }]);
  const review = await food("POST", "/talk", say("c", { skill: "review" }));
  expect(review.status).toBe(200);
  // Left unread, what it asks for would land in the next test.
  await review.text();
});

test("food is found, written down, put right and taken back by hand, without the AI", async () => {
  const { food, view } = await someone();
  const { foods } = (await (await food("GET", "/search?q=arroz")).json()) as any;
  expect(foods[0]).toMatchObject({ id: 3, kcal: 128 });
  expect(foods[0].sizes.length).toBeGreaterThan(0);
  const meal = { key: "k1", day: MONDAY, name: "Almoço", items: [{ id: 3, grams: 100 }, { id: 410, grams: 150, weighed: true }] };
  for (let time = 0; time < 2; time++) expect((await food("POST", "/meals", meal)).status).toBe(200);
  expect((await view()).meals).toHaveLength(1);
  expect((await food("PUT", "/meals/r1", { grams: [200, 0] })).status).toBe(200);
  expect((await view()).meals[0]).toMatchObject({ id: "r1", key: "k1", total: { kcal: 256 }, items: [{ grams: 200 }] });
  expect((await food("PUT", "/meals/r1", { grams: [200, 0] })).status).toBe(409);
  await food("DELETE", "/meals/r1");
  // Deleting twice, as a phone that lost the answer does, must not take the next one.
  await food("POST", "/meals", { ...meal, key: "k2" });
  await food("DELETE", "/meals/r1");
  expect((await view()).meals.map((one: any) => one.id)).toEqual(["r2"]);
  expect((await food("POST", "/meals", { ...meal, key: "k3", items: [{ id: 99_999, grams: 10 }] })).status).toBe(400);
  expect(world.asked).toEqual([]);
});

test("a day is marked as whole and as not, and only whole days are for the trend", async () => {
  const { food, view } = await someone();
  await food("PUT", `/days/${MONDAY}`, { full: true });
  await food("PUT", `/days/${MONDAY}`, { full: true });
  expect((await view()).full).toEqual([MONDAY]);
  await food("PUT", `/days/${MONDAY}`, { full: false });
  expect((await view()).full).toEqual([]);
  expect((await food("PUT", "/days/hoje", { full: true })).status).toBe(400);
});

// --- The diet ---

test("the AI sets goals and a menu, and what was planned is written down with a tap", async () => {
  const { food, view } = await someone();
  const menu = { dias: [{ nome: "Dia 1", refeicoes: [{ nome: "Almoço", horario: "12:30", troca: "Batata", itens: [
    { ...item("arroz", 3, 620), medida: "6 conchas" }, { ...item("frango", 410, 420), medida: "3 filés" }, { ...item("feijão", 561, 300), medida: "2 conchas" }, { ...item("azeite", 260, 50), medida: "4 colheres" },
  ] }] }] };
  world.turns = [[["estimar_gasto", {}]], [["salvar_metas", goals]], [["salvar_cardapio", menu]], "Cut leve, 2.150 kcal."];
  const told = await steps(await food("POST", "/talk", say("Monta minha dieta.", { skill: "build" })));
  const back = world.asked[3].messages.at(-1).content as string;
  expect(told.map((step) => step.step)).toEqual(expect.arrayContaining(["goals", "menu"]));
  expect(world.asked[0].reasoning).toEqual({ effort: "medium" });
  const seen = await view();
  expect(seen.goals).toMatchObject({ phase: "cut", kcal: 2150, protein: 170, perWeek: -0.4, since: MONDAY, review: addDays(MONDAY, 21), why: "Cut leve" });
  expect(back).toStartWith("OK");
  expect(seen.menu[0].meals[0]).toMatchObject({ name: "Almoço", time: "12:30", items: [{ name: "arroz", amount: "6 conchas" }, {}, {}, {}] });
  await food("POST", "/meals", { key: "menu:1", day: MONDAY, planned: { day: 0, meal: 0 } });
  const [meal] = (await view()).meals;
  expect(meal).toMatchObject({ key: "menu:1", name: "Almoço" });
  expect(meal.total.kcal).toBe(seen.menu[0].meals[0].total.kcal);
  expect((await food("POST", "/meals", { key: "menu:2", day: MONDAY, planned: { day: 4, meal: 0 } })).status).toBe(409);
});

test("the review reads the weights and the whole days", async () => {
  const { food } = await someone();
  await food("PUT", "/weights", { weights: scale() });
  world.turns = [[["calcular_tendencia", { de: addDays(MONDAY, -27), ate: MONDAY }], ["salvar_metas", { ...goals, base: "registro" }]], "Tá andando, continua."];
  await (await food("POST", "/talk", say("Revisa.", { skill: "review" }))).text();
  expect(world.asked[0].messages[0].content).toStartWith("# Ajustar a dieta");
  const [found, saved] = world.asked[1].messages.slice(-2).map((message: any) => message.content);
  expect(found).toContain("28 pesagens");
  expect(found).toMatch(/Tendência: -0\.4\d? kg por semana/);
  // The limits go by the weight of now: 170 g over 80 kg, not over the 90 in the profile.
  expect(saved).toContain("(2.1 g/kg)");
});

test("what is dangerous is refused by the profile's answers", async () => {
  for (const [changes, why] of [[{ conditions: ["Kidneys"] }, "rins"], [{ medicines: ["Insulin"] }, "diabetes"], [{ conditions: ["Heart"] }, "coração"]] as const) {
    const { food, view } = await someone(changes);
    world.asked = [];
    world.turns = [[["salvar_metas", goals]], "Melhor ver com quem te acompanha."];
    await (await food("POST", "/talk", say("Monta.", { skill: "build" }))).text();
    expect(world.asked[1].messages.at(-1).content).toContain(why);
    expect((await view()).goals).toBeNull();
  }
  const { food, view } = await someone({ conditions: ["Heart"], dietCleared: "Cleared" });
  world.turns = [[["salvar_metas", goals]], "Pronto."];
  await (await food("POST", "/talk", say("Monta.", { skill: "build" }))).text();
  expect((await view()).goals).not.toBeNull();
});

test("under 18, pregnant or with an eating disorder there are no numbers, and they come back when that passes", async () => {
  for (const [changes, reason] of [[{ age: 16 }, "menor_de_idade"], [{ pregnancy: "Pregnant" }, "gravidez_ou_amamentacao"], [{ eating: "Disorder" }, "transtorno_alimentar"]] as const) {
    const { call, food, view } = await someone(changes);
    expect(await view()).toMatchObject({ off: { reason }, goals: null, meals: [], menu: [] });
    expect(await (await food("POST", "/meals", { key: "k", day: MONDAY, name: "Almoço", items: [{ id: 3, grams: 100 }] })).json()).toEqual({ error: "numbers_off" });
    world.asked = [];
    world.turns = [[lunch()], "Que tal ovo com pão?"];
    await (await food("POST", "/talk", say("O que eu como?"))).text();
    expect(world.asked[0].tools.map((tool: any) => tool.function.name)).toEqual(["ler_referencia", "anotar_saude"]);
    const said = world.asked[0].messages[0].content.split("# DADOS")[1];
    for (const word of ["PESO:", "METAS", "heightCm", "90"]) expect(said).not.toContain(word);
    await call("PUT", "/athlete", athlete({ ...changes, age: 28, pregnancy: "No", eating: "Fine" }));
    expect((await view()).off).toBeNull();
  }
});

test("what comes up talking is kept until the profile says it too", async () => {
  const { call, food, view } = await someone();
  const health = { gravidez: true, amamentacao: false, transtorno_alimentar: false, doenca_nos_rins: false, remedio_pra_glicose: false, outro_cuidado: "gota", profissional_liberou: false };
  world.turns = [[["anotar_saude", health], ["desligar_numeros", { motivo: "gravidez_ou_amamentacao", recado: "Por agora, sem calorias." }]], "Parabéns."];
  await (await food("POST", "/talk", say("descobri que tô grávida"))).text();
  expect(await view()).toMatchObject({ off: { reason: "gravidez_ou_amamentacao", note: "Por agora, sem calorias." }, noted: { pregnant: true, other: "gota" } });
  // The phone writes it in the profile. From there on the profile is what counts.
  await call("PUT", "/athlete", athlete({ pregnancy: "Pregnant" }));
  expect((await view()).noted).toEqual({ other: "gota" });
  // One tap is not enough to take back something about health.
  expect((await food("PUT", "/numbers", { on: true })).status).toBe(409);
  await call("PUT", "/athlete", athlete());
  await food("POST", "/health");
  expect(await view()).toMatchObject({ off: null, noted: {} });
});

test("whoever does not want numbers turns them off and on without losing the diet", async () => {
  const { food, view } = await someone();
  world.turns = [[["salvar_metas", goals]], "Pronto."];
  await (await food("POST", "/talk", say("Só as metas.", { skill: "build" }))).text();
  await food("PUT", "/numbers", { on: false });
  expect(await view()).toMatchObject({ off: { reason: "pedido_da_pessoa" }, goals: null });
  await food("POST", "/health");
  expect((await view()).off).not.toBeNull();
  await food("PUT", "/numbers", { on: true });
  expect((await view()).goals).toMatchObject({ kcal: 2150 });
});

test("erasing takes weights, meals and diet along, stops what is being answered and leaves nothing on the disk", async () => {
  const file = join(mkdtempSync(join(tmpdir(), "food-")), "gymmr.db");
  const { call, food, view } = await someone({}, "ana", start({ DATA_FILE: file }));
  await food("PUT", "/weights", { weights: [{ day: MONDAY, kg: 81.37 }] });
  await food("POST", "/meals", { key: "chave-secreta", day: MONDAY, name: "Almoço", items: [{ id: 3, grams: 100 }] });
  let release = () => {};
  world.hold = new Promise((resolve) => (release = resolve));
  world.turns = [[lunch()], "Anotei."];
  const answer = food("POST", "/talk", say("almocei"));
  while (!world.asked.length) await Bun.sleep(5);
  await call("DELETE");
  release();
  await (await answer).text();
  expect(await view()).toMatchObject({ weights: [], meals: [], goals: null, full: [] });
  const store = new Store(file);
  expect(store.meals("google:ana")).toEqual([]);
  store.close();
  for (const one of readdirSync(join(file, ".."))) expect(readFileSync(join(file, "..", one), "latin1")).not.toContain("chave-secreta");
});

test("nothing of this is there without a session, nor in the image without its files", async () => {
  const { url } = start();
  for (const path of ["", "/search?q=arroz"]) expect((await fetch(`${url}/v1/food${path}`)).status).toBe(401);
  expect(readFileSync(join(import.meta.dir, "../Dockerfile"), "utf8")).toContain("COPY food ./food");
});

import { describe, expect, test } from "bun:test";
import { atwater, calcular_tendencia, desligar_numeros, estimar_gasto, FOODS, type Goals, limits, refusals, registrar_comida, run, salvar_cardapio, salvar_metas, search, SKILL_TOOLS, type State, TOOLS, trend } from "./ferramentas";

const state = (over: Partial<State> = {}): State => ({ person: { age: 25, sex: "Male", weightKg: 80, heightCm: 178, mealsPerDay: 4 }, hoje: "2026-03-30", diary: [], weights: [], fullDays: [], ...over });
const eat = (nome: string, alimento_id: number | null, gramas: number, certeza = "medida", valores: unknown = null) => ({ nome, alimento_id, gramas, certeza, valores, contem: [] });
const cut = { fase: "cut", manutencao_kcal: 2700, base: "formula", kcal: 2250, proteina_g: 170, carbo_g: 235, gordura_g: 70, fibra_g: 30, ritmo_kg_semana: -0.4, semanas: 10, revisar_em_dias: 21, porque: "x" } as const;
const meta = (over: object = {}) => ({ ...cut, ...over }) as unknown as Goals & { base: string; revisar_em_dias: number; porque: string };
const day = (at: number) => new Date(Date.parse("2026-03-01T00:00:00Z") + at * 86_400_000).toISOString().slice(0, 10);

describe("tabela", () => {
  test("bate com o PDF da TACO", () => {
    const rice = FOODS.find((one) => one.id === 3)!;
    expect([rice.kcal, rice.p, rice.c, rice.g]).toEqual([128, 2.5, 28.1, 0.2]);
    expect(FOODS.length).toBe(593);
  });
  test("comida sem outro nome vem pronta, e o que falta é dito", () => {
    const first = (term: string) => search(term).foods[0]?.id;
    expect(first("arroz")).toBe(3);
    expect(first("feijão")).toBe(561);
    expect(first("feijão preto")).toBe(567);
    expect(first("peito de frango grelhado")).toBe(410);
    expect(first("arroz cru")).toBe(4);
    expect(first("aipim")).toBe(129);
    expect(first("leite de soja")).toBe(582);
    expect(first("contrafilé grelhado sem gordura")).toBe(346);
    expect(first("ovos mexidos") === 490 || first("ovos mexidos") === 488).toBe(true);
    expect(first("sardinha em lata")).toBe(319);
    expect(search("whey").note).toContain("rótulo");
    expect(search("macarrão cozido").note).toContain("CRU");
    expect(search("pizza").foods).toEqual([]);
  });
});

describe("registro", () => {
  const plate = { anotar: true, fecha_o_dia: false, dia: "2026-03-30", refeicao: "Almoço", substitui: null, itens: [eat("arroz", 3, 100), eat("feijão", 561, 140), eat("frango", 410, 150, "pesado")] };
  test("soma, dá a faixa e corrige no lugar", () => {
    const now = state();
    const said = registrar_comida(now, plate as never);
    expect(said).toContain("OK, registro r1");
    expect(now.diary[0]!.total.kcal).toBeCloseTo(128 + 106.4 + 238.5, 1);
    registrar_comida(now, { ...plate, substitui: "r1", itens: [plate.itens[0]] } as never);
    expect(now.diary.length).toBe(1);
    expect(now.diary[0]!.total.kcal).toBeCloseTo(128, 1);
  });
  test("id de refeição apagada não volta, e campo vazio pode vir zerado", () => {
    const now = state();
    registrar_comida(now, plate as never);
    registrar_comida(now, plate as never);
    now.diary.pop();
    const zeros = { base_g: 0, kcal: 0, proteina_g: 0, carbo_g: 0, gordura_g: 0, fibra_g: 0, alcool_g: 0 };
    expect(run(now, "registrar_comida", { ...plate, substitui: "", itens: [{ ...eat("arroz", 3, 100), valores: zeros }] })).toContain("OK, registro r3");
    expect(run(now, "registrar_comida", { ...plate, itens: [eat("whey", 0, 30, "rotulo", zeros)] })).toContain("sem alimento_id precisa de valores");
  });
  test("recusa rótulo que não fecha, dia que não chegou e registro que não existe", () => {
    const wrong = eat("whey", null, 30, "rotulo", { base_g: 30, kcal: 120, proteina_g: 24, carbo_g: 30, gordura_g: 1.5, fibra_g: 0, alcool_g: 0 });
    expect(registrar_comida(state(), { ...plate, itens: [wrong] } as never)).toContain("impossíveis");
    expect(registrar_comida(state(), { ...plate, dia: "2026-03-31" } as never)).toContain("até hoje");
    expect(registrar_comida(state(), { ...plate, substitui: "r9" } as never)).toContain("não existe registro r9");
  });
  test("rótulo por porção, conta sem anotar e dia fechado", () => {
    const now = state();
    const whey = eat("whey", null, 30, "rotulo", { base_g: 30, kcal: 120, proteina_g: 24, carbo_g: 3, gordura_g: 1.5, fibra_g: 0, alcool_g: 0 });
    expect(registrar_comida(now, { ...plate, anotar: false, itens: [whey] } as never)).toStartWith("SÓ A CONTA, nada foi anotado. Almoço: 120 kcal, P 24 g");
    expect(now.diary).toEqual([]);
    registrar_comida(now, { ...plate, fecha_o_dia: true, itens: [whey] } as never);
    expect(now.fullDays).toEqual(["2026-03-30"]);
  });
  test("álcool conta", () => {
    const now = state();
    registrar_comida(now, { ...plate, itens: [eat("cerveja", 474, 350)] } as never);
    expect(now.diary[0]!.total.alcool_g).toBeCloseTo(12.6, 1);
    expect(now.diary[0]!.total.kcal).toBeCloseTo(143.5, 1);
  });
});

describe("metas", () => {
  test("aceita um cut comum e diz os g/kg", () => expect(salvar_metas(state(), meta())).toContain("2.1 g/kg"));
  test("macros que não fecham voltam com o carboidrato certo", () => expect(salvar_metas(state(), meta({ carbo_g: 300 }))).toContain("o carboidrato é 235 g"));
  test("ritmo que não combina com o déficit", () => expect(salvar_metas(state(), meta({ ritmo_kg_semana: -0.8 }))).toContain("-0.41 kg por semana"));
  const no = (person: object, goals: object = {}) => refusals({ ...state().person, ...person }, meta(goals)).join(" | ");
  test("trava idade, gravidez, transtorno, rim e remédio pra glicose", () => {
    expect(no({ age: 17 })).toContain("18 anos");
    expect(no({ health: { pregnant: true } })).toContain("pré-natal");
    expect(no({ health: { eatingDisorder: true } })).toContain("transtorno");
    expect(no({ health: { kidneyDisease: true } })).toContain("rins");
    expect(no({ health: { glucoseMedicine: true } })).toContain("diabetes");
    expect(no({ health: { glucoseMedicine: true, clearedByProfessional: true } })).toBe("");
  });
  test("trava peso baixo agora e no fim", () => {
    expect(no({ weightKg: 55 })).toContain("abaixo de 18,5");
    expect(no({ weightKg: 61, heightCm: 178 }, { semanas: 12 })).toContain("cairia pra");
  });
  test("trava caloria baixa, déficit grande e ganho rápido", () => {
    expect(no({}, { kcal: 1400 })).toContain("menos que 1500");
    expect(no({ sex: "Female" }, { kcal: 1400, manutencao_kcal: 1800 })).toBe("");
    expect(no({}, { kcal: 1950 })).toContain("déficit de 28%");
    expect(no({ weightKg: 110 }, { kcal: 1950 })).toBe("");
    expect(no({}, { fase: "bulk", kcal: 3500, ritmo_kg_semana: 0.7 })).toContain("0,5%");
  });
});

test("frear um bulk rápido em dois passos pode, acelerar não", () => {
  const fast = { fase: "bulk", manutencao_kcal: 2150, kcal: 2750, ritmo_kg_semana: 0.55, carbo_g: 360 };
  const person = { ...state().person, weightKg: 75 };
  expect(refusals(person, meta(fast)).join()).toContain("0,5%");
  expect(refusals(person, meta(fast), meta({ kcal: 3000 }))).toEqual([]);
  expect(refusals(person, meta(fast), meta({ kcal: 2600 })).join()).toContain("0,5%");
});
test("saúde contada na conversa vira trava, e não some", () => {
  const now = state();
  const none = { gravidez: false, amamentacao: false, transtorno_alimentar: false, doenca_nos_rins: false, remedio_pra_glicose: false, outro_cuidado: null, profissional_liberou: false };
  run(now, "anotar_saude", { ...none, remedio_pra_glicose: true });
  run(now, "anotar_saude", none);
  expect(salvar_metas(now, meta())).toContain("diabetes");
  run(now, "anotar_saude", { ...none, outro_cuidado: "usa tirzepatida" });
  run(now, "anotar_saude", none);
  expect(salvar_metas(now, meta())).toContain("usa tirzepatida");
});

describe("cardápio", () => {
  const goals = { ...cut, kcal: 600, proteina_g: 60, carbo_g: 62, gordura_g: 12, fibra_g: 10 } as unknown as Goals;
  const item = (nome: string, alimento_id: number | null, gramas: number, contem: string[] = []) => ({ nome, alimento_id, gramas, medida: "", valores: null, contem });
  const menu = (...itens: object[]) => ({ dias: [{ nome: "Dia 1", refeicoes: [{ nome: "Almoço", horario: "12:00", itens, troca: "" }] }] }) as never;
  const one = (person: object = {}) => state({ goals, person: { age: 25, sex: "Male", weightKg: 80, heightCm: 178, mealsPerDay: 1, ...person } });
  test("fecha ou diz quanto falta", () => {
    expect(salvar_cardapio(one(), menu(item("arroz", 3, 150), item("feijão", 561, 140), item("frango", 410, 150), item("óleo", 272, 8)))).toStartWith("OK");
    expect(salvar_cardapio(one(), menu(item("arroz", 3, 150)))).toMatch(/faltam \d+ kcal/);
  });
  test("barra o que o perfil não deixa, e devolve o que não sabe conferir", () => {
    expect(salvar_cardapio(one({ allergies: ["Lactose"] }), menu(item("queijo", 463, 50)))).toContain("tem leite");
    expect(salvar_cardapio(one({ allergies: ["vegetariano"] }), menu(item("frango", 410, 150)))).toContain("tem carne");
    expect(limits({ allergies: ["alergia a kiwi"], willNotEat: ["jiló"] }).unclear).toEqual(["alergia a kiwi", "jiló"]);
  });
});

describe("tendência", () => {
  const line = (perWeek: number, count: number) => Array.from({ length: count }, (_, at) => ({ dia: day(at), kg: 80 + (perWeek * at) / 7 + [0.3, -0.4, 0.1, 0.4, -0.2, -0.3, 0.1][at % 7]! }));
  const intake = (kcal: number, count: number) => Array.from({ length: count }, (_, at) => ({ dia: day(at), kcal }));
  test("acha o gasto pelo peso e pela comida", () => {
    const found = trend(line(-0.5, 28), intake(2200, 28), day(0), day(27));
    if (!found.ok || !found.manutencao) throw new Error("devia dar");
    expect(found.kgSemana).toBeCloseTo(-0.5, 1);
    expect(found.agora).toBeCloseTo(78, 0);
    expect(Math.abs(found.manutencao.kcal - 2750)).toBeLessThan(60);
    expect(found.manutencao.margem).toBeLessThan(250);
  });
  test("duas semanas têm margem bem maior que quatro, e uma não basta", () => {
    const margin = (count: number) => { const found = trend(line(-0.5, count), intake(2200, count), day(0), day(count - 1)); return found.ok ? found.manutencao!.margem : Infinity; };
    expect(margin(14)).toBeGreaterThan(margin(28) * 2);
    expect(margin(7)).toBe(Infinity);
  });
  test("platô de verdade é dito como fora do ritmo, e não como água", () => {
    const now = state({ weights: line(0, 28), goals: meta() });
    expect(calcular_tendencia(now, { de: day(0), ate: day(27) })).toContain("fora do ritmo planejado");
    now.weights = line(-0.4, 28);
    expect(calcular_tendencia(now, { de: day(0), ate: day(27) })).toContain("Tá no ritmo");
    now.weights = line(-0.2, 12);
    expect(calcular_tendencia(now, { de: day(0), ate: day(11) })).toContain("Espera mais dias");
  });
  test("sem dia inteiro anotado não inventa gasto", () => expect(calcular_tendencia(state({ weights: line(0, 28) }), { de: day(0), ate: day(27) })).toContain("Poucos dias inteiros"));
});

test("desligar os números vale pra tudo", () => {
  const now = state();
  desligar_numeros(now, { motivo: "transtorno_alimentar", recado: "x" });
  for (const said of [estimar_gasto(now), salvar_metas(now, meta()), registrar_comida(now, {} as never), calcular_tendencia(now, { de: "", ate: "" })]) expect(said).toContain("desligados");
});
test("entrada torta não derruba nada", () => {
  for (const name of Object.keys(TOOLS)) if (name !== "ler_referencia") for (const input of [null, {}, [], { itens: [null] }, { dias: [{}] }]) expect(run(state(), name, input)).toBeString();
  expect(run(state(), "constructor", {})).toContain("não existe");
});
test("as definições servem pro modo strict", () => {
  const check = (one: Record<string, any>) => {
    if (one.type === "object") {
      expect(one.required).toEqual(Object.keys(one.properties));
      expect(one.additionalProperties).toBe(false);
      Object.values(one.properties).forEach((inner) => check(inner as never));
    }
    if (one.items) check(one.items);
    one.anyOf?.forEach(check);
  };
  Object.values(TOOLS).forEach((tool) => check(tool.parameters));
  for (const names of Object.values(SKILL_TOOLS)) for (const name of names) expect(TOOLS[name]).toBeDefined();
  expect(atwater({ proteina_g: 30, carbo_g: 54, gordura_g: 16 })).toBe(480);
});
test("seguranca.md é o mesmo nas três skills, e toda referência citada existe", async () => {
  const root = `${import.meta.dir}/../skills`;
  const read = (path: string) => Bun.file(`${root}/${path}`).text();
  const safety = await Promise.all(Object.keys(SKILL_TOOLS).map((skill) => read(`${skill}/references/seguranca.md`)));
  expect(new Set(safety).size).toBe(1);
  for (const skill of Object.keys(SKILL_TOOLS)) {
    for (const [, path] of (await read(`${skill}/SKILL.md`)).matchAll(/`(references\/[\w-]+\.md)`/g)) expect(await Bun.file(`${root}/${skill}/${path}`).exists()).toBe(true);
  }
});

test("as contas de exemplo de montar-dieta passam na conferência", () => {
  const item = (alimento_id: number, gramas: number) => ({ nome: "x", alimento_id, gramas, medida: "x", valores: null, contem: [] });
  const state = { hoje: "2027-01-04", weights: [], diary: [], fullDays: [], person: { age: 27, sex: "Male", heightCm: 178, weightKg: 80, mealsPerDay: 4 } } as unknown as State;
  expect(run(state, "salvar_metas", {
    fase: "cut", manutencao_kcal: 2750, base: "formula", kcal: 2300, proteina_g: 170, carbo_g: 247, gordura_g: 70, fibra_g: 30, ritmo_kg_semana: -0.41, semanas: 10, revisar_em_dias: 21, porque: "x",
  })).toStartWith("OK");
  const meals = [
    [item(53, 100), item(488, 150), item(272, 4), item(182, 80)], [item(3, 150), item(561, 140), item(410, 180), item(78, 80), item(260, 8)],
    [item(448, 170), item(7, 30), item(222, 130), item(558, 15)], [item(3, 100), item(561, 140), item(377, 130), item(109, 100), item(272, 4)],
  ];
  expect(run(state, "salvar_cardapio", { dias: [{ nome: "Dia 1", refeicoes: meals.map((itens) => ({ nome: "x", horario: "12:00", itens, troca: "x" })) }] })).toStartWith("OK");
});

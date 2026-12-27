/**
 * As ferramentas das skills de comida: o que a IA pode chamar e o que cada uma responde.
 *
 * Quem decide fase, calorias, macros e cardápio é a IA. Aqui só tem soma, busca na tabela e trava de saúde.
 * Sem dependência nenhuma, pra caber no servidor (Bun) do jeito que `planner.ts` já faz: devolve "OK ..." ou
 * "ERRO: ..." com o que tem que mudar, e a IA corrige.
 */
import taco from "./taco.json" with { type: "json" };

// --- Dados ---

export type Per100 = { kcal: number; proteina_g: number; carbo_g: number; gordura_g: number; fibra_g: number; alcool_g: number };
type Food = { id: number; nome: string; kcal: number; p: number; c: number; g: number; f: number; alcool?: number; tags: string[]; medidas?: Record<string, number | string>; conta?: string };
export const FOODS = (taco as unknown as { alimentos: Food[] }).alimentos;
const byId = new Map(FOODS.map((food) => [food.id, food]));
const per100 = (food: Food): Per100 => ({ kcal: food.kcal, proteina_g: food.p, carbo_g: food.c, gordura_g: food.g, fibra_g: food.f, alcool_g: food.alcool ?? 0 });

/** Os fatos da pessoa que mudam uma trava ou uma conta. Os nomes são os do perfil do app (athlete/Field.kt). */
export type Person = {
  age?: number; sex?: "Female" | "Male" | "Unsaid"; weightKg?: number; heightCm?: number; mealsPerDay?: number;
  allergies?: string[]; willNotEat?: string[];
  /** O que o app pergunta antes da primeira dieta, somado ao que a pessoa contou na conversa. */
  health?: { pregnant?: boolean; breastfeeding?: boolean; eatingDisorder?: boolean; kidneyDisease?: boolean; glucoseMedicine?: boolean; other?: string; clearedByProfessional?: boolean };
};
export type Goals = { fase: Phase; manutencao_kcal: number; kcal: number; proteina_g: number; carbo_g: number; gordura_g: number; fibra_g: number; ritmo_kg_semana: number; semanas: number; desde?: string };
export const PHASES = ["cut", "bulk", "manutencao", "recomposicao"] as const;
export type Phase = (typeof PHASES)[number];
type Macros = Per100 & { gramas: number };
export type Entry = { id: string; dia: string; refeicao: string; itens: { nome: string; alimento_id: number | null; gramas: number; certeza: Doubt; valores: Values | null }[]; total: Macros; menos: number; mais: number;
  /** Dada por quem anotou sem a IA, pra um envio repetido não virar duas refeições. */
  chave?: string };
export type Weight = { dia: string; kg: number };
export type State = {
  person: Person; hoje: string; goals?: Goals; diary: Entry[]; weights: Weight[];
  /** Dias que a pessoa disse que anotou inteiros. Só eles contam pra tendência. */
  fullDays: string[]; menu?: unknown; stopped?: { motivo: string; recado: string };
  /** O número do último registro. Quem apaga refeição guarda isto, senão um id velho volta em outra refeição. */
  ultimo?: number;
};

// --- Contas ---

const round = (value: number, digits = 0) => Number(value.toFixed(digits));
const ten = (kcal: number) => Math.round(kcal / 10) * 10;
const empty = (): Macros => ({ gramas: 0, kcal: 0, proteina_g: 0, carbo_g: 0, gordura_g: 0, fibra_g: 0, alcool_g: 0 });
const portion = (one: Per100, grams: number): Macros => ({
  gramas: grams, kcal: (one.kcal * grams) / 100, proteina_g: (one.proteina_g * grams) / 100, carbo_g: (one.carbo_g * grams) / 100,
  gordura_g: (one.gordura_g * grams) / 100, fibra_g: (one.fibra_g * grams) / 100, alcool_g: (one.alcool_g * grams) / 100,
});
const add = (a: Macros, b: Macros): Macros => Object.fromEntries(Object.entries(a).map(([key, value]) => [key, value + b[key as keyof Macros]])) as Macros;
const sum = (all: Macros[]) => all.reduce(add, empty());
export const atwater = (one: { proteina_g: number; carbo_g: number; gordura_g: number; alcool_g?: number }) => 4 * one.proteina_g + 4 * one.carbo_g + 9 * one.gordura_g + 7 * (one.alcool_g ?? 0);
const say = (one: Macros) => `${ten(one.kcal)} kcal, P ${round(one.proteina_g)} g, C ${round(one.carbo_g)} g, G ${round(one.gordura_g)} g, fibra ${round(one.fibra_g)} g${one.alcool_g >= 1 ? `, álcool ${round(one.alcool_g)} g` : ""}`;
const days = (from: string, to: string) => Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);
const bmi = (kg: number, cm: number) => kg / (cm / 100) ** 2;

/** Quanto cada jeito de medir costuma errar, em kcal. Rótulo: tolerância da Anvisa. Foto: uns 35 a 40% nos testes publicados. O resto é aproximação nossa. */
export const DOUBT = { pesado: 0.1, rotulo: 0.2, medida: 0.25, foto: 0.4, chute: 0.5 } as const;
type Doubt = keyof typeof DOUBT;

/** Uma reta pelos pontos: quanto sobe por dia e o erro padrão disso. */
function slope(points: { x: number; y: number }[], leastNoise: number) {
  const mx = points.reduce((all, one) => all + one.x, 0) / points.length;
  const my = points.reduce((all, one) => all + one.y, 0) / points.length;
  const spread = points.reduce((all, one) => all + (one.x - mx) ** 2, 0);
  const perDay = points.reduce((all, one) => all + (one.x - mx) * (one.y - my), 0) / spread;
  const left = points.reduce((all, one) => all + (one.y - my - perDay * (one.x - mx)) ** 2, 0);
  const noise = Math.max(Math.sqrt(left / Math.max(1, points.length - 2)), leastNoise);
  return { perDay, error: noise / Math.sqrt(spread) };
}

/** Um quilo de peso mudado vale mais ou menos isto. É média: gordura pura guarda mais, músculo guarda bem menos. */
export const KCAL_PER_KG = 7_700;

export function trend(weights: Weight[], intake: { dia: string; kcal: number }[], from: string, to: string) {
  const inside = weights.filter((one) => one.dia >= from && one.dia <= to).sort((a, b) => a.dia.localeCompare(b.dia));
  const eaten = intake.filter((one) => one.dia >= from && one.dia <= to);
  const span = days(from, to) + 1;
  if (inside.length < 4 || days(inside[0]!.dia, inside.at(-1)!.dia) < 10) return { ok: false as const, pesagens: inside.length, diasInteiros: eaten.length, dias: span };
  const mean = inside.reduce((all, one) => all + one.kg, 0) / inside.length;
  // O peso de um dia pro outro balança uns 0,5% a 0,7% sem mudar nada no corpo.
  const { perDay, error } = slope(inside.map((one) => ({ x: days(from, one.dia), y: one.kg })), mean * 0.005);
  const base = { ok: true as const, agora: mean + perDay * (days(from, inside.at(-1)!.dia) - inside.reduce((all, one) => all + days(from, one.dia), 0) / inside.length), dias: span, pesagens: inside.length, diasInteiros: eaten.length, media: mean, kgSemana: perDay * 7, margemKgSemana: 2 * error * 7 };
  if (eaten.length < Math.max(7, span * 0.6)) return { ...base, manutencao: null };
  const average = eaten.reduce((all, one) => all + one.kcal, 0) / eaten.length;
  return { ...base, manutencao: { comeu: average, kcal: average - perDay * KCAL_PER_KG, margem: 2 * error * KCAL_PER_KG } };
}

// --- Busca ---

const plain = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "").replace(/ü/g, "u");
const SAME: Record<string, string> = {
  aipim: "mandioca", macaxeira: "mandioca", mussarela: "mozarela", muzarela: "mozarela", mucarela: "mozarela", paozinho: "pao trigo frances", cacetinho: "pao trigo frances", bergamota: "mexerica",
  salsicha: "linguica", jerimum: "abobora", toscana: "linguica porco", strogonoff: "estrogonofe", ovos: "ovo galinha inteiro", tofu: "soja queijo tofu", castanhas: "castanha", bife: "carne bovina contra-file grelhado",
  "pao de forma": "pao trigo forma", "pao frances": "pao trigo frances", "carne moida": "carne bovina acem moido", "file de frango": "frango peito sem pele",
  "peito de frango": "frango peito sem pele", "clara de ovo": "ovo galinha clara", "leite em po": "leite po", "leite desnatado": "leite vaca desnatado reconstituido", "leite integral": "leite vaca integral reconstituido",
  "leite de soja": "soja extrato soluvel fluido", "bebida de soja": "soja extrato soluvel fluido", "extrato de soja": "soja extrato soluvel",
  leite: "leite vaca integral reconstituido", iogurte: "iogurte natural", "batata frita": "batata inglesa frita", fritas: "batata inglesa frita", batata: "batata inglesa", arroz: "arroz tipo 1", "arroz branco": "arroz tipo 1",
  feijao: "feijao carioca", ovo: "ovo galinha inteiro", "leite de coco": "leite coco", "pasta de amendoim": "amendoim", "queijo branco": "queijo minas frescal", cerveja: "cerveja pilsen", refrigerante: "refrigerante cola",
  "coca cola": "refrigerante cola", coca: "refrigerante cola", cuscuz: "cuscuz milho", farofa: "mandioca farofa", azeite: "azeite oliva", oleo: "oleo soja", acucar: "acucar refinado", cachaca: "cana aguardente",
  "tomate": "tomate semente cru", "extrato de tomate": "tomate extrato", "molho de tomate": "tomate molho", "salada de tomate": "tomate salada", cafe: "cafe infusao", "em lata": "conserva", "castanha do para": "castanha brasil",
  frango: "frango inteiro sem pele", "coxa de frango": "frango coxa", "sobrecoxa de frango": "frango sobrecoxa", "asa de frango": "frango asa", "frango a milanesa": "frango milanesa", "strogonoff de frango": "estrogonofe frango", "strogonoff de carne": "estrogonofe carne",
};
/** O que nenhuma tabela aqui tem direito. Melhor dizer do que devolver uma coisa parecida. */
const MISSING: [RegExp, string][] = [
  [/whey|hipercalorico|albumina|barrinha|barra de proteina|creatina|pre.?treino/, "não tem na tabela: usa o rótulo"],
  [/proteina de soja|\bpts\b|soja texturizada/, "não tem na tabela: usa o rótulo, e vê se o peso é seco ou hidratado"],
  [/macarrao|espaguete|talharim|penne/, "só tem macarrão CRU na tabela. Se o peso é cozido, estima os valores ou usa o prato pronto"],
  [/lasanha/, "a da tabela é só a massa cozida. Pra lasanha pronta, estima os valores"],
  [/tapioca|goma/, "só tem tapioca pronta com manteiga. Pra goma hidratada, usa o rótulo"],
];
const STOP = new Set(["de", "do", "da", "com", "e", "a", "o", "em", "na", "no"]);

export function search(term: string): { foods: Food[]; note?: string } {
  let text = plain(term).replace(/contra-?\s?file/g, "contra-file").replace(/[^\w\s-]/g, " ").replace(/\s+/g, " ").trim();
  const note = MISSING.find(([pattern]) => pattern.test(text))?.[1];
  const longest = Object.keys(SAME).sort((a, b) => b.length - a.length);
  // Uma troca só, a do nome mais comprido, e nunca quando a pessoa já disse o tipo ("arroz integral").
  const typed = /integral|preto|preta|doce|baroa|fradinho|jalo|codorna|dende|coco|mascavo|cristal/.test(text);
  const same = longest.find((name) => new RegExp(`(^|\\s)${name}(\\s|$)`).test(text) && !(typed && ["arroz", "feijao", "batata", "ovo", "leite", "azeite", "acucar", "oleo"].includes(name)));
  if (same) text = text.replace(same, SAME[same]!);
  const words = text.split(/[\s-]+/).filter((word) => word.length > 1 && !STOP.has(word) || /^\d$/.test(word));
  const raw = /\bcrua?s?\b/.test(text);
  const hits = FOODS.flatMap((food) => {
    const name = plain(food.nome).replace(/[^\w\s]/g, " ").split(/\s+/);
    let score = 0;
    for (const [index, word] of words.entries()) {
      const stem = word.length > 4 ? word.slice(0, -1) : word;
      const at = name.findIndex((part) => part === word || (stem.length > 3 && part.startsWith(stem)));
      if (at >= 0) score += (index === 0 ? 3 : 2) + (at === 0 ? 1.5 : 0) + (name[at] === word ? 0.5 : 0);
    }
    if (score < 3) return [];
    // Sem dizer nada, comida de prato é comida pronta.
    const isRaw = name.some((part) => part === "cru" || part === "crua");
    const hasCooked = isRaw && FOODS.some((other) => other !== food && plain(other.nome).startsWith(plain(food.nome).replace(/,? crua?$/, "")) && !/\bcrua?\b/.test(plain(other.nome)));
    if (!raw && isRaw && hasCooked) score -= 1.5;
    return [{ food, score: score - name.length * 0.05 }];
  });
  hits.sort((a, b) => b.score - a.score);
  const best = hits[0]?.score ?? 0;
  return { foods: hits.filter((one) => one.score >= best - 2.5).slice(0, 6).map((one) => one.food), note };
}

const line = (food: Food) => {
  const { fonte, ...sizes } = food.medidas ?? {};
  const words = Object.entries(sizes).map(([name, grams]) => `${name} ${grams} g`).join(", ");
  return `${food.id} | ${food.nome} | ${food.kcal} kcal, P ${food.p}, C ${food.c}, G ${food.g}, fibra ${food.f}${food.alcool ? `, álcool ${food.alcool}` : ""}${words ? ` | medidas (${fonte === "ibge" ? "IBGE" : "aproximadas"}): ${words}` : ""}${food.tags.length ? ` | tem ${food.tags.join(", ")}` : ""}`;
};

// --- Restrições ---

/** O que o perfil diz com palavras, no que a tabela sabe marcar. O que não casar com nada volta pra IA cuidar. */
const LIMITS: [RegExp, string[]][] = [
  [/vegan/, ["carne", "peixe", "crustaceo", "leite", "ovo", "animal"]], [/vegetarian/, ["carne", "peixe", "crustaceo"]],
  [/aplv|lactose|leite|laticinio|caseina/, ["leite"]], [/gluten|celiac|trigo/, ["gluten"]], [/\bovos?\b/, ["ovo"]], [/amendoim/, ["amendoim"]],
  [/castanha|nozes|oleaginosa|amendoa/, ["castanha"]], [/soja/, ["soja"]], [/camarao|crustaceo|frutos? do mar/, ["crustaceo"]], [/peixe/, ["peixe"]], [/porco|suin/, ["porco"]],
  [/gergelim/, ["gergelim"]], [/^carne$|carne vermelha/, ["carne"]],
];
export function limits(person: Person): { tags: Set<string>; unclear: string[] } {
  const tags = new Set<string>();
  const unclear: string[] = [];
  for (const word of [...(person.allergies ?? []), ...(person.willNotEat ?? [])]) {
    const found = LIMITS.filter(([pattern]) => pattern.test(plain(word))).flatMap(([, all]) => all);
    if (found.length) found.forEach((tag) => tags.add(tag));
    else unclear.push(word);
  }
  return { tags, unclear };
}
export const TAG_NAMES = ["carne", "porco", "peixe", "crustaceo", "leite", "ovo", "gluten", "soja", "amendoim", "castanha", "gergelim", "animal"] as const;

// --- Leitura do que a IA mandou ---

type Item = { nome: string; alimento_id: number | null; gramas: number; certeza?: Doubt; valores: Values | null; contem?: string[] };
/** Do rótulo ou da estimativa, valendo pra `base_g` gramas ou ml. Assim ninguém converte porção de cabeça. */
type Values = Per100 & { base_g: number };
const KEYS = ["kcal", "proteina_g", "carbo_g", "gordura_g", "fibra_g", "alcool_g"] as const;
const num = (value: unknown): value is number => typeof value === "number" && Number.isFinite(value);

function read(item: Item, wrong: string[]): Macros | undefined {
  const where = item?.nome || "item sem nome";
  if (!num(item?.gramas) || item.gramas <= 0 || item.gramas > 3_000) return void wrong.push(`${where}: gramas tem que ser de 1 a 3000`);
  if (item.alimento_id !== null && item.alimento_id !== undefined) {
    const food = byId.get(item.alimento_id);
    if (!food) return void wrong.push(`${where}: o alimento ${item.alimento_id} não existe na tabela. Usa buscar_alimento`);
    return portion(per100(food), item.gramas);
  }
  const given = item.valores;
  if (!given || !num(given.base_g) || given.base_g <= 0 || ![given.kcal, given.proteina_g, given.carbo_g, given.gordura_g, given.fibra_g, given.alcool_g].every((value) => num(value) && value >= 0)) {
    return void wrong.push(`${where}: sem alimento_id precisa de valores inteiro, do rótulo ou da sua estimativa`);
  }
  const own = Object.fromEntries(KEYS.map((key) => [key, (given[key] * 100) / given.base_g])) as Per100;
  if (own.kcal > 900 || own.proteina_g + own.carbo_g + own.gordura_g + own.alcool_g > 101) return void wrong.push(`${where}: valores impossíveis, passam de 100 g ou de 900 kcal em cada 100 g. base_g tá certo?`);
  const macros = atwater(own);
  // Fibra e adoçante deixam o rótulo um pouco abaixo da conta. Mais que isso é número trocado.
  if (Math.abs(macros - own.kcal) > Math.max(40, own.kcal * 0.25) && Math.abs(macros - 2 * own.fibra_g - own.kcal) > Math.max(40, own.kcal * 0.25)) {
    return void wrong.push(`${where}: ${round(own.kcal)} kcal em 100 g não bate com os macros, que dão ${round(macros)}. Confere os valores`);
  }
  return portion(own, item.gramas);
}

const stopped = (state: State) => state.stopped && `ERRO: os números tão desligados pra esta pessoa (${state.stopped.motivo}). Não fala de calorias, peso nem metas. Segue o seguranca.md.`;

// --- As ferramentas ---

export function buscar_alimento(_: State, input: { termos: string[] }): string {
  if (!Array.isArray(input?.termos) || !input.termos.length) return "ERRO: manda os nomes em termos.";
  return (input.termos.length > 400 ? "ATENÇÃO: só li os 400 primeiros nomes.\n\n" : "") + input.termos.slice(0, 400).map((term) => {
    const { foods, note } = search(String(term));
    return `"${term}"${note ? ` (${note})` : ""}\n${foods.map(line).join("\n") || "nada parecido na tabela. Usa o rótulo, ou estima os valores por 100 g e marca como chute"}`;
  }).join("\n\n") + "\n\nValores por 100 g. Arroz, feijão, carne e legume da tabela são SEM óleo, menos quando o nome diz frito ou refogado.";
}

/** O que uma quantidade tem dentro, pra tela mostrar item por item. */
export const measure = (item: { alimento_id: number | null; gramas: number; valores: Values | null }): Macros => read({ nome: "", ...item }, []) ?? empty();
export const total = (all: Macros[]) => sum(all);

/** Um id que nunca foi usado, mesmo que a última refeição tenha sido apagada. */
function nextId(state: State) {
  state.ultimo = Math.max(state.ultimo ?? 0, ...state.diary.map((one) => Number(one.id.slice(1)) || 0)) + 1;
  return `r${state.ultimo}`;
}

export function registrar_comida(state: State, input: { anotar: boolean; fecha_o_dia: boolean; dia: string; refeicao: string; substitui: string | null; itens: (Item & { certeza: Doubt })[] }): string {
  const off = stopped(state);
  if (off) return off;
  const wrong: string[] = [];
  if (!/^\d{4}-\d{2}-\d{2}$/.test(input?.dia ?? "") || (input.anotar && input.dia > state.hoje)) wrong.push(`dia tem que ser AAAA-MM-DD e até hoje, ${state.hoje}. O que ela ainda vai comer não se anota`);
  if (!input?.itens?.length) wrong.push("faltam os itens");
  const old = input?.substitui ? state.diary.findIndex((one) => one.id === input.substitui) : -1;
  if (input?.substitui && old < 0) wrong.push(`não existe registro ${input.substitui}. Os de hoje: ${state.diary.filter((one) => one.dia === state.hoje).map((one) => `${one.id} (${one.refeicao})`).join(", ") || "nenhum"}`);
  const parts = (input?.itens ?? []).map((item) => ({ item, macros: read(item, wrong), doubt: DOUBT[item.certeza] }));
  for (const { item, doubt } of parts) if (doubt === undefined) wrong.push(`${item.nome}: certeza é uma destas: ${Object.keys(DOUBT).join(", ")}`);
  if (wrong.length) return `ERRO:\n- ${wrong.join("\n- ")}`;
  const total = sum(parts.map((one) => one.macros!));
  // Os erros de um prato vão em parte pro mesmo lado e em parte se cancelam: metade de cada.
  const each = parts.map((one) => one.macros!.kcal * one.doubt);
  const doubt = Math.sqrt((each.reduce((all, one) => all + one, 0) ** 2 + each.reduce((all, one) => all + one ** 2, 0)) / 2);
  const before = state.diary[old];
  const entry: Entry = {
    id: before?.id ?? (input.anotar ? nextId(state) : ""), ...(before?.chave && { chave: before.chave }), dia: input.dia, refeicao: input.refeicao,
    itens: parts.map(({ item }) => ({ nome: item.nome, alimento_id: item.alimento_id, gramas: item.gramas, certeza: item.certeza, valores: item.valores })), total, menos: total.kcal - doubt, mais: total.kcal + doubt,
  };
  if (input.anotar) {
    if (old >= 0) state.diary[old] = entry;
    else state.diary.push(entry);
    if (input.fecha_o_dia && !state.fullDays.includes(input.dia)) state.fullDays.push(input.dia);
  }
  const today = sum(state.diary.filter((one) => one.dia === input.dia).map((one) => one.total));
  const worst = [...parts].sort((a, b) => b.macros!.kcal * b.doubt - a.macros!.kcal * a.doubt)[0]!;
  const banned = limits(state.person).tags;
  const hit = parts.flatMap(({ item }) => {
    const tags = item.alimento_id === null ? (item.contem ?? []) : byId.get(item.alimento_id)!.tags;
    return tags.filter((tag) => banned.has(tag)).map((tag) => `${item.nome} (${tag})`);
  });
  return [
    `${input.anotar ? `OK, registro ${entry.id}` : "SÓ A CONTA, nada foi anotado"}. ${input.refeicao}: ${say(total)}. Fica entre ${ten(entry.menos)} e ${ten(entry.mais)} kcal.`,
    `Por item: ${parts.map((one) => `${one.item.nome} ${ten(one.macros!.kcal)}`).join(", ")}.`,
    `Maior dúvida: ${worst.item.nome}, uns ${ten(worst.macros!.kcal * worst.doubt)} kcal pra cima ou pra baixo.`,
    `Dia ${input.anotar ? "até agora" : "sem contar isto"}: ${say(today)}.${state.goals ? ` Meta: ${state.goals.kcal} kcal e ${state.goals.proteina_g} g de proteína.` : " Sem meta definida."}`,
    ...(hit.length ? [`ATENÇÃO: o perfil restringe ${hit.join(", ")}. Se é alergia e já comeu, primeiro pergunta como ela tá se sentindo.`] : []),
  ].join("\n");
}

export function estimar_gasto(state: State): string {
  const off = stopped(state);
  if (off) return off;
  const { weightKg: kg, heightCm: cm, age, sex } = state.person;
  if (!kg || !cm || !age) return "ERRO: faltam peso, altura ou idade no perfil. Pergunta.";
  const mifflin = (male: boolean) => 10 * kg + 6.25 * cm - 5 * age + (male ? 5 : -161);
  const haaf = (male: boolean) => 11.936 * kg + 5.87728 * cm - 8.129 * age + (male ? 191.027 : 0) + 29.279;
  const both = sex === "Male" || sex === "Female" ? [sex === "Male"] : [false, true];
  const rows = both.map((male) => {
    const low = mifflin(male);
    const high = haaf(male);
    const name = both.length > 1 ? (male ? "com a conta de homem" : "com a conta de mulher") : "repouso";
    return `${name}: Mifflin ${ten(low)}, Ten Haaf ${ten(high)} (feita em gente que treina)\n` +
      [1.4, 1.5, 1.6, 1.7, 1.8, 2].map((level) => `  x ${level}: ${ten(low * level)} a ${ten(high * level)} kcal`).join("\n");
  });
  return `${rows.join("\n")}\nIMC ${round(bmi(kg, cm), 1)}.\nO fator já inclui o treino. 1,4 a 1,69 é vida sentada ou leve, 1,7 a 1,99 é ativa, 2 pra cima é trabalho pesado ou muito esporte. ` +
    "É ponto de partida: pra uma pessoa só, errar 10 a 15% é normal. Quem escolhe o fator é você.";
}

/** O que a saúde não deixa, seja qual for a ideia. Não escolhe meta nenhuma, só recusa. */
export function refusals(person: Person, goals: Goals, before?: Goals): string[] {
  const no: string[] = [];
  const { weightKg: kg = 0, heightCm: cm = 0, age = 0, health = {} } = person;
  if (age && age < 18) no.push("tem menos de 18 anos: sem meta de caloria, de peso nem de macro. Usa desligar_numeros");
  if (health.pregnant || health.breastfeeding) no.push("gravidez ou amamentação: a meta é com o pré-natal ou nutricionista. Usa desligar_numeros");
  if (health.eatingDisorder) no.push("sinal ou história de transtorno alimentar: número piora. Usa desligar_numeros");
  if (health.kidneyDisease && !health.clearedByProfessional) no.push("doença nos rins: proteína e dieta são com o médico ou nutricionista");
  if (health.glucoseMedicine && !health.clearedByProfessional && goals.fase !== "manutencao") no.push("remédio pra diabetes: mudar o quanto come pode exigir mudar a dose. Só com o médico sabendo");
  if (health.other && !health.clearedByProfessional) no.push(`${health.other}: meta nova só com quem acompanha sabendo`);
  if (!kg || !cm) return [...no, "faltam peso e altura no perfil"];
  const now = bmi(kg, cm);
  const end = bmi(kg + goals.ritmo_kg_semana * goals.semanas, cm);
  const deficit = goals.manutencao_kcal - goals.kcal;
  if (deficit > goals.manutencao_kcal * 0.03 && now < 18.5) no.push(`IMC ${round(now, 1)}, abaixo de 18,5: não dá pra tirar caloria`);
  else if (goals.ritmo_kg_semana < 0 && end < 18.5) no.push(`em ${goals.semanas} semanas o IMC cairia pra ${round(end, 1)}, abaixo de 18,5. Encurta ou para antes`);
  const most = now >= 30 ? 0.3 : 0.25;
  if (deficit > goals.manutencao_kcal * most) no.push(`déficit de ${round((deficit / goals.manutencao_kcal) * 100)}%, e o teto do app é ${most * 100}%`);
  const least = person.sex === "Female" ? 1_200 : 1_500;
  if (goals.kcal < least) no.push(`${goals.kcal} kcal é menos que ${least}, que só se faz com profissional acompanhando`);
  if (goals.ritmo_kg_semana < -kg * 0.01 - 0.05) no.push(`perder ${round(-goals.ritmo_kg_semana, 2)} kg por semana passa de 1% do peso`);
  // Quem tá freando um bulk que passou do ponto pode frear em dois passos.
  if (goals.ritmo_kg_semana > kg * 0.005 + 0.05 && !(before && goals.kcal < before.kcal)) no.push(`ganhar ${round(goals.ritmo_kg_semana, 2)} kg por semana passa de 0,5% do peso, e o que passa vira gordura`);
  if (goals.proteina_g > kg * 3.2) no.push(`proteína acima de 3,2 g/kg não tem motivo`);
  if (goals.gordura_g * 9 < goals.kcal * 0.15) no.push("gordura abaixo de 15% das calorias");
  return no;
}

export function salvar_metas(state: State, goals: Goals & { base: string; revisar_em_dias: number; porque: string }): string {
  const off = stopped(state);
  if (off) return off;
  const wrong: string[] = [];
  if (!PHASES.includes(goals?.fase)) return `ERRO: fase é uma destas: ${PHASES.join(", ")}.`;
  for (const key of ["manutencao_kcal", "kcal", "proteina_g", "carbo_g", "gordura_g", "fibra_g", "semanas", "ritmo_kg_semana"] as const) if (!num(goals[key])) wrong.push(`falta ${key}`);
  if (wrong.length) return `ERRO:\n- ${wrong.join("\n- ")}`;
  const macros = atwater(goals);
  if (Math.abs(macros - goals.kcal) > Math.max(30, goals.kcal * 0.02)) {
    wrong.push(`os macros somam ${round(macros)} kcal e a meta diz ${goals.kcal}. Pra fechar com esta proteína e esta gordura, o carboidrato é ${round((goals.kcal - 4 * goals.proteina_g - 9 * goals.gordura_g) / 4)} g`);
  }
  const change = goals.kcal - goals.manutencao_kcal;
  const share = change / goals.manutencao_kcal;
  if (goals.fase === "cut" && share > -0.03) wrong.push("cut sem déficit");
  if (goals.fase === "bulk" && share < 0.02) wrong.push("bulk sem sobra de caloria");
  if (goals.fase === "manutencao" && Math.abs(share) > 0.05) wrong.push("manutenção fica a até 5% do gasto");
  if (goals.fase === "recomposicao" && (share > 0.03 || share < -0.17)) wrong.push("recomposição fica entre 15% abaixo e o gasto");
  const expected = (change * 7) / KCAL_PER_KG;
  if (Math.abs(expected - goals.ritmo_kg_semana) > 0.2) wrong.push(`${round(change)} kcal por dia dá uns ${round(expected, 2)} kg por semana, e o ritmo diz ${goals.ritmo_kg_semana}`);
  wrong.push(...refusals(state.person, goals, state.goals));
  if (wrong.length) return `ERRO:\n- ${wrong.join("\n- ")}`;
  state.goals = { ...goals, desde: state.hoje };
  const kg = state.person.weightKg!;
  const lean = 25 * (state.person.heightCm! / 100) ** 2;
  const heavy = bmi(kg, state.person.heightCm!) >= 30 ? `, ou ${round(goals.proteina_g / lean, 1)} pelo peso de IMC 25` : "";
  return `OK. ${goals.fase}, ${goals.kcal} kcal (${share >= 0 ? "+" : ""}${round(share * 100)}% do gasto), P ${goals.proteina_g} g (${round(goals.proteina_g / kg, 1)} g/kg${heavy}), C ${goals.carbo_g} g (${round(goals.carbo_g / kg, 1)} g/kg), ` +
    `G ${goals.gordura_g} g (${round((goals.gordura_g * 900) / goals.kcal)}%). Em ${goals.semanas} semanas: uns ${round(goals.ritmo_kg_semana * goals.semanas, 1)} kg.`;
}

type MenuItem = Item & { medida: string };
type Menu = { dias: { nome: string; refeicoes: { nome: string; horario: string; itens: MenuItem[]; troca: string }[] }[] };
export function salvar_cardapio(state: State, menu: Menu): string {
  const off = stopped(state);
  if (off) return off;
  const goals = state.goals;
  if (!goals) return "ERRO: primeiro salvar_metas.";
  if (!menu?.dias?.length) return "ERRO: faltam os dias.";
  const { tags, unclear } = limits(state.person);
  const wrong: string[] = [];
  const reports = menu.dias.map((day) => {
    const before = wrong.length;
    const meals = day.refeicoes.map((meal) => sum(meal.itens.flatMap((item) => {
      const macros = read(item, wrong);
      if (item.alimento_id === null && !item.contem) wrong.push(`${item.nome}: diz em contem o que tem dentro, ou []`);
      const inside = item.alimento_id === null ? (item.contem ?? []) : (byId.get(item.alimento_id)?.tags ?? []);
      const banned = inside.filter((tag) => tags.has(tag));
      if (banned.length) wrong.push(`${day.nome}, ${meal.nome}: ${item.nome} tem ${banned.join(" e ")}, e o perfil não deixa`);
      return macros ? [macros] : [];
    })));
    const total = sum(meals);
    if (wrong.length > before) return "";
    const report = `${day.nome}: ${say(total)}. Por refeição: ${day.refeicoes.map((meal, index) => `${meal.nome} ${ten(meals[index]!.kcal)} kcal e ${round(meals[index]!.proteina_g)} g de proteína`).join("; ")}`;    const off = (value: number, goal: number, most: number, what: string, unit: string) => {
      if (Math.abs(value - goal) > goal * most) wrong.push(`${day.nome}: ${value < goal ? "faltam" : "sobram"} ${round(Math.abs(goal - value))} ${unit}${what} (deu ${round(value)}, a meta é ${goal})`);
    };
    off(total.kcal, goals.kcal, 0.05, "", "kcal");
    off(total.proteina_g, goals.proteina_g, 0.1, " de proteína", "g");
    off(total.gordura_g, goals.gordura_g, 0.2, " de gordura", "g");
    off(total.carbo_g, goals.carbo_g, 0.15, " de carboidrato", "g");
    if (total.fibra_g < goals.fibra_g * 0.8) wrong.push(`${day.nome}: fibra em ${round(total.fibra_g)} g, a meta é ${goals.fibra_g}`);
    if (state.person.mealsPerDay && day.refeicoes.length !== state.person.mealsPerDay) wrong.push(`${day.nome}: a pessoa come ${state.person.mealsPerDay} vezes por dia, e vieram ${day.refeicoes.length}`);
    return report;
  });
  if (wrong.length) return `ERRO:\n- ${[...new Set(wrong)].slice(0, 200).join("\n- ")}\nComo ficou: ${reports.filter(Boolean).join("\n") || "não deu pra somar"}`;
  state.menu = menu;
  return `OK\n${reports.join("\n")}\nMeta: ${goals.kcal} kcal, P ${goals.proteina_g} g, C ${goals.carbo_g} g, G ${goals.gordura_g} g, fibra ${goals.fibra_g} g.${unclear.length ? `\nO app não sabe conferir isto, confere você: ${unclear.join("; ")}` : ""}`;
}

/** Se dá pra dizer que tá no ritmo. Peso parado também é resposta, quando a margem é menor que o ritmo que se queria. */
function against(found: { kgSemana: number; margemKgSemana: number }, goals?: Goals): string {
  const away = Math.abs(found.kgSemana - (goals?.ritmo_kg_semana ?? 0));
  if (!goals) return found.margemKgSemana > 0.25 ? "A margem ainda é grande: espera mais dias." : "A margem é pequena: dá pra confiar na tendência.";
  if (away > Math.max(found.margemKgSemana, 0.1)) return `Tá fora do ritmo planejado (${goals.ritmo_kg_semana}), e a diferença é maior que a margem.`;
  return found.margemKgSemana > 0.25 ? "Pode estar no ritmo ou não: a margem ainda é grande. Espera mais dias." : "Tá no ritmo planejado, dentro da margem.";
}

export function calcular_tendencia(state: State, input: { de: string; ate: string }): string {
  const off = stopped(state);
  if (off) return off;
  const intake = state.fullDays.map((dia) => ({ dia, kcal: sum(state.diary.filter((one) => one.dia === dia).map((one) => one.total)).kcal })).filter((one) => one.kcal > 0);
  const found = trend(state.weights, intake, input?.de ?? "", input?.ate ?? "");
  if (!found.ok) return `POUCO DADO: ${found.pesagens} pesagens e ${found.diasInteiros} dias inteiros em ${found.dias} dias. Precisa de umas 4 pesagens espalhadas em mais de 10 dias, e melhor 2 a 4 semanas. Não muda a dieta por isto.`;
  const words = [
    `${found.dias} dias, ${found.pesagens} pesagens, ${found.diasInteiros} dias de comida inteiros. Peso de agora, sem o balanço do dia: ${round(found.agora, 1)} kg.`,
    `Tendência: ${found.kgSemana >= 0 ? "+" : ""}${round(found.kgSemana, 2)} kg por semana (${round((found.kgSemana / found.media) * 100, 2)}%), margem de ${round(found.margemKgSemana, 2)} pra cada lado.`,
    against(found, state.goals),
  ];
  if (found.manutencao) {
    words.push(`Média dos dias inteiros: ${ten(found.manutencao.comeu)} kcal. Pelo peso, o gasto dá uns ${ten(found.manutencao.kcal)}, entre ${ten(found.manutencao.kcal - found.manutencao.margem)} e ${ten(found.manutencao.kcal + found.manutencao.margem)}.`,
      "Esse gasto já vem no jeito de anotar desta pessoa: se ela esquece o óleo todo dia, a conta desconta sozinha.",
      ...(found.kgSemana > 0.3 ? ["Subindo rápido, parte é água e comida no corpo, que guardam menos que 7.700 kcal por kg. O gasto de verdade deve ser maior que esse."] : []));
  } else {
    const average = intake.filter((one) => one.dia >= input.de && one.dia <= input.ate);
    words.push(`Poucos dias inteiros pra calcular o gasto.${average.length ? ` Nos ${average.length} que tem (${average.map((one) => one.dia.slice(5)).join(", ")}), a média é ${ten(average.reduce((all, one) => all + one.kcal, 0) / average.length)} kcal.` : ""}`);
  }
  if (state.goals) words.push(`Meta de agora: ${state.goals.kcal} kcal, ${state.goals.ritmo_kg_semana} kg por semana, ${state.goals.fase}${state.goals.desde ? `, desde ${state.goals.desde}` : ""}.`);
  return words.join("\n");
}

/** Guarda o que ela contou de saúde, pra trava valer também na próxima conversa. Só liga, nunca desliga. */
export function anotar_saude(state: State, input: { gravidez: boolean; amamentacao: boolean; transtorno_alimentar: boolean; doenca_nos_rins: boolean; remedio_pra_glicose: boolean; outro_cuidado: string | null; profissional_liberou: boolean }): string {
  const old = state.person.health ?? {};
  state.person.health = {
    pregnant: old.pregnant || input.gravidez, breastfeeding: old.breastfeeding || input.amamentacao, eatingDisorder: old.eatingDisorder || input.transtorno_alimentar,
    kidneyDisease: old.kidneyDisease || input.doenca_nos_rins, glucoseMedicine: old.glucoseMedicine || input.remedio_pra_glicose,
    other: [...new Set([old.other, input.outro_cuidado?.slice(0, 2_000)])].filter(Boolean).join("; ") || undefined, clearedByProfessional: old.clearedByProfessional || input.profissional_liberou,
  };
  return `OK, guardado. Diz pra ela, em poucas palavras, que você vai levar isso em conta.${input.gravidez || input.amamentacao || input.transtorno_alimentar ? " Neste caso falta desligar_numeros." : ""}`;
}

export const REASONS = ["menor_de_idade", "gravidez_ou_amamentacao", "transtorno_alimentar", "baixo_peso", "doenca_ou_remedio", "pedido_da_pessoa"] as const;
export function desligar_numeros(state: State, input: { motivo: string; recado: string }): string {
  if (!REASONS.includes(input?.motivo as never) || !input.recado) return `ERRO: motivo é um destes: ${REASONS.join(", ")}. E manda o recado.`;
  state.stopped = input;
  state.goals = undefined;
  return "OK, o app parou de mostrar calorias, metas e peso. Continua ajudando com comida, sem número.";
}

// --- O que a IA vê ---

export type Tool = { name: string; description: string; parameters: object };
const shape = (properties: Record<string, object>) => ({ type: "object", properties, required: Object.keys(properties), additionalProperties: false });
const text = (description: string) => ({ type: "string", description });
const number = (description: string) => ({ type: "number", description });
const int = (description: string) => ({ type: "integer", description });
const list = (items: object, description?: string) => ({ type: "array", items, ...(description && { description }) });
const VALUES = {
  anyOf: [shape({ base_g: number("Pra quantos g ou ml valem estes números: a porção do rótulo, ou 100"), kcal: number("kcal"), proteina_g: number("g"), carbo_g: number("g"), gordura_g: number("g"), fibra_g: number("g, 0 se não sabe"), alcool_g: number("g, 0 se não tem") }), { type: "null" }],
  description: "Só quando alimento_id é null. Copia do rótulo como está, com a porção dele em base_g",
};
const ID = { type: ["integer", "null"], description: "O id que veio de buscar_alimento, ou null" };
const CONTAINS = list({ type: "string", enum: TAG_NAMES }, "O que tem dentro, quando alimento_id é null. [] se nada disso ou se veio da tabela");

export const TOOLS: Record<string, Tool> = {
  ler_referencia: { name: "ler_referencia", description: "Lê um arquivo de apoio da skill. Só se o texto dele não estiver já nas suas instruções.", parameters: shape({ arquivo: text("O caminho como está na skill, tipo references/porcoes.md") }) },
  buscar_alimento: { name: "buscar_alimento", description: "Procura na tabela brasileira (TACO) e devolve, pra cada nome, os alimentos parecidos com o id, os valores por 100 g e medidas caseiras. Manda todos os nomes de uma vez, numa chamada só. Vem antes de registrar_comida e de salvar_cardapio. Se nada servir, os valores vão em valores.", parameters: shape({ termos: list({ type: "string" }, "Um nome por alimento, com o preparo: \"peito de frango grelhado\"") }) },
  registrar_comida: {
    name: "registrar_comida", description: "Soma e anota o que a pessoa JÁ comeu, uma refeição por chamada. Com anotar false só faz a conta, pra comida que ela ainda não comeu ou pra comparar. Pra corrigir, manda a refeição inteira de novo com o id em substitui. Devolve o total, a faixa, a maior dúvida e como tá o dia: é daí que saem os números da sua resposta.",
    parameters: shape({
      anotar: { type: "boolean", description: "true só se ela já comeu" }, fecha_o_dia: { type: "boolean", description: "true só se ela disse que foi tudo que comeu neste dia. Dia fechado conta pra tendência" },
      dia: text("AAAA-MM-DD"), refeicao: text("Café da manhã, Almoço, Lanche, Jantar, Ceia ou o nome que ela usa. Se não disse, a que combina"), substitui: { type: ["string", "null"], description: "O registro que esta versão corrige, ou null" },
      itens: list(shape({
        nome: text("Como a pessoa chamou"), alimento_id: ID, gramas: number("O que ela comeu, em g ou ml, no mesmo estado do alimento escolhido: cru com cru, pronto com pronto"),
        certeza: { type: "string", enum: Object.keys(DOUBT), description: "De onde veio a quantidade: balança, rótulo, medida caseira, foto ou chute seu" }, valores: VALUES, contem: CONTAINS,
      })),
    }),
  },
  estimar_gasto: { name: "estimar_gasto", description: "Faz as contas de quanto a pessoa gasta por dia pelas fórmulas, com o peso, a altura e a idade do perfil. Você escolhe o fator. Só pra quem ainda não tem umas 2 a 4 semanas de peso e comida anotada: quem tem usa calcular_tendencia. Não guarda nada.", parameters: shape({}) },
  salvar_metas: {
    name: "salvar_metas", description: "Guarda a fase, as calorias e os macros que você decidiu, no lugar dos que tinha. O app confere a soma, o ritmo e a segurança, e recusa com o motivo. Vem antes de salvar_cardapio. Erro de conta se corrige. Recusa de saúde não se contorna.",
    parameters: shape({
      fase: { type: "string", enum: PHASES }, manutencao_kcal: int("Quanto você acha que ela gasta"), base: { type: "string", enum: ["formula", "registro"], description: "Se o gasto veio da fórmula ou do peso com a comida anotada" },
      kcal: int("Por dia"), proteina_g: int("g"), carbo_g: int("g"), gordura_g: int("g"), fibra_g: int("g"), ritmo_kg_semana: number("Negativo pra perder"), semanas: int("Até a próxima decisão grande"),
      revisar_em_dias: int("Quando olhar de novo"), porque: text("Por que estes números pra esta pessoa, falando com ela. Até três frases"),
    }),
  },
  salvar_cardapio: {
    name: "salvar_cardapio", description: "Guarda o cardápio inteiro, no lugar do que tinha: manda todos os dias, mesmo pra mudar um item. O app soma, confere com a meta e com as restrições, e diz o que falta ou sobra. Precisa de metas salvas e dos ids de buscar_alimento.",
    parameters: shape({
      dias: list(shape({
        nome: text("Dia 1, Dia de treino, Domingo..."),
        refeicoes: list(shape({
          nome: text("Almoço"), horario: text("HH:MM"),
          itens: list(shape({ nome: text("Como se fala"), alimento_id: ID, gramas: number("g ou ml"), medida: text("Do jeito que se serve: \"2 conchas\", \"1 filé médio\""), valores: VALUES, contem: CONTAINS })),
          troca: text("Uma troca que dá quase igual, com a quantidade. Curto"),
        })),
      })),
    }),
  },
  calcular_tendencia: { name: "calcular_tendencia", description: "Faz as contas do peso e da comida anotada num período: a tendência por semana, a margem de erro e o gasto que sai daí. Não decide nem guarda nada. Quer de 2 a 4 semanas, e precisa de umas 4 pesagens espalhadas em mais de 10 dias.", parameters: shape({ de: text("AAAA-MM-DD"), ate: text("AAAA-MM-DD") }) },
  anotar_saude: {
    name: "anotar_saude", description: "Guarda o que ELA contou de saúde e que muda a dieta, pra valer também nas próximas conversas. Chama antes de salvar_metas. Nunca o que você desconfia. false quer dizer só que ela não falou nisso, e não apaga o que já tava guardado.",
    parameters: shape({
      gravidez: { type: "boolean" }, amamentacao: { type: "boolean" }, transtorno_alimentar: { type: "boolean", description: "Só se ela disse que tem ou teve" }, doenca_nos_rins: { type: "boolean" },
      remedio_pra_glicose: { type: "boolean", description: "Insulina, sulfonilureia ou gliflozina" }, outro_cuidado: { type: ["string", "null"], description: "Outra doença ou remédio da lista \"Precisa de alguém junto\", em poucas palavras, ou null" }, profissional_liberou: { type: "boolean", description: "Ela disse que o médico ou nutricionista acompanha e liberou esta dieta" },
    }),
  },
  desligar_numeros: {
    name: "desligar_numeros", description: "Para de mostrar caloria, peso e meta no app inteiro e apaga as metas, quando número pode fazer mal ou a pessoa pediu. Só pros casos do seguranca.md. Depois dela você continua ajudando com comida, sem número nenhum.",
    parameters: shape({ motivo: { type: "string", enum: REASONS }, recado: text("O que a pessoa vai ler, com carinho e sem susto. Até três frases") }),
  },
};
/** Quais ferramentas cada skill usa. */
export const SKILL_TOOLS: Record<string, string[]> = {
  "contar-calorias": ["ler_referencia", "buscar_alimento", "registrar_comida", "anotar_saude", "desligar_numeros"],
  "montar-dieta": ["ler_referencia", "estimar_gasto", "calcular_tendencia", "buscar_alimento", "salvar_metas", "salvar_cardapio", "anotar_saude", "desligar_numeros"],
  "ajustar-dieta": ["ler_referencia", "calcular_tendencia", "buscar_alimento", "salvar_metas", "salvar_cardapio", "anotar_saude", "desligar_numeros"],
};
const RUN: Record<string, (state: State, input: never) => string> = { buscar_alimento, registrar_comida, estimar_gasto, salvar_metas, salvar_cardapio, calcular_tendencia, anotar_saude, desligar_numeros };
/** Um campo vazio pode vir como null, 0, texto vazio ou objeto zerado. Aqui dentro só existe null. */
function tidy(input: unknown): unknown {
  if (Array.isArray(input)) return input.map(tidy);
  if (typeof input !== "object" || input === null) return input;
  return Object.fromEntries(Object.entries(input).map(([key, value]) => {
    if (key === "alimento_id" && !value) return [key, null];
    if (key === "valores" && !(value as Values | null)?.base_g) return [key, null];
    if ((key === "substitui" || key === "outro_cuidado") && (!value || value === "null")) return [key, null];
    return [key, tidy(value)];
  }));
}

/** Roda uma chamada da IA. `ler_referencia` fica com quem carrega as skills, porque lê arquivo. */
export const run = (state: State, name: string, input: unknown): string => {
  try {
    return Object.hasOwn(RUN, name) ? RUN[name]!(state, tidy(input) as never) : `ERRO: não existe ${name}.`;
  } catch {
    return "ERRO: veio campo faltando ou no formato errado. Manda de novo, inteiro.";
  }
};

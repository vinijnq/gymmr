import { randomUUID } from "node:crypto";
import { z } from "zod";
import { CATALOG, type Exercise, exercise, type Limits, MUSCLE_NAMES, refusal } from "./catalog";
import type { Weight } from "../food/ferramentas/ferramentas";
import {
  addDays, type Athlete, DAYS, equipmentOf, type Evolution, fact, type Item, limitsFor, type Log, mondayOf, type Month, trainingDays,
  type Week, weekday, type Workout,
} from "./data";
import { type Ai, type Message, shape, type Tool, work } from "./ai";
import { exerciseNumbers, minutesOf, type MuscleWeek, round, startingNumbers, strongest } from "./numbers";
import { bodyOn, weightWords } from "./weight";

export const WEEKS = 4;

/** Everything the AI gets to know before it plans. */
export type Facts = {
  athlete: Athlete;
  /** Every time on the scale, from the oldest on. */
  weights: Weight[];
  /** Whether this person is better off without numbers about their body. Then nothing about weight goes to the AI. */
  numbersOff: boolean;
  /** Where the diet is headed, as `PHASES` calls it. */
  phase?: string;
  /** The last months of workouts, from the oldest on. */
  logs: Log[];
  muscles: (MuscleWeek & { week: string })[];
  months: Month[];
  today: string;
};

/** `considering` is an exercise the AI has on its mind right now, by its id. A week comes with the ones in it. */
export type Progress = (step: { step: "thinking" | "considering" | "month" | "week"; text?: string; week?: number; exercises?: string[] }) => void;
/** Slow enough to read. */
const CONSIDERING_MS = 1_500;

/** What somebody may do at their gym right now. */
class Room {
  readonly allowed: Exercise[];
  private readonly equipment: Set<string>;
  readonly limits: Limits;
  private readonly best: Map<string, number>;
  readonly week: ReturnType<typeof trainingDays>;

  constructor(readonly facts: Facts) {
    const recent = facts.logs.filter((log) => log.day >= addDays(facts.today, -14));
    this.limits = limitsFor(facts.athlete, recent.flatMap((log) => log.pains.map((pain) => pain.place)));
    this.equipment = equipmentOf(facts.athlete);
    this.allowed = CATALOG.filter((one) => !this.refusal(one));
    this.best = strongest(facts.athlete, facts.logs, bodyOn(facts.athlete, facts.weights));
    this.week = trainingDays(facts.athlete);
  }

  refusal = (one: Exercise) => refusal(one, this.equipment, this.limits);

  /** Whether somebody has trained for long enough, and lately, to take a full workout. */
  private get trained() {
    const months = fact(this.facts.athlete, "trainingMonths");
    const paused = fact(this.facts.athlete, "pausedMonths");
    return typeof months === "number" && months >= 6 && !(typeof paused === "number" && paused >= 2);
  }

  /** The days of a week that can still be trained on. */
  daysFrom(monday: string): number[] {
    return this.week.days.filter((day) => addDays(monday, day) >= this.facts.today);
  }

  /**
   * Reads a week the AI put together, or says everything that is wrong with it.
   *
   * @param full whether it should make use of the time there is, unlike a week that takes it easy.
   */
  read(input: unknown, number: number, monday: string, full = false): Week | string[] {
    const parsed = WeekInput.safeParse(input);
    if (!parsed.success) return parsed.error.issues.slice(0, 8).map((issue) => `${issue.path.join(".")}: ${issue.message}`);
    const wrong: string[] = [];
    const days = this.daysFrom(monday);
    const times = Math.min(this.week.times, days.length);
    const { treinos, foco } = parsed.data;
    if (treinos.length !== times) wrong.push(`a semana ${number} precisa de ${times} treinos, e vieram ${treinos.length}`);
    const taken = treinos.map((one) => DAYS.indexOf(one.dia));
    if (new Set(taken).size !== taken.length) wrong.push("tem dois treinos no mesmo dia");
    for (const day of taken) if (!days.includes(day)) wrong.push(`${DAYS[day]} não dá pra treinar. Dias que dá: ${days.map((one) => DAYS[one]).join(", ")}`);
    const workouts = treinos.map((one): Workout => {
      const items = one.exercicios.map((given): Item => {
        const found = exercise(given.id);
        const refused = found ? this.refusal(found) : "não existe no catálogo";
        if (!found || refused) wrong.push(`${one.titulo}, ${given.id}: ${refused}`);
        const bare = found?.load === "body";
        if (found && found.load !== "body" && found.load !== "added" && given.carga_kg <= 0) wrong.push(`${given.id}: falta a carga`);
        if (given.carga_leve_kg > given.carga_kg) wrong.push(`${given.id}: carga_leve_kg maior que a carga_kg`);
        const best = this.best.get(given.id);
        if (found && best && !bare && !found.timed && found.load !== "added") {
          // Not a rule about how much to lift, only about what a body can do.
          const asked = given.carga_kg * (1 + Math.min(given.repeticoes, 15) / 30);
          if (asked > best * 1.25) wrong.push(`${given.id}: ${given.carga_kg}kg x ${given.repeticoes} passa longe do máximo estimado, que é ${round(best)}kg. Confere a conta`);
        }
        for (const swap of given.trocas) {
          const other = exercise(swap.id);
          const reason = other ? this.refusal(other) : "não existe no catálogo";
          if (reason) wrong.push(`troca ${swap.id}: ${reason}`);
        }
        return {
          id: given.id, sets: given.series, reps: given.repeticoes, kg: bare ? 0 : given.carga_kg, lightKg: bare ? 0 : given.carga_leve_kg,
          rest: given.descanso_s, essential: given.essencial, why: given.porque,
          swaps: given.trocas.filter((swap) => swap.id !== given.id).map((swap) => ({ id: swap.id, kg: exercise(swap.id)?.load === "body" ? 0 : swap.carga_kg })),
        };
      });
      const ids = items.map((item) => item.id);
      if (new Set(ids).size !== ids.length) wrong.push(`${one.titulo}: exercício repetido`);
      if (!items.some((item) => item.essential)) wrong.push(`${one.titulo}: marca os essenciais`);
      const minutes = minutesOf(items);
      if (minutes > this.week.minutes * 1.15) wrong.push(`${one.titulo}: dá uns ${minutes} minutos, e a pessoa tem ${this.week.minutes}`);
      if (full && this.trained && minutes < this.week.minutes * 0.7) {
        wrong.push(`${one.titulo}: dá uns ${minutes} minutos, e a pessoa reservou ${this.week.minutes}. Soma séries nos principais ou mais um exercício`);
      }
      return { id: randomUUID(), day: DAYS.indexOf(one.dia), title: one.titulo, why: one.porque, minutes, items };
    });
    if (wrong.length) return [...new Set(wrong)].slice(0, 20);
    return { number, start: monday, focus: foco, workouts: workouts.sort((a, b) => a.day - b.day) };
  }

  /** What the AI needs to know, with the parts that change the least first. */
  brief(): string {
    const { athlete, logs, muscles, months, today } = this.facts;
    const known = Object.fromEntries(USEFUL.flatMap((id) => {
      if (this.facts.numbersOff && WEIGHT.includes(id)) return [];
      const value = fact(athlete, id);
      return value === undefined ? [] : [[athlete.profile.facts[id]!.sure ? id : `${id} (palpite)`, value]];
    }));
    const recent = logs.filter((log) => log.day >= addDays(today, -56));
    const past = months.slice(0, 3).map((month) =>
      `Mês ${month.number}, "${month.title}": ${month.why}${month.review ? ` Fechou com ${month.review.done} de ${month.review.planned} treinos. ${evolutionWords(month.review.muscles)}` : ""}`);
    return [
      `CATÁLOGO (só estes existem, e todos cabem na academia e nos limites da pessoa)\nid | nome | trabalha | ajuda | carga\n${this.allowed.map(line).join("\n")}`,
      `PESSOA: ${JSON.stringify(known)}`,
      bodyWords(this.facts),
      `LIMITES QUE O APP NÃO SABE CONFERIR (tu cuida): ${this.limits.unclear.join("; ") || "nenhum"}`,
      `CARGAS QUE A PESSOA DISSE NO COMEÇO\n${startingNumbers(athlete).join("\n") || "nenhuma"}`,
      `MESES ANTERIORES\n${past.join("\n") || "nenhum, este é o primeiro"}`,
      `ÚLTIMAS SÉRIES DE CADA EXERCÍCIO\n${exerciseNumbers(recent, bodyOn(athlete, this.facts.weights)).join("\n") || "ainda não treinou pelo app"}`,
      `SÉRIES POR MÚSCULO EM CADA SEMANA\n${muscleWords(muscles, addDays(today, -56)) || "nada ainda"}`,
      `HOJE: ${DAYS[weekday(today)]}, ${today}. A pessoa treina ${this.week.times} vezes por semana, tem ${this.week.minutes} minutos e pode em: ${this.week.days.map((day) => DAYS[day]).join(", ")}.`,
    ].join("\n\n");
  }
}

const LOADS: Record<Exercise["load"], string> = {
  total: "kg na barra, com a barra (20kg)", each: "kg em cada mão", one: "kg de um halter só", stack: "kg na placa do aparelho",
  added: "kg a mais que o corpo, 0 pra nenhum", body: "sem carga, manda 0",
};
const names = (muscles: Exercise["main"]) => muscles.map((muscle) => MUSCLE_NAMES[muscle]).join(", ") || "-";
const line = (one: Exercise) => `${one.id} | ${one.name} | ${names(one.main)} | ${names(one.helps)} | ${LOADS[one.load]}${one.timed ? ", repeticoes em segundos" : ""}`;

/** What of the profile matters to training. The rest stays out of it. */
const USEFUL = [
  "goals", "age", "sex", "heightCm", "targetWeightKg", "targetMonth", "trainingMonths", "pausedMonths", "injuries", "surgeries", "avoids",
  "clearance", "priorityMuscles", "loves", "hates", "split", "worked", "didNotWork", "sleepHours", "sports", "job", "whyNow", "quitBefore", "tone",
];

/** What says something about somebody's weight, even without saying how much it is. */
const WEIGHT = ["heightCm", "targetWeightKg", "targetMonth"];

const PHASE_NAMES: Record<string, string> = { cut: "perdendo gordura (cut)", bulk: "ganhando massa (bulk)", manutencao: "manutenção", recomposicao: "recomposição" };

function bodyWords({ athlete, weights, numbersOff, phase, today }: Facts): string {
  if (numbersOff) return "PESO: esta pessoa não usa número de corpo no app. Não fala de peso, caloria nem de emagrecer ou engordar.";
  return `PESO: ${weightWords(athlete, weights, today)}.${phase ? `\nDIETA: ${PHASE_NAMES[phase] ?? phase}.` : ""}`;
}

function muscleWords(weeks: (MuscleWeek & { week: string })[], since: string): string {
  const all = new Map<string, string[]>();
  for (const week of weeks) if (week.week >= since) all.set(week.week, [...(all.get(week.week) ?? []), `${MUSCLE_NAMES[week.muscle]} ${week.sets}`]);
  return [...all].map(([week, words]) => `${week}: ${words.join(", ")}`).join("\n");
}

const evolutionWords = (muscles: Evolution[]) => muscles.map((one) =>
  `${MUSCLE_NAMES[one.muscle as keyof typeof MUSCLE_NAMES]}: ${one.sets} séries (antes ${one.before})${one.strength === null ? "" : `, força ${one.strength >= 0 ? "+" : ""}${one.strength}%`}`).join("; ");

// --- What the AI may call ---

const Words = (most: number) => z.string().transform((text) => text.replace(/[*_#]/g, "").trim().slice(0, most));
const Kilos = z.number().min(0).max(500).transform((kg) => Math.round(kg * 4) / 4);
const WeekInput = z.object({
  foco: Words(120),
  treinos: z.array(z.object({
    dia: z.enum(DAYS),
    titulo: Words(40).refine((text) => text.length > 0, "falta o título"),
    porque: Words(200),
    exercicios: z.array(z.object({
      id: z.string(),
      series: z.number().int().min(1).max(8),
      repeticoes: z.number().int().min(1).max(300),
      carga_kg: Kilos,
      carga_leve_kg: Kilos,
      descanso_s: z.number().int().min(20).max(300),
      essencial: z.boolean(),
      porque: Words(160),
      trocas: z.array(z.object({ id: z.string(), carga_kg: Kilos })).max(3),
    })).min(2).max(12),
  })).max(7),
});
const MonthInput = z.object({ titulo: Words(40), porque: Words(400) });
const ReviewInput = z.object({ texto: Words(500) });
const NoteInput = z.object({ recado: Words(400) });

const text = (description: string) => ({ type: "string", description });
const int = (description: string) => ({ type: "integer", description });
const list = (items: object) => ({ type: "array", items });

function weekTool(room: Room, withNote: boolean): Tool {
  const id = { type: "string", enum: room.allowed.map((one) => one.id) };
  return {
    name: "salvar_semana",
    description: "Guarda uma semana inteira de treinos. O app confere tudo e responde OK ou o que precisa mudar.",
    parameters: shape({
      ...(withNote
        ? { recado: text("O que tu viu na semana que passou e o que mudou nesta, falando com a pessoa. Duas ou três frases.") }
        : { semana: int("Qual semana do mês, de 1 a 4") }),
      foco: text("O foco da semana em até 8 palavras"),
      treinos: list(shape({
        dia: { type: "string", enum: DAYS },
        titulo: text("Os músculos do dia, como \"Peito e tríceps\""),
        porque: text("Por que este treino é assim, em uma frase, falando com a pessoa"),
        exercicios: list(shape({
          id,
          series: int("Séries"),
          repeticoes: int("Repetições por série, ou segundos nos exercícios contados em segundos"),
          carga_kg: { type: "number", description: "A carga de hoje, no jeito de contar que está no catálogo" },
          carga_leve_kg: { type: "number", description: "A carga pra usar se no dia a outra estiver pesada demais" },
          descanso_s: int("Descanso entre as séries, em segundos"),
          essencial: { type: "boolean", description: "Se fica quando a pessoa tiver pouco tempo" },
          porque: text("Por que este exercício com esta carga, com o número que te fez escolher. Uma frase curta"),
          trocas: list(shape({ id, carga_kg: { type: "number" } })),
        })),
      })),
    }),
  };
}

const RULES = `Tu é o treinador do gymmr, um app de academia brasileiro. Tu monta o treino de UMA pessoa, com o que está abaixo, e quem decide é tu: divisão, exercícios, séries, repetições, descanso e carga.

COMO DECIDIR A CARGA
- Não existe fórmula no app. Olha as últimas séries, a tendência e o que a pessoa achou fácil ou pesado, e escolhe. Quando subir, manter ou baixar, diz por quê em "porque", com o número: "Fechou 3x10 com 20kg achando fácil, então 22kg".
- Sem histórico num exercício, parte das cargas que a pessoa disse, do peso, do sexo e do tempo de treino, e começa com umas 2 ou 3 repetições de sobra. Sobrar não é fazer com metade: carga de iniciante pra quem já treina há anos é erro.
- As cargas têm que combinar entre si. Quem agacha 80kg faz bem mais que isso no leg press e na elevação pélvica, e não puxa 20kg na puxada nem faz rosca com 5kg. Antes de escrever, compara cada carga com a força que a pessoa mostrou nos outros exercícios. Num lugar que dói, aí sim vai bem leve.
- Carga que existe na academia: barra sobe de 2 em 2kg ou mais (contando os dois lados), halter de 1 em 1 ou 2 em 2kg, máquina de 5 em 5kg.
- "carga_leve_kg" é o plano B daquele dia, uns 10 a 20% abaixo.

COMO MONTAR
- A semana precisa fazer sentido inteira: cada músculo com descanso entre um treino e outro, as prioridades da pessoa com mais séries e no começo do treino, e nenhum músculo grande esquecido.
- Iniciante ou parado há meses: poucos exercícios, movimentos simples, volume baixo, corpo todo ou superior e inferior. Mais séries só com mais estrada.
- Exercício composto antes do isolado. O que a pessoa ama entra quando couber, o que ela odeia fica de fora se tiver outro que sirva.
- As 4 semanas progridem, com quase os mesmos exercícios pra dar pra comparar: a carga ou as repetições sobem até a terceira, e a quarta alivia se a pessoa vem cansada, ou aperta se ela está sobrando.
- O peso é a média da semana e a tendência, porque a balança de um dia só mostra água. Quem está perdendo peso segura a carga e recupera pior, então não empilha série. Quem está ganhando aguenta mais. Carga que cai junto com o peso caindo rápido pede treino mais curto, não mais.
- Mês novo continua do anterior: sobe o que respondeu, muda o que travou, e troca parte dos exercícios quando fizer sentido.
- O treino tem que caber no tempo da pessoa, contando o descanso. Quem já treina há mais de seis meses usa o tempo que tem, uns 80 a 100% dele. O app conta 1 minuto por exercício pra se ajeitar, mais 4 segundos por repetição, mais o descanso de cada série.
- "trocas" são um ou dois exercícios pro mesmo músculo, de preferência com outro aparelho, pra quando ele estiver ocupado. Com a carga certa pra eles, não a mesma.
- Dor e lesão: o catálogo já vem sem o que o app sabe que machuca. O que sobrou e ainda pega perto do lugar, usa leve. Tu não é médico: não dá diagnóstico nem promete curar nada.

COMO ESCREVER
- Português do Brasil, como um treinador gente boa, com "tu" e o verbo na terceira pessoa ("tu treina"). Curto, sem emoji, sem asterisco, sem travessão. Não supõe o gênero da pessoa.
- Só usa as ferramentas. Se uma responder ERRO, corrige só o que ela apontou e chama de novo.`;

const abort = (signal: AbortSignal) => AbortSignal.any([signal, AbortSignal.timeout(20 * 60_000)]);

/** The Monday a month made today starts on: this week if there is still a day to train, or the next. */
export function firstMonday(athlete: Athlete, today: string): string {
  const monday = mondayOf(today);
  return trainingDays(athlete).days.some((day) => addDays(monday, day) >= today) ? monday : addDays(monday, 7);
}

const spoken = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "").replace(/-/g, " ");

/**
 * Finds the exercises that come up while the AI thinks, which is most of the wait. Nothing else of what it
 * thinks goes anywhere.
 */
export function considering(allowed: Exercise[], onStep: Progress, now = Date.now): (thought: string) => void {
  // It writes "lat-pulldown", "lat pulldown" and "Puxada na frente", all about the same one.
  const ways = new Map(allowed.flatMap((one) => [[one.id.replaceAll("-", " "), one.id], [spoken(one.name), one.id]] as const));
  const any = new RegExp(`(?<!\\w)(${[...ways.keys()].sort((a, b) => b.length - a.length).join("|")})(?!\\w)`, "g");
  const recent: string[] = [];
  let tail = "";
  let last = 0;
  return (thought) => {
    // A name may be split between two pieces, so the end of the last one stays.
    tail = (tail + spoken(thought)).slice(-300);
    if (now() - last < CONSIDERING_MS) return;
    // The very last word may still be growing into another name.
    const id = [...tail.slice(0, tail.search(/\w*$/)).matchAll(any)].map((found) => ways.get(found[1]!)!).findLast((one) => !recent.includes(one));
    if (!id) return;
    recent.push(id);
    if (recent.length > 12) recent.shift();
    last = now();
    onStep({ step: "considering", text: id });
  };
}

/** What the AI already got right of a month, to go on from there after a failure. Only worth something while [about] is the same. */
export type Draft = { about?: string; head?: z.infer<typeof MonthInput>; weeks: Week[]; said: Map<string, unknown> };
export const noDraft = (): Draft => ({ weeks: [], said: new Map() });

/** Has the AI put a whole month together, one week at a time. What is ready stays in [draft] even if the rest fails. */
export async function makeMonth(ai: Ai, facts: Facts, start: string, onStep: Progress, signal: AbortSignal, draft = noDraft()): Promise<Month> {
  const room = new Room(facts);
  const mondays = Array.from({ length: WEEKS }, (_, index) => addDays(start, index * 7));
  const plan = mondays.map((monday, index) => {
    const days = room.daysFrom(monday);
    return `Semana ${index + 1}, de ${monday}: ${Math.min(room.week.times, days.length)} treinos, em dias entre ${days.map((day) => DAYS[day]).join(", ")}`;
  });
  const about = `${room.brief()}\n${plan.join("\n")}`;
  if (draft.about !== about) Object.assign(draft, noDraft(), { about });
  const { weeks, said } = draft;
  const missing = () => `Falta ${draft.head ? "" : "definir_mes e "}${mondays.flatMap((_, index) => (weeks[index] ? [] : [`a semana ${index + 1}`])).join(", ")}. Manda tudo que falta de uma vez, e não repete o que já deu OK.`;
  const messages: Message[] = [
    { role: "system", content: RULES },
    {
      role: "user",
      content: `${room.brief()}\n\nTAREFA: monta o mês ${(facts.months[0]?.number ?? 0) + 1}.\n${plan.join("\n")}\n` +
        "Primeiro chama definir_mes, depois salvar_semana quatro vezes, uma pra cada semana. Manda as cinco chamadas de uma vez, na mesma resposta." +
        (said.size ? `\n\nJÁ DEU OK\n${[...said].map(([name, input]) => `${name}: ${JSON.stringify(input)}`).join("\n")}\n\n${missing()}` : ""),
    },
  ];
  const tools: Tool[] = [
    {
      name: "definir_mes",
      description: "Diz a ideia do mês antes das semanas.",
      parameters: shape({
        titulo: text("O nome do mês em até 4 palavras, como \"Base de força\""),
        porque: text("A divisão escolhida, por que ela serve pra esta pessoa e o que muda de uma semana pra outra, falando com ela. Até três frases."),
      }),
    },
    weekTool(room, false),
  ];
  const tellMonth = () => onStep({ step: "month", text: draft.head!.titulo });
  const tellWeek = (week: Week) =>
    onStep({ step: "week", week: week.number, text: week.focus, exercises: [...new Set(week.workouts.flatMap((one) => one.items.map((item) => item.id)))] });
  onStep({ step: "thinking" });
  if (draft.head) tellMonth();
  weeks.forEach(tellWeek);
  await work(
    ai, messages, tools,
    (name, input) => {
      if (name === "definir_mes") {
        const read = MonthInput.safeParse(input);
        if (!read.success) return "ERRO: manda titulo e porque.";
        draft.head = read.data;
        said.set(name, input);
        tellMonth();
        return "OK";
      }
      const number = Number((input as { semana?: number } | null)?.semana);
      const monday = mondays[number - 1];
      if (name !== "salvar_semana" || !monday) return "ERRO: semana vai de 1 a 4.";
      // The last one may be a week to recover in.
      const week = room.read(input, number, monday, number < WEEKS);
      if (Array.isArray(week)) return `ERRO:\n- ${week.join("\n- ")}`;
      weeks[number - 1] = week;
      said.set(`semana ${number}`, input);
      tellWeek(week);
      return "OK";
    },
    () => draft.head !== undefined && mondays.every((_, index) => weeks[index]),
    missing,
    { signal: abort(signal), effort: "medium", rounds: 7, onThought: considering(room.allowed, onStep) },
  );
  return { id: randomUUID(), number: (facts.months[0]?.number ?? 0) + 1, start, title: draft.head!.titulo, why: draft.head!.porque, weeks };
}

/** Has the AI read the week that ended and set the next one right. */
export async function adjustWeek(ai: Ai, facts: Facts, month: Month, index: number, signal: AbortSignal): Promise<Week> {
  const room = new Room(facts);
  const next = month.weeks[index]!;
  const last = month.weeks[index - 1]!;
  const done = facts.logs.filter((log) => log.week === last.start);
  let week: Week | undefined;
  const show = (one: Week) => JSON.stringify({
    foco: one.focus,
    treinos: one.workouts.map((workout) => ({
      dia: DAYS[workout.day], titulo: workout.title,
      exercicios: workout.items.map((item) => ({
        id: item.id, series: item.sets, repeticoes: item.reps, carga_kg: item.kg, carga_leve_kg: item.lightKg, descanso_s: item.rest, essencial: item.essential,
        trocas: item.swaps.map((swap) => ({ id: swap.id, carga_kg: swap.kg })),
      })),
    })),
  });
  const what = done.map((log) => `${DAYS[weekday(log.day)]}, "${log.title}": ${{ Done: "feito", Partial: "feito pela metade", Stopped: "parou no meio" }[log.end]}, ` +
    `${log.minutes} minutos${log.pains.length ? `, doeu: ${log.pains.map((pain) => pain.place).join(", ")}` : ""}${log.changes.length ? `. Mudou na hora: ${log.changes.join("; ")}` : ""}`);
  const missed = last.workouts.filter((workout) => !done.some((log) => log.workout === workout.id)).map((workout) => `${DAYS[workout.day]}, "${workout.title}"`);
  await work(
    ai,
    [
      { role: "system", content: RULES },
      {
        role: "user",
        content: `${room.brief()}\n\nMÊS ATUAL: "${month.title}". ${month.why}\n\nSEMANA QUE PASSOU (${last.start})\nO que era: ${show(last)}\nFeito: ${what.join(" | ") || "nada"}\nFaltou: ${missed.join(" | ") || "nada"}\n\n` +
          `PRÓXIMA SEMANA (${next.start}, a ${next.number} de ${WEEKS}), como estava planejada: ${show(next)}\n\n` +
          "TAREFA: ajusta a próxima semana pelo que aconteceu e chama salvar_semana. Muda o que precisa mudar e deixa o resto. " +
          "Se ela faltou, não cobra e não empilha o que ficou pra trás. No recado, diz o que tu viu e o que mudou.",
      },
    ],
    [weekTool(room, true)],
    (name, input) => {
      if (name !== "salvar_semana") return "ERRO: só existe salvar_semana.";
      const note = NoteInput.safeParse(input);
      const read = room.read(input, next.number, next.start);
      if (Array.isArray(read)) return `ERRO:\n- ${read.join("\n- ")}`;
      week = { ...read, note: note.success ? note.data.recado : undefined };
      return "OK";
    },
    () => week !== undefined,
    () => "Falta chamar salvar_semana.",
    { signal: abort(signal), effort: "medium", rounds: 4 },
  );
  return week!;
}

/** Has the AI tell somebody how the month went, from numbers that are already worked out. */
export async function reviewMonth(ai: Ai, facts: Facts, month: Month, muscles: Evolution[], signal: AbortSignal): Promise<string> {
  const start = month.start;
  const logs = facts.logs.filter((log) => log.week >= start && log.week < addDays(start, WEEKS * 7));
  let said: string | undefined;
  await work(
    ai,
    [
      { role: "system", content: RULES },
      {
        role: "user",
        content: `MÊS ${month.number}, "${month.title}": ${month.why}\n\n${bodyWords(facts)}\n\nTREINOS: ${logs.filter((log) => log.end !== "Stopped").length} de ${month.weeks.flatMap((week) => week.workouts).length}\n` +
          `MÚSCULOS: ${evolutionWords(muscles)}\n\nEXERCÍCIOS\n${exerciseNumbers(logs, bodyOn(facts.athlete, facts.weights)).join("\n")}\n\n` +
          "TAREFA: conta pra pessoa como foi o mês e chama fechar_mes. O que mais evoluiu com o número, o que ficou pra trás, e o que o próximo mês vai fazer sobre isso. Até quatro frases, sem inventar número.",
      },
    ],
    [{ name: "fechar_mes", description: "Guarda o fechamento do mês.", parameters: shape({ texto: text("O fechamento, falando com a pessoa") }) }],
    (_, input) => {
      const read = ReviewInput.safeParse(input);
      if (!read.success || !read.data.texto) return "ERRO: manda o texto.";
      said = read.data.texto;
      return "OK";
    },
    () => said !== undefined,
    () => "Falta chamar fechar_mes.",
    { signal: abort(signal), effort: "low", rounds: 2 },
  );
  return said!;
}

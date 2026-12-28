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
import { RULES, WEEK_TASKS } from "./rules";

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

/** How much of the time somebody has a workout may take. The prompt says the same. */
const MOST_TIME = 1.1;
const LEAST_TIME = 0.9;
/** The last week of a month, which may be one to recover in. */
const LEAST_EASY = 0.7;
/** The most somebody lifts once with one dumbbell, as a share of what they weigh. Generous: it is only there to catch a mistake. */
const MOST_IN_A_HAND = 0.75;
/** More of a workout than this is not lifting any more. */
const MOST_CARDIO = 0.5;

/** What somebody may do at their gym right now. */
export class Room {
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
    this.abs = this.planAbs();
  }

  /** What no wish changes: the gym does not have it, it hurts, or it is a movement to stay away from. */
  impossible = (one: Exercise) => refusal(one, this.equipment, this.limits);

  refusal = (one: Exercise) => one.cardio && /cardio|aer[oó]bic/i.test(JSON.stringify(fact(this.facts.athlete, "hates") ?? ""))
    ? "a pessoa pediu para ficar sem cardio" : this.impossible(one);

  /** Whether nobody of this weight would lift it, for what has never been lifted here. It happens when the weight of a bar goes to each hand. */
  private tooHeavy(one: Exercise, kg: number, reps: number) {
    return (one.load === "each" || one.load === "one") && kg * (1 + Math.min(reps, 15) / 30) > bodyOn(this.facts.athlete, this.facts.weights)(this.facts.today) * MOST_IN_A_HAND;
  }

  /** What is off about a load. Not a rule about how much to lift, only about what a body can do. */
  tooMuch(one: Exercise, kg: number, reps: number): string[] {
    const wrong: string[] = [];
    if (one.load !== "body" && one.load !== "added" && kg <= 0) wrong.push(`${one.id}: falta a carga`);
    const best = this.best.get(one.id);
    if (best && one.load !== "body" && !one.timed && one.load !== "added" && kg * (1 + Math.min(reps, 15) / 30) > best * 1.25) {
      wrong.push(`${one.id}: ${kg}kg x ${reps} passa longe do máximo estimado, que é ${round(best)}kg. Confere a conta`);
    }
    if (!best && !one.timed && this.tooHeavy(one, kg, reps)) wrong.push(`${one.id}: ${kg}kg num halter só é demais pra ela. A carga é a de UM halter, e não a da barra`);
    if (one.cardio && reps > MOST_MINUTES) wrong.push(`${one.id}: cardio é em minutos, até ${MOST_MINUTES}, e veio ${reps}`);
    if (!one.cardio && reps > 300) wrong.push(`${one.id}: ${reps} repetições ou segundos é demais, vai até 300`);
    return wrong;
  }

  /** Whether somebody has trained for long enough, and lately, to take a full workout. */
  private get trained() {
    const months = fact(this.facts.athlete, "trainingMonths");
    const paused = fact(this.facts.athlete, "pausedMonths");
    return typeof months === "number" && months >= 6 && !(typeof paused === "number" && paused >= 2);
  }

  /** Whether what is left of the time can go to cardio: there is some this person can do, and does not hate. */
  private get cardio() {
    return this.allowed.some((one) => one.cardio);
  }

  /** The shortest a workout may be. Without cardio, somebody who is starting would need too many sets to fill it. */
  private least(number: number) {
    const share = number < WEEKS ? LEAST_TIME : LEAST_EASY;
    return Math.round(this.week.minutes * (this.cardio ? share : Math.min(share, this.trained ? 0.8 : 0.5)));
  }

  /**
   * How many workouts of a week have something for the abs, and why there are none to ask for. A belly that was cut,
   * hurts or carries a baby is up to the person and their doctor, and so is what somebody cannot stand, unless they picked it.
   */
  readonly abs: { least: number; words: string };
  private planAbs(): { least: number; words: string } {
    const { athlete } = this.facts;
    const said = (...ids: string[]) => plain(JSON.stringify(ids.map((id) => fact(athlete, id) ?? "")));
    const pregnancy = fact(athlete, "pregnancy");
    if (pregnancy === "Pregnant" || pregnancy === "Breastfeeding") return { least: 0, words: "fica de fora deste plano, em todos os treinos e nas trocas" };
    if (absRestricted(athlete)) return { least: 0, words: "não é obrigatório. Ela contou algo que pode pegar nele: lê injuries, surgeries e avoids, e na dúvida deixa de fora" };
    if (!this.allowed.some(isAbs)) return { least: 0, words: "não sobrou nenhum exercício que dá pra ela, então fica de fora" };
    const wanted = said("priorityMuscles");
    if (/abs|obliques/.test(wanted) || /abdom/.test(said("loves"))) return { least: Math.min(2, this.week.times), words: `é prioridade dela. Põe em ${Math.min(2, this.week.times)} treinos da semana ou mais` };
    if (/abdom|prancha/.test(said("hates"))) return { least: 0, words: "ela odeia, então pode ficar de fora" };
    const least = this.week.times >= 3 && this.week.minutes >= 45 ? 2 : 1;
    return { least, words: `põe em pelo menos ${least} ${least === 1 ? "treino" : "treinos"} da semana, com 2 ou 3 séries` };
  }

  /** The days of a week that can still be trained on. */
  daysFrom(monday: string): number[] {
    return this.week.days.filter((day) => addDays(monday, day) >= this.facts.today);
  }

  /** Reads a week the AI put together, or says everything that is wrong with it. */
  read(input: unknown, number: number, monday: string): Week | string[] {
    const parsed = WeekInput.safeParse(input);
    if (!parsed.success) return parsed.error.issues.slice(0, 60).map((issue) => `${issue.path.join(".")}: ${issue.message}`);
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
        if (given.carga_leve_kg > given.carga_kg) wrong.push(`${given.id}: carga_leve_kg maior que a carga_kg`);
        if (found) wrong.push(...this.tooMuch(found, given.carga_kg, given.repeticoes));
        if (found && !found.cardio && given.descanso_s < 20) wrong.push(`${given.id}: descanso_s vai de 20 a 300`);
        for (const swap of given.trocas) {
          const other = exercise(swap.id);
          const heavy = other && !this.best.has(swap.id) && !other.timed && this.tooHeavy(other, swap.carga_kg, given.repeticoes);
          const reason = !other ? "não existe no catálogo" : heavy ? `${swap.carga_kg}kg num halter só é demais pra ela. A carga é a de UM halter` : !!other.cardio !== !!found?.cardio ? "cardio só troca com cardio" : this.refusal(other);
          if (reason) wrong.push(`troca ${swap.id}: ${reason}`);
        }
        return {
          id: given.id, sets: given.series, reps: given.repeticoes, kg: bare ? 0 : given.carga_kg, lightKg: bare ? 0 : given.carga_leve_kg,
          // Nothing comes after it to rest for.
          rest: found?.cardio && given.series === 1 ? 0 : given.descanso_s, essential: given.essencial, why: given.porque,
          swaps: given.trocas.filter((swap) => swap.id !== given.id).map((swap) => ({ id: swap.id, kg: exercise(swap.id)?.load === "body" ? 0 : swap.carga_kg })),
        };
      });
      const ids = items.map((item) => item.id);
      if (new Set(ids).size !== ids.length) wrong.push(`${one.titulo}: exercício repetido`);
      if (!items.some((item) => item.essential)) wrong.push(`${one.titulo}: marca os essenciais`);
      const minutes = minutesOf(items);
      const has = this.week.minutes;
      if (minutes > has * MOST_TIME) wrong.push(`${one.titulo}: dá uns ${minutes} minutos, e a pessoa tem ${has}. Tira uns ${minutes - has}`);
      if (minutes < this.least(number)) {
        wrong.push(`${one.titulo}: dá uns ${minutes} minutos, e a pessoa tem ${has}. Faltam uns ${has - minutes}: ` +
          `soma série ou exercício pros músculos do dia${this.cardio ? ", e o que sobrar vira cardio no fim" : ""}`);
      }
      const cardio = items.filter((item) => exercise(item.id)?.cardio);
      if (cardio.length === items.length || minutesOf(cardio) > has * MOST_CARDIO) wrong.push(`${one.titulo}: é mais cardio que musculação`);
      // A short one may come first, to warm up.
      if (items.some((item, at) => cardio.includes(item) && item.reps > 5 && items.slice(at).some((after) => !cardio.includes(after)))) wrong.push(`${one.titulo}: cardio vai no fim`);
      return { id: randomUUID(), day: DAYS.indexOf(one.dia), title: one.titulo, why: one.porque, minutes, items };
    });
    const loads = new Map<string, number[]>();
    for (const item of workouts.flatMap((one) => one.items)) if (item.kg > 0) loads.set(item.id, [...(loads.get(item.id) ?? []), item.kg]);
    for (const [id, all] of loads) {
      if (Math.max(...all) > Math.min(...all) * 2) wrong.push(`${id}: está com ${all.join("kg num dia e ")}kg no outro. Confere qual é a certa`);
    }
    const abs = workouts.filter((one) => one.items.some((item) => isAbs(exercise(item.id)))).length;
    const least = Math.min(this.abs.least, workouts.length);
    if (abs < least) wrong.push(`abdômen em ${abs} treinos, e esta semana pede em pelo menos ${least}. Põe um exercício dele, com 2 ou 3 séries, no lugar de uma parte do cardio`);
    wrong.push(...this.uneven(workouts, number), ...mismatched(workouts, this.best));
    if (wrong.length) return [...new Set(wrong)].slice(0, 200);
    return { number, start: monday, focus: foco, workouts: workouts.sort((a, b) => a.day - b.day) };
  }

  /** The muscles a week forgets or overdoes. How many sets each one gets is up to the AI, but adding them up is not what it is good at. */
  private uneven(workouts: Workout[], number: number): string[] {
    const sets = new Map<string, number>();
    for (const item of workouts.flatMap((one) => one.items)) {
      const one = exercise(item.id);
      if (!one || one.cardio) continue;
      for (const [muscles, share] of [[one.main, 1], [one.helps, 0.5]] as const) for (const muscle of muscles) sets.set(muscle, (sets.get(muscle) ?? 0) + item.sets * share);
    }
    const name = (muscle: string) => MUSCLE_NAMES[muscle as keyof typeof MUSCLE_NAMES];
    const over = [...sets].filter(([, count]) => count > MOST_SETS)
      .map(([muscle, count]) => `${name(muscle)}: ${count} séries na semana é demais, contando metade quando só ajuda. Passa de ${MOST_SETS}: tira de onde sobra`);
    // An easy week, little time or a beginner may well leave something out.
    if (number === WEEKS || !this.trained || workouts.length * this.week.minutes < 150) return over;
    const under = BIG.filter((muscle) => (sets.get(muscle) ?? 0) < LEAST_SETS && this.allowed.filter((one) => one.main.includes(muscle)).length > 1)
      .map((muscle) => `${name(muscle)}: só ${sets.get(muscle) ?? 0} séries na semana inteira. Dá pelo menos ${LEAST_SETS}, tirando de quem tem mais ou do cardio`);
    return [...over, ...under];
  }

  /** What the AI needs to know, with the parts that change the least first. */
  brief(): string {
    const { athlete, logs, muscles, months, today } = this.facts;
    const known = Object.fromEntries(USEFUL.flatMap((id) => {
      if (this.facts.numbersOff && WEIGHT.includes(id)) return [];
      const value = fact(athlete, id);
      return value === undefined ? [] : [[athlete.profile.facts[id]!.sure ? id : `${id} (palpite)`, value]];
    }));
    const recent = logs.filter((log) => log.day >= addDays(today, -HISTORY_DAYS));
    const past = months.slice(0, 12).map((month) =>
      `Mês ${month.number}, "${month.title}": ${month.why}${month.review ? ` Fechou com ${month.review.done} de ${month.review.planned} treinos. ${evolutionWords(month.review.muscles)}` : ""}`);
    return [
      `CATÁLOGO (só estes existem, e todos cabem na academia e nos limites da pessoa)\nid | nome | trabalha | ajuda | carga\n${this.allowed.map(line).join("\n")}`,
      `PESSOA: ${JSON.stringify(known)}`,
      bodyWords(this.facts),
      `LIMITES QUE O APP NÃO SABE CONFERIR (você cuida): ${this.limits.unclear.join("; ") || "nenhum"}`,
      `CARGAS QUE A PESSOA DISSE NO COMEÇO\n${startingNumbers(athlete).join("\n") || "nenhuma"}`,
      `MESES ANTERIORES\n${past.join("\n") || "nenhum, este é o primeiro"}`,
      `ÚLTIMAS SÉRIES DE CADA EXERCÍCIO\n${exerciseNumbers(recent, bodyOn(athlete, this.facts.weights)).join("\n") || "ainda não treinou pelo app"}`,
      `SÉRIES POR MÚSCULO EM CADA SEMANA\n${muscleWords(muscles, addDays(today, -HISTORY_DAYS)) || "nada ainda"}`,
      `HOJE: ${DAYS[weekday(today)]}, ${today}. A pessoa treina ${this.week.times} vezes por semana, tem ${this.week.minutes} minutos (cada treino tem que dar de ${this.least(1)} a ${this.week.minutes}, e na semana 4 pelo menos ${this.least(WEEKS)}) e pode em: ${this.week.days.map((day) => DAYS[day]).join(", ")}.`,
      `ABDÔMEN: ${this.abs.words}.`,
    ].join("\n\n");
  }
}

export const isAbs = (one?: Exercise) => !!one && (one.main.includes("Abs") || one.main.includes("Obliques"));
const plain = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "");
/** What was done to a belly or happens in one, without accents. A disc has a hernia too, and that one is the back's. */
const BELLY = /abdom|barriga|diastase|cesar|\bparto|hernia(?! (de disco|discal|lombar|cervical))|umbig|virilha|apendi|vesicula|bariatr|lipo|histerec|utero/;

export function absRestricted(athlete: Athlete, pains: string[] = []) {
  const pregnancy = fact(athlete, "pregnancy");
  return pregnancy === "Pregnant" || pregnancy === "Breastfeeding" ||
    BELLY.test(plain(JSON.stringify([...pains, ...["injuries", "avoids", "surgeries"].map((id) => fact(athlete, id))])));
}

/** The muscles nobody who trains leaves behind, and how many sets a week can be before it is plainly wrong. */
const BIG = ["Chest", "Back", "Quads", "Hamstrings"] as const;
const LEAST_SETS = 5;
const MOST_SETS = 28;

/** Dumbbells heavier, in both hands, than the bar in the same movement. It happens when a load is worked out for the two together. */
function mismatched(workouts: Workout[], best: Map<string, number>): string[] {
  const items = workouts.flatMap((one) => one.items);
  const worth = (item: Item) => item.kg * (1 + Math.min(item.reps, 15) / 30);
  return items.flatMap((hand) => {
    const one = exercise(hand.id);
    if (one?.load !== "each" || best.has(hand.id)) return [];
    const bar = items.find((item) => {
      const other = exercise(item.id);
      return other?.load === "total" && other.moves[0] === one.moves[0] && other.main[0] === one.main[0] && worth(hand) * 2 > worth(item) * MOST_OF_A_BAR;
    });
    return bar ? [`${hand.id}: ${hand.kg}kg em CADA mão não combina com ${bar.id} de ${bar.kg}kg na barra. Cada halter leva de 35 a 40% da barra`] : [];
  });
}

const LOADS: Record<Exercise["load"], string> = {
  total: "kg na barra, com a barra (20kg)", each: "kg em cada mão", one: "kg de um halter só", stack: "kg na placa do aparelho",
  added: "kg a mais que o corpo, 0 pra nenhum", body: "sem carga, manda 0",
};
const names = (muscles: Exercise["main"]) => muscles.map((muscle) => MUSCLE_NAMES[muscle]).join(", ") || "-";
const line = (one: Exercise) => one.cardio
  ? `${one.id} | ${one.name} | CARDIO | ${names([...one.main, ...one.helps])} | sem carga, manda 0, repeticoes em minutos`
  : `${one.id} | ${one.name} | ${names(one.main)} | ${names(one.helps)} | ${LOADS[one.load]}${one.timed ? ", repeticoes em segundos" : ""}`;

/** What of the profile matters to training. The rest stays out of it. */
const USEFUL = [
  "goals", "age", "sex", "heightCm", "targetWeightKg", "targetMonth", "trainingMonths", "pausedMonths", "injuries", "surgeries", "avoids",
  "clearance", "priorityMuscles", "loves", "hates", "split", "worked", "didNotWork", "sleepHours", "sports", "job", "whyNow", "quitBefore", "tone",
  "volume", "repStyle",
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

/** The longest cardio, in minutes. Anything above it was meant in seconds. */
const MOST_MINUTES = 60;

/** Two dumbbells add up to less than the bar. Above this much of it, one of the loads is wrong. */
const MOST_OF_A_BAR = 1.3;

/** How far back the workouts go to the AI. */
const HISTORY_DAYS = 182;

const Words = (most: number) => z.string().transform((text) => text.replace(/[*_#]/g, "").trim().slice(0, most));
const Kilos = z.number().min(0).max(500).transform((kg) => Math.round(kg * 4) / 4);
const WeekInput = z.object({
  foco: Words(1_000),
  treinos: z.array(z.object({
    dia: z.enum(DAYS),
    titulo: Words(200).refine((text) => text.length > 0, "falta o título"),
    porque: Words(2_000),
    exercicios: z.array(z.object({
      id: z.string(),
      series: z.number().int().min(1).max(8),
      repeticoes: z.number().int().min(1).max(3_600),
      carga_kg: Kilos,
      carga_leve_kg: Kilos,
      descanso_s: z.number().int().min(0).max(300),
      essencial: z.boolean(),
      porque: Words(2_000),
      trocas: z.array(z.object({ id: z.string(), carga_kg: Kilos })).max(3),
    })).min(2).max(12),
  })).max(7),
});
const MonthInput = z.object({ titulo: Words(200), porque: Words(4_000) });
const ReviewInput = z.object({ texto: Words(5_000) });
const NoteInput = z.object({ recado: Words(4_000) });

const text = (description: string) => ({ type: "string", description });
const int = (description: string) => ({ type: "integer", description });
const list = (items: object) => ({ type: "array", items });

function weekTool(room: Room, withNote: boolean): Tool {
  const id = { type: "string", enum: room.allowed.map((one) => one.id) };
  return {
    name: "salvar_semana",
    description: "Guarda uma semana inteira de treinos. Obrigatória: a semana só existe se vier aqui. Vai completa, com todos os treinos e exercícios, porque o que não vier some. O app confere tudo e responde OK, e aí acabou, ou ERRO com o que mudar, e aí manda a semana inteira de novo.",
    parameters: shape({
      ...(withNote
        ? { recado: text("O que você viu na semana que passou e o que mudou nesta, falando com a pessoa. Duas ou três frases.") }
        : { semana: int("Qual semana do mês, de 1 a 4") }),
      foco: text("O que esta semana tem de diferente, em até 8 palavras"),
      treinos: list(shape({
        dia: { type: "string", enum: DAYS, description: "Um dos dias em que ela pode. Nunca dois treinos no mesmo dia" },
        titulo: text("Os músculos do dia, como \"Peito e tríceps\""),
        porque: text("Por que este treino é assim, em uma frase, falando com a pessoa"),
        exercicios: list(shape({
          id,
          series: int("De 1 a 8, quase sempre de 2 a 5. No cardio, 1"),
          repeticoes: int("Repetições por série, ou segundos nos exercícios contados em segundos, ou minutos no cardio"),
          carga_kg: { type: "number", description: "A carga de trabalho, contada como diz a última coluna do catálogo: com a barra, UM halter, ou a placa. 0 só no que é sem carga" },
          carga_leve_kg: { type: "number", description: "De 10 a 20% abaixo de carga_kg, num peso que existe, pra um dia ruim. Nunca maior" },
          descanso_s: int("Descanso entre as séries, em segundos, de 20 a 300. No cardio, 0"),
          essencial: { type: "boolean", description: "true nos 2 a 4 que ficam quando ela tiver metade do tempo. Nunca o cardio" },
          porque: text("Por que este exercício com esta carga, com o número que te fez escolher. Uma frase curta"),
          trocas: { ...list(shape({ id, carga_kg: { type: "number", description: "A carga certa pra ESTE exercício, e não a do que saiu" } })), description: "Um ou dois do mesmo músculo, em outro aparelho, que não estejam neste treino. [] se não tem" },
        })),
      })),
    }),
  };
}

const abort = (signal: AbortSignal) => AbortSignal.any([signal, AbortSignal.timeout(20 * 60_000)]);

/** A first plan needs a full week. A replacement for an active plan can use the days left. */
export function firstMonday(athlete: Athlete, today: string, firstPlan: boolean): string {
  const monday = mondayOf(today);
  if (firstPlan) return today === monday ? monday : addDays(monday, 7);
  return trainingDays(athlete).days.some((day) => addDays(monday, day) >= today) ? monday : addDays(monday, 7);
}

/** Reuse the checked movements and light loads. Even with no days left, there is time for measurements. */
function adaptation(first: Week, today: string): Week {
  const start = mondayOf(today);
  const workouts = first.workouts.filter((one) => addDays(start, one.day) >= today).flatMap((one) => {
    const items = one.items.filter((item) => item.essential && !exercise(item.id)?.cardio).map((item) => ({
      ...item, sets: Math.min(2, item.sets), kg: item.lightKg, swaps: [],
      why: "Testa o movimento com calma e termina com força de sobra.",
    }));
    if (!items.length) return [];
    return [{ ...one, id: randomUUID(), items, minutes: minutesOf(items), why: "Treino leve e opcional pra conhecer os exercícios e testar as cargas." }];
  });
  return { number: 0, start, focus: "Adaptação e medidas", workouts };
}

const spoken = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "").replace(/-/g, " ");

/**
 * Finds the exercises that come up while the AI thinks and writes, which is most of the wait. Nothing else of
 * it goes anywhere.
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

/** Has the AI put a whole month together, one week at a time, each one built on the ones before. What is ready stays in [draft] even if the rest fails. */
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
  const idea: Tool = {
    name: "definir_mes",
    description: "Guarda a ideia do mês, que fica no topo da tela dela. Uma vez só, na mesma resposta e antes de salvar_semana. Obrigatória na semana 1 de um mês novo.",
    parameters: shape({
      titulo: text("O nome do mês em até 4 palavras, como \"Base de força\". Sem número de mês e sem inglês"),
      porque: text("A divisão escolhida, por que ela serve pra esta pessoa e o que muda de uma semana pra outra, falando com ela. Até três frases."),
    }),
  };
  const save = weekTool(room, false);
  const tellMonth = () => onStep({ step: "month", text: draft.head!.titulo });
  const tellWeek = (week: Week) =>
    onStep({ step: "week", week: week.number, text: week.focus, exercises: [...new Set(week.workouts.flatMap((one) => one.items.map((item) => item.id)))] });
  const until = abort(signal);
  onStep({ step: "thinking" });
  if (draft.head) tellMonth();
  weeks.forEach(tellWeek);
  for (const [index, monday] of mondays.entries()) {
    const number = index + 1;
    const ready = () => draft.head !== undefined && weeks[index] !== undefined;
    if (ready()) continue;
    // Not every model shows what it thinks, but they all write the exercises down one by one.
    const look = considering(room.allowed, onStep);
    const ok = said.size ? `\n\nJÁ DEU OK\n${[...said].map(([name, input]) => `${name}: ${JSON.stringify(input)}`).join("\n")}` : "";
    await work(
      ai,
      [
        { role: "system", content: RULES },
        { role: "user", content: `${room.brief()}\n\n# TAREFA\nO mês ${(facts.months[0]?.number ?? 0) + 1} é montado uma semana de cada vez.\n${plan.join("\n")}${ok}\n\nAGORA: semana ${number}.\n${WEEK_TASKS[index]}` },
      ],
      draft.head ? [save] : [idea, save],
      (name, input) => {
        if (name === "definir_mes") {
          const read = MonthInput.safeParse(input);
          if (!read.success) return "ERRO: manda titulo e porque.";
          if (!draft.head) {
            draft.head = read.data;
            said.set(name, input);
            tellMonth();
          }
          return "OK";
        }
        if (name !== "salvar_semana" || Number((input as { semana?: number } | null)?.semana) !== number) return `ERRO: agora é só a semana ${number}.`;
        const week = room.read(input, number, monday);
        if (Array.isArray(week)) return `ERRO:\n- ${week.join("\n- ")}`;
        weeks[index] = week;
        said.set(`semana ${number}`, input);
        tellWeek(week);
        return "OK";
      },
      ready,
      () => `Falta ${[...(draft.head ? [] : ["definir_mes"]), ...(weeks[index] ? [] : [`a semana ${number}`])].join(" e ")}. Não repete o que já deu OK.`,
      { signal: until, effort: "medium", rounds: 5, onThought: look, onInput: look },
    );
  }
  const number = (facts.months[0]?.number ?? 0) + 1;
  return {
    id: randomUUID(), number, start, title: draft.head!.titulo, why: draft.head!.porque, weeks,
    adaptation: number === 1 && facts.today < start ? adaptation(weeks[0]!, facts.today) : undefined,
  };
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
      dia: DAYS[workout.day], titulo: workout.title, minutos: minutesOf(workout.items),
      exercicios: workout.items.map((item) => ({
        id: item.id, series: item.sets, repeticoes: item.reps, carga_kg: item.kg, carga_leve_kg: item.lightKg, descanso_s: item.rest, essencial: item.essential,
        trocas: item.swaps.map((swap) => ({ id: swap.id, carga_kg: swap.kg })),
      })),
    })),
  });
  const what = done.map((log) => `${DAYS[weekday(log.day)]}, "${log.title}": ${{ Done: "feito", Partial: "feito pela metade", Stopped: "parou no meio" }[log.end]}, ` +
    `${log.minutes} minutos${log.pains.length ? `, doeu: ${log.pains.map((pain) => pain.place).join(", ")}` : ""}${log.changes.length ? `. Mudou na hora: ${log.changes.join("; ")}` : ""}`);
  const missed = last.workouts.filter((workout) => !done.some((log) => log.workout === workout.id)).map((workout) => `${DAYS[workout.day]}, "${workout.title}"`);
  // What hurt this week is already out of the catalogue. Left to notice by itself, the AI puts it back and has to start over.
  const gone = [...new Set(next.workouts.flatMap((workout) => workout.items.map((item) => item.id)))].flatMap((id) => {
    const one = exercise(id);
    const why = one ? room.refusal(one) : "não existe mais";
    return why ? [`${id} (${why})`] : [];
  });
  await work(
    ai,
    [
      { role: "system", content: RULES },
      {
        role: "user",
        content: `${room.brief()}\n\nMÊS ATUAL: "${month.title}". ${month.why}\n\nSEMANA QUE PASSOU (${last.start})\nO que era: ${show(last)}\nFeito: ${what.join(" | ") || "nada"}\nFaltou: ${missed.join(" | ") || "nada"}\n\n` +
          `PRÓXIMA SEMANA (${next.start}, a ${next.number} de ${WEEKS}), como estava planejada: ${show(next)}\n${gone.length ? `SAIU DO CATÁLOGO, e você troca em todos os dias: ${gone.join("; ")}\n` : ""}\n` +
          "# TAREFA\nAjusta a próxima semana pelo que aconteceu e chama salvar_semana, uma vez, com a semana inteira. Não existe definir_mes aqui.\n" +
          "0. Antes de mexer, resume pra você: o que ela fez, o que faltou, o que doeu, o que ela mudou na hora. Mudou na hora duas vezes a mesma coisa? O plano é que estava errado, então a mudança dela vira o plano. \"Incluí\" é um exercício a mais, que ela pediu na hora e não estava no plano: conta no volume da semana, e uma vez só não obriga a repetir. Se ela incluiu em dois treinos, ele entra no plano, no lugar de uma parte do cardio se faltar tempo.\n" +
          "1. Vai exercício por exercício, em todos os treinos: acha a última vez dele, série por série, vê a linha certa da DECISÃO e escreve a carga nova. O plano que já existia é só um palpite: o que ela fez de verdade vale mais.\n" +
          "2. Doeu: segue VOLTA DE DOR em todos os dias da semana, sem perder o músculo do dia.\n" +
          "3. Entrou exercício novo no lugar de outro: a carga sai da tabela TROCA, e nunca é a mesma do que saiu.\n" +
          "4. O resto fica como estava, menos o abdômen: falta treino com ele pela linha ABDÔMEN? Põe agora, no lugar de uma parte do cardio. Se ela faltou, não cobra e não empilha o que ficou pra trás. Exercício que ela não fez fica com a mesma carga, e não sobe.\n" +
          "   Não treinou nada na semana: repete a carga da semana passada, com uma série a menos nos grandes.\n" +
          "5. Relê como está no passo 6 do PASSO A PASSO.\n" +
          "6. Conta o tempo. Treino que está curto, mesmo sem mudança, você completa como está em TEMPO.\n" +
          "7. \"recado\": até 3 frases curtas, falando com ela. O que você viu na semana, a mudança mais importante com o número, e só. Fala do que está na semana que você mandou, e de mais nada. " +
          "Exemplo: \"Você fez três treinos e o supino sobrou, então ele sobe pra 34 quilos. O ombro reclamou na quinta, então troquei o desenvolvimento por elevação lateral leve. O treino que faltou fica pra trás, segue daqui.\"",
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
    () => "Falta chamar salvar_semana, com a semana inteira. Não escreve nada fora da ferramenta.",
    { signal: abort(signal), effort: "medium", rounds: 6 },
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
          "# TAREFA\nConta pra pessoa como foi o mês e chama fechar_mes com \"texto\". Até 4 frases curtas, só com número que está acima:\n" +
          "1. Quantos treinos ela fez. 2. O que mais evoluiu, com o número. 3. O que ficou pra trás. 4. O que o próximo mês faz sobre isso.\n" +
          "Força que subiu é a carga que ela aguenta, estimada. Não cobra o que ela faltou.\n" +
          "Músculo com força negativa ou sem número: fala das séries, e não da força. Poucos treinos no mês: conta o que ela fez, e o próximo mês cabe melhor na semana dela. Nada subiu: diz com calma, e o que muda.\n" +
          "Não escreve porcentagem de músculo que não está na lista, nem promete resultado.\n" +
          "Exemplo: \"Você fez 13 de 16 treinos. O peito foi o que mais subiu: você tá 9% mais forte nele. As costas ficaram quase paradas. No próximo mês elas vêm primeiro no treino, com mais séries.\"",
      },
    ],
    [{ name: "fechar_mes", description: "Guarda o fechamento do mês, que ela lê na tela. Obrigatória, uma vez só.", parameters: shape({ texto: text("Até 4 frases curtas, falando com ela, só com número que está na mensagem") }) }],
    (_, input) => {
      const read = ReviewInput.safeParse(input);
      if (!read.success || !read.data.texto) return "ERRO: manda o texto.";
      said = read.data.texto;
      return "OK";
    },
    () => said !== undefined,
    () => "Falta chamar fechar_mes.",
    { signal: abort(signal), effort: "medium", rounds: 2 },
  );
  return said!;
}

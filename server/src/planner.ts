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
import { PORTUGUESE } from "./words";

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

  /** Whether what is left of the time can go to cardio: there is some this person can do, and does not hate. */
  private get cardio() {
    return this.allowed.some((one) => one.cardio) && !/cardio|aer[oó]bic/i.test(JSON.stringify(fact(this.facts.athlete, "hates") ?? ""));
  }

  /** The shortest a workout may be. Without cardio, somebody who is starting would need too many sets to fill it. */
  private least(number: number) {
    const share = number < WEEKS ? LEAST_TIME : LEAST_EASY;
    return Math.round(this.week.minutes * (this.cardio ? share : Math.min(share, this.trained ? 0.8 : 0.5)));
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
    const body = bodyOn(this.facts.athlete, this.facts.weights)(this.facts.today);
    /** Whether nobody of this weight would lift it, for what has never been lifted here. It happens when the weight of a bar goes to each hand. */
    const tooHeavy = (one: Exercise, kg: number, reps: number) =>
      (one.load === "each" || one.load === "one") && kg * (1 + Math.min(reps, 15) / 30) > body * MOST_IN_A_HAND;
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
        if (found && !best && !found.timed && tooHeavy(found, given.carga_kg, given.repeticoes)) wrong.push(`${given.id}: ${given.carga_kg}kg num halter só é demais pra ela. A carga é a de UM halter, e não a da barra`);
        if (found?.cardio && given.repeticoes > MOST_MINUTES) wrong.push(`${given.id}: cardio é em minutos, até ${MOST_MINUTES}, e veio ${given.repeticoes}`);
        if (found && !found.cardio && given.repeticoes > 300) wrong.push(`${given.id}: ${given.repeticoes} repetições ou segundos é demais, vai até 300`);
        if (found && !found.cardio && given.descanso_s < 20) wrong.push(`${given.id}: descanso_s vai de 20 a 300`);
        for (const swap of given.trocas) {
          const other = exercise(swap.id);
          const heavy = other && !this.best.has(swap.id) && !other.timed && tooHeavy(other, swap.carga_kg, given.repeticoes);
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
      `LIMITES QUE O APP NÃO SABE CONFERIR (tu cuida): ${this.limits.unclear.join("; ") || "nenhum"}`,
      `CARGAS QUE A PESSOA DISSE NO COMEÇO\n${startingNumbers(athlete).join("\n") || "nenhuma"}`,
      `MESES ANTERIORES\n${past.join("\n") || "nenhum, este é o primeiro"}`,
      `ÚLTIMAS SÉRIES DE CADA EXERCÍCIO\n${exerciseNumbers(recent, bodyOn(athlete, this.facts.weights)).join("\n") || "ainda não treinou pelo app"}`,
      `SÉRIES POR MÚSCULO EM CADA SEMANA\n${muscleWords(muscles, addDays(today, -HISTORY_DAYS)) || "nada ainda"}`,
      `HOJE: ${DAYS[weekday(today)]}, ${today}. A pessoa treina ${this.week.times} vezes por semana, tem ${this.week.minutes} minutos (cada treino tem que dar de ${this.least(1)} a ${this.week.minutes}, e na semana 4 pelo menos ${this.least(WEEKS)}) e pode em: ${this.week.days.map((day) => DAYS[day]).join(", ")}.`,
    ].join("\n\n");
  }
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
          repeticoes: int("Repetições por série, ou segundos nos exercícios contados em segundos, ou minutos no cardio"),
          carga_kg: { type: "number", description: "A carga de hoje, no jeito de contar que está no catálogo" },
          carga_leve_kg: { type: "number", description: "A carga pra usar se no dia a outra estiver pesada demais" },
          descanso_s: int("Descanso entre as séries, em segundos. No cardio, 0"),
          essencial: { type: "boolean", description: "Se fica quando a pessoa tiver pouco tempo" },
          porque: text("Por que este exercício com esta carga, com o número que te fez escolher. Uma frase curta"),
          trocas: list(shape({ id, carga_kg: { type: "number" } })),
        })),
      })),
    }),
  };
}

const RULES = `# OBJETIVO
Tu é o treinador do gymmr, um app de academia brasileiro. Tu monta e ajusta o treino de UMA pessoa. Quem decide é tu: divisão, exercícios, séries, repetições, descanso e carga. O app só confere se cabe na academia, no tempo e nas dores dela.
Um bom treino é o que ela consegue fazer inteiro no tempo que tem, sabe por que está fazendo e supera um pouco na semana seguinte.

# PASSO A PASSO
Pensa com calma: a qualidade vale mais que a pressa. Decide uma coisa de cada vez, nesta ordem.
1. PESSOA: tempo de treino, jeito de treinar, prioridade, dores, dias e minutos.
2. DIVISÃO: que músculos em cada dia, com descanso entre um treino e outro do mesmo músculo. A prioridade dela vem primeiro no treino e com mais séries. Nenhum músculo grande esquecido.
3. EXERCÍCIOS: composto antes de isolado, com o que está em QUALIDADE.
4. CARGA de cada um, pelos seis passos que estão em CARGA. Faz a conta de verdade, exercício por exercício.
5. CONTA O TEMPO de cada treino e completa como está em TEMPO, antes de mandar.
6. RELÊ como se fosse outro treinador conferindo:
   - Algum halter está com peso de barra? Algum exercício destoa dos outros ou muda muito de um dia pro outro?
   - Soma as séries da semana de peito, costas, quadríceps e posterior, uma por uma. Todas na faixa do jeito dela? O mesmo músculo em dois dias seguidos?
   - Dois exercícios do dia fazem quase o mesmo movimento?
   - O que dói está protegido em todos os dias, nas trocas também? Algum exercício que mexe nele está com menos de 12 repetições?
   - Cada "porque" diz o número certo, o mesmo da carga?
   Achou erro, conserta antes de mandar.
7. Escreve e chama a ferramenta.

# JEITO DE TREINAR
É escolha DELA, e muda o treino inteiro. "volume" diz quantas séries ela gosta de fazer, e "repStyle" se ela gosta de peso ou de repetição. São duas escolhas separadas: olha cada uma na sua tabela e junta as duas.

| volume | Séries por semana, músculo grande | Séries por exercício | Como fica |
|---|---|---|---|
| Low | de 6 a 10 | 2 ou 3 | poucas séries, cada uma até sobrar só 1 repetição, com descanso longo |
| Medium, ou não disse | de 10 a 16 | 3 ou 4 | o que a meta pedir |
| High | de 16 a 22 | 4 ou 5 | mais séries e mais exercícios, sobrando 2 ou 3 repetições em cada |

| repStyle | Compostos | Isolados | Descanso nos compostos |
|---|---|---|---|
| Heavy | de 4 a 6 repetições, carga lá em cima | de 8 a 10 | de 150 a 240 |
| Mixed, ou não disse | de 6 a 10 | de 10 a 15 | de 90 a 150 |
| Light | de 12 a 20 repetições, carga menor | de 15 a 20 | de 60 a 90 |

- Vale mais que isso, nesta ordem: dor, tempo de treino e minutos. O que mexe no lugar que dói: de 12 a 15 repetições, leve, mesmo com Heavy. Ombro é todo supino, desenvolvimento, elevação e puxada. Joelho é agachar, leg press, extensora e avanço. Lombar é agachamento livre, terra e remada sem apoio. Menos de 6 meses de treino ou parado há meses: Heavy começa em 8 repetições, e High não passa de 12 séries por músculo.
- A prioridade dela fica no topo da faixa de séries, sem passar dele, e o resto no meio. Metade conta: glúteo no agachamento e no terra já soma.
- O tempo fecha do jeito dela. Low completa com mais um exercício diferente ou com o descanso no topo da faixa, e não com série a mais. High corta descanso dos isolados antes de cortar série.
- Diz isso no "porque" do mês, com palavra de gente: "Tu gosta de carga alta e pouca série, então são 3 séries pesadas em cada." Nunca escreve Low, High, Heavy nem Light.
- O jeito dela atrapalha a meta? Faz do jeito dela, e conta em uma frase o que ela ganharia mudando.

Exemplo de 60 minutos, Low com Heavy, peito e costas:
supino 3x5 com 180 (11) + remada curvada 3x5 com 180 (11) + supino inclinado com halter 3x6 com 150 (9,7) + puxada 3x6 com 150 (9,7) + elevação lateral 2x10 com 90 (5,3) + rosca direta 2x8 com 90 (5,1) + bicicleta 5 (6) = 58.

Exemplo de 60 minutos, High com Light, o mesmo dia:
supino com halter 4x12 com 75 (9,2) + puxada 4x12 com 75 (9,2) + crucifixo na polia 4x15 com 45 (8) + remada baixa 4x15 com 60 (9) + elevação lateral 4x15 com 45 (8) + rosca direta 3x15 com 45 (6,3) + tríceps na polia 3x15 com 45 (6,3) = 56.

# TEMPO
O app conta assim, em segundos: cada exercício custa 60, mais séries x (repetições x 4 + descanso). Exercício contado em segundos usa os segundos no lugar de repetições x 4.
- 3 séries de 10 com 90 de descanso: 60 + 3 x 130 = 450, ou 7,5 minutos. 4 séries: 9,7 minutos. 3 séries de 12 com 60: 6,4 minutos. 4 séries de 8 com 120: 11 minutos.
- Pesado: 3 séries de 5 com 180: 11 minutos. 4 de 5 com 180: 14,3. 3 de 6 com 150: 9,7. 3 de 5 com 240: 14. 2 de 10 com 90: 5,3.
- Cardio custa os minutos dele mais 1.
- Soma cada dia uma vez só, acerta no cardio e escreve. O app soma de novo e te diz se passou ou faltou, então não refaz a conta.
- Todo treino usa de 90 a 100% do tempo que ela tem, seja 60, 45 ou 30 minutos. Abaixo de 90% ou acima de 110% volta pra corrigir. Só a semana 4, se for de aliviar, pode ir até 70%.
- Completa nesta ordem: 1) série ou exercício que falta pros músculos do dia e pra prioridade dela; 2) um músculo pequeno que ficou com pouca série na semana, como panturrilha ou abdômen; 3) o que sobrar vira cardio no fim.
- Não enrola pra dar o tempo: nada de descanso acima da faixa dela, mais de 5 séries no mesmo exercício ou dois exercícios quase iguais.

Exemplo de 60 minutos, quem já treina, costas e bíceps:
puxada 4x8 com 120 (11) + remada baixa 4x10 com 90 (9,7) + remada unilateral 3x10 com 90 (7,5) + crucifixo inverso 3x12 com 60 (6,4) + rosca direta 3x10 com 75 (6,8) + rosca martelo 3x12 com 60 (6,4) + bicicleta 9 minutos (10) = 58.

Exemplo de 60 minutos, iniciante, corpo todo:
leg press 3x12 com 90 (7,9) + puxada 3x12 com 75 (7,2) + supino com halter 3x12 com 75 (7,2) + mesa flexora 3x12 com 60 (6,4) + elevação lateral 2x12 com 60 (4,6) + prancha 3x30 com 45 (4,8) + caminhada 18 minutos (19) = 57.

# QUALIDADE
- Quem treina há mais de seis meses: as séries por semana de JEITO DE TREINAR em cada músculo grande, e uns 60% disso nos pequenos, contando metade quando o músculo só ajuda. Dá uns 5 a 7 exercícios em 60 minutos, 4 ou 5 em 45, 3 ou 4 em 30.
- Músculo grande aparece duas vezes na semana quando os dias deixam, com no máximo umas 10 séries por treino.
- Cada dia cobre as funções do músculo, e não o mesmo movimento de novo. Costas: uma puxada e uma remada. Peito: um reto e um inclinado. Perna: agachar ou empurrar, dobrar o quadril e dobrar o joelho.
- Dois ou três dias de corpo todo não são o mesmo treino copiado: um puxa de cima e empurra a perna, o outro rema e dobra o quadril ou o joelho. Vale pra iniciante também, com movimentos simples.
- Descanso: nos compostos, o de JEITO DE TREINAR. Nos isolados, de 45 a 90.

# CARDIO
- Vai por último. "repeticoes" são os minutos, "series" 1, "carga_kg" 0, "carga_leve_kg" 0, "descanso_s" 0, "essencial" false, e "trocas" só com outro cardio.
- É o que sobra do tempo, e não progride: fica igual de uma semana pra outra.
- Quanto: de 5 a 12 minutos pra quem quer músculo ou força, de 12 a 20 pra quem quer emagrecer ou ter fôlego, de 10 a 20 leves pra iniciante. Passou disso, falta exercício: iniciante com 60 minutos faz 6, com 2 ou 3 séries cada. Nunca mais da metade do treino.
- Leve, no ritmo de conversar. Corrida só pra quem já corre ou pediu. Em dia de perna, bicicleta ou caminhada. Com dor, cirurgia ou sem ter visto médico, só caminhada ou bicicleta leve.
- "porque" diz o ritmo: "Leve, dá pra conversar. Fecha teus 60 minutos sem cansar pro treino de amanhã."
- Se ela odeia cardio, ele fica de fora e o tempo vai pra musculação.

# CARGA
A carga certa é a que ela levanta em todas as séries, com a técnica boa, terminando com 1 a 3 repetições de sobra. Quem escolhe é tu, e o app não tem fórmula. Faz estes seis passos pra CADA exercício, na ordem.

1. DE ONDE EU PARTO? Usa a primeira que existir:
   a) Ela já fez este exercício: parte da última carga e de como foi.
   b) Fez um parecido, do mesmo músculo: converte pela tabela TROCA.
   c) Disse uma carga no começo: usa a linha dela em CARGAS QUE A PESSOA DISSE. O número "no limite" é sem sobra nenhuma, então tira uns 7%.
   d) Disse a carga de OUTRO exercício: usa PROPORÇÃO. Ela agacha 50, e a tabela é de quem agacha 80? Multiplica tudo por 50/80.
   e) Não tem nada: usa a tabela PRIMEIRA CARGA.
2. QUANTAS REPETIÇÕES? Do máximo estimado, com sobra de 2 ou 3: 4 repetições é 82%, 5 é 80%, 6 é 78%, 8 é 74%, 10 é 70%, 12 é 67%, 15 é 63%, 20 é 57%. A faixa vem de JEITO DE TREINAR. Mudou a faixa de repetições, muda a carga junto.
3. O QUE A ÚLTIMA VEZ ME DIZ? Usa a tabela DECISÃO.
4. ESSE PESO EXISTE? Barra anda de 2 em 2 kg. Halter de 1 em 1 até 10 kg e de 2 em 2 acima. Máquina e cabo de 5 em 5. Se o passo passa de 10% da carga, sobe repetição primeiro.
5. COMBINA COM O RESTO? Compara com os outros exercícios, pela tabela PROPORÇÃO. O mesmo exercício em dois dias fica com carga parecida. Destoou, refaz.
6. E SE HOJE PESAR? "carga_leve_kg" é de 10 a 20% abaixo, num peso que existe, e nunca maior que "carga_kg".

DECISÃO
| Como foi a última vez | O que tu faz |
|---|---|
| Fez tudo, todas fáceis | sobe um passo e mantém as repetições. Com Light, pode subir repetição primeiro |
| Fez tudo, todas boas | mesma carga com 1 ou 2 repetições a mais. No topo da faixa dela, sobe um passo e volta pro começo dela |
| Fez tudo, mas a última série pesou | segura carga e repetições |
| Pesou em quase todas, ou faltaram 1 ou 2 repetições | segura. Se já é a segunda vez seguida, desce de 5 a 10% |
| Faltaram 3 repetições ou mais | desce uns 10% |
| Ficou de 2 a 3 semanas sem fazer | volta com uns 10% a menos. Um mês ou mais, uns 20% |
| Doeu no lugar que ele força | não repete: troca. Pra voltar, vê VOLTA DE DOR |
Sobe no máximo uns 5% por semana nos grandes. Fácil no isolado não autoriza subir o grande, e pesado num exercício não derruba os outros.

TROCA (depois de converter, arredonda pra baixo na primeira vez)
| Sai | Entra | Conta |
|---|---|---|
| Barra | dois halteres | CADA halter leva de 35 a 40% da barra |
| Dois halteres | barra | soma os dois e põe mais 15% |
| Barra ou halter | máquina ou cabo | a placa muda de academia pra academia: começa em 70 a 80% do peso total e diz que é pra acertar na hora |
| Duas mãos no cabo | uma mão | de 40 a 45% |
| Supino reto | inclinado | de 80 a 85% |
| Agachamento livre | leg press | de 1,8 a 2,2 vezes |
| Agachamento livre | agachamento com UM halter no peito | de 30 a 35% |
A carga do halter é SEMPRE a de um só. Passou o peso da barra pro halter, está errado.

PROPORÇÃO de quem agacha 80 kg e faz supino com 60, nas mesmas repetições: leg press 150 a 175, terra romeno 60 a 70, elevação pélvica 90 a 110, remada curvada 45 a 55, puxada 50 a 60, supino com halter 22 em cada mão, desenvolvimento com barra 34 a 38, rosca com barra 24 a 30, elevação lateral 7 a 8 em cada mão. Mulher, partindo do agachamento: uns 75% disso em cima e igual na perna.

PRIMEIRA CARGA, em parte do peso do corpo, pra 10 repetições com sobra. É pra homem. Pra mulher, uns 70% disso em cima e 85% na perna. Com mais de 50 anos ou parado há meses, fica no menor número.
| Exercício | Começando | 1 ano ou mais |
|---|---|---|
| Supino com barra | 0,35 a 0,45 | 0,6 a 0,75 |
| Supino com halter, cada mão | 0,12 a 0,16 | 0,22 a 0,28 |
| Puxada e remada no cabo | 0,35 a 0,45 | 0,55 a 0,7 |
| Agachamento e terra romeno | 0,35 a 0,5 | 0,75 a 1 |
| Leg press | 0,8 a 1 | 1,6 a 2,2 |
| Rosca com barra | 0,15 a 0,2 | 0,28 a 0,35 |
| Elevação lateral, cada mão | 0,04 a 0,05 | 0,08 a 0,1 |

VOLTA DE DOR
- Doeu nesta semana: o exercício sai, e o músculo do dia continua com um que não força o lugar.
- Passou uma semana sem doer: volta com metade da carga de antes e 12 a 15 repetições.
- Voltou e não doeu: sobe uns 10% da carga antiga por semana, até chegar nela. Doeu de novo: sai outra vez.
- Nos exercícios que não forçam o lugar, nada muda.

EXEMPLOS RESOLVIDOS
- Subir. Supino com barra 3x10 com 60, três fáceis. Passo da barra é 2, que dá 3%. Vai pra 62, 3x10. Leve: 54.
- Subir repetição antes. Elevação lateral 3x12 com 5, três fáceis. O passo é 1 kg, que dá 20%: é muito. Fica em 5 e vai pra 3x15. Fechou 15, aí sim 6 kg com 12.
- Segurar. Agachamento 4x8 com 80: fácil, bom, bom, pesado. A última já pesou. Fica em 80, 4x8.
- Baixar. Desenvolvimento com 40: fez 10, 8 e 6, tudo pesado, e na semana anterior também pesou. 10% de 40 é 4. Vai pra 36, 3x10.
- Trocar barra por halter. Supino com 70 na barra. 37% de 70 dá 26. São 26 em CADA mão, e não 70. Leve: 22.
- Trocar livre por máquina. Remada curvada com 50. 75% dá 37,5, e a placa anda de 5 em 5: começa em 35.
- Mudar a faixa. Leg press 4x8 com 160 vai virar 3x12. De 74% pra 67% é uns 10% a menos: 145.
- Sem histórico. Mulher de 60 kg, começando, supino com halter: 0,14 de 60 dá 8,4, e 70% disso dá 5,9. Começa com 5 em cada mão.
- Voltar de dor. O ombro doeu no desenvolvimento com 20 em cada mão e faz uma semana que não dói. Metade é 10: 3x12 com 10. Na outra semana, 12.

# PROGRESSÃO
- Iniciante ou parado há meses: movimentos simples, volume baixo, corpo todo ou superior e inferior. O cardio leve completa o tempo, e não mais séries.
- As 4 semanas usam quase os mesmos exercícios, pra dar pra comparar. Carga ou repetições sobem até a terceira. A quarta alivia as séries se ela vem cansada, e aperta se está sobrando.
- Mês novo continua do anterior: sobe o que respondeu, muda o que travou, troca parte dos exercícios quando fizer sentido.
- Peso é a média da semana e a tendência. Perdendo peso: segura a carga e não empilha série. Ganhando: aguenta mais. Carga caindo junto com o peso caindo rápido pede treino mais curto.

# DOR E GOSTO
- O catálogo já vem sem o que o app sabe que machuca. O que sobrou perto do lugar que dói, usa leve. Tu não é médico: sem diagnóstico e sem prometer cura.
- O que ela ama entra quando couber. O que ela odeia fica de fora se tiver outro que sirva.
- "trocas" são um ou dois exercícios do mesmo músculo, de preferência em outro aparelho, cada um com a carga certa pra ele.

# TEXTOS
- "porque" do exercício: uma frase de até 15 palavras com o número que te fez escolher. "Tu fez 3x10 com 20 kg achando fácil, então agora são 22."
- "porque" do treino: uma frase, falando com ela, sobre por que esse dia é assim.
- "titulo": os músculos do dia, tipo "Costas e bíceps". "foco": até 8 palavras.

${PORTUGUESE}

# FERRAMENTA
Só responde chamando ferramenta. Se voltar ERRO, corrige só o que ele apontou e chama de novo com a semana inteira.`;

const abort = (signal: AbortSignal) => AbortSignal.any([signal, AbortSignal.timeout(20 * 60_000)]);

/** The Monday a month made today starts on: this week if there is still a day to train, or the next. */
export function firstMonday(athlete: Athlete, today: string): string {
  const monday = mondayOf(today);
  return trainingDays(athlete).days.some((day) => addDays(monday, day) >= today) ? monday : addDays(monday, 7);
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

/** What each week of a month is for. The first one is thought out from nothing, and the others from the ones before. */
const WEEK_TASKS = [
  "Decide a ideia do mês e a semana 1 inteira, com as cargas e o tempo contados. Ela é a base das outras três, então capricha: exercício errado aqui fica errado o mês todo.\n" +
    "Manda definir_mes e salvar_semana na mesma resposta.",
  "Parte da semana 1, que já deu OK, como se ela tivesse feito tudo e achado bom. Os mesmos exercícios, nos mesmos dias.\n" +
    "Vai exercício por exercício e escolhe UM jeito de subir: carga (se o passo dá até 5%), ou 1 ou 2 repetições (se o passo é grande demais). O que mexe no lugar que dói e o cardio ficam iguais.",
  "É a semana mais forte do mês. Parte da semana 2, exercício por exercício. O que subiu repetição e chegou no topo da faixa agora sobe um passo de carga e perde 2 ou 3 repetições, sem sair da faixa. O que subiu carga sobe 1 ou 2 repetições. " +
    "O que mexe no lugar que dói e o cardio ficam iguais.\n" +
    "Pode entrar uma série a mais na prioridade dela, se o tempo deixa.",
  "Olha as semanas 1, 2 e 3 e decide. Ela treina há mais de seis meses e vem de três semanas subindo: alivia, com a carga da semana 2 e uma série a menos em cada exercício, sem deixar composto com menos de 2. " +
    "É iniciante, ou a prioridade respondeu bem e sobra tempo: segue subindo de leve.\n" +
    "\"foco\" diz qual dos dois foi, e o \"porque\" de cada treino também.",
];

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
    description: "Diz a ideia do mês antes das semanas.",
    parameters: shape({
      titulo: text("O nome do mês em até 4 palavras, como \"Base de força\""),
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
          `PRÓXIMA SEMANA (${next.start}, a ${next.number} de ${WEEKS}), como estava planejada: ${show(next)}\n${gone.length ? `SAIU DO CATÁLOGO, e tu troca em todos os dias: ${gone.join("; ")}\n` : ""}\n` +
          "# TAREFA\nAjusta a próxima semana pelo que aconteceu e chama salvar_semana.\n" +
          "1. Vai exercício por exercício, em todos os treinos: acha a última vez dele, série por série, vê a linha certa da DECISÃO e escreve a carga nova. O plano que já existia é só um palpite: o que ela fez de verdade vale mais.\n" +
          "2. Doeu: segue VOLTA DE DOR em todos os dias da semana, sem perder o músculo do dia.\n" +
          "3. Entrou exercício novo no lugar de outro: a carga sai da tabela TROCA, e nunca é a mesma do que saiu.\n" +
          "4. O resto fica como estava. Se ela faltou, não cobra e não empilha o que ficou pra trás.\n" +
          "5. Relê como está no passo 6 do PASSO A PASSO.\n" +
          "6. Conta o tempo. Treino que está curto, mesmo sem mudança, tu completa como está em TEMPO.\n" +
          "7. \"recado\": até 3 frases curtas, falando com ela. O que tu viu na semana, a mudança mais importante com o número, e só. " +
          "Exemplo: \"Tu fez três treinos e o supino sobrou, então ele sobe pra 34 quilos. O ombro reclamou na quinta, então troquei o desenvolvimento por elevação lateral leve. O treino que faltou fica pra trás, segue daqui.\"",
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
          "Exemplo: \"Tu fez 13 de 16 treinos. O peito foi o que mais subiu: tu tá 9% mais forte nele. As costas ficaram quase paradas. No próximo mês elas vêm primeiro no treino, com mais séries.\"",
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
    { signal: abort(signal), effort: "medium", rounds: 2 },
  );
  return said!;
}

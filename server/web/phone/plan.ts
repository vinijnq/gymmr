import catalog from "../../catalog/exercises.json";
import type { SceneName } from "../landscape";

/**
 * Made-up training for the phones of the site. It is the sample the app's own tests and pictures use
 * (app/src/test/java/com/gymmr/app/training/Sample.kt), and the exercises are the ones of server/catalog.
 */
export type Load = "total" | "each" | "one" | "stack";
type Exercise = { id: string; name: string; picture: string; load: Load; main: string[]; stress: Record<string, number>; needs: string[]; cue: string };

const pictures = {
  squat: "barbell", "db-goblet-squat": "dumbbells", "leg-press": "leg_press", "leg-curl": "leg_curl", "dumbbell-calf-raise": "dumbbells",
  "bench-press": "bench", "db-bench-press": "dumbbells", "incline-db-press": "dumbbells", "cable-fly": "crossover", "tricep-pushdown": "crossover",
  "lat-pulldown": "lat_pulldown", "barbell-row": "barbell", "barbell-curl": "barbell",
  "incline-bench-press": "bench", "cable-chest-press": "crossover", "dumbbell-floor-press": "dumbbells", "db-fly": "dumbbells",
  "skull-crusher": "barbell", "overhead-tricep-extension": "dumbbells", "leg-extension": "leg_extension", "db-lunge": "dumbbells",
  "bulgarian-split-squat": "bench", "romanian-deadlift": "barbell", "dumbbell-romanian-deadlift": "dumbbells", "cable-pull-through": "crossover",
  "barbell-calf-raise": "rack", "straight-arm-pulldown": "crossover", "bent-over-db-row": "dumbbells", "cable-bent-over-row": "crossover",
  "bicep-curl": "dumbbells", "cable-curl": "crossover",
};
/** The ones of the catalog that the phones show, with a picture of what each is done on. */
export const exercises: Record<string, Exercise> = Object.fromEntries(
  Object.entries(pictures).map(([id, picture]) => [id, { ...(catalog as unknown as Exercise[]).find((one) => one.id === id)!, picture }]),
);

export type Item = { id: string; sets: number; reps: number; kg: number; light: number; rest: number; why: string; essential?: false; swap?: { id: string; kg: number }; before?: number };
export type Workout = { day: number; title: string; why: string; minutes: number; scene: SceneName; items: Item[] };
export type Week = { number: number; focus: string; note?: string; workouts: Workout[] };

/** What the last time of each one was, for what went up. The ones that stand in for another bring theirs along. */
export const lastOf = (item: { id: string; before?: number }) => item.before ?? best[item.id];
const best: Record<string, number> = { squat: 76, "leg-press": 160, "leg-curl": 40, "dumbbell-calf-raise": 22, "bench-press": 60, "incline-db-press": 22, "cable-fly": 12.5, "tricep-pushdown": 27.5 };

const push = (kg: number, why: string): Item[] => [
  { id: "bench-press", sets: 4, reps: 8, kg, light: 55, rest: 120, why, swap: { id: "db-bench-press", kg: 24 } },
  { id: "incline-db-press", sets: 3, reps: 10, kg: 22, light: 18, rest: 90, why: "Mantenha a carga até conseguir controlar todo o movimento." },
  { id: "cable-fly", sets: 3, reps: 12, kg: 12.5, light: 10, rest: 90, why: "Para terminar o treino de peito, use uma carga leve e controle a descida.", essential: false },
  { id: "tricep-pushdown", sets: 4, reps: 12, kg: 27.5, light: 22.5, rest: 90, why: "Aumente a carga quando completar as quatro séries." },
];
const legs = (kg: number, why: string): Item[] => [
  { id: "squat", sets: 4, reps: 8, kg, light: 70, rest: 150, why, swap: { id: "db-goblet-squat", kg: 28 } },
  { id: "leg-press", sets: 4, reps: 12, kg: 160, light: 140, rest: 90, why: "Mantenha a carga no leg press. O agachamento já ficou mais pesado." },
  { id: "leg-curl", sets: 3, reps: 12, kg: 40, light: 35, rest: 90, why: "Este exercício trabalha a parte de trás das coxas." },
  { id: "dumbbell-calf-raise", sets: 4, reps: 15, kg: 22, light: 18, rest: 90, why: "Faça uma pausa de um segundo na parte de baixo.", essential: false },
];
const pull = (kg: number): Item[] => [
  { id: "lat-pulldown", sets: 4, reps: 10, kg, light: 47.5, rest: 90, why: "Aumente a carga quando sentir que conseguiria fazer mais uma repetição." },
  { id: "barbell-row", sets: 4, reps: 10, kg: 50, light: 44, rest: 90, why: "Mesma carga, com o tronco mais firme." },
  { id: "barbell-curl", sets: 3, reps: 10, kg: 26, light: 22, rest: 90, why: "Priorize manter os cotovelos parados.", essential: false },
];

const loads = [
  { bench: 60, squat: 76, pulldown: 52.5, why: "Para definir a carga inicial." },
  { bench: 62, squat: 80, pulldown: 55, why: "As quatro séries de oito com 60 kg ficaram fáceis. Hora de subir a carga." },
  { bench: 64, squat: 82, pulldown: 57.5, why: "Se a segunda semana correr bem, vamos usar as maiores cargas do mês." },
  { bench: 56, squat: 70, pulldown: 50, why: "Cargas menores para recuperar a força antes do próximo mês." },
];
export const weeks: Week[] = loads.map(({ bench, squat, pulldown, why }, i) => ({
  number: i + 1,
  focus: ["Definir as cargas", "Aumentar o que ficou leve", "Semana mais intensa", "Recuperação"][i]!,
  note: i === 1 ? "Nos quatro treinos da semana passada, o agachamento ficou leve. Aumentei a carga de pernas e mantive a de ombros." : undefined,
  workouts: [
    { day: 0, title: "Peito e tríceps", why: "O treino começa por peito, o grupo prioritário.", minutes: 55, scene: "sunset", items: push(bench, why) },
    { day: 1, title: "Costas e bíceps", why: "As puxadas trabalham as costas enquanto o peito descansa.", minutes: 50, scene: "night", items: pull(pulldown) },
    { day: 2, title: "Perna completa", why: "Hoje o foco é nas pernas, com um dia de descanso amanhã.", minutes: 65, scene: "dusk", items: legs(squat, i === 1 ? "Com 76 kg, o agachamento ficou leve por duas semanas." : why) },
    { day: 4, title: "Peito e tríceps leve", why: "Segundo treino de peito da semana, com menos carga.", minutes: 50, scene: "sunset", items: push(56, "Use uma carga menor no segundo treino da semana.") },
  ],
}));
/** The site is always on the Wednesday of the second week, which has the legs. */
export const TODAY = 2;
export const WEEK = weeks[1]!;
export const legDay = WEEK.workouts[2]!;
export const chestDay = WEEK.workouts[0]!;

export const days = ["Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo"];
const each: Record<Load, string> = { total: "contando a barra", each: "em cada mão", one: "um halter", stack: "no aparelho" };
export const eachOf = (id: string) => each[exercises[id]!.load];
export const stepOf = (id: string) => ({ total: 2, each: 1, one: 1, stack: 2.5 })[exercises[id]!.load];
/** Built once, because the page is written on a server and read in a browser, and both have to agree. */
export const number = (value: number) => {
  const [whole, part] = String(Math.round(value * 100) / 100).split(".");
  return whole!.replace(/\B(?=(\d{3})+$)/g, ".") + (part ? "," + part : "");
};
export const kilos = (kg: number) => number(kg) + "\u00a0kg";
export const clock = (seconds: number) => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
export const listed = (names: string[]) => (names.length < 2 ? names.join("") : names.slice(0, -1).join(", ") + " e " + names.at(-1));

/** What does the same work with other equipment, the closest one first, and how its load compares. */
const standIns: Record<string, [id: string, share: number][]> = {
  "bench-press": [["db-bench-press", 0.39], ["cable-chest-press", 0.4], ["dumbbell-floor-press", 0.36]],
  "incline-db-press": [["incline-bench-press", 2.2], ["dumbbell-floor-press", 1], ["cable-chest-press", 1]],
  "cable-fly": [["db-fly", 0.96]],
  "tricep-pushdown": [["overhead-tricep-extension", 0.6], ["skull-crusher", 0.75]],
  squat: [["db-goblet-squat", 0.35], ["leg-press", 2], ["leg-extension", 0.6]],
  "leg-press": [["bulgarian-split-squat", 0.1], ["db-lunge", 0.1], ["leg-extension", 0.35]],
  "leg-curl": [["romanian-deadlift", 1.4], ["dumbbell-romanian-deadlift", 0.5], ["cable-pull-through", 0.8]],
  "dumbbell-calf-raise": [["barbell-calf-raise", 2.2]],
  "lat-pulldown": [["bent-over-db-row", 0.36], ["straight-arm-pulldown", 0.5], ["barbell-row", 0.9]],
  "barbell-row": [["bent-over-db-row", 0.4], ["cable-bent-over-row", 0.8], ["straight-arm-pulldown", 0.5]],
  "barbell-curl": [["bicep-curl", 0.4], ["cable-curl", 0.8]],
};
const scaled = (id: string, kg: number, share: number) => {
  const step = stepOf(id) === 1 ? 2 : stepOf(id);
  return Math.max(step, Math.round((kg * share) / step) * step);
};
const fits = (id: string, room: readonly string[]) => exercises[id]!.needs.every((need) => room.includes(need));
/** The same exercise where the room has what it takes, another one where it doesn't, or none. */
export function standIn(id: string, room: readonly string[], taken: readonly string[] = []): [id: string, share: number] | undefined {
  return [[id, 1] as [string, number], ...(standIns[id] ?? [])].find(([one]) => !taken.includes(one) && fits(one, room));
}

/** A workout with what a gym has, the way the app plans one. With too little for that, it stays as it was. */
export function fitted(workout: Workout, room: readonly string[] | null): Workout {
  if (!room || workout.items.every(({ id, swap }) => fits(id, room) && (!swap || fits(swap.id, room)))) return workout;
  // Nobody loses a place to a stand-in.
  const taken = workout.items.map(({ id }) => id).filter((id) => fits(id, room));
  const items = workout.items.flatMap((item): Item[] => {
    const swap = item.swap && fits(item.swap.id, room) ? item.swap : undefined;
    if (fits(item.id, room)) return [{ ...item, swap }];
    const [id, share] = standIn(item.id, room, taken) ?? [];
    if (!id || !share) return [];
    taken.push(id);
    const kg = scaled(id, item.kg, share);
    const light = Math.min(kg, scaled(id, item.light, share));
    const up = item.kg > (best[item.id] ?? item.kg);
    const before = up ? kg - Math.max(stepOf(id), kg > 100 ? 5 : 2) : kg;
    const why = up ? `Com ${kilos(before)} ficou fácil. Hora de subir a carga.` : "Mantenha a carga até completar todas as séries.";
    return [{ ...item, id, kg, light: light < kg ? light : Math.max(0, kg - stepOf(id)), before, why, swap: undefined }];
  });
  return items.length < 2 ? workout : { ...workout, items };
}
export function weeksIn(room: readonly string[] | null): Week[] {
  return weeks.map((week) => {
    const workouts = week.workouts.map((workout) => fitted(workout, room));
    // The note is about an exercise that may be gone.
    return { ...week, workouts, note: workouts.every((one, i) => one === week.workouts[i]) ? week.note : undefined };
  });
}

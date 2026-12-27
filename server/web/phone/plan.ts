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
};
/** The ones of the catalog that the phones show, with a picture of what each is done on. */
export const exercises: Record<string, Exercise> = Object.fromEntries(
  Object.entries(pictures).map(([id, picture]) => [id, { ...(catalog as unknown as Exercise[]).find((one) => one.id === id)!, picture }]),
);

export type Item = { id: string; sets: number; reps: number; kg: number; light: number; rest: number; why: string; essential?: false; swap?: { id: string; kg: number } };
export type Workout = { day: number; title: string; why: string; minutes: number; scene: SceneName; items: Item[] };
export type Week = { number: number; focus: string; note?: string; workouts: Workout[] };

/** What the last time of each one was, for what went up. */
export const best: Record<string, number> = { squat: 76, "leg-press": 160, "leg-curl": 40, "dumbbell-calf-raise": 22, "bench-press": 60, "incline-db-press": 22, "cable-fly": 12.5, "tricep-pushdown": 27.5 };

const push = (kg: number, why: string): Item[] => [
  { id: "bench-press", sets: 4, reps: 8, kg, light: 55, rest: 120, why, swap: { id: "db-bench-press", kg: 24 } },
  { id: "incline-db-press", sets: 3, reps: 10, kg: 22, light: 18, rest: 90, why: "Mantém até sair redondo." },
  { id: "cable-fly", sets: 3, reps: 12, kg: 12.5, light: 10, rest: 90, why: "Leve e controlado, pra fechar o peito.", essential: false },
  { id: "tricep-pushdown", sets: 4, reps: 12, kg: 27.5, light: 22.5, rest: 90, why: "Sobe quando fechar as quatro." },
];
const legs = (kg: number, why: string): Item[] => [
  { id: "squat", sets: 4, reps: 8, kg, light: 70, rest: 150, why, swap: { id: "db-goblet-squat", kg: 28 } },
  { id: "leg-press", sets: 4, reps: 12, kg: 160, light: 140, rest: 90, why: "Mantém, o agachamento já subiu." },
  { id: "leg-curl", sets: 3, reps: 12, kg: 40, light: 35, rest: 90, why: "Atrás da coxa pra equilibrar." },
  { id: "dumbbell-calf-raise", sets: 4, reps: 15, kg: 22, light: 18, rest: 90, why: "Segura embaixo um segundo.", essential: false },
];
const pull = (kg: number): Item[] => [
  { id: "lat-pulldown", sets: 4, reps: 10, kg, light: 47.5, rest: 90, why: "Só sobe quando sobrar repetição." },
  { id: "barbell-row", sets: 4, reps: 10, kg: 50, light: 44, rest: 90, why: "Mesma carga, com o tronco mais firme." },
  { id: "barbell-curl", sets: 3, reps: 10, kg: 26, light: 22, rest: 90, why: "Cotovelo parado vale mais que peso.", essential: false },
];

const loads = [
  { bench: 60, squat: 76, pulldown: 52.5, why: "Pra achar tua carga de verdade." },
  { bench: 62, squat: 80, pulldown: 55, why: "Fechou quatro de oito com 60 kg achando fácil, então sobe." },
  { bench: 64, squat: 82, pulldown: 57.5, why: "Se a semana 2 fechar, é a tua mais forte." },
  { bench: 56, squat: 70, pulldown: 50, why: "Mais leve, pra chegar inteiro no mês que vem." },
];
export const weeks: Week[] = loads.map(({ bench, squat, pulldown, why }, i) => ({
  number: i + 1,
  focus: ["Achar as cargas", "Subir onde sobrou", "Semana mais forte", "Aliviar e fechar bem"][i]!,
  note: i === 1 ? "Semana passada tu fechou os quatro treinos e o agachamento sobrou. Subi a perna e deixei o ombro igual." : undefined,
  workouts: [
    { day: 0, title: "Peito e tríceps", why: "Peito primeiro, que é tua prioridade.", minutes: 55, scene: "sunset", items: push(bench, why) },
    { day: 1, title: "Costas e bíceps", why: "Puxada depois de um dia empurrando.", minutes: 50, scene: "night", items: pull(pulldown) },
    { day: 2, title: "Perna completa", why: "Dia de perna longe do outro treino pesado.", minutes: 65, scene: "dusk", items: legs(squat, i === 1 ? "Duas semanas sobrando com 76 kg." : why) },
    { day: 4, title: "Peito e tríceps leve", why: "Segunda dose de peito, com menos carga.", minutes: 50, scene: "sunset", items: push(56, "Leve de propósito, pra segunda dose da semana.") },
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

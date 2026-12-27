import { exercise } from "./catalog";
import { type Item, localTime, type Log } from "./data";
import type { Dietitian } from "./diet";
import type { Store } from "./store";
import { weightNow } from "./weight";

export type Measure = "kg" | "reps" | "s" | "min";
/** How somebody is doing at an exercise. `last` is the best of the last three times, so that a light day is no step back. */
export type Progress = { id: string; name: string; measure: Measure; times: number; first: number; last: number; day: string };

/** The same sums as `Progress.kt` in the app. The ones done the most come first. */
export function progress(logs: Log[]): Progress[] {
  const all = new Map<string, Map<string, { kg: number; reps: number }[]>>();
  for (const log of logs) {
    for (const entry of log.entries) {
      if (!entry.sets.length) continue;
      const days = all.get(entry.id) ?? new Map();
      days.set(log.day, [...(days.get(log.day) ?? []), ...entry.sets]);
      all.set(entry.id, days);
    }
  }
  return [...all].flatMap(([id, days]): Progress[] => {
    const one = exercise(id);
    if (!one) return [];
    const loaded = one.load !== "body" && [...days.values()].flat().some((set) => set.kg > 0);
    const measure: Measure = one.cardio ? "min" : loaded ? "kg" : one.timed ? "s" : "reps";
    const marks = [...days].sort(([a], [b]) => a.localeCompare(b)).map(([day, sets]) => {
      const values = sets.map((set) => (measure === "kg" ? set.kg : set.reps));
      return { day, best: measure === "min" ? values.reduce((a, b) => a + b, 0) : Math.max(...values) };
    });
    const last = Math.max(...(marks.length > 1 ? marks.slice(1).slice(-3) : marks).map((mark) => mark.best));
    return [{ id, name: one.name, measure, times: marks.length, first: marks[0]!.best, last, day: marks.at(-1)!.day }];
  }).sort((a, b) => b.times - a.times || b.day.localeCompare(a.day) || a.name.localeCompare(b.name));
}

const itemOf = ({ id, sets, reps, kg, rest }: Item) => {
  const one = exercise(id);
  return {
    id, name: one?.name ?? id, sets, reps, rest, unit: one?.cardio ? ("min" as const) : one?.timed ? ("s" as const) : ("reps" as const),
    kg: one?.load === "body" || !kg ? null : kg, each: one?.load === "each",
  };
};

/**
 * What the site shows people of their own, all of it only to read. Whose it is comes from the session. Where the app
 * hides numbers for somebody's health, so does this.
 */
export function mine(store: Store, dietitian: Dietitian, person: string, now: Date) {
  const athlete = store.athlete(person);
  const today = localTime(now, athlete?.zone ?? "America/Sao_Paulo").day;
  const [month] = store.months(person);
  const logs = store.logs(person);
  const { off, goals, menu } = dietitian.view(person);
  const weights = store.weights(person);
  return {
    today,
    month: month ? {
      number: month.number, title: month.title, why: month.why,
      weeks: [...(month.adaptation ? [month.adaptation] : []), ...month.weeks].map(({ number, start, focus, workouts }) => ({
        number, start, focus,
        workouts: workouts.map(({ id, day, title, minutes, items }) => ({
          id, day, title, minutes, items: items.map(itemOf), done: logs.some((log) => log.workout === id && log.end !== "Stopped"),
        })),
      })),
    } : null,
    progress: progress(logs),
    numbersOff: off !== null,
    weight: off || !weights.length ? null : { now: weightNow(weights, today), all: weights.map(({ dia, kg }) => ({ day: dia, kg })) },
    diet: goals ? { goals, menu } : null,
  };
}
export type Mine = ReturnType<typeof mine>;

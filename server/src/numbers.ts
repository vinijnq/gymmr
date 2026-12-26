import { exercise, MUSCLES, type Muscle } from "./catalog";
import { type Athlete, bigLifts, type Evolution, type Log, type Workout } from "./data";

/**
 * Turns workouts into the numbers a coach looks at. It decides nothing: what to lift next is up to the AI,
 * which gets all of this worked out so that it does not have to do sums.
 */

/** The most somebody could lift once, going by a set (Epley). Past a dozen repetitions it says little. */
export const oneRep = (kg: number, reps: number) => (reps <= 1 ? kg : kg * (1 + Math.min(reps, 15) / 30));
export const round = (value: number, digits = 1) => Number(value.toFixed(digits));

/** What somebody weighed on a day. Pull-ups count the body too, and it changes along the way. */
export type Body = (day: string) => number;

/** What a set is worth, to compare it with others of the same exercise: an estimated maximum, or repetitions without a load. */
function worth(id: string, kg: number, reps: number, body: number): number {
  const one = exercise(id);
  if (!one || reps === 0) return 0;
  if (one.timed || one.load === "body") return reps;
  return oneRep(one.load === "added" ? kg + body : kg, reps);
}

/** Kilos moved in a set, both hands together. */
function moved(id: string, kg: number, reps: number, body: number): number {
  const one = exercise(id);
  if (!one || one.timed || one.load === "body") return 0;
  return reps * (one.load === "each" ? kg * 2 : one.load === "added" ? kg + body : kg);
}

export type MuscleWeek = { muscle: Muscle; sets: number; volume: number; exercise: string | null; best: number | null };

/** What each muscle got in one week. Helping counts half. `best` is the strongest set with a load that was mostly its work. */
export function muscleWeek(logs: Log[], body: Body): MuscleWeek[] {
  const all = new Map<Muscle, MuscleWeek>();
  for (const { entry, kilos } of logs.flatMap((log) => log.entries.map((entry) => ({ entry, kilos: body(log.day) })))) {
    const one = exercise(entry.id);
    if (!one || one.cardio || !entry.sets.length) continue;
    const done = entry.sets.filter((set) => set.reps > 0);
    for (const [muscles, share] of [[one.main, 1], [one.helps, 0.5]] as const) {
      for (const muscle of muscles) {
        const sum = all.get(muscle) ?? { muscle, sets: 0, volume: 0, exercise: null, best: null };
        sum.sets += done.length * share;
        sum.volume += done.reduce((total, set) => total + moved(one.id, set.kg, set.reps, kilos), 0) * share;
        if (share === 1 && one.load !== "body" && !one.timed) {
          const best = Math.max(0, ...done.map((set) => worth(one.id, set.kg, set.reps, kilos)));
          if (best > (sum.best ?? 0)) Object.assign(sum, { best: round(best), exercise: one.id });
        }
        all.set(muscle, sum);
      }
    }
  }
  return [...all.values()].map((one) => ({ ...one, sets: round(one.sets), volume: round(one.volume, 0) }));
}

/** The best of each day somebody did an exercise, from the oldest on. */
function history(logs: Log[], body: Body): Map<string, { day: string; best: number; sets: Log["entries"][number]["sets"]; planned: Log["entries"][number]["planned"] }[]> {
  const all = new Map<string, ReturnType<typeof history> extends Map<string, infer T> ? T : never>();
  for (const log of logs) {
    for (const entry of log.entries) {
      if (!entry.sets.length || !exercise(entry.id)) continue;
      const best = Math.max(...entry.sets.map((set) => worth(entry.id, set.kg, set.reps, body(log.day))));
      all.set(entry.id, [...(all.get(entry.id) ?? []), { day: log.day, best, sets: entry.sets, planned: entry.planned }]);
    }
  }
  return all;
}

const FEELS = { Easy: " fácil", Good: "", Hard: " pesado" };

/** The last times of each exercise, in words short enough for the AI to read a hundred of them. */
export function exerciseNumbers(logs: Log[], body: Body): string[] {
  return [...history(logs, body)].map(([id, times]) => {
    const one = exercise(id)!;
    const last = times.slice(-4);
    const unit = one.cardio ? " min" : one.timed ? "s" : "";
    const said = last.map(({ day, sets, planned }) => {
      const done = sets.map((set) => `${one.load === "body" ? "" : `${set.kg}kg x `}${set.reps}${unit}${FEELS[set.feel]}`).join(", ");
      return `${day.slice(5)}: ${done}${sets.length < planned.sets ? ` (faltaram ${planned.sets - sets.length} séries)` : ""}`;
    }).join(" | ");
    const change = last.length > 1 && last[0]!.best > 0 ? round((last.at(-1)!.best / last[0]!.best - 1) * 100) : null;
    const feels = last.flatMap((time) => time.sets.map((set) => set.feel));
    const strongest = one.load === "body" || one.timed ? `melhor: ${last.at(-1)!.best}${unit || " repetições"}` : `máximo estimado: ${round(last.at(-1)!.best)}kg`;
    return `${id}: ${said}. ${strongest}, tendência: ${change === null ? "primeira vez" : `${change >= 0 ? "+" : ""}${change}%`}, ` +
      `fácil ${feels.filter((feel) => feel === "Easy").length} e pesado ${feels.filter((feel) => feel === "Hard").length} de ${feels.length} séries`;
  });
}

/** Which exercises the lifts asked about at the start are. */
const BIG_LIFTS: Record<string, string> = {
  BenchPress: "bench-press", Squat: "squat", Deadlift: "deadlift", ShoulderPress: "ohp", Row: "barbell-row", LegPress: "leg-press",
};

/** The strongest anybody has seen this person in each exercise, whether they told us or we saw it. */
export function strongest(athlete: Athlete, logs: Log[], body: Body): Map<string, number> {
  const best = new Map<string, number>();
  for (const lift of bigLifts(athlete)) {
    const id = BIG_LIFTS[lift.exercise];
    if (id) best.set(id, oneRep(lift.kg, lift.reps));
  }
  for (const [id, times] of history(logs, body)) best.set(id, Math.max(best.get(id) ?? 0, ...times.map((time) => time.best)));
  return best;
}

/** What the lifts told at the start mean at the usual repetitions. */
export function startingNumbers(athlete: Athlete): string[] {
  return bigLifts(athlete).flatMap((lift) => {
    const id = BIG_LIFTS[lift.exercise];
    if (!id) return [];
    const most = oneRep(lift.kg, lift.reps);
    const at = [5, 8, 10, 12].map((reps) => `${reps} repetições no limite: ${round(most / (1 + reps / 30))}kg`).join(", ");
    return [`${id}: disse ${lift.kg}kg x ${lift.reps}. Máximo estimado ${round(most)}kg, ${at}`];
  });
}

/** How each muscle did from the first Monday on, next to the four weeks before. */
export function evolution(logs: Log[], weeks: (MuscleWeek & { week: string })[], start: string, before: string, body: Body): Evolution[] {
  const inside = history(logs.filter((log) => log.week >= start), body);
  return MUSCLES.flatMap((muscle) => {
    const mine = weeks.filter((week) => week.muscle === muscle && week.week >= start);
    const sets = mine.reduce((total, week) => total + week.sets, 0);
    const past = weeks.filter((week) => week.muscle === muscle && week.week >= before && week.week < start).reduce((total, week) => total + week.sets, 0);
    if (!sets && !past) return [];
    // Only against itself: more kilos on another exercise is not more strength.
    const gains = [...inside].flatMap(([id, times]) =>
      !exercise(id)!.cardio && exercise(id)!.main.includes(muscle) && times.length > 1 && times[0]!.best > 0 ? [times.at(-1)!.best / times[0]!.best - 1] : []);
    const strength = gains.length ? round((gains.reduce((a, b) => a + b) / gains.length) * 100) : null;
    return [{ muscle, sets: round(sets), before: round(past), volume: round(mine.reduce((total, week) => total + week.volume, 0), 0), strength }];
  });
}

/** How many seconds one of what an exercise counts takes: a second, a minute of cardio, or a repetition, which is about 4. */
const pace = (id: string) => (exercise(id)?.cardio ? 60 : exercise(id)?.timed ? 1 : 4);

/** Roughly how long a workout takes: what is done, the rest, and a minute to set each exercise up. */
export const minutesOf = (items: Workout["items"]) =>
  Math.round(items.reduce((total, item) => total + 60 + item.sets * (item.reps * pace(item.id) + item.rest), 0) / 60);

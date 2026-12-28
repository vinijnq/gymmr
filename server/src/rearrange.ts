import { z } from "zod";
import { CATALOG, exercise, refusal } from "./catalog";
import { addDays, Day, equipmentOf, Id, limitsFor, type Month, mondayOf, trainingDays } from "./data";
import { minutesOf } from "./numbers";
import { absRestricted, type Facts, isAbs } from "./planner";

const weekday = z.int().min(0).max(6);
export const Change = z.strictObject({
  month: Id, start: Day, active: Id.optional(),
  moves: z.array(z.strictObject({ id: Id, from: weekday, to: weekday })).max(7),
  cardio: z.enum(["keep", "remove", "abs"]),
  scope: z.enum(["day", "week", "month"]),
  workout: Id.optional(),
});
export type Change = z.infer<typeof Change>;

/** Edit a private copy. No client-supplied exercise, load or date is ever written to the plan. */
export function rearrange(facts: Facts, change: Change): Month | string {
  const { today, logs, athlete } = facts;
  const month = facts.months.find((one) => one.adaptation?.start === change.start || one.weeks.some((week) => week.start === change.start));
  if (!month || month.id !== change.month || month.review || change.start !== mondayOf(today)) return "stale_week";
  const weeks = month.adaptation ? [month.adaptation, ...month.weeks] : month.weeks;
  const current = weeks.find((week) => week.start === change.start);
  if (!current) return "stale_week";
  const locked = (id: string, start: string) => id === change.active || logs.some((log) => log.week === start && log.workout === id);

  // Move all days at once so two workouts can trade places.
  const moving = new Set<string>();
  for (const { id, from, to } of change.moves) {
    const workout = current.workouts.find((one) => one.id === id);
    if (!workout || moving.has(id) || workout.day !== from || locked(id, current.start)) return "stale_week";
    if (addDays(current.start, to) < today) return "past_day";
    moving.add(id);
    workout.day = to;
  }
  if (new Set(current.workouts.map((one) => one.day)).size !== current.workouts.length) return "occupied";
  current.workouts.sort((a, b) => a.day - b.day);
  if (change.cardio === "keep") return month;

  const pains = logs.filter((log) => log.day >= addDays(today, -14)).flatMap((log) => log.pains.map((pain) => pain.place));
  const limits = limitsFor(athlete, pains);
  const equipment = equipmentOf(athlete);
  const abs = CATALOG.filter((one) => one.main.includes("Abs") && one.load === "body" && !one.needs.length && !refusal(one, equipment, limits));
  let changed = false;
  for (const week of weeks) {
    if (week.start < current.start || (change.scope !== "month" && week !== current)) continue;
    const trainsAbs = (id: string) => isAbs(exercise(id));
    let daysOfAbs = week.workouts.filter((one) => one.items.some((item) => trainsAbs(item.id))).length;
    for (const workout of week.workouts) {
      if (locked(workout.id, week.start) || addDays(week.start, workout.day) < today) continue;
      if (change.scope === "day" && workout.id !== change.workout) continue;
      const items = workout.items.filter((item) => !exercise(item.id)?.cardio);
      if (items.length === workout.items.length) continue;
      if (!items.length) return "empty_workout";
      // Keep existing ab work. Replacing every minute of cardio with sets would overload a beginner.
      if (change.cardio === "abs" && daysOfAbs < 3 && !items.some((item) => trainsAbs(item.id))) {
        if (!abs.length || absRestricted(athlete, pains)) return "abs_restricted";
        const one = abs[daysOfAbs % abs.length]!;
        items.push({
          id: one.id, sets: 2, reps: one.timed ? 20 : 10, rest: 45, kg: 0, lightKg: 0,
          essential: false, swaps: [], why: "Você preferiu trabalhar o abdômen no lugar do cardio.",
        });
        if (minutesOf(items) > Math.max(workout.minutes, trainingDays(athlete).minutes * 1.1)) return "too_long";
        daysOfAbs++;
      }
      workout.items = items;
      workout.minutes = minutesOf(items);
      changed = true;
    }
  }
  if (!changed) return "no_cardio";
  return month;
}

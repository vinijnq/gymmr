import { z } from "zod";
import { type Limits, limitsOf } from "./catalog";

/** What goes between the phone and here, and what is kept. The shapes are the ones in `training/Plan.kt`. */

const Text = (most: number) => z.string().trim().max(most);
export const Day = z.string().regex(/^\d{4}-\d{2}-\d{2}$/);
export const Id = z.string().min(1).max(80);

export const DAYS = ["seg", "ter", "qua", "qui", "sex", "sab", "dom"] as const;

export type Swap = { id: string; kg: number };
export type Item = {
  id: string; sets: number; reps: number; kg: number;
  /** For a day when the load feels too heavy. The AI picks it beforehand, so that it is there without a connection. */
  lightKg: number;
  rest: number; essential: boolean; why: string; swaps: Swap[];
};
export type Workout = { id: string; day: number; title: string; why: string; minutes: number; items: Item[] };
export type Week = { number: number; start: string; focus: string; note?: string; workouts: Workout[] };
export type Evolution = { muscle: string; sets: number; before: number; volume: number; strength: number | null };
export type Review = { text: string; done: number; planned: number; muscles: Evolution[] };
/** The optional Week 0 precedes start and never counts toward the four training weeks. */
export type Month = { id: string; number: number; start: string; title: string; why: string; weeks: Week[]; review?: Review; adaptation?: Week };

const Fact = z.object({ value: z.json(), sure: z.boolean().default(true), by: z.string().max(20).default("Athlete") });

/** Which notice about the AI the app shows now, the same as `NOTICE` in the app's `coach/Ai.kt`. */
export const NOTICE = 4;

export const Athlete = z.object({
  /** The last one this person said yes to. Phones from before there was a second one do not say. */
  notice: z.number().int().default(0),
  profile: z.object({ id: Id, facts: z.record(z.string().max(40), Fact).default({}), skipped: z.array(z.string().max(40)).max(100).default([]) }),
  gym: z.object({ id: Id, name: Text(60).default(""), equipment: z.record(z.string().max(40), z.enum(["Yes", "No", "Unsure"])).default({}), saved: z.boolean().default(false) }),
  zone: z.string().max(60).refine((zone) => {
    try {
      return Boolean(new Intl.DateTimeFormat("en", { timeZone: zone }));
    } catch {
      return false;
    }
  }),
});
export type Athlete = z.infer<typeof Athlete>;

const Feel = z.enum(["Easy", "Good", "Hard"]);
export const Log = z.object({
  id: Id,
  workout: Id.nullish(),
  /** The Monday of the week it counts for. */
  week: Day,
  day: Day,
  title: Text(80).default(""),
  minutes: z.number().int().min(0).max(1_000).default(0),
  end: z.enum(["Done", "Partial", "Stopped"]),
  entries: z.array(z.object({
    id: Id,
    planned: z.object({ sets: z.number().int().min(0).max(20), reps: z.number().int().min(0).max(1_000), kg: z.number().min(0).max(1_000) }),
    sets: z.array(z.object({ kg: z.number().min(0).max(1_000), reps: z.number().int().min(0).max(1_000), feel: Feel.default("Good") })).max(20),
    insteadOf: Id.nullish(),
  })).max(40),
  pains: z.array(z.object({ place: Text(60), exercise: Id.nullish() })).max(20).default([]),
  changes: z.array(Text(2_000)).max(500).default([]),
});
export type Log = z.infer<typeof Log>;

/** The value of one answer in the profile, whatever it is. */
export const fact = (athlete: Athlete, id: string): unknown => athlete.profile.facts[id]?.value;
const words = (athlete: Athlete, id: string) => {
  const value = fact(athlete, id);
  return Array.isArray(value) ? value.filter((word): word is string => typeof word === "string") : [];
};
const number = (athlete: Athlete, id: string) => {
  const value = fact(athlete, id);
  return typeof value === "number" ? value : undefined;
};

export const equipmentOf = (athlete: Athlete) =>
  new Set(Object.entries(athlete.gym.equipment).filter(([, has]) => has === "Yes").map(([name]) => name));

/** @param pains places that hurt in the last workouts. Until the person says otherwise, they count as an injury. */
export const limitsFor = (athlete: Athlete, pains: string[] = []): Limits =>
  limitsOf([...words(athlete, "injuries"), ...pains.map((place) => `${place}, dói no treino`)], words(athlete, "avoids"), words(athlete, "surgeries"));

/** The days that work, 0 being Monday. "Maybe" only counts when there are not enough others. */
export function trainingDays(athlete: Athlete): { days: number[]; times: number; minutes: number } {
  const week = words(athlete, "days");
  const sure = week.flatMap((day, index) => (day === "Yes" ? [index] : []));
  const maybe = week.flatMap((day, index) => (day === "Maybe" ? [index] : []));
  const all = week.length === 7 ? [...sure, ...maybe].sort((a, b) => a - b) : [0, 1, 2, 3, 4, 5, 6];
  const times = Math.max(1, Math.min(number(athlete, "timesPerWeek") ?? 3, all.length || 7));
  return { days: sure.length >= times ? sure : all, times, minutes: number(athlete, "minutes") ?? 60 };
}

export const needsDoctor = (athlete: Athlete) => fact(athlete, "clearance") === "NeedsDoctor";

export type BigLift = { exercise: string; kg: number; reps: number };
export function bigLifts(athlete: Athlete): BigLift[] {
  const value = fact(athlete, "lifts");
  return Array.isArray(value) ? value.filter((lift): lift is BigLift => typeof (lift as BigLift)?.kg === "number" && typeof (lift as BigLift)?.reps === "number") : [];
}

// --- Dates, always as the person's own calendar sees them ---

export const addDays = (day: string, days: number) => new Date(Date.parse(`${day}T00:00:00Z`) + days * 86_400_000).toISOString().slice(0, 10);
/** 0 is Monday. */
export const weekday = (day: string) => (new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7;
export const mondayOf = (day: string) => addDays(day, -weekday(day));
export const daysBetween = (from: string, to: string) => Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);

export function localTime(now: Date, zone: string): { day: string; hour: number } {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat("en-CA", { timeZone: zone, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", hourCycle: "h23" })
      .formatToParts(now).map((part) => [part.type, part.value]),
  );
  return { day: `${parts.year}-${parts.month}-${parts.day}`, hour: Number(parts.hour) };
}

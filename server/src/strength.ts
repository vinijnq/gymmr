import strength from "./strength.json";
import { exercise, type Muscle } from "./catalog";
import { oneRep } from "./numbers";

/** From the bottom up. The names are the ones in the app's `rank/Rank.kt`, so they stay as they are. */
export const DIVISIONS = ["Bronze", "Silver", "Gold", "Platinum", "Diamond", "Master", "Legend", "Insane", "God"] as const;
export type Division = (typeof DIVISIONS)[number];
/** @param step from 3 to 1, and always 1 at the top. @param progress how much of the step is done. */
export type Standing = { division: Division; step: number; progress: number };

type Lift = "bench" | "squat" | "deadlift";
type Table = { kg: number[] } & Record<Lift, { middle: number[]; low: number; high: number }>;
type Rule = { of?: Lift; x?: number; most?: number; f?: number; light?: boolean; also?: Muscle[] };
const RULES = strength.exercises as Record<string, Rule>;
const LIFTS = strength.lifts as Record<"Male" | "Female", Table>;

/**
 * Where each division starts, as a part of what the tenth percentile of those who compete lifts, which is where
 * Master starts. Legend starts at their middle, Insane at their ninetieth percentile and God at about one in a hundred.
 */
const BELOW = [0, 0.38, 0.53, 0.68, 0.84, 1];
/** The study stops at the ninetieth percentile. In a bell curve the ninety-ninth is this much further from the middle. */
const ONE_IN_A_HUNDRED = 2.326 / 1.2816;
/** The same without a load, where nobody keeps such numbers. */
const REPS = [...BELOW, 1.3, 1.65, 2];
/** Many light repetitions are endurance, so they take a muscle up to the end of Diamond. */
const LIGHT_MOST = 4.99;
/** How far past the start of the last division its end is. */
const LAST = 1.15;
/** Nobody does this. Records are far below, so it is a number that was typed wrong, or made up. */
const IMPOSSIBLE = 1.4;
/** Holding on for very long does happen, so there it takes more. */
const IMPOSSIBLE_REPS = 4;

const mix = (a: number, b: number, t: number) => a + (b - a) * t;

/** What the middle of those who compete lifts once at a weight. Outside of the table it stays what it is at its ends. */
function middle(table: Table, lift: Lift, kg: number): number {
  const { middle } = table[lift];
  const last = table.kg.length - 1;
  if (kg <= table.kg[0]!) return kg * middle[0]!;
  // Past the last category there is no telling that more weight is more strength.
  if (kg >= table.kg[last]!) return table.kg[last]! * middle[last]!;
  const at = table.kg.findIndex((one) => one >= kg);
  const t = (kg - table.kg[at - 1]!) / (table.kg[at]! - table.kg[at - 1]!);
  return kg * mix(middle[at - 1]!, middle[at]!, t);
}

/** What somebody is compared with. Whoever would rather not say their sex is compared with the middle of both. */
export type Who = { sex: "Male" | "Female" | null; kg: number };

/** Where each division starts in one of the big lifts, in kilos for a single repetition. */
export function starts(lift: Lift, who: Who): number[] {
  const of = (sex: "Male" | "Female") => {
    const table = LIFTS[sex];
    const half = middle(table, lift, who.kg);
    const low = half * table[lift].low;
    const top = half * table[lift].high;
    return [...BELOW.map((part) => part * low), half, top, half + (top - half) * ONE_IN_A_HUNDRED];
  };
  if (who.sex) return of(who.sex);
  const [men, women] = [of("Male"), of("Female")];
  return men.map((one, at) => (one + women[at]!) / 2);
}

const womanly = (who: Who, f = 1) => (who.sex === "Female" ? f : who.sex ? 1 : (1 + f) / 2);

/** Where each division starts in an exercise: kilos once with a load, or repetitions or seconds without one. */
function startsOf(id: string, who: Who): number[] | null {
  const rule = RULES[id];
  if (!rule) return null;
  if (rule.of) return starts(rule.of, who).map((kg) => kg * rule.x! * womanly(who, rule.f));
  return REPS.map((part) => part * rule.most! * womanly(who, rule.f));
}

/** The muscles an exercise counts for, or none if it is not one to compare people by. */
export const countsFor = (id: string): Muscle[] => (RULES[id] ? [...exercise(id)!.main, ...(RULES[id].also ?? [])] : []);

/** The least seconds that a load has to be held for, to count as lifted. */
const HELD = 20;

/** What a set is worth in the measure of [startsOf]. @param body what they weighed on the day. */
function worth(id: string, kg: number, reps: number, body: number): number {
  const one = exercise(id)!;
  if (!RULES[id]!.of) return reps;
  if (one.timed) return reps >= HELD ? kg : 0;
  return reps ? oneRep(one.load === "added" ? kg + body : kg, reps) : 0;
}

/** How high a set takes somebody, from 0 to 9, or null if it does not count. A division is a whole number of it. */
export function altitude(id: string, kg: number, reps: number, who: Who): number | null {
  const from = startsOf(id, who);
  const value = from && worth(id, kg, reps, who.kg);
  if (!from || !value || value > from[8]! * (RULES[id]!.of ? IMPOSSIBLE : IMPOSSIBLE_REPS)) return null;
  const at = from.findLastIndex((start) => value >= start);
  const high = at === 8 ? 8 + Math.min(0.999, (value / from[8]! - 1) / (LAST - 1)) : at + (value - from[at]!) / (from[at + 1]! - from[at]!);
  return RULES[id]!.light ? Math.min(high, LIGHT_MOST) : high;
}

export function standing(high: number): Standing {
  const at = Math.min(8, Math.floor(high));
  const rest = high - at;
  if (at === 8) return { division: "God", step: 1, progress: Math.min(1, rest) };
  // Thirds do not add up exactly, and nobody is to be one step below what they reached.
  const third = Math.min(2, Math.floor(rest * 3 + 1e-9));
  return { division: DIVISIONS[at]!, step: 3 - third, progress: Math.max(0, Math.min(1, rest * 3 - third)) };
}

/** Where the step after this one starts, or null at the top. */
export function nextStep(high: number): number | null {
  if (high >= 8) return null;
  // Insane has steps too, and after its last one comes the top.
  return (Math.floor(high * 3 + 1e-9) + 1) / 3;
}

/** What a load goes up by, the same as `step` in the app's `Load`. */
const STEPS: Record<string, number> = { total: 2, each: 1, one: 1, stack: 2.5, added: 1 };

/**
 * The lightest set that gets there, with the repetitions somebody already does. Never one to find out how much they can
 * lift once.
 */
export function goal(id: string, high: number, reps: number, who: Who): { exercise: string; kg: number; reps: number } | null {
  const from = startsOf(id, who);
  const one = exercise(id)!;
  if (!from || high >= 9 || (RULES[id]!.light && high > LIGHT_MOST)) return null;
  const at = Math.min(8, Math.floor(high + 1e-9));
  const value = at === 8 ? from[8]! * mix(1, LAST, high - 8) : mix(from[at]!, from[at + 1]!, high - at);
  if (!RULES[id]!.of) return { exercise: id, kg: 0, reps: Math.ceil(value - 1e-6) };
  const step = STEPS[one.load]!;
  if (one.timed) return { exercise: id, kg: Math.ceil(value / step - 1e-6) * step, reps: Math.max(HELD, Math.min(reps, 60)) };
  const usual = Math.max(5, Math.min(reps, 12));
  const load = value / (1 + usual / 30) - (one.load === "added" ? who.kg : 0);
  if (load > 0) return { exercise: id, kg: Math.ceil(load / step - 1e-6) * step, reps: usual };
  // The body alone is enough, for as many as it takes.
  return { exercise: id, kg: 0, reps: Math.max(1, Math.ceil((value / who.kg - 1) * 30 - 1e-6)) };
}

/** What each division takes in the big lifts, in sets of eight, for somebody to know what the names mean. */
export function marks(who: Who): { division: Division; bench: number; squat: number; deadlift: number }[] {
  const [bench, squat, deadlift] = (["bench", "squat", "deadlift"] as const).map((lift) => starts(lift, who).map((kg) => Math.ceil(kg / (1 + 8 / 30) / 2) * 2)) as [number[], number[], number[]];
  return DIVISIONS.slice(1).map((division, at) => ({ division, bench: bench[at + 1]!, squat: squat[at + 1]!, deadlift: deadlift[at + 1]! }));
}

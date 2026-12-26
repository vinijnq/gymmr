import exercises from "../catalog/exercises.json";
import limits from "../catalog/limits.json";

/**
 * The only exercises there are. The app reads the same two files (see `Catalog.kt`), so a workout means the
 * same on both sides.
 *
 * `needs` is the equipment, all of it, by the names in `Gym.kt`. `load` is what a number of kilos means:
 * `total` on the bar with the bar, `each` hand, `one` dumbbell, the `stack` of a machine, `added` to the body,
 * or `body` for none. `stress` says how hard it is on each joint, from 1 to 3.
 */
export type Exercise = {
  id: string;
  name: string;
  needs: string[];
  main: Muscle[];
  helps: Muscle[];
  load: "total" | "each" | "one" | "stack" | "added" | "body";
  moves: string[];
  stress: Record<string, number>;
  cue: string;
  /** Counted in seconds instead of repetitions. */
  timed?: boolean;
  /** Counted in minutes, and no muscle's set. It goes at the end of a workout. */
  cardio?: boolean;
};

/** The names in `Field.kt`. They are stored, so they never change. */
export const MUSCLES = [
  "Chest", "Back", "Shoulders", "Biceps", "Triceps", "Abs", "Glutes", "Quads", "Hamstrings", "Calves", "Traps", "Forearms",
  "Obliques", "LowerBack", "Adductors",
] as const;
export type Muscle = (typeof MUSCLES)[number];
export const MUSCLE_NAMES: Record<Muscle, string> = {
  Chest: "Peito", Back: "Costas", Shoulders: "Ombros", Biceps: "Bíceps", Triceps: "Tríceps", Abs: "Abdômen", Glutes: "Glúteos",
  Quads: "Quadríceps", Hamstrings: "Posterior", Calves: "Panturrilha", Traps: "Trapézio", Forearms: "Antebraço", Obliques: "Oblíquos",
  LowerBack: "Lombar", Adductors: "Adutores",
};

export const CATALOG = exercises as unknown as Exercise[];
const byId = new Map(CATALOG.map((exercise) => [exercise.id, exercise]));
export const exercise = (id: string) => byId.get(id);

const plain = (text: string) => text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "");
/** Whether a text has a word that starts like this. Very short ones have to match whole, or "pé" would be in "peso". */
const says = (text: string, word: string) => new RegExp(`\\b${word}${word.length <= 3 ? "\\b" : ""}`).test(text);

/** What somebody cannot do, worked out from what they wrote. `unclear` is what no rule could make sense of. */
export type Limits = {
  joints: Record<string, number>;
  muscles: Record<string, "main" | "any">;
  moves: Set<string>;
  ids: Set<string>;
  unclear: string[];
};

/**
 * @param injuries where it hurts and when, like "Ombro direito, dói no treino".
 * @param avoids movements, in the person's own words.
 * @param surgeries old ones, which only rule out what is hardest on the place.
 */
export function limitsOf(injuries: string[], avoids: string[], surgeries: string[] = []): Limits {
  const found: Limits = { joints: {}, muscles: {}, moves: new Set(), ids: new Set(), unclear: [] };
  const movements = (text: string) => {
    let any = false;
    for (const rule of limits.movements) {
      if (!rule.words.some((word) => says(text, word))) continue;
      any = true;
      for (const move of rule.moves ?? []) found.moves.add(move);
      for (const id of rule.ids ?? []) found.ids.add(id);
    }
    // Or an exercise by its own name.
    for (const one of CATALOG) {
      if (text.includes(plain(one.name))) {
        found.ids.add(one.id);
        any = true;
      }
    }
    return any;
  };
  const place = (text: string, most?: number) => {
    // From this much stress on, it is out.
    const from = most ?? (limits.always.some((word) => says(text, word)) ? 1 : limits.light.some((word) => says(text, word)) ? 3 : 2);
    let any = false;
    for (const rule of limits.places) {
      if (!rule.words.some((word) => says(text, word))) continue;
      any = true;
      if (rule.joint) found.joints[rule.joint] = Math.min(found.joints[rule.joint] ?? 9, from);
      if (rule.muscle && from < 3) found.muscles[rule.muscle] = from === 1 || found.muscles[rule.muscle] === "any" ? "any" : "main";
    }
    return any;
  };
  for (const injury of injuries) {
    const text = plain(injury);
    const [where = "", ...when] = text.split(",");
    const known = place(text);
    // "Dói no treino" names no movement, "dói no supino" does.
    if (!movements(when.join(",")) && !known && where.trim()) found.unclear.push(injury);
  }
  for (const avoided of avoids) if (!movements(plain(avoided)) && !place(plain(avoided))) found.unclear.push(avoided);
  for (const surgery of surgeries) if (!place(plain(surgery), 3)) found.unclear.push(surgery);
  return found;
}

/** Why somebody cannot do an exercise at this gym, or null if they can. */
export function refusal(one: Exercise, equipment: Set<string>, limits: Limits): string | null {
  const missing = one.needs.find((need) => !equipment.has(need));
  if (missing) return `a academia não tem o aparelho (${missing})`;
  for (const [joint, from] of Object.entries(limits.joints)) if ((one.stress[joint] ?? 0) >= from) return `força o lugar que dói (${joint})`;
  for (const [muscle, how] of Object.entries(limits.muscles)) {
    if (one.main.includes(muscle as Muscle) || (how === "any" && one.helps.includes(muscle as Muscle))) return `trabalha o músculo que dói (${muscle})`;
  }
  if (limits.ids.has(one.id) || one.moves.some((move) => limits.moves.has(move))) return "é um movimento que a pessoa evita";
  return null;
}

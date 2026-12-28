import { clock, exercises, kilos, listed, type Item, type Workout } from "./plan";

/**
 * A workout going on, with the rules of the app: Session.kt for what is done and Changer.kt for what changes.
 * Every step is a new value, and nothing here asks a server.
 */
export type Feel = "Fácil" | "Na medida" | "Pesado";
export type Done = { kg: number; reps: number; feel: Feel };
export type Block = Item & { key: string; done: Done[] };
/** What the coach did or said, on the screen until it is closed. */
export type Note = { changes: string[]; say?: string };
export type Session = {
  workout: Workout;
  blocks: Block[];
  order: string[];
  repsNow: number | null;
  restUntil: number;
  restFor: number;
  stopped: boolean;
  note: Note | null;
  past: Block[][];
};

export const start = (workout: Workout): Session => ({
  workout, blocks: workout.items.map((item) => ({ ...item, key: item.id, done: [] })),
  order: [], repsNow: null, restUntil: 0, restFor: 0, stopped: false, note: null, past: [],
});

const over = (block: Block) => block.done.length >= block.sets;
const name = (block: { id: string }) => exercises[block.id]!.name;
export const current = (session: Session) => session.blocks.find((block) => !over(block));
export const doneSets = (session: Session) => session.blocks.reduce((sum, block) => sum + block.done.length, 0);
export const totalSets = (session: Session) => session.blocks.reduce((sum, block) => sum + block.sets, 0);
export { over };

const put = (session: Session, block: Block) => session.blocks.map((one) => (one.key === block.key ? block : one));

export function complete(session: Session, feel: Feel, now: number): Session {
  const block = current(session);
  if (!block) return session;
  const set = { kg: block.kg, reps: session.repsNow ?? block.reps, feel };
  const after = { ...session, blocks: put(session, { ...block, done: [...block.done, set] }), order: [...session.order, block.key], repsNow: null, note: null };
  return current(after) ? { ...after, restUntil: now + block.rest * 1000, restFor: block.rest } : { ...after, restUntil: 0 };
}

/** Brings one to now. */
export function first(session: Session, key: string): Session {
  const block = session.blocks.find((one) => one.key === key)!;
  const others = session.blocks.filter((one) => one.key !== key);
  const at = others.findIndex((one) => !over(one));
  const cut = at < 0 ? others.length : at;
  return { ...session, blocks: [...others.slice(0, cut), block, ...others.slice(cut)], repsNow: null, restUntil: 0, note: null };
}

/** Takes back the last set, wherever it was. */
export function undoSet(session: Session): Session {
  const block = session.blocks.find((one) => one.key === session.order.at(-1));
  if (!block) return session;
  const back = { ...session, blocks: put(session, { ...block, done: block.done.slice(0, -1) }), order: session.order.slice(0, -1) };
  return first(back, block.key);
}

export const skipRest = (session: Session): Session => ({ ...session, restUntil: 0 });
export const moreRest = (session: Session): Session => ({ ...session, restUntil: session.restUntil + 30_000, restFor: session.restFor + 30 });
/** The person's own hand on the numbers. */
export function adjust(session: Session, kg: number, reps: number): Session {
  const block = current(session);
  return block ? { ...session, blocks: put(session, { ...block, kg: Math.max(0, kg) }), repsNow: Math.max(1, reps) } : session;
}

const changed = (session: Session, blocks: Block[], ...changes: string[]): Session => ({
  ...session, blocks, repsNow: null, note: { changes }, past: [...session.past, session.blocks],
});
const say = (session: Session, words: string): Session => ({ ...session, note: { changes: [], say: words } });
/** Only what was done of it, or nothing. */
const closed = (block: Block) => (block.done.length ? [{ ...block, sets: block.done.length }] : []);

/** Takes back the last change, but none of the sets done since. */
export function undo(session: Session): Session {
  const before = session.past.at(-1);
  if (!before) return session;
  const now = new Map(session.blocks.map((block) => [block.key, block]));
  const since = session.blocks.filter((block) => block.done.length && !before.some((one) => one.key === block.key)).flatMap(closed);
  const back = before.map((block) => {
    const done = now.get(block.key)?.done ?? block.done;
    return { ...block, done, sets: Math.max(block.sets, done.length) };
  });
  return { ...session, blocks: [...since, ...back], repsNow: null, note: null, past: session.past.slice(0, -1) };
}

// --- The quick buttons, which work without a connection ---

export function easier(session: Session): Session {
  const block = current(session);
  if (!block) return session;
  if (block.light >= block.kg) return say(session, "Essa já é a carga leve que eu separei. Me diz quanto dá que eu ajusto.");
  return changed(session, put(session, { ...block, kg: block.light }), `${name(block)}: ${kilos(block.kg)} → ${kilos(block.light)}`);
}

export function fewer(session: Session): Session {
  const block = current(session);
  if (!block) return session;
  const reps = block.reps - 2;
  if (reps < 4) return say(session, "A série já está no mínimo. O que está dificultando o exercício?");
  return changed(session, put(session, { ...block, reps }), `${name(block)}: ${block.reps} → ${reps} repetições`);
}

function replace(session: Session, block: Block, other: { id: string; kg: number }) {
  const sets = Math.max(1, block.sets - block.done.length);
  const next: Block = { ...block, ...other, key: `${other.id}+${session.past.length}`, sets, light: other.kg, why: "", swap: undefined, before: undefined, done: [] };
  return {
    blocks: session.blocks.flatMap((one) => (one.key === block.key ? [...closed(one), next] : [one])),
    words: `${name(block)} → ${name(other)}, ${sets} × ${block.reps} com ${kilos(other.kg)}`,
  };
}

/** Somebody else is on it: does the one that the plan has ready, or comes back to this one later. */
export function busy(session: Session): Session {
  const block = current(session);
  if (!block) return session;
  const taken = exercises[block.id]!.needs;
  const other = block.swap;
  if (other && !exercises[other.id]!.needs.some((need) => taken.includes(need))) {
    const { blocks, words } = replace(session, block, other);
    return { ...changed(session, blocks, words), restUntil: 0 };
  }
  if (session.blocks.filter((one) => !over(one)).length < 2) return say(session, "É o último e não deixei outro pronto. Me fala o que tem livre.");
  const others = session.blocks.filter((one) => one.key !== block.key);
  const at = others.findIndex((one) => !over(one)) + 1;
  return { ...changed(session, [...others.slice(0, at), block, ...others.slice(at)], `${name(block)} ficou pra depois`), restUntil: 0 };
}

export function hurry(session: Session): Session {
  const left = session.blocks.filter((block) => !over(block));
  if (!left.length) return session;
  let extra = left.filter((block) => block.essential === false && !block.done.length);
  if (extra.length === left.length) extra = extra.slice(1);
  if (extra.length) return changed(session, session.blocks.filter((block) => !extra.includes(block)), `Tirei ${listed(extra.map(name))}`);
  const long = left.filter((block) => block.sets - block.done.length > 1 && block.sets > 2);
  if (!long.length) return say(session, "A série já está no mínimo.");
  return changed(session, session.blocks.map((block) => (long.includes(block) ? { ...block, sets: block.sets - 1 } : block)), ...long.map((block) => `${name(block)}: ${block.sets} → ${block.sets - 1} séries`));
}

/** The places of the app, with the joint or the muscle each one is about. */
export const places = [
  ["Ombro", "Shoulder"], ["Cotovelo", "Elbow"], ["Punho", "Wrist"], ["Lombar", "LowerBack"], ["Quadril", "Hip"], ["Joelho", "Knee"], ["Tornozelo", "Ankle"], ["Pescoço", "Neck"],
  ["Costas", "Back"], ["Bíceps", "Biceps"], ["Tríceps", "Triceps"], ["Glúteo", "Glutes"], ["Quadríceps", "Quads"], ["Posterior", "Hamstrings"], ["Panturrilha", "Calves"], ["Abdômen", "Abs"],
] as const;
/** What this exercise works the hardest goes first. */
export function placesAround(id: string) {
  const { stress, main } = exercises[id]!;
  const weight = (part: string) => stress[part] ?? (main.includes(part) ? 3 : 0);
  return [...places].sort(([, a], [, b]) => weight(b) - weight(a));
}
/** From a stress of two on, an exercise is out for a joint that hurts in training. */
const forces = (id: string, part: string) => (exercises[id]!.stress[part] ?? 0) >= 2 || exercises[id]!.main.includes(part);

export function hurts(session: Session, place: string, part: string): Session {
  let now = session;
  const words: string[] = [];
  for (const block of session.blocks) {
    if (over(block) || !forces(block.id, part)) continue;
    if (block.swap && !forces(block.swap.id, part)) {
      const other = replace(now, block, block.swap);
      now = { ...now, blocks: other.blocks };
      words.push(other.words);
    } else {
      now = { ...now, blocks: now.blocks.flatMap((one) => (one.key === block.key ? closed(one) : [one])) };
      words.push(`Tirei ${name(block)}`);
    }
  }
  if (!words.length) return changed(session, session.blocks, `Anotei a dor: ${place.toLowerCase()}. O que falta não força aí`);
  return { ...changed(session, now.blocks, ...words), restUntil: 0 };
}

// --- What the coach would answer to these two, which the site has ready ---

export const asks = ["Pesou, não vou fechar oito assim", "Só tenho mais meia hora"] as const;
/** The app sends it to the AI, which changes the workout with these same steps. */
export function answer(session: Session, ask: (typeof asks)[number]): Session {
  const block = current(session);
  if (!block) return session;
  if (ask === asks[0]) {
    const kg = Math.round((block.kg * 0.9) / 2) * 2;
    const rest = block.rest + 30;
    const blocks = session.blocks.map((one) => (over(one) ? one : { ...one, rest, kg: one.key === block.key ? kg : one.kg }));
    const after = changed(session, blocks, `${name(block)}: ${kilos(block.kg)} → ${kilos(kg)}`, `Descanso: ${clock(block.rest)} → ${clock(rest)}`);
    return { ...after, note: { ...after.note!, say: `Baixei pra ${kg} quilos e te dei mais descanso. Faz a descida devagar.` } };
  }
  const last = session.blocks.filter((one) => one.essential === false && !one.done.length);
  const words = last.map((one) => `Tirei ${name(one)}`);
  const blocks = session.blocks
    .filter((one) => !last.includes(one) || one.key === block.key)
    .map((one) => {
      if (over(one) || one.key === block.key || one.sets < 3) return one;
      words.push(`${name(one)}: ${one.sets} → ${one.sets - 1} séries`);
      return { ...one, sets: Math.max(one.done.length, one.sets - 1) };
    });
  const after = changed(session, blocks, ...words);
  return { ...after, note: { ...after.note!, say: "Cortei o que faz menos falta e deixei o principal inteiro." } };
}

import type { Database } from "bun:sqlite";
import { Hono } from "hono";
import { z } from "zod";
import { exercise, limitsOf, MUSCLES, type Muscle, refusal } from "./catalog";
import { addDays, type Athlete, equipmentOf, fact, limitsFor, localTime, type Log, needsDoctor } from "./data";
import type { Store } from "./store";
import { altitude, countsFor, goal, marks, nextStep, type Standing, standing, type Who } from "./strength";
import { bodyOn } from "./weight";
import type { Weight } from "../food/ferramentas/ferramentas";

type Feat = { exercise: string; kg: number; reps: number; day?: string };
type MuscleRank = { muscle: Muscle; standing: Standing | null; by: Feat | null; next: Feat | null; once: boolean; hurts: boolean };
/** @param high the exact number behind `overall`. It stays here: with a load next to it, it would tell how much somebody weighs. */
export type Rank = { high: number | null; trained: string; overall: Standing | null; missing: number; muscles: MuscleRank[]; marks: ReturnType<typeof marks> };

/** How many muscles make the division. Out of fifteen, so that a leg or an arm that cannot train leaves nobody out. */
export const ENOUGH = 8;
/** How long a pain that was written down in a workout counts for. The same as when the week is rearranged. */
const PAIN_DAYS = 14;
/** How long without a workout takes somebody off the board. The division stays, and so does their place once they are back. */
const GONE_DAYS = 30;
const MOST_SHOWN = 100;

/** What counts of a workout: nothing of one that ended because somebody felt bad, and nothing that hurt. */
function counted(log: Log): Log["entries"] {
  if (log.end === "Stopped") return [];
  const hurt = new Set(log.pains.map((pain) => pain.exercise));
  const limits = limitsOf(log.pains.map((pain) => `${pain.place}, dói no treino`), []);
  return log.entries.filter((entry) => {
    const one = exercise(entry.id);
    return one && !hurt.has(entry.id) && !(log.pains.length && refusal(one, new Set(one.needs), limits));
  });
}

/**
 * How strong every muscle is, going by what was done in two workouts at least. That way a number typed wrong gives
 * nobody a division, and neither does a single good day. Resting takes nothing away.
 */
export function rankOf(athlete: Athlete | null, weights: Weight[], logs: Log[], today: string): Rank {
  const sex = athlete && fact(athlete, "sex");
  const body = bodyOn(athlete, weights);
  const who = (day: string): Who => ({ sex: sex === "Male" || sex === "Female" ? sex : null, kg: body(day) });
  const now = who(today);

  type Best = Feat & { day: string; high: number };
  /** For each muscle, the best of each day. */
  const all = new Map<Muscle, Map<string, Best>>();
  for (const log of logs) {
    // Nobody trained tomorrow.
    if (log.day > addDays(today, 1)) continue;
    const then = who(log.day);
    for (const entry of counted(log)) {
      for (const set of entry.sets) {
        const high = altitude(entry.id, set.kg, set.reps, then);
        if (high === null) continue;
        for (const muscle of countsFor(entry.id)) {
          const days = all.get(muscle) ?? new Map<string, Best>();
          if (high > (days.get(log.day)?.high ?? -1)) days.set(log.day, { exercise: entry.id, kg: set.kg, reps: set.reps, day: log.day, high });
          all.set(muscle, days);
        }
      }
    }
  }

  const pains = logs.filter((log) => log.day >= addDays(today, -PAIN_DAYS)).flatMap((log) => log.pains.map((pain) => pain.place));
  const limits = athlete && limitsFor(athlete, pains);
  const doctor = !!athlete && needsDoctor(athlete);
  const equipment = athlete ? equipmentOf(athlete) : new Set<string>();
  const may = (id: string) => !doctor && !!limits && refusal(exercise(id)!, new Set(exercise(id)!.needs), limits) === null;
  const has = (id: string) => exercise(id)!.needs.every((need) => equipment.has(need));

  const highs: number[] = [];
  const muscles = MUSCLES.map((muscle): MuscleRank => {
    const days = [...(all.get(muscle)?.values() ?? [])].sort((a, b) => b.high - a.high || a.day.localeCompare(b.day));
    const done = [...new Set(days.map((one) => one.exercise))];
    const hurts = done.length > 0 && !done.some(may);
    // The level that was reached twice is the second best day.
    const sure = days[1];
    if (!sure) return { muscle, standing: null, by: null, next: null, once: days.length === 1, hurts };
    highs.push(sure.high);
    const next = nextStep(sure.high);
    // By the exercise it came from, or else by another one of theirs that they may do.
    const by = days.find((one) => one.exercise === sure.exercise && may(one.exercise) && has(one.exercise)) ?? days.find((one) => may(one.exercise) && has(one.exercise));
    const { high: _, ...feat } = sure;
    return { muscle, standing: standing(sure.high), by: feat, next: next === null || !by ? null : goal(by.exercise, next, by.reps, now), once: false, hurts };
  });

  highs.sort((a, b) => b - a);
  const high = highs.length >= ENOUGH ? highs.slice(0, ENOUGH).reduce((a, b) => a + b) / ENOUGH : null;
  return {
    high, trained: logs.reduce((last, log) => (log.day > last && log.day <= addDays(today, 1) ? log.day : last), ""),
    overall: high === null ? null : standing(high), missing: Math.max(0, ENOUGH - highs.length), muscles, marks: marks(now),
  };
}

/** What is kept to put people in order. Everything else is worked out of the workouts every time. */
export class Ranks {
  constructor(private readonly db: Database) {
    db.run("CREATE TABLE IF NOT EXISTS rank (person TEXT PRIMARY KEY, shown INTEGER NOT NULL DEFAULT 0, high REAL, trained TEXT NOT NULL DEFAULT '')");
  }

  save(person: string, { high, trained }: Pick<Rank, "high" | "trained">) {
    this.db.query("INSERT INTO rank (person, high, trained) VALUES (?, ?, ?) ON CONFLICT (person) DO UPDATE SET high = excluded.high, trained = excluded.trained").run(person, high, trained);
  }

  show(person: string, shown: boolean) {
    this.db.query("INSERT INTO rank (person, shown) VALUES (?, ?) ON CONFLICT (person) DO UPDATE SET shown = excluded.shown").run(person, shown ? 1 : 0);
  }

  shown(person: string): boolean {
    return !!this.db.query<{ shown: number }, [string]>("SELECT shown FROM rank WHERE person = ?").get(person)?.shown;
  }

  /** Everybody who wants to be seen and still trains, the strongest first. */
  order(since: string): { person: string; high: number }[] {
    return this.db.query<{ person: string; high: number }, [string]>("SELECT person, high FROM rank WHERE shown = 1 AND high IS NOT NULL AND trained >= ? ORDER BY high DESC, trained DESC, person").all(since);
  }
}

type Env = { Variables: { person: string } };
export const AMONG = ["everyone", "following", "gym"] as const;

/** Works it out again and keeps what the board needs of it. */
export function rerank(store: Store, person: string, now: Date): Rank {
  const athlete = store.athlete(person);
  const rank = rankOf(athlete, store.weights(person), store.logs(person), localTime(now, athlete?.zone ?? "UTC").day);
  store.ranks.save(person, rank);
  return rank;
}

export function ranking(store: Store, now: () => Date) {
  const app = new Hono<Env>();
  const { profiles } = store.social;

  app.get("/", (c) => {
    const { person } = c.var;
    const { high: _, trained: __, ...rank } = rerank(store, person, now());
    return c.json({ ...rank, shown: store.ranks.shown(person) && profiles.on(person) });
  });

  /** Being on the board is a choice of its own, and it takes the profile that others see. */
  app.put("/shown", async (c) => {
    const sent = z.object({ shown: z.boolean() }).safeParse(await c.req.json().catch(() => null));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    if (sent.data.shown && !profiles.on(c.var.person)) return c.json({ error: "off" }, 409);
    store.ranks.show(c.var.person, sent.data.shown);
    return c.json({ ok: true });
  });

  /**
   * Who is above whom, and no number behind it. As in the feed, only whoever has a profile sees the others, and nobody
   * sees who hid, blocked them or was blocked.
   */
  app.get("/board", (c) => {
    const me = c.var.person;
    const among = z.enum(AMONG).safeParse(c.req.query("among") ?? "everyone");
    if (!among.success) return c.json({ error: "bad_request" }, 400);
    if (!profiles.on(me)) return c.json({ error: "off" }, 409);
    const order = store.ranks.order(addDays(now().toISOString().slice(0, 10), -GONE_DAYS));
    const cards = profiles.cards(me, order.map(({ person }) => person));
    const gym = profiles.of(me)!.gym;
    const near = (person: string) => person === me || among.data === "everyone" ||
      (among.data === "following" ? profiles.tie(me, person).follows : !!gym && profiles.gymId(person) === gym);
    const people = order.filter(({ person }) => cards.has(person) && near(person)).map(({ person, high }, at) => {
      const { division, step } = standing(high);
      return { place: at + 1, ...cards.get(person)!, division, step, me: person === me };
    });
    return c.json({ count: people.length, gym: profiles.gymId(me) !== null, people: people.filter((one) => one.place <= MOST_SHOWN || one.me) });
  });

  return app;
}

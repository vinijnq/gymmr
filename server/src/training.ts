import { readFileSync } from "node:fs";
import { join } from "node:path";
import { Hono } from "hono";
import { streamSSE } from "hono/streaming";
import { z } from "zod";
import { exercise } from "./catalog";
import type { Coach } from "./coach";
import { addDays, Athlete, localTime, Log } from "./data";
import type { Quota } from "./quota";
import type { Store } from "./store";

type Env = { Variables: { person: string } };

/** Under a minute, which is when phones and proxies give up on a silent connection. */
const HEARTBEAT_MS = 15_000;
/** What the phone gets back: enough for its history and to put a new phone where the old one was. */
const HISTORY_DAYS = 120;

/**
 * The plan, the workouts and the profile behind them. Everything here is about whoever the session says it
 * is: no path or body names a person, so nobody can ask for somebody else.
 */
export function training(store: Store, coach: Coach, plans: Quota, forget: (person: string) => void) {
  const app = new Hono<Env>();

  app.get("/", (c) => {
    const { person } = c.var;
    const athlete = store.athlete(person);
    const since = addDays(localTime(new Date(), athlete?.zone ?? "UTC").day, -HISTORY_DAYS);
    return c.json({
      athlete, months: store.months(person).slice(0, 13), logs: store.logs(person, since), muscles: store.muscles(person),
      making: coach.job(person) !== undefined,
    });
  });

  app.put("/athlete", async (c) => {
    const athlete = Athlete.safeParse(await c.req.json().catch(() => null));
    if (!athlete.success) return c.json({ error: "bad_request" }, 400);
    store.saveAthlete(c.var.person, athlete.data);
    return c.json({ ok: true });
  });

  app.post("/logs", async (c) => {
    const sent = z.object({ logs: z.array(Log).min(1).max(50) }).safeParse(await c.req.json().catch(() => null));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    // A newer app may know exercises that this server does not. The rest of the workout still counts.
    const logs = sent.data.logs.map((log) => ({ ...log, entries: log.entries.filter((entry) => exercise(entry.id)) }));
    coach.record(c.var.person, logs);
    return c.json({ ok: true });
  });

  /** Makes the next month, telling how far it got. With one already on the way, tells about that one. */
  app.post("/month", (c) => {
    const { person } = c.var;
    const missing = coach.missing(person);
    if (missing) return c.json({ error: missing }, 409);
    let job = coach.job(person);
    if (!job) {
      if (!plans.take(person, 1)) return c.json({ error: "quota" }, 429);
      job = coach.startMonth(person);
    }
    const running = job;
    return streamSSE(c, async (stream) => {
      let gone = false;
      let leave = () => {};
      stream.onAbort(() => {
        gone = true;
        leave();
      });
      const beat = setInterval(() => void stream.write(": still here\n\n"), HEARTBEAT_MS);
      leave = running.follow((step) => {
        if (!gone) void stream.writeSSE({ data: JSON.stringify(step) });
      });
      await running.over;
      clearInterval(beat);
      leave();
    });
  });

  app.delete("/", (c) => {
    coach.erase(c.var.person);
    forget(c.var.person);
    return c.json({ ok: true });
  });

  return app;
}

/**
 * The moving drawings, which `art/animate.py` makes while the image is built. RepDB lets us use them inside
 * the app and not hand them out, so they are only for whoever is signed in.
 */
export function sprites(folder: string) {
  let counts: Record<string, number> = {};
  try {
    counts = JSON.parse(readFileSync(join(folder, "sprites.json"), "utf8"));
  } catch {
    console.warn("There are no exercise animations here. The app shows pictures of the equipment instead.");
  }
  const app = new Hono<Env>();
  app.get("/", (c) => c.json({ sprites: counts }));
  app.get("/:file{[a-z0-9-]+\\.png}", async (c) => {
    const id = c.req.param("file").slice(0, -4);
    // Only names on the list reach the disk.
    if (!Object.hasOwn(counts, id)) return c.json({ error: "not_found" }, 404);
    return c.body(await Bun.file(join(folder, `${id}.png`)).arrayBuffer(), 200, {
      "content-type": "image/png", "cache-control": "private, max-age=604800", "x-frames": String(counts[id]),
    });
  });
  return app;
}

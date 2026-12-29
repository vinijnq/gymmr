import { readFileSync } from "node:fs";
import { join } from "node:path";
import { Hono } from "hono";
import { z } from "zod";
import { exercise } from "./catalog";
import type { Coach } from "./coach";
import { addDays, Athlete, localTime, Log } from "./data";
import { live } from "./job";
import { Edit } from "./edit";
import type { Quota } from "./quota";
import { Change } from "./rearrange";
import type { Store } from "./store";

type Env = { Variables: { person: string } };

/** What the phone gets back: a year of each exercise for its history and to put a new phone where the old one was. */
const HISTORY_DAYS = 400;

/**
 * The plan, the workouts and the profile behind them. Everything here is about whoever the session says it
 * is: no path or body names a person, so nobody can ask for somebody else.
 */
export function training(store: Store, coach: Coach, plans: Quota, others: { changed: (person: string, athlete: Athlete) => void; recorded: (person: string) => void; erase: (person: string) => void }) {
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
    others.changed(c.var.person, athlete.data);
    return c.json({ ok: true });
  });

  app.post("/logs", async (c) => {
    const sent = z.object({ logs: z.array(Log).min(1).max(50) }).safeParse(await c.req.json().catch(() => null));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    // A newer app may know exercises that this server does not. The rest of the workout still counts.
    const logs = sent.data.logs.map((log) => ({ ...log, entries: log.entries.filter((entry) => exercise(entry.id)) }));
    coach.record(c.var.person, logs);
    store.social.corrected(c.var.person, logs, () => store.logs(c.var.person));
    others.recorded(c.var.person);
    return c.json({ ok: true });
  });

  /** One change to the plan. What cannot be done comes back in words for the AI on the phone. */
  app.post("/edit", async (c) => {
    const change = Edit.safeParse(await c.req.json().catch(() => null));
    if (!change.success) {
      // Mostly a number that makes no sense, which the AI can put right once it knows which.
      const wrong = change.error.issues.slice(0, 5).map((issue) => `${issue.path.slice(1).join(".")}: ${issue.message}`);
      return c.json({ error: "refused", message: `Tem valor que não serve. ${wrong.join("; ")}` }, 409);
    }
    const result = coach.edit(c.var.person, change.data);
    if (typeof result === "string") return c.json({ error: result }, 409);
    return "error" in result ? c.json(result, 409) : c.json(result);
  });

  /** The same for phones from before `/edit`. */
  app.post("/week", async (c) => {
    const change = Change.safeParse(await c.req.json().catch(() => null));
    if (!change.success) return c.json({ error: "bad_request" }, 400);
    const result = coach.change(c.var.person, change.data);
    return typeof result === "string" ? c.json({ error: result }, 409) : c.json(result);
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
    return live(c, job);
  });

  app.delete("/", (c) => {
    others.erase(c.var.person);
    return c.json({ ok: true });
  });

  return app;
}

/**
 * The moving drawings, which `art/animate.py` makes while the image is built. RepDB lets us use them inside
 * the app and not hand them out, so they are only for whoever is signed in. The site has the few that its phones
 * show, see `SHOWN` in `shown.ts`.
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

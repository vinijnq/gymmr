import type { Config } from "./config";
import { addDays, bodyWeight, daysBetween, equipmentOf, localTime, type Log, type Month, mondayOf, needsDoctor, weekday } from "./data";
import { evolution, muscleWeek } from "./numbers";
import { adjustWeek, type Facts, firstMonday, makeMonth, type Progress, reviewMonth, WEEKS } from "./planner";
import type { Store } from "./store";

type Step = Parameters<Progress>[0] | { step: "done" } | { step: "error"; error: string };

/** A plan being made. The phone may hang up and come back, and it goes on by itself. */
class Job {
  readonly stop = new AbortController();
  readonly steps: Step[] = [];
  private readonly listeners = new Set<(step: Step) => void>();
  over: Promise<void> = Promise.resolve();

  tell(step: Step) {
    this.steps.push(step);
    for (const listener of this.listeners) listener(step);
  }

  /** Whether somebody is looking at it being made. */
  get watched() {
    return this.listeners.size > 0;
  }

  /** Gets everything so far and whatever comes next, until the returned function is called. */
  follow(listener: (step: Step) => void): () => void {
    this.steps.forEach(listener);
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }
}

/** The hour of Sunday, where the person is, when the week is read. Late enough for a workout on that day to count. */
const SUNDAY_HOUR = 20;
/** After this long without a workout there is nothing to read, so nothing is spent on it until the person is back. */
const GONE_DAYS = 14;
const RETRY_MS = 60 * 60_000;
const TRIES = 6;

/** Makes the plans: when somebody asks, and by itself every Sunday. One at a time for each person. */
export class Coach {
  private readonly jobs = new Map<string, Job>();
  private readonly failed = new Map<string, { week: string; tries: number; next: number }>();

  constructor(
    private readonly config: Config,
    private readonly store: Store,
    private readonly notify: (person: string, title: string, body: string) => Promise<unknown>,
    private readonly now = () => new Date(),
  ) {}

  job = (person: string) => this.jobs.get(person);

  /** What is missing before there can be a plan, or null. */
  missing(person: string): "no_profile" | "no_gym" | "needs_doctor" | null {
    const athlete = this.store.athlete(person);
    if (!athlete) return "no_profile";
    if (!athlete.gym.saved || !equipmentOf(athlete).size) return "no_gym";
    return needsDoctor(athlete) ? "needs_doctor" : null;
  }

  private facts(person: string, today: string): Facts {
    return {
      athlete: this.store.athlete(person)!, today, months: this.store.months(person),
      logs: this.store.logs(person, addDays(today, -180)), muscles: this.store.muscles(person),
    };
  }

  /** Saves workouts and counts every muscle again for the weeks they are in. */
  record(person: string, logs: Log[]) {
    for (const log of logs) this.store.saveLog(person, log);
    const athlete = this.store.athlete(person);
    const body = athlete ? bodyWeight(athlete) : 70;
    for (const week of new Set(logs.map((log) => log.week))) {
      const all = this.store.logs(person, addDays(week, -1)).filter((log) => log.week === week);
      this.store.saveMuscles(person, week, muscleWeek(all, body));
    }
  }

  private run(person: string, make: (job: Job) => Promise<void>): Job {
    const running = this.jobs.get(person);
    if (running) return running;
    const job = new Job();
    this.jobs.set(person, job);
    job.over = make(job)
      .then(() => job.tell({ step: "done" }))
      .catch((error: unknown) => {
        // The message may carry what the AI or the person said, so only its kind is logged.
        if (!job.stop.signal.aborted) console.error(`plan failed: ${error instanceof Error && /^mistral|^the plan/.test(error.message) ? error.message : (error as Error)?.name}`);
        job.tell({ step: "error", error: "upstream" });
      })
      .finally(() => {
        if (this.jobs.get(person) === job) this.jobs.delete(person);
      });
    return job;
  }

  /** Makes the next month, starting now. A month that has not been trained yet is replaced instead of closed. */
  startMonth(person: string): Job {
    const athlete = this.store.athlete(person)!;
    const { day } = localTime(this.now(), athlete.zone);
    return this.run(person, async (job) => {
      await this.month(person, firstMonday(athlete, day), day, job);
      if (!job.watched) await this.notify(person, "Teu mês tá pronto", "Terminei de montar teu treino. Vem ver.").catch(() => {});
    });
  }

  private async month(person: string, start: string, today: string, job: Job) {
    const facts = this.facts(person, today);
    const last = facts.months[0];
    if (last && !last.review) {
      if (facts.logs.some((log) => log.week >= last.start && log.week < addDays(last.start, WEEKS * 7))) await this.close(person, facts, last, start, job.stop.signal);
      else facts.months = facts.months.slice(1);
    }
    const month = await makeMonth(this.config, facts, start, (step) => job.tell(step), job.stop.signal);
    // Erasing aborts first, so nothing is written for somebody who left.
    job.stop.signal.throwIfAborted();
    this.store.saveMonth(person, month);
    this.store.markPlanned(person, start);
  }

  /** Works out how each muscle did, has the AI put it in words and keeps both. */
  private async close(person: string, facts: Facts, month: Month, next: string, signal: AbortSignal) {
    const muscles = evolution(
      facts.logs.filter((log) => log.week < addDays(month.start, WEEKS * 7)),
      facts.muscles.filter((week) => week.week < addDays(month.start, WEEKS * 7)),
      month.start, addDays(month.start, -WEEKS * 7), bodyWeight(facts.athlete),
    );
    const logs = facts.logs.filter((log) => log.week >= month.start && log.week < addDays(month.start, WEEKS * 7));
    const text = await reviewMonth(this.config, facts, month, muscles, signal);
    signal.throwIfAborted();
    month.review = {
      text, muscles, done: logs.filter((log) => log.end !== "Stopped").length,
      // Somebody may ask for a new month before this one is over.
      planned: month.weeks.filter((week) => week.start < next).flatMap((week) => week.workouts).length,
    };
    this.store.saveMonth(person, month);
  }

  /** Looks for people whose week is over. Called every few minutes, and catches up after being down. */
  async tick() {
    for (const { person, planned } of this.store.people()) {
      const athlete = this.store.athlete(person);
      if (!athlete || !planned || this.jobs.has(person) || this.missing(person)) continue;
      const { day, hour } = localTime(this.now(), athlete.zone);
      // The Monday of the week that should be ready by now.
      const due = weekday(day) === 6 && hour >= SUNDAY_HOUR ? addDays(day, 1) : mondayOf(day);
      if (planned >= due) continue;
      const failed = this.failed.get(person);
      if (failed?.week === due && (failed.tries >= TRIES || failed.next > this.now().getTime())) continue;
      if (!this.store.logs(person, addDays(day, -GONE_DAYS)).length) continue;

      const job = this.run(person, (job) => this.sunday(person, due, day, job));
      await job.over;
      if (job.steps.at(-1)?.step === "error" && !job.stop.signal.aborted) {
        this.failed.set(person, { week: due, tries: (failed?.week === due ? failed.tries : 0) + 1, next: this.now().getTime() + RETRY_MS });
      } else this.failed.delete(person);
    }
  }

  private async sunday(person: string, due: string, today: string, job: Job) {
    const facts = this.facts(person, today);
    const month = facts.months[0];
    if (!month) return;
    const index = daysBetween(month.start, due) / 7;
    if (index >= WEEKS) {
      await this.month(person, due, today, job);
      await this.notify(person, "Mês fechado", "Teu mês novo tá pronto. Vem ver o que evoluiu.").catch(() => {});
      return;
    }
    // Too late to change a week somebody already started.
    if (index >= 1 && !facts.logs.some((log) => log.week === due)) {
      const week = await adjustWeek(this.config, facts, month, index, job.stop.signal);
      job.stop.signal.throwIfAborted();
      month.weeks[index] = week;
      this.store.saveMonth(person, month);
      await this.notify(person, "Semana nova", "Li tua semana e ajustei a próxima. Dá uma olhada.").catch(() => {});
      job.stop.signal.throwIfAborted();
    }
    this.store.markPlanned(person, due);
  }

  /** Stops whatever is being made for somebody and forgets all about them. */
  erase(person: string) {
    this.jobs.get(person)?.stop.abort();
    this.jobs.delete(person);
    this.failed.delete(person);
    this.store.erase(person);
  }
}

import type { Who } from "./accounts";
import { type Ai, AiError, nameOf, troubleOf } from "./ai";
import { addDays, daysBetween, equipmentOf, localTime, type Log, type Month, mondayOf, needsDoctor, NOTICE, weekday } from "./data";
import { off } from "./health";
import { type Edit, edit, type Refusal } from "./edit";
import { Job } from "./job";
import { evolution, muscleWeek } from "./numbers";
import { adjustWeek, type Draft, type Facts, firstMonday, makeMonth, noDraft, type Progress, reviewMonth, WEEKS } from "./planner";
import { type Change, rearrange } from "./rearrange";
import type { Store } from "./store";
import { bodyOn } from "./weight";

type Step = Parameters<Progress>[0] | { step: "done" } | { step: "error"; error: string };

type PlanJob = Job<Step>;

/** The hour of Sunday, where the person is, when the week is read. Late enough for a workout on that day to count. */
const SUNDAY_HOUR = 20;
/** After this long without a workout there is nothing to read, so nothing is spent on it until the person is back. */
const GONE_DAYS = 14;
const RETRY_MS = 60 * 60_000;
/** Each one may use up several of the requests there are for a day. */
const TRIES = 3;

/** Makes the plans: when somebody asks, and by itself every Sunday. One at a time for each person. */
export class Coach {
  private readonly jobs = new Map<string, PlanJob>();
  private readonly failed = new Map<string, { week: string; tries: number; next: number }>();
  /** Months that stopped halfway. Asking again goes on from there, since each one takes minutes and several requests. */
  private readonly drafts = new Map<string, Draft>();
  /** When the AI is back, if it said so. */
  private back = 0;

  constructor(
    private readonly ai: Ai,
    private readonly store: Store,
    private readonly notify: (person: string, title: string, body: string) => Promise<unknown>,
    private readonly now = () => new Date(),
    /** Whether somebody may still use the app. */
    private readonly open: (who: Who) => boolean = () => true,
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
    const athlete = this.store.athlete(person)!;
    const diet = this.store.diet(person);
    return {
      athlete, weights: this.store.weights(person), numbersOff: off(athlete, diet) !== undefined, phase: diet.goals?.fase, today, months: this.store.months(person),
      logs: this.store.logs(person, addDays(today, -180)), muscles: this.store.muscles(person),
    };
  }

  /** Why nothing about the plan may change right now, or what there is to change it by. */
  private editing(person: string): Facts | string {
    const missing = this.missing(person);
    if (missing) return missing;
    if (this.jobs.has(person)) return "making";
    const athlete = this.store.athlete(person)!;
    if (athlete.notice < NOTICE) return "notice";
    return this.facts(person, localTime(this.now(), athlete.zone).day);
  }

  /** One step of the coach on the phone. Synchronous, like [change]. */
  edit(person: string, change: Edit): Month | Refusal | string {
    const facts = this.editing(person);
    if (typeof facts === "string") return facts;
    const undoing = change.step.do === "undo";
    const month = facts.months.find((one) => one.id === change.month);
    const before = JSON.stringify(month);
    const result = edit(facts, change, undoing && month ? this.store.monthBefore(person, month.number) : undefined);
    if ("error" in result) return result;
    this.drafts.delete(person);
    if (undoing) this.store.undoMonth(person, result);
    else if (JSON.stringify(result) !== before) this.store.editMonth(person, result, change.turn, before);
    return result;
  }

  /** For phones from before [edit]. Synchronous with respect to logging, erasure and the Sunday job. */
  change(person: string, change: Change): Month | string {
    const facts = this.editing(person);
    if (typeof facts === "string") return facts;
    const result = rearrange(facts, change);
    if (typeof result !== "string") {
      this.drafts.delete(person);
      this.store.saveMonth(person, result);
    }
    return result;
  }

  /** Saves workouts and counts every muscle again for the weeks they are in. */
  record(person: string, logs: Log[]) {
    for (const log of logs) this.store.saveLog(person, log);
    const body = bodyOn(this.store.athlete(person), this.store.weights(person));
    for (const week of new Set(logs.map((log) => log.week))) {
      const all = this.store.logs(person, addDays(week, -1)).filter((log) => log.week === week);
      this.store.saveMuscles(person, week, muscleWeek(all, body));
    }
  }

  private run(person: string, make: (job: PlanJob) => Promise<void>): PlanJob {
    const running = this.jobs.get(person);
    if (running) return running;
    const job = new Job<Step>();
    this.jobs.set(person, job);
    job.over = make(job)
      .then(() => job.tell({ step: "done" }))
      .catch((error: unknown) => {
        // The message may carry what the AI or the person said, so only its kind is logged.
        if (!job.stop.signal.aborted) console.error(`plan failed: ${error instanceof Error && /^the plan/.test(error.message) ? error.message : nameOf(error)}`);
        if (error instanceof AiError && error.until) this.back = error.until;
        job.tell({ step: "error", error: troubleOf(error) });
      })
      .finally(() => {
        if (this.jobs.get(person) === job) this.jobs.delete(person);
      });
    return job;
  }

  /** Makes the next month, starting now. A month that has not been trained yet is replaced instead of closed. */
  startMonth(person: string): PlanJob {
    const athlete = this.store.athlete(person)!;
    const { day } = localTime(this.now(), athlete.zone);
    return this.run(person, async (job) => {
      await this.month(person, day, job);
      if (!job.watched) await this.notify(person, "Plano de treino disponível", "Confira os treinos das próximas quatro semanas.").catch(() => {});
    });
  }

  private async month(person: string, today: string, job: PlanJob, due?: string) {
    const facts = this.facts(person, today);
    const last = facts.months[0];
    const trained = last && facts.logs.some((log) => log.week >= last.start && log.week < addDays(last.start, WEEKS * 7));
    if (last && !last.review && !trained) facts.months = facts.months.slice(1);
    const start = due ?? firstMonday(facts.athlete, today, facts.months.length === 0);
    if (last && !last.review && trained) await this.close(person, facts, last, start, job.stop.signal);
    const draft = this.drafts.get(person) ?? noDraft();
    this.drafts.set(person, draft);
    const month = await makeMonth(this.ai, facts, start, (step) => job.tell(step), job.stop.signal, draft);
    // Erasing aborts first, so nothing is written for somebody who left.
    job.stop.signal.throwIfAborted();
    this.drafts.delete(person);
    this.store.saveMonth(person, month);
    this.store.markPlanned(person, start);
  }

  /** Works out how each muscle did, has the AI put it in words and keeps both. */
  private async close(person: string, facts: Facts, month: Month, next: string, signal: AbortSignal) {
    const muscles = evolution(
      facts.logs.filter((log) => log.week < addDays(month.start, WEEKS * 7)),
      facts.muscles.filter((week) => week.week !== month.adaptation?.start && week.week < addDays(month.start, WEEKS * 7)),
      month.start, addDays(month.start, -WEEKS * 7), bodyOn(facts.athlete, facts.weights),
    );
    const logs = facts.logs.filter((log) => log.week >= month.start && log.week < addDays(month.start, WEEKS * 7));
    const text = await reviewMonth(this.ai, facts, month, muscles, signal);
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
    for (const { person, planned, email } of this.store.people()) {
      // Nothing is spent on whoever left. Without an account noted, it is somebody from before there was more than one way in.
      if (!this.open({ person, email: email ?? "" })) continue;
      const athlete = this.store.athlete(person);
      if (!athlete || !planned || this.jobs.has(person) || this.missing(person)) continue;
      // Nobody is here to ask, so it only goes on for whoever said yes to where the data goes now.
      if (athlete.notice < NOTICE) continue;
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
        this.failed.set(person, { week: due, tries: (failed?.week === due ? failed.tries : 0) + 1, next: Math.max(this.now().getTime() + RETRY_MS, this.back) });
      } else this.failed.delete(person);
    }
  }

  private async sunday(person: string, due: string, today: string, job: PlanJob) {
    const facts = this.facts(person, today);
    const month = facts.months[0];
    if (!month) return;
    const index = daysBetween(month.start, due) / 7;
    if (index >= WEEKS) {
      await this.month(person, today, job, due);
      await this.notify(person, "Mês fechado", "Veja o resumo do mês e o novo plano de treino.").catch(() => {});
      return;
    }
    // Too late to change a week somebody already started.
    if (index >= 1 && !facts.logs.some((log) => log.week === due)) {
      const week = await adjustWeek(this.ai, facts, month, index, job.stop.signal);
      job.stop.signal.throwIfAborted();
      month.weeks[index] = week;
      this.store.saveMonth(person, month);
      await this.notify(person, "Semana nova", "O treino da próxima semana foi ajustado com base nos últimos registros.").catch(() => {});
      job.stop.signal.throwIfAborted();
    }
    this.store.markPlanned(person, due);
  }

  /** Stops whatever is being made for somebody and forgets all about them. */
  stop(person: string) {
    this.jobs.get(person)?.stop.abort();
    this.jobs.delete(person);
    this.failed.delete(person);
    this.drafts.delete(person);
  }

  erase(person: string) {
    this.stop(person);
    this.store.erase(person);
  }
}

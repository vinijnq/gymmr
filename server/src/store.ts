import { Database } from "bun:sqlite";
import { chmodSync, mkdirSync } from "node:fs";
import { dirname } from "node:path";
import { Accounts } from "./accounts";
import type { Entry, Weight } from "../food/ferramentas/ferramentas";
import type { Athlete, Log, Month } from "./data";
import { Gyms } from "./gyms";
import type { Diet } from "./health";
import type { MuscleWeek } from "./numbers";
import { Previews } from "./preview";
import { Ranks } from "./rank";
import type { Audience } from "./profile";
import { Social } from "./social";

/** Where the things of a person are. Erasing goes through all of them. */
const OWN = ["athlete", "month", "workout", "muscle_week", "weight", "meal", "diet", "month_before", "rank"] as const;

/** How many changes to a plan can be taken back. */
const MOST_BEFORE = 40;

/**
 * What each account has here: profile, gym, plans, workouts, how every muscle has been doing, weight, meals and
 * diet. It is about people's health, so every question to the database names whose it is, nothing of it is ever logged, and
 * erasing leaves nothing behind.
 */
export class Store {
  private readonly db: Database;
  readonly accounts: Accounts;
  readonly gyms: Gyms;
  readonly previews: Previews;
  readonly social: Social;
  readonly ranks: Ranks;
  /** Set by the app out of its configuration. */
  audience: Audience = "everyone";

  constructor(file: string) {
    if (file !== ":memory:") mkdirSync(dirname(file), { recursive: true });
    this.db = new Database(file, { create: true, strict: true });
    if (file !== ":memory:") chmodSync(file, 0o600);
    // `secure_delete` writes over what is erased, instead of only forgetting where it was.
    this.db.run("PRAGMA journal_mode = WAL");
    this.db.run("PRAGMA secure_delete = ON");
    this.db.run(`CREATE TABLE IF NOT EXISTS athlete (person TEXT PRIMARY KEY, body TEXT NOT NULL, planned TEXT NOT NULL DEFAULT '')`);
    this.db.run(`CREATE TABLE IF NOT EXISTS month (person TEXT NOT NULL, number INTEGER NOT NULL, body TEXT NOT NULL, PRIMARY KEY (person, number))`);
    // How a month was before each time the coach on the phone changed it, to take that back.
    this.db.run(`CREATE TABLE IF NOT EXISTS month_before (id INTEGER PRIMARY KEY, person TEXT NOT NULL, number INTEGER NOT NULL, turn TEXT NOT NULL, body TEXT NOT NULL)`);
    this.db.run(`CREATE TABLE IF NOT EXISTS workout (person TEXT NOT NULL, id TEXT NOT NULL, week TEXT NOT NULL, day TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY (person, id))`);
    this.db.run(`CREATE TABLE IF NOT EXISTS muscle_week (
      person TEXT NOT NULL, week TEXT NOT NULL, muscle TEXT NOT NULL, sets REAL NOT NULL, volume REAL NOT NULL,
      exercise TEXT, best REAL, PRIMARY KEY (person, week, muscle))`);
    this.db.run(`CREATE TABLE IF NOT EXISTS weight (person TEXT NOT NULL, day TEXT NOT NULL, kg REAL NOT NULL, PRIMARY KEY (person, day))`);
    this.db.run(`CREATE TABLE IF NOT EXISTS meal (person TEXT NOT NULL, id TEXT NOT NULL, day TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY (person, id))`);
    this.db.run(`CREATE TABLE IF NOT EXISTS diet (person TEXT PRIMARY KEY, body TEXT NOT NULL)`);
    this.db.run(`CREATE TABLE IF NOT EXISTS contact (
      email TEXT NOT NULL, audience TEXT NOT NULL, name TEXT NOT NULL, gym TEXT, created TEXT NOT NULL,
      PRIMARY KEY (email, audience))`);
    // Whose account it is, for the plans that are made with nobody there to ask. Files from before did not say.
    if (!this.db.query("SELECT 1 FROM pragma_table_info('athlete') WHERE name = 'email'").get()) {
      this.db.run("ALTER TABLE athlete ADD COLUMN email TEXT NOT NULL DEFAULT ''");
    }
    this.accounts = new Accounts(this.db);
    this.gyms = new Gyms(this.db);
    this.previews = new Previews(this.db);
    this.ranks = new Ranks(this.db);
    this.social = new Social(this.db, () => this.audience);
  }

  saveContact(audience: string, name: string, email: string, gym: string | null) {
    this.db.query("INSERT OR IGNORE INTO contact (email, audience, name, gym, created) VALUES (?, ?, ?, ?, ?)")
      .run(email, audience, name, gym, new Date().toISOString());
  }

  /** The newest first. */
  contacts(): { created: string; audience: "academia" | "aluno"; name: string; gym: string | null; email: string }[] {
    return this.db.query<ReturnType<Store["contacts"]>[number], []>("SELECT created, audience, name, gym, email FROM contact ORDER BY created DESC").all();
  }

  athlete(person: string): Athlete | null {
    const row = this.db.query<{ body: string }, [string]>("SELECT body FROM athlete WHERE person = ?").get(person);
    return row && JSON.parse(row.body);
  }

  saveAthlete(person: string, athlete: Athlete) {
    this.db.query("INSERT INTO athlete (person, body) VALUES (?, ?) ON CONFLICT (person) DO UPDATE SET body = excluded.body").run(person, JSON.stringify(athlete));
  }

  /** Everybody with a profile, and the Monday of the last week that was planned for them. */
  people(): { person: string; planned: string; email: string }[] {
    return this.db.query<{ person: string; planned: string; email: string }, []>("SELECT person, planned, email FROM athlete").all();
  }

  /** Notes the account of somebody who has a profile here. */
  knownAs(person: string, email: string) {
    this.db.query("UPDATE athlete SET email = ? WHERE person = ? AND email <> ?").run(email, person, email);
  }

  markPlanned(person: string, week: string) {
    this.db.query("UPDATE athlete SET planned = ? WHERE person = ?").run(week, person);
  }

  /** The newest first. */
  months(person: string): Month[] {
    return this.db.query<{ body: string }, [string]>("SELECT body FROM month WHERE person = ? ORDER BY number DESC").all(person).map((row) => JSON.parse(row.body));
  }

  /** A month that was planned again. There is no going back to before that. */
  saveMonth(person: string, month: Month) {
    this.db.transaction(() => {
      this.putMonth(person, month);
      this.db.query("DELETE FROM month_before WHERE person = ?").run(person);
    })();
  }

  private putMonth(person: string, month: Month) {
    this.db.query("INSERT INTO month (person, number, body) VALUES (?, ?, ?) ON CONFLICT (person, number) DO UPDATE SET body = excluded.body")
      .run(person, month.number, JSON.stringify(month));
  }

  /** A change to a month, and how it was. @param turn the same for everything one message changed. */
  editMonth(person: string, month: Month, turn: string, before: string) {
    this.db.transaction(() => {
      this.db.query("INSERT INTO month_before (person, number, turn, body) VALUES (?, ?, ?, ?)").run(person, month.number, turn, before);
      this.db.query("DELETE FROM month_before WHERE person = ? AND id NOT IN (SELECT id FROM month_before WHERE person = ? ORDER BY id DESC LIMIT ?)").run(person, person, MOST_BEFORE);
      this.putMonth(person, month);
    })();
  }

  private lastTurn = (person: string, number: number) =>
    this.db.query<{ turn: string }, [string, number]>("SELECT turn FROM month_before WHERE person = ? AND number = ? ORDER BY id DESC LIMIT 1").get(person, number)?.turn;

  /** How a month was before the last message that changed it. */
  monthBefore(person: string, number: number): Month | undefined {
    const turn = this.lastTurn(person, number);
    const row = turn === undefined ? null : this.db.query<{ body: string }, [string, number, string]>("SELECT body FROM month_before WHERE person = ? AND number = ? AND turn = ? ORDER BY id LIMIT 1").get(person, number, turn);
    return row ? JSON.parse(row.body) : undefined;
  }

  /** Saves a month that went back, so that taking back once more goes to what was before that. */
  undoMonth(person: string, month: Month) {
    this.db.transaction(() => {
      const turn = this.lastTurn(person, month.number);
      if (turn !== undefined) this.db.query("DELETE FROM month_before WHERE person = ? AND number = ? AND turn = ?").run(person, month.number, turn);
      this.putMonth(person, month);
    })();
  }

  log(person: string, id: string): Log | null {
    const row = this.db.query<{ body: string }, [string, string]>("SELECT body FROM workout WHERE person = ? AND id = ?").get(person, id);
    return row && JSON.parse(row.body);
  }

  /** From the oldest on. */
  logs(person: string, since = ""): Log[] {
    return this.db.query<{ body: string }, [string, string]>("SELECT body FROM workout WHERE person = ? AND day >= ? ORDER BY day, rowid").all(person, since)
      .map((row) => JSON.parse(row.body));
  }

  /** The days somebody trained, and nothing of what they did. */
  daysTrained(person: string, from: string, to: string): string[] {
    return this.db.query<{ day: string }, [string, string, string]>("SELECT DISTINCT day FROM workout WHERE person = ? AND day BETWEEN ? AND ? ORDER BY day").all(person, from, to)
      .map(({ day }) => day);
  }

  /** Saving the same workout again replaces it, so the phone may send it as often as it takes. */
  saveLog(person: string, log: Log) {
    this.db.query(`INSERT INTO workout (person, id, week, day, body) VALUES (?, ?, ?, ?, ?)
      ON CONFLICT (person, id) DO UPDATE SET week = excluded.week, day = excluded.day, body = excluded.body`)
      .run(person, log.id, log.week, log.day, JSON.stringify(log));
  }

  saveMuscles(person: string, week: string, muscles: MuscleWeek[]) {
    this.db.transaction(() => {
      this.db.query("DELETE FROM muscle_week WHERE person = ? AND week = ?").run(person, week);
      for (const one of muscles) {
        this.db.query("INSERT INTO muscle_week (person, week, muscle, sets, volume, exercise, best) VALUES (?, ?, ?, ?, ?, ?, ?)")
          .run(person, week, one.muscle, one.sets, one.volume, one.exercise, one.best);
      }
    })();
  }

  muscles(person: string): (MuscleWeek & { week: string })[] {
    return this.db.query<MuscleWeek & { week: string }, [string]>(
      "SELECT week, muscle, sets, volume, exercise, best FROM muscle_week WHERE person = ? ORDER BY week, muscle").all(person);
  }

  /** From the oldest on, at most one a day. */
  weights(person: string): Weight[] {
    return this.db.query<Weight, [string]>("SELECT day AS dia, kg FROM weight WHERE person = ? ORDER BY day").all(person);
  }

  /** A day without kilos is a day taken back. Sending the same thing again changes nothing. */
  saveWeights(person: string, weights: { day: string; kg: number | null }[]) {
    this.db.transaction(() => {
      for (const { day, kg } of weights) {
        if (kg === null) this.db.query("DELETE FROM weight WHERE person = ? AND day = ?").run(person, day);
        else this.db.query("INSERT INTO weight (person, day, kg) VALUES (?, ?, ?) ON CONFLICT (person, day) DO UPDATE SET kg = excluded.kg").run(person, day, kg);
      }
    })();
  }

  /** From the oldest day on, and within a day in the order they were written down. */
  meals(person: string, since = ""): Entry[] {
    return this.db.query<{ body: string }, [string, string]>("SELECT body FROM meal WHERE person = ? AND day >= ? ORDER BY day, rowid").all(person, since)
      .map((row) => JSON.parse(row.body));
  }

  saveMeal(person: string, meal: Entry) {
    this.db.query("INSERT INTO meal (person, id, day, body) VALUES (?, ?, ?, ?) ON CONFLICT (person, id) DO UPDATE SET day = excluded.day, body = excluded.body")
      .run(person, meal.id, meal.dia, JSON.stringify(meal));
  }

  dropMeal(person: string, id: string) {
    this.db.query("DELETE FROM meal WHERE person = ? AND id = ?").run(person, id);
  }

  diet(person: string): Diet {
    const row = this.db.query<{ body: string }, [string]>("SELECT body FROM diet WHERE person = ?").get(person);
    return row ? JSON.parse(row.body) : { fullDays: [] };
  }

  saveDiet(person: string, diet: Diet) {
    this.db.query("INSERT INTO diet (person, body) VALUES (?, ?) ON CONFLICT (person) DO UPDATE SET body = excluded.body").run(person, JSON.stringify(diet));
  }

  /** Whether there is anything of theirs to erase. */
  holds(person: string): boolean {
    return this.social.profiles.of(person) !== null || OWN.some((table) => this.db.query(`SELECT 1 FROM ${table} WHERE person = ? LIMIT 1`).get(person) !== null);
  }

  erase(person: string) {
    this.db.transaction(() => {
      for (const table of OWN) this.db.query(`DELETE FROM ${table} WHERE person = ?`).run(person);
      this.social.erase(person);
      this.gyms.forget(person);
    })();
    this.fold();
  }

  /** Everything of theirs that others could see, and nothing of what they trained. */
  eraseSocial(person: string) {
    this.db.transaction(() => {
      this.social.erase(person);
      this.ranks.show(person, false);
    })();
    this.fold();
  }

  private fold() {
    // The log of changes still has what was erased until it is folded in.
    this.db.run("PRAGMA wal_checkpoint(TRUNCATE)");
  }

  close() {
    this.db.close();
  }
}

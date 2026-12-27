import type { Database } from "bun:sqlite";
import { createHash, randomBytes, randomUUID } from "node:crypto";
import type { Config } from "./config";

export type Gym = { id: string; name: string; owner: string; app: boolean };
export type Student = { id: string; email: string; joined: string | null; shares: string | null };
export type Membership = { gym: string; name: string; app: boolean; shares: boolean };
/** Somebody Google vouched for. What people keep goes by `person`, and what they may open by `email`. */
export type Who = { person: string; email: string };

/** Long enough not to be a nuisance, short enough for a computer at a front desk. */
const SESSION_DAYS = 7;
const hashOf = (token: string) => createHash("sha256").update(token).digest("hex");

/** The gyms, who is a student of each, and who is signed in on the site. */
export class Gyms {
  constructor(private readonly db: Database) {
    // `app` says whether the students may use the app, which spends on the AI. It is off until the admin says so.
    db.run(`CREATE TABLE IF NOT EXISTS gym (
      id TEXT PRIMARY KEY, name TEXT NOT NULL, owner TEXT NOT NULL, app INTEGER NOT NULL DEFAULT 0, created TEXT NOT NULL)`);
    // `shares` is the person who agreed to show the gym the days they train, or nothing.
    db.run(`CREATE TABLE IF NOT EXISTS member (
      id TEXT PRIMARY KEY, gym TEXT NOT NULL, email TEXT NOT NULL, added TEXT NOT NULL, joined TEXT, shares TEXT, UNIQUE (gym, email))`);
    db.run("CREATE INDEX IF NOT EXISTS member_email ON member (email)");
    // Only what the token hashes to, so that reading the file signs nobody in.
    db.run("CREATE TABLE IF NOT EXISTS web_session (hash TEXT PRIMARY KEY, person TEXT NOT NULL, email TEXT NOT NULL, until INTEGER NOT NULL)");
  }

  // --- Gyms ---

  all(): (Gym & { students: number; joined: number })[] {
    return this.db.query<Omit<Gym, "app"> & { app: number; students: number; joined: number }, []>(`
      SELECT gym.id, name, owner, app, COUNT(member.id) AS students, COUNT(member.joined) AS joined
      FROM gym LEFT JOIN member ON member.gym = gym.id GROUP BY gym.id ORDER BY name COLLATE NOCASE`).all()
      .map((row) => ({ ...row, app: row.app === 1 }));
  }

  create(name: string, owner: string): string {
    const id = randomUUID();
    this.db.query("INSERT INTO gym (id, name, owner, created) VALUES (?, ?, ?, ?)").run(id, name, owner, new Date().toISOString());
    return id;
  }

  /** Whether there was such a gym. */
  change(id: string, { name, owner, app }: Partial<Omit<Gym, "id">>): boolean {
    return this.db.query("UPDATE gym SET name = COALESCE(?, name), owner = COALESCE(?, owner), app = COALESCE(?, app) WHERE id = ?")
      .run(name ?? null, owner ?? null, app === undefined ? null : Number(app), id).changes > 0;
  }

  owned(email: string): Gym[] {
    return this.db.query<Omit<Gym, "app"> & { app: number }, [string]>("SELECT id, name, owner, app FROM gym WHERE owner = ? ORDER BY name COLLATE NOCASE").all(email)
      .map((row) => ({ ...row, app: row.app === 1 }));
  }

  // --- Students ---

  students(gym: string): Student[] {
    return this.db.query<Student, [string]>("SELECT id, email, joined, shares FROM member WHERE gym = ? ORDER BY email").all(gym);
  }

  /** How many of them were not there yet. */
  enroll(gym: string, emails: string[]): number {
    const add = this.db.query("INSERT OR IGNORE INTO member (id, gym, email, added) VALUES (?, ?, ?, ?)");
    const now = new Date().toISOString();
    return this.db.transaction(() => emails.reduce((total, email) => total + add.run(randomUUID(), gym, email, now).changes, 0))();
  }

  /** Takes somebody off a gym, and with it what they had agreed to. What they trained is theirs and stays. */
  remove(gym: string, id: string): boolean {
    return this.db.query("DELETE FROM member WHERE gym = ? AND id = ?").run(gym, id).changes > 0;
  }

  memberships(email: string): Membership[] {
    return this.db.query<{ gym: string; name: string; app: number; shares: string | null }, [string]>(`
      SELECT gym, name, app, shares FROM member JOIN gym ON gym.id = member.gym WHERE email = ? ORDER BY name COLLATE NOCASE`).all(email)
      .map((row) => ({ ...row, app: row.app === 1, shares: row.shares !== null }));
  }

  opensApp(email: string): boolean {
    return this.db.query("SELECT 1 FROM member JOIN gym ON gym.id = member.gym WHERE email = ? AND app = 1 LIMIT 1").get(email) !== null;
  }

  joined(email: string) {
    this.db.query("UPDATE member SET joined = ? WHERE email = ? AND joined IS NULL").run(new Date().toISOString(), email);
  }

  /** Whether that is a gym of theirs. */
  share(gym: string, { person, email }: Who, on: boolean): boolean {
    return this.db.query("UPDATE member SET shares = ? WHERE gym = ? AND email = ?").run(on ? person : null, gym, email).changes > 0;
  }

  // --- Who is signed in on the site ---

  open({ person, email }: Who, now: number): { token: string; seconds: number } {
    this.db.query("DELETE FROM web_session WHERE until <= ?").run(now);
    const token = randomBytes(32).toString("base64url");
    const seconds = SESSION_DAYS * 86_400;
    this.db.query("INSERT INTO web_session (hash, person, email, until) VALUES (?, ?, ?, ?)").run(hashOf(token), person, email, now + seconds * 1000);
    return { token, seconds };
  }

  who(token: string, now: number): Who | null {
    return this.db.query<Who, [string, number]>("SELECT person, email FROM web_session WHERE hash = ? AND until > ?").get(hashOf(token), now);
  }

  close(token: string) {
    this.db.query("DELETE FROM web_session WHERE hash = ?").run(hashOf(token));
  }

  /** For whoever erased everything. Being on a gym's list is up to the gym. */
  forget(person: string) {
    this.db.query("UPDATE member SET shares = NULL WHERE shares = ?").run(person);
    this.db.query("DELETE FROM web_session WHERE person = ?").run(person);
  }
}

/** What an account may do. It is looked up on every request, so whoever loses a role loses it right there. */
export class Access {
  constructor(private readonly config: Config, private readonly gyms: Gyms) {}

  /** The list only changes on the server. Nothing on the site makes an admin. */
  admin = (email: string) => this.config.ALLOWED_EMAILS.has(email);
  app = (email: string) => this.admin(email) || this.gyms.opensApp(email);
  site = (email: string) => this.admin(email) || this.gyms.owned(email).length > 0 || this.gyms.memberships(email).length > 0;
}

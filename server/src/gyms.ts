import type { Database } from "bun:sqlite";
import { createHash, randomBytes, randomUUID } from "node:crypto";
import type { Who } from "./accounts";

export type Gym = { id: string; name: string; owner: string };
export type Student = { id: string; email: string; joined: string | null; shares: string | null };
/** @param joined whether they said it is their gym. */
export type Membership = { gym: string; name: string; joined: boolean; shares: boolean };

/** Long enough not to be a nuisance, short enough for a computer at a front desk. */
const SESSION_DAYS = 7;
const hashOf = (token: string) => createHash("sha256").update(token).digest("hex");

/** The gyms, who is a student of each, and who is signed in on the site. */
export class Gyms {
  constructor(private readonly db: Database) {
    db.run("CREATE TABLE IF NOT EXISTS gym (id TEXT PRIMARY KEY, name TEXT NOT NULL, owner TEXT NOT NULL, created TEXT NOT NULL)");
    // `joined` is when they said it is their gym, and `declined` that they said it is not. `shares` is the person who
    // agreed to show the gym the days they train, or nothing.
    db.run(`CREATE TABLE IF NOT EXISTS member (
      id TEXT PRIMARY KEY, gym TEXT NOT NULL, email TEXT NOT NULL, added TEXT NOT NULL, joined TEXT, declined INTEGER NOT NULL DEFAULT 0, shares TEXT,
      UNIQUE (gym, email))`);
    db.run("CREATE INDEX IF NOT EXISTS member_email ON member (email)");
    // Only what the token hashes to, so that reading the file signs nobody in.
    db.run("CREATE TABLE IF NOT EXISTS web_session (hash TEXT PRIMARY KEY, person TEXT NOT NULL, email TEXT NOT NULL, until INTEGER NOT NULL)");
  }

  // --- Gyms ---

  all(): (Gym & { students: number; joined: number })[] {
    return this.db.query<Gym & { students: number; joined: number }, []>(`
      SELECT gym.id, name, owner, COUNT(member.id) AS students, COUNT(member.joined) AS joined
      FROM gym LEFT JOIN member ON member.gym = gym.id GROUP BY gym.id ORDER BY name COLLATE NOCASE`).all();
  }

  create(name: string, owner: string): string {
    const id = randomUUID();
    this.db.query("INSERT INTO gym (id, name, owner, created) VALUES (?, ?, ?, ?)").run(id, name, owner, new Date().toISOString());
    return id;
  }

  /** Whether there was such a gym. */
  change(id: string, { name, owner }: Partial<Omit<Gym, "id">>): boolean {
    return this.db.query("UPDATE gym SET name = COALESCE(?, name), owner = COALESCE(?, owner) WHERE id = ?").run(name ?? null, owner ?? null, id).changes > 0;
  }

  owned(email: string): Gym[] {
    return this.db.query<Gym, [string]>("SELECT id, name, owner FROM gym WHERE owner = ? ORDER BY name COLLATE NOCASE").all(email);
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

  /** The gyms that have them on the list, but for those they said are not theirs. */
  memberships(email: string): Membership[] {
    return this.db.query<{ gym: string; name: string; joined: string | null; shares: string | null }, [string]>(`
      SELECT gym, name, joined, shares FROM member JOIN gym ON gym.id = member.gym WHERE email = ? AND NOT declined ORDER BY name COLLATE NOCASE`).all(email)
      .map((row) => ({ ...row, joined: row.joined !== null, shares: row.shares !== null }));
  }

  /**
   * Whether that is a gym of theirs, in their own words. Until they say it is, the gym is told nothing, or anybody could
   * write down an address to find out who uses gymmr. For the same reason it is not told about a no.
   */
  answer(gym: string, email: string, yes: boolean): boolean {
    return this.db.query("UPDATE member SET joined = CASE WHEN ? THEN COALESCE(joined, ?) END, declined = ?, shares = CASE WHEN ? THEN shares END WHERE gym = ? AND email = ?")
      .run(yes, new Date().toISOString(), !yes, yes, gym, email).changes > 0;
  }

  /** Whether that is a gym of theirs. */
  share(gym: string, { person, email }: Who, on: boolean): boolean {
    return this.db.query("UPDATE member SET shares = ? WHERE gym = ? AND email = ? AND joined IS NOT NULL").run(on ? person : null, gym, email).changes > 0;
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

  /** For whoever closed their account. Being on a gym's list is up to the gym, which goes back to being told nothing. */
  leave(email: string) {
    this.db.query("UPDATE member SET joined = NULL, shares = NULL WHERE email = ?").run(email);
  }

  /** For whoever erased everything. */
  forget(person: string) {
    this.db.query("UPDATE member SET shares = NULL WHERE shares = ?").run(person);
    this.db.query("DELETE FROM web_session WHERE person = ?").run(person);
  }
}

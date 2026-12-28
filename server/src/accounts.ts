import { snapshot, version } from "./legal";
import type { Database } from "bun:sqlite";
import type { Config } from "./config";
import type { Gyms } from "./gyms";
import { planOf } from "./plans";

/** Somebody Google vouched for. What people keep goes by `person`, and what they may open by both. */
export type Who = { person: string; email: string };
export type Account = { person: string; email: string; plan: string | null; created: string };
/** What is missing for the app to open, or `ok`. The phone and the site go by these words, so they stay as they are. */
export type State = "ok" | "no_account" | "no_plan";

/** Who signed up on the site, and the plan each one chose. */
export class Accounts {
  constructor(private readonly db: Database) {
    db.run("CREATE TABLE IF NOT EXISTS legal_version (version TEXT PRIMARY KEY, content TEXT NOT NULL)");
    db.run("INSERT OR IGNORE INTO legal_version VALUES (?, ?)", [version, snapshot]);
    db.run("CREATE TABLE IF NOT EXISTS consent (id INTEGER PRIMARY KEY, person TEXT NOT NULL, version TEXT NOT NULL, accepted TEXT NOT NULL, revoked TEXT)");
    db.run("CREATE INDEX IF NOT EXISTS consent_person ON consent(person, version)");
    db.run("CREATE TABLE IF NOT EXISTS account (person TEXT PRIMARY KEY, email TEXT NOT NULL, plan TEXT, chosen TEXT, created TEXT NOT NULL)");
  }

  /** The newest first. */
  all(): Account[] {
    return this.db.query<Account, []>("SELECT person, email, plan, created FROM account ORDER BY created DESC, rowid DESC").all();
  }

  of(person: string): Account | null {
    return this.db.query<Account, [string]>("SELECT person, email, plan, created FROM account WHERE person = ?").get(person);
  }

  /** Signing up again changes nothing but an address that Google says is another one now. */
  create({ person, email }: Who) {
    this.db.query("INSERT INTO account (person, email, created) VALUES (?, ?, ?) ON CONFLICT (person) DO UPDATE SET email = excluded.email")
      .run(person, email, new Date().toISOString());
  }

  /** Whether there was an account to give it to. */
  choose(person: string, plan: string | null): boolean {
    return this.db.query("UPDATE account SET plan = ?, chosen = ? WHERE person = ?").run(plan, plan && new Date().toISOString(), person).changes > 0;
  }

  accepted(person: string) {
    return this.db.query<{ accepted: string }, [string, string]>(
      "SELECT accepted FROM consent WHERE person = ? AND version = ? AND revoked IS NULL"
    ).get(person, version)?.accepted ?? null;
  }

  accept(person: string, now: Date) {
    if (!this.accepted(person)) {
      this.db.run("INSERT INTO consent(person, version, accepted) VALUES (?, ?, ?)", [person, version, now.toISOString()]);
    }
  }

  signup(who: Who, now: Date) {
    this.db.transaction(() => {
      this.create(who);
      this.accept(who.person, now);
    })();
  }

  revoke(person: string, now: Date) {
    this.db.run("UPDATE consent SET revoked = ? WHERE person = ? AND revoked IS NULL", [now.toISOString(), person]);
    this.db.run("UPDATE member SET shares = NULL WHERE shares = ?", [person]);
  }

  close(person: string) {
    this.db.run("DELETE FROM consent WHERE person = ?", [person]);
    this.db.query("DELETE FROM account WHERE person = ?").run(person);
  }
}

/** What somebody may do. It is looked up on every request, so whoever loses a role or a plan loses it right there. */
export class Access {
  constructor(private readonly config: Config, private readonly accounts: Accounts, private readonly gyms: Gyms) {}

  /** The list only changes on the server. Nothing on the site makes an admin. */
  admin = ({ email }: Who) => this.config.ALLOWED_EMAILS.has(email);

  /** A gym that has them on its list pays for them, so they do not choose a plan of their own. */
  state = (who: Who): State => {
    if (!this.accounts.accepted(who.person)) return "no_account";
    if (this.admin(who)) return "ok";
    const account = this.accounts.of(who.person);
    if (!account) return "no_account";
    return planOf(account.plan) || this.gyms.memberships(who.email).length ? "ok" : "no_plan";
  };

  app = (who: Who) => this.state(who) === "ok";
}

import type { Database } from "bun:sqlite";
import { randomBytes } from "node:crypto";
import { z } from "zod";

/**
 * How somebody shows up to the others. Nobody has one until they make it, and it is the only thing about them that
 * others are ever told: never the account, the address or the name that Google gave.
 *
 * Whoever shows people to each other goes by [Profiles.cards], which already leaves out who is not to be seen.
 */
export type Card = { id: string; name: string; handle: string; photo: string | null };
export type Profile = Card & { bio: string; gym: string | null; followers: number; following: number; posts: number };
/** What somebody is to whoever is looking. `mutual` is both ways. */
export type Tie = { me: boolean; follows: boolean; followsMe: boolean };

/** Who gets to see what somebody posts: whoever has a profile, or only two people who follow each other. */
export const AUDIENCES = ["everyone", "mutual"] as const;
export type Audience = (typeof AUDIENCES)[number];

const TAKEN = new Set(["admin", "adm", "administrador", "gymmr", "suporte", "support", "oficial", "treinador", "moderador", "moderacao", "ajuda", "sistema"]);
/** Nothing invisible, and nothing that turns the writing around. */
export const UNSEEN = "\\p{Cc}\\p{Zl}\\p{Zp}\\u200b\\u200e\\u200f\\u202a-\\u202e\\u2060-\\u206f\\ufeff";
export const line = (least: number, most: number) => z.string().trim().min(least).max(most).regex(new RegExp(`^[^${UNSEEN}]*$`, "u"));
export const Handle = z.string().trim().toLowerCase().regex(/^(?=.*[a-z])[a-z0-9_.]{3,20}$/).refine((handle) => !TAKEN.has(handle.replace(/[_.]/g, "")));
export const About = z.object({
  name: line(1, 40).regex(/[\p{L}\p{N}]/u),
  handle: Handle,
  bio: line(0, 140).default(""),
  /** The gym to show, out of the ones they said are theirs. */
  gym: z.string().max(80).nullish(),
});
export type About = z.infer<typeof About>;

/** For looking somebody up without minding capitals or accents. */
const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();
export const newId = () => randomBytes(9).toString("base64url");
export const PublicId = z.string().regex(/^[A-Za-z0-9_-]{12}$/);

/**
 * Whether `$me` may know that `who` is here at all: they have a profile, did not hide it, nobody took it down and neither
 * blocked the other. `who` is a column, never something that was sent.
 */
export const seen = (who: string) => `(
  EXISTS (SELECT 1 FROM profile WHERE profile.person = ${who} AND profile.shown = 1
    AND NOT EXISTS (SELECT 1 FROM barred WHERE barred.person = ${who}))
  AND NOT EXISTS (SELECT 1 FROM block WHERE (block.person = $me AND block.blocked = ${who}) OR (block.person = ${who} AND block.blocked = $me)))`;

/** Whether `$me` may see what `who` posts. */
export const open = (who: string, audience: Audience) =>
  audience === "everyone" ? `(${who} = $me OR ${seen(who)})` : `(${who} = $me OR (${seen(who)}
    AND EXISTS (SELECT 1 FROM follow WHERE follow.person = $me AND follow.followed = ${who})
    AND EXISTS (SELECT 1 FROM follow WHERE follow.person = ${who} AND follow.followed = $me)))`;

type Row = { person: string; id: string; name: string; handle: string; bio: string; photo: string | null; gym: string | null; shown: number; rules: string; checked: string };

/** Who shows up to the others, who follows whom and who wants nothing to do with whom. */
export class Profiles {
  constructor(private readonly db: Database) {
    // `rules` is the version of the rules they said yes to, and `checked` until when they have seen what is new.
    db.run(`CREATE TABLE IF NOT EXISTS profile (
      person TEXT PRIMARY KEY, id TEXT NOT NULL UNIQUE, name TEXT NOT NULL, plain TEXT NOT NULL, handle TEXT NOT NULL UNIQUE, bio TEXT NOT NULL DEFAULT '', photo TEXT,
      gym TEXT, shown INTEGER NOT NULL DEFAULT 1, rules TEXT NOT NULL, agreed TEXT NOT NULL, checked TEXT NOT NULL, created TEXT NOT NULL)`);
    db.run("CREATE TABLE IF NOT EXISTS follow (person TEXT NOT NULL, followed TEXT NOT NULL, created TEXT NOT NULL, PRIMARY KEY (person, followed))");
    db.run("CREATE INDEX IF NOT EXISTS follow_followed ON follow (followed, created)");
    db.run("CREATE TABLE IF NOT EXISTS block (person TEXT NOT NULL, blocked TEXT NOT NULL, created TEXT NOT NULL, PRIMARY KEY (person, blocked))");
    db.run("CREATE INDEX IF NOT EXISTS block_blocked ON block (blocked)");
    // Whoever an admin took out for breaking the rules. It outlives the profile, or making another one would be the way back in.
    db.run("CREATE TABLE IF NOT EXISTS barred (person TEXT PRIMARY KEY, since TEXT NOT NULL)");
    // Of a profile or of a post. Changing one makes another, so a phone may keep the ones it has.
    db.run("CREATE TABLE IF NOT EXISTS picture (id TEXT PRIMARY KEY, person TEXT NOT NULL, bytes BLOB NOT NULL)");
    db.run("CREATE INDEX IF NOT EXISTS picture_person ON picture (person)");
  }

  /** Their own, as it is kept. */
  of(person: string): Row | null {
    return this.db.query<Row, [string]>("SELECT person, id, name, handle, bio, photo, gym, shown, rules, checked FROM profile WHERE person = ?").get(person);
  }

  /** Whether they show up to the others now. */
  on(person: string): boolean {
    return !!this.of(person)?.shown && !this.barred(person);
  }

  /** @param photo another one, none, or nothing to leave it as it is. Returns whether the handle was free. */
  save(person: string, about: About, rules: string, now: Date, photo?: Uint8Array | null): boolean {
    return this.db.transaction(() => {
      if (this.db.query("SELECT 1 FROM profile WHERE handle = ? AND person <> ?").get(about.handle, person)) return false;
      const at = now.toISOString();
      this.db.query(`INSERT INTO profile (person, id, name, plain, handle, bio, gym, rules, agreed, checked, created) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (person) DO UPDATE SET name = excluded.name, plain = excluded.plain, handle = excluded.handle, bio = excluded.bio, gym = excluded.gym,
          agreed = CASE WHEN rules = excluded.rules THEN agreed ELSE excluded.agreed END, rules = excluded.rules`)
        .run(person, newId(), about.name, plain(about.name), about.handle, about.bio, about.gym ?? null, rules, at, at, at);
      if (photo !== undefined) {
        const before = this.of(person)!.photo;
        if (before) this.dropPicture(before);
        this.db.query("UPDATE profile SET photo = ? WHERE person = ?").run(photo && this.keepPicture(person, photo), person);
      }
      return true;
    })();
  }

  /** Hides everything of theirs from everybody else, or brings it all back. */
  show(person: string, shown: boolean) {
    this.db.query("UPDATE profile SET shown = ? WHERE person = ?").run(shown ? 1 : 0, person);
  }

  /** Only an admin does it, to whoever broke the rules. */
  bar(person: string, out: boolean, now: Date) {
    if (out) this.db.query("INSERT OR IGNORE INTO barred (person, since) VALUES (?, ?)").run(person, now.toISOString());
    else this.db.query("DELETE FROM barred WHERE person = ?").run(person);
  }

  barred(person: string): boolean {
    return this.db.query("SELECT 1 FROM barred WHERE person = ?").get(person) !== null;
  }

  // --- Pictures ---

  keepPicture(person: string, bytes: Uint8Array): string {
    const id = newId();
    this.db.query("INSERT INTO picture (id, person, bytes) VALUES (?, ?, ?)").run(id, person, bytes);
    return id;
  }

  dropPicture(id: string) {
    this.db.query("DELETE FROM picture WHERE id = ?").run(id);
  }

  /** How many there are of everybody, for them never to fill the volume. */
  pictures(): number {
    return this.db.query<{ n: number }, []>("SELECT count(*) AS n FROM picture").get()!.n;
  }

  picture(id: string): { person: string; bytes: Uint8Array } | null {
    return this.db.query<{ person: string; bytes: Uint8Array }, [string]>("SELECT person, bytes FROM picture WHERE id = ?").get(id);
  }

  // --- Seeing each other ---

  /** The person behind a public id, if `me` may know they are here. */
  find(me: string, id: string): string | null {
    return this.db.query<{ person: string }, { me: string; id: string }>(`SELECT person FROM profile WHERE id = $id AND (person = $me OR ${seen("profile.person")})`).get({ me, id })?.person ?? null;
  }

  /** Whoever is behind a public id, also when they are hidden or blocked. Only for taking things back and for the admin. */
  behind(id: string): string | null {
    return this.db.query<{ person: string }, [string]>("SELECT person FROM profile WHERE id = ?").get(id)?.person ?? null;
  }

  /** How each of these people shows up to `me`. Whoever is not to be seen is not in it. This is also what a ranking needs. */
  cards(me: string, people: string[]): Map<string, Card> {
    const ask = this.db.query<Card, { me: string; person: string }>(`SELECT id, name, handle, photo FROM profile WHERE person = $person AND (person = $me OR ${seen("profile.person")})`);
    return new Map([...new Set(people)].flatMap((person) => {
      const card = ask.get({ me, person });
      return card ? [[person, card] as const] : [];
    }));
  }

  profile(me: string, person: string): (Profile & Tie) | null {
    const card = this.cards(me, [person]).get(person);
    if (!card) return null;
    const { bio } = this.of(person)!;
    const count = (sql: string) => this.db.query<{ n: number }, { me: string; person: string }>(sql).get({ me, person })!.n;
    return {
      ...card, bio, gym: this.gymOf(person),
      followers: count(`SELECT count(*) AS n FROM follow WHERE followed = $person AND (follow.person = $me OR ${seen("follow.person")})`),
      following: count(`SELECT count(*) AS n FROM follow WHERE person = $person AND (follow.followed = $me OR ${seen("follow.followed")})`),
      posts: count("SELECT count(*) AS n FROM post WHERE person = $person AND (hidden = 0 OR person = $me)"),
      ...this.tie(me, person),
    };
  }

  /** The gym they show, for as long as it is theirs. */
  private shownGym(person: string): { id: string; name: string } | null {
    return this.db.query<{ id: string; name: string }, [string]>(`SELECT gym.id, gym.name FROM profile JOIN account ON account.person = profile.person
      JOIN member ON member.gym = profile.gym AND member.email = account.email AND member.joined IS NOT NULL
      JOIN gym ON gym.id = profile.gym WHERE profile.person = ?`).get(person);
  }

  private gymOf = (person: string) => this.shownGym(person)?.name ?? null;
  gymId = (person: string) => this.shownGym(person)?.id ?? null;

  tie(me: string, person: string): Tie {
    const follows = (from: string, to: string) => this.db.query("SELECT 1 FROM follow WHERE person = ? AND followed = ?").get(from, to) !== null;
    return { me: me === person, follows: follows(me, person), followsMe: follows(person, me) };
  }

  /** By the start of the handle or of any word of the name. The ones they follow come first. */
  search(me: string, words: string, most: number): string[] {
    const text = plain(words.trim()).replace(/^@/, "").replace(/[\\%_]/g, (one) => `\\${one}`);
    if (!text) return [];
    return this.db.query<{ person: string }, { me: string; start: string; word: string; most: number }>(`SELECT person FROM profile
      WHERE person <> $me AND ${seen("profile.person")} AND (handle LIKE $start ESCAPE '\\' OR plain LIKE $start ESCAPE '\\' OR plain LIKE $word ESCAPE '\\')
      ORDER BY EXISTS (SELECT 1 FROM follow WHERE follow.person = $me AND follow.followed = profile.person) DESC, plain LIMIT $most`)
      .all({ me, start: `${text}%`, word: `% ${text}%`, most }).map(({ person }) => person);
  }

  /** Whoever is not followed yet: who shows the same gym, then who follows them, then who came last. */
  suggestions(me: string, most: number): string[] {
    const gym = this.gymOf(me) && this.of(me)!.gym;
    return this.db.query<{ person: string }, { me: string; gym: string; most: number }>(`SELECT person FROM profile
      WHERE person <> $me AND ${seen("profile.person")} AND NOT EXISTS (SELECT 1 FROM follow WHERE follow.person = $me AND follow.followed = profile.person)
      ORDER BY gym IS $gym DESC, EXISTS (SELECT 1 FROM follow WHERE follow.person = profile.person AND follow.followed = $me) DESC, created DESC LIMIT $most`)
      .all({ me, gym: gym || "none", most }).map(({ person }) => person);
  }

  /** The newest first. */
  follows(me: string, person: string, way: "followers" | "following", most: number): string[] {
    const [other, own] = way === "followers" ? ["follow.person", "follow.followed"] : ["follow.followed", "follow.person"];
    return this.db.query<{ who: string }, { me: string; person: string; most: number }>(
      `SELECT ${other} AS who FROM follow WHERE ${own} = $person AND (${other} = $me OR ${seen(other!)}) ORDER BY created DESC LIMIT $most`,
    ).all({ me, person, most }).map(({ who }) => who);
  }

  follow(me: string, person: string, on: boolean, now: Date) {
    if (on && me !== person) this.db.query("INSERT OR IGNORE INTO follow (person, followed, created) VALUES (?, ?, ?)").run(me, person, now.toISOString());
    else this.db.query("DELETE FROM follow WHERE person = ? AND followed = ?").run(me, person);
  }

  /** From then on neither knows about the other. Taking it back does not bring back who followed whom. */
  block(me: string, person: string, on: boolean, now: Date) {
    if (!on) return void this.db.query("DELETE FROM block WHERE person = ? AND blocked = ?").run(me, person);
    if (me === person) return;
    this.db.transaction(() => {
      this.db.query("INSERT OR IGNORE INTO block (person, blocked, created) VALUES (?, ?, ?)").run(me, person, now.toISOString());
      this.db.query("DELETE FROM follow WHERE (person = $me AND followed = $person) OR (person = $person AND followed = $me)").run({ me, person });
    })();
  }

  /** Whoever `me` blocked, which is the one place where they still show. */
  blocked(me: string): Card[] {
    return this.db.query<Card, [string]>("SELECT id, name, handle, NULL AS photo FROM block JOIN profile ON profile.person = blocked WHERE block.person = ? ORDER BY block.created DESC").all(me);
  }

  /**
   * Nothing of them stays, on their side or on anybody else's. What does is who blocked them and whether they were taken
   * out, with only the number of the account: both belong to the people it protects. The rules say so.
   */
  erase(person: string) {
    this.db.query("DELETE FROM follow WHERE person = $person OR followed = $person").run({ person });
    this.db.query("DELETE FROM block WHERE person = ?").run(person);
    this.db.query("DELETE FROM picture WHERE person = ?").run(person);
    this.db.query("DELETE FROM profile WHERE person = ?").run(person);
  }
}

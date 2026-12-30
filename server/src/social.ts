import type { Database } from "bun:sqlite";
import { exercise } from "./catalog";
import type { Log } from "./data";
import { type Audience, type Card, newId, open, Profiles, seen } from "./profile";

/** The names in `PixelScene.kt`. */
export const SCENES = ["Sunset", "Night", "Dusk", "Valley", "Beach"] as const;
/** What can be said to a post with one tap. They are stored, so they never change. */
export const CHEERS = ["strong", "beast", "respect", "laugh"] as const;
export const REASONS = ["spam", "abuse", "sexual", "danger", "fake", "other"] as const;
export type Cheer = (typeof CHEERS)[number];
export type Reason = (typeof REASONS)[number];
export type Target = "post" | "comment" | "profile";

/** An exercise in a post. @param best whether it went heavier than ever before. */
export type Line = { id: string; sets: { kg: number; reps: number }[]; best: boolean };
/** What a workout tells the others. */
export type Shown = { title: string; day: string; minutes: number; kilos: number; lines: Line[] };
export type Post = {
  id: string; at: number; created: string; by: Card; mine: boolean; workout: Shown; scene: string | null; caption: string; photo: string | null;
  cheers: Partial<Record<Cheer, number>>; cheered: Cheer | null; comments: number;
  /** Reported by some and not looked at yet, so only whoever wrote it sees it. */
  hidden: boolean;
};
export type Comment = { id: string; created: string; by: Card; text: string; mine: boolean; hidden: boolean };
export type News = { kind: "cheer" | "comment" | "follow"; by: Card; created: string; fresh: boolean; post: string | null; title: string | null; cheer: Cheer | null; text: string | null; follows: boolean };
export type Report = { kind: Target; id: string; reasons: Partial<Record<Reason, number>>; first: string; by: (Card & { barred: boolean }) | null; text: string; photo: string | null; hidden: boolean };

/** From this many people on, something is out of sight until an admin looks at it. */
export const ENOUGH_REPORTS = 3;

/** Only words about muscles and training get through. The AI may have named a workout after something about somebody's health. */
const HARMLESS = new Set(`treino dia peito costas ombro ombros biceps triceps braco bracos perna pernas gluteo gluteos quadriceps quadricep posterior posteriores panturrilha
  panturrilhas abdomen abdominal core trapezio antebraco antebracos lombar obliquo obliquos adutor adutores superior superiores inferior inferiores completo completa
  corpo inteiro todo full body upper lower push pull legs leg puxar empurrar puxada empurrada forca hipertrofia volume leve pesado pesada cardio metabolico funcional
  a b c d e com de do da dos das no na ao foco em mais extra final base geral 1 2 3 4 5 6 i ii iii iv`.split(/\s+/));
const NAMES: Record<string, string> = {
  Chest: "Peito", Back: "Costas", Shoulders: "Ombros", Biceps: "Bíceps", Triceps: "Tríceps", Abs: "Abdômen", Glutes: "Glúteos", Quads: "Pernas",
  Hamstrings: "Pernas", Calves: "Pernas", Traps: "Costas", Forearms: "Braços", Obliques: "Abdômen", LowerBack: "Costas", Adductors: "Pernas",
};

function titleOf(log: Log): string {
  const words = log.title.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().match(/[\p{L}\d]+/gu) ?? [];
  if (words.length && words.every((word) => HARMLESS.has(word))) return log.title;
  const sets = new Map<string, number>();
  for (const entry of log.entries) {
    for (const muscle of new Set((exercise(entry.id)?.main ?? []).map((one) => NAMES[one]!))) sets.set(muscle, (sets.get(muscle) ?? 0) + entry.sets.length);
  }
  const [first, second] = [...sets].filter(([, n]) => n > 0).sort((a, b) => b[1] - a[1]).map(([name]) => name);
  return first ? (second ? `${first} e ${second.toLowerCase()}` : first) : "Treino";
}

/**
 * What a workout tells the others, made here out of what was kept, so that a phone cannot make one up. Made of what was
 * lifted and nothing else: no pain, no weight of the body, not how it felt and nothing that anybody said. The sums are
 * the ones of `Record.kt` in the app.
 *
 * @param all every workout of theirs from the oldest on, for what is a record.
 */
export function shown(log: Log, all: Log[]): Shown | null {
  const most = new Map<string, number>();
  for (const before of all) {
    if (before.id === log.id) break;
    for (const { id, sets } of before.entries) for (const { kg } of sets) most.set(id, Math.max(kg, most.get(id) ?? 0));
  }
  const lines = new Map<string, Line>();
  let kilos = 0;
  for (const { id, sets } of log.entries) {
    const one = exercise(id);
    if (!one || !sets.length) continue;
    const counts = one.load !== "body" && !one.cardio;
    const clean = sets.map(({ kg, reps }) => ({ kg: counts ? kg : 0, reps }));
    const line = lines.get(id) ?? { id, sets: [], best: false };
    line.sets.push(...clean);
    line.best ||= counts && most.has(id) && clean.some(({ kg }) => kg > most.get(id)!);
    lines.set(id, line);
    if (counts && !one.timed) kilos += clean.reduce((sum, { kg, reps }) => sum + kg * reps, 0) * (one.load === "each" ? 2 : 1);
  }
  return lines.size ? { title: titleOf(log), day: log.day, minutes: log.minutes, kilos: Math.round(kilos), lines: [...lines.values()] } : null;
}

type PostRow = { seq: number; id: string; person: string; body: string; scene: string | null; caption: string; photo: string | null; hidden: number; created: string };

/**
 * What people post, and what others say to it. Every question says who is asking (`$me`), and what they may not see looks
 * the same as what does not exist.
 */
export class Social {
  readonly profiles: Profiles;

  constructor(private readonly db: Database, private readonly audience: () => Audience) {
    this.profiles = new Profiles(db);
    db.run(`CREATE TABLE IF NOT EXISTS post (
      seq INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, person TEXT NOT NULL, workout TEXT NOT NULL, body TEXT NOT NULL, scene TEXT,
      caption TEXT NOT NULL, photo TEXT, hidden INTEGER NOT NULL DEFAULT 0, created TEXT NOT NULL, UNIQUE (person, workout))`);
    db.run("CREATE TABLE IF NOT EXISTS cheer (post TEXT NOT NULL, person TEXT NOT NULL, kind TEXT NOT NULL, created TEXT NOT NULL, PRIMARY KEY (post, person))");
    db.run("CREATE INDEX IF NOT EXISTS cheer_person ON cheer (person)");
    db.run(`CREATE TABLE IF NOT EXISTS comment (
      seq INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, post TEXT NOT NULL, person TEXT NOT NULL, text TEXT NOT NULL,
      hidden INTEGER NOT NULL DEFAULT 0, created TEXT NOT NULL)`);
    db.run("CREATE INDEX IF NOT EXISTS comment_post ON comment (post)");
    db.run("CREATE INDEX IF NOT EXISTS comment_person ON comment (person)");
    // `target` is the public id of what it is about, and `kept` that an admin looked at it and let it be.
    db.run(`CREATE TABLE IF NOT EXISTS report (
      person TEXT NOT NULL, kind TEXT NOT NULL, target TEXT NOT NULL, reason TEXT NOT NULL, kept INTEGER NOT NULL DEFAULT 0, created TEXT NOT NULL,
      PRIMARY KEY (person, kind, target))`);
  }

  // --- Posts ---

  /** Returns the id, or why not: it is up already, or there is nothing in it to show. */
  post(person: string, log: Log, all: Log[], with_: { scene: string | null; caption: string; photo: Uint8Array | null }, now: Date): { id: string } | "posted" | "empty" {
    const body = shown(log, all);
    if (!body) return "empty";
    return this.db.transaction(() => {
      if (this.db.query("SELECT 1 FROM post WHERE person = ? AND workout = ?").get(person, log.id)) return "posted" as const;
      const id = newId();
      const photo = with_.photo && this.profiles.keepPicture(person, with_.photo);
      this.db.query("INSERT INTO post (id, person, workout, body, scene, caption, photo, created) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
        .run(id, person, log.id, JSON.stringify(body), with_.scene, with_.caption, photo, now.toISOString());
      return { id };
    })();
  }

  /** A workout that was put right is put right in its post too. Nothing that was not posted gets posted. */
  corrected(person: string, logs: Log[], all: () => Log[]) {
    const up = logs.filter((log) => this.db.query("SELECT 1 FROM post WHERE person = ? AND workout = ?").get(person, log.id));
    if (!up.length) return;
    const every = all();
    for (const log of up) {
      const body = shown(log, every);
      if (body) this.db.query("UPDATE post SET body = ? WHERE person = ? AND workout = ?").run(JSON.stringify(body), person, log.id);
    }
  }

  /** The workouts they have up, by the phone's own ids. */
  posted(person: string): Record<string, string> {
    return Object.fromEntries(this.db.query<{ workout: string; id: string }, [string]>("SELECT workout, id FROM post WHERE person = ? ORDER BY seq DESC LIMIT 1000").all(person).map(({ workout, id }) => [workout, id]));
  }

  private visible = () => `((post.hidden = 0 AND ${open("post.person", this.audience())}) OR post.person = $me)`;
  private readonly columns = "post.seq, post.id, post.person, post.body, post.scene, post.caption, post.photo, post.hidden, post.created";

  /**
   * The newest first.
   *
   * @param of everybody there is to see, the ones they follow and themselves, or one person.
   * @param before the `at` of the last one they got.
   */
  posts(me: string, of: "all" | "following" | { person: string }, before: number, most: number): Post[] {
    const which = of === "all" ? "" : of === "following"
      ? "AND (post.person = $me OR EXISTS (SELECT 1 FROM follow WHERE follow.person = $me AND follow.followed = post.person))" : "AND post.person = $person";
    const rows = this.db.query<PostRow, Record<string, string | number>>(
      `SELECT ${this.columns} FROM post WHERE post.seq < $before AND ${this.visible()} ${which} ORDER BY post.seq DESC LIMIT $most`,
    ).all({ me, before, most, ...(typeof of === "object" && { person: of.person }) });
    return this.dress(me, rows);
  }

  one(me: string, id: string): Post | null {
    const row = this.db.query<PostRow, { me: string; id: string }>(`SELECT ${this.columns} FROM post WHERE post.id = $id AND ${this.visible()}`).get({ me, id });
    return row ? this.dress(me, [row])[0] ?? null : null;
  }

  private dress(me: string, rows: PostRow[]): Post[] {
    const cards = this.profiles.cards(me, rows.map(({ person }) => person));
    const cheers = this.db.query<{ kind: Cheer; n: number }, { me: string; id: string }>(
      `SELECT kind, count(*) AS n FROM cheer WHERE post = $id AND (cheer.person = $me OR ${seen("cheer.person")}) GROUP BY kind`);
    const own = this.db.query<{ kind: Cheer }, [string, string]>("SELECT kind FROM cheer WHERE post = ? AND person = ?");
    const comments = this.db.query<{ n: number }, { me: string; id: string }>(
      `SELECT count(*) AS n FROM comment WHERE post = $id AND (comment.person = $me OR (hidden = 0 AND ${seen("comment.person")}))`);
    return rows.flatMap((row) => {
      const by = cards.get(row.person);
      return by ? [{
        id: row.id, at: row.seq, created: row.created, by, mine: row.person === me, workout: JSON.parse(row.body), scene: row.scene, caption: row.caption, photo: row.photo,
        cheers: Object.fromEntries(cheers.all({ me, id: row.id }).map(({ kind, n }) => [kind, n])), cheered: own.get(row.id, me)?.kind ?? null,
        comments: comments.get({ me, id: row.id })!.n, hidden: row.hidden !== 0,
      }] : [];
    });
  }

  /** Whether `me` may see a picture: the one of a post goes by the post, and the one of a profile by the person. */
  picture(me: string, id: string, admin: boolean): Uint8Array | null {
    const found = this.profiles.picture(id);
    if (!found) return null;
    if (admin || found.person === me) return found.bytes;
    const post = this.db.query<{ id: string }, [string]>("SELECT id FROM post WHERE photo = ?").get(id);
    return (post ? this.one(me, post.id) : this.profiles.cards(me, [found.person]).size) ? found.bytes : null;
  }

  /** Whether there was one that they may take down. An admin may take down any. */
  drop(me: string, id: string, admin: boolean): boolean {
    const post = this.db.query<{ person: string; photo: string | null }, [string]>("SELECT person, photo FROM post WHERE id = ?").get(id);
    if (!post || (post.person !== me && !admin)) return false;
    this.db.transaction(() => {
      if (post.photo) this.profiles.dropPicture(post.photo);
      this.db.query("DELETE FROM report WHERE (kind = 'post' AND target = $id) OR (kind = 'comment' AND target IN (SELECT id FROM comment WHERE post = $id))").run({ id });
      this.db.query("DELETE FROM cheer WHERE post = ?").run(id);
      this.db.query("DELETE FROM comment WHERE post = ?").run(id);
      this.db.query("DELETE FROM post WHERE id = ?").run(id);
    })();
    return true;
  }

  // --- What others say to it ---

  /** One for each person. Another takes its place. */
  cheer(me: string, id: string, kind: Cheer | null, now: Date): boolean {
    if (!this.one(me, id)) return false;
    if (kind) this.db.query("INSERT INTO cheer (post, person, kind, created) VALUES (?, ?, ?, ?) ON CONFLICT (post, person) DO UPDATE SET kind = excluded.kind").run(id, me, kind, now.toISOString());
    else this.db.query("DELETE FROM cheer WHERE post = ? AND person = ?").run(id, me);
    return true;
  }

  /** From the oldest on, and only the last ones when there are many. */
  comments(me: string, id: string, most: number): Comment[] | null {
    if (!this.one(me, id)) return null;
    const rows = this.db.query<{ id: string; person: string; text: string; created: string; hidden: number }, { me: string; id: string; most: number }>(
      `SELECT id, person, text, created, hidden FROM comment WHERE post = $id AND (comment.person = $me OR (hidden = 0 AND ${seen("comment.person")})) ORDER BY seq DESC LIMIT $most`,
    ).all({ me, id, most }).reverse();
    const cards = this.profiles.cards(me, rows.map(({ person }) => person));
    return rows.flatMap(({ id, person, text, created, hidden }) => {
      const by = cards.get(person);
      return by ? [{ id, created, by, text, mine: person === me, hidden: hidden !== 0 }] : [];
    });
  }

  comment(me: string, post: string, text: string, now: Date): boolean {
    if (!this.one(me, post)) return false;
    this.db.query("INSERT INTO comment (id, post, person, text, created) VALUES (?, ?, ?, ?, ?)").run(newId(), post, me, text, now.toISOString());
    return true;
  }

  /** Whoever wrote it may take it back, and so may whoever it was said to, and an admin. */
  uncomment(me: string, id: string, admin: boolean): boolean {
    const row = this.db.query<{ person: string; owner: string }, [string]>("SELECT comment.person, post.person AS owner FROM comment JOIN post ON post.id = comment.post WHERE comment.id = ?").get(id);
    if (!row || (row.person !== me && row.owner !== me && !admin)) return false;
    this.db.query("DELETE FROM report WHERE kind = 'comment' AND target = ?").run(id);
    this.db.query("DELETE FROM comment WHERE id = ?").run(id);
    return true;
  }

  // --- What is new ---

  private readonly happened = () => `
    SELECT 'cheer' AS kind, cheer.person AS person, cheer.created AS created, post.id AS post, post.body AS body, cheer.kind AS cheer, NULL AS text
      FROM cheer JOIN post ON post.id = cheer.post WHERE post.person = $me AND cheer.person <> $me AND ${seen("cheer.person")}
    UNION ALL SELECT 'comment', comment.person, comment.created, post.id, post.body, NULL, comment.text
      FROM comment JOIN post ON post.id = comment.post WHERE post.person = $me AND comment.person <> $me AND comment.hidden = 0 AND ${seen("comment.person")}
    UNION ALL SELECT 'follow', follow.person, follow.created, NULL, NULL, NULL, NULL
      FROM follow WHERE follow.followed = $me AND ${seen("follow.person")}`;

  fresh(me: string): number {
    const since = this.profiles.of(me)?.checked ?? "";
    return this.db.query<{ n: number }, { me: string; since: string }>(`SELECT count(*) AS n FROM (${this.happened()}) WHERE created > $since`).get({ me, since })!.n;
  }

  /** The newest first. Reading it is what makes it old. */
  news(me: string, most: number, now: Date): News[] {
    const since = this.profiles.of(me)?.checked ?? "";
    const rows = this.db.query<{ kind: News["kind"]; person: string; created: string; post: string | null; body: string | null; cheer: Cheer | null; text: string | null }, { me: string; most: number }>(
      `SELECT * FROM (${this.happened()}) ORDER BY created DESC LIMIT $most`).all({ me, most });
    this.db.query("UPDATE profile SET checked = ? WHERE person = ?").run(now.toISOString(), me);
    const cards = this.profiles.cards(me, rows.map(({ person }) => person));
    return rows.flatMap(({ kind, person, created, post, body, cheer, text }) => {
      const by = cards.get(person);
      return by ? [{ kind, by, created, fresh: created > since, post, title: body && (JSON.parse(body) as Shown).title, cheer, text, follows: this.profiles.tie(me, person).follows }] : [];
    });
  }

  // --- Keeping it a good place ---

  private targetOf(kind: Target, id: string): { person: string; post: string | null } | null {
    if (kind === "profile") return this.db.query<{ person: string; post: null }, [string]>("SELECT person, NULL AS post FROM profile WHERE id = ?").get(id);
    if (kind === "post") return this.db.query<{ person: string; post: string }, [string]>("SELECT person, id AS post FROM post WHERE id = ?").get(id);
    return this.db.query<{ person: string; post: string }, [string]>("SELECT person, post FROM comment WHERE id = ?").get(id);
  }

  /** What enough people report goes out of sight until an admin looks. A profile never does by itself. */
  report(me: string, kind: Target, id: string, reason: Reason, now: Date): boolean {
    const target = this.targetOf(kind, id);
    if (!target || target.person === me || !(target.post ? this.one(me, target.post) : this.profiles.find(me, id))) return false;
    this.db.transaction(() => {
      this.db.query("INSERT INTO report (person, kind, target, reason, created) VALUES (?, ?, ?, ?, ?) ON CONFLICT (person, kind, target) DO NOTHING").run(me, kind, id, reason, now.toISOString());
      if (kind === "profile") return;
      const n = this.db.query<{ n: number }, [string, string]>("SELECT count(*) AS n FROM report WHERE kind = ? AND target = ? AND kept = 0").get(kind, id)!.n;
      if (n >= ENOUGH_REPORTS) this.db.query(`UPDATE ${kind} SET hidden = 1 WHERE id = ?`).run(id);
    })();
    return true;
  }

  /** How many things wait for an admin. */
  waiting(): number {
    return this.db.query<{ n: number }, []>("SELECT count(*) AS n FROM (SELECT 1 FROM report WHERE kept = 0 GROUP BY kind, target)").get()!.n;
  }

  /** For the admin only: the ones that most people complained about first. It never says who did. */
  reports(most: number): Report[] {
    const rows = this.db.query<{ kind: Target; target: string; first: string }, [number]>(
      "SELECT kind, target, min(created) AS first FROM report WHERE kept = 0 GROUP BY kind, target ORDER BY count(*) DESC, first LIMIT ?").all(most);
    const reasons = this.db.query<{ reason: Reason; n: number }, [string, string]>("SELECT reason, count(*) AS n FROM report WHERE kind = ? AND target = ? AND kept = 0 GROUP BY reason");
    return rows.flatMap(({ kind, target, first }) => {
      const about = this.targetOf(kind, target);
      const who = about && this.profiles.of(about.person);
      if (!about || !who) return [];
      const post = kind === "post" ? this.db.query<PostRow, [string]>(`SELECT ${this.columns} FROM post WHERE id = ?`).get(target) : null;
      const comment = kind === "comment" ? this.db.query<{ text: string; hidden: number }, [string]>("SELECT text, hidden FROM comment WHERE id = ?").get(target) : null;
      return [{
        kind, id: target, first, reasons: Object.fromEntries(reasons.all(kind, target).map(({ reason, n }) => [reason, n])),
        by: { id: who.id, name: who.name, handle: who.handle, photo: who.photo, barred: this.profiles.barred(about.person) },
        text: post ? [(JSON.parse(post.body) as Shown).title, post.caption].filter(Boolean).join("\n") : comment ? comment.text : who.bio,
        photo: post ? post.photo : null, hidden: !!(post ?? comment)?.hidden,
      }];
    });
  }

  /** An admin looked: it is fine, it goes, or whoever is behind it goes too. */
  settle(kind: Target, id: string, how: "keep" | "remove" | "bar", now: Date): boolean {
    const target = this.targetOf(kind, id);
    if (!target) return false;
    if (how !== "keep" && kind === "post") this.drop("", id, true);
    if (how !== "keep" && kind === "comment") this.uncomment("", id, true);
    if (how === "keep" && kind !== "profile") this.db.query(`UPDATE ${kind} SET hidden = 0 WHERE id = ?`).run(id);
    // What there is to take off a profile is what they wrote and the picture. The name is what they are found by.
    if (how === "remove" && kind === "profile") {
      const { photo } = this.profiles.of(target.person)!;
      if (photo) this.profiles.dropPicture(photo);
      this.db.query("UPDATE profile SET bio = '', photo = NULL WHERE person = ?").run(target.person);
    }
    if (how === "bar") this.profiles.bar(target.person, true, now);
    this.db.query("UPDATE report SET kept = 1 WHERE kind = ? AND target = ?").run(kind, id);
    return true;
  }

  // --- Leaving ---

  /** All that they posted, said, liked and followed, and what others said to it. */
  erase(person: string) {
    for (const { id } of this.db.query<{ id: string }, [string]>("SELECT id FROM post WHERE person = ?").all(person)) this.drop(person, id, false);
    for (const { id } of this.db.query<{ id: string }, [string]>("SELECT id FROM comment WHERE person = ?").all(person)) this.uncomment(person, id, false);
    this.db.query("DELETE FROM cheer WHERE person = ?").run(person);
    this.db.query("DELETE FROM report WHERE person = $person OR (kind = 'profile' AND target IN (SELECT id FROM profile WHERE person = $person))").run({ person });
    this.profiles.erase(person);
  }
}

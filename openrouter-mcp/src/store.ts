import { Database } from "bun:sqlite";
import { createHmac, randomBytes, timingSafeEqual } from "node:crypto";
import { chmodSync, existsSync, mkdirSync, readdirSync, statSync, unlinkSync } from "node:fs";
import { join } from "node:path";
import type { Kind } from "./openrouter";

export const random = (bytes = 32) => randomBytes(bytes).toString("base64url");

/** Signs with one secret for many uses. [use] keeps what was signed for one from being taken as another. */
export class Signer {
  constructor(private readonly secret: string) {}

  sign = (use: string, text: string) => createHmac("sha256", this.secret).update(`${use}:${text}`).digest("base64url");

  matches(use: string, text: string, signature: string) {
    const [a, b] = [Buffer.from(signature), Buffer.from(this.sign(use, text))];
    return a.length === b.length && timingSafeEqual(a, b);
  }

  /** Something only we can write, that whoever holds it can read. */
  seal(use: string, value: unknown) {
    const text = Buffer.from(JSON.stringify(value)).toString("base64url");
    return `${text}.${this.sign(use, text)}`;
  }

  open<T>(use: string, sealed: string): T | null {
    const [text, signature] = sealed.split(".");
    if (!text || !signature || !this.matches(use, text, signature)) return null;
    return JSON.parse(Buffer.from(text, "base64url").toString()) as T;
  }
}

export type State = "na_fila" | "rodando" | "pronta" | "falhou" | "cancelada";
export type Ask = { model: string; kind: Kind; text: string; files: string[]; options: Record<string, unknown> };
export type Made = { id: string; seconds: number | null; bytes: number };
export type Task = {
  id: string;
  label: string | null;
  state: State;
  paid: boolean;
  ask: Ask;
  /** The video being made at OpenRouter, to go on asking for it after a restart. */
  job: string | null;
  text: string | null;
  made: Made[];
  /** In dollars. Null while nobody knows. */
  cost: number | null;
  error: string | null;
  created: number;
  finished: number | null;
};

type Row = Omit<Task, "paid" | "ask" | "made"> & { paid: number; ask: string; made: string };
const read = (row: Row): Task => ({ ...row, paid: !!row.paid, ask: JSON.parse(row.ask), made: JSON.parse(row.made) });

const over = "('pronta', 'falhou', 'cancelada')";
const DAY = 86_400_000;
const today = () => new Date().toISOString().slice(0, 10);

/** The tasks, what was spent, and who is signed in. Files are beside it, in a folder, because videos are big. */
export class Store {
  readonly db: Database;
  private readonly folder: string;

  constructor(data: string) {
    this.folder = join(data, "files");
    mkdirSync(this.folder, { recursive: true });
    const file = join(data, "mcp.db");
    this.db = new Database(file, { create: true, strict: true });
    chmodSync(file, 0o600);
    this.db.run("PRAGMA journal_mode = WAL");
    this.db.run(`CREATE TABLE IF NOT EXISTS task (
      id TEXT PRIMARY KEY, label TEXT, state TEXT NOT NULL, paid INTEGER NOT NULL, ask TEXT NOT NULL, job TEXT, text TEXT,
      made TEXT NOT NULL DEFAULT '[]', cost REAL, error TEXT, created INTEGER NOT NULL, finished INTEGER)`);
    this.db.run("CREATE INDEX IF NOT EXISTS task_state ON task (state, paid, created)");
    // Apart from the tasks, so that erasing one does not give its money back.
    this.db.run("CREATE TABLE IF NOT EXISTS day (day TEXT PRIMARY KEY, usd REAL NOT NULL DEFAULT 0, free INTEGER NOT NULL DEFAULT 0)");
    this.db.run(`CREATE TABLE IF NOT EXISTS session (
      id TEXT PRIMARY KEY, access TEXT NOT NULL UNIQUE, access_until INTEGER NOT NULL, refresh TEXT NOT NULL UNIQUE,
      refresh_until INTEGER NOT NULL, previous TEXT, rotated INTEGER NOT NULL)`);
    this.db.run(`CREATE TABLE IF NOT EXISTS code (
      hash TEXT PRIMARY KEY, redirect TEXT NOT NULL, client TEXT NOT NULL, challenge TEXT NOT NULL, until INTEGER NOT NULL)`);
    this.db.run("CREATE TABLE IF NOT EXISTS crm_client (crm TEXT NOT NULL, callback TEXT NOT NULL, client TEXT NOT NULL, PRIMARY KEY (crm, callback))");
  }

  // --- Tasks ---

  add(asks: { label?: string; paid: boolean; ask: Ask }[]): Task[] {
    const insert = this.db.query("INSERT INTO task (id, label, state, paid, ask, created) VALUES ($id, $label, 'na_fila', $paid, $ask, $created)");
    return this.db.transaction(() => asks.map(({ label, paid, ask }, index) => {
      const id = `t_${random(9)}`;
      // One after the other, so that they run in the order they were asked for.
      insert.run({ id, label: label ?? null, paid: Number(paid), ask: JSON.stringify(ask), created: Date.now() + index });
      return this.task(id)!;
    }))();
  }

  task(id: string): Task | null {
    const row = this.db.query<Row, [string]>("SELECT * FROM task WHERE id = ?").get(id);
    return row && read(row);
  }

  latest = (most: number) => this.db.query<Row, [number]>("SELECT * FROM task ORDER BY created DESC LIMIT ?").all(most).map(read);
  running = () => this.db.query<Row, []>("SELECT * FROM task WHERE state = 'rodando'").all().map(read);
  next = (paid: boolean) => {
    const row = this.db.query<Row, [number]>("SELECT * FROM task WHERE state = 'na_fila' AND paid = ? ORDER BY created LIMIT 1").get(Number(paid));
    return row && read(row);
  };

  /** Moves it on, unless it is already in another state than [from]. */
  move(id: string, from: State, to: State, error: string | null = null): boolean {
    const ended = to === "falhou" || to === "cancelada" ? Date.now() : null;
    return this.db.query("UPDATE task SET state = ?, error = ?, finished = ? WHERE id = ? AND state = ?").run(to, error, ended, id, from).changes > 0;
  }

  setJob = (id: string, job: string) => this.db.query("UPDATE task SET job = ? WHERE id = ?").run(job, id);
  setCost = (id: string, cost: number) => this.db.query("UPDATE task SET cost = ? WHERE id = ?").run(cost, id);

  finish(id: string, text: string | null, made: Made[]): boolean {
    return this.db.query("UPDATE task SET state = 'pronta', text = ?, made = ?, finished = ? WHERE id = ? AND state = 'rodando'")
      .run(text, JSON.stringify(made), Date.now(), id).changes > 0;
  }

  // --- What today took ---

  spent = () => this.db.query<{ usd: number; free: number }, [string]>("SELECT usd, free FROM day WHERE day = ?").get(today()) ?? { usd: 0, free: 0 };
  spend = (usd: number, free: number) =>
    this.db.query("INSERT INTO day (day, usd, free) VALUES (?1, ?2, ?3) ON CONFLICT (day) DO UPDATE SET usd = usd + ?2, free = free + ?3").run(today(), usd, free);

  // --- Files ---

  /** A name nobody can guess. Files are only ever found by one of these. */
  name = (ext: string) => `${random(24)}.${ext}`;
  path = (name: string) => join(this.folder, name);
  file(name: string) {
    return /^[\w-]{32}\.[a-z0-9]{2,4}$/.test(name) && existsSync(this.path(name)) ? Bun.file(this.path(name)) : null;
  }

  async keep(bytes: Uint8Array | string, ext: string): Promise<string> {
    const name = this.name(ext);
    await Bun.write(this.path(name), bytes);
    return name;
  }

  /** Lets go of what is past its time, and of the oldest when there is no room. */
  sweep(days: number, megabytes: number) {
    const now = Date.now();
    this.db.query("DELETE FROM code WHERE until < ?").run(now);
    this.db.query("DELETE FROM session WHERE refresh_until < ?").run(now);
    this.db.query(`DELETE FROM task WHERE state IN ${over} AND finished < ?`).run(now - days * DAY);
    const files = readdirSync(this.folder).map((name) => {
      const { size, mtimeMs } = statSync(this.path(name));
      return { name, size, mtimeMs };
    }).sort((a, b) => a.mtimeMs - b.mtimeMs);
    let room = megabytes * 1024 * 1024 - files.reduce((sum, { size }) => sum + size, 0);
    for (const { name, size, mtimeMs } of files) {
      if (mtimeMs > now - days * DAY && room >= 0) break;
      unlinkSync(this.path(name));
      room += size;
    }
  }
}

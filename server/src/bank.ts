import { createHash } from "node:crypto";
import { mkdirSync, readdirSync, renameSync, statSync } from "node:fs";
import { join } from "node:path";
import type { Config } from "./config";
import { speak } from "./speech";
import { VOICE_NAMES, VOICES, type VoiceName } from "./voices";

/** OpenRouter lets 20 free requests through per minute. 15 leaves some for whoever is talking to the coach. */
const GAP = 4_000;
const SLOWEST = 60_000;
/** How many of the day's free requests are left alone, for what the coach makes up on the spot. */
const SPARE = 100;
/** How many requests go by before asking OpenRouter again how many are left. */
const RECOUNT = 20;
const FIRST_WAIT = 30_000;
const LONGEST_WAIT = 15 * 60_000;
const HOUR = 60 * 60_000;
/** How long the recording steps aside after somebody asks for speech. */
const COURTESY = 10_000;
/** Less than this is not even a word. */
const SMALLEST = 1_000;

/** This many refusals in a row and it is the voice that is gone, not the line that is bad. */
const GONE = 10;

type Job = { text: string; voice: VoiceName; path: string };
type State = "off" | "recording" | "waiting" | "done";

/**
 * Everything the coach is known to say, recorded ahead in every voice while it costs nothing. Each recording is
 * a file, so starting again picks up where it stopped. It is one request at a time and never above the limits.
 */
export class Bank {
  private readonly ready = new Map<string, number>();
  /** A line in every voice before the next line, so that no voice is left behind. */
  private readonly jobs: Job[];
  private refused = 0;
  private state: State = "off";
  private why = "";
  private until = 0;
  private busyUntil = 0;
  private gap = GAP;

  /** @param sleep replaced in the tests, which have no days to wait. */
  constructor(
    private readonly config: Config,
    lines: string[],
    private readonly sleep: (ms: number) => Promise<void> = Bun.sleep,
  ) {
    this.jobs = lines.flatMap((text) => VOICE_NAMES.map((voice) => ({ text, voice, path: this.path(text, voice) })));
    for (const voice of VOICE_NAMES) {
      mkdirSync(this.folder(voice), { recursive: true });
      for (const file of readdirSync(this.folder(voice))) {
        if (file.endsWith(".mp3")) this.ready.set(join(this.folder(voice), file), statSync(join(this.folder(voice), file)).size);
      }
    }
  }

  /** The recording of [text], if there is one. */
  find(text: string, voice: VoiceName): string | null {
    const path = this.path(text, voice);
    return this.ready.has(path) ? path : null;
  }

  /** Somebody is waiting for the coach to speak, which matters more than recording. */
  makeWay() {
    this.busyUntil = Date.now() + COURTESY;
  }

  progress() {
    const done = this.jobs.filter((job) => this.ready.has(job.path));
    return {
      state: this.state,
      ...(this.why && { why: this.why }),
      ...(this.state === "waiting" && { until: new Date(this.until).toISOString() }),
      done: done.length,
      total: this.jobs.length,
      percent: this.jobs.length ? Math.floor((done.length / this.jobs.length) * 100) : 100,
      megabytes: Math.round(done.reduce((sum, job) => sum + this.ready.get(job.path)!, 0) / 100_000) / 10,
      refused: this.refused,
      voices: Object.fromEntries(VOICE_NAMES.map((voice) => [voice, done.filter((job) => job.voice === voice).length])),
    };
  }

  /** Records whatever is missing. It only ends when there is nothing left. */
  async record() {
    let missing = this.jobs.filter((job) => !this.ready.has(job.path));
    const refusals = new Map<VoiceName, number>();
    let left = 0;
    let recount = 0;
    let wait = FIRST_WAIT;
    this.log(`${missing.length} to record`);
    while (missing.length) {
      if (recount-- <= 0) {
        const allowed = await this.allowance();
        if (allowed === null) {
          recount = 0;
          await this.pause(wait, "OpenRouter did not say how many requests are left");
          wait = Math.min(wait * 2, LONGEST_WAIT);
          continue;
        }
        left = allowed;
        recount = RECOUNT;
      }
      if (left <= 0) {
        recount = 0;
        await this.pause(untilTomorrow(), "the free requests of today are used up");
        continue;
      }
      while (Date.now() < this.busyUntil) await this.sleep(this.busyUntil - Date.now());
      await this.sleep(this.gap);

      this.state = "recording";
      this.why = "";
      left--;
      const job = missing[0]!;
      const answer = await this.make(job);
      if (answer === "ok") {
        missing.shift();
        refusals.delete(job.voice);
        wait = FIRST_WAIT;
        this.gap = Math.max(GAP, this.gap * 0.9);
        if (missing.length % 50 === 0) this.log(`${missing.length} to go`);
      } else if (answer.status === 400) {
        // It is about this line, so the next one may well work. It gets another chance at the next start.
        missing.shift();
        this.refused++;
        const inARow = (refusals.get(job.voice) ?? 0) + 1;
        refusals.set(job.voice, inARow);
        this.log(`a line was refused in ${job.voice}`);
        if (inARow === GONE) {
          this.log(`giving up on ${job.voice}, check its id in voices.ts`);
          missing = missing.filter(({ voice }) => voice !== job.voice);
        }
      } else if ([401, 402, 403, 404].includes(answer.status)) {
        // The key, the credits, or a free model that is no longer there. Somebody has to look at it.
        await this.pause(HOUR, `OpenRouter answered ${answer.status} for ${this.config.BANK_MODEL}`);
      } else {
        if (answer.status === 429) this.gap = Math.min(this.gap * 2, SLOWEST);
        recount = 0;
        await this.pause(Math.max(answer.wait, wait), answer.status ? `OpenRouter answered ${answer.status}` : "OpenRouter is out of reach");
        wait = Math.min(wait * 2, LONGEST_WAIT);
      }
    }
    this.state = "done";
    this.why = "";
    this.log(`done, ${this.progress().megabytes} MB`);
  }

  private async make(job: Job): Promise<"ok" | { status: number; wait: number }> {
    try {
      const answer = await speak(this.config, { model: this.config.BANK_MODEL, text: job.text, voice: job.voice, format: "mp3" }, AbortSignal.timeout(60_000));
      if (!answer.ok) {
        await answer.body?.cancel();
        return { status: answer.status, wait: askedToWait(answer.headers) };
      }
      const audio = await answer.arrayBuffer();
      if (!answer.headers.get("content-type")?.startsWith("audio/mpeg") || audio.byteLength < SMALLEST) return { status: 502, wait: 0 };
      // Under another name until it is whole, or a restart halfway would leave half a sentence behind.
      await Bun.write(`${job.path}.part`, audio);
      renameSync(`${job.path}.part`, job.path);
      this.ready.set(job.path, audio.byteLength);
      return "ok";
    } catch (error) {
      console.error(`voice bank ${(error as Error).name}`);
      return { status: 0, wait: 0 };
    }
  }

  /** How many more recordings today has room for, or null if there is no telling. */
  private async allowance(): Promise<number | null> {
    if (!this.config.BANK_MODEL.endsWith(":free")) return Infinity;
    try {
      const answer = await fetch(`${this.config.OPENROUTER_URL}/api/v1/key`, {
        headers: { authorization: `Bearer ${this.config.OPENROUTER_API_KEY}` },
        signal: AbortSignal.timeout(20_000),
      });
      const { data } = (await answer.json()) as { data?: { free_model_daily_requests?: { limit: number; remaining: number } } };
      const today = data?.free_model_daily_requests;
      return today ? today.remaining - Math.min(SPARE, Math.floor(today.limit / 10)) : null;
    } catch {
      return null;
    }
  }

  private async pause(ms: number, why: string) {
    this.state = "waiting";
    this.why = why;
    this.until = Date.now() + ms;
    this.log(`waiting ${Math.round(ms / 1000)}s, ${why}`);
    await this.sleep(ms);
  }

  private log(what: string) {
    console.log(`voice bank: ${what}`);
  }

  // By the id, so that changing who is behind a name records it again.
  private folder(voice: VoiceName) {
    return join(this.config.BANK_FOLDER, VOICES[voice]);
  }

  private path(text: string, voice: VoiceName) {
    return join(this.folder(voice), `${createHash("sha256").update(text).digest("hex").slice(0, 32)}.mp3`);
  }
}

function askedToWait(headers: Headers): number {
  const seconds = Number(headers.get("retry-after"));
  if (seconds > 0) return seconds * 1000;
  const reset = Number(headers.get("x-ratelimit-reset"));
  return reset > 0 ? Math.max(0, reset - Date.now()) : 0;
}

/** Midnight in UTC is when the free requests start over. A little later, in case the clocks disagree. */
const untilTomorrow = () => 24 * HOUR - (Date.now() % (24 * HOUR)) + 2 * 60_000;

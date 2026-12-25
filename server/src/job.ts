import type { Context } from "hono";
import { streamSSE } from "hono/streaming";

/** Under a minute, which is when phones and proxies give up on a silent connection. */
const HEARTBEAT_MS = 15_000;

/** Something the AI is making. The phone may hang up and come back, and it goes on by itself. */
export class Job<Step> {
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

/** Tells the phone how a job is going, from its start to its end. */
export function live<Step>(c: Context, job: Job<Step>) {
  return streamSSE(c, async (stream) => {
    let gone = false;
    const left = new Promise<void>((resolve) => stream.onAbort(() => {
      gone = true;
      resolve();
    }));
    // Closing does not wait for what is still being written, so the last of it is waited for here.
    let written: Promise<unknown> = Promise.resolve();
    const write = (send: () => Promise<unknown>) => {
      written = written.then(() => (gone ? undefined : send())).catch(() => {});
    };
    // Until something is written the phone does not even know that it was let in.
    write(() => stream.write(": here\n\n"));
    const beat = setInterval(() => write(() => stream.write(": still here\n\n")), HEARTBEAT_MS);
    const leave = job.follow((step) => write(() => stream.writeSSE({ data: JSON.stringify(step) })));
    void left.then(leave);
    await Promise.race([job.over, left]);
    clearInterval(beat);
    leave();
    await Promise.race([written, left]);
  });
}

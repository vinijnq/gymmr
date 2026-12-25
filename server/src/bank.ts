import { createHash } from "node:crypto";
import { existsSync, mkdirSync, renameSync } from "node:fs";
import { join } from "node:path";
import { AiError, refusal } from "./ai";
import type { Config } from "./config";
import { speak } from "./speech";
import { VOICES, type VoiceName } from "./voices";

/** Less than this is not even a word. */
const SMALLEST = 1_000;

/**
 * The coach's own lines, each generated the first time somebody hears it in a voice and kept for everybody
 * from then on. Only these are ever kept: anything else the coach says may be about somebody's health.
 */
export class Bank {
  private readonly lines: Set<string>;
  private readonly making = new Map<string, Promise<ArrayBuffer | AiError>>();

  constructor(private readonly config: Config, lines: string[]) {
    this.lines = new Set(lines);
  }

  /** Whether [text] is one of our own lines, the same for everybody. */
  knows(text: string) {
    return this.lines.has(text);
  }

  /** Where the recording of [text] is, if there is one. */
  find(text: string, voice: VoiceName): string | null {
    const path = this.path(text, voice);
    return this.knows(text) && existsSync(path) ? path : null;
  }

  /**
   * Generates [text] and keeps it. Whoever asks for the same line meanwhile gets the same recording, and it is
   * finished even if they hang up, since it was paid for already.
   *
   * @return the MP3, or why OpenRouter refused.
   */
  record(text: string, voice: VoiceName): Promise<ArrayBuffer | AiError> {
    const path = this.path(text, voice);
    let recording = this.making.get(path);
    if (!recording) {
      recording = this.make(text, voice, path).finally(() => this.making.delete(path));
      this.making.set(path, recording);
    }
    return recording;
  }

  private async make(text: string, voice: VoiceName, path: string): Promise<ArrayBuffer | AiError> {
    const answer = await speak(this.config, { text, voice, format: "mp3" }, AbortSignal.timeout(25_000));
    if (!answer.ok) {
      await answer.body?.cancel();
      return refusal(answer.status, answer.headers);
    }
    const audio = await answer.arrayBuffer();
    if (!answer.headers.get("content-type")?.startsWith("audio/mpeg") || audio.byteLength < SMALLEST) return new AiError("upstream", "sent no sound");
    try {
      // Under another name until it is whole, or a restart halfway would leave half a sentence behind.
      mkdirSync(join(path, ".."), { recursive: true });
      await Bun.write(`${path}.part`, audio);
      renameSync(`${path}.part`, path);
    } catch (error) {
      // A full disk is no reason to stay silent.
      console.error(`voice bank ${(error as Error).name}`);
    }
    return audio;
  }

  // By the id, so that changing who is behind a name records it again.
  private path(text: string, voice: VoiceName) {
    return join(this.config.BANK_FOLDER, VOICES[voice], `${createHash("sha256").update(text).digest("hex").slice(0, 32)}.mp3`);
  }
}

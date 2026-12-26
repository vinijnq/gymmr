import { createHash } from "node:crypto";
import { existsSync, mkdirSync, renameSync } from "node:fs";
import { join } from "node:path";
import { AiError, nameOf } from "./ai";
import type { Config } from "./config";
import { type Maker, Mouth } from "./live";
import { VOICES, type VoiceName } from "./voices";

/** Less than this is not even a word. */
const SMALLEST = 1_000;

/** What each of them makes for keeping. The samples of Inworld always come at the same rate. */
const KINDS: Record<Maker, { end: string; type: string }> = {
  inworld: { end: "pcm", type: "audio/pcm;rate=24000;channels=1" },
  fish: { end: "mp3", type: "audio/mpeg" },
};

export type Recording = { by: Maker; type: string; audio: ArrayBuffer | Bun.BunFile };

/**
 * The coach's own lines, each generated the first time somebody hears it in a voice and kept for everybody
 * from then on. Only these are ever kept: anything else the coach says may be about somebody's health.
 */
export class Bank {
  private readonly lines: Set<string>;
  private readonly making = new Map<string, Promise<Recording | AiError>>();

  constructor(private readonly config: Config, lines: string[], private readonly mouth = new Mouth(config)) {
    this.lines = new Set(lines);
  }

  /** Whether [text] is one of our own lines, the same for everybody. */
  knows(text: string) {
    return this.lines.has(text);
  }

  /** The recording of [text] by whoever speaks right now, if there is one. */
  find(text: string, voice: VoiceName): Recording | null {
    this.mouth.stay();
    const by = this.mouth.maker;
    const path = this.path(text, voice, by);
    return this.knows(text) && existsSync(path) ? { by, type: KINDS[by].type, audio: Bun.file(path) } : null;
  }

  /**
   * Generates [text] and keeps it. Whoever asks for the same line meanwhile gets the same recording, and it is
   * finished even if they hang up, since it was paid for already.
   *
   * @return the recording, or why nobody would make it.
   */
  record(text: string, voice: VoiceName): Promise<Recording | AiError> {
    const key = `${voice}\n${text}`;
    let recording = this.making.get(key);
    if (!recording) {
      recording = this.make(text, voice)
        .catch((error: unknown) => (error instanceof AiError ? error : new AiError("upstream", nameOf(error) ?? "failed")))
        .finally(() => this.making.delete(key));
      this.making.set(key, recording);
    }
    return recording;
  }

  private async make(text: string, voice: VoiceName): Promise<Recording> {
    const signal = AbortSignal.timeout(25_000);
    if (this.mouth.maker === "inworld") {
      try {
        const sound = await this.mouth.say(text, voice, signal);
        const audio = await new Response(sound.audio).arrayBuffer();
        if (sound.by === "inworld" && audio.byteLength >= SMALLEST) return await this.keep(text, voice, "inworld", audio);
        // It is somebody else's by now, and good to hear once.
        if (audio.byteLength >= SMALLEST) return { by: sound.by, type: sound.type, audio };
      } catch (error) {
        if (error instanceof AiError && error.trouble !== "upstream") throw error;
      }
    }
    const { type, audio: stream } = await this.mouth.fish(text, voice, signal, "mp3");
    const audio = await new Response(stream).arrayBuffer();
    if (!type.startsWith("audio/mpeg") || audio.byteLength < SMALLEST) throw new AiError("upstream", "sent no sound");
    return this.keep(text, voice, "fish", audio);
  }

  private async keep(text: string, voice: VoiceName, by: Maker, audio: ArrayBuffer): Promise<Recording> {
    const path = this.path(text, voice, by);
    try {
      // Under another name until it is whole, or a restart halfway would leave half a sentence behind.
      mkdirSync(join(path, ".."), { recursive: true });
      await Bun.write(`${path}.part`, audio);
      renameSync(`${path}.part`, path);
    } catch (error) {
      // A full disk is no reason to stay silent.
      console.error(`voice bank ${(error as Error).name}`);
    }
    return { by, type: KINDS[by].type, audio };
  }

  // By the id, so that changing who is behind a name records it again.
  private path(text: string, voice: VoiceName, by: Maker) {
    return join(this.config.BANK_FOLDER, encodeURIComponent(VOICES[voice][by]), `${createHash("sha256").update(text).digest("hex").slice(0, 32)}.${KINDS[by].end}`);
  }
}

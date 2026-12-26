import { AiError, nameOf, refusal } from "./ai";
import type { Config } from "./config";
import { forInworld } from "./manner";
import { speak } from "./speech";
import { VOICES, type VoiceName } from "./voices";

/** What Inworld makes, in 16 bits and one channel. */
const RATE = 24_000;
/** How long to wait for Inworld to pick up, and for a sound once it has something to say. */
const PICK_UP_MS = 4_000;
const SILENCE_MS = 8_000;
/**
 * Once Inworld refused, Fish Audio says everything until nobody was heard for this long: two voices taking turns in
 * the middle of a workout sound like two coaches.
 */
const CLOSED_MS = 30 * 60_000;
/** Inworld takes 2,000 characters at a time. */
const MOST_TEXT = 1_900;

/** Who made a sound. The phone keeps the two apart, or the coach would change voices from one line to the next. */
export type Maker = "inworld" | "fish";

type Sound = { by: Maker; type: string; audio: ReadableStream<Uint8Array> };

/** Somebody to hand an answer to, bit by bit. */
type Session = {
  say: (text: string) => void;
  /** There is no more to come. */
  end: () => void;
  /** Cuts it short. */
  cancel: () => void;
};

type Listener = { onAudio: (samples: Uint8Array) => void; /** Once, with what went wrong if something did. */ onOver: (error?: AiError) => void };

/** Whole samples only, since a network may well stop in the middle of one. */
function inPairs(onAudio: (samples: Uint8Array) => void) {
  let held: Uint8Array = new Uint8Array(0);
  return (bytes: Uint8Array) => {
    const all = held.length ? Buffer.concat([held, bytes]) : bytes;
    const size = all.length - (all.length % 2);
    held = all.slice(size);
    if (size) onAudio(all.subarray(0, size));
  };
}

/** The coach's voice: Inworld, which speaks while the text is still coming, and Fish Audio when it does not. */
export class Mouth {
  private closed = 0;

  constructor(private readonly config: Config, private readonly now: () => number = Date.now) {}

  /** Whoever took over goes on for as long as somebody is listening. */
  stay() {
    if (this.closed > this.now()) this.closed = this.now() + CLOSED_MS;
  }

  /** Who speaks right now. */
  get maker(): Maker {
    return this.config.LIVE_SPEECH_MODEL !== "off" && this.closed <= this.now() ? "inworld" : "fish";
  }

  private inworld(voice: VoiceName, { onAudio, onOver }: Listener): Session {
    const { OPENROUTER_URL, OPENROUTER_API_KEY, LIVE_SPEECH_MODEL } = this.config;
    // Bun takes headers here, which browsers do not.
    const socket = new WebSocket(`${OPENROUTER_URL.replace(/^http/, "ws")}/api/alpha/realtime?model=${encodeURIComponent(LIVE_SPEECH_MODEL)}`, {
      headers: { authorization: `Bearer ${OPENROUTER_API_KEY}` },
    } as unknown as string[]);
    const waiting: object[] = [];
    const heard = inPairs(onAudio);
    let [opened, spoke, over, mood] = [false, false, false, ""];
    let timer: ReturnType<typeof setTimeout> | undefined;
    const finish = (error?: AiError) => {
      if (over) return;
      over = true;
      clearTimeout(timer);
      socket.close();
      // Told to close halfway is not a reason to go somewhere else the next time. Never having spoken is.
      if (error && !spoke) this.closed = this.now() + CLOSED_MS;
      onOver(error);
    };
    const expect = (ms: number) => {
      clearTimeout(timer);
      timer = setTimeout(() => finish(new AiError("upstream", "voice went silent")), ms);
    };
    const send = (data: object) => {
      if (over) return;
      if (opened) socket.send(JSON.stringify(data));
      else waiting.push(data);
    };
    expect(PICK_UP_MS);
    socket.onopen = () => {
      opened = true;
      clearTimeout(timer);
      send({
        create: {
          voiceId: VOICES[voice].inworld, language: "pt-BR", audioConfig: { audioEncoding: "PCM", sampleRateHertz: RATE },
          // It finds the ends of the sentences by itself, and keeps the intonation from one to the next.
          autoMode: true, autoModeStrategy: "SENTENCE_BOUNDARY",
        },
      });
      if (waiting.length) expect(SILENCE_MS);
      waiting.splice(0).forEach(send);
    };
    socket.onmessage = ({ data }) => {
      let event: any;
      try {
        event = JSON.parse(String(data));
      } catch {
        return;
      }
      const result = event.result ?? event;
      const code = event.status?.code ?? result.status?.code;
      if (event.type === "error") {
        // It ignores some options and goes on.
        if (!/ignored|unsupported_option|unpriced/.test(String(event.error?.code))) finish(new AiError("upstream", `voice ${event.error?.code}`));
        return;
      }
      if (code) return finish(new AiError("upstream", `voice ${code}`));
      if (result.audioChunk?.audioContent) {
        spoke = true;
        expect(SILENCE_MS);
        heard(Buffer.from(result.audioChunk.audioContent, "base64"));
      }
      // Between two sentences there may be nothing to say for as long as the AI takes to write the next.
      if (result.flushCompleted) clearTimeout(timer);
      if (result.contextClosed) finish();
    };
    socket.onerror = () => finish(new AiError("upstream", opened ? "voice broke" : "voice was refused"));
    socket.onclose = ({ code }) => finish(new AiError("upstream", `voice closed ${code}`));
    return {
      say: (text) => {
        const said = forInworld(text, mood);
        mood = said.mood;
        if (opened) expect(SILENCE_MS);
        for (let rest = `${said.text} `; rest.trim();) {
          const cut = rest.length <= MOST_TEXT ? rest.length : rest.lastIndexOf(" ", MOST_TEXT) + 1 || MOST_TEXT;
          send({ sendText: { text: rest.slice(0, cut) } });
          rest = rest.slice(cut);
        }
      },
      end: () => {
        if (opened) expect(SILENCE_MS);
        send({ closeContext: {} });
      },
      cancel: () => {
        if (over) return;
        if (opened) send({ cancelContext: {} });
        over = true;
        clearTimeout(timer);
        socket.close();
      },
    };
  }

  /**
   * Says an answer that is still being written. If Inworld does not make a sound, Fish Audio says all of it once it
   * is all there, in one request.
   *
   * @param onStart the first sound is about to come.
   * @param onOver it was all said, or could not be.
   */
  tell(voice: VoiceName, { onStart, onAudio, onOver }: Listener & { onStart: (by: Maker, rate: number) => void }): Session {
    const stop = new AbortController();
    let [text, started, ended, over] = ["", false, false, false];
    let session: Session | undefined;
    const start = (by: Maker, rate: number) => {
      if (!started) onStart(by, rate);
      started = true;
    };
    const finish = (error?: AiError) => {
      if (over) return;
      over = true;
      onOver(error);
    };
    const fish = async () => {
      if (!text.trim()) return finish();
      try {
        const sound = await this.fish(text.trim(), voice, stop.signal);
        const rate = Number(/rate=(\d+)/.exec(sound.type)?.[1]);
        if (!sound.type.startsWith("audio/pcm") || !rate) throw new AiError("upstream", "sent no sound");
        start("fish", rate);
        const heard = inPairs(onAudio);
        for await (const samples of sound.audio) heard(samples);
        finish();
      } catch (error) {
        if (!stop.signal.aborted) finish(error instanceof AiError ? error : new AiError("upstream", nameOf(error) ?? "failed"));
      }
    };
    if (this.maker === "inworld") {
      session = this.inworld(voice, {
        onAudio: (samples) => {
          start("inworld", RATE);
          onAudio(samples);
        },
        onOver: (error) => {
          session = undefined;
          if (!error || started) return finish(error);
          console.warn(`inworld did not speak: ${error.message}`);
          if (ended) void fish();
        },
      });
    }
    return {
      say: (more) => {
        text += `${more} `;
        session?.say(more);
      },
      end: () => {
        if (ended) return;
        ended = true;
        if (!text.trim()) {
          session?.cancel();
          return finish();
        }
        if (session) session.end();
        else if (!over) void fish();
      },
      cancel: () => {
        over = true;
        stop.abort();
        session?.cancel();
      },
    };
  }

  /** Says a [text] that is all there. The sound comes as it is made. */
  async say(text: string, voice: VoiceName, signal?: AbortSignal): Promise<Sound> {
    if (this.maker === "inworld") {
      try {
        return await this.whole(text, voice, signal);
      } catch (error) {
        signal?.throwIfAborted();
        console.warn(`inworld did not speak: ${nameOf(error)}`);
      }
    }
    return this.fish(text, voice, signal);
  }

  private whole(text: string, voice: VoiceName, signal?: AbortSignal): Promise<Sound> {
    return new Promise((resolve, reject) => {
      let out: ReadableStreamDefaultController<Uint8Array>;
      let session: Session;
      const audio = new ReadableStream<Uint8Array>({ start: (controller) => void (out = controller), cancel: () => session.cancel() });
      session = this.inworld(voice, {
        onAudio: (samples) => {
          out.enqueue(samples);
          resolve({ by: "inworld", type: `audio/pcm;rate=${RATE};channels=1`, audio });
        },
        onOver: (error) => {
          if (error) {
            out.error(error);
            reject(error);
          } else {
            out.close();
            reject(new AiError("upstream", "voice said nothing"));
          }
        },
      });
      signal?.addEventListener("abort", () => {
        session.cancel();
        reject(signal.reason);
      }, { once: true });
      session.say(text);
      session.end();
    });
  }

  /** @param format for what is kept, which takes a lot less room as MP3. */
  async fish(text: string, voice: VoiceName, signal?: AbortSignal, format: "pcm" | "mp3" = "pcm"): Promise<Sound> {
    this.stay();
    const answer = await speak(this.config, { text, voice, format }, signal);
    if (!answer.ok || !answer.body) {
      await answer.body?.cancel();
      throw refusal(answer.status, answer.headers);
    }
    // It carries the sample rate: audio/pcm;rate=44100;channels=1
    return { by: "fish", type: answer.headers.get("content-type") ?? "application/octet-stream", audio: answer.body };
  }
}

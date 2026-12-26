import type { Config } from "./config";
import { refusal } from "./ai";
import { VOICES, type VoiceName } from "./voices";

/** Asks Fish Audio, through OpenRouter, to say something. The audio comes back as it is made. */
export function speak(
  config: Config,
  say: { text: string; voice: VoiceName; format: "pcm" | "mp3" },
  signal?: AbortSignal,
): Promise<Response> {
  return fetch(`${config.OPENROUTER_URL}/api/v1/audio/speech`, {
    method: "POST",
    headers: { authorization: `Bearer ${config.OPENROUTER_API_KEY}`, "content-type": "application/json" },
    body: JSON.stringify({ model: config.SPEECH_MODEL, input: say.text, voice: VOICES[say.voice].fish, response_format: say.format }),
    signal,
  });
}

/** 16 kHz, 16 bits, one channel, after a header of 44 bytes. */
const HEADER = 44;
const BYTES_PER_SECOND = 32_000;

/** How long a recording is, or null if it is not one of those the app makes. */
export function secondsOf(wav: Buffer): number | null {
  const ours = wav.length > HEADER && wav.toString("latin1", 0, 4) === "RIFF" && wav.toString("latin1", 8, 12) === "WAVE" &&
    wav.readUInt16LE(20) === 1 && wav.readUInt16LE(22) === 1 && wav.readUInt32LE(24) === 16_000 && wav.readUInt16LE(34) === 16;
  return ours ? (wav.length - HEADER) / BYTES_PER_SECOND : null;
}

/** Who is speaking and noises, like `<|speaker:0|>` and `[laughter]`, are not something anybody said. */
const spoken = (text: string) => text.replace(/<\|[^|]*\|>/g, " ").replace(/\[[^\]]*\]/g, " ").replace(/\s+/g, " ").trim();

/** Writes down what is said in a recording. It only takes one that is over. */
export async function transcribe(config: Config, wav: Buffer, signal: AbortSignal): Promise<string> {
  const answer = await fetch(`${config.OPENROUTER_URL}/api/v1/audio/transcriptions`, {
    method: "POST",
    headers: { authorization: `Bearer ${config.OPENROUTER_API_KEY}`, "content-type": "application/json" },
    body: JSON.stringify({ model: config.LISTEN_MODEL, language: "pt", input_audio: { data: wav.toString("base64"), format: "wav" } }),
    signal,
  });
  if (!answer.ok) {
    await answer.body?.cancel();
    throw refusal(answer.status, answer.headers);
  }
  const { text } = (await answer.json()) as { text?: string };
  return spoken(text ?? "");
}

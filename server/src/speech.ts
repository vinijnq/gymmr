import type { Config } from "./config";
import { VOICES, type VoiceName } from "./voices";

/** Asks Fish Audio, through OpenRouter, to say something. The audio comes back as it is made. */
export function speak(
  config: Config,
  say: { model: string; text: string; voice: VoiceName; format: "pcm" | "mp3" },
  signal?: AbortSignal,
): Promise<Response> {
  return fetch(`${config.OPENROUTER_URL}/api/v1/audio/speech`, {
    method: "POST",
    headers: { authorization: `Bearer ${config.OPENROUTER_API_KEY}`, "content-type": "application/json" },
    body: JSON.stringify({ model: say.model, input: say.text, voice: VOICES[say.voice], response_format: say.format }),
    signal,
  });
}

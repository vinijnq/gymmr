/**
 * The way to say something is written the way Fish Audio reads it, `[calm, warm] Dói <emphasis>quando</emphasis>?`,
 * by the AI, by the app and in our own lines. Inworld takes other marks: an instruction in English that lasts until
 * the next one, and capitals for what stands out.
 */
const MARK = /\[([^\][]*)\]|<(\w+)>([^<>]*)<\/\2>/g;

/** What a pair around a few words becomes. The ones that are not here stand out. */
const PAIRS: Record<string, string> = { whisper: "whisper", soft: "very quiet", slow: "very slow", fast: "very fast" };

/** The name of a sound, like "sigh", would be made instead of followed, so everything goes in a sentence. */
const instruction = (cue: string) => `[say in a ${cue.toLowerCase().replace(/[^a-z' -]+/g, " ").trim().split(/\s+/).join(" ")} tone]`;

/**
 * @param mood the instruction that was the last to go, since a pair in the middle takes it away.
 * @return [text] for Inworld, and the instruction it ends with.
 */
export function forInworld(text: string, mood = ""): { text: string; mood: string } {
  const said = text.replace(MARK, (_, cue: string | undefined, pair: string | undefined, inside: string | undefined) => {
    if (cue !== undefined) {
      if (!/[a-z]/i.test(cue) || cue.trim().toLowerCase() === "break") return " ";
      mood = instruction(cue);
      return ` ${mood} `;
    }
    const how = PAIRS[pair!];
    return how ? ` [${how}] ${inside} ${mood || "[reset]"} ` : inside!.toUpperCase();
  });
  return { text: said.replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").replace(/ ([.,!?])/g, "$1").trim(), mood };
}

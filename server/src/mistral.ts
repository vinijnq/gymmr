import type { Config } from "./config";

export const CHAT_MODEL = "mistral-5-flash";
/** All the model can write. A tight limit cuts the answer in half whenever it thinks for longer. */
export const MAX_REPLY_TOKENS = 256_000;

export type Call = { id: string; name: string; arguments: string };
type Block = { type: string; text?: string; thinking?: { type: string; text: string }[] };
export type Message = Record<string, unknown> & { role: string };
export type Tool = { name: string; description: string; parameters: object };

/** An object where every field is there and nothing else is, which is what strict tools ask for. */
export const shape = (properties: Record<string, object>) => ({ type: "object", properties, required: Object.keys(properties), additionalProperties: false });

/**
 * Asks once and reads the answer as it streams.
 *
 * @param onThought every piece of its thinking, as it comes. Only to tell how far it is: it may be about somebody's health.
 * @returns what the model wrote, its thinking included, for the next question to carry along: without it the
 *   model loses track of what it was doing. And the tools it called.
 */
async function ask(config: Config, messages: Message[], tools: Tool[], signal: AbortSignal, onThought: (text: string) => void): Promise<{ blocks: Block[]; calls: Call[] }> {
  const answer = await fetch(`${config.MISTRAL_URL}/v1/chat/completions`, {
    method: "POST",
    headers: { authorization: `Bearer ${config.MISTRAL_API_KEY}`, "content-type": "application/json" },
    body: JSON.stringify({
      model: CHAT_MODEL,
      reasoning_effort: "high",
      max_tokens: MAX_REPLY_TOKENS,
      stream: true,
      messages,
      tools: tools.map((tool) => ({ type: "function", function: { ...tool, strict: true } })),
      tool_choice: "any",
      parallel_tool_calls: true,
    }),
    signal,
  });
  if (!answer.ok || !answer.body) {
    await answer.body?.cancel();
    throw new Error(`mistral ${answer.status}`);
  }
  const blocks: Block[] = [];
  const calls = new Map<number, Call>();
  const write = (type: string, text: string) => {
    let last = blocks.at(-1);
    if (last?.type !== type) blocks.push((last = type === "thinking" ? { type, thinking: [{ type: "text", text: "" }] } : { type, text: "" }));
    if (last.thinking) last.thinking[0]!.text += text;
    else last.text += text;
  };
  let finished = false;
  for await (const data of events(answer.body)) {
    if (data === "[DONE]") {
      finished = true;
      break;
    }
    const delta = JSON.parse(data).choices?.[0]?.delta;
    if (typeof delta?.content === "string" && delta.content) write("text", delta.content);
    if (Array.isArray(delta?.content)) {
      for (const block of delta.content as Block[]) {
        if (block.type === "thinking") {
          const thought = (block.thinking ?? []).map((part) => part.text ?? "").join("");
          write("thinking", thought);
          onThought(thought);
        }
        if (block.type === "text" && block.text) write("text", block.text);
      }
    }
    for (const part of delta?.tool_calls ?? []) {
      const index = part.index ?? 0;
      const call = calls.get(index) ?? { id: "", name: "", arguments: "" };
      if (part.id && part.id !== "null") call.id = part.id;
      if (part.function?.name) call.name = part.function.name;
      const more = part.function?.arguments;
      if (more) call.arguments += typeof more === "string" ? more : JSON.stringify(more);
      calls.set(index, call);
    }
  }
  if (!finished) throw new Error("mistral stopped halfway");
  return { blocks, calls: [...calls.values()] };
}

async function* events(body: ReadableStream<Uint8Array>): AsyncGenerator<string> {
  const decoder = new TextDecoder();
  let rest = "";
  for await (const chunk of body) {
    rest += decoder.decode(chunk, { stream: true });
    const lines = rest.split("\n");
    rest = lines.pop()!;
    for (const line of lines) if (line.startsWith("data:")) yield line.slice(5).trim();
  }
  if (rest.startsWith("data:")) yield rest.slice(5).trim();
}

/**
 * Lets the model work with tools until [done]. A tool answers with what came out of it, and a mistake is told
 * back so that the model can put it right.
 *
 * @param use runs one call and says how it went.
 * @param next what to say when the model stopped before the end.
 */
export async function work(
  config: Config,
  messages: Message[],
  tools: Tool[],
  use: (name: string, input: unknown) => string,
  done: () => boolean,
  next: () => string,
  signal: AbortSignal,
  rounds = 14,
  onThought: (text: string) => void = () => {},
): Promise<void> {
  const talk = [...messages];
  for (let round = 0; round < rounds; round++) {
    const { blocks, calls } = await ask(config, talk, tools, signal, onThought);
    signal.throwIfAborted();
    talk.push({
      role: "assistant",
      content: blocks.length ? blocks : "",
      ...(calls.length && { tool_calls: calls.map((call) => ({ id: call.id, type: "function", function: { name: call.name, arguments: call.arguments } })) }),
    });
    for (const call of calls) {
      let input: unknown;
      try {
        input = JSON.parse(call.arguments);
      } catch {
        talk.push({ role: "tool", tool_call_id: call.id, name: call.name, content: "ERRO: o JSON veio cortado. Manda de novo, inteiro." });
        continue;
      }
      talk.push({ role: "tool", tool_call_id: call.id, name: call.name, content: use(call.name, input) });
    }
    if (done()) return;
    if (!calls.length) talk.push({ role: "user", content: next() });
  }
  throw new Error("the plan never got finished");
}

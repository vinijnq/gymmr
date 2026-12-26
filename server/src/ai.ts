import type { Config } from "./config";
import { fit } from "./fit";

/** All a model can write. A tight limit cuts the answer in half whenever it thinks for longer. */
export const MAX_REPLY_TOKENS = 256_000;
/** The most Agnes takes, which counts its thinking too. */
export const AGNES_REPLY_TOKENS = 65_536;
/** OpenRouter may refuse a question when the credits do not cover all it could write, so with few of them left less goes further. */
export const MUSE_REPLY_TOKENS = 65_536;
/** Nobody waits longer than this for the first sign of an answer when there is somebody else to ask. */
const FIRST_SIGN_MS = 20_000;
/** The limit by the minute is back before this. Whatever takes longer is the limit by the day. */
const A_MINUTE_OR_SO = 2 * 60_000;

export type Call = { id: string; name: string; arguments: string };
export type Message = Record<string, unknown> & { role: string };
export type Tool = { name: string; description?: string; parameters?: object };
type Answer = { text: string; thought: string; calls: Call[] };

/** An object where every field is there and nothing else is, which is what strict tools ask for. */
export const shape = (properties: Record<string, object>) => ({ type: "object", properties, required: Object.keys(properties), additionalProperties: false });

/** `ai_quota` is gone until tomorrow or until somebody pays, `ai_busy` passes in a minute, and `upstream` is anything else. */
export type Trouble = "ai_quota" | "ai_busy" | "upstream";

/** The message only has a status, since whatever OpenRouter says may quote the question. */
export class AiError extends Error {
  override name = "AiError";

  /** @param until when the limit is over, in milliseconds, if anybody knows. */
  constructor(readonly trouble: Trouble, status: number | string, readonly until?: number) {
    super(`ai ${status}`);
  }
}

export const troubleOf = (error: unknown): Trouble => (error instanceof AiError ? error.trouble : "upstream");
/** Something to log about [error] that has nothing of what the AI or the person said. */
export const nameOf = (error: unknown) => (error instanceof AiError ? error.message : (error as Error)?.name);

/** Tells apart the reasons there are to refuse. Only the limits of OpenRouter say when they are over. */
export function refusal(status: number, headers: Headers, now = Date.now()): AiError {
  const until = Number(headers.get("x-ratelimit-reset")) || undefined;
  if (status === 402) return new AiError("ai_quota", status);
  if (status !== 429) return new AiError("upstream", status);
  return new AiError(until && until - now > A_MINUTE_OR_SO ? "ai_quota" : "ai_busy", status, until);
}

export type Asking = {
  /** How long it thinks. Less is quicker, and enough when the tools do the sums. */
  effort: "none" | "low" | "medium" | "high";
  /** Whether it has to call something, may, or has to answer now. */
  choice: "required" | "auto" | "none";
  signal: AbortSignal;
  /** How many milliseconds it may think before it has to answer without, for when somebody is waiting. */
  patience?: number;
  /** Whether there is a picture in it, which not every model can see. */
  picture?: boolean;
  parallel?: boolean;
  onThought?: (text: string) => void;
  /** Every piece of what it says to the person, as it comes. */
  onText?: (text: string) => void;
  /** The name of a call as soon as it is known. What goes in it may take a minute more to be written. */
  onStart?: (name: string) => void;
  /** Every piece of what goes in a call, as it comes. */
  onInput?: (text: string) => void;
  /** Every call as soon as it is all there, while the next one is still being written. */
  onCall?: (call: Call) => void;
};

/** OpenRouter names a model by who made it, a slash and the model. Agnes only has its own. */
export const isAgnes = (model: string) => !model.includes("/");
/** Muse always thinks, and does not take orders about when to use a tool: those have to be put in words. */
const isMuse = (model: string) => model.startsWith("meta/");
const ORDERS = { required: "Responde só chamando uma ferramenta, sem escrever texto.", none: "Agora só fala, sem chamar nenhuma ferramenta.", auto: undefined };
const isFree = (model: string) => model.endsWith(":free");
/** What to tell the person when nobody answered: whatever is over the soonest. */
const SOONEST: Trouble[] = ["ai_busy", "upstream", "ai_quota"];

/** The language model: one that answers, and another for when it does not. */
export class Ai {
  /** Until when the free models refuse everything. Asking before that is a wasted trip. */
  private closed: AiError | undefined;

  constructor(private readonly config: Config, private readonly now: () => number = Date.now) {}

  /** Who to ask, in order. OpenRouter goes through its own models by itself, inside one request, unless they are not asked the same way. */
  private models(picture: boolean): string[][] {
    const { CHAT_MODEL, VISION_MODEL, FALLBACK_MODEL, AGNES_API_KEY } = this.config;
    const all = [...new Set([picture ? VISION_MODEL : CHAT_MODEL, FALLBACK_MODEL])].filter((model) => AGNES_API_KEY || !isAgnes(model));
    if (this.closed && this.closed.until! <= this.now()) this.closed = undefined;
    // The limit is of the account and only for free models, so one that is paid for goes on.
    const open = this.closed ? all.filter((model) => !isFree(model)) : all;
    if (!open.length) throw this.closed ?? new AiError("upstream", "has no key");
    return open.reduce<string[][]>((groups, model) => {
      const last = groups.at(-1);
      if (last && ![model, last[0]!].some((one) => isAgnes(one) || isMuse(one))) last.push(model);
      else groups.push([model]);
      return groups;
    }, []);
  }

  /**
   * Asks once, and once more somewhere else if there was no answer. The rest of the answer is read by the
   * function it returns, so that whoever is waiting can be told right away when there is none.
   */
  async open(messages: Message[], tools: Tool[], asking: Asking): Promise<() => Promise<Answer>> {
    const errors: AiError[] = [];
    const groups = this.models(asking.picture ?? false);
    for (const [index, models] of groups.entries()) {
      try {
        return await this.knock(models, messages, tools, asking, index < groups.length - 1);
      } catch (error) {
        asking.signal.throwIfAborted();
        errors.push(error instanceof AiError ? error : new AiError("upstream", nameOf(error) ?? "failed"));
        if (index < groups.length - 1) console.warn(`${models[0]} did not answer: ${errors.at(-1)!.message}`);
      }
    }
    throw errors.sort((one, other) => SOONEST.indexOf(one.trouble) - SOONEST.indexOf(other.trouble))[0]!;
  }

  private async knock(models: string[], messages: Message[], tools: Tool[], asking: Asking, hurry: boolean): Promise<() => Promise<Answer>> {
    const { effort, choice, signal, parallel = true } = asking;
    const start = performance.now();
    const agnes = isAgnes(models[0]!);
    const muse = isMuse(models[0]!);
    const order = muse && tools.length ? ORDERS[choice] : undefined;
    const late = new AbortController();
    const timer = hurry ? setTimeout(() => late.abort(new AiError("upstream", "took too long")), FIRST_SIGN_MS) : undefined;
    const { AGNES_URL, AGNES_API_KEY, OPENROUTER_URL, OPENROUTER_API_KEY } = this.config;
    const answer = await fetch(agnes ? `${AGNES_URL}/v1/chat/completions` : `${OPENROUTER_URL}/api/v1/chat/completions`, {
      method: "POST",
      headers: { authorization: `Bearer ${agnes ? AGNES_API_KEY : OPENROUTER_API_KEY}`, "content-type": "application/json" },
      body: JSON.stringify({
        ...(agnes
          // It either thinks or it does not. A short thing takes it 5 to 15 seconds of thinking and half a second without.
          ? { model: models[0], max_tokens: AGNES_REPLY_TOKENS, stream_options: { include_usage: true }, chat_template_kwargs: { enable_thinking: effort === "medium" || effort === "high" } }
          : muse
            // What goes through is about somebody's health, so only to whoever does not keep it.
            ? { models, max_tokens: MUSE_REPLY_TOKENS, reasoning: { effort: effort === "none" ? "minimal" : effort }, provider: { data_collection: "deny" } }
            : { models, max_tokens: MAX_REPLY_TOKENS, reasoning: { effort } }),
        stream: true,
        messages: agnes ? messages.map(({ reasoning, ...message }) => (reasoning ? { ...message, reasoning_content: reasoning } : message)) : order ? [...messages, { role: "user", content: order }] : messages,
        ...(tools.length && {
          tools: tools.map((tool) => ({ type: "function", function: { ...tool, strict: true } })),
          tool_choice: muse ? "auto" : choice,
          parallel_tool_calls: parallel,
        }),
      }),
      signal: AbortSignal.any([signal, late.signal]),
    }).finally(() => clearTimeout(timer));
    if (!answer.ok || !answer.body) {
      const error = refusal(answer.status, answer.headers, this.now());
      if (error.until && models.some(isFree)) this.closed = error;
      await answer.body?.cancel();
      throw error;
    }
    return () => read(answer.body!, asking, start);
  }

  ask = async (messages: Message[], tools: Tool[], asking: Asking) => (await this.open(messages, tools, asking))();
}

async function read(body: ReadableStream<Uint8Array>, { onThought, onText, onStart, onInput, onCall }: Asking, start: number): Promise<Answer> {
  let [text, thought, model] = ["", "", ""];
  let usage: { prompt_tokens?: number; completion_tokens?: number } = {};
  const calls = new Map<number, Call>();
  const ready = new Set<number>();
  // They come one after the other, so the start of one is the end of all others.
  // Without thinking, Agnes at times makes the same call over and over: once it was 1,196 times, for 70 seconds.
  let stuck = false;
  const settle = (current?: number) => {
    for (const [index, call] of calls) {
      if (index === current || ready.has(index)) continue;
      if ([...ready].some((other) => calls.get(other)!.name === call.name && calls.get(other)!.arguments === call.arguments)) {
        stuck = true;
        calls.delete(index);
        continue;
      }
      ready.add(index);
      onCall?.(call);
    }
  };
  let finished = false;
  for await (const data of events(body)) {
    if (data === "[DONE]") {
      finished = true;
      break;
    }
    const event = JSON.parse(data);
    // Once the answer started, an error can only come inside it.
    if (event.error) throw refusal(Number(event.error.code), new Headers());
    model = event.model ?? model;
    usage = event.usage ?? usage;
    const delta = event.choices?.[0]?.delta;
    // OpenRouter has one name for it and Agnes another.
    const thinking = delta?.reasoning ?? delta?.reasoning_content;
    if (typeof thinking === "string" && thinking) {
      thought += thinking;
      onThought?.(thinking);
    }
    // Agnes leaves empty lines between its thinking and what it says.
    const said = typeof delta?.content !== "string" ? "" : text ? delta.content : delta.content.trimStart();
    if (said) {
      text += said;
      onText?.(said);
    }
    for (const part of delta?.tool_calls ?? []) {
      const index = part.index ?? 0;
      settle(index);
      const call = calls.get(index) ?? { id: `call_${index}`, name: "", arguments: "" };
      if (part.id) call.id = part.id;
      if (part.function?.name) {
        if (!call.name) onStart?.(part.function.name);
        call.name = part.function.name;
      }
      const more = part.function?.arguments;
      if (more) {
        const text = typeof more === "string" ? more : JSON.stringify(more);
        call.arguments += text;
        onInput?.(text);
      }
      calls.set(index, call);
    }
    if (stuck) {
      // The one it had just begun is a copy too, or only a piece.
      for (const index of calls.keys()) if (!ready.has(index)) calls.delete(index);
      finished = true;
      break;
    }
  }
  if (!finished) throw new AiError("upstream", "stopped halfway");
  console.log(`ai ${model} ${Math.round(performance.now() - start)}ms, ${usage.prompt_tokens ?? "?"} tokens in, ${usage.completion_tokens ?? "?"} out`);
  settle();
  return { text, thought, calls: [...calls.values()] };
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

/** What the model did, for the next question to carry along: without its thinking it loses track of what it was doing. */
/** Agnes refuses the whole question when a call from before was cut in half. */
const whole = (json: string) => {
  try {
    JSON.parse(json);
    return json;
  } catch {
    return "{}";
  }
};
const said = ({ text, thought, calls }: Answer): Message => ({
  role: "assistant",
  content: text,
  ...(thought && { reasoning: thought }),
  ...(calls.length && { tool_calls: calls.map((call) => ({ id: call.id, type: "function", function: { name: call.name, arguments: whole(call.arguments) } })) }),
});
const result = (call: Call, content: string): Message => ({ role: "tool", tool_call_id: call.id, name: call.name, content });

/** What a tool is given, in the shape it asked for, and what is wrong with it if it could not be put right. */
function given(call: Call, tools: Tool[]): { input?: unknown; wrong: string[] } {
  const tool = tools.find((one) => one.name === call.name);
  if (!tool) return { wrong: [`não existe ${call.name}. Só existem: ${tools.map((one) => one.name).join(", ")}`] };
  let input: unknown;
  try {
    input = JSON.parse(call.arguments || "{}");
  } catch {
    return { wrong: ["o JSON veio cortado. Manda de novo, inteiro"] };
  }
  const { value, wrong } = fit(tool.parameters ?? {}, input);
  return { input: value, wrong };
}

type Use = (name: string, input: unknown) => string;

/** Runs a call. The tools here check everything themselves, and explain it better than a schema does. */
function run(call: Call, tools: Tool[], use: Use): string {
  const { input, wrong } = given(call, tools);
  if (input === undefined) return `ERRO: ${wrong.join("; ")}.`;
  const said = use(call.name, input);
  return said.startsWith("ERRO") && wrong.length ? `${said}\n- ${wrong.join("\n- ")}` : said;
}

/**
 * Lets the model work with tools until [done]. A tool answers with what came out of it, and a mistake is told
 * back so that the model can put it right.
 *
 * `onThought` gets every piece of its thinking, and `onInput` of what it writes in a tool, as they come. Only to
 * tell how far it is: it may be about somebody's health.
 *
 * @param use runs one call and says how it went. It gets each one as soon as it is written.
 * @param next what is still missing, for when the model stopped before the end.
 */
export async function work(
  ai: Ai, messages: Message[], tools: Tool[], use: Use, done: () => boolean, next: () => string,
  { signal, effort, rounds, onThought, onInput }: { signal: AbortSignal; effort: Asking["effort"]; rounds: number; onThought?: (text: string) => void; onInput?: (text: string) => void },
): Promise<void> {
  const talk = [...messages];
  let lost = false;
  for (let round = 0; round < rounds; round++) {
    const results: Message[] = [];
    // Agnes can think until it runs out and never write any of it. Told to go on, it thinks the same all over
    // again, so the next one writes what is thought already.
    const answer = await ai.ask(talk, tools, { effort: lost ? "low" : effort, choice: "required", signal, onThought, onInput, onCall: (call) => results.push(result(call, run(call, tools, use))) });
    signal.throwIfAborted();
    if (done()) return;
    lost = !answer.calls.length;
    // Told only how each call went, it does again what is ready and forgets the rest.
    talk.push(said(answer), ...results, { role: "user", content: next() });
  }
  throw new Error("the plan never got finished");
}

/**
 * Answers somebody, using tools on the way when it has to. What it says comes out as it is written.
 *
 * @param onText `fresh` marks the start of a new answer: what came before was only on the way to a tool.
 */
export async function reply(
  ai: Ai, messages: Message[], tools: Tool[], use: Use,
  { effort, signal, picture, onText, onStart, rounds = 8 }: { effort: Asking["effort"]; signal: AbortSignal; picture?: boolean; onText: (text: string, fresh: boolean) => void; onStart?: (name: string) => void; rounds?: number },
): Promise<void> {
  const talk = [...messages];
  for (let round = 1; ; round++) {
    let fresh = true;
    const results: Message[] = [];
    const answer = await ai.ask(talk, tools, {
      // With no rounds left it has to say something with what it already has.
      effort, signal, picture, onStart, choice: round < rounds ? "auto" : "none",
      onText: (text) => {
        onText(text, fresh);
        fresh = false;
      },
      onCall: (call) => results.push(result(call, run(call, tools, use))),
    });
    signal.throwIfAborted();
    if (!answer.calls.length || round >= rounds) {
      if (fresh) throw new AiError("upstream", "said nothing");
      return;
    }
    talk.push(said(answer), ...results);
  }
}

/** Opens an answer that gets asked for again, without thinking, when it thinks for too long. Once it has said something it is left alone. */
async function soon(ai: Ai, messages: Message[], tools: Tool[], asking: Asking): Promise<() => Promise<Answer>> {
  if (!asking.patience) return ai.open(messages, tools, asking);
  const late = new AbortController();
  const timer = setTimeout(() => late.abort(), asking.patience);
  const calm = () => clearTimeout(timer);
  const again = (error: unknown) => {
    calm();
    if (!late.signal.aborted || asking.signal.aborted) throw error;
    console.warn("ai thought for too long");
    return ai.open(messages, tools, { ...asking, effort: asking.choice === "none" ? "none" : "low" });
  };
  const hurried: Asking = {
    ...asking,
    signal: AbortSignal.any([asking.signal, late.signal]),
    onText: (text) => {
      calm();
      asking.onText?.(text);
    },
    onCall: (call) => {
      calm();
      asking.onCall?.(call);
    },
  };
  try {
    const rest = await ai.open(messages, tools, hurried);
    return () => rest().finally(calm).catch(async (error) => (await again(error))());
  } catch (error) {
    return again(error);
  }
}

/**
 * Answers a phone that has tools of its own. Words come out as they are written, and calls whole at the end,
 * once they fit what the phone asked for. The model gets one chance to put them right, and only one: each go
 * is one less for today.
 */
export async function forPhone(ai: Ai, messages: Message[], tools: Tool[], asking: Asking): Promise<(onText: (text: string) => void) => Promise<Call[]>> {
  // Said before a call, words are only on the way to it.
  const silent = asking.choice === "required";
  // Told to only speak, Muse may still call something, which nobody is waiting for.
  const mute = asking.choice === "none";
  let write = (_: string) => {};
  const first = await soon(ai, messages, tools, { ...asking, onText: (text) => write(text) });
  return async (onText) => {
    if (!silent) write = onText;
    const look = (answer: Answer) => {
      const read = answer.calls.map((call) => ({ call, ...given(call, tools) }));
      return {
        answer, read, wrong: mute ? !answer.text.trim() : read.some((one) => one.wrong.length) || (silent && !read.length),
        // What cannot be put right goes as it came: the phone checks every value too, and leaves out only the bad ones.
        calls: mute ? [] : read.filter((one) => one.input !== undefined).map(({ call, input }) => ({ ...call, arguments: JSON.stringify(input) })),
      };
    };
    let seen = look(await first());
    if (seen.wrong) {
      const back = seen.read.map(({ call, wrong }) => result(call, wrong.length ? `ERRO: ${wrong.join("; ")}.` : "Certo, mas ainda não valeu."));
      const again = mute ? "Só fala, sem chamar ferramenta." : "Chama a ferramenta de novo, com tudo, do jeito que ela pede.";
      seen = look(await ai.ask([...messages, said(seen.answer), ...back, { role: "user", content: again }], tools, { ...asking, effort: asking.patience ? "low" : asking.effort, onText: mute ? onText : undefined }));
    }
    if (!seen.calls.length && (silent || !seen.answer.text.trim())) throw new AiError("upstream", "said nothing");
    return seen.calls;
  };
}

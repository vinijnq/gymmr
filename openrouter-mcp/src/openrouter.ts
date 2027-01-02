import { lookup } from "node:dns/promises";
import { isIP } from "node:net";
import type { Config } from "./config";
import { extensionFor, extensionOf, secondsOf, soundOf, typeOf, wavOf } from "./media";
import type { Ask, Made, Store } from "./store";

/** What can be asked of a model. Each one has an address of its own at OpenRouter. */
export const KINDS = ["texto", "imagem", "video", "fala", "transcricao", "audio", "embeddings", "rerank", "decisao"] as const;
export type Kind = (typeof KINDS)[number];

/** The names OpenRouter has for what comes out. A model with more than one is taken for the first of these it has. */
const COMES_OUT: [string, Kind][] = [
  ["video", "video"], ["speech", "fala"], ["transcription", "transcricao"], ["embeddings", "embeddings"],
  ["rerank", "rerank"], ["decisions", "decisao"], ["image", "imagem"], ["audio", "audio"], ["text", "texto"],
];

export type Model = {
  id: string;
  name: string;
  description?: string;
  created: number;
  context_length: number | null;
  architecture: { input_modalities: string[]; output_modalities: string[] };
  pricing: Record<string, unknown>;
  supported_parameters: string[];
  supported_voices?: string[] | null;
  top_provider?: { max_completion_tokens?: number | null };
  expiration_date?: string | null;
};

const prices = (model: Model) => Object.entries(model.pricing).filter(([name]) => name !== "discount" && name !== "overrides").map(([, price]) => Number(price));
/** Only what says so in its name and charges for nothing. Some others are at zero for now, and may not be tomorrow. */
export const isFree = (model: Model) => model.id.endsWith(":free") && prices(model).every((price) => price === 0);
export const kindsOf = (model: Model) => COMES_OUT.filter(([out]) => model.architecture.output_modalities.includes(out)).map(([, kind]) => kind);

/**
 * What went wrong, said so that whoever asked can do something about it. [cost] is left out when nothing was charged,
 * like when OpenRouter refuses, and null when something may have been and nobody knows how much.
 */
export class Trouble extends Error {
  readonly status?: number;
  /** How long OpenRouter said to wait. */
  readonly wait?: number;
  readonly cost?: number | null;

  constructor(message: string, more: { status?: number; wait?: number; cost?: number | null } = {}) {
    super(message);
    Object.assign(this, more);
  }
  /** Worth asking again in a while. */
  get passing() {
    return this.status === 429 || this.status === 502 || this.status === 503;
  }
}
/** An answer came, and was charged for, but there is nothing in it. */
const empty = (message: string, answer?: { usage?: { cost?: number } }) => new Trouble(message, { cost: answer?.usage?.cost ?? null });

export type Outcome = { text: string | null; made: Made[]; /** Null when it was charged and nobody said how much. */ cost: number | null };

/** What the person may not set: it is ours to say, goes somewhere else, or swaps the model for one nobody checked the price of. */
const OURS = ["model", "models", "route", "preset", "stream", "stream_options", "callback_url", "output_delivery", "stream_format", "separate_tracks"];
/** What costs money even with a free model. */
const EXTRAS = ["plugins", "web_search_options", "service_tier"];

/** What is wrong with the options, or null. */
export function wrongWith(options: Record<string, unknown>, free: boolean): string | null {
  const ours = OURS.filter((name) => name in options);
  if (ours.length) return `As opções não podem ter ${ours.join(", ")}.`;
  if (!free) return null;
  const extras = EXTRAS.filter((name) => name in options);
  if (extras.length) return `${extras.join(", ")} custa dinheiro mesmo num modelo grátis, então só vai com modelo pago.`;
  const tools = Array.isArray(options.tools) ? options.tools : [];
  return tools.some((tool) => tool?.type !== "function") ? "As ferramentas do próprio OpenRouter custam dinheiro mesmo num modelo grátis. Só dá pra usar as do tipo function." : null;
}

/** How a file of ours is written down in a task: its link stops working long before the task is over. */
const OWN = "own:";
const CATALOG_MS = 10 * 60_000;
/** Longer than any answer should take. */
const PATIENCE_MS = 15 * 60_000;
const VIDEO_PATIENCE_MS = 60 * 60_000;
const MOST_BYTES = 500 * 1024 * 1024;
const MOST_INPUT = 25 * 1024 * 1024;

const str = (value: unknown) => (typeof value === "string" ? value : undefined);

export class OpenRouter {
  private catalog: { models: Model[]; until: number } | undefined;
  /** How long to wait between looks at a video, and at what something cost. Tests do not. */
  pace = { video: 15_000, cost: [1_000, 2_000, 4_000, 8_000, 15_000] };

  constructor(private readonly config: Config, private readonly store: Store) {}

  // --- Asking ---

  private async open(path: string, init: { body?: unknown; signal: AbortSignal }): Promise<Response> {
    const answer = await fetch(`${this.config.OPENROUTER_URL}/api/v1/${path}`, {
      method: init.body ? "POST" : "GET",
      headers: { authorization: `Bearer ${this.config.OPENROUTER_API_KEY}`, ...(init.body ? { "content-type": "application/json" } : {}) },
      body: init.body ? JSON.stringify(init.body) : undefined,
      signal: init.signal,
      // Bun gives up after five minutes of silence, and some models think for longer.
      timeout: false,
    } as RequestInit).catch((error: Error & { code?: string }) => {
      if (init.signal.aborted) throw init.signal.reason;
      // When it breaks halfway the question may have arrived, and then it costs money.
      const arrived = !!init.body && error.code !== "ConnectionRefused" && error.code !== "FailedToOpenSocket";
      throw new Trouble("Não consegui falar com o OpenRouter.", { status: 503, cost: arrived ? null : undefined });
    });
    if (answer.ok) return answer;
    const said: any = await answer.json().catch(() => null);
    throw this.refusal(answer.status, said?.error, answer.headers);
  }

  private refusal(status: number, error: { message?: unknown } | undefined, headers = new Headers()): Trouble {
    const said = (str(error?.message) ?? "").replaceAll(this.config.OPENROUTER_API_KEY, "[chave]").slice(0, 500);
    const after = Number(headers.get("retry-after"));
    const reset = Number(headers.get("x-ratelimit-reset"));
    const wait = after > 0 ? after * 1000 : reset > Date.now() ? reset - Date.now() : undefined;
    const why: Record<number, string> = {
      401: "O OpenRouter recusou a chave do servidor. Confere OPENROUTER_API_KEY.",
      402: "Acabou o crédito no OpenRouter.",
      403: "O OpenRouter barrou o pedido: limite da chave, chave desligada ou conteúdo recusado.",
      429: "O OpenRouter está limitando os pedidos agora.",
    };
    return new Trouble([why[status] ?? `O OpenRouter respondeu ${status}.`, said].filter(Boolean).join(" "), { status, wait });
  }

  /** Errors may come with a 200 too, once it had already started to answer. */
  private async json(path: string, init: { body?: unknown; signal: AbortSignal }): Promise<any> {
    const answer: any = await (await this.open(path, init)).json().catch(() => {
      if (init.signal.aborted) throw init.signal.reason;
      throw new Trouble("A resposta do OpenRouter veio quebrada.", { cost: null });
    });
    if (answer?.error && !answer.status) throw this.refusal(Number(answer.error.code) || 500, answer.error);
    return answer;
  }

  // --- Models ---

  async models(): Promise<Model[]> {
    if (this.catalog && this.catalog.until > Date.now()) return this.catalog.models;
    try {
      const { data } = await this.json("models?output_modalities=all", { signal: AbortSignal.timeout(30_000) });
      this.catalog = { models: data, until: Date.now() + CATALOG_MS };
    } catch (error) {
      // An old list is better than none.
      if (!this.catalog) throw error;
    }
    return this.catalog.models;
  }

  /** What only the lists of each kind say, like how long a video may be. */
  async details(model: Model): Promise<unknown> {
    const lists = ([["video", "videos/models"], ["imagem", "images/models"], ["fala", "audio/speech/models"]] as const)
      .filter(([kind]) => kindsOf(model).includes(kind));
    for (const [, path] of lists) {
      const found = await this.json(path, { signal: AbortSignal.timeout(30_000) }).then(({ data }) => data.find(({ id }: Model) => id === model.id), () => null);
      if (found) return found;
    }
    return null;
  }

  // --- Running a task ---

  /**
   * [left] is how many dollars it may take, or null if it is free. The caller is told as soon as there is a video
   * being made, so that it is not asked for twice.
   */
  async run(ask: Ask, { left, job, onJob, signal }: { left: number | null; job: string | null; onJob: (job: string) => void; signal: AbortSignal }): Promise<Outcome> {
    const patience = AbortSignal.any([signal, AbortSignal.timeout(ask.kind === "video" ? VIDEO_PATIENCE_MS : PATIENCE_MS)]);
    if (ask.kind === "video") return this.video(ask, job, onJob, left, patience);
    const options = (await this.inlined(ask.options)) as Record<string, unknown>;
    const body = { ...options, model: ask.model };
    switch (ask.kind) {
      case "texto":
      case "audio": return this.chat(ask, body, left, patience);
      case "imagem": {
        const images = await this.pictures(ask.files);
        const answer = await this.json("images", { body: { prompt: ask.text, ...(images.length && { input_references: images }), ...body }, signal: patience });
        const made = await Promise.all((answer.data ?? []).map((image: any) =>
          this.keep(Buffer.from(image.b64_json, "base64"), image.media_type ? extensionFor(image.media_type) : str(options.output_format) ?? "png")));
        if (!made.length) throw empty("O modelo não devolveu imagem nenhuma.", answer);
        return this.settled(answer, null, made, left);
      }
      case "fala": return this.speak(ask, body, options, left, patience);
      case "transcricao": {
        const [file] = ask.files;
        const sound = file ? { input_audio: await this.sound(file) } : {};
        const answer = await this.json("audio/transcriptions", { body: { ...sound, ...body }, signal: patience });
        // With times for each word there is more to it than the text.
        return this.settled(answer, answer.words || answer.segments ? JSON.stringify({ ...answer, usage: undefined }) : answer.text ?? "", [], left);
      }
      case "embeddings": {
        const answer = await this.json("embeddings", { body: { input: ask.text, ...body }, signal: patience });
        return this.settled(answer, JSON.stringify(answer.data.map(({ index, embedding }: any) => ({ index, embedding }))), [], left);
      }
      case "rerank": {
        const answer = await this.json("rerank", { body: { query: ask.text, ...body }, signal: patience });
        return this.settled(answer, JSON.stringify(answer.results), [], left);
      }
      case "decisao": {
        const images = await this.pictures(ask.files);
        const answer = await this.json("decisions", { body: { state: images.length ? [ask.text, ...images] : ask.text, ...body }, signal: patience });
        return this.settled(answer, JSON.stringify(answer.answers), [], left);
      }
    }
  }

  private async chat(ask: Ask, body: Record<string, unknown>, left: number | null, signal: AbortSignal): Promise<Outcome> {
    const parts = await Promise.all(ask.files.map((file) => this.part(file)));
    const messages = body.messages ?? [{ role: "user", content: parts.length ? [...(ask.text ? [{ type: "text", text: ask.text }] : []), ...parts] : ask.text }];
    const full: Record<string, unknown> = { ...body, messages };
    // Reading a PDF for a model that cannot is charged by the page, unless it is done by this one.
    if (left === null) full.plugins = [{ id: "file-parser", pdf: { engine: "cloudflare-ai" } }];
    else await this.hold(ask.model, full, left);
    if (ask.kind === "audio") return this.sing(full, left, signal);

    const answer = await this.json("chat/completions", { body: full, signal });
    const choice = answer.choices?.[0];
    if (choice?.error) throw this.refusal(Number(choice.error.code) || 500, choice.error);
    const { content, tool_calls, images } = choice?.message ?? {};
    const made = await Promise.all((images ?? []).map((image: any) => this.data(image.image_url.url)));
    const text = [content, tool_calls?.length && JSON.stringify({ tool_calls }), choice?.finish_reason === "length" && "[cortado no limite de tokens]"].filter(Boolean).join("\n\n");
    if (!text && !made.length) throw empty("O modelo terminou sem responder nada.", answer);
    return this.settled(answer, text || null, made, left);
  }

  /** Keeps one answer in text from going past what is left for today. */
  private async hold(id: string, body: Record<string, unknown>, left: number) {
    const model = (await this.models()).find((one) => one.id === id);
    const price = Number(model?.pricing.completion);
    if (!(price > 0)) return;
    const most = Math.floor(left / price);
    const asked = Number(body.max_completion_tokens ?? body.max_tokens ?? model?.top_provider?.max_completion_tokens ?? Infinity);
    if (most >= asked) return;
    if (most < 16) throw new Trouble("O que sobrou do teto de hoje não paga nem uma frase desse modelo.");
    delete body.max_completion_tokens;
    body.max_tokens = most;
  }

  /** Chat models that answer out loud only do it in pieces. */
  private async sing(body: Record<string, unknown>, left: number | null, signal: AbortSignal): Promise<Outcome> {
    const answer = await this.open("chat/completions", {
      body: { modalities: ["text", "audio"], audio: { voice: "alloy", format: "pcm16" }, ...body, stream: true, stream_options: { include_usage: true } },
      signal,
    });
    const sound: Buffer[] = [];
    let [said, text, rest] = ["", "", ""];
    const whole: { id?: string; usage?: { cost?: number } } = {};
    const decoder = new TextDecoder();
    for await (const bytes of answer.body!) {
      const lines = (rest + decoder.decode(bytes, { stream: true })).split("\n");
      rest = lines.pop()!;
      for (const line of lines) {
        if (!line.startsWith("data:") || line.includes("[DONE]")) continue;
        const event = JSON.parse(line.slice(5));
        if (event.error) throw empty(this.refusal(Number(event.error.code) || 500, event.error).message);
        whole.id = event.id ?? whole.id;
        whole.usage = event.usage ?? whole.usage;
        const delta = event.choices?.[0]?.delta;
        if (delta?.audio?.data) sound.push(Buffer.from(delta.audio.data, "base64"));
        said += delta?.audio?.transcript ?? "";
        text += delta?.content ?? "";
      }
    }
    if (!sound.length) throw empty("O modelo não devolveu som nenhum.");
    return this.settled(whole, said || text || null, [await this.keepSound(Buffer.concat(sound), 24_000)], left);
  }

  private async speak(ask: Ask, body: Record<string, unknown>, options: Record<string, unknown>, left: number | null, signal: AbortSignal): Promise<Outcome> {
    const say = (format: unknown) => this.open("audio/speech", { body: { input: ask.text, response_format: format, ...body }, signal });
    const answer = await say("mp3").catch((error) => {
      // Some only speak in raw samples, and say so like this.
      if (!(error instanceof Trouble) || error.status !== 400 || options.response_format) throw error;
      return say("pcm");
    });
    const type = answer.headers.get("content-type") ?? "";
    let [bytes, text]: [Buffer, string | null] = [await all(answer, signal), null];
    if (type.startsWith("application/json")) {
      // With the time of each word, it all comes together.
      const { audio, words, characters } = JSON.parse(bytes.toString());
      if (!audio) throw empty("O modelo não devolveu som nenhum.");
      [bytes, text] = [Buffer.from(audio, "base64"), JSON.stringify({ words, characters })];
    }
    if (!bytes.length) throw empty("O modelo não devolveu som nenhum.");
    const made = await this.keepSound(bytes, Number(/rate=(\d+)/.exec(type)?.[1]) || 24_000);
    return this.settled({ id: answer.headers.get("x-generation-id") ?? undefined }, text, [made], left);
  }

  private async video(ask: Ask, job: string | null, onJob: (job: string) => void, left: number | null, signal: AbortSignal): Promise<Outcome> {
    if (!job) {
      const options = (await this.inlined(ask.options)) as Record<string, unknown>;
      const [first, last] = await this.pictures(ask.files);
      const frames = [first && { ...first, frame_type: "first_frame" }, last && { ...last, frame_type: "last_frame" }].filter(Boolean);
      const started = await this.json("videos", { body: { prompt: ask.text, ...(frames.length && { frame_images: frames }), ...options, model: ask.model }, signal });
      job = String(started.id);
      onJob(job);
    }
    const path = `videos/${encodeURIComponent(job)}`;
    for (;;) {
      const look = await this.json(path, { signal }).catch((error) => {
        // It goes on being made there, whatever happens to one look at it.
        if (error instanceof Trouble && error.passing) return null;
        throw error instanceof Trouble ? empty(error.message) : error;
      });
      if (look?.status === "completed") {
        const cost = look.usage?.cost ?? (left === null ? 0 : null);
        const made = await Promise.all((look.unsigned_urls?.length ? look.unsigned_urls : [""]).map(async (_: string, index: number) => {
          const content = await this.open(`${path}/content?index=${index}`, { signal });
          const type = content.headers.get("content-type") ?? "";
          const name = this.store.name(type.startsWith("video/") ? extensionFor(type) : "mp4");
          return { id: name, seconds: null, bytes: await save(content, this.store.path(name)) };
        })).catch((error) => {
          // Getting it again is free, so it is worth trying as if the whole task had failed.
          throw error instanceof Trouble && !error.passing ? new Trouble(error.message, { cost }) : error;
        });
        return { text: null, made, cost };
      }
      if (look && !["pending", "in_progress"].includes(look.status)) throw new Trouble(`O vídeo não saiu: ${str(look.error) ?? str(look.error?.message) ?? look.status}.`);
      await pause(this.pace.video, signal);
    }
  }

  /** What it cost, from the answer or from OpenRouter's own records, which take a moment to be written. */
  private async settled(answer: { id?: string; usage?: { cost?: number } }, text: string | null, made: Made[], left: number | null): Promise<Outcome> {
    let cost = typeof answer.usage?.cost === "number" ? answer.usage.cost : left === null ? 0 : null;
    for (const wait of cost === null && answer.id ? this.pace.cost : []) {
      await Bun.sleep(wait);
      const record = await this.json(`generation?id=${encodeURIComponent(answer.id!)}`, { signal: AbortSignal.timeout(10_000) }).catch(() => null);
      if (typeof record?.data?.total_cost !== "number") continue;
      cost = record.data.total_cost;
      break;
    }
    return { text, made, cost };
  }

  // --- Files ---

  private async keep(bytes: Uint8Array, ext: string): Promise<Made> {
    return { id: await this.store.keep(bytes, ext), seconds: secondsOf(bytes, ext), bytes: bytes.length };
  }

  private keepSound(bytes: Buffer, rate: number): Promise<Made> {
    const ext = soundOf(bytes);
    return ext === "pcm" ? this.keep(wavOf(bytes, rate), "wav") : this.keep(bytes, ext);
  }

  private async data(url: string): Promise<Made> {
    const [, type, text] = /^data:([^;,]+);base64,(.*)$/s.exec(url) ?? [];
    if (!type || !text) throw empty("O modelo devolveu uma imagem que não sei ler.");
    return this.keep(Buffer.from(text, "base64"), extensionFor(type));
  }

  private async own(file: string) {
    const name = file.slice(OWN.length);
    const found = this.store.file(name);
    if (!found) throw new Trouble("Um dos arquivos já foi apagado do servidor.");
    return { ext: extensionOf(name), bytes: Buffer.from(await found.arrayBuffer()) };
  }

  /** An address OpenRouter can read: of somebody else as it is, and ours with the file itself in it. */
  private async address(file: string) {
    if (!file.startsWith(OWN)) return file;
    const { ext, bytes } = await this.own(file);
    return `data:${typeOf(ext).split(";")[0]};base64,${bytes.toString("base64")}`;
  }

  private async inlined(value: unknown): Promise<unknown> {
    if (typeof value === "string") return value.startsWith(OWN) ? this.address(value) : value;
    if (Array.isArray(value)) return Promise.all(value.map((one) => this.inlined(one)));
    if (!value || typeof value !== "object") return value;
    return Object.fromEntries(await Promise.all(Object.entries(value).map(async ([name, one]) => [name, await this.inlined(one)])));
  }

  private pictures = (files: string[]) => Promise.all(files.map(async (file) => ({ type: "image_url", image_url: { url: await this.address(file) } })));

  private async sound(file: string) {
    const { ext, bytes } = file.startsWith(OWN) ? await this.own(file) : { ext: extensionOf(new URL(file).pathname), bytes: await download(file) };
    return { data: bytes.toString("base64"), format: ext || "mp3" };
  }

  private async part(file: string) {
    const ext = extensionOf(file.startsWith(OWN) ? file : new URL(file).pathname);
    const type = typeOf(ext);
    if (type.startsWith("audio/")) return { type: "input_audio", input_audio: await this.sound(file) };
    const url = await this.address(file);
    if (type.startsWith("video/")) return { type: "video_url", video_url: { url } };
    if (ext === "pdf") return { type: "file", file: { filename: "arquivo.pdf", file_data: url } };
    return { type: "image_url", image_url: { url } };
  }
}

export const ownFile = (name: string) => OWN + name;

/** Waits, unless it is called off. */
export const pause = (ms: number, signal: AbortSignal) =>
  new Promise<void>((done, fail) => {
    if (signal.aborted) return fail(signal.reason);
    const stop = () => (clearTimeout(timer), fail(signal.reason));
    const timer = setTimeout(() => (signal.removeEventListener("abort", stop), done()), ms);
    signal.addEventListener("abort", stop, { once: true });
  });

async function all(answer: Response, signal: AbortSignal, most = MOST_BYTES): Promise<Buffer> {
  const pieces: Uint8Array[] = [];
  let size = 0;
  for await (const piece of answer.body ?? []) {
    signal.throwIfAborted();
    size += piece.length;
    if (size > most) throw empty("O arquivo é grande demais.");
    pieces.push(piece);
  }
  return Buffer.concat(pieces);
}

/** Straight to the disk, since a video does not have to fit in memory. */
async function save(answer: Response, path: string): Promise<number> {
  const file = Bun.file(path).writer();
  let size = 0;
  for await (const piece of answer.body ?? []) {
    size += piece.length;
    if (size > MOST_BYTES) break;
    file.write(piece);
    await file.flush();
  }
  await file.end();
  if (size && size <= MOST_BYTES) return size;
  await Bun.file(path).delete();
  throw new Trouble(size ? "O vídeo é grande demais." : "O vídeo veio vazio.");
}

/** Whether an address is out on the internet, and not inside the server or the network it is in. */
export function isPublic(address: string): boolean {
  if (isIP(address) === 6) {
    const mapped = /^::ffff:(\d+\.\d+\.\d+\.\d+)$/i.exec(address)?.[1];
    // Everything handed out on the internet so far starts with 2 or 3.
    return mapped ? isPublic(mapped) : /^[23]/.test(address);
  }
  const [a = 0, b = 0] = address.split(".").map(Number);
  return !(a === 0 || a === 10 || a === 127 || a >= 224 || (a === 100 && b >= 64 && b < 128) || (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b < 32) || (a === 192 && (b === 168 || b === 0)) || (a === 198 && (b === 18 || b === 19)));
}

/**
 * Sound has to go to OpenRouter as a file, so it is this server that gets it, and it can reach things the internet
 * cannot. HTTPS only, which nothing inside answers with a certificate for somebody else's name.
 */
async function download(url: string): Promise<Buffer> {
  const { hostname, protocol, port } = new URL(url);
  const addresses = await lookup(hostname.replace(/^\[|\]$/g, ""), { all: true }).catch(() => []);
  if (protocol !== "https:" || port || !addresses.length || !addresses.every(({ address }) => isPublic(address))) throw new Trouble("Não dá pra baixar o áudio desse endereço.");
  const signal = AbortSignal.timeout(60_000);
  const answer = await fetch(url, { redirect: "error", signal }).catch(() => null);
  if (!answer?.ok) throw new Trouble("Não consegui baixar o áudio desse endereço. Ele tem que abrir direto, sem login nem redirecionamento.");
  return all(answer, signal, MOST_INPUT).catch(() => {
    throw new Trouble("O áudio desse endereço passa de 25 MB, ou parou no meio.");
  });
}

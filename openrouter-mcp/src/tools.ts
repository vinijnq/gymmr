import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { z } from "zod";
import type { Config } from "./config";
import { EXTENSIONS, extensionOf } from "./media";
import { isFree, KINDS, type Kind, kindsOf, type Model, type OpenRouter, ownFile, Trouble, wrongWith } from "./openrouter";
import type { Runner } from "./runner";
import type { Signer, Store, Task } from "./store";
import { VOICE_NAMES, VOICES } from "./voices";

const LINK_MS = 60 * 60_000;
const UPLOAD_MS = 15 * 60_000;
const MOST_TASKS = 50;
/** Under a minute, which is when proxies give up on a silent connection. */
const MOST_WAIT = 45;
/** Claude takes about 150,000 characters in one answer, and longer texts are easier to handle as a file. */
const MOST_TEXT = 100_000;
const over = ({ state }: Task) => state !== "na_fila" && state !== "rodando";

/** Links that work for a while, for whoever has them. They are signed, so none has to be stored. */
export class Links {
  constructor(private readonly origin: string, private readonly signer: Signer) {}

  private make(use: "arquivos" | "envios", name: string, ms: number) {
    const until = Date.now() + ms;
    const dot = name.lastIndexOf(".");
    return { url: `${this.origin}/${use}/${name.slice(0, dot)}.${until}.${this.signer.sign(use, `${name}.${until}`)}${name.slice(dot)}`, until };
  }
  file = (name: string) => this.make("arquivos", name, LINK_MS);
  upload = (name: string) => this.make("envios", name, UPLOAD_MS);

  /** The name of the file in the last part of a link, if we made it and, unless [late], it still works. */
  read(use: "arquivos" | "envios", last: string, late = false): string | null {
    const [id, until, signature, ext] = last.split(".");
    if (!id || !until || !signature || !ext || (!late && Number(until) < Date.now())) return null;
    return this.signer.matches(use, `${id}.${ext}.${until}`, signature) ? `${id}.${ext}` : null;
  }

  /** Our own links as the name of the file, so that they go on working for as long as the file is here. */
  own(value: unknown): unknown {
    if (typeof value === "string") {
      if (!value.startsWith(`${this.origin}/arquivos/`)) return value;
      const name = this.read("arquivos", value.slice(`${this.origin}/arquivos/`.length), true);
      if (!name) throw new Trouble("Um dos links daqui está errado. Pega de novo em ver_tarefas.");
      return ownFile(name);
    }
    if (Array.isArray(value)) return value.map((one) => this.own(one));
    if (!value || typeof value !== "object") return value;
    return Object.fromEntries(Object.entries(value).map(([name, one]) => [name, this.own(one)]));
  }
}

const said = (value: Record<string, unknown>) => ({ content: [{ type: "text" as const, text: JSON.stringify(value) }] });
const wrong = (message: string) => ({ isError: true, content: [{ type: "text" as const, text: message }] });
/** Troubles are for whoever asked to read, and everything else is ours alone. */
const safely = <Input>(tool: (input: Input) => Promise<ReturnType<typeof said>> | ReturnType<typeof said>) => async (input: Input) => {
  try {
    return await tool(input);
  } catch (error) {
    if (error instanceof Trouble) return wrong(error.message);
    console.error(`tool ${(error as Error).name}`);
    return wrong("Deu erro no servidor.");
  }
};

/** Prices as people talk about them: by the million for tokens, and as they come for everything else. */
function price(model: Model) {
  const shown = Object.entries(model.pricing).filter(([name, value]) => name !== "overrides" && Number(value) !== 0);
  return Object.fromEntries(shown.map(([name, value]) =>
    ["prompt", "completion", "internal_reasoning", "input_cache_read", "input_cache_write"].includes(name) && Number(value) > 0
      ? [`${name}_por_milhao_usd`, Number((Number(value) * 1e6).toPrecision(6))]
      : [`${name}_usd`, Number(value)]));
}

const brief = (model: Model) => ({
  id: model.id, nome: model.name, tipos: kindsOf(model), entrada: model.architecture.input_modalities, saida: model.architecture.output_modalities,
  gratis: isFree(model), preco: price(model), contexto: model.context_length,
});

const Options = z.record(z.string(), z.unknown());

export function toolsFor({ config, store, openrouter, runner, links }: { config: Config; store: Store; openrouter: OpenRouter; runner: Runner; links: Links }) {
  const today = () => {
    const { usd, free } = store.spent();
    return { gasto_usd: Number(usd.toFixed(6)), teto_usd: config.DAILY_USD, chamadas_gratis: free, limite_gratis: config.DAILY_FREE };
  };

  const show = (task: Task, room: number) => ({
    id: task.id,
    ...(task.label && { rotulo: task.label }),
    modelo: task.ask.model,
    estado: task.state,
    ...(task.error && { motivo: task.error }),
    ...(task.text !== null && (task.text.length <= room ? { texto: task.text } : { texto: task.text.slice(0, 1000), texto_cortado: true })),
    ...(task.made.length && {
      arquivos: task.made.map(({ id, seconds, bytes }) => {
        const { url, until } = links.file(id);
        // Files are let go of a while after they are made, or when there is no more room.
        if (!store.file(id)) return { apagado: true };
        return { url, ...(seconds !== null && { duracao_segundos: Number(seconds.toFixed(3)) }), bytes, link_vence_em: new Date(until).toISOString() };
      }),
    }),
    ...(task.cost !== null && { custo_usd: task.cost }),
    ...(task.state === "pronta" && task.cost === null && { custo_usd: null, aviso: "O OpenRouter não disse o custo, então os modelos pagos param por hoje." }),
    criada_em: new Date(task.created).toISOString(),
  });

  /** Puts them all in the queue, or none. */
  const create = (asks: Parameters<Store["add"]>[0]) => {
    const free = asks.filter(({ paid }) => !paid).length;
    if (free < asks.length && runner.left <= 0) throw new Trouble(runner.closed());
    const used = store.spent().free;
    if (free && used + free > config.DAILY_FREE) throw new Trouble(`O servidor faz até ${config.DAILY_FREE} chamadas grátis por dia e hoje já foram ${used}. Volta às 21h de Brasília, ou com um DAILY_FREE maior.`);
    store.spend(0, free);
    const tasks = store.add(asks);
    runner.pump();
    return said({ tarefas: tasks.map(({ id, label, ask }) => ({ id, ...(label && { rotulo: label }), modelo: ask.model })), hoje: today(), proximo_passo: "Chama ver_tarefas com esses ids pra pegar os resultados." });
  };

  return () => {
    const server = new McpServer({ name: "openrouter", version: "1.0.0" }, {
      instructions: "Chama qualquer modelo do OpenRouter: texto, visão, fala, transcrição, imagem, vídeo e mais. Toda chamada vira uma tarefa: cria com criar_tarefas ou gerar_fala, que devolvem os ids na hora, e pega o resultado com ver_tarefas. Arquivos saem em links que valem 1 hora, e ver_tarefas dá um link novo cada vez.",
    });
    const reading = { readOnlyHint: true, openWorldHint: true };

    server.registerTool("buscar_modelos", {
      title: "Buscar modelos",
      description: "Procura modelos na lista do OpenRouter, com o que cada um recebe e devolve, o preço em dólar e se é grátis. Modelo pago só roda se o servidor tiver um teto de gasto por dia.",
      inputSchema: {
        busca: z.string().max(100).optional().describe("Parte do id, do nome ou da descrição, em inglês"),
        tipo: z.enum(KINDS).optional().describe("O que o modelo faz. fala é texto virando voz, transcricao é voz virando texto, audio é modelo de conversa ou música que devolve som"),
        recebe: z.array(z.enum(["text", "image", "audio", "video", "file"])).optional().describe("O que ele tem que aceitar de entrada. file é PDF"),
        so_gratis: z.boolean().default(false),
        ordem: z.enum(["novos", "baratos"]).default("novos"),
        limite: z.number().int().min(1).max(50).default(15),
        pular: z.number().int().min(0).default(0),
      },
      annotations: reading,
    }, safely(async ({ busca, tipo, recebe, so_gratis, ordem, limite, pular }) => {
      const words = busca?.toLowerCase().split(/\s+/).filter(Boolean) ?? [];
      const found = (await openrouter.models()).filter((model) => {
        const text = `${model.id} ${model.name} ${model.description ?? ""}`.toLowerCase();
        return words.every((word) => text.includes(word)) && (!tipo || kindsOf(model).includes(tipo)) &&
          (recebe ?? []).every((kind) => model.architecture.input_modalities.includes(kind)) && (!so_gratis || isFree(model));
      });
      const cost = (model: Model) => Number(model.pricing.prompt) + Number(model.pricing.completion);
      found.sort(ordem === "novos" ? (a, b) => b.created - a.created : (a, b) => cost(a) - cost(b));
      return said({ total: found.length, modelos: found.slice(pular, pular + limite).map(brief) });
    }));

    server.registerTool("ver_modelo", {
      title: "Ver modelo",
      description: "Tudo sobre um modelo: descrição, opções que aceita, vozes, e em vídeo e imagem as durações, tamanhos e formatos.",
      inputSchema: { modelo: z.string().describe("O id, como fish-audio/s3-pro:free") },
      annotations: reading,
    }, safely(async ({ modelo }) => {
      const model = await find(modelo);
      return said({ ...brief(model), descricao: model.description, opcoes: model.supported_parameters, vozes: model.supported_voices ?? undefined, sai_do_ar_em: model.expiration_date ?? undefined, detalhes: await openrouter.details(model) ?? undefined });
    }));

    const find = async (id: string) => {
      const model = (await openrouter.models()).find((one) => one.id === id);
      if (!model) throw new Trouble(`Não achei o modelo ${id}. Usa o id como aparece em buscar_modelos.`);
      return model;
    };

    server.registerTool("criar_tarefas", {
      title: "Criar tarefas",
      description: [
        "Chama um ou mais modelos. Cada pedido vira uma tarefa e os ids voltam na hora; o resultado sai em ver_tarefas.",
        "texto é o que o modelo recebe: a pergunta, a descrição da imagem ou do vídeo, o que é pra falar, ou a busca no rerank.",
        "arquivos são links https, ou links daqui: imagem, áudio, vídeo ou PDF pra modelo de texto; imagens de referência em imagem; primeiro e último quadro em vídeo; um áudio em transcricao.",
        "opcoes vai direto pra API do OpenRouter com os nomes de lá, como temperature, max_tokens, voice, instructions, aspect_ratio, resolution, duration, language, response_format, messages (conversa inteira no lugar de texto), documents (rerank) ou questions (decisao). Confere em ver_modelo.",
      ].join("\n"),
      inputSchema: {
        tarefas: z.array(z.object({
          modelo: z.string().describe("O id, como aparece em buscar_modelos"),
          texto: z.string().max(400_000).default(""),
          arquivos: z.array(z.url().refine((url) => url.startsWith("https://") || url.startsWith(`${config.PUBLIC_URL}/`), "tem que ser https")).max(16).default([]),
          opcoes: Options.default({}),
          tipo: z.enum(KINDS).optional().describe("Só pra modelo que faz mais de uma coisa, como um que devolve texto e imagem"),
          rotulo: z.string().max(100).optional().describe("Um nome teu pra reconhecer a tarefa depois"),
        })).min(1).max(MOST_TASKS),
      },
      annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: true },
    }, safely(async ({ tarefas }) => create(await Promise.all(tarefas.map(async ({ modelo, texto, arquivos, opcoes, tipo, rotulo }, index) => {
      const fail = (message: string): never => {
        throw new Trouble(tarefas.length > 1 ? `Tarefa ${index + 1}: ${message} Nenhuma foi criada.` : message);
      };
      const model = await find(modelo).catch((error: Error) => (error instanceof Trouble ? fail(error.message) : Promise.reject(error)));
      const kinds = kindsOf(model);
      const kind: Kind = tipo ?? kinds[0] ?? "texto";
      if (!kinds.includes(kind)) fail(`${modelo} não faz ${kind}. Ele faz ${kinds.join(", ")}.`);
      const paid = !isFree(model);
      const bad = wrongWith(opcoes, !paid);
      if (bad) fail(bad);
      if (kind === "transcricao" ? arquivos.length !== 1 && !opcoes.input_audio : !texto && !arquivos.length && !["messages", "input", "prompt", "state"].some((name) => name in opcoes)) {
        fail(kind === "transcricao" ? "Transcrição precisa de um áudio em arquivos, e só um." : "Faltou o texto.");
      }
      if (arquivos.length && ["fala", "embeddings", "rerank"].includes(kind)) fail(`Em ${kind} os arquivos vão dentro de opcoes, do jeito da API do OpenRouter.`);
      return { label: rotulo, paid, ask: { model: modelo, kind, text: texto, files: links.own(arquivos) as string[], options: links.own(opcoes) as Record<string, unknown> } };
    })))));

    server.registerTool("ver_tarefas", {
      title: "Ver tarefas",
      description: "O estado e o resultado das tarefas: na_fila, rodando, pronta, falhou (com o motivo) ou cancelada. Espera até esperar_segundos pra todas acabarem antes de responder. Sem ids, mostra as últimas.",
      inputSchema: {
        ids: z.array(z.string()).max(MOST_TASKS).optional(),
        esperar_segundos: z.number().int().min(0).max(MOST_WAIT).default(25).describe("0 responde na hora"),
      },
      annotations: { readOnlyHint: true, openWorldHint: false },
    }, safely(async ({ ids, esperar_segundos }) => {
      if (!ids?.length) return said({ tarefas: store.latest(20).map((task) => show(task, 300)), hoje: today() });
      const until = Date.now() + esperar_segundos * 1000;
      const look = () => ids.map((id) => store.task(id));
      let tasks = look();
      while (Date.now() < until && tasks.some((task) => task && !over(task))) {
        await Bun.sleep(300);
        tasks = look();
      }
      const shown = tasks.map((task, index) => (task ? show(task, MOST_TEXT / ids.length) : { id: ids[index], estado: "nao_existe", motivo: `Nunca existiu, ou já passou dos ${config.KEEP_DAYS} dias.` }));
      const left = tasks.filter((task) => task && !over(task)).length;
      return said({ ...(left && { faltam: left }), tarefas: shown, hoje: today() });
    }));

    server.registerTool("cancelar_tarefas", {
      title: "Cancelar tarefas",
      description: "Tira da fila ou interrompe. Modelo pago que já começou ainda é cobrado.",
      inputSchema: { ids: z.array(z.string()).min(1).max(MOST_TASKS) },
      annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: true, openWorldHint: false },
    }, safely(({ ids }) => said({ tarefas: ids.map((id) => {
      const done = runner.cancel(id);
      return { id, estado: done === "cancelada" ? done : store.task(id)?.state ?? "nao_existe" };
    }) })));

    server.registerTool("enviar_arquivo", {
      title: "Enviar arquivo",
      description: `Dá um endereço pra mandar um arquivo teu, de até 25 MB, e usar em criar_tarefas. Manda com: curl -T arquivo.png "ENVIO". A resposta traz o link pra pôr em arquivos.`,
      inputSchema: { nome: z.string().max(200).describe(`O nome, com a terminação certa: ${EXTENSIONS.join(", ")}`) },
      annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
    }, safely(({ nome }) => {
      const ext = extensionOf(nome);
      if (!EXTENSIONS.includes(ext)) throw new Trouble(`O nome tem que terminar em ${EXTENSIONS.join(", ")}.`);
      const { url, until } = links.upload(store.name(ext));
      return said({ envio: url, vence_em: new Date(until).toISOString() });
    }));

    server.registerTool("listar_vozes", {
      title: "Listar vozes",
      description: "As vozes brasileiras de gerar_fala.",
      inputSchema: {},
      annotations: { readOnlyHint: true, openWorldHint: false },
    }, () => said({ vozes: VOICE_NAMES.map((id) => ({ id, descricao: VOICES[id].about, id_no_fish: VOICES[id].fish })) }));

    server.registerTool("gerar_fala", {
      title: "Gerar fala",
      description: "Atalho pra criar falas em português do Brasil, uma tarefa pra cada. O resultado em ver_tarefas traz o MP3 e a duração exata em segundos. Dá pra pôr a emoção entre colchetes no meio do texto, em inglês, como [excited], [whispering] ou [sighs].",
      inputSchema: {
        falas: z.array(z.object({
          texto: z.string().min(1).max(5000),
          voz: z.enum(VOICE_NAMES),
          velocidade: z.number().min(0.5).max(2).optional(),
          rotulo: z.string().max(100).optional().describe("Um nome teu, como cena-1"),
        })).min(1).max(MOST_TASKS),
      },
      annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: true },
    }, safely(({ falas }) => create(falas.map(({ texto, voz, velocidade, rotulo }) => ({
      label: rotulo,
      // By the name alone, so that it does not hang on the list of models.
      paid: !config.SPEECH_MODEL.endsWith(":free"),
      ask: { model: config.SPEECH_MODEL, kind: "fala", text: texto, files: [], options: { voice: VOICES[voz].fish, ...(velocidade && { speed: velocidade }) } },
    })))));
    return server;
  };
}

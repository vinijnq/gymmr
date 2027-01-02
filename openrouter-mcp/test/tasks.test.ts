import { expect, test } from "bun:test";
import { createApp } from "../src/app";
import { claude, crmUrl, fresh, KEY, router, sound, start } from "./world";

fresh();

const chat = (content: string, usage: object = {}) => () => Response.json({ id: "gen-1", choices: [{ message: { content }, finish_reason: "stop" }], usage });
const mp3 = () => new Response(sound("lame"), { headers: { "content-type": "audio/mpeg", "x-generation-id": "gen-tts" } });
const until = async (done: () => boolean) => {
  for (let i = 0; i < 400 && !done(); i++) await Bun.sleep(5);
  expect(done()).toBe(true);
};
const gate = () => {
  let open = () => {};
  return { shut: new Promise<void>((done) => (open = done)), open };
};

test("lines for a video come out as MP3, each with its length", async () => {
  const { origin } = start();
  const { client, call } = await claude(origin);
  expect((await client.listTools()).tools.map(({ name }) => name)).toEqual(["buscar_modelos", "ver_modelo", "criar_tarefas", "ver_tarefas", "cancelar_tarefas", "enviar_arquivo", "listar_vozes", "gerar_fala"]);
  const { vozes } = await call("listar_vozes");
  expect(vozes.map(({ id }: any) => id)).toEqual(["feminina", "masculina", "grave"]);

  router.answers["audio/speech"] = mp3;
  const made = await call("gerar_fala", { falas: [{ texto: "Bora treinar.", voz: "masculina", rotulo: "cena-1" }, { texto: "[excited] Mais uma!", voz: "grave" }] });
  expect(made.tarefas).toHaveLength(2);
  expect(made.hoje).toMatchObject({ chamadas_gratis: 2, teto_usd: 0 });
  const { tarefas, faltam } = await call("ver_tarefas", { ids: made.tarefas.map(({ id }: any) => id) });
  expect(faltam).toBeUndefined();
  expect(tarefas[0]).toMatchObject({ rotulo: "cena-1", estado: "pronta", custo_usd: 0, arquivos: [{ duracao_segundos: 2.345, bytes: sound("lame").size }] });
  expect(router.calls().map(({ body }) => body)).toContainEqual({ model: "fish-audio/s3-pro:free", input: "Bora treinar.", voice: vozes[1].id_no_fish, response_format: "mp3" });
  expect(router.calls()[0]!.key).toBe(`Bearer ${KEY}`);

  // Without a login, like whoever downloads it.
  const { url } = tarefas[0].arquivos[0];
  expect(url).toMatch(/\.mp3$/);
  const file = await fetch(url);
  expect([file.status, file.headers.get("content-type"), (await file.arrayBuffer()).byteLength]).toEqual([200, "audio/mpeg", sound("lame").size]);
  const part = await fetch(url, { headers: { range: "bytes=0-9" } });
  expect([part.status, part.headers.get("content-range"), (await part.arrayBuffer()).byteLength]).toEqual([206, `bytes 0-9/${sound("lame").size}`, 10]);
});

test("a link stops working, and looking at the task gives another", async () => {
  const { origin, app } = start();
  const { call, run } = await claude(origin);
  router.answers["audio/speech"] = mp3;
  const [task] = await run({ modelo: "fish-audio/s3-pro:free", texto: "Oi" });
  const url = new URL(task.arquivos[0].url);
  const [id, time, signature, ext] = url.pathname.split("/")[2]!.split(".");
  const get = async (last: string) => (await app.request(`/arquivos/${last}`)).status;
  expect(await get(`${id}.${time}.${signature}.${ext}`)).toBe(200);
  expect(await get(`${id}.${Number(time) + 1}.${signature}.${ext}`)).toBe(404);
  expect(await get(`${id}.${ext}`)).toBe(404);
  const now = Date.now;
  Date.now = () => now() + 61 * 60_000;
  try {
    expect(await get(`${id}.${time}.${signature}.${ext}`)).toBe(404);
  } finally {
    Date.now = now;
  }
  const again = await call("ver_tarefas", { ids: [task.id] });
  expect((await fetch(again.tarefas[0].arquivos[0].url)).status).toBe(200);
});

test("the list of models is looked through by what they do and cost", async () => {
  const { origin } = start();
  const { call } = await claude(origin);
  const free = await call("buscar_modelos", { tipo: "texto", so_gratis: true });
  expect(free.modelos.map(({ id }: any) => id)).toEqual(["acme/chat:free"]);
  expect((await call("buscar_modelos", { busca: "FISH pro" })).total).toBe(2);
  expect((await call("buscar_modelos", { tipo: "texto", recebe: ["image"] })).modelos).toMatchObject([{ id: "acme/chat", gratis: false, preco: { prompt_por_milhao_usd: 1000 } }]);
  router.answers["videos/models"] = () => Response.json({ data: [{ id: "acme/film", supported_durations: [4, 8] }] });
  expect(await call("ver_modelo", { modelo: "acme/film" })).toMatchObject({ tipos: ["video"], detalhes: { supported_durations: [4, 8] } });
  expect(await call("ver_modelo", { modelo: "nope" })).toEqual({ erro: expect.stringContaining("Não achei") });
  // One list serves all of them.
  expect(router.asked.filter(({ path }) => path.startsWith("models?"))).toHaveLength(1);
});

test("every kind of model is asked where it answers", async () => {
  const { origin } = start({ DAILY_USD: "5" });
  const { call, run } = await claude(origin);
  router.answers["chat/completions"] = ({ body }) => body.stream
    ? new Response([{ choices: [{ delta: { audio: { data: Buffer.alloc(24_000).toString("base64"), transcript: "Oi " } } }] }, { choices: [{ delta: { audio: { data: Buffer.alloc(24_000).toString("base64"), transcript: "gente" } } }] }, { choices: [], usage: { cost: 0.01 } }]
        .map((event) => `data: ${JSON.stringify(event)}\n\n`).join("") + "data: [DONE]\n\n")
    : chat("Oi, gente", { cost: 0.002 })();
  router.answers.images = () => Response.json({ data: [{ b64_json: Buffer.from("png").toString("base64"), media_type: "image/png" }], usage: { cost: 0.04 } });
  router.answers["audio/transcriptions"] = () => Response.json({ text: "bora", usage: { cost: 0 } });
  router.answers.embeddings = () => Response.json({ data: [{ index: 0, embedding: [1, 2] }] });
  router.answers.rerank = () => Response.json({ results: [{ index: 1, relevance_score: 0.9 }] });
  router.answers.decisions = () => Response.json({ answers: { ok: { type: "noul", noul: 0.9 } } });

  const sent = await call("enviar_arquivo", { nome: "gravação.mp3" });
  const { arquivo } = (await (await fetch(sent.envio, { method: "PUT", body: sound("lame") })).json()) as { arquivo: string };
  expect((await fetch(sent.envio, { method: "PUT", body: "again" })).status).toBe(404);

  const done = await run(
    { modelo: "acme/chat", texto: "O que tem aqui?", arquivos: ["https://a.com/foto.jpg", "https://a.com/x.pdf"], opcoes: { temperature: 0.2 } },
    { modelo: "acme/draw", texto: "Um halter", opcoes: { aspect_ratio: "9:16" } },
    { modelo: "acme/hear:free", arquivos: [arquivo], opcoes: { language: "pt" } },
    { modelo: "acme/sing", texto: "Canta" },
    { modelo: "acme/embed:free", texto: "peito" },
    { modelo: "acme/rank:free", texto: "peito", opcoes: { documents: ["perna", "supino"] } },
    { modelo: "acme/judge:free", texto: "Cancelar", opcoes: { questions: { ok: { type: "noul" } } } },
    { modelo: "acme/draw", texto: "Oi", tipo: "texto" },
  );
  expect(done.map(({ estado, motivo }: any) => motivo ?? estado)).toEqual(Array(8).fill("pronta"));
  expect(done[0]).toMatchObject({ texto: "Oi, gente", custo_usd: 0.002 });
  expect(done[1]).toMatchObject({ custo_usd: 0.04, arquivos: [{ url: expect.stringMatching(/\.png$/), bytes: 3 }] });
  expect(done[2]).toMatchObject({ texto: "bora" });
  expect(done[3]).toMatchObject({ texto: "Oi gente", arquivos: [{ duracao_segundos: 1, url: expect.stringMatching(/\.wav$/) }] });
  expect(JSON.parse(done[4].texto)).toEqual([{ index: 0, embedding: [1, 2] }]);
  expect(JSON.parse(done[5].texto)[0].index).toBe(1);
  expect(JSON.parse(done[6].texto).ok.noul).toBe(0.9);
  expect((await call("ver_tarefas")).hoje.gasto_usd).toBe(0.054);

  const body = (path: string) => router.calls().find((one) => one.path === path)!.body;
  expect(body("chat/completions")).toEqual({ model: "acme/chat", temperature: 0.2, max_tokens: expect.any(Number), messages: [{ role: "user", content: [
    { type: "text", text: "O que tem aqui?" }, { type: "image_url", image_url: { url: "https://a.com/foto.jpg" } }, { type: "file", file: { filename: "arquivo.pdf", file_data: "https://a.com/x.pdf" } },
  ] }] });
  expect(body("images")).toEqual({ model: "acme/draw", prompt: "Um halter", aspect_ratio: "9:16" });
  expect(body("audio/transcriptions")).toEqual({ model: "acme/hear:free", language: "pt", input_audio: { data: Buffer.from(await sound("lame").arrayBuffer()).toString("base64"), format: "mp3" } });
  expect(body("rerank")).toEqual({ model: "acme/rank:free", query: "peito", documents: ["perna", "supino"] });
});

test("a video is started once and looked at until it is done", async () => {
  const { origin } = start({ DAILY_USD: "5" });
  const { run } = await claude(origin);
  router.answers.videos = () => Response.json({ id: "job 1", status: "pending" }, { status: 202 });
  router.answers["videos/job%201"] = (_, times) => times === 2 ? new Response(null, { status: 502 })
    : Response.json(times < 4 ? { status: "in_progress" } : { status: "completed", unsigned_urls: ["https://x"], usage: { cost: 1.5 } });
  router.answers["videos/job%201/content"] = () => new Response("film", { headers: { "content-type": "video/mp4" } });
  const [task] = await run({ modelo: "acme/film", texto: "Uma academia", arquivos: ["https://a.com/1.png"], opcoes: { duration: 4 } });
  expect(task).toMatchObject({ estado: "pronta", custo_usd: 1.5, arquivos: [{ url: expect.stringMatching(/\.mp4$/), bytes: 4 }] });
  expect(router.calls()).toMatchObject([{ path: "videos", body: { model: "acme/film", prompt: "Uma academia", duration: 4, frame_images: [{ type: "image_url", image_url: { url: "https://a.com/1.png" }, frame_type: "first_frame" }] } }]);

  router.answers["videos/job%201"] = () => Response.json({ status: "failed", error: "moderação" });
  expect((await run({ modelo: "acme/film", texto: "Outra" }))[0]).toMatchObject({ estado: "falhou", motivo: expect.stringContaining("moderação") });
});

test("models that cost money are off until there is a ceiling", async () => {
  const { origin } = start();
  const { run, call } = await claude(origin);
  expect((await run({ modelo: "acme/chat", texto: "Oi" })).erro).toContain("DAILY_USD");
  // The name says free and the price does not.
  expect((await run({ modelo: "acme/trick:free", texto: "Oi" })).erro).toContain("DAILY_USD");
  // None of them is made when one cannot be.
  expect((await run({ modelo: "acme/chat:free", texto: "Oi" }, { modelo: "acme/chat", texto: "Oi" })).erro).toContain("DAILY_USD");
  expect((await call("ver_tarefas")).tarefas).toEqual([]);
  expect(router.calls()).toEqual([]);
});

test("a free model cannot be made to cost money", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  router.answers["chat/completions"] = chat("Oi");
  const ask = (opcoes: object) => run({ modelo: "acme/chat:free", texto: "Oi", opcoes });
  for (const opcoes of [{ model: "acme/chat" }, { models: ["acme/chat"] }, { plugins: [{ id: "web" }] }, { web_search_options: {} }, { tools: [{ type: "openrouter:web_search" }] }, { callback_url: "https://a.com" }, { stream: true }]) {
    expect((await ask(opcoes)).erro).toBeString();
  }
  expect((await ask({ tools: [{ type: "function", function: { name: "x" } }] }))[0].estado).toBe("pronta");
  // Nor does reading a PDF, which is charged by the page unless it is done this way.
  expect(router.calls()).toMatchObject([{ body: { model: "acme/chat:free", plugins: [{ id: "file-parser", pdf: { engine: "cloudflare-ai" } }] } }]);
});

test("what was spent is added up, and the ceiling closes the day", async () => {
  const { origin, app } = start({ DAILY_USD: "0.05" });
  const { run, call } = await claude(origin);
  router.answers["chat/completions"] = chat("Oi", { cost: 0.03 });
  const three = await run({ modelo: "acme/chat", texto: "1" }, { modelo: "acme/chat", texto: "2" }, { modelo: "acme/chat", texto: "3" });
  expect(three.map(({ estado }: any) => estado)).toEqual(["pronta", "pronta", "falhou"]);
  expect(three[2].motivo).toContain("teto");
  // US$ 0.05 pays for 50 tokens at US$ 0.001 each, and then there were US$ 0.02.
  expect(router.calls().map(({ body }) => body.max_tokens)).toEqual([50, 20]);
  expect((await call("ver_tarefas")).hoje.gasto_usd).toBe(0.06);
  expect((await run({ modelo: "acme/chat", texto: "4" })).erro).toContain("teto");
  // Free ones go on.
  expect((await run({ modelo: "acme/chat:free", texto: "5" }))[0].estado).toBe("pronta");
  app.store.db.run("UPDATE day SET day = '2000-01-01'");
  expect((await run({ modelo: "acme/chat", texto: "6" }))[0].estado).toBe("pronta");
});

test("paid ones go one at a time", async () => {
  const { origin } = start({ DAILY_USD: "5" });
  const { run } = await claude(origin);
  let [now, most] = [0, 0];
  router.answers["chat/completions"] = async () => {
    most = Math.max(most, ++now);
    await Bun.sleep(10);
    now--;
    return chat("Oi", { cost: 0.01 })();
  };
  await run(...[1, 2, 3].map((n) => ({ modelo: "acme/chat", texto: `${n}` })));
  expect(most).toBe(1);
});

test("a voice that costs says how much later, and when nobody knows the day is closed", async () => {
  const { origin } = start({ DAILY_USD: "1" });
  const { run, call } = await claude(origin);
  router.answers["audio/speech"] = mp3;
  router.answers["generation?id=gen-tts"] = (_, times) => times === 1 ? new Response(null, { status: 404 }) : Response.json({ data: { total_cost: 0.02 } });
  expect((await run({ modelo: "fish-audio/s3-pro", texto: "Oi" }))[0]).toMatchObject({ estado: "pronta", custo_usd: 0.02 });
  delete router.answers["generation?id=gen-tts"];
  expect((await run({ modelo: "fish-audio/s3-pro", texto: "Oi" }))[0]).toMatchObject({ estado: "pronta", custo_usd: null, aviso: expect.any(String) });
  expect((await call("ver_tarefas")).hoje.gasto_usd).toBe(1);
  expect((await run({ modelo: "fish-audio/s3-pro", texto: "Oi" })).erro).toContain("teto");
});

test("an answer that was charged for and has nothing in it still counts", async () => {
  const { origin } = start({ DAILY_USD: "1" });
  const { run, call } = await claude(origin);
  router.answers["chat/completions"] = chat("", { cost: 0.1 });
  expect((await run({ modelo: "acme/chat", texto: "Oi" }))[0]).toMatchObject({ estado: "falhou", custo_usd: 0.1 });
  router.answers["chat/completions"] = () => Response.json({ error: { code: 400, message: "bad" } }, { status: 400 });
  expect((await run({ modelo: "acme/chat", texto: "Oi" }))[0].estado).toBe("falhou");
  expect((await call("ver_tarefas")).hoje.gasto_usd).toBe(0.1);
  router.answers["chat/completions"] = () => new Response("{ broken");
  await run({ modelo: "acme/chat", texto: "Oi" });
  expect(router.calls()).toHaveLength(3);
  expect((await call("ver_tarefas")).hoje.gasto_usd).toBe(1);
});

test("it waits when OpenRouter is busy, and gives up when the day is over there", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  router.answers["chat/completions"] = (asked, times) => times < 3 ? Response.json({ error: { message: "slow down" } }, { status: 429 }) : chat("Oi")();
  expect((await run({ modelo: "acme/chat:free", texto: "Oi" }))[0].estado).toBe("pronta");
  expect(router.calls()).toHaveLength(3);
  router.answers["chat/completions"] = () => Response.json({ error: { message: "free-models-per-day" } }, { status: 429, headers: { "x-ratelimit-reset": String(Date.now() + 3_600_000) } });
  expect((await run({ modelo: "acme/chat:free", texto: "Oi" }))[0]).toMatchObject({ estado: "falhou", motivo: expect.stringContaining("limitando") });
  expect(router.calls()).toHaveLength(4);
});

test("the key never comes out, whatever OpenRouter says", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  router.answers["chat/completions"] = () => Response.json({ error: { message: `bad key ${KEY}` } }, { status: 401 });
  const [task] = await run({ modelo: "acme/chat:free", texto: "Oi" });
  expect(task.motivo).toContain("OPENROUTER_API_KEY");
  expect(JSON.stringify(task)).not.toContain(KEY);
});

test("a model that only makes raw samples is asked for those", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  router.answers["audio/speech"] = ({ body }) => body.response_format === "mp3" ? Response.json({ error: { message: "only pcm" } }, { status: 400 }) : new Response(new Uint8Array(32_000), { headers: { "content-type": "audio/pcm;rate=16000;channels=1" } });
  expect((await run({ modelo: "fish-audio/s3-pro:free", texto: "Oi" }))[0]).toMatchObject({ estado: "pronta", arquivos: [{ duracao_segundos: 1, url: expect.stringMatching(/\.wav$/) }] });
  // With the time of each word it comes as JSON.
  router.answers["audio/speech"] = async () => Response.json({ audio: Buffer.from(await sound("plain").arrayBuffer()).toString("base64"), media_type: "audio/mpeg", words: [{ word: "Oi", start: 0 }] });
  const [timed] = await run({ modelo: "fish-audio/s3-pro:free", texto: "Oi", opcoes: { timestamp_granularities: ["word"] } });
  expect(timed).toMatchObject({ arquivos: [{ duracao_segundos: 1.045 }], texto: expect.stringContaining('"word":"Oi"') });
});

test("looking does not wait forever, and a task can be called off", async () => {
  const { origin } = start();
  const { call } = await claude(origin);
  const { shut, open } = gate();
  router.answers["audio/speech"] = async () => (await shut, mp3());
  const { tarefas } = await call("gerar_fala", { falas: [1, 2, 3, 4].map((n) => ({ texto: `${n}`, voz: "grave" })) });
  const ids = tarefas.map(({ id }: any) => id);
  const now = await call("ver_tarefas", { ids: [...ids, "t_none"], esperar_segundos: 0 });
  expect(now.faltam).toBe(4);
  expect(now.tarefas.map(({ estado }: any) => estado)).toEqual(["rodando", "rodando", "rodando", "na_fila", "nao_existe"]);
  expect((await call("cancelar_tarefas", { ids: [ids[0], ids[3]] })).tarefas.map(({ estado }: any) => estado)).toEqual(["cancelada", "cancelada"]);
  open();
  const then = await call("ver_tarefas", { ids });
  expect(then.tarefas.map(({ estado }: any) => estado)).toEqual(["cancelada", "pronta", "pronta", "cancelada"]);
  expect((await call("cancelar_tarefas", { ids: [ids[1]] })).tarefas).toEqual([{ id: ids[1], estado: "pronta" }]);
});

test("a paid one called off halfway still counts what it cost", async () => {
  const { origin } = start({ DAILY_USD: "1" });
  const { call } = await claude(origin);
  const { shut, open } = gate();
  router.answers["chat/completions"] = async () => (await shut, chat("Oi", { cost: 0.2 })());
  const { tarefas: [{ id }] } = await call("criar_tarefas", { tarefas: [{ modelo: "acme/chat", texto: "Oi" }] });
  await until(() => router.calls().length === 1);
  await call("cancelar_tarefas", { ids: [id] });
  open();
  await Bun.sleep(30);
  expect((await call("ver_tarefas", { ids: [id] }))).toMatchObject({ tarefas: [{ estado: "cancelada", custo_usd: 0.2 }], hoje: { gasto_usd: 0.2 } });
});

test("after a restart the free ones run again, a video goes on and a paid one is not paid twice", async () => {
  const { app, config } = start({ DAILY_USD: "1" });
  const ask = (model: string, kind: any) => ({ model, kind, text: "Oi", files: [], options: {} });
  const [free, paid, film, queued] = app.store.add([{ paid: false, ask: ask("acme/chat:free", "texto") }, { paid: true, ask: ask("acme/chat", "texto") }, { paid: true, ask: ask("acme/film", "video") }, { paid: false, ask: ask("acme/chat:free", "texto") }]);
  for (const task of [free!, paid!, film!]) app.store.move(task.id, "na_fila", "rodando");
  app.store.setJob(film!.id, "j");
  router.answers["chat/completions"] = chat("Oi");
  router.answers["videos/j"] = () => Response.json({ status: "completed", usage: { cost: 0.5 } });
  router.answers["videos/j/content"] = () => new Response("film");

  const after = createApp(config);
  after.openrouter.pace = { video: 5, cost: [] };
  after.runner.resume();
  await until(() => [free, paid, film, queued].every((task) => !["na_fila", "rodando"].includes(after.store.task(task!.id)!.state)));
  expect([free, paid, film, queued].map((task) => after.store.task(task!.id)!.state)).toEqual(["pronta", "falhou", "pronta", "pronta"]);
  expect(router.calls().map(({ path }) => path)).toEqual(["chat/completions", "chat/completions"]);
});

test("there is a limit to the free ones in a day", async () => {
  const { origin } = start({ DAILY_FREE: "2" });
  const { run } = await claude(origin);
  router.answers["chat/completions"] = chat("Oi");
  const one = { modelo: "acme/chat:free", texto: "Oi" };
  expect((await run(one, one, one)).erro).toContain("DAILY_FREE");
  expect(await run(one, one)).toHaveLength(2);
  expect((await run(one)).erro).toContain("DAILY_FREE");
});

test("old things are let go of, and so is what does not fit", async () => {
  const { origin, app } = start();
  const { run, call } = await claude(origin);
  router.answers["audio/speech"] = mp3;
  const say = { modelo: "fish-audio/s3-pro:free", texto: "Oi" };
  const [first] = await run(say);
  app.store.sweep(7, 100);
  expect((await fetch(first.arquivos[0].url)).status).toBe(200);
  app.store.sweep(7, 0);
  expect((await call("ver_tarefas", { ids: [first.id] })).tarefas[0].arquivos).toEqual([{ apagado: true }]);
  app.store.db.run("UPDATE task SET finished = 1");
  app.store.sweep(7, 100);
  expect((await call("ver_tarefas", { ids: [first.id] })).tarefas[0].estado).toBe("nao_existe");
});

test("a long answer does not fill the conversation", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  router.answers["chat/completions"] = chat("a".repeat(150_000));
  const [task] = await run({ modelo: "acme/chat:free", texto: "Oi" });
  const { url } = task.arquivos[0];
  expect([task.texto, task.texto_cortado, url]).toEqual(["a".repeat(1000), true, expect.stringMatching(/\.txt$/)]);
  expect((await (await fetch(url)).text()).length).toBe(150_000);
});

test("the sound of an address inside the network is not fetched", async () => {
  const { origin } = start();
  const { run } = await claude(origin);
  for (const url of ["https://127.0.0.1/a.mp3", "https://localhost/a.mp3", "https://[::1]/a.mp3"]) {
    expect((await run({ modelo: "acme/hear:free", arquivos: [url] }))[0]).toMatchObject({ estado: "falhou", motivo: expect.stringContaining("endereço") });
  }
  expect((await run({ modelo: "acme/hear:free", arquivos: [`${crmUrl}/a.mp3`] })).erro).toBeString();
});

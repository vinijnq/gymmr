import { afterAll, beforeAll, expect, test } from "bun:test";
import { Database } from "bun:sqlite";
import { existsSync, rmSync } from "node:fs";
import { KEPT_DAYS, Previews, withPreview } from "../src/preview";
import { Store } from "../src/store";
import { website } from "../src/website";

const look = { academia: "Vértice", cor: "1f56b3", visual: "claro", fundo: "foto", treinador: "Bia", logo: ".0.100.1f56b3" };
const picture = async (name: string) => new File([await Bun.file(`web/assets/${name}`).bytes()], "x", { type: "image/webp" });
const form = (value: unknown, files: Record<string, File> = {}) => {
  const body = new FormData();
  body.set("look", typeof value === "string" ? value : JSON.stringify(value));
  for (const [name, file] of Object.entries(files)) body.set(name, file);
  return body;
};
const page = "<html><head><title>gymmr</title>\n<meta property=\"og:title\" content=\"gymmr\">\n</head><body></body></html>";
// The page itself comes out of the build, which the tests don't need.
const made = !existsSync("dist/academias.html");
beforeAll(async () => {
  if (made) await Bun.write("dist/academias.html", page);
});
afterAll(() => {
  if (made) rmSync("dist/academias.html");
});

test("a link with pictures opens with the whole look, and its pictures are made again", async () => {
  const site = website(new Store(":memory:"));
  const answer = await site.request("/previa", { method: "POST", body: form(look, { logo: await picture("eq-bench.webp"), photo: await picture("hero.webp") }) });
  expect(answer.status).toBe(200);
  const { id } = (await answer.json()) as { id: string };
  const opened = await site.request("/academias?previa=" + id);
  const html = await opened.text();
  expect(html).toContain("<title>Prévia do app: Vértice</title>");
  expect(html).toContain('content="noindex"');
  const left = JSON.parse(html.match(/id="previa">(.*?)<\/script>/)![1]!);
  expect(left).toEqual({ look, logo: `/previa/${id}/logo`, photo: `/previa/${id}/photo` });
  for (const [path, widest] of [[left.logo, 480], [left.photo, 1080]] as const) {
    const got = await site.request(path);
    expect([got.status, got.headers.get("Content-Type"), got.headers.get("X-Content-Type-Options")]).toEqual([200, "image/webp", "nosniff"]);
    const { width, format } = await new Bun.Image(await got.arrayBuffer()).metadata();
    expect(format).toBe("webp");
    expect(width).toBeLessThanOrEqual(widest);
  }
});

test("what is not a picture, or not from our page, is not kept", async () => {
  const site = website(new Store(":memory:"));
  const send = (body: FormData | string, headers = {}) => site.request("/previa", { method: "POST", body, headers });
  const logo = await picture("eq-bench.webp");
  const text = (words: string, type: string) => new File([words], "x.png", { type });
  expect((await send(form(look, { logo: text("<svg xmlns='http://www.w3.org/2000/svg' onload='alert(1)'/>", "image/png") }))).status).toBe(400);
  expect((await send(form(look, { logo: text("<script>alert(1)</script>", "image/webp") }))).status).toBe(400);
  expect((await send(form(look, { logo: new File([(await logo.bytes()).slice(0, 400)], "x", { type: "image/webp" }) }))).status).toBe(400);
  expect((await send(form(look))).status).toBe(400);
  expect((await send(form({ ...look, cor: "red" }, { logo }))).status).toBe(400);
  expect((await send(form("{", { logo }))).status).toBe(400);
  expect((await send("{}", { "Content-Type": "application/json" })).status).toBe(415);
  expect((await send(form(look, { logo }), { "Sec-Fetch-Site": "cross-site" })).status).toBe(403);
  expect((await send(form(look, { logo: new File([new Uint8Array(3_000_000)], "x") }))).status).toBe(413);
  expect((await site.request("/previa")).status).toBe(404);
  for (const path of ["/previa/x/logo", "/previa/AAAAAAAAAAAA/logo", "/previa/AAAAAAAAAAAA/look"]) expect((await site.request(path)).status).toBe(404);
  // A link that is gone still opens the page.
  const gone = await site.request("/academias?previa=AAAAAAAAAAAA");
  expect(gone.status).toBe(200);
  expect(await gone.text()).not.toContain('id="previa"');
});

test("one address can only make so many in a day", async () => {
  const site = website(new Store(":memory:"));
  const logo = await picture("eq-bench.webp");
  const from = (address: string) => site.request("/previa", { method: "POST", body: form(look, { logo }), headers: { "X-Forwarded-For": address } });
  for (let i = 0; i < 20; i++) expect((await from(`${i}.0.0.1, 10.0.0.1`)).status).toBe(200);
  expect((await from("9.9.9.9, 10.0.0.1")).status).toBe(429);
  expect((await from("10.0.0.2")).status).toBe(200);
});

test("a link nobody opens is erased, and one that is opened stays", async () => {
  // What the page says is what happens.
  expect(await Bun.file("web/look.ts").text()).toContain(`KEPT_DAYS = ${KEPT_DAYS};`);
  let today = "2027-01-01";
  const kept = new Previews(new Database(":memory:", { strict: true }), () => today);
  const pictures = { logo: new Uint8Array([1]), photo: null };
  const [left, used] = [kept.save({ cor: "1f56b3" }, pictures)!, kept.save({ cor: "1f56b3" }, pictures)!];
  today = "2027-03-20";
  expect(kept.open(used)).toEqual({ look: { cor: "1f56b3" }, logo: true, photo: false });
  today = "2027-04-10";
  kept.save({ cor: "1f56b3" }, pictures);
  expect(kept.open(left)).toBeNull();
  expect(kept.open(used)).not.toBeNull();
});

test("a name cannot get out of where it is written", () => {
  const kept = new Previews(new Database(":memory:", { strict: true }));
  const academia = `</title><script>$&"'`;
  const id = kept.save({ academia, cor: "1f56b3" }, { logo: null, photo: null })!;
  const html = withPreview(page, kept, id);
  expect(html.match(/<script/g)).toHaveLength(1);
  expect(html.match(/<\/title>/g)).toHaveLength(1);
  expect(JSON.parse(html.match(/id="previa">(.*?)<\/script>/)![1]!).look.academia).toBe(academia);
});

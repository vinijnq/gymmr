import { expect, test } from "bun:test";
import { existsSync, readdirSync } from "node:fs";
import { renderToStaticMarkup } from "react-dom/server";
import exercises from "../catalog/exercises.json";
import { App } from "./App";
import { equipment, possible, survey, total } from "./equipment";
import layers from "./layers.json";
import { pages, type Page } from "./pages";
import { linkTo, pack, unpack } from "./look";
import { measure } from "./picture";
import { cleanName, contrast, type Gym, initials, INK, inkOn, type Logo, NAME_LENGTH, newGym, palette, plate, WHITE } from "./theme";

test("every page links to the others, and nothing links to an id that is not there", () => {
  const html = Object.fromEntries((Object.keys(pages) as Page[]).map((page) => [page, renderToStaticMarkup(<App page={page} />)]));
  for (const page of Object.values(html)) {
    for (const path of ["/", "/sala", "/academias", "/entrar"]) expect(page).toContain(`href="${path}"`);
    expect(page.replace(/<[^>]+>/g, " ")).not.toMatch(/\b(?:tu|teus?|tuas?|contigo|ti)\b/i);
    // The license of the equipment asks for credit wherever its pictures are.
    expect(page).toContain("creativecommons.org/licenses/by/4.0/");
    // And the one of the drawings, with these very words.
    expect(page).toMatch(/<a href="https:\/\/repdb\.co"[^>]*>Exercise data by RepDB \(repdb\.co\)<\/a>/);
  }
  expect(html.academias).toContain('href="/sala#perguntas"');
  expect(html.sala).toContain('id="perguntas"');
});

test("the pages say what a gym has to know before it signs", () => {
  const room = renderToStaticMarkup(<App page="sala" />);
  expect(room).toContain("usar para treinar os modelos");
  expect(room).toContain("não existe painel para o professor");
  // The same thing the panel of a gym's owner does, see test/panel.test.ts.
  expect(room).toContain("nunca aparecem para a academia");
  expect(room).toContain("Se ele aceitar, aparecem também os dias em que treinou no mês");
  expect(renderToStaticMarkup(<App page="academias" />)).toContain("uma prévia dela");
});

test("the first page is for students, says what they have to know, and calls the owner of a gym", () => {
  const first = renderToStaticMarkup(<App page="index" />);
  for (const words of ['href="/cadastro"', 'href="/entrar"', "R$ 19,90", "Nada é cobrado por enquanto", "Android 8", "para treinar os modelos", "Você é dono de academia?"]) expect(first).toContain(words);
});

test("every link to sign in or sign up gives its place to the way on, for whoever is in", async () => {
  for (const page of Object.keys(pages) as Page[]) {
    const links = [...renderToStaticMarkup(<App page={page} />).matchAll(/<a [^>]*href="\/(entrar|cadastro|plano|painel)"[^>]*>/g)];
    // One without `data-way` would be there for everybody.
    for (const [link] of links) expect(link).toContain('data-way="');
    const to = (way: string) => links.filter(([link]) => link.includes(`data-way="${way}"`)).length;
    expect(["painel", "cadastro", "plano"].map(to)).toEqual(Array(3).fill(page === "index" ? 3 : 1));
  }
  const css = await Bun.file("web/site.css").text();
  for (const way of ["painel", "cadastro", "plano"]) expect(css).toContain(`html[data-way="${way}"] a[data-way]:not([data-way="${way}"])`);
});

test("a room only counts exercises it has everything for", () => {
  const room = ["Dumbbells", "Bench", "Barbell", "SquatRack"] as const;
  const { found, next } = survey(room);
  expect(found).toEqual(exercises.filter((one) => one.needs.every((need) => (room as readonly string[]).includes(need))));
  expect(next!.more).toBe(possible([...room, next!.item.id]).length - found.length);
  expect(survey(equipment.map(({ id }) => id)).found.length).toBe(total);
  expect(survey([]).missing.length).toBeGreaterThan(0);
});

test("the room knows all the equipment of the catalog, and has every picture it shows", () => {
  expect(new Set<string>(equipment.map(({ id }) => id))).toEqual(new Set(exercises.flatMap((one) => one.needs)));
  const assets = readdirSync("web/assets");
  for (const view of ["wide", "tall"] as const) {
    expect(assets).toContain(`${view}-room.webp`);
    expect(layers[view].items.map(({ model }) => model).sort()).toEqual(equipment.map(({ model }) => model).sort());
    for (const { model } of equipment)
      for (const part of ["item", "tint", "shade"]) expect(assets).toContain(`${view}-${model}-${part}.webp`);
  }
  for (const page of Object.keys(pages) as Page[])
    for (const [, file] of renderToStaticMarkup(<App page={page} />).matchAll(/src(?:Set)?="\/assets\/([^"]+)"/g))
      expect(existsSync("web/assets/" + file)).toBe(true);
});

test("a name that is too long loses whole words", () => {
  expect(cleanName("Academia Corpo em Forma")).toBe("Academia Corpo em Forma");
  expect(cleanName("Academia  Corpo em Forma do Jardim Botânico")).toBe("Academia Corpo em Forma do");
  expect(cleanName("x".repeat(50)).length).toBe(NAME_LENGTH);
});

test("words stay readable on any color", () => {
  expect(inkOn("#ffffff")).toBe(INK);
  expect(inkOn("#000000")).toBe(WHITE);
  const steps = ["00", "33", "66", "99", "cc", "ff"];
  for (const r of steps)
    for (const g of steps)
      for (const b of steps)
        for (const light of [false, true]) {
          const { ground, strong, onStrong, words, flat, onFlat } = palette({ color: "#" + r + g + b, light });
          expect(contrast(light ? INK : "#f7f7f7", ground)).toBeGreaterThan(12);
          expect(contrast(words, ground)).toBeGreaterThanOrEqual(4.5);
          expect(contrast(onStrong, strong)).toBeGreaterThanOrEqual(4.2);
          expect(contrast(onFlat, flat)).toBeGreaterThanOrEqual(4.2);
          expect(contrast(strong, ground)).toBeGreaterThanOrEqual(light ? 1.4 : 1.7);
        }
});

test("a link says the whole look, old links still open, and odd ones do no harm", async () => {
  const gym: Gym = { ...newGym, name: "CT Leão & Filhos", color: "#d9b400", light: true, cover: "cor", coach: "Bia", phrase: "Bora, 100% hoje?", room: ["Dumbbells", "Rower"] };
  const params = new URLSearchParams(new URLSearchParams(pack(gym)).toString());
  expect({ ...newGym, ...unpack((key) => params.get(key)) }).toEqual(gym);
  const old = new URLSearchParams("academia=CT%20Le%C3%A3o&cor=1f56b3");
  expect({ ...newGym, ...unpack((key) => old.get(key)) }).toEqual({ ...newGym, name: "CT Leão", color: "#1f56b3" });
  const odd = new URLSearchParams("cor=red&visual=x&fundo=foto&aparelhos=zz&treinador=" + "a".repeat(99));
  expect({ ...newGym, ...unpack((key) => odd.get(key)) }).toEqual({ ...newGym, coach: "a".repeat(18) });
  globalThis.location ??= { href: "https://example.org/sala" } as Location;
  expect(await linkTo(gym)).toStartWith("https://example.org/academias?academia=CT+Le%C3%A3o+%26+Filhos&cor=d9b400&");
});

/** A picture of one color with a box of another in the middle. */
function drawn(w: number, h: number, back: number[], front: number[]) {
  const data = new Uint8ClampedArray(w * h * 4);
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++) data.set(x >= w * 0.25 && x < w * 0.75 && y >= h * 0.25 && y < h * 0.75 ? front : back, (y * w + x) * 4);
  return data;
}
test("a logo loses its margin, says its color, and never disappears", () => {
  const clear = measure(drawn(40, 20, [0, 0, 0, 0], [31, 86, 179, 255]), 40, 20)!;
  expect(clear).toMatchObject({ edge: "", box: [10, 5, 29, 14], color: "#1f56b3", dark: 0, light: 0, ratio: 2 });
  expect(measure(drawn(40, 20, [255, 255, 255, 255], [20, 20, 20, 255]), 40, 20)).toMatchObject({ edge: "#ffffff", box: [10, 5, 29, 14], color: "", dark: 1 });
  expect(measure(drawn(40, 20, [180, 20, 30, 255], [255, 255, 255, 255]), 40, 20)).toMatchObject({ edge: "#b4141e", color: "#b4141e", light: 1 });
  expect(measure(drawn(8, 8, [255, 255, 255, 255], [255, 255, 255, 255]), 8, 8)).toBeNull();
  const logo = (rest: Partial<Logo>): Logo => ({ src: "", edge: "", dark: 0, light: 0, color: "", ratio: 1, ...rest });
  expect(plate(logo({ dark: 1 }), "#1a1a1c")).toBe(WHITE);
  expect(plate(logo({ dark: 1 }), "#ffffff")).toBe("");
  expect(plate(logo({ light: 1 }), "#ffffff")).toBe(INK);
  expect(plate(logo({ light: 1 }), "#1a1a1c")).toBe("");
  expect(plate(logo({ color: "#1f56b3" }), "#1f56b3")).toBe(WHITE);
  expect(plate(logo({ edge: "#b4141e" }), "#1a1a1c")).toBe("#b4141e");
});

test("a gym with no logo has its letters", () => {
  expect(["Academia Corpo em Forma", "CT Leão", "Vértice", "Academia", "", "  ", "🏋️ 24h Fit"].map(initials)).toEqual(["CF", "CL", "V", "A", "SA", "SA", "2F"]);
});

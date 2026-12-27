import { expect, test } from "bun:test";
import { existsSync, readdirSync } from "node:fs";
import { renderToStaticMarkup } from "react-dom/server";
import exercises from "../catalog/exercises.json";
import { App } from "./App";
import { equipment, possible, survey, total } from "./equipment";
import layers from "./layers.json";
import { pages, type Page } from "./pages";
import { cleanName, INK, inkOn, NAME_LENGTH, WHITE } from "./theme";

test("every page links to the others, and nothing links to an id that is not there", () => {
  const html = Object.fromEntries((Object.keys(pages) as Page[]).map((page) => [page, renderToStaticMarkup(<App page={page} />)]));
  for (const page of Object.values(html)) {
    for (const path of ["/", "/sala", "/academias", "/entrar"]) expect(page).toContain(`href="${path}"`);
    expect(page.replace(/<[^>]+>/g, " ")).not.toMatch(/\b(?:tu|teus?|tuas?|contigo|ti)\b/i);
    // The license of the equipment asks for credit wherever its pictures are.
    expect(page).toContain("creativecommons.org/licenses/by/4.0/");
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
});

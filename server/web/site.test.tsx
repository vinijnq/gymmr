import { expect, test } from "bun:test";
import { existsSync, readdirSync } from "node:fs";
import { renderToStaticMarkup } from "react-dom/server";
import exercises from "../catalog/exercises.json";
import { App } from "./App";
import { equipment, possible, survey, total } from "./equipment";
import { twoLines, write } from "./letters";
import { pages, type Page } from "./pages";
import { inkOn, INK, CREAM, paint, walls } from "./theme";

test("every page links to the others, and nothing links to an id that is not there", () => {
  const html = Object.fromEntries((Object.keys(pages) as Page[]).map((page) => [page, renderToStaticMarkup(<App page={page} />)]));
  for (const page of Object.values(html)) for (const path of ["/", "/sala", "/alunos"]) expect(page).toContain(`href="${path}"`);
  expect(html.index).toContain('href="/sala#perguntas"');
  expect(html.sala).toContain('id="perguntas"');
});

test("the pages say what a gym has to know before it signs", () => {
  const room = renderToStaticMarkup(<App page="sala" />);
  expect(room).toContain("usar pra treinar os modelos");
  expect(room).toContain("não existe painel pro professor");
  expect(room).toContain("creativecommons.org/licenses/by/4.0/");
  expect(renderToStaticMarkup(<App page="alunos" />)).toContain("pra treinar os modelos");
  expect(renderToStaticMarkup(<App page="index" />)).toContain("uma prévia dela");
});

test("a room only counts exercises it has everything for", () => {
  const room = ["Dumbbells", "Bench", "Barbell", "SquatRack"] as const;
  const { found, next } = survey(room);
  expect(found).toEqual(exercises.filter((one) => one.needs.every((need) => (room as readonly string[]).includes(need))));
  expect(next!.more).toBe(possible([...room, next!.item.id]).length - found.length);
  expect(survey(equipment.map(({ id }) => id)).found.length).toBe(total);
  expect(survey([]).missing.length).toBeGreaterThan(0);
});

test("the room knows all the equipment of the catalog, and has every file it shows", () => {
  expect(new Set<string>(equipment.map(({ id }) => id))).toEqual(new Set(exercises.flatMap((one) => one.needs)));
  const assets = readdirSync("web/assets");
  for (const { model } of equipment)
    for (const file of [`${model}.glb`, `${model}_shadow.png`, `eq-${model}.webp`]) expect(assets).toContain(file);
  for (const page of Object.keys(pages) as Page[])
    for (const [, file] of renderToStaticMarkup(<App page={page} />).matchAll(/src="\/assets\/([^"]+)"/g))
      expect(existsSync("web/assets/" + file)).toBe(true);
});

test("the sign can write Brazilian names", () => {
  for (const mark of "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789&-.'+!/ÁÂÃÀÇÉÊÍÓÔÕÚÜ") expect(write(mark).path).not.toBe("");
  expect(write("ção").path).toBe(write("ÇÃO").path);
  expect(write("AÇÃO").path).not.toBe(write("ACAO").path);
  expect(write("💪").width).toBe(4);
  expect(twoLines("IRON MUSCLE SÃO JOSÉ")).toEqual(["IRON MUSCLE", "SÃO JOSÉ"]);
  expect(twoLines("IRON")).toEqual(["IRON"]);
});

test("words stay readable on any wall", () => {
  for (const [, wall] of walls) expect([INK, CREAM]).toContain(paint(wall).text);
  expect(inkOn("#ffffff")).toBe(INK);
  expect(inkOn("#000000")).toBe(CREAM);
});

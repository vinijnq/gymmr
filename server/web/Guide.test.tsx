import { expect, test } from "bun:test";
import { renderToStaticMarkup } from "react-dom/server";
import { App } from "./App";
import exercises from "../catalog/exercises.json";

test("the guide is discoverable and all its chapter links have targets before hydration", () => {
  const page = renderToStaticMarkup(<App page="guia" />);
  for (const id of ["implantacao", "acesso", "equipamentos", "treino", "dados", "planos", "duvidas"]) {
    expect(page).toContain('href="#' + id + '"');
    expect(page).toContain('<section id="' + id + '"');
  }
  expect(renderToStaticMarkup(<App page="index" />)).toContain('href="/guia"');
});

test("the example room excludes exercises missing even one required piece of equipment", () => {
  const page = renderToStaticMarkup(<App page="guia" />);
  const room = new Set(["Dumbbells", "Bench", "Barbell", "SquatRack"]);
  for (const exercise of exercises) {
    expect(page.includes("<li>" + exercise.name + "</li>")).toBe(exercise.needs.every((item) => room.has(item)));
  }
});

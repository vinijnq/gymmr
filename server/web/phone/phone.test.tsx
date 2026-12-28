import { expect, test } from "bun:test";
import { renderToStaticMarkup } from "react-dom/server";
import { frameAt } from "./Drawing";
import { snack } from "./Food";
import { progressIn } from "./Growth";
import { Launch } from "./Launch";
import { Brand } from "./parts";
import { chestDay, exercises, fitted, lastOf, legDay, number, weeks, weeksIn } from "./plan";
import { SHOWN } from "../../src/shown";
import { newGym, type Gym } from "../theme";
import { equipment } from "../equipment";
import { Setup } from "./Setup";
import { AppScreens } from "./Tabs";
import { adjust, answer, asks, busy, complete, current, doneSets, easier, fewer, first, hurry, hurts, start, totalSets, undo, undoSet } from "./session";

test("the phones only show exercises that the catalog has", () => {
  for (const [id, one] of Object.entries(exercises)) expect(one.id).toBe(id);
  for (const { workouts } of weeks) for (const { items } of workouts) for (const { id, swap } of items) for (const one of [id, swap?.id ?? id]) expect(exercises[one]?.name).toBeTruthy();
});

test("too heavy goes down to the light load once, and can be taken back", () => {
  const before = start(legDay);
  const lighter = easier(before);
  expect(current(lighter)!.kg).toBe(70);
  expect(lighter.note!.changes).toEqual(["Agachamento livre: 80\u00a0kg → 70\u00a0kg"]);
  expect(easier(lighter).note!.say).toContain("carga leve");
  expect(undo(lighter).blocks).toEqual(before.blocks);
  expect(current(easier(start(chestDay)))!.kg).toBe(55);
});

test("a set is done with the load of then, rests, and can be taken back even in another exercise", () => {
  let session = start(legDay);
  session = complete(session, "Na medida", 1000);
  expect(session.restUntil).toBe(151_000);
  expect(current(session)!.done).toEqual([{ kg: 80, reps: 8, feel: "Na medida" }]);
  session = undo(complete(easier(session), "Pesado", 0));
  expect(current(session)!.done.map(({ kg }) => kg)).toEqual([80, 70]);
  const moved = first(session, "leg-curl");
  expect(current(moved)!.id).toBe("leg-curl");
  expect(current(undoSet(moved))!.id).toBe("squat");
  expect(doneSets(undoSet(moved))).toBe(1);
  let all = start(legDay);
  while (current(all)) all = complete(all, "Fácil", 0);
  expect(doneSets(all)).toBe(totalSets(all));
  expect(all.restUntil).toBe(0);
});

test("the other buttons do what the app does", () => {
  const legs = start(legDay);
  expect(current(busy(legs))!.id).toBe("db-goblet-squat");
  expect(current(fewer(legs))!.reps).toBe(6);
  expect(hurry(legs).note!.changes).toEqual(["Tirei Panturrilha com halteres"]);
  // A knee that hurts takes the squat and the leg press out, and a back only changes the squat.
  expect(hurts(legs, "Joelho", "Knee").blocks.map(({ id }) => id)).toEqual(["leg-curl", "dumbbell-calf-raise"]);
  expect(hurts(legs, "Lombar", "LowerBack").blocks[0]!.id).toBe("db-goblet-squat");
  expect(hurts(legs, "Punho", "Wrist").note!.changes[0]).toContain("não força aí");
  expect(current(adjust(legs, -3, 0))).toMatchObject({ kg: 0 });
  const said = answer(legs, asks[0]);
  expect(current(said)).toMatchObject({ kg: 72, rest: 180 });
  expect(undo(said).blocks).toEqual(legs.blocks);
  expect(totalSets(answer(legs, asks[1]))).toBeLessThan(totalSets(legs));
});

test("the server hands out the drawings of these phones, and no other", () => {
  expect([...SHOWN].sort()).toEqual(Object.keys(exercises).sort());
});

test("the drawings move at the pace of the app", () => {
  // There and back, with a rest at both ends, as `frame` in Sprites.kt.
  expect([0, 539, 540, 629, 630, 1169, 1170, 1709, 1710, 2339, 2340].map((at) => frameAt(at, 9))).toEqual([0, 0, 1, 1, 2, 7, 8, 8, 7, 1, 0]);
  expect([0, 999, 1000, 1999, 2000].map((at) => frameAt(at, 2))).toEqual([0, 0, 1, 1, 0]);
  expect(frameAt(5000, 1)).toBe(0);
});

test("the snack is what TACO says", async () => {
  const { alimentos }: { alimentos: { nome: string; kcal: number; p: number }[] } = await Bun.file("food/ferramentas/taco.json").json();
  const of = (name: string) => alimentos.find((food) => food.nome === name)!;
  const banana = of("Banana, prata, crua");
  const yogurt = of("Iogurte, natural");
  expect(snack.kcal).toBe(Math.round(banana.kcal * 1.6) + Math.round(yogurt.kcal * 2));
  expect(snack.protein).toBeCloseTo(banana.p * 1.6 + yogurt.p * 2, 0);
});

test("every screen can be drawn, and says numbers as in Brazil", () => {
  expect(number(1338)).toBe("1.338");
  expect(number(12.5)).toBe("12,5");
  for (const tab of ["Hoje", "Treino", "Dieta"] as const) expect(renderToStaticMarkup(<AppScreens tab={tab} />)).toContain("Dieta");
  const diary = renderToStaticMarkup(<AppScreens tab="Dieta" />);
  for (const words of ["Calorias restantes", "762 kcal consumidas", "1.338", "Buscar alimento"]) expect(diary).toContain(words);
  expect(diary).not.toContain("Anotar e conversar");
  expect(renderToStaticMarkup(<AppScreens going />)).toContain("Tá pesado");
  for (const from of ["pain", "week", "gym"] as const) expect(renderToStaticMarkup(<Setup from={from} />)).toContain("<h4");
});

test("a gym only trains with what it has, and nobody does the same exercise twice", () => {
  const every = equipment.map(({ id }) => id);
  expect(weeksIn(every)).toEqual(weeks);
  expect(weeksIn(null)).toEqual(weeks);
  // Every room there can be, out of what these workouts use.
  const used = ["Dumbbells", "Barbell", "Bench", "SquatRack", "CableCrossover", "LatPulldown", "LegPress", "LegExtension", "LegCurl"];
  for (let bits = 0; bits < 2 ** used.length; bits++) {
    const room = used.filter((_, at) => (bits >> at) & 1);
    for (const { workouts } of weeksIn(room))
      for (const { items, day } of workouts) {
        expect(new Set(items.map(({ id }) => id)).size).toBe(items.length);
        expect(items.length).toBeGreaterThan(1);
        const sample = weeks.some((week) => week.workouts.some((one) => one.day === day && one.items === items));
        for (const item of items) {
          expect(item.kg).toBeGreaterThan(0);
          expect(item.light).toBeLessThanOrEqual(item.kg);
          if (!sample) for (const id of [item.id, item.swap?.id ?? item.id]) expect(exercises[id]!.needs.every((need) => room.includes(need))).toBe(true);
        }
      }
    expect(progressIn(room).length).toBeGreaterThan(1);
  }
  const small = fitted(chestDay, ["Dumbbells", "Bench"]).items;
  expect(small.map(({ id }) => id)).toEqual(["db-bench-press", "incline-db-press", "db-fly", "overhead-tricep-extension"]);
  expect([small[0]!.kg, lastOf(small[0]!)]).toEqual([24, 22]);
});

test("with a gym around it, the app says nothing of ours, on any screen", () => {
  const gym: Gym = { ...newGym, name: "Vértice", coach: "Bia", phrase: "Bora, hoje é dia de peito." };
  const own = (screen: React.ReactNode, as = gym) => renderToStaticMarkup(<Brand value={as}>{screen}</Brand>);
  for (const cover of ["sala", "cor", "ilustracao"] as const)
    for (const light of [false, true]) {
      const as = { ...gym, cover, light };
      for (const tab of ["Hoje", "Treino", "Dieta"] as const) expect(own(<AppScreens tab={tab} />, as)).not.toContain("gymmr");
      expect(own(<AppScreens going />, as)).not.toContain("gymmr");
      for (const moment of ["home", "opening"] as const) {
        const outside = own(<Launch moment={moment} opened={false} go={() => {}} />, as);
        expect(outside).toContain("Vértice");
        expect(outside).not.toContain("gymmr");
      }
    }
  const today = own(<AppScreens day={0} />);
  expect(today).toContain("<b>Bia:</b> Bora, hoje é dia de peito.");
  expect(own(<Launch moment="home" opened={false} go={() => {}} />)).toContain("Bia: Bora, hoje é dia de peito.");
  // Ours stays as it was.
  expect(renderToStaticMarkup(<AppScreens />)).toContain("gymmr");
  expect(renderToStaticMarkup(<AppScreens />)).not.toContain("class=\"cover");
});

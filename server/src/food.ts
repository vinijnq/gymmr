import { Hono } from "hono";
import { z } from "zod";
import { FOODS, search } from "../food/ferramentas/ferramentas";
import { addDays, Day, Id } from "./data";
import { DIARY_DAYS, type Dietitian, Talk } from "./diet";
import { live } from "./job";
import type { Quota } from "./quota";
import type { Store } from "./store";

type Env = { Variables: { person: string } };

const Weights = z.object({ weights: z.array(z.object({ day: Day, kg: z.number().min(20).max(400).nullable() })).min(1).max(1_000) });
const Grams = z.number().min(0).max(3_000);
const Meal = z.object({
  key: Id, day: Day, name: z.string().trim().min(1).max(40),
  items: z.array(z.object({ id: z.number().int(), grams: Grams.min(1), weighed: z.boolean().default(false) })).min(1).max(500),
});
/** One from the menu, by where it is there. */
const Planned = z.object({ key: Id, day: Day, planned: z.object({ day: z.number().int().min(0), meal: z.number().int().min(0) }) });
const FOOD = new Map(FOODS.map((one) => [one.id, one]));

/**
 * What people weigh and eat. As in `/v1/training`, whose it is comes from the session and nothing else, and
 * none of it is logged.
 */
export function food(store: Store, dietitian: Dietitian, meals: Quota, diets: Quota) {
  const app = new Hono<Env>();
  const body = async (request: { json: () => Promise<unknown> }) => request.json().catch(() => null);

  app.get("/", (c) => c.json(dietitian.view(c.var.person)));

  app.put("/weights", async (c) => {
    const sent = Weights.safeParse(await body(c.req));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    store.saveWeights(c.var.person, sent.data.weights);
    return c.json({ ok: true });
  });

  /** The table, for whoever wants to pick the food by hand. It works without the AI. */
  app.get("/search", (c) => {
    const { foods, note } = search((c.req.query("q") ?? "").slice(0, 1_000));
    return c.json({
      note: note ?? "",
      foods: foods.map((one) => ({
        id: one.id, name: one.nome, kcal: one.kcal, protein: one.p, carbs: one.c, fat: one.g,
        sizes: Object.entries(one.medidas ?? {}).flatMap(([name, grams]) => (typeof grams === "number" ? [{ name, grams }] : [])),
      })),
    });
  });

  app.post("/meals", async (c) => {
    const { person } = c.var;
    const sent = z.union([Meal, Planned]).safeParse(await body(c.req));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    const state = dietitian.state(person);
    if (state.stopped) return c.json({ error: "numbers_off" }, 409);
    // The phone sends again whatever it did not hear back about.
    if (state.diary.some((one) => one.chave === sent.data.key)) return c.json({ ok: true });
    let name: string;
    let items: object[];
    if ("planned" in sent.data) {
      const { planned } = sent.data;
      const meal = (state.menu as { dias: { refeicoes: { nome: string; itens: object[] }[] }[] } | undefined)?.dias[planned.day]?.refeicoes[planned.meal];
      if (!meal) return c.json({ error: "no_menu" }, 409);
      name = meal.nome;
      items = meal.itens.map((item) => ({ ...item, certeza: "medida" }));
    } else {
      if (sent.data.items.some((one) => !FOOD.has(one.id))) return c.json({ error: "bad_request" }, 400);
      name = sent.data.name;
      items = sent.data.items.map((one) => ({ nome: FOOD.get(one.id)!.nome, alimento_id: one.id, gramas: one.grams, certeza: one.weighed ? "pesado" : "medida", valores: null, contem: [] }));
    }
    const { said } = dietitian.use(person, "registrar_comida", { anotar: true, fecha_o_dia: false, dia: sent.data.day, refeicao: name, substitui: null, itens: items }, sent.data.key);
    return said.startsWith("ERRO") ? c.json({ error: "bad_request" }, 400) : c.json({ ok: true });
  });

  /** New amounts for what is in a meal, in the same order. Zero takes the item out. */
  app.put("/meals/:id", async (c) => {
    const { person } = c.var;
    const sent = z.object({ grams: z.array(Grams).min(1).max(500) }).safeParse(await body(c.req));
    const meal = dietitian.state(person).diary.find((one) => one.id === c.req.param("id"));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    if (!meal || meal.itens.length !== sent.data.grams.length) return c.json({ error: "changed" }, 409);
    const items = meal.itens.flatMap((item, index) => {
      const grams = sent.data.grams[index]!;
      // Somebody looked at it and put it right, which is worth more than a photo.
      const sure = grams !== item.gramas && (item.certeza === "foto" || item.certeza === "chute") ? "medida" : item.certeza;
      return grams > 0 ? [{ ...item, gramas: grams, certeza: sure }] : [];
    });
    if (!items.length) store.dropMeal(person, meal.id);
    else {
      const { said } = dietitian.use(person, "registrar_comida", { anotar: true, fecha_o_dia: false, dia: meal.dia, refeicao: meal.refeicao, substitui: meal.id, itens: items });
      if (said.startsWith("ERRO")) return c.json({ error: "bad_request" }, 400);
    }
    return c.json({ ok: true });
  });

  app.delete("/meals/:id", (c) => {
    store.dropMeal(c.var.person, c.req.param("id"));
    return c.json({ ok: true });
  });

  /** Whether everything eaten that day is there. Only days like that count when the diet is adjusted. */
  app.put("/days/:day", async (c) => {
    const { person } = c.var;
    const day = Day.safeParse(c.req.param("day"));
    const sent = z.object({ full: z.boolean() }).safeParse(await body(c.req));
    if (!day.success || !sent.success) return c.json({ error: "bad_request" }, 400);
    const diet = store.diet(person);
    const others = diet.fullDays.filter((one) => one !== day.data);
    store.saveDiet(person, { ...diet, fullDays: sent.data.full ? [...others, day.data].sort() : others });
    return c.json({ ok: true });
  });

  /** Turning them off takes one tap. Turning them on again too, unless it was for the person's health. */
  app.put("/numbers", async (c) => {
    const { person } = c.var;
    const sent = z.object({ on: z.boolean() }).safeParse(await body(c.req));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    const diet = store.diet(person);
    if (sent.data.on && diet.stopped && diet.stopped.motivo !== "pedido_da_pessoa") return c.json({ error: "health" }, 409);
    store.saveDiet(person, { ...diet, stopped: sent.data.on ? undefined : (diet.stopped ?? { motivo: "pedido_da_pessoa", recado: "" }) });
    return c.json({ ok: true });
  });

  /**
   * The person went through the health questions, and the profile that came before this has the answers. They
   * take the place of what the AI had gathered from the conversation.
   */
  app.post("/health", (c) => {
    const { person } = c.var;
    const { noted: _, stopped, ...diet } = store.diet(person);
    store.saveDiet(person, { ...diet, ...(stopped?.motivo === "pedido_da_pessoa" && { stopped }) });
    return c.json({ ok: true });
  });

  /** Asks the AI, and tells how it is going until it has answered. */
  app.post("/talk", async (c) => {
    const { person } = c.var;
    const sent = Talk.safeParse(await body(c.req));
    if (!sent.success) return c.json({ error: "bad_request" }, 400);
    if (sent.data.day) {
      const today = dietitian.today(person).day;
      if (sent.data.skill !== "log" || sent.data.day > today || sent.data.day < addDays(today, -DIARY_DAYS)) return c.json({ error: "bad_request" }, 400);
    }
    const before = dietitian.job(person, sent.data.id);
    if (before) return live(c, before);
    if (!store.athlete(person)) return c.json({ error: "no_profile" }, 409);
    if (dietitian.busy(person)) return c.json({ error: "busy" }, 409);
    if (!(sent.data.skill === "log" ? meals : diets).take(person, 1)) return c.json({ error: "quota" }, 429);
    return live(c, dietitian.talk(person, sent.data));
  });

  return app;
}

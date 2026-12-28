import { randomUUID } from "node:crypto";
import { z } from "zod";
import { type Exercise, exercise } from "./catalog";
import { addDays, Day, Id, type Item, type Month, mondayOf, type Week, type Workout } from "./data";
import { minutesOf } from "./numbers";
import { absRestricted, type Facts, isAbs, Room } from "./planner";

/**
 * What the coach on the phone may do to a plan, one step at a time. The AI there picks what changes and every load.
 * Here it only gets done, as long as it is possible: at this gym, with what hurts, with what is still ahead.
 *
 * `rearrange.ts` is what phones from before this have. It stays as it is for them.
 */

const weekday = z.int().min(0).max(6);
const Why = z.string().trim().max(600).default("");
/** Where else besides that workout: nowhere, the rest of its week, or the rest of the plan. */
const Scope = z.enum(["day", "week", "month"]);
const Kilos = z.number().min(0).max(500).transform((kg) => Math.round(kg * 4) / 4);
const dose = { sets: z.int().min(1).max(8), reps: z.int().min(1).max(3_600), kg: Kilos, lightKg: Kilos, rest: z.int().min(0).max(300) };
/** The longest a workout may get, and the most there is in it. Past this somebody mistyped. */
const MOST_MINUTES = 180;
const MOST_ITEMS = 15;
/** Stands for all the cardio of a workout, which is another machine on another day. */
const CARDIO = "cardio";

const Step = z.discriminatedUnion("do", [
  z.strictObject({ do: z.literal("remove"), workout: Id, items: z.array(Id).min(1).max(MOST_ITEMS), scope: Scope, why: Why }),
  z.strictObject({ do: z.literal("swap"), workout: Id, out: Id, in: Id, ...dose, scope: Scope, why: Why }),
  z.strictObject({ do: z.literal("add"), workout: Id, item: Id, after: Id, ...dose, scope: Scope, why: Why }),
  z.strictObject({
    do: z.literal("set"), workout: Id, scope: Scope, why: Why,
    changes: z.array(z.strictObject({ id: Id, sets: dose.sets.optional(), reps: dose.reps.optional(), kg: Kilos.optional(), rest: dose.rest.optional() })).min(1).max(MOST_ITEMS),
  }),
  z.strictObject({ do: z.literal("order"), workout: Id, items: z.array(Id).min(1).max(MOST_ITEMS) }),
  z.strictObject({
    do: z.literal("fit"), workout: Id, minutes: z.int().min(5).max(MOST_MINUTES), why: Why,
    /** The most important first. `amount` is in sets, or in minutes of cardio, and 0 takes it out. */
    keep: z.array(z.strictObject({ id: Id, amount: z.int().min(0).max(60), rest: dose.rest })).max(MOST_ITEMS),
  }),
  z.strictObject({ do: z.literal("move"), moves: z.array(z.strictObject({ workout: Id, week: Day, day: weekday })).min(1).max(7) }),
  z.strictObject({ do: z.literal("skip"), workout: Id }),
  z.strictObject({
    do: z.literal("build"), week: Day, day: weekday, title: z.string().trim().min(1).max(80), why: Why,
    items: z.array(z.strictObject({ id: Id, ...dose, essential: z.boolean() })).min(1).max(12),
  }),
  z.strictObject({ do: z.literal("protect") }),
  z.strictObject({ do: z.literal("undo") }),
]);

/**
 * @property turn the same for all that came out of one message, which is what taking it back goes by.
 * @property active the workout going on at the phone, which only changes there.
 */
export const Edit = z.strictObject({ month: Id, turn: Id, active: Id.optional(), step: Step });
export type Edit = z.infer<typeof Edit>;
type Step = z.infer<typeof Step>;
type Of<Do extends Step["do"]> = Extract<Step, { do: Do }>;
type Place = { week: Week; workout: Workout };

/** Why it was not done, in words for the AI to do it another way. */
class No extends Error {}
export type Refusal = { error: "stale_week" | "refused"; message: string };

const DAY_NAMES = ["segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo"];
const nameOf = (id: string) => (id === CARDIO ? "cardio" : (exercise(id)?.name ?? id));
const STEPS: Record<Exercise["load"], number> = { total: 2, each: 1, one: 1, stack: 2.5, added: 1, body: 1 };

/** Changes a private copy. @param before how the month was, for taking the last change back. */
export function edit(facts: Facts, { month: id, active, step }: Edit, before?: Month): Month | Refusal {
  const monday = mondayOf(facts.today);
  const month = facts.months.find((one) => one.id === id);
  const all = month ? [...(month.adaptation ? [month.adaptation] : []), ...month.weeks].filter((week) => week.start >= monday) : [];
  if (!month || month.review || !all.length) return { error: "stale_week", message: "O plano mudou no servidor. Lê a semana de novo antes de mexer." };
  try {
    new Editor(facts, all, active).run(step, before);
    return month;
  } catch (error) {
    if (error instanceof No) return { error: "refused", message: error.message };
    throw error;
  }
}

class Editor {
  private readonly room: Room;
  private readonly belly: boolean;

  /** @param weeks this one and the ones after it. */
  constructor(private readonly facts: Facts, private readonly weeks: Week[], private readonly active?: string) {
    this.room = new Room(facts);
    const recent = facts.logs.filter((log) => log.day >= addDays(facts.today, -14));
    this.belly = absRestricted(facts.athlete, recent.flatMap((log) => log.pains.map((pain) => pain.place)));
  }

  run(step: Step, before?: Month) {
    switch (step.do) {
      case "remove": return this.remove(step);
      case "swap": return this.swap(step);
      case "add": return this.add(step);
      case "set": return this.set(step);
      case "order": return this.order(step);
      case "fit": return this.fit(step);
      case "move": return this.move(step);
      case "skip": return this.skip(step);
      case "build": return this.build(step);
      case "protect": return this.protect();
      case "undo": return this.undo(before);
    }
  }

  // --- Which workouts ---

  private places = () => this.weeks.flatMap((week) => week.workouts.map((workout): Place => ({ week, workout })));
  private date = ({ week, workout }: Place) => addDays(week.start, workout.day);
  private say = (place: Place) => `${place.workout.title}, de ${DAY_NAMES[place.workout.day]} (${this.date(place).slice(5)})`;
  /** Done, or going on right now. */
  private locked = ({ week, workout }: Place) => workout.id === this.active || this.facts.logs.some((log) => log.week === week.start && log.workout === workout.id);
  /** What is over or under way stays as it was. */
  private isOpen = (place: Place) => !this.locked(place) && this.date(place) >= this.facts.today;

  private find(id: string): Place {
    return this.places().find((one) => one.workout.id === id) ?? no("Esse treino não está mais no plano.");
  }

  private notDone(id: string): Place {
    const place = this.find(id);
    if (place.workout.id === this.active) no(`${this.say(place)} está rolando agora, e só muda na tela do treino.`);
    if (this.locked(place)) no(`${this.say(place)} já foi feito, e o que foi feito não muda.`);
    return place;
  }

  private open(id: string): Place {
    const place = this.notDone(id);
    if (!this.isOpen(place)) no(`${this.say(place)} já passou. Move primeiro pra hoje ou pra um dia que vem, e aí muda.`);
    return place;
  }

  /** The workout itself comes first. Further than that, whatever cannot change any more is left alone. */
  private targets(id: string, scope: z.infer<typeof Scope>): Place[] {
    if (scope === "day") return [this.open(id)];
    const { week, workout } = this.find(id);
    const all = this.places().filter((one) => this.isOpen(one) && (scope === "month" || one.week === week));
    return all.sort((a, b) => Number(b.workout.id === workout.id) - Number(a.workout.id === workout.id));
  }

  // --- What fits ---

  /** @param known whether it is there already, so that only what gets harder is looked at. */
  private check(one: Exercise | undefined, id: string, given: { kg: number; reps: number }, known?: Item): Exercise {
    if (!one) return no(`${id} não existe no catálogo.`);
    // Whoever asks for cardio gets it, even if the profile says they would rather not.
    const refused = this.room.impossible(one) ?? (this.belly && isAbs(one) ? "ela contou algo na barriga que pede cuidado, então abdômen fica de fora" : null);
    if (refused) no(`${one.name} não pode: ${refused}. Escolhe outro de PODE ENTRAR.`);
    if (!known || given.kg > known.kg || given.reps > known.reps) {
      const wrong = this.room.tooMuch(one, given.kg, given.reps);
      if (wrong.length) no(wrong.join("; "));
    }
    return one;
  }

  private item(given: { id: string; sets: number; reps: number; kg: number; lightKg: number; rest: number }, why: string, essential: boolean, swaps: Item["swaps"] = []): Item {
    const one = this.check(exercise(given.id), given.id, given);
    const bare = one.load === "body";
    return {
      id: one.id, sets: one.cardio ? 1 : given.sets, reps: given.reps, kg: bare ? 0 : given.kg, lightKg: bare ? 0 : Math.min(given.lightKg || given.kg, given.kg),
      rest: one.cardio ? 0 : Math.max(20, given.rest), essential: essential && !one.cardio, why, swaps: swaps.filter((swap) => swap.id !== one.id),
    };
  }

  private settle(workout: Workout, items: Item[], why = "") {
    if (!items.length) no("Assim não sobra nenhum exercício. Pra tirar o dia inteiro é pular_treino, e pra trocar tudo é montar_treino.");
    if (items.length > MOST_ITEMS) no(`${items.length} exercícios num treino só é demais. Tira algum antes.`);
    const minutes = minutesOf(items);
    if (minutes > MOST_MINUTES) no(`Assim dá ${minutes} minutos, e um treino vai até ${MOST_MINUTES}.`);
    if (!items.some((item) => item.essential)) items = items.map((item, index) => ({ ...item, essential: index === 0 }));
    Object.assign(workout, { items, minutes }, why && { why });
  }

  private listed = (workout: Workout) => workout.items.map((item) => `${item.id} (${nameOf(item.id)})`).join(", ");
  private missing = (place: Place, ids: string[]) => `${ids.map(nameOf).join(" e ")} não está em ${this.say(place)}. O que tem lá: ${this.listed(place.workout)}.`;

  // --- The steps ---

  private remove({ workout: id, items, scope, why }: Of<"remove">) {
    const targets = this.targets(id, scope);
    const goes = (item: Item) => items.includes(item.id) || (items.includes(CARDIO) && !!exercise(item.id)?.cardio);
    const having = targets.filter((one) => one.workout.items.some(goes));
    if (!having.length) no(this.missing(this.find(id), items));
    let done = 0;
    for (const { workout } of having) {
      const left = workout.items.filter((item) => !goes(item));
      // One that is nothing but this stays, instead of holding back all the others.
      if (!left.length && scope !== "day") continue;
      this.settle(workout, left, workout.id === id ? why : "");
      done++;
    }
    if (!done) no("Esses treinos só têm isso. Usa pular_treino ou montar_treino.");
  }

  private swap(step: Of<"swap">) {
    const { workout: id, out, in: into, scope, why } = step;
    const having = this.targets(id, scope).filter((one) => one.workout.items.some((item) => item.id === out));
    if (!having.length) no(this.missing(this.find(id), [out]));
    if (out === into) no("É o mesmo exercício. Pra mudar série, repetição ou carga é mudar_exercicios.");
    const base = having[0]!.workout.items.find((item) => item.id === out)!;
    for (const { workout } of having) {
      const old = workout.items.find((item) => item.id === out)!;
      if (workout.items.some((item) => item.id === into)) {
        if (scope === "day") no(`${nameOf(into)} já está nesse treino. Escolhe outro, ou só tira ${nameOf(out)}.`);
        this.settle(workout, workout.items.filter((item) => item !== old));
        continue;
      }
      const share = shareOf(old, base);
      const load = exercise(into)?.load ?? "body";
      const next = this.item({ ...step, id: into, kg: scaled(step.kg, share, load), lightKg: scaled(step.lightKg, share, load) }, why, old.essential, old.swaps);
      this.settle(workout, workout.items.map((item) => (item === old ? next : item)), workout.id === id ? why : "");
    }
  }

  private add(step: Of<"add">) {
    const { workout: id, item, after, scope, why } = step;
    const anchor = this.find(id);
    // Workouts of other weeks are others, and the same one goes by its name, or by its day.
    const twin = (one: Place) => one.workout.id === id || (one.week !== anchor.week && (one.workout.title === anchor.workout.title ||
      (one.workout.day === anchor.workout.day && !one.week.workouts.some((other) => other.title === anchor.workout.title))));
    const targets = this.targets(id, scope).filter((one) => scope === "day" || twin(one));
    const free = targets.filter((one) => one.workout.items.every((other) => other.id !== item));
    if (!targets.length) no("Não sobrou treino pela frente pra pôr isso.");
    if (!free.length) no(`${nameOf(item)} já está nesse treino. Pra mais série ou carga é mudar_exercicios.`);
    for (const { workout } of free) {
      const next = this.item({ ...step, id: item }, why, false);
      const at = workout.items.findIndex((one) => one.id === after);
      // Cardio closes a workout, so what comes last still comes before it.
      const end = exercise(item)?.cardio ? workout.items.length : workout.items.findLastIndex((one) => !exercise(one.id)?.cardio) + 1;
      const where = after === "start" ? 0 : at >= 0 ? at + 1 : end;
      this.settle(workout, workout.items.toSpliced(where, 0, next), workout.id === id ? why : "");
    }
  }

  private set({ workout: id, scope, changes, why }: Of<"set">) {
    const targets = this.targets(id, scope);
    let same = true;
    for (const change of changes) {
      const having = targets.filter((one) => one.workout.items.some((item) => item.id === change.id));
      if (!having.length) no(this.missing(this.find(id), [change.id]));
      const base = { ...having[0]!.workout.items.find((item) => item.id === change.id)! };
      for (const { workout } of having) {
        const old = workout.items.find((item) => item.id === change.id)!;
        const one = exercise(old.id);
        const load = one?.load ?? "body";
        if (load === "body" && change.kg) no(`${nameOf(old.id)} é sem carga. Muda as repetições, ou troca por um com carga.`);
        if (one?.cardio && change.sets && change.sets > 1) no("Cardio é uma série só, e o que muda são os minutos, em repeticoes.");
        // The weeks ahead go up or down by as much as the AI chose for this one.
        const kg = change.kg === undefined ? old.kg : scaled(change.kg, shareOf(old, base), load);
        const next: Item = {
          ...old, sets: change.sets ?? old.sets, reps: change.reps ?? old.reps, kg, rest: one?.cardio ? 0 : change.rest === undefined ? old.rest : Math.max(20, change.rest),
          lightKg: change.kg === undefined ? old.lightKg : old.kg > 0 ? Math.min(kg, scaled(old.lightKg, kg / old.kg, load)) : kg,
        };
        if ((["sets", "reps", "kg", "rest"] as const).every((key) => next[key] === old[key])) continue;
        same = false;
        this.check(one, old.id, next, old);
        // What it said about the load before is not true any more.
        if (next.kg !== old.kg || next.reps !== old.reps) next.why = why;
        this.settle(workout, workout.items.map((item) => (item === old ? next : item)));
      }
    }
    if (same) no(`Já está assim: ${changes.map(({ id: one }) => this.dosed(this.find(id).workout, one)).join("; ")}.`);
  }

  private dosed(workout: Workout, id: string) {
    const item = workout.items.find((one) => one.id === id);
    return item ? `${nameOf(id)}, ${item.sets} de ${item.reps} com ${item.kg}kg e descanso de ${item.rest}s` : nameOf(id);
  }

  private order({ workout: id, items }: Of<"order">) {
    const place = this.open(id);
    const { workout } = place;
    const lost = items.filter((one) => workout.items.every((item) => item.id !== one));
    if (lost.length) no(this.missing(place, lost));
    const first = [...new Set(items)].map((one) => workout.items.find((item) => item.id === one)!);
    const next = [...first, ...workout.items.filter((item) => !first.includes(item))];
    if (next.every((item, index) => item === workout.items[index])) no(`Já está nessa ordem: ${this.listed(workout)}.`);
    this.settle(workout, next);
  }

  /** The AI says what matters and how much of it to keep. Adding up the minutes is not what it is good at, so that is done here. */
  private fit({ workout: id, minutes, keep, why }: Of<"fit">) {
    const place = this.open(id);
    const { workout } = place;
    const lost = keep.filter((one) => workout.items.every((item) => item.id !== one.id));
    if (lost.length) no(this.missing(place, lost.map((one) => one.id)));
    const rank = (item: Item) => keep.findIndex((one) => one.id === item.id);
    // What it said nothing about stays for now, and is the first to go.
    const kept = workout.items.map((old) => ({ old, item: { ...old }, rank: rank(old) < 0 ? MOST_ITEMS + workout.items.indexOf(old) : rank(old) })).filter((one) => {
      const wish = keep.find((other) => other.id === one.old.id);
      if (!wish) return true;
      if (isCardio(one.old)) one.item.reps = wish.amount;
      else Object.assign(one.item, { sets: Math.min(8, wish.amount), rest: wish.rest ? Math.max(20, wish.rest) : one.old.rest });
      return wish.amount > 0;
    });
    if (!kept.length) no("Assim não sobra nenhum exercício. Deixa pelo menos o mais importante.");
    const time = () => minutesOf(kept.map((one) => one.item));
    const byWeight = () => [...kept].sort((a, b) => b.rank - a.rank);
    while (time() > minutes) {
      const over = time() - minutes;
      const cardio = kept.find((one) => isCardio(one.item));
      const least = cardio ?? byWeight()[0]!;
      if (cardio && cardio.item.reps - over >= SHORTEST_CARDIO) cardio.item.reps -= over;
      else if (!cardio && least.item.sets > (kept.length > 1 ? 2 : 1)) least.item.sets--;
      else if (kept.length > 1) kept.splice(kept.indexOf(least), 1);
      else break;
    }
    if (time() > minutes) no(`Nem uma série de ${nameOf(kept[0]!.item.id)} cabe em ${minutes} minutos.`);
    // Cutting too much throws away time that somebody has: it goes back to what matters the most, and never past what the plan had.
    for (let grew = true; grew && time() < minutes * FULL; ) {
      grew = false;
      for (const one of byWeight().reverse()) {
        const key = isCardio(one.item) ? "reps" : "sets";
        if (one.item[key] >= one.old[key]) continue;
        one.item[key]++;
        if (time() <= minutes) grew = true;
        else one.item[key]--;
        if (time() >= minutes * FULL) break;
      }
    }
    const next = kept.map((one) => one.item);
    const same = next.length === workout.items.length && kept.every(({ old, item }) => old.sets === item.sets && old.reps === item.reps && old.rest === item.rest);
    if (same) no(`${this.say(place)} já dá uns ${workout.minutes} minutos e cabe em ${minutes}. Não precisa cortar nada.`);
    this.settle(workout, next, why);
  }

  private move({ moves }: Of<"move">) {
    const places = moves.map((one) => ({ ...one, from: this.notDone(one.workout) }));
    if (new Set(moves.map((one) => one.workout)).size !== moves.length) no("O mesmo treino veio em dois movimentos.");
    if (places.every(({ from, week, day }) => from.week.start === week && from.workout.day === day)) no("Já está nesse dia.");
    for (const { from, week: start, day } of places) {
      const to = this.weeks.find((week) => week.start === start) ?? no("Essa semana não está no plano.");
      if (addDays(start, day) < this.facts.today) no(`${DAY_NAMES[day]} (${addDays(start, day).slice(5)}) já passou. Escolhe de hoje em diante.`);
      if (to !== from.week && (to.number === 0 || from.week.number === 0)) no("A semana de adaptação fica separada das outras. Muda só o dia, dentro dela.");
      from.week.workouts = from.week.workouts.filter((one) => one !== from.workout);
      to.workouts.push(from.workout);
      from.workout.day = day;
    }
    for (const week of this.weeks) {
      week.workouts.sort((a, b) => a.day - b.day);
      const twice = week.workouts.find((one, index) => week.workouts[index + 1]?.day === one.day);
      if (twice) {
        const free = DAY_NAMES.filter((_, day) => addDays(week.start, day) >= this.facts.today && week.workouts.every((one) => one.day !== day));
        no(`${DAY_NAMES[twice.day]} ficaria com ${week.workouts.filter((one) => one.day === twice.day).map((one) => one.title).join(" e ")}. ` +
          `Pra trocar os dois de lugar, manda os dois movimentos juntos. Dias livres nessa semana: ${free.join(", ") || "nenhum"}.`);
      }
      this.notEmpty(week);
    }
  }

  /** The app has nothing to show for a week without workouts. */
  private notEmpty(week: Week) {
    if (!week.workouts.length && week.number !== 0) no("É o único treino dessa semana, então ele fica. Se ela não fizer, só fica sem registro. Dá pra encurtar ou mudar o dia.");
  }

  private skip({ workout: id }: Of<"skip">) {
    const { week, workout } = this.notDone(id);
    week.workouts = week.workouts.filter((one) => one !== workout);
    this.notEmpty(week);
  }

  private build({ week: start, day, title, why, items }: Of<"build">) {
    const week = this.weeks.find((one) => one.start === start) ?? no("Essa semana não está no plano.");
    if (addDays(start, day) < this.facts.today) no(`${DAY_NAMES[day]} já passou. Escolhe de hoje em diante.`);
    const old = week.workouts.find((one) => one.day === day);
    if (old) this.open(old.id);
    if (new Set(items.map((one) => one.id)).size !== items.length) no("Tem exercício repetido. Um de cada, com as séries juntas.");
    const wrong: string[] = [];
    const made = items.flatMap((one) => {
      try {
        const before = old?.items.find((item) => item.id === one.id);
        return [this.item(one, before && before.kg === one.kg ? before.why : why, one.essential, before?.swaps)];
      } catch (error) {
        if (!(error instanceof No)) throw error;
        wrong.push(error.message);
        return [];
      }
    });
    if (wrong.length) no(`${wrong.join(" ")} Manda o treino inteiro de novo, já corrigido.`);
    const workout: Workout = old ?? { id: randomUUID(), day, title, why, minutes: 0, items: [] };
    this.settle(workout, made, why);
    workout.title = title;
    if (!old) week.workouts = [...week.workouts, workout].sort((a, b) => a.day - b.day);
  }

  /** After something started to hurt. What the plan has ready takes the place of what cannot be done, and the rest goes. */
  private protect() {
    for (const place of this.places().filter(this.isOpen)) {
      const { workout } = place;
      const fine = (id: string) => {
        const one = exercise(id);
        return !!one && !this.room.impossible(one);
      };
      if (workout.items.every((item) => fine(item.id))) continue;
      const next = workout.items.reduce<Item[]>((kept, item) => {
        if (fine(item.id)) return [...kept, item];
        const other = item.swaps.find((swap) => fine(swap.id) && ![...workout.items, ...kept].some((one) => one.id === swap.id));
        if (!other) return kept;
        const [from, to] = [exercise(item.id), exercise(other.id)!];
        const reps = from?.timed === to.timed && from?.cardio === to.cardio ? item.reps : to.timed ? 30 : 10;
        return [...kept, { ...item, id: other.id, reps, kg: other.kg, lightKg: other.kg, why: "Entrou no lugar de um que força onde dói.", swaps: item.swaps.filter((swap) => swap !== other && fine(swap.id)) }];
      }, []);
      // The phone never starts what hurts, and says which ones need another workout.
      if (next.length) this.settle(workout, next);
    }
  }

  /** Puts back how it was before the last message that changed something. What was trained since then stays. */
  private undo(before?: Month) {
    if (!before) return no("Não tem mudança pra desfazer.");
    for (const week of this.weeks) {
      const was = [...(before.adaptation ? [before.adaptation] : []), ...before.weeks].find((one) => one.start === week.start);
      if (!was) continue;
      const kept = week.workouts.filter((workout) => this.locked({ week, workout }));
      // It may have been trained in another week than the one it goes back to.
      const back = was.workouts.filter((workout) => workout.id !== this.active && !this.facts.logs.some((log) => log.workout === workout.id));
      if (back.some((one) => kept.some((other) => other.day === one.day))) no("Não dá pra voltar: já tem treino feito num desses dias.");
      week.workouts = [...kept, ...back].sort((a, b) => a.day - b.day);
    }
  }
}

/** Less than this much of the time is a workout thrown away. */
const FULL = 0.9;
/** Fewer minutes than this are not worth getting on the machine for. */
const SHORTEST_CARDIO = 5;

const isCardio = (item: Item) => !!exercise(item.id)?.cardio;
/** How much more another week asks for of the same exercise, which the plan already worked out. */
const shareOf = (item: Item, base: Item) => (item.kg > 0 && base.kg > 0 ? item.kg / base.kg : 1);
const scaled = (kg: number, share: number, load: Exercise["load"]) => (share === 1 ? kg : Math.round((kg * share) / STEPS[load]) * STEPS[load]);

function no(message: string): never {
  throw new No(message);
}

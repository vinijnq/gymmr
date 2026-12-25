import { trend, type Weight } from "../food/ferramentas/ferramentas";
import { addDays, type Athlete, daysBetween, fact } from "./data";

/** How far back the trend looks. Long enough for the water to even out, short enough to be about now. */
export const TREND_DAYS = 28;

const mean = (all: Weight[]) => all.reduce((total, one) => total + one.kg, 0) / all.length;
/** The weighing days of the week that ends on [day]. A single one swings too much from one day to the next. */
const weekUntil = (weights: Weight[], day: string) => weights.filter((one) => one.dia <= day && one.dia > addDays(day, -7));

export type Now = { kg: number; last: string; perWeek: number | null; margin: number | null; count: number };

/** The weight somebody has now and where it is going, or null without a single time on the scale. */
export function weightNow(weights: Weight[], today: string): Now | null {
  const past = weights.filter((one) => one.dia <= today).sort((a, b) => a.dia.localeCompare(b.dia));
  const last = past.at(-1);
  if (!last) return null;
  const from = addDays(today, 1 - TREND_DAYS);
  const found = trend(past, [], from, today);
  return {
    kg: Number(mean(weekUntil(past, last.dia)).toFixed(1)), last: last.dia, count: past.filter((one) => one.dia >= from).length,
    perWeek: found.ok ? found.kgSemana : null, margin: found.ok ? found.margemKgSemana : null,
  };
}

const told = (athlete: Athlete | null) => {
  const value = athlete && fact(athlete, "weightKg");
  return typeof value === "number" ? value : undefined;
};

/** What somebody weighed around a day, for the exercises that lift the body too. Goes by the closest week there is. */
export function bodyOn(athlete: Athlete | null, weights: Weight[]): (day: string) => number {
  return (day) => {
    const week = weekUntil(weights, day);
    if (week.length) return mean(week);
    const closest = weights.reduce<Weight | null>((best, one) => (!best || Math.abs(daysBetween(one.dia, day)) < Math.abs(daysBetween(best.dia, day)) ? one : best), null);
    return closest?.kg ?? told(athlete) ?? 70;
  };
}

const signed = (value: number) => `${value >= 0 ? "+" : ""}${value.toFixed(2)}`;

/** The weight in words, for the AI. It says how sure it is, because most of what a scale shows is water. */
export function weightWords(athlete: Athlete | null, weights: Weight[], today: string): string {
  const now = weightNow(weights, today);
  if (!now) return told(athlete) === undefined ? "não se sabe" : `${told(athlete)} kg, o que disse no perfil. Nunca se pesou pelo app, então não tem tendência`;
  const old = daysBetween(now.last, today);
  const head = `${now.kg} kg, média da semana da última pesagem (${now.last}${old > 14 ? `, faz ${old} dias` : ""})`;
  if (now.perWeek === null) return `${head}. Tendência: ainda não dá pra dizer, só ${now.count} pesagens em ${TREND_DAYS} dias`;
  const sure = Math.abs(now.perWeek) > now.margin!;
  return `${head}. Tendência de ${TREND_DAYS} dias: ${signed(now.perWeek)} kg por semana, margem de ${now.margin!.toFixed(2)} pra cada lado${sure ? "" : ", ou seja, parado ou pouco dado"}`;
}

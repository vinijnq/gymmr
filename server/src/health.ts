import type { Goals, Person, State } from "../food/ferramentas/ferramentas";
import { type Athlete, fact } from "./data";

/** What the AI decided about somebody's food, and what it was told on the way. Meals and weights have their own tables. */
export type Diet = {
  goals?: Goals & { base?: string; revisar_em_dias?: number; porque?: string };
  menu?: unknown;
  /** Days the person said were written down whole. */
  fullDays: string[];
  /** What came up in the conversation and is not in the profile yet. */
  noted?: Person["health"];
  stopped?: State["stopped"];
  /** The number of the last meal, see `ultimo` in ferramentas.ts. */
  last?: number;
};

const ILLNESSES: Record<string, string> = {
  Heart: "doença do coração", Liver: "doença do fígado", Gut: "doença do intestino", Bariatric: "cirurgia bariátrica", Gout: "gota",
  WeightLoss: "remédio pra emagrecer", BloodThinner: "anticoagulante", Lithium: "lítio",
};

/** What the profile says about health, the way the food tools read it. The names are the ones in `athlete/Field.kt`. */
export function healthOf(athlete: Athlete): NonNullable<Person["health"]> {
  const list = (id: string) => {
    const value = fact(athlete, id);
    return Array.isArray(value) ? value.map(String) : [];
  };
  const [conditions, medicines] = [list("conditions"), list("medicines")];
  const glucose = medicines.some((one) => one === "Insulin" || one === "GlucosePill");
  const other = [...conditions, ...medicines].flatMap((one) => ILLNESSES[one] ?? []);
  if (conditions.includes("Diabetes") && !glucose) other.push("diabetes");
  return {
    pregnant: fact(athlete, "pregnancy") === "Pregnant", breastfeeding: fact(athlete, "pregnancy") === "Breastfeeding",
    eatingDisorder: fact(athlete, "eating") === "Disorder", kidneyDisease: conditions.includes("Kidneys"), glucoseMedicine: glucose,
    other: other.join("; ") || undefined, clearedByProfessional: fact(athlete, "dietCleared") === "Cleared",
  };
}

/** What the person answered together with what they said talking. One of them is enough. */
export function careOf(athlete: Athlete, noted: Diet["noted"] = {}): NonNullable<Person["health"]> {
  const said = healthOf(athlete);
  return {
    pregnant: said.pregnant || noted.pregnant, breastfeeding: said.breastfeeding || noted.breastfeeding, eatingDisorder: said.eatingDisorder || noted.eatingDisorder,
    kidneyDisease: said.kidneyDisease || noted.kidneyDisease, glucoseMedicine: said.glucoseMedicine || noted.glucoseMedicine,
    other: [said.other, noted.other].filter(Boolean).join("; ") || undefined, clearedByProfessional: said.clearedByProfessional || noted.clearedByProfessional,
  };
}

/** What is left of the notes once the profile says the same, so that correcting the profile later is enough. */
export function unabsorbed(athlete: Athlete, noted: NonNullable<Diet["noted"]>): Diet["noted"] {
  const said = healthOf(athlete);
  const known = (said.other ?? "").split("; ");
  const other = noted.other?.split("; ").filter((one) => !known.includes(one)).join("; ");
  const left = Object.fromEntries(Object.entries({ ...noted, other }).filter(([key, value]) => value && !(value === true && said[key as keyof typeof said])));
  return Object.keys(left).length ? left : undefined;
}

/**
 * Whether calories, goals and weight are off for somebody, and why. What the profile says counts by itself: whoever
 * turns 18 or takes back an answer gets the numbers back without anybody having to remember.
 */
export function off(athlete: Athlete | null, diet: Diet): State["stopped"] {
  if (athlete) {
    const age = fact(athlete, "age");
    const care = careOf(athlete, diet.noted);
    if (typeof age === "number" && age < 18) return { motivo: "menor_de_idade", recado: "" };
    if (care.pregnant || care.breastfeeding) return { motivo: "gravidez_ou_amamentacao", recado: diet.stopped?.recado ?? "" };
    if (care.eatingDisorder) return { motivo: "transtorno_alimentar", recado: diet.stopped?.recado ?? "" };
  }
  return diet.stopped;
}

const UNITS = ["zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze", "treze",
  "quatorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove"];
const TENS = ["", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa"];
const HUNDREDS = ["", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos"];

/** A whole number up to 599 the way it is said: "cento e vinte e dois". */
export function words(n: number): string {
  if (n === 100) return "cem";
  if (n > 100) return HUNDREDS[Math.floor(n / 100)]! + (n % 100 ? ` e ${words(n % 100)}` : "");
  if (n < 20) return UNITS[n]!;
  return TENS[Math.floor(n / 10)]! + (n % 10 ? ` e ${UNITS[n % 10]}` : "");
}

/** The same for what is feminine, like a repetition: "vinte e duas". */
export const feminine = (n: number) => words(n).replace(/\bum$/, "uma").replace(/\bdois$/, "duas");

/** The way a weight is said at the gym: "sessenta e dois quilos e meio". */
export const kilos = (kg: number) =>
  kg === 0.5 ? "meio quilo" : `${words(Math.floor(kg))} ${Math.floor(kg) === 1 ? "quilo" : "quilos"}${kg % 1 ? " e meio" : ""}`;

/** "um minuto e meio", "quarenta e cinco segundos" */
export function time(seconds: number): string {
  const minutes = Math.floor(seconds / 60);
  const rest = seconds % 60;
  if (!minutes) return `${words(rest)} segundos`;
  const whole = `${words(minutes)} ${minutes === 1 ? "minuto" : "minutos"}`;
  return rest === 0 ? whole : rest === 30 ? `${whole} e meio` : `${whole} e ${words(rest)} segundos`;
}

export const capital = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);
export const range = (from: number, to: number, step = 1) =>
  Array.from({ length: Math.floor((to - from) / step) + 1 }, (_, i) => from + i * step);

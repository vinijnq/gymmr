import { createContext, useContext } from "react";

export const INK = "#141516";
export const WHITE = "#ffffff";

/** One color for each gym. It goes to the app, the upholstery and the switches, and nowhere else. */
export const colors = [
  ["Laranja", "#d4481c"],
  ["Vermelho", "#b3202a"],
  ["Azul", "#1f56b3"],
  ["Verde", "#1f7a4d"],
  ["Grafite", "#34373b"],
] as const;

export type Gym = { name: string; color: string; logo: string };
export const newGym: Gym = { name: "", color: colors[0][1], logo: "" };

export const GymContext = createContext<{ gym: Gym; change: (gym: Partial<Gym>) => void }>({
  gym: newGym,
  change: () => {},
});
export const useGym = () => useContext(GymContext);

export const NAME_LENGTH = 32;
/** A name from a link can be longer than what fits. It loses whole words, never half of one. */
export function cleanName(name: string) {
  const tidy = name.replace(/\s+/g, " ");
  if (tidy.length <= NAME_LENGTH) return tidy;
  return tidy.slice(0, NAME_LENGTH + 1).replace(/ \S*$/, "").slice(0, NAME_LENGTH);
}
export const isColor = (color: string) => /^#[0-9a-f]{6}$/i.test(color);

const channels = (color: string) => [1, 3, 5].map((at) => parseInt(color.slice(at, at + 2), 16));
export function mix(from: string, to: string, share: number) {
  const other = channels(to);
  return "#" + channels(from).map((c, i) => Math.round(c + (other[i]! - c) * share).toString(16).padStart(2, "0")).join("");
}
function luminance(color: string) {
  const [r, g, b] = channels(color).map((c) => ((c / 255 + 0.055) / 1.055) ** 2.4);
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}
function contrast(one: string, other: string) {
  const [low, high] = [luminance(one), luminance(other)].sort((a, b) => a - b);
  return (high! + 0.05) / (low! + 0.05);
}
/** Whichever of the two inks reads better on a color. */
export const inkOn = (color: string) => (contrast(color, INK) >= contrast(color, WHITE) ? INK : WHITE);

export const accent = (color: string) => ({ "--accent": color, "--on-accent": inkOn(color) }) as React.CSSProperties;

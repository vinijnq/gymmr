import { createContext, useContext } from "react";

export const INK = "#24143d";
export const CREAM = "#fff6e3";

/** Walls to choose from, each with an awning that goes with it. */
export const walls = [
  ["Amarelo", "#ffc145", "#d63f3a"],
  ["Vermelho", "#e5484d", "#ffd36b"],
  ["Azul", "#4f7df3", "#ffc145"],
  ["Verde", "#35b878", "#ff8a4c"],
  ["Rosa", "#ff8fb4", "#6a2bb0"],
  ["Preto", "#2b2733", "#ffc145"],
] as const;

export type Gym = { name: string; color: string; logo: string };
export const newGym: Gym = { name: "", color: walls[0][1], logo: "" };

export const GymContext = createContext<{ gym: Gym; change: (gym: Partial<Gym>) => void }>({
  gym: newGym,
  change: () => {},
});
export const useGym = () => useContext(GymContext);

export const NAME_LENGTH = 22;
export const cleanName = (name: string) => name.replace(/\s+/g, " ").slice(0, NAME_LENGTH);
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
export const inkOn = (color: string) => (contrast(color, INK) >= contrast(color, CREAM) ? INK : CREAM);

export function paint(color: string) {
  const awning = walls.find(([, wall]) => wall === color)?.[2] ?? (inkOn(color) === INK ? INK : "#ffc145");
  const text = inkOn(color);
  return { wall: color, brick: mix(color, text, 0.09), text, awning, onAwning: inkOn(awning), onText: inkOn(text) };
}
export function wallStyle(color: string) {
  const { wall, brick, text, awning, onAwning, onText } = paint(color);
  return {
    "--wall": wall,
    "--brick": brick,
    "--text": text,
    "--on-text": onText,
    "--awning": awning,
    "--on-awning": onAwning,
  } as React.CSSProperties;
}

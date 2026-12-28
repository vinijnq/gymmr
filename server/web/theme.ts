import { createContext, useContext } from "react";
import type { EquipmentId } from "./equipment";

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

/**
 * A logo, and what is worth knowing of it to put it on any color.
 * @property edge the color all around it, or nothing for one with a transparent background.
 * @property dark how much of it is dark, from 0 to 1, and @property light how much is light.
 * @property color the color that stands out in it, or nothing for one in black and white.
 * @property ratio how many times wider than tall it is.
 */
export type Logo = { src: string; edge: string; dark: number; light: number; color: string; ratio: number };
/** What is behind the name of the gym in the app. */
export const covers = ["sala", "cor", "foto", "ilustracao"] as const;
export type Cover = (typeof covers)[number];
export type Gym = {
  name: string;
  color: string;
  logo: Logo | null;
  /** The app in light colors. */
  light: boolean;
  cover: Cover;
  photo: string;
  coach: string;
  phrase: string;
  /** What the gym has, from the page of the room, or nothing before anybody says. */
  room: EquipmentId[] | null;
};
export const newGym: Gym = { name: "", color: colors[0][1], logo: null, light: false, cover: "sala", photo: "", coach: "", phrase: "", room: null };

/** `gone` is for whoever came by a link that the server no longer has. */
export const GymContext = createContext<{ gym: Gym; gone: boolean; change: (gym: Partial<Gym>) => void }>({
  gym: newGym,
  gone: false,
  change: () => {},
});
export const useGym = () => useContext(GymContext);

export const NAME_LENGTH = 32;
export const COACH_LENGTH = 18;
export const PHRASE_LENGTH = 48;
/** A name from a link can be longer than what fits. It loses whole words, never half of one. */
export function cleanName(name: string, most = NAME_LENGTH) {
  const tidy = name.replace(/\s+/g, " ");
  if (tidy.length <= most) return tidy;
  return tidy.slice(0, most + 1).replace(/ \S*$/, "").slice(0, most);
}
export const isColor = (color: string) => /^#[0-9a-f]{6}$/i.test(color);

const channels = (color: string) => [1, 3, 5].map((at) => parseInt(color.slice(at, at + 2), 16));
export function mix(from: string, to: string, share: number) {
  const other = channels(to);
  return "#" + channels(from).map((c, i) => Math.round(c + (other[i]! - c) * share).toString(16).padStart(2, "0")).join("");
}
export function luminance(color: string) {
  const [r, g, b] = channels(color).map((c) => ((c / 255 + 0.055) / 1.055) ** 2.4);
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}
export function contrast(one: string, other: string) {
  const [low, high] = [luminance(one), luminance(other)].sort((a, b) => a - b);
  return (high! + 0.05) / (low! + 0.05);
}
/** Whichever of the two inks reads better on a color. */
export const inkOn = (color: string) => (contrast(color, INK) >= contrast(color, WHITE) ? INK : WHITE);

export const accent = (color: string) => ({ "--accent": color, "--on-accent": inkOn(color) }) as React.CSSProperties;

/** The color itself when it can be told from what is behind it, and otherwise the closest one that can. */
export function readable(color: string, behind: string, least: number) {
  const towards = contrast(behind, WHITE) > contrast(behind, INK) ? WHITE : "#000000";
  for (let share = 0; share < 1; share += 0.04) {
    const tried = mix(color, towards, share);
    if (contrast(tried, behind) >= least) return tried;
  }
  return towards;
}

/** The app in the colors of a gym. Whatever the color, words can be read and buttons can be told from the screen. */
export function palette({ color, light }: Pick<Gym, "color" | "light">) {
  const ground = light ? mix(color, "#f8f8f7", 0.965) : mix(color, "#111214", 0.93);
  const strong = readable(color, ground, light ? 1.4 : 1.7);
  return { ground, strong, onStrong: inkOn(strong), words: readable(color, ground, 4.5), flat: color, onFlat: inkOn(color) };
}
/** The app opens in the color of the gym, or in what its logo needs behind it. */
export const opening = ({ logo, color }: Pick<Gym, "color" | "logo">) => (logo && plate(logo, color)) || color;
export function appColors(gym: Pick<Gym, "color" | "light" | "logo">) {
  const { ground, strong, onStrong, words, flat, onFlat } = palette(gym);
  const ink = gym.light ? INK : "#f7f7f7";
  const lines = gym.light ? ["1f", "0a", "26"] : ["1c", "0f", "29"];
  const base = gym.light ? INK : WHITE;
  return {
    "--ground": ground, "--app-accent": strong, "--app-on": onStrong, "--app-words": words, "--flat": flat, "--on-flat": onFlat,
    "--opening": opening(gym), "--on-opening": inkOn(opening(gym)),
    "--t": ink, "--ink-of-app": ink, "--t2": base + "bf", "--hair": base + lines[0], "--fill": gym.light ? WHITE : base + lines[1], "--rail": base + lines[2],
    "--solid": strong, "--on-solid": onStrong,
  } as React.CSSProperties;
}

/** What goes behind a logo where it would get lost: the color of its own edge, or black or white, or nothing. */
export function plate({ edge, dark, light, color }: Logo, behind: string) {
  if (edge) return edge;
  const lost = (tone: string, share: number) => share > 0.12 && contrast(tone, behind) < 2.2;
  const clear = !lost(INK, dark) && !lost(WHITE, light) && !(color && 1 - dark - light > 0.12 && contrast(color, behind) < 1.7);
  if (clear) return "";
  return light > dark ? INK : WHITE;
}

const common = /^(academia|studio|estúdio|estudio|ginásio|ginasio|gym|fitness|d[aeo]s?|e|em|the)$/i;
/** One or two letters for a gym with no logo. */
export function initials(name: string) {
  const words = name.trim().split(/\s+/).filter(Boolean);
  const own = words.filter((word) => !common.test(word));
  const letters = (own.length ? own : words).map((word) => word.match(/[\p{L}\p{N}]/u)?.[0] ?? "").filter(Boolean);
  return (letters.slice(0, 2).join("") || "SA").toUpperCase();
}

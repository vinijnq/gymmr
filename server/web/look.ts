import { equipment, type EquipmentId } from "./equipment";
import { cleanName, COACH_LENGTH, covers, type Cover, type Gym, isColor, type Logo, newGym, PHRASE_LENGTH } from "./theme";

/** Where the browser keeps the gym. The room had a page of its own first, so it has a place of its own. */
const KEY = "gymmr.site.academia";
const ROOM = "gymmr.site.sala";
/** What the server leaves in the page for a link with pictures, see `src/preview.ts`. */
export const LEFT = "previa";
/** For how long it keeps those pictures with nobody opening the link. The same number is there. */
export const KEPT_DAYS = 90;

const every = equipment.map(({ id }) => id);
/** One bit for each thing in the order of the list, so the list may only grow at its end. */
const packRoom = (room: readonly EquipmentId[]) => every.reduce((sum, id, at) => sum + (room.includes(id) ? 2 ** at : 0), 0).toString(16);
const openRoom = (bits: string) => (/^[0-9a-f]{1,6}$/.test(bits) ? every.filter((_, at) => (parseInt(bits, 16) >> at) & 1) : null);

const RATIO = { least: 0.05, most: 20 };
const packLogo = ({ edge, dark, light, color, ratio }: Logo) => [edge.slice(1), Math.round(dark * 100), Math.round(light * 100), color.slice(1), Math.round(ratio * 10)].join(".");
const ratioOf = (value: unknown) => Math.min(RATIO.most, Math.max(RATIO.least, Number(value) || 1));
function openLogo(src: string, packed: string): Logo {
  const [edge = "", dark = "", light = "", color = "", ratio = ""] = packed.split(".");
  const share = (text: string) => Math.min(100, Number(text) || 0) / 100;
  return { src, edge: isColor("#" + edge) ? "#" + edge : "", dark: share(dark), light: share(light), color: isColor("#" + color) ? "#" + color : "", ratio: ratioOf(Number(ratio) / 10) };
}

/** Everything of a gym but its pictures, for a link. Whatever is as it comes stays out. */
export function pack(gym: Gym) {
  const all = {
    academia: gym.name.trim(), cor: gym.color.slice(1), visual: gym.light && "claro", fundo: gym.cover !== newGym.cover && gym.cover,
    treinador: gym.coach.trim(), frase: gym.phrase.trim(), aparelhos: gym.room && packRoom(gym.room), logo: gym.logo && packLogo(gym.logo),
  };
  return Object.fromEntries(Object.entries(all).filter((one): one is [string, string] => !!one[1]));
}

/** What a link says of a gym. It may be from anybody, so anything odd in it is left out. */
export function unpack(get: (key: string) => string | null, pictures?: { logo?: string; photo?: string }): Partial<Gym> {
  const [name, color, cover, room, coach, phrase] = ["academia", "cor", "fundo", "aparelhos", "treinador", "frase"].map(get);
  const there = covers.includes(cover as Cover) && (cover !== "foto" || pictures?.photo);
  return {
    ...(name != null && { name: cleanName(name) }),
    ...(color != null && isColor("#" + color) && { color: "#" + color.toLowerCase() }),
    ...(get("visual") === "claro" && { light: true }),
    ...(there && { cover: cover as Cover }),
    ...(coach != null && { coach: cleanName(coach, COACH_LENGTH) }),
    ...(phrase != null && { phrase: cleanName(phrase, PHRASE_LENGTH) }),
    ...(room != null && { room: openRoom(room) }),
    ...(pictures?.logo && { logo: openLogo(pictures.logo, get("logo") ?? "") }),
    ...(pictures?.photo && { photo: pictures.photo }),
  };
}

const read = (key: string): unknown => {
  try {
    return JSON.parse(localStorage.getItem(key) ?? "null");
  } catch {
    return null;
  }
};
const write = (key: string, value: unknown) => {
  try {
    localStorage.setItem(key, JSON.stringify(value));
    return true;
  } catch {
    return false;
  }
};

export function remember({ room, ...gym }: Gym) {
  // Pictures may be more than the browser wants to keep.
  if (!write(KEY, gym) && !write(KEY, { ...gym, photo: "", cover: gym.cover === "foto" ? newGym.cover : gym.cover })) write(KEY, { ...gym, photo: "", logo: null, cover: newGym.cover });
  if (room) write(ROOM, room);
}

const text = (value: unknown) => (typeof value === "string" ? value : "");
const isPicture = (src: string) => /^(data:image\/(png|jpeg|webp);base64,|\/previa\/)/.test(src);
function fromLastVisit(): Partial<Gym> {
  const saved = (read(KEY) ?? {}) as Record<string, unknown>;
  const room = read(ROOM);
  const logo = saved.logo as Partial<Logo> | null | undefined;
  const photo = isPicture(text(saved.photo)) ? text(saved.photo) : "";
  return {
    name: cleanName(text(saved.name)), coach: cleanName(text(saved.coach), COACH_LENGTH), phrase: cleanName(text(saved.phrase), PHRASE_LENGTH),
    light: saved.light === true, photo,
    ...(isColor(text(saved.color)) && { color: text(saved.color).toLowerCase() }),
    ...(covers.includes(saved.cover as Cover) && (saved.cover !== "foto" || photo) && { cover: saved.cover as Cover }),
    ...(Array.isArray(room) && { room: every.filter((id) => room.includes(id)) }),
    ...(logo && isPicture(text(logo.src)) && {
      logo: { src: text(logo.src), dark: Number(logo.dark) || 0, light: Number(logo.light) || 0, ratio: ratioOf(logo.ratio), edge: isColor(text(logo.edge)) ? text(logo.edge) : "", color: isColor(text(logo.color)) ? text(logo.color) : "" },
    }),
  };
}

type Left = { look: Record<string, string>; logo?: string; photo?: string };
/**
 * What the gym looks like comes from the link that was opened, and from the last visit after that. A link says all of
 * it, so nothing of somebody else's gym stays behind, except for the ones that only had a name or a color.
 */
export function found(): { gym: Gym; linked: boolean; gone: boolean } {
  const link = new URLSearchParams(location.search);
  if (link.has("previa")) {
    const left = JSON.parse(document.getElementById(LEFT)?.textContent || "null") as Left | null;
    if (left) return { gym: { ...newGym, ...unpack((key) => left.look[key] ?? null, left) }, linked: true, gone: false };
    return { gym: { ...newGym, ...fromLastVisit() }, linked: false, gone: true };
  }
  const saved = fromLastVisit();
  if (link.has("academia")) return { gym: { ...newGym, ...unpack((key) => link.get(key)) }, linked: true, gone: false };
  return { gym: { ...newGym, ...saved, ...unpack((key) => link.get(key)) }, linked: link.has("cor"), gone: false };
}

/** Whether the link has to go by the server, for it cannot carry pictures by itself. */
export const hasPictures = ({ logo, cover, photo }: Gym) => !!logo || (cover === "foto" && !!photo);

const blobOf = async (src: string) => (await fetch(src)).blob();
let last = { of: "", link: "" };
/** A link that opens with the whole look. With pictures, they go to the server first. */
export async function linkTo(gym: Gym) {
  const link = new URL("/academias", location.href);
  const look = pack(gym);
  if (!hasPictures(gym)) {
    link.search = new URLSearchParams(look).toString();
    return link.href;
  }
  const photo = gym.cover === "foto" ? gym.photo : "";
  const of = JSON.stringify([look, gym.logo?.src, photo]);
  if (of === last.of) return last.link;
  const form = new FormData();
  form.set("look", JSON.stringify(look));
  if (gym.logo) form.set("logo", await blobOf(gym.logo.src));
  if (photo) form.set("photo", await blobOf(photo));
  const answer = await fetch("/previa", { method: "POST", body: form });
  if (!answer.ok) throw new Error(String(answer.status));
  const { id } = (await answer.json()) as { id: string };
  link.search = new URLSearchParams({ previa: id }).toString();
  last = { of, link: link.href };
  return link.href;
}

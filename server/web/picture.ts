import type { Logo } from "./theme";

const LOGO_SIDE = 480;
const PHOTO_SIDE = 1080;
/** Larger than this and it is not looked at. Phones take photos of up to 12 MB. */
const MOST = 15 * 1024 * 1024;

type Measured = Omit<Logo, "src"> & { box: [left: number, top: number, right: number, bottom: number] };
const hex = (channels: number[]) => "#" + channels.map((c) => Math.round(c).toString(16).padStart(2, "0")).join("");

/** What there is around a logo, what of it is only margin, and which colors it is made of. */
export function measure(data: ArrayLike<number>, w: number, h: number): Measured | null {
  const at = (x: number, y: number) => (y * w + x) * 4;
  const border: number[] = [];
  for (let x = 0; x < w; x++) border.push(at(x, 0), at(x, h - 1));
  for (let y = 0; y < h; y++) border.push(at(0, y), at(w - 1, y));
  const clear = border.filter((i) => data[i + 3]! < 40).length > border.length * 0.5;
  // The middle one of each channel, so that something that touches the border doesn't change it.
  const edge = clear ? [] : [0, 1, 2].map((c) => border.map((i) => data[i + c]!).sort((a, b) => a - b)[border.length >> 1]!);
  const margin = (i: number) => data[i + 3]! < 40 || (!clear && Math.hypot(data[i]! - edge[0]!, data[i + 1]! - edge[1]!, data[i + 2]! - edge[2]!) < 34);
  const box: Measured["box"] = [w, h, -1, -1];
  let seen = 0, dark = 0, light = 0;
  const hues = Array.from({ length: 24 }, () => [0, 0, 0, 0]);
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++) {
      const i = at(x, y);
      if (margin(i)) continue;
      box[0] = Math.min(box[0], x);
      box[1] = Math.min(box[1], y);
      box[2] = Math.max(box[2], x);
      box[3] = Math.max(box[3], y);
      seen++;
      const [r, g, b] = [data[i]!, data[i + 1]!, data[i + 2]!];
      const high = Math.max(r, g, b);
      const spread = high - Math.min(r, g, b);
      if (spread < high * 0.38 || high < 60) {
        if (high < 90) dark++;
        else if (high > 190) light++;
        continue;
      }
      const turn = high === r ? ((g - b) / spread + 6) % 6 : high === g ? (b - r) / spread + 2 : (r - g) / spread + 4;
      const hue = hues[Math.floor(turn * 4) % 24]!;
      hue[0]! += r;
      hue[1]! += g;
      hue[2]! += b;
      hue[3]!++;
    }
  if (!seen) return null;
  const main = hues.reduce((most, one) => (one[3]! > most[3]! ? one : most));
  // White letters on red are the logo of a red gym.
  const colorful = !clear && Math.max(...edge) >= 60 && Math.max(...edge) - Math.min(...edge) >= Math.max(...edge) * 0.38;
  const color = main[3]! > seen * 0.04 ? hex(main.slice(0, 3).map((sum) => sum / main[3]!)) : colorful ? hex(edge) : "";
  return { edge: clear ? "" : hex(edge), box, dark: dark / seen, light: light / seen, color, ratio: (box[2] - box[0] + 1) / (box[3] - box[1] + 1) };
}

export class Refused extends Error {}
async function open(file: File) {
  // An iPhone turns its own format into JPEG for whoever asks for one.
  if (!/^image\/(png|jpeg|webp)$/.test(file.type)) throw new Refused("Use uma imagem PNG, JPG ou WebP.");
  if (file.size > MOST) throw new Refused("Essa imagem passa de 15 MB. Use uma menor.");
  const image = new Image();
  image.src = URL.createObjectURL(file);
  try {
    await image.decode();
    if (!image.naturalWidth || !image.naturalHeight) throw 0;
  } catch {
    throw new Refused("Não deu para abrir essa imagem. Tente outra.");
  } finally {
    URL.revokeObjectURL(image.src);
  }
  return image;
}
function draw(image: CanvasImageSource, [left, top, width, height]: number[], most: number) {
  const scale = Math.min(1, most / Math.max(width!, height!));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(width! * scale));
  canvas.height = Math.max(1, Math.round(height! * scale));
  const context = canvas.getContext("2d", { willReadFrequently: true })!;
  context.imageSmoothingQuality = "high";
  context.drawImage(image, left!, top!, width!, height!, 0, 0, canvas.width, canvas.height);
  return { canvas, context };
}

/** A logo ready for the app: without its empty margin, no larger than it is shown, and with what `plate` asks. */
export async function readLogo(file: File): Promise<Logo> {
  const image = await open(file);
  const { canvas, context } = draw(image, [0, 0, image.naturalWidth, image.naturalHeight], 900);
  const measured = measure(context.getImageData(0, 0, canvas.width, canvas.height).data, canvas.width, canvas.height);
  if (!measured) throw new Refused("Essa imagem está em branco. Tente outra.");
  const { box: [left, top, right, bottom], ...rest } = measured;
  const cut = draw(canvas, [left, top, right - left + 1, bottom - top + 1], LOGO_SIDE).canvas;
  // A browser that does not write WebP writes PNG, which also keeps what is transparent.
  return { ...rest, src: cut.toDataURL("image/webp", 0.92) };
}
export async function readPhoto(file: File) {
  const image = await open(file);
  return draw(image, [0, 0, image.naturalWidth, image.naturalHeight], PHOTO_SIDE).canvas.toDataURL("image/jpeg", 0.8);
}

/** A small picture made of whole pixels. Colors are written as 0xRRGGBB. */
export class Pen {
  readonly pixels: Uint32Array;
  readonly image: ImageData;
  constructor(
    readonly w: number,
    readonly h: number,
  ) {
    this.image = new ImageData(w, h);
    this.pixels = new Uint32Array(this.image.data.buffer);
  }
  dot(x: number, y: number, color: number) {
    if (x >= 0 && x < this.w && y >= 0 && y < this.h) this.pixels[y * this.w + x] = flip(color);
  }
  box(x: number, y: number, width: number, height: number, color: number) {
    const left = Math.max(0, Math.round(x));
    const top = Math.max(0, Math.round(y));
    const right = Math.min(this.w, Math.round(x) + Math.trunc(width));
    const bottom = Math.min(this.h, Math.round(y) + Math.trunc(height));
    const ink = flip(color);
    for (let py = top; py < bottom; py++) for (let px = left; px < right; px++) this.pixels[py * this.w + px] = ink;
  }
  disc(cx: number, cy: number, radius: number, color: number) {
    for (let y = Math.floor(cy - radius); y <= cy + radius + 1; y++)
      for (let x = Math.floor(cx - radius); x <= cx + radius + 1; x++)
        if ((x - cx) ** 2 + (y - cy) ** 2 <= radius * radius) this.dot(x, y, color);
  }
  /** A limb through all the points. */
  limb(thickness: number, color: number, ...points: [number, number][]) {
    const offset = (thickness - 1) / 2;
    for (let i = 1; i < points.length; i++) {
      const [x0, y0] = points[i - 1]!;
      const [x1, y1] = points[i]!;
      const steps = Math.max(1, Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
      for (let s = 0; s <= steps; s++)
        this.box(x0 + ((x1 - x0) * s) / steps - offset, y0 + ((y1 - y0) * s) / steps - offset, thickness, thickness, color);
    }
  }
}

/** Canvas memory holds colors the other way around. */
export const flip = (color: number) => (0xff000000 | ((color & 0xff) << 16) | (color & 0xff00) | ((color >> 16) & 0xff)) >>> 0;
export const number = (color: string) => parseInt(color.slice(1), 16);
export function blend(a: number, b: number, t: number) {
  const channel = (shift: number) => {
    const from = (a >> shift) & 0xff;
    return Math.trunc(from + (((b >> shift) & 0xff) - from) * t) << shift;
  };
  return channel(16) | channel(8) | channel(0);
}
export const clamp = (value: number, low = 0, high = 1) => Math.min(high, Math.max(low, value));
export const lerp = (a: number, b: number, t: number) => a + (b - a) * t;
export const smooth = (t: number) => {
  const at = clamp(t);
  return at * at * (3 - 2 * at);
};
export function hash(a: number, b: number) {
  let n = (Math.imul(Math.trunc(a), 374761393) + Math.imul(Math.trunc(b), 668265263)) | 0;
  n = Math.imul(n ^ (n >>> 13), 1274126177);
  return ((n ^ (n >>> 16)) & 0xffff) / 65535;
}

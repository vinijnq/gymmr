import { type Pen, blend, clamp, flip, hash, lerp, number, smooth } from "./pen";
import { mix as tint } from "./theme";

/** The same places the app is painted with, ported from PixelScene.kt and Stage.kt. */
type Prop = "bench" | "bars" | "rack" | "palms" | "hammock";
export type Scene = {
  /** From the top of the picture down to the horizon. */
  sky: number[];
  sun: number;
  /** Back to front. */
  hills: number[];
  water?: number;
  front: number;
  cloud: number;
  accent: number;
  stars?: boolean;
  moon?: boolean;
  sunX: number;
  prop: Prop;
  seed: number;
};

export const scenes = {
  sunset: {
    sky: [0x2b1b33, 0x5b2a3f, 0xa3423f, 0xe0703f, 0xffb25e], sun: 0xfff0b8, hills: [0xb9563f, 0x7e3440], water: 0x6e2f3d,
    front: 0x1d0f1b, cloud: 0x8c4650, accent: 0xff9d5c, sunX: 0.3, prop: "bench", seed: 11,
  },
  night: {
    sky: [0x0b0f2b, 0x1a2152, 0x343a80, 0x6a5fa8, 0xb68ac0], sun: 0xf4f1ff, hills: [0x565294, 0x343769], water: 0x2a2f66,
    front: 0x090b1f, cloud: 0x2d3268, accent: 0x9da6ff, stars: true, moon: true, sunX: 0.7, prop: "bars", seed: 29,
  },
  dusk: {
    sky: [0x1c1238, 0x41205f, 0x7c357f, 0xc45590, 0xf59aa0], sun: 0xffe9a6, hills: [0xa34b8a, 0x6e3479, 0x43235c],
    front: 0x160c26, cloud: 0x5f2f6e, accent: 0xee8fc0, stars: true, sunX: 0.34, prop: "rack", seed: 47,
  },
  valley: {
    sky: [0x0d2430, 0x17454d, 0x2f7568, 0x7db48a, 0xebdd9c], sun: 0xfff3be, hills: [0x5f9e82, 0x36705f, 0x1e4a45],
    front: 0x081a1b, cloud: 0x3b7068, accent: 0x8fd6a6, sunX: 0.66, prop: "palms", seed: 83,
  },
  beach: {
    sky: [0x1b4a73, 0x2f7596, 0x62a9b5, 0xaedacb, 0xfbe6c4], sun: 0xfffbe6, hills: [0x6fa9b0, 0x43808f], water: 0x2c7690,
    front: 0x0a2333, cloud: 0xb9ddd8, accent: 0x9adbe0, sunX: 0.3, prop: "hammock", seed: 101,
  },
} satisfies Record<string, Scene>;
export type SceneName = keyof typeof scenes;

/** The app's scenery in the colors of a gym. */
export function sceneOf(color: string, ground: string): Scene {
  const dark = (share: number) => number(tint(color, "#120a1c", share));
  const light = (share: number) => number(tint(color, "#fff3d0", share));
  return {
    ...scenes.sunset, sky: [dark(0.86), dark(0.7), dark(0.42), dark(0.08), light(0.4)], sun: light(0.85),
    hills: [dark(0.3), dark(0.58)], water: dark(0.62), front: number(ground), cloud: dark(0.5),
  };
}

const Bayer = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];
export const bayer = (x: number, y: number) => (Bayer[(y & 3) * 4 + (x & 3)]! + 0.5) / 16;
/** Cuts a smooth value into steps and blends the edges with the classic pixel art checker. */
const stepped = (value: number, steps: number, x: number, y: number) => Math.floor(value * steps + bayer(x, y)) / steps;

function fbm(x: number, seed: number) {
  let sum = 0;
  let size = 0.5;
  for (let octave = 0; octave < 4; octave++) {
    const cell = Math.floor(x);
    sum += size * lerp(hash(cell, seed + octave), hash(cell + 1, seed + octave), smooth(x - cell));
    size /= 2;
    x *= 2.1;
  }
  return sum / 0.9375;
}

const fronds = [[-1, 0.2], [-0.95, 0.75], [-0.5, 1.15], [0.12, 1.2], [0.6, 1.1], [1, 0.7], [0.95, 0.15]] as const;
const craters = [[-0.35, -0.25, 0.24], [0.38, 0.12, 0.17], [-0.12, 0.48, 0.15], [0.18, -0.6, 0.11]] as const;

/** For a guest the ground is left free in the middle, and whoever it is gets drawn on top. */
export type Actor = "athlete" | "dog" | "guest" | null;
/** @param sun how high the sun stands, from 0 to 1. @param pose of whoever is in the picture, from 0 to 1. */
export type PaintLandscape = (pen: Pen, frame: number, sun: number, pose: number, keep?: (x: number, y: number) => boolean) => void;

/** @param ceiling what the sun stays under, in squares, for whatever lies on top of the sky. */
export function landscape(scene: Scene, w: number, h: number, actor: Actor, propAt = 0.73, ceiling = 0): PaintLandscape {
  const horizon = Math.round(h * (scene.water ? 0.66 : 0.74));
  const open = actor === "guest";
  const sunRadius = Math.max(4, Math.min(w * 0.105, h * 0.17));
  const mirrored = scene.sunX > 0.5;
  const sunSide = mirrored ? 1 : -1;
  const mask = new Uint8Array(w * h);
  const set = (x: number, y: number) => {
    x = Math.round(x);
    y = Math.round(y);
    if (x >= 0 && x < w && y >= 0 && y < h) mask[y * w + x] = 1;
  };

  const propX = Math.round((mirrored ? 1 - propAt : propAt) * w);
  const unit = clamp(Math.min(w, h) / 110, 0.6, 2.4);
  const floor = Math.round(h * (open ? 0.9 : 0.885));
  const dogX = propX + Math.round(sunSide * 31 * unit);
  for (let x = 0; x < w; x++) {
    const u = mirrored ? 1 - x / w : x / w;
    const ground = Math.round(h * (0.955 - 0.085 * smooth((u - 0.3) / 0.4)) - fbm(u * 6, scene.seed + 40) * h * 0.035);
    const away = Math.min(Math.max(0, Math.abs(x - propX) - 27 * unit), Math.max(0, Math.abs(x - dogX) - 9 * unit));
    const level = open ? 1 - smooth((Math.abs(x - w / 2) - 58) / 24) : 1 - smooth(away / (16 * unit));
    const top = Math.round(lerp(ground, floor, level));
    for (let y = top; y < h; y++) set(x, y);
  }
  const box = (x0: number, y0: number, x1: number, y1: number) => {
    const left = Math.round(propX + x0 * unit);
    const right = left + Math.max(1, Math.round((x1 - x0) * unit));
    const bottom = Math.round(floor - y0 * unit);
    const top = bottom - Math.max(1, Math.round((y1 - y0) * unit));
    for (let x = left; x < right; x++) for (let y = top; y < bottom; y++) set(x, y);
  };
  const palm = (x: number, height: number, lean: number) => {
    const trunk = (t: number) => x + lean * height * t * t;
    for (let i = 0; i <= Math.round(height); i++) {
      set(trunk(i / height), floor - i);
      set(trunk(i / height) + 1, floor - i);
    }
    const reach = height * 0.4;
    for (const [out, up] of fronds)
      for (let i = 0; i <= reach * 2; i++) {
        const t = i / (reach * 2);
        const hang = Math.round(height * 0.075 * Math.sin(t * Math.PI));
        for (let dy = 0; dy <= hang; dy++)
          set(trunk(1) + out * reach * t, Math.round(floor - height + reach * (0.95 * t * t - up * 0.9 * t)) + dy);
      }
  };
  if (scene.prop === "bench" && !open)
    for (const [a, b, c, d] of [[-14, 8, 15.4, 10], [-10, 0, -8.6, 8], [10, 0, 11.4, 8], [-12, 0, -6.6, 1], [8, 0, 13.4, 1], [17, 0, 18.4, 25], [14.6, 0, 20.8, 1], [15.6, 21, 18.4, 22]] as const)
      box(a, b, c, d);
  if (scene.prop === "rack" && !open)
    for (const [a, b, c, d] of [[-11, 0, -9, 40], [9, 0, 11, 40], [-11, 38, 11, 40], [-14, 0, -6, 1.6], [6, 0, 14, 1.6]] as const) box(a, b, c, d);
  if (scene.prop === "bars" && !open)
    for (const [a, b, c, d] of [[-25, 0, -23, 32], [-6, 0, -4, 42], [13, 0, 15, 42], [26, 0, 28, 24], [-25, 30.4, -5, 32], [-6, 40.4, 15, 42], [14, 22.4, 28, 24]] as const)
      box(a, b, c, d);
  if (scene.prop === "palms" && !open) {
    palm(propX, 46 * unit, 0.16);
    palm(propX + 15 * unit, 32 * unit, -0.12);
  }
  if (scene.prop === "hammock" && !open) {
    const half = 17 * unit;
    palm(propX - half, 44 * unit, -0.1);
    palm(propX + half, 40 * unit, 0.12);
    for (let x = Math.ceil(propX - half); x <= propX + half; x++) {
      const t = (x - propX) / half;
      const rope = floor - (8 + 9 * t * t) * unit;
      const cloth = Math.abs(t) < 0.72 ? 3.5 * unit * (1 - t * t) : 0;
      for (let y = Math.round(rope); y <= rope + cloth; y++) set(x, y);
    }
  }
  if (scene.prop !== "palms" && scene.prop !== "hammock") {
    // The pines keep to the edge, however wide the picture is.
    const reach = Math.min(1, (h * 0.9) / w);
    for (let i = 0; i < 9; i++) {
      const u = (0.02 + i * 0.018) * reach;
      const x = Math.round((mirrored ? 1 - u : u) * w);
      const height = Math.round(h * (0.09 + 0.13 * hash(i, scene.seed))) + Math.trunc(h * 0.03);
      for (let y = 0; y < height; y++) {
        const half = Math.round((height - 1 - y) * 0.24 * (0.55 + (0.45 * ((height - y) % 4)) / 3));
        for (let dx = -half; dx <= half; dx++) set(x + dx, h - y);
      }
    }
  }

  const layers = scene.hills.length;
  // Wide pictures get more mountains, not longer ones.
  const stretch = Math.max(1, w / (h * 1.25));
  const hills = scene.hills.map((color, layer) => {
    const base = horizon - h * (0.17 - (0.13 * layer) / layers);
    const size = Math.min(h, w) * (0.34 - 0.06 * layer);
    const top = Array.from({ length: w }, (_, x) =>
      Math.round(base - (fbm((x / w) * (3.2 + layer) * stretch + layer * 7.3, scene.seed + layer) - 0.35) * size),
    );
    return { color, top };
  });
  const sunX = scene.sunX * w;
  const last = scene.sky.length - 1;

  function land(x: number, y: number) {
    for (let i = layers - 1; i >= 0; i--) {
      const { color, top } = hills[i]!;
      if (y < top[x]!) continue;
      if (y === top[x]) return blend(color, scene.sun, Math.max(0, 1 - Math.abs(x - sunX) / (w * 0.45)) * 0.5);
      return blend(color, scene.sky[last - 1]!, Math.min(0.32, stepped(((y - top[x]!) / (h * 0.22)) * 0.4, 6, x, y)));
    }
    return -1;
  }
  const free = (x: number, y: number) => x >= 0 && x < w && y >= 0 && y < h && !mask[y * w + x];
  const still = new Int32Array(w * h);
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++) {
      const rim = Math.max(0.12, 0.62 - 0.5 * Math.abs(x / w - scene.sunX)) * 0.85;
      still[y * w + x] = mask[y * w + x]
        ? free(x, y - 1) || free(x + sunSide, y)
          ? blend(scene.front, scene.sun, rim)
          : scene.front
        : scene.water && y >= horizon
          ? -1
          : land(x, y);
    }

  const wide = w * 2;
  const cloudRows = Math.trunc(h * 0.46 + 1);
  const clouds = new Uint8Array(wide * cloudRows);
  for (let y = 0; y < cloudRows; y++)
    for (let x = 0; x < wide; x++) {
      const n = fbm((x / w) * 3.4 * stretch + Math.trunc(y / 2) * 0.013, scene.seed + Math.trunc((Math.trunc(y / 3) * 3) / Math.max(1, Math.trunc(h / 34))) * 5);
      clouds[y * wide + x] = n > 0.66 ? 48 : n > 0.62 ? 24 : 0;
    }
  const settled = (y: number) => smooth(y / (h * 0.16));

  function water(x: number, y: number, frame: number) {
    const depth = (y - horizon) / Math.max(1, h - horizon);
    const base = blend(scene.water!, scene.front, stepped(depth * 0.7, 6, x, y));
    const run = 2 + Math.trunc(hash(y, 3) * 4);
    const cell = Math.trunc((x + Math.trunc(hash(y, 5) * 9)) / run);
    const spark = hash(cell * 31 + y * 57, Math.trunc((frame + Math.trunc(hash(cell, y) * 4)) / 4));
    const away = Math.abs(x - sunX) / (sunRadius * (0.9 + depth * 1.8));
    if (spark < 0.62 * (1 - away)) return blend(scene.sun, scene.water!, 0.15 + depth * 0.35);
    return spark > 0.86 ? blend(base, scene.sky[last]!, 0.28) : base;
  }
  // Which pixels are stars never changes, so they are looked for once.
  const stars = new Uint8Array(scene.stars ? w * Math.trunc(h * 0.5) : 0);
  for (let i = 0; i < stars.length; i++) {
    const x = i % w;
    const y = Math.trunc(i / w);
    const lit = (px: number, py: number) => hash(px * 13 + 7, py * 29 + scene.seed);
    stars[i] = lit(x, y) > 0.993 ? 2 : Math.max(lit(x - 1, y), lit(x + 1, y), lit(x, y - 1), lit(x, y + 1)) > 0.9988 ? 1 : 0;
  }
  function sky(x: number, y: number, frame: number, sunY: number) {
    const u = (x + 0.5 - sunX) / sunRadius;
    const v = (y + 0.5 - sunY) / sunRadius;
    const d = Math.sqrt(u * u + v * v);
    if (d <= 1) {
      const crater = scene.moon && craters.some(([cu, cv, r]) => Math.hypot(u - cu, v - cv) < r);
      const shade = clamp(stepped(smooth((v + 0.3) / 1.3) * 0.5, 5, x, y));
      return blend(scene.sun, scene.sky[last]!, crater ? Math.max(0.4, shade) : shade);
    }
    const at = clamp(stepped(y / horizon, 44, x, y)) * last;
    const band = Math.min(Math.trunc(at), last - 1);
    let color = blend(scene.sky[band]!, scene.sky[band + 1]!, at - band);
    const star = stars[y * w + x];
    if (star) color = blend(color, scene.sun, star === 1 ? 0.45 : hash(x + y * 3, Math.trunc(frame / 5)) > 0.25 ? 0.9 : 0.35);
    if (y < cloudRows) {
      const moved = (x + Math.trunc(frame * 0.0012 * w)) % (wide * 2);
      const n = clouds[y * wide + (moved < wide ? moved : wide * 2 - 1 - moved)]!;
      if (n) color = blend(color, scene.cloud, (n / 100) * settled(y));
    }
    if (d > 4.4) return color;
    const glow = clamp(1 - (d - 1) / 3.4);
    return blend(color, scene.sun, clamp(stepped(glow * glow * 0.5 * settled(y), 24, x, y)));
  }

  const stage = performer(scene, w, h, propX, dogX, floor, unit, sunSide);
  return (pen, frame, sun, pose, keep) => {
    const ridge = hills[0]!.top[Math.trunc(sunX)]!;
    const sunY = lerp(ridge, Math.min(ridge - sunRadius * 0.4, Math.max(sunRadius * 1.6, h * 0.24, ceiling + sunRadius)), sun);
    for (let y = 0; y < h; y++)
      for (let x = 0; x < w; x++) {
        if (keep && !keep(x, y)) continue;
        const fixed = still[y * w + x]!;
        const color = fixed >= 0 ? fixed : scene.water && y >= horizon ? water(x, y, frame) : sky(x, y, frame, sunY);
        pen.pixels[y * w + x] = flip(color);
      }
    stage(pen, actor, pose, keep);
  };
}

type Kind = 1 | 2 | 3 | 4 | 5 | 6 | 7;
const BODY = 1, CLOTHES = 2, GEAR = 3, FUR = 4, EAR = 5, GROOVE = 6, BAR_END = 7;

/** Whoever is in the scene, as a dark figure with the sun on one side. Units from the middle of the equipment, up from the floor. */
function performer(scene: Scene, w: number, h: number, propX: number, dogX: number, floor: number, unit: number, sunSide: number) {
  const layer = new Uint8Array(w * h);
  const { front, sun } = scene;
  const colors = [0, blend(front, scene.hills.at(-1)!, 0.2), blend(scene.accent, front, 0.3), front, blend(0xd08a45, front, 0.22), blend(0x8a5228, front, 0.3), blend(front, sun, 0.26), blend(front, sun, 0.8)];
  let origin = propX;
  let facing = 1;
  function limb(kind: Kind, x0: number, y0: number, r0: number, x1: number, y1: number, r1: number) {
    const ax = origin + x0 * facing * unit;
    const ay = floor - y0 * unit;
    const bx = origin + x1 * facing * unit;
    const by = floor - y1 * unit;
    const widest = Math.max(r0, r1) * unit;
    const length = (bx - ax) ** 2 + (by - ay) ** 2;
    for (let y = Math.max(0, Math.trunc(Math.min(ay, by) - widest) - 1); y <= Math.min(h - 1, Math.ceil(Math.max(ay, by) + widest)); y++)
      for (let x = Math.max(0, Math.trunc(Math.min(ax, bx) - widest) - 1); x <= Math.min(w - 1, Math.ceil(Math.max(ax, bx) + widest)); x++) {
        const px = x + 0.5 - ax;
        const py = y + 0.5 - ay;
        const t = length ? clamp((px * (bx - ax) + py * (by - ay)) / length) : 0;
        if (Math.hypot(px - (bx - ax) * t, py - (by - ay) * t) <= Math.max(0.72, lerp(r0, r1, t) * unit)) layer[y * w + x] = kind;
      }
  }
  const ball = (kind: Kind, x: number, y: number, r: number) => limb(kind, x, y, r, x, y, r);
  const barEnd = (x: number, y: number) => {
    ball(GEAR, x, y, 4.6);
    ball(GROOVE, x, y, 3.2);
    ball(GEAR, x, y, 2.5);
    ball(BAR_END, x, y, 0.9);
  };
  function arm(sx: number, sy: number, hx: number, hy: number, bend: number) {
    const bone = 6.9;
    const dx = hx - sx;
    const dy = hy - sy;
    const reach = clamp(Math.hypot(dx, dy), 0.1, bone * 2);
    const out = Math.sqrt(Math.max(0, bone * bone - (reach * reach) / 4)) * bend;
    const ex = sx + dx / 2 + (dy / reach) * out;
    const ey = sy + dy / 2 - (dx / reach) * out;
    limb(BODY, sx, sy, 1.7, ex, ey, 1.25);
    limb(BODY, ex, ey, 1.2, hx, hy, 0.85);
  }
  function trunk(middle: number, shoulders: number) {
    for (const side of [-1, 1]) limb(BODY, middle + side * 3.4, shoulders - 1, 2.1, middle + side * 1.2, shoulders - 8.5, 1.8);
    limb(BODY, middle, shoulders - 1, 3, middle, shoulders - 8.5, 2.6);
    limb(CLOTHES, middle - 1.6, shoulders - 11.2, 2, middle + 1.6, shoulders - 11.2, 2);
    for (const side of [-1, 1]) limb(CLOTHES, middle + side * 1.7, shoulders - 11.2, 2.1, middle + side * 2, shoulders - 13.4, 1.9);
  }
  function head(middle: number, shoulders: number) {
    limb(BODY, middle, shoulders, 1.4, middle, shoulders + 3, 1.3);
    ball(BODY, middle, shoulders + 5, 2.35);
    ball(BODY, middle, shoulders + 5.8, 2.2);
  }
  function bench(up: number) {
    const hand = lerp(18.4, 26.4, up);
    limb(BODY, -4.5, 12.3, 2.3, -12, 13.4, 1.6);
    limb(BODY, -12, 13.2, 1.6, -11.4, 1.6, 0.95);
    limb(GEAR, -13.8, 0.9, 0.9, -10.8, 1, 1);
    limb(BODY, -1.5, 12.5, 2.4, 7, 13, 3);
    limb(CLOTHES, -8.4, 13, 1.75, -3.6, 12.2, 2.2);
    limb(BODY, 8, 13, 1.4, 11, 13.2, 1.4);
    ball(BODY, 12.8, 13.5, 2.5);
    arm(7.4, 13.2, 7, hand, -1);
    barEnd(7, hand);
  }
  function pullUp(up: number) {
    const bar = 41.2;
    const middle = 4.5;
    const shoulders = lerp(bar - 14.4, bar - 4.6, up);
    for (const side of [-1, 1]) {
      limb(BODY, middle + side * 1.9, shoulders - 11.5, 2, middle + side * 2.3, shoulders - 18.5, 1.5);
      limb(BODY, middle + side * 2.3, shoulders - 18.5, 1.4, middle + side * 0.8, shoulders - 24, 0.9);
    }
    trunk(middle, shoulders);
    for (const side of [-1, 1]) arm(middle + side * 4.4, shoulders, middle + side * 6.6, bar, side);
    head(middle, shoulders);
  }
  function squat(up: number) {
    const down = 1 - up;
    const hips = lerp(17.6, 9.4, down);
    const shoulders = hips + 11;
    for (const side of [-1, 1]) {
      const kneeX = side * lerp(3.4, 8, down);
      const kneeY = lerp(9.4, 9, down);
      limb(BODY, side * 1.9, hips, 2.2, kneeX, kneeY, 1.6);
      limb(BODY, kneeX, kneeY, 1.6, side * 5, 1.6, 0.95);
      limb(GEAR, side * 4.6, 0.9, 0.9, side * 6.6, 0.8, 0.8);
    }
    trunk(0, shoulders);
    head(0, shoulders);
    limb(GEAR, -23, shoulders + 0.9, 0.55, 23, shoulders + 0.9, 0.55);
    for (const side of [-1, 1]) {
      limb(GEAR, side * 15.4, shoulders - 5.5, 1, side * 15.4, shoulders + 7.3, 1);
      limb(GEAR, side * 18.2, shoulders - 3.9, 1, side * 18.2, shoulders + 5.7, 1);
      limb(BODY, side * 4.4, shoulders, 1.6, side * 7.8, shoulders - 4.6, 1.15);
      limb(BODY, side * 7.8, shoulders - 4.6, 1.15, side * 7.6, shoulders + 0.9, 0.85);
    }
  }
  function dog(wag: number) {
    limb(FUR, 4, 1.6, 0.95, 7.4, 2.2 + wag, 0.8);
    limb(FUR, 7.4, 2.2 + wag, 0.8, 9, 5 + wag * 1.8, 0.5);
    limb(FUR, 2.4, 3.2, 3.1, 1.4, 5, 2.9);
    limb(FUR, 1.4, 5.4, 2.8, -1.4, 9.6, 2.1);
    limb(FUR, -1.8, 8, 1.3, -2.4, 0.9, 0.75);
    limb(FUR, -2.4, 0.7, 0.7, -3.5, 0.7, 0.6);
    limb(FUR, 0.4, 0.8, 0.8, 2.6, 0.8, 0.8);
    limb(FUR, -1.4, 9.6, 1.8, -2.4, 12.6, 1.7);
    ball(FUR, -2.7, 13.2, 2.2);
    limb(FUR, -3.8, 12.7, 1.3, -5.9, 12.3, 0.8);
    limb(EAR, -1.6, 14.4, 0.8, -0.5, 12, 0.75);
  }
  const empty = (x: number, y: number) => x >= 0 && x < w && y >= 0 && y < h && !layer[y * w + x];
  return (pen: Pen, actor: Actor, pose: number, keep?: (x: number, y: number) => boolean) => {
    layer.fill(0);
    origin = propX;
    facing = 1;
    if (actor === "athlete") {
      if (scene.prop === "bench") bench(pose);
      if (scene.prop === "bars") pullUp(pose);
      if (scene.prop === "rack") squat(pose);
    } else if (scene.prop === "bench" && actor !== "guest") barEnd(15.8, 23.4);
    if (actor === "dog" || (actor === "athlete" && (scene.prop === "palms" || scene.prop === "hammock"))) {
      origin = dogX;
      facing = -sunSide;
      dog(Math.sin(pose * Math.PI * 4) * 0.8);
    }
    for (let y = Math.max(0, Math.trunc(floor - 60 * unit)); y < h; y++)
      for (let x = 0; x < w; x++) {
        const kind = layer[y * w + x]!;
        if (!kind || (keep && !keep(x, y))) continue;
        const color = colors[kind]!;
        const lit = empty(x + sunSide, y) || empty(x, y - 1) ? 0.62 : empty(x + 2 * sunSide, y) ? 0.16 : 0;
        pen.pixels[y * w + x] = flip(lit ? blend(color, sun, lit) : color);
      }
  };
}

/** Up with intent, a short hold, down slowly. */
export function pose(millis: number) {
  const t = (millis % 3600) / 3600;
  return t < 0.1 ? 0 : t < 0.42 ? smooth((t - 0.1) / 0.32) : t < 0.5 ? 1 : 1 - smooth((t - 0.5) / 0.5);
}

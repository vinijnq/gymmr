import { type Pen, blend, hash } from "./pen";

const INK = 0x24143d;
type Look = { skin: number; hair: number; shirt: number; shorts: number };
const Ana: Look = { skin: 0x9a5b3c, hair: 0x2a1420, shirt: 0xffe27a, shorts: 0x3a2150 };
const Leo: Look = { skin: 0xf0b48a, hair: 0x6b3420, shirt: 0xff6f61, shorts: 0x16204e };
const Bia: Look = { skin: 0x6b3d2c, hair: 0x1a0e16, shirt: 0x5fe0c0, shorts: 0x2a1540 };
const Caio: Look = { skin: 0xd9956a, hair: 0x20141c, shirt: 0xffffff, shorts: 0x20304a };

export const rooms = ["press", "pullup", "kitchen", "squat", "run", "sleep"] as const;
export type RoomName = (typeof rooms)[number];

/** Wall, the darker half below it and the floor of each room. The page borrows them for its text. */
export const tones: Record<RoomName, [wall: number, low: number, floor: number]> = {
  press: [0xff8a5c, 0xe96a4c, 0x8e2f3f],
  pullup: [0x5b68d8, 0x424cb4, 0x232a6e],
  kitchen: [0x57c28c, 0x3fa477, 0x1c5a4a],
  squat: [0xc25aa8, 0x9f4192, 0x4f1d5c],
  run: [0xff6b6b, 0xe04e58, 0x7a1f3d],
  sleep: [0x3fa9be, 0x2e8ba3, 0x14506b],
};

/** Up quickly, a short hold, down slowly: the way a good rep goes. */
function rep(frame: number) {
  const t = (frame % 32) / 32;
  const ease = (x: number) => x * x * (3 - 2 * x);
  return t < 0.28 ? ease(t / 0.28) : t < 0.42 ? 1 : t < 0.88 ? 1 - ease((t - 0.42) / 0.46) : 0;
}
const mix = (a: number, b: number, t: number) => a + (b - a) * t;
const sides = [-1, 1];

/**
 * A room of the gym with somebody inside living their part of the app.
 * @param cx where in the picture the person is. What belongs to the room stays around them.
 */
export function drawRoom(pen: Pen, room: RoomName, frame: number, cx = Math.floor(pen.w / 2)) {
  const [wall, low, ground] = tones[room];
  const floor = pen.h - 7;
  pen.box(0, 0, pen.w, pen.h, wall);
  pen.box(0, Math.round(pen.h - 24), pen.w, pen.h, low);
  pen.box(0, floor, pen.w, 8, ground);
  pen.box(0, 0, pen.w, 2, low);
  const at = frame + rooms.indexOf(room) * 7;
  people[room]({ pen, cx, floor, left: cx - 31, top: floor - 57 }, at);
}

type Spot = { pen: Pen; cx: number; floor: number; left: number; top: number };

function face({ pen }: Spot, x: number, y: number, look: Look) {
  pen.disc(x, y, 3.3, look.skin);
  pen.box(x - 3, y - 4, 7, 3, look.hair);
}
function torso({ pen }: Spot, x: number, shoulder: number, hip: number, look: Look) {
  pen.box(x - 4, shoulder, 9, hip - shoulder, look.shirt);
  pen.box(x - 4, hip, 9, 3, look.shorts);
}
function barbell({ pen, cx }: Spot, y: number) {
  pen.box(cx - 23, y, 47, 1, 0xe8e4f0);
  for (const side of sides) {
    pen.box(cx + side * 17 - 1, y - 5, 3, 11, INK);
    pen.box(cx + side * 20 - 1, y - 3, 2, 7, INK);
  }
}

const people: Record<RoomName, (spot: Spot, frame: number) => void> = {
  press(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    pen.box(left + 5, top + 8, 12, 15, 0xffd9a0);
    pen.box(left + 7, top + 10, 8, 5, 0xe96a4c);
    pen.box(left + 7, top + 17, 8, 1, 0xe96a4c);
    const up = rep(frame);
    const shoulder = floor - 20;
    const hand = mix(shoulder - 1, shoulder - 11, up);
    for (const side of sides) {
      pen.limb(3, Leo.skin, [cx + side * 3, floor - 9], [cx + side * 4, floor - 2]);
      pen.box(cx + side * 4 - 2, floor - 2, 5, 2, 0xffffff);
    }
    torso(spot, cx, shoulder, floor - 11, Leo);
    face(spot, cx, shoulder - 4, Leo);
    barbell(spot, hand);
    for (const side of sides) {
      const elbow = mix(shoulder + 6, shoulder - 5, up);
      pen.limb(2, Leo.skin, [cx + side * 5, shoulder + 1], [cx + side * 9, elbow], [cx + side * 9, hand]);
    }
  },
  pullup(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    pen.box(left + 45, top + 9, 13, 12, 0x1c2360);
    pen.disc(left + 52, top + 14, 3, 0xf4f1ff);
    const bar = top + 8;
    const shoulder = mix(bar + 13, bar + 3, rep(frame));
    pen.box(cx - 19, bar, 2, floor - bar, INK);
    pen.box(cx + 18, bar, 2, floor - bar, INK);
    for (const side of sides)
      pen.limb(3, Bia.skin, [cx + side * 3, shoulder + 11], [cx + side * 3, shoulder + 16], [cx + side * 2, shoulder + 19]);
    torso(spot, cx, shoulder, shoulder + 9, Bia);
    face(spot, cx, shoulder - 4, Bia);
    pen.box(cx + 3, shoulder - 6, 3, 5, Bia.hair);
    pen.box(cx - 19, bar, 39, 2, INK);
    for (const side of sides) {
      const elbow = (shoulder + bar) / 2 + 3;
      pen.limb(2, Bia.skin, [cx + side * 5, shoulder + 1], [cx + side * 10, elbow], [cx + side * 9, bar]);
    }
  },
  squat(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    for (let row = 0; row < 2; row++) {
      pen.box(left + 4, top + 14 + row * 9, 14, 1, 0x4f1d5c);
      for (let i = 0; i < 3; i++) pen.box(left + 5 + i * 4, top + 11 + row * 9, 3, 3, INK);
    }
    const down = rep(frame);
    const hip = floor - 11 + down * 6;
    const shoulder = hip - 9;
    barbell(spot, shoulder - 1);
    for (const side of sides) {
      const foot = cx + side * 6;
      pen.limb(3, Ana.skin, [cx + side * 3, hip + 2], [cx + side * (5 + down * 4), floor - 6 + down], [foot, floor - 2]);
      pen.box(foot - 2, floor - 2, 5, 2, 0xffe27a);
    }
    torso(spot, cx, shoulder, hip, Ana);
    face(spot, cx, shoulder - 4, Ana);
    pen.disc(cx, shoulder - 9, 1.6, Ana.hair);
    for (const side of sides)
      pen.limb(2, Ana.skin, [cx + side * 5, shoulder + 1], [cx + side * 9, shoulder + 5], [cx + side * 9, shoulder - 1]);
  },
  run(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    pen.box(left + 5, top + 9, 17, 10, 0x7a1f3d);
    for (let i = 0; i < 6; i++) pen.box(left + 7 + i * 2, top + 16 - (Math.sin(i * 1.4 + frame * 0.12) + 1) * 2.5, 1, 2, 0xffe27a);
    pen.box(cx - 16, floor - 3, 32, 3, INK);
    for (let i = 0; i < 6; i++) pen.box(cx - 15 + ((((i * 6 - frame * 2) % 30) + 30) % 30), floor - 3, 2, 1, 0xb9a6d6);
    pen.limb(2, INK, [cx + 14, floor - 3], [cx + 17, floor - 18], [cx + 12, floor - 18]);
    const swing = frame * 0.62;
    const hip = floor - 14 - Math.abs(Math.sin(swing)) * 1.6;
    const leg = (phase: number) => {
      const forward = Math.sin(phase);
      const lift = Math.max(0, Math.sin(phase + Math.PI / 2));
      const foot: [number, number] = [cx + forward * 7 - lift * 3, floor - 5 - lift * 4];
      pen.limb(3, Caio.skin, [cx, hip + 1], [cx + forward * 5, hip + 6 - lift], foot);
      pen.box(foot[0] - 1, foot[1], 5, 2, 0xffe27a);
    };
    const arm = (phase: number) => {
      const forward = Math.sin(phase);
      pen.limb(2, Caio.skin, [cx + 2, hip - 8], [cx + forward * 4, hip - 4], [cx + 4 + forward * 5, hip - 6 - forward]);
    };
    leg(swing + Math.PI);
    arm(swing);
    pen.limb(6, Caio.shirt, [cx + 2, hip - 7], [cx, hip - 1]);
    pen.box(cx - 3, hip, 7, 3, Caio.shorts);
    face(spot, cx + 4, hip - 13, Caio);
    leg(swing);
    arm(swing + Math.PI);
  },
  kitchen(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    pen.box(cx + 6, top + 13, 22, 1, 0x1c5a4a);
    [0xff6f61, 0xffe27a, 0xffffff, 0xff9d5c].forEach((color, i) => pen.box(cx + 8 + i * 5, top + 9, 3, 4, color));
    pen.box(left + 3, top + 10, 13, floor - top - 10, 0xe9f5ee);
    pen.box(left + 3, top + 20, 13, 1, 0x9cc9b2);
    pen.box(left + 13, top + 14, 1, 4, 0x9cc9b2);
    const counter = floor - 11;
    const shoulder = counter - 9;
    torso(spot, cx - 3, shoulder, counter, Leo);
    pen.box(cx - 5, shoulder + 3, 5, 8, 0xffffff);
    face(spot, cx - 3, shoulder - 4, Leo);
    const beat = frame % 22;
    const toss = Math.sin((beat / 22) * Math.PI);
    const pan = counter - 3 - (beat < 4 ? 1 : 0);
    pen.limb(2, Leo.skin, [cx + 1, shoulder + 2], [cx + 4, shoulder + 6], [cx + 9, pan]);
    pen.box(cx + 9, pan, 4, 1, INK);
    pen.box(cx + 12, pan - 1, 10, 3, INK);
    pen.box(cx + 15, pan - 2 - toss * 11, 5, 2, 0xffe27a);
    pen.box(cx - 14, counter, 46, 2, 0xfff3d6);
    pen.box(cx - 13, counter + 2, 44, 9, 0x2a7a60);
    for (let i = 0; i < 3; i++) pen.box(cx + 14 + i * 3, counter - 1, 2, (Math.floor(frame / 2) + i) % 2 ? 2 : 1, 0xff8a3c);
    pen.disc(cx - 9, counter - 2, 2, 0xff5a4f);
    pen.disc(cx - 12, counter - 2, 2, 0xb6e35a);
  },
  sleep(spot, frame) {
    const { pen, cx, floor, left, top } = spot;
    pen.box(left + 6, top + 8, 16, 14, 0x123a5a);
    pen.box(left + 13, top + 8, 1, 14, 0x7ed0dc);
    pen.box(left + 6, top + 14, 16, 1, 0x7ed0dc);
    pen.disc(left + 18, top + 11, 1.8, 0xfff3be);
    const bed = floor - 8;
    const breath = Math.sin(frame * 0.1) > 0 ? 1 : 0;
    pen.box(cx - 22, bed - 9, 2, 17, INK);
    pen.box(cx + 22, bed - 4, 2, 12, INK);
    pen.box(cx - 20, bed, 42, 5, 0xf4f1ff);
    pen.box(cx - 20, bed + 5, 42, 1, INK);
    pen.box(cx - 19, bed - 4, 10, 4, 0xffffff);
    pen.disc(cx - 12, bed - 5, 3.3, Bia.skin);
    pen.box(cx - 16, bed - 9, 6, 3, Bia.hair);
    pen.box(cx - 17, bed - 8, 3, 5, Bia.hair);
    pen.box(cx - 12, bed - 5, 2, 1, INK);
    pen.box(cx - 8, bed - 5 - breath, 28, 5 + breath, 0xff9d5c);
    pen.box(cx - 8, bed - 5 - breath, 28, 1, 0xffc98a);
    pen.box(cx - 8, bed, 30, 3, 0xe9793f);
    for (let i = 0; i < 2; i++) {
      const age = (frame * 0.35 + i * 11) % 22;
      const x = cx - 6 + age * 0.45;
      const y = bed - 10 - age * 0.8;
      const size = age > 11 ? 4 : 3;
      pen.box(x, y, size, 1, 0xffffff);
      pen.box(x, y + size - 1, size, 1, 0xffffff);
      for (let d = 1; d < size - 1; d++) pen.box(x + size - 1 - d, y + d, 1, 1, 0xffffff);
    }
  },
};

/** The wavy sidewalk, from [ground] down. */
export function promenade(pen: Pen, ground: number) {
  for (let y = ground; y < pen.h; y++) {
    for (let x = 0; x < pen.w; x++) {
      const wave = Math.sin((x * 2 * Math.PI) / 26) * 3.2;
      const dark = Math.floor((y - ground + wave + 40) / 5.5) % 2 === 0;
      pen.dot(x, y, y === ground ? 0xb9a6d6 : dark ? 0x3b2a63 : 0xf6eedc);
    }
  }
}

export function plant(pen: Pen, x: number, ground: number, frame: number) {
  const sway = Math.sin(frame * 0.06) * 1.5;
  for (const [dx, height] of [[-8, 18], [-4, 25], [0, 29], [5, 24], [9, 16]] as const) {
    const knee: [number, number] = [x + dx * 0.5, ground - 9 - height * 0.6];
    pen.limb(3, 0x1f8a5b, [x, ground - 9], knee, [x + dx + sway, ground - 9 - height]);
    pen.limb(1, 0x57c28c, [x, ground - 9], knee, [x + dx + sway, ground - 9 - height]);
  }
  pen.box(x - 6, ground - 10, 13, 10, 0xd6603a);
  pen.box(x - 7, ground - 11, 15, 3, 0xee7f50);
}

/** A caramelo, sitting by the door because of course there is one. */
export function dog(pen: Pen, x: number, ground: number, frame: number) {
  const fur = 0xe09a4a;
  const shade = 0xb9702f;
  const chest = 0xf9d9a6;
  pen.box(x - 12, ground, 27, 2, 0x2a1c4c);
  const wag = Math.sin(frame * 0.7) * 3.5;
  pen.limb(3, shade, [x + 8, ground - 4], [x + 13, ground - 7], [x + 14 + wag, ground - 13]);
  pen.disc(x + 4, ground - 6, 6.3, fur);
  pen.limb(8, fur, [x + 3, ground - 9], [x - 3, ground - 16]);
  pen.box(x - 6, ground - 13, 4, 7, chest);
  pen.limb(3, fur, [x - 5, ground - 9], [x - 5, ground - 1]);
  pen.limb(3, shade, [x, ground - 8], [x, ground - 1]);
  pen.box(x - 8, ground - 2, 5, 2, chest);
  pen.box(x + 2, ground - 2, 8, 2, fur);
  pen.disc(x - 4, ground - 21, 5.4, fur);
  pen.box(x - 13, ground - 22, 6, 5, chest);
  pen.box(x - 14, ground - 22, 2, 2, INK);
  pen.box(x - 1, ground - 25, 4, 8, shade);
  if (frame % 40 > 2) pen.box(x - 7, ground - 24, 2, 2, INK);
  else pen.box(x - 7, ground - 23, 2, 1, INK);
  if (Math.floor(frame / 6) % 3) pen.box(x - 11, ground - 17, 2, 3, 0xff6f8a);
  pen.box(x - 7, ground - 16, 8, 2, 0xd63f3a);
}

const skins = [0xf0b48a, 0xd9956a, 0x9a5b3c, 0x6b3d2c];
const hairs = [0x2a1420, 0x6b3420, 0x1a0e16, 0xc98b3c];
const shirts = [0xff6f61, 0xffe27a, 0x5fe0c0, 0xffffff, 0x9da6ff, 0xff9d5c];

/** Everybody enrolled, on the sidewalk in front of the gym. [count] of them, and never one less. */
export function crowd(pen: Pen, count: number, ground: number, frame: number, shirt: number) {
  const gap = 8;
  const across = Math.floor((pen.w - 6) / gap);
  const rows = Math.max(1, Math.ceil(count / across));
  const depth = Math.min(5, (pen.h - ground - 6) / rows);
  for (let i = 0; i < count; i++) {
    // The front row fills up first, from the middle out, but is drawn last.
    const n = count - 1 - i;
    const row = Math.floor(n / across);
    const place = n % across;
    const slot = Math.floor(across / 2) + (place % 2 ? 1 : -1) * Math.ceil(place / 2);
    const x = 3 + clampSlot(slot, across) * gap + (row % 2 ? 4 : 0) + Math.floor(hash(n, 3) * 2);
    const hop = Math.floor(frame / 3 + hash(n, 9) * 40) % 22 === 0 ? 1 : 0;
    const y = pen.h - 4 - row * depth - hop;
    const skin = skins[Math.floor(hash(n, 1) * 3.99)]!;
    pen.box(x - 1, y - 1 + hop, 7, 1, 0x2a1c4c);
    pen.box(x + 1, y - 5, 1, 5, skin);
    pen.box(x + 3, y - 5, 1, 5, skin);
    pen.box(x, y - 7, 5, 3, 0x24143d);
    pen.box(x, y - 13, 5, 6, hash(n, 5) > 0.62 ? shirt : shirts[Math.floor(hash(n, 7) * 5.99)]!);
    pen.box(x - 1, y - 12, 1, 5, skin);
    pen.box(x + 5, y - 12, 1, 5, skin);
    pen.box(x + 1, y - 17, 3, 4, skin);
    pen.box(x + (hash(n, 11) > 0.5 ? 0 : 1), y - 18, hash(n, 11) > 0.5 ? 5 : 3, 2, blend(hairs[Math.floor(hash(n, 2) * 3.99)]!, 0, 0));
  }
}
const clampSlot = (slot: number, across: number) => (slot < 0 ? across - 1 : slot >= across ? 0 : slot);

// Turns the body drawings of react-native-body-highlighter into the figure the app draws.
//
//   npm i --no-save react-native-body-highlighter@3.2.0 svgpath@2.6.0
//   node art/body.mjs
//
// Out comes app/src/main/assets/body.json: man and woman, front and back, every piece of muscle on its own.
// Figures are 1000 tall, with x = 0 down the middle, and paths only use M, L, C and Z.
import { readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { dirname, join } from "node:path";

const require = createRequire(join(process.cwd(), "x.js"));
const svgpath = require("svgpath");
const home = join(dirname(require.resolve("react-native-body-highlighter")), "..");
const drawing = (name) => Object.values(require(join(home, "dist/assets", name)))[0];

const PARTS = {
  chest: "Chest", obliques: "Obliques", abs: "Abs", biceps: "Biceps", triceps: "Triceps", neck: "Neck",
  trapezius: "Traps", deltoids: "Shoulders", adductors: "Adductors", quadriceps: "Quads", knees: "Knee",
  tibialis: "Shin", calves: "Calves", forearm: "Forearms", hands: "Hand", ankles: "Ankle", feet: "Foot",
  head: "Head", hair: "Hair", "upper-back": "Back", "lower-back": "LowerBack", gluteal: "Glutes", hamstring: "Hamstrings",
};

/** Absolute M, L, C and Z only, as [command, ...numbers]. */
function simple(d) {
  const out = [];
  let [x, y, sx, sy] = [0, 0, 0, 0];
  svgpath(d).abs().unarc().unshort().iterate((s) => {
    const [c, ...n] = s;
    if (c === "H") out.push(["L", n[0], y]);
    else if (c === "V") out.push(["L", x, n[0]]);
    else if (c === "Q") {
      const [a, b, u, v] = n;
      out.push(["C", x + (a - x) * 2 / 3, y + (b - y) * 2 / 3, u + (a - u) * 2 / 3, v + (b - v) * 2 / 3, u, v]);
    } else out.push([c, ...n]);
    if (c === "Z") [x, y] = [sx, sy];
    else [x, y] = c === "H" ? [n[0], y] : c === "V" ? [x, n[0]] : n.slice(-2);
    if (c === "M") [sx, sy] = [x, y];
  });
  return out;
}

const ends = (path) => path.filter((s) => s.length > 1).map((s) => s.slice(-2));
function box(paths) {
  const all = paths.flatMap(ends);
  const xs = all.map((p) => p[0]);
  const ys = all.map((p) => p[1]);
  return { left: Math.min(...xs), right: Math.max(...xs), top: Math.min(...ys), bottom: Math.max(...ys) };
}
const middle = (b) => (b.left + b.right) / 2;

function figure(file, wrapper, front) {
  const source = readFileSync(join(home, "dist/components", wrapper), "utf8");
  const outline = simple([...source.matchAll(/\bd="([^"]+)"/g)].map((m) => m[1])[front ? 0 : 1]);
  const raw = drawing(file).flatMap((part) =>
    Object.values(part.path).flat().map((d) => ({ part: PARTS[part.slug], path: simple(d) })));
  const whole = box(raw.map((p) => p.path));
  const torso = box(raw.filter((p) => p.part === (front ? "Abs" : "Glutes")).map((p) => p.path));
  const x0 = middle(torso);
  const scale = 1000 / (whole.bottom - whole.top);
  const move = (path) => path.map(([c, ...n]) => [c, ...n.map((v, i) => +(i % 2 ? (v - whole.top) * scale : (v - x0) * scale).toFixed(1))]);
  const pieces = raw.map(({ part, path }) => {
    const moved = move(path);
    const x = middle(box([moved]));
    // We face the front, so their right is on our left. The library names the sides as we see them.
    const side = ["Head", "Hair"].includes(part) || (part === "Neck" && Math.abs(x) < 5) ? null : (x < 0) === front ? "Right" : "Left";
    return { part, side, path: moved };
  });

  // Joints hurt as much as muscles, but nobody drew them: they are where two pieces meet.
  const joints = [];
  for (const side of ["Right", "Left"]) {
    const of = (...parts) => box(pieces.filter((p) => p.side === side && parts.includes(p.part)).map((p) => p.path));
    const upper = of("Biceps", "Triceps");
    const lower = of("Forearms");
    const hand = of("Hand");
    const near = (parts, y) => {
      const points = pieces.filter((p) => p.side === side && parts.includes(p.part)).flatMap((p) => ends(p.path)).filter((p) => Math.abs(p[1] - y) < 22);
      return points.reduce((sum, p) => sum + p[0], 0) / points.length;
    };
    const elbow = (upper.bottom + lower.top) / 2;
    const wrist = (lower.bottom + hand.top) / 2;
    joints.push({ part: "Elbow", side, x: near(["Biceps", "Triceps", "Forearms"], elbow), y: elbow });
    joints.push({ part: "Wrist", side, x: near(["Forearms", "Hand"], wrist), y: wrist });
    const legs = of(front ? "Quads" : "Hamstrings");
    const outer = Math.abs(legs.left) > Math.abs(legs.right) ? legs.left : legs.right;
    joints.push({ part: "Hip", side, x: outer * 0.86, y: legs.top + (front ? 14 : -26) });
  }
  const text = (path) => path.map(([c, ...n]) => c + n.join(" ")).join("");
  const body = box(pieces.filter((p) => p.part !== "Hair").map((p) => p.path));
  return {
    reach: Math.ceil(Math.max(-body.left, body.right)),
    outline: text(move(outline)),
    pieces: pieces.map((p) => ({ ...p, path: text(p.path) })),
    joints: joints.map((j) => ({ ...j, x: Math.round(j.x), y: Math.round(j.y) })),
  };
}

const bodies = {
  Male: { front: figure("bodyFront.js", "SvgMaleWrapper.js", true), back: figure("bodyBack.js", "SvgMaleWrapper.js", false) },
  Female: { front: figure("bodyFemaleFront.js", "SvgFemaleWrapper.js", true), back: figure("bodyFemaleBack.js", "SvgFemaleWrapper.js", false) },
};
const out = new URL("../app/src/main/assets/body.json", import.meta.url);
writeFileSync(out, JSON.stringify(bodies));
for (const [who, { front, back }] of Object.entries(bodies)) {
  console.log(who, "reach", front.reach, back.reach, "pieces", front.pieces.length, back.pieces.length, "joints", JSON.stringify(front.joints));
}

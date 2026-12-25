// Bakes the shadow each 3D model casts on the floor, so that it lies under its real feet as it turns.
//
//     npm i --no-save meshoptimizer && node art/shadows.mjs
//
// Each picture looks straight down on a square around the model, and shadows.json says where on the floor
// that square lies (see gym/ModelView.kt). Run it again whenever a model changes.
import { readFileSync, readdirSync, writeFileSync } from "node:fs";
import { crc32, deflateSync } from "node:zlib";
import { MeshoptDecoder } from "meshoptimizer";

const MODELS = new URL("../app/src/main/assets/equipment/", import.meta.url);
const SIZE = 256;
const REACH = 1.35;

// What casts each part of the shadow: up to what height, how far it spreads and how dark it gets. The feet
// make a tight dark spot, and everything above only dims the floor a little.
const LAYERS = [
  { below: 0.07, blur: 0.016, gain: 2.6, dark: 0.62 },
  { below: 0.55, blur: 0.05, gain: 2.4, dark: 0.34 },
  { below: Infinity, blur: 0.11, gain: 2.2, dark: 0.34 },
];

const TYPES = { 5120: Int8Array, 5121: Uint8Array, 5122: Int16Array, 5123: Uint16Array, 5125: Uint32Array, 5126: Float32Array };
const LIMITS = { 5120: 127, 5121: 255, 5122: 32767, 5123: 65535 };

function load(file) {
  const glb = readFileSync(new URL(file, MODELS));
  const jsonLength = glb.readUInt32LE(12);
  const json = JSON.parse(glb.subarray(20, 20 + jsonLength));
  const binary = glb.subarray(20 + jsonLength + 8);

  const views = json.bufferViews.map((view) => {
    const packed = view.extensions?.EXT_meshopt_compression;
    if (!packed) return binary.subarray(view.byteOffset ?? 0, (view.byteOffset ?? 0) + view.byteLength);
    const out = new Uint8Array(packed.count * packed.byteStride);
    const source = binary.subarray(packed.byteOffset ?? 0, (packed.byteOffset ?? 0) + packed.byteLength);
    MeshoptDecoder.decodeGltfBuffer(out, packed.count, packed.byteStride, source, packed.mode, packed.filter);
    return out;
  });

  function read(index, width) {
    const accessor = json.accessors[index];
    const Type = TYPES[accessor.componentType];
    const bytes = views[accessor.bufferView];
    const stride = json.bufferViews[accessor.bufferView].byteStride ?? width * Type.BYTES_PER_ELEMENT;
    const out = new Float64Array(accessor.count * width);
    for (let i = 0; i < accessor.count; i++) {
      const at = (accessor.byteOffset ?? 0) + i * stride;
      const item = new Type(bytes.slice(at, at + width * Type.BYTES_PER_ELEMENT).buffer);
      for (let k = 0; k < width; k++) out[i * width + k] = accessor.normalized ? item[k] / LIMITS[accessor.componentType] : item[k];
    }
    return out;
  }

  // A node may stamp its mesh many times over, each with its own place.
  function copies(node) {
    const attributes = node.extensions?.EXT_mesh_gpu_instancing?.attributes;
    if (!attributes) return [undefined];
    const [move, turn, grow] = [["TRANSLATION", 3], ["ROTATION", 4], ["SCALE", 3]].map(([name, width]) =>
      attributes[name] === undefined ? undefined : { values: read(attributes[name], width), width });
    const count = json.accessors[Object.values(attributes)[0]].count;
    const at = (list, i) => (list ? Array.from(list.values.slice(i * list.width, (i + 1) * list.width)) : undefined);
    return Array.from({ length: count }, (_, i) => local({ translation: at(move, i), rotation: at(turn, i), scale: at(grow, i) }));
  }

  const triangles = [];
  function visit(index, parent) {
    const node = json.nodes[index];
    const matrix = multiply(parent, local(node));
    if (node.mesh !== undefined) {
      for (const copy of copies(node)) for (const primitive of json.meshes[node.mesh].primitives) {
        const placed = copy ? multiply(matrix, copy) : matrix;
        if ((primitive.mode ?? 4) !== 4) continue;
        const positions = read(primitive.attributes.POSITION, 3);
        const order = primitive.indices === undefined ? positions.map((_, i) => i).slice(0, positions.length / 3) : read(primitive.indices, 1);
        const corner = (i) => apply(placed, positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]);
        for (let i = 0; i + 2 < order.length; i += 3) triangles.push([corner(order[i]), corner(order[i + 1]), corner(order[i + 2])]);
      }
    }
    for (const child of node.children ?? []) visit(child, matrix);
  }
  for (const root of json.scenes[json.scene ?? 0].nodes) visit(root, [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
  return triangles;
}

// Matrices are column by column, as glTF writes them.
function local(node) {
  if (node.matrix) return node.matrix;
  const [x, y, z, w] = node.rotation ?? [0, 0, 0, 1];
  const [sx, sy, sz] = node.scale ?? [1, 1, 1];
  const [tx, ty, tz] = node.translation ?? [0, 0, 0];
  return [
    (1 - 2 * (y * y + z * z)) * sx, 2 * (x * y + z * w) * sx, 2 * (x * z - y * w) * sx, 0,
    2 * (x * y - z * w) * sy, (1 - 2 * (x * x + z * z)) * sy, 2 * (y * z + x * w) * sy, 0,
    2 * (x * z + y * w) * sz, 2 * (y * z - x * w) * sz, (1 - 2 * (x * x + y * y)) * sz, 0,
    tx, ty, tz, 1,
  ];
}

function multiply(a, b) {
  const out = new Array(16).fill(0);
  for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) for (let k = 0; k < 4; k++) out[c * 4 + r] += a[k * 4 + r] * b[c * 4 + k];
  return out;
}

const apply = (m, x, y, z) => [0, 1, 2].map((r) => m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r]);

function bounds(triangles) {
  const low = [Infinity, Infinity, Infinity];
  const high = [-Infinity, -Infinity, -Infinity];
  for (const triangle of triangles) for (const point of triangle) for (let i = 0; i < 3; i++) {
    low[i] = Math.min(low[i], point[i]);
    high[i] = Math.max(high[i], point[i]);
  }
  return { low, high };
}

function blur(cells, sigma) {
  const reach = Math.ceil(sigma * 3);
  const weights = Array.from({ length: reach * 2 + 1 }, (_, i) => Math.exp(-((i - reach) ** 2) / (2 * sigma * sigma)));
  const total = weights.reduce((a, b) => a + b);
  const pass = (from, step, other) => {
    const out = new Float32Array(SIZE * SIZE);
    for (let line = 0; line < SIZE; line++) for (let i = 0; i < SIZE; i++) {
      let sum = 0;
      for (let k = -reach; k <= reach; k++) {
        const j = i + k;
        if (j >= 0 && j < SIZE) sum += from[line * other + j * step] * weights[k + reach];
      }
      out[line * other + i * step] = sum / total;
    }
    return out;
  };
  return pass(pass(cells, 1, SIZE), SIZE, 1);
}

function png(alpha) {
  const chunk = (name, data) => {
    const body = Buffer.concat([Buffer.from(name), data]);
    const out = Buffer.alloc(body.length + 8);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc32(body), body.length + 4);
    return out;
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(SIZE, 0);
  header.writeUInt32BE(SIZE, 4);
  header.set([8, 4, 0, 0, 0], 8); // Eight bits, gray with alpha.
  const rows = Buffer.alloc(SIZE * (SIZE * 2 + 1));
  for (let y = 0; y < SIZE; y++) for (let x = 0; x < SIZE; x++) rows[y * (SIZE * 2 + 1) + 2 + x * 2] = alpha[y * SIZE + x];
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", header), chunk("IDAT", deflateSync(rows, { level: 9 })), chunk("IEND", Buffer.alloc(0)),
  ]);
}

function bake(triangles) {
  const { low, high } = bounds(triangles);
  const middle = [(low[0] + high[0]) / 2, (low[2] + high[2]) / 2];
  const half = REACH * Math.max(high[0] - low[0], high[2] - low[2]) / 2;
  const cell = (2 * half) / SIZE;
  const square = [middle[0], low[1], middle[1], half].map((n) => Math.round(n * 10000) / 10000);
  const masks = LAYERS.map(() => new Float32Array(SIZE * SIZE));

  // Points spread over every triangle, close enough that no cell under it is missed.
  for (const [a, b, c] of triangles) {
    const side = (p, q) => Math.hypot(q[0] - p[0], q[1] - p[1], q[2] - p[2]);
    const steps = Math.max(1, Math.ceil(Math.max(side(a, b), side(b, c), side(c, a)) / (cell * 0.7)));
    for (let i = 0; i <= steps; i++) for (let j = 0; j <= steps - i; j++) {
      const u = i / steps;
      const v = j / steps;
      const [x, y, z] = [0, 1, 2].map((k) => a[k] + (b[k] - a[k]) * u + (c[k] - a[k]) * v);
      const column = Math.floor((x - middle[0] + half) / cell);
      const row = Math.floor((z - middle[1] + half) / cell);
      if (column < 0 || row < 0 || column >= SIZE || row >= SIZE) continue;
      LAYERS.forEach((layer, n) => {
        if (y - low[1] < layer.below) masks[n][row * SIZE + column] = 1;
      });
    }
  }

  const soft = LAYERS.map((layer, n) => blur(masks[n], layer.blur * SIZE / REACH));
  const alpha = Uint8Array.from({ length: SIZE * SIZE }, (_, i) => {
    let light = 1;
    LAYERS.forEach((layer, n) => (light *= 1 - layer.dark * Math.min(1, soft[n][i] * layer.gain)));
    // Gone before the edge of the picture.
    const x = i % SIZE;
    const y = Math.floor(i / SIZE);
    const edge = Math.min(1, Math.min(x, y, SIZE - 1 - x, SIZE - 1 - y) / (SIZE * 0.08));
    return Math.round((1 - light) * edge * 255);
  });
  return { alpha, square };
}

await MeshoptDecoder.ready;
// Where each picture lies, in the model's own meters: middle x, floor y, middle z and half its side.
const squares = {};
for (const file of readdirSync(MODELS).filter((name) => name.endsWith(".glb")).sort()) {
  const triangles = load(file);
  const { alpha, square } = bake(triangles);
  squares[file.replace(".glb", "")] = square;
  writeFileSync(new URL(file.replace(".glb", "_shadow.png"), MODELS), png(alpha));
  const { low, high } = bounds(triangles);
  const size = [0, 1, 2].map((i) => (high[i] - low[i]).toFixed(2)).join(" x ");
  console.log(`${file}: ${triangles.length} triangles, ${size} m`);
  if (process.env.DUMP) writeFileSync(`${process.env.DUMP}/${file.replace(".glb", ".bin")}`, Buffer.from(Float32Array.from(triangles.flat(2)).buffer));
}
writeFileSync(new URL("shadows.json", MODELS), JSON.stringify(squares, null, 2) + "\n");

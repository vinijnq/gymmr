/**
 * A QR code for a short address, going by ISO/IEC 18004: bytes, error correction level L and up to version 5, which is
 * all that fits in one block. It is made here so that nobody else learns who opens our pages.
 *
 * @returns the rows, where true is dark. The quiet zone around it is up to whoever draws it.
 */
export function qr(text: string): boolean[][] {
  const bytes = [...new TextEncoder().encode(text)];
  const version = CAPACITY.findIndex(([data]) => bytes.length + 2 <= data) + 1;
  if (!version) throw new Error("Too long for a QR code here");
  const [room, extra] = CAPACITY[version - 1]!;

  // The mode, the length and the bytes, then two bytes that take turns until it is full.
  const bits = [0b0100, 4, bytes.length, 8, ...bytes.flatMap((byte) => [byte, 8]), 0, 4];
  const stream: number[] = [];
  for (let i = 0; i < bits.length; i += 2) for (let at = bits[i + 1]! - 1; at >= 0; at--) stream.push((bits[i]! >> at) & 1);
  const data = Array.from({ length: stream.length / 8 }, (_, i) => stream.slice(i * 8, i * 8 + 8).reduce((byte, bit) => byte * 2 + bit, 0));
  for (let i = 0; data.length < room; i++) data.push(i % 2 ? 0x11 : 0xec);
  const words = [...data, ...correction(data, extra)];

  const size = 17 + version * 4;
  const dark: boolean[][] = Array.from({ length: size }, () => Array(size).fill(false));
  const taken: boolean[][] = Array.from({ length: size }, () => Array(size).fill(false));
  const put = (row: number, column: number, value: boolean) => {
    if (row < 0 || column < 0 || row >= size || column >= size) return;
    dark[row]![column] = value;
    taken[row]![column] = true;
  };
  for (let i = 0; i < size; i++) for (const [row, column] of [[6, i], [i, 6]] as const) put(row, column, i % 2 === 0);
  // The three corners, each with its light border.
  for (const [top, left] of [[0, 0], [0, size - 7], [size - 7, 0]] as const) {
    for (let y = -1; y < 8; y++) for (let x = -1; x < 8; x++) {
      const ring = Math.max(Math.abs(y - 3), Math.abs(x - 3));
      put(top + y, left + x, ring !== 2 && ring !== 4);
    }
  }
  if (version > 1) for (let y = -2; y < 3; y++) for (let x = -2; x < 3; x++) put(size - 7 + y, size - 7 + x, Math.max(Math.abs(y), Math.abs(x)) !== 1);
  // Level L with the mask below, protected by a code of its own. It is written twice.
  const format = 0b111011111000100;
  for (let i = 0; i < 15; i++) {
    const on = ((format >> i) & 1) === 1;
    put(i < 6 ? i : i < 8 ? i + 1 : size - 15 + i, 8, on);
    put(8, i < 8 ? size - 1 - i : i < 9 ? 7 : 14 - i, on);
  }
  put(size - 8, 8, true);

  // The rest goes up and down in columns two wide, from the right, with every other row turned around.
  let next = 0;
  for (let right = size - 1, up = true; right > 0; right -= 2, up = !up) {
    if (right === 6) right--;
    for (let i = 0; i < size; i++) for (const column of [right, right - 1]) {
      const row = up ? size - 1 - i : i;
      if (taken[row]![column]) continue;
      const bit = ((words[next >> 3] ?? 0) >> (7 - (next & 7))) & 1;
      next++;
      dark[row]![column] = (bit === 1) !== ((row + column) % 2 === 0);
    }
  }
  return dark;
}

/** How many bytes of data and of correction there are in each version, at level L. */
const CAPACITY = [[19, 7], [34, 10], [55, 15], [80, 20], [108, 26]] as const;

/** Multiplies in the field that the correction is worked out in. */
function times(a: number, b: number) {
  let product = 0;
  for (; b; b >>= 1, a = (a << 1) ^ (a & 0x80 ? 0x11d : 0)) if (b & 1) product ^= a;
  return product;
}

function correction(data: number[], count: number) {
  let generator = [1];
  for (let i = 0, root = 1; i < count; i++, root = times(root, 2)) generator = [...generator, 0].map((part, at) => part ^ (at ? times(generator[at - 1]!, root) : 0));
  const rest = [...data, ...Array<number>(count).fill(0)];
  data.forEach((_, i) => {
    const lead = rest[i]!;
    generator.forEach((part, at) => (rest[i + at]! ^= times(part, lead)));
  });
  return rest.slice(data.length);
}

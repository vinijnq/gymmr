/** The letters on the sign: seven rows each, five bits a row. */
const rows: Record<string, string> = {
  A: "0E11111F111111", B: "1E11111E11111E", C: "0E11101010110E", D: "1E11111111111E", E: "1F10101E10101F",
  F: "1F10101E101010", G: "0E11101711110E", H: "1111111F111111", I: "0E04040404040E", J: "0702020202120C",
  K: "11121418141211", L: "1010101010101F", M: "111B1515111111", N: "11191915131311", O: "0E11111111110E",
  P: "1E11111E101010", Q: "0E11111115120D", R: "1E11111E141211", S: "0F10100E01011E", T: "1F040404040404",
  U: "1111111111110E", V: "11111111110A04", W: "11111115151B11", X: "11110A040A1111", Y: "11110A04040404",
  Z: "1F01020408101F", "0": "0E11131519110E", "1": "040C040404040E", "2": "0E11010608101F", "3": "1F02040201110E",
  "4": "02060A121F0202", "5": "1F101E0101110E", "6": "0608101E11110E", "7": "1F010204080808", "8": "0E11110E11110E",
  "9": "0E11110F01020C", "&": "0C12140815120D", "-": "0000000E000000", ".": "00000000000404", "'": "04040000000000",
  "+": "0004041F040400", "!": "04040404040004", "/": "01010204081010",
};
/** Drawn above a letter, or below it for the cedilla. */
const accents: Record<string, string> = {
  "\u0301": "0204", "\u0300": "0804", "\u0302": "040A", "\u0303": "0D16", "\u0308": "0A00", "\u0327": "040C",
};
const TOP = 3;
export const LETTER_HEIGHT = (TOP + 7 + 2) * 2;

const bits = (hex: string) => hex.match(/../g)!.map((row) => parseInt(row, 16));

function letter(mark: string): [x: number, y: number][] {
  const [base, ...signs] = mark.toUpperCase().normalize("NFD");
  const glyph = rows[base!];
  if (!glyph) return [];
  const dots: [number, number][] = [];
  const add = (hex: string, top: number) =>
    bits(hex).forEach((row, y) => {
      for (let x = 0; x < 5; x++) if (row & (16 >> x)) dots.push([x, top + y]);
    });
  add(glyph, TOP);
  for (const sign of signs) if (accents[sign]) add(accents[sign], sign === "\u0327" ? TOP + 7 : 0);
  return dots;
}

/** One line of the sign as an SVG path. Every pixel is two units, and half a pixel wider than that to make it bold. */
export function write(text: string) {
  let left = 0;
  let path = "";
  for (const mark of text) {
    const dots = letter(mark);
    if (!dots.length) {
      left += 6;
      continue;
    }
    const first = Math.min(...dots.map(([x]) => x));
    const last = Math.max(...dots.map(([x]) => x));
    for (const [x, y] of dots) path += `M${left + (x - first) * 2} ${y * 2}h3v2h-3z`;
    left += (last - first) * 2 + 5;
  }
  return { path, width: Math.max(1, left - 2) };
}

/** Breaks a name in two lines as even as they come. */
export function twoLines(name: string) {
  const words = name.split(" ");
  let best = [name];
  let longest = Infinity;
  for (let i = 1; i < words.length; i++) {
    const lines = [words.slice(0, i).join(" "), words.slice(i).join(" ")];
    const width = Math.max(...lines.map((line) => write(line).width));
    if (width < longest) [best, longest] = [lines, width];
  }
  return best;
}

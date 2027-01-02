/** The files that go in and out: what they are, by name or by their first bytes, and how long they last. */
const TYPES: Record<string, string> = {
  mp3: "audio/mpeg", wav: "audio/wav", ogg: "audio/ogg", flac: "audio/flac", m4a: "audio/mp4", aac: "audio/aac",
  png: "image/png", jpg: "image/jpeg", jpeg: "image/jpeg", webp: "image/webp", gif: "image/gif", svg: "image/svg+xml",
  mp4: "video/mp4", webm: "video/webm", mov: "video/quicktime",
  pdf: "application/pdf", json: "application/json", txt: "text/plain; charset=utf-8",
};

export const EXTENSIONS = Object.keys(TYPES);
/** Anything not in the list is only ever downloaded, so that nothing made elsewhere runs as a page of ours. */
export const typeOf = (ext: string) => TYPES[ext] ?? "application/octet-stream";
export const extensionOf = (name: string) => /\.([a-z0-9]{2,4})$/i.exec(name.split(/[?#]/)[0]!)?.[1]?.toLowerCase() ?? "";
/** The ending for a type as another server writes it, like `image/png; charset=binary`. */
export function extensionFor(type: string): string {
  const plain = type.split(";")[0]!.trim().toLowerCase();
  return Object.entries(TYPES).find(([, known]) => known.split(";")[0] === plain)?.[0] ?? "bin";
}

/** What a sound is, by how it starts. Raw samples have no start, so they are what is left. */
export function soundOf(bytes: Uint8Array): "mp3" | "wav" | "ogg" | "flac" | "pcm" {
  const start = Buffer.from(bytes.buffer, bytes.byteOffset, Math.min(12, bytes.length)).toString("latin1");
  if (start.startsWith("RIFF") && start.endsWith("WAVE")) return "wav";
  if (start.startsWith("OggS")) return "ogg";
  if (start.startsWith("fLaC")) return "flac";
  if (start.startsWith("ID3")) return "mp3";
  // Loud samples can look like the start of a frame, so there have to be two in a row.
  const first = frame(bytes, 0);
  return first && frame(bytes, first.length) ? "mp3" : "pcm";
}

/** Puts a header on raw samples, 16 bits and one channel, so that anything plays them. */
export function wavOf(pcm: Uint8Array, rate: number): Buffer {
  const header = Buffer.alloc(44);
  header.write("RIFF", 0, "latin1");
  header.writeUInt32LE(36 + pcm.length, 4);
  header.write("WAVEfmt ", 8, "latin1");
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20);
  header.writeUInt16LE(1, 22);
  header.writeUInt32LE(rate, 24);
  header.writeUInt32LE(rate * 2, 28);
  header.writeUInt16LE(2, 32);
  header.writeUInt16LE(16, 34);
  header.write("data", 36, "latin1");
  header.writeUInt32LE(pcm.length, 40);
  return Buffer.concat([header, pcm]);
}

const BITRATES = {
  1: [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320],
  2: [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160],
};
const RATES = [44_100, 48_000, 32_000];

/** The MP3 frame that starts at [at], or null if none does. */
function frame(bytes: Uint8Array, at: number) {
  const [a, b, c, d] = [bytes[at], bytes[at + 1], bytes[at + 2], bytes[at + 3]];
  if (a !== 0xff || b === undefined || c === undefined || d === undefined || (b & 0xe0) !== 0xe0) return null;
  const version = (b >> 3) & 3;
  // Layer III is the 3 in MP3. A version of 1 is not one.
  if (((b >> 1) & 3) !== 1 || version === 1) return null;
  const old = version !== 3;
  const bitrate = BITRATES[old ? 2 : 1][c >> 4];
  const rate = RATES[(c >> 2) & 3];
  if (!bitrate || !rate) return null;
  const hertz = rate / (version === 3 ? 1 : version === 2 ? 2 : 4);
  const samples = old ? 576 : 1152;
  const mono = d >> 6 === 3;
  // Where an encoder writes about the whole file, in a first frame with no sound in it.
  const info = at + 4 + (old ? (mono ? 9 : 17) : mono ? 17 : 32);
  return { length: Math.floor((samples / 8) * bitrate * 1000 / hertz) + ((c >> 1) & 1), samples, hertz, info };
}

/** How many seconds an MP3 lasts once decoded, or null if it is not one. It counts every frame, so it does not guess. */
export function mp3Seconds(mp3: Uint8Array): number | null {
  const bytes = Buffer.from(mp3.buffer, mp3.byteOffset, mp3.length);
  let at = 0;
  if (bytes.toString("latin1", 0, 3) === "ID3" && bytes.length > 10) {
    // The size of the tag has 7 bits in each byte.
    at = 10 + (((bytes[6]! & 127) << 21) | ((bytes[7]! & 127) << 14) | ((bytes[8]! & 127) << 7) | (bytes[9]! & 127));
  }
  let [seconds, frames] = [0, 0];
  while (at < bytes.length - 4) {
    const one = frame(bytes, at);
    if (!one) {
      at++;
      continue;
    }
    const mark = bytes.toString("latin1", one.info, one.info + 4);
    if (!frames && (mark === "Xing" || mark === "Info")) {
      const flags = bytes.readUInt32BE(one.info + 4);
      const lame = one.info + 8 + (flags & 1 ? 4 : 0) + (flags & 2 ? 4 : 0) + (flags & 4 ? 100 : 0) + (flags & 8 ? 4 : 0);
      // The silence the encoder put on both ends, which players take off.
      if (/^(LAME|Lavc|Lavf)/.test(bytes.toString("latin1", lame, lame + 4)) && lame + 24 <= bytes.length) {
        const both = bytes.readUIntBE(lame + 21, 3);
        seconds -= ((both >> 12) + (both & 0xfff)) / one.hertz;
      }
    } else {
      seconds += one.samples / one.hertz;
      frames++;
    }
    at += one.length;
  }
  return frames ? Math.max(0, seconds) : null;
}

/** How many seconds a WAV lasts, or null if it is not one of plain samples. */
export function wavSeconds(wav: Uint8Array): number | null {
  const bytes = Buffer.from(wav.buffer, wav.byteOffset, wav.length);
  let perSecond = 0;
  for (let at = 12; at + 8 <= bytes.length; ) {
    const [name, size] = [bytes.toString("latin1", at, at + 4), bytes.readUInt32LE(at + 4)];
    if (name === "fmt " && at + 20 <= bytes.length) perSecond = bytes.readUInt32LE(at + 16);
    // Whoever writes while it is being made does not know the size yet, and leaves it too big.
    if (name === "data") return perSecond ? Math.min(size, bytes.length - at - 8) / perSecond : null;
    at += 8 + size + (size & 1);
  }
  return null;
}

/** How long a sound is, when it can be told. */
export const secondsOf = (bytes: Uint8Array, ext: string) => (ext === "mp3" ? mp3Seconds(bytes) : ext === "wav" ? wavSeconds(bytes) : null);

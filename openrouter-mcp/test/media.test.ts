import { expect, test } from "bun:test";
import { extensionFor, extensionOf, mp3Seconds, secondsOf, soundOf, typeOf, wavOf } from "../src/media";
import { isPublic } from "../src/openrouter";
import { sound } from "./world";

const bytes = async (name: string) => new Uint8Array(await sound(name).arrayBuffer());

// Each one was decoded with ffmpeg, and the samples counted.
test("an MP3 lasts what it lasts once it is decoded", async () => {
  expect(mp3Seconds(await bytes("lame"))!).toBeCloseTo(103_415 / 44_100, 3);
  expect(mp3Seconds(await bytes("vbr-24k"))!).toBeCloseTo(36_000 / 24_000, 3);
  expect(mp3Seconds(await bytes("plain"))!).toBeCloseTo(46_080 / 44_100, 3);
  expect(mp3Seconds(new TextEncoder().encode("this is not a sound"))).toBeNull();
});

test("raw samples become a WAV of the right length", () => {
  const wav = wavOf(new Uint8Array(48_000), 24_000);
  expect([soundOf(wav), secondsOf(wav, "wav")]).toEqual(["wav", 1]);
});

test("a sound is told by how it starts", async () => {
  for (const name of ["lame", "vbr-24k", "plain"]) expect(soundOf(await bytes(name))).toBe("mp3");
  // Samples that look like one frame are still samples.
  expect(soundOf(new Uint8Array([0xff, 0xfb, 0x90, 0x00, ...Array(2000).fill(1)]))).toBe("pcm");
  expect(soundOf(new Uint8Array())).toBe("pcm");
});

test("only known types are opened, and the rest is downloaded", () => {
  expect([extensionFor("image/png"), extensionFor("text/html"), extensionFor("audio/mpeg; x=1")]).toEqual(["png", "bin", "mp3"]);
  expect(typeOf("html")).toBe("application/octet-stream");
  expect([extensionOf("https://a.com/x.MP3?y=1.png"), extensionOf("nothing")]).toEqual(["mp3", ""]);
});

test("the server itself and what is around it are not on the internet", () => {
  for (const inside of ["127.0.0.1", "10.0.0.1", "172.17.0.2", "192.168.1.1", "169.254.169.254", "100.64.0.1", "0.0.0.0", "::1", "fd00::1", "fe80::1", "::ffff:10.0.0.1"]) expect([inside, isPublic(inside)]).toEqual([inside, false]);
  for (const outside of ["8.8.8.8", "172.32.0.1", "2606:4700::1111", "::ffff:8.8.8.8"]) expect([outside, isPublic(outside)]).toEqual([outside, true]);
});

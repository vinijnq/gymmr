import { expect, test } from "bun:test";
import { qr } from "./panel/qr";

test("the code for the page of the app is the one that a reader understood", () => {
  // Read back by jsQR on December 27, 2026, along with one of each version.
  const rows = qr("https://gymmr.vendua.com.br/app").map((row) => row.map(Number).join(""));
  expect(rows).toHaveLength(25);
  expect(Bun.hash(rows.join("\n")).toString(36)).toBe("pmjkg3fxqjd1");
  expect(() => qr("x".repeat(107))).toThrow();
});

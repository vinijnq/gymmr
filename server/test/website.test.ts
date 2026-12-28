import { expect, test } from "bun:test";
import { Database } from "bun:sqlite";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Store } from "../src/store";
import { SHOWN, website } from "../src/website";
import { exercises } from "../web/phone/plan";
import { rate } from "../web/rate";

test("monthly unit cost falls to R$ 5 at 150 students, then stays there", () => {
  expect(rate(1)).toBe(1000);
  expect(rate(50)).toBe(725);
  expect(rate(75)).toBe(627);
  expect(rate(100)).toBe(556);
  expect(rate(149)).toBe(501);
  expect(rate(150)).toBe(500);
  expect(rate(500)).toBe(500);
  for (let n = 2; n <= 150; n++) {
    expect(rate(n)).toBeLessThanOrEqual(rate(n - 1));
    expect(n * rate(n)).toBeGreaterThan((n - 1) * rate(n - 1));
    expect(Number.isInteger(rate(n))).toBe(true);
  }
});

test("public contact requests are validated and kept once per email and audience", async () => {
  const directory = mkdtempSync(join(tmpdir(), "site-"));
  const path = join(directory, "test.db");
  try {
    const app = website(new Store(path));
    const send = (value: unknown) =>
      app.request("/contato", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(value),
      });
    const gym = { audience: "academia", name: " Maria ", email: "M@example.org", gym: "Atlas" };
    expect((await send({ ...gym, gym: undefined })).status).toBe(400);
    expect((await send({ ...gym, email: "bad" })).status).toBe(400);
    expect((await send({ ...gym, name: "a".repeat(4096) })).status).toBe(413);
    expect((await send(gym)).status).toBe(200);
    expect((await send({ ...gym, email: "m@example.org" })).status).toBe(200);
    expect((await send({ ...gym, audience: "aluno", gym: undefined })).status).toBe(200);
    expect((await app.request("/contato")).status).toBe(404);
    for (const old of ["/guia", "/guia/"]) {
      const moved = await app.request(old);
      expect([moved.status, moved.headers.get("Location")]).toEqual([308, "/sala"]);
    }
    for (const old of ["/alunos", "/alunos/"]) {
      const moved = await app.request(old);
      expect([moved.status, moved.headers.get("Location")]).toEqual([308, "/"]);
    }
    const shared = await app.request("/?academia=CT%20Le%C3%A3o&cor=1f56b3");
    expect([shared.status, shared.headers.get("Location")]).toEqual([302, "/academias?academia=CT%20Le%C3%A3o&cor=1f56b3"]);
    expect((await app.request("/assets/%2E%2E%2Fdata%2Fgymmr.db")).status).toBe(404);
    const db = new Database(path, { readonly: true });
    expect(db.query("SELECT name, email, audience, gym FROM contact ORDER BY audience").all()).toEqual([
      { name: "Maria", email: "m@example.org", audience: "academia", gym: "Atlas" },
      { name: "Maria", email: "m@example.org", audience: "aluno", gym: null },
    ]);
    db.close();
  } finally {
    rmSync(directory, { recursive: true });
  }
});

test("anybody gets the drawings that the phones of the site show, and no other", async () => {
  expect([...SHOWN].sort()).toEqual(Object.keys(exercises).sort());
  const folder = mkdtempSync(join(tmpdir(), "drawings-"));
  try {
    for (const name of ["squat.png", "deadlift.png", "sprites.json"]) writeFileSync(join(folder, name), name);
    const app = website(new Store(":memory:"), folder);
    const drawing = await app.request("/desenhos/squat.png");
    expect([drawing.status, drawing.headers.get("Content-Type"), await drawing.text()]).toEqual([200, "image/png", "squat.png"]);
    // One that is not on the site, one that was not made, the list, and the way out of the folder.
    for (const path of ["/deadlift.png", "/leg-press.png", "/sprites.json", "/", "", "/..%2Fsquat.png"]) expect((await app.request("/desenhos" + path)).status).toBe(404);
  } finally {
    rmSync(folder, { recursive: true });
  }
});

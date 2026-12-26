import { expect, test } from "bun:test";
import { fit } from "../src/fit";

const fact = (field: string, value: object) => ({
  type: "object", additionalProperties: false, required: ["field", "value"], properties: { field: { type: "string", enum: [field] }, value },
});
const facts = { type: "array", items: { anyOf: [fact("age", { type: "integer", minimum: 14, maximum: 100 }), fact("loves", { type: "array", items: { type: "string" } }), fact("why", { type: "string" })] } };

test("what already fits stays as it is", () => {
  const value = [{ field: "age", value: 28 }, { field: "loves", value: [] }];
  expect(fit(facts, value)).toEqual({ value, wrong: [] });
  for (const value of [null, 3]) expect(fit({ type: ["integer", "null"] }, value)).toEqual({ value, wrong: [] });
});

test("the same thing in another shape is put right", () => {
  expect(fit(facts, [{ field: "age", value: "28" }, { field: "loves", value: "Supino", sure: true }]).value).toEqual([{ field: "age", value: 28 }, { field: "loves", value: ["Supino"] }]);
  expect(fit({ type: "number" }, "22,5").value).toBe(22.5);
  expect(fit({ type: "boolean" }, "True").value).toBe(true);
  expect(fit({ type: "array", items: { type: "integer" } }, "[1, 2]").value).toEqual([1, 2]);
  expect(fit({ type: "array", items: { type: "integer" } }, "[1, 2]}").value).toEqual([1, 2]);
  const one = { type: "object", properties: { texto: { type: "string" } }, required: ["texto"], additionalProperties: false };
  expect(fit(one, { text: "Oi" })).toEqual({ value: { texto: "Oi" }, wrong: [] });
  expect(fit(one, { text: 3, more: "a" }).wrong).toEqual(["texto: faltou"]);
});

test("what is left is told by where it is, and nothing is made up for what is missing", () => {
  // Judged as an age, and not as the reason it would also fit.
  expect(fit(facts, [{ field: "age", value: "vinte" }]).wrong).toEqual(["[0].value: tem que ser integer"]);
  expect(fit(facts, [{ field: "loves" }]).wrong).toEqual(["[0].value: faltou"]);
  expect(fit({ type: "integer" }, 2.5).wrong).toHaveLength(1);
  expect(fit({ type: "string", enum: ["a", "b"] }, "c").wrong).toEqual(["os argumentos: tem que ser uma destas: a, b"]);
});

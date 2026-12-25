type Schema = {
  type?: string | string[]; enum?: unknown[]; anyOf?: Schema[]; properties?: Record<string, Schema>; required?: string[]; additionalProperties?: boolean;
  items?: Schema; minimum?: number; maximum?: number;
};
type Fit = { value: unknown; wrong: string[] };

const MOST_OPTIONS = 12;
const isObject = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null && !Array.isArray(value);
const kind = (value: unknown) => (value === null ? "null" : Array.isArray(value) ? "array" : typeof value);
const is = (value: unknown, type: string) => (type === "integer" ? Number.isInteger(value) : kind(value) === type);

/** What was meant by [value], when it only came in another shape: "24" for 24, or one thing instead of a list. */
function mend(value: unknown, type: string): unknown {
  if (typeof value === "string") {
    if ((type === "number" || type === "integer") && /^-?\d+([.,]\d+)?$/.test(value.trim())) return Number(value.trim().replace(",", "."));
    if (type === "boolean" && /^(true|false)$/i.test(value.trim())) return value.trim().toLowerCase() === "true";
    if ((type === "object" && value.trim().startsWith("{")) || (type === "array" && value.trim().startsWith("["))) {
      try {
        return JSON.parse(value);
      } catch {
        return value;
      }
    }
  }
  if (type === "string" && typeof value === "number") return String(value);
  if (type === "array" && value !== null && value !== undefined && !Array.isArray(value)) return [value];
  return value;
}

/** The option that says it is about the same thing, like the one for the same `field`. */
const sameKind = (options: Schema[], value: unknown) => isObject(value)
  ? options.find((option) => {
    const names = Object.entries(option.properties ?? {}).filter(([, one]) => one.enum?.length === 1);
    return names.length > 0 && names.every(([key, one]) => one.enum![0] === value[key]);
  })
  : undefined;

/**
 * Reads what the model gave a tool the way the tool asked for it. Not every provider holds the model to the
 * schema, `strict` or not. What is easy to put right is, and the rest is said in words for the model to fix.
 *
 * It knows the words of JSON Schema that our own tools use, and lets any other through.
 */
export function fit(schema: Schema, value: unknown, at = ""): Fit {
  const bad = (what: string): Fit => ({ value, wrong: [`${at || "os argumentos"}: ${what}`] });
  if (schema.anyOf) {
    const chosen = sameKind(schema.anyOf, value);
    if (chosen) return fit(chosen, value, at);
    const tries = schema.anyOf.map((option) => fit(option, value, at));
    return tries.find((one) => !one.wrong.length) ?? tries.reduce((best, one) => (one.wrong.length < best.wrong.length ? one : best));
  }
  const types = schema.type === undefined ? [] : [schema.type].flat();
  if (types.length && !types.some((type) => is(value, type))) {
    const mended = types.map((type) => ({ type, value: mend(value, type) })).find((one) => is(one.value, one.type));
    if (!mended) return value === undefined ? bad("faltou") : bad(`tem que ser ${types.join(" ou ")}`);
    value = mended.value;
  }
  if (schema.enum && !schema.enum.includes(value)) {
    return bad(`tem que ser ${schema.enum.length === 1 ? "" : "uma destas: "}${schema.enum.slice(0, MOST_OPTIONS).join(", ")}${schema.enum.length > MOST_OPTIONS ? " ou outra da lista" : ""}`);
  }
  if (typeof value === "number") {
    if (schema.minimum !== undefined && value < schema.minimum) return bad(`o mínimo é ${schema.minimum}`);
    if (schema.maximum !== undefined && value > schema.maximum) return bad(`o máximo é ${schema.maximum}`);
  }
  if (Array.isArray(value) && schema.items) {
    const all = value.map((one, index) => fit(schema.items!, one, `${at}[${index}]`));
    return { value: all.map((one) => one.value), wrong: all.flatMap((one) => one.wrong) };
  }
  if (isObject(value) && schema.properties) {
    const result: Record<string, unknown> = schema.additionalProperties === false ? {} : { ...value };
    const wrong: string[] = [];
    for (const [key, one] of Object.entries(schema.properties)) {
      if (value[key] === undefined && !schema.required?.includes(key)) continue;
      const read = fit(one, value[key], at ? `${at}.${key}` : key);
      if (read.value !== undefined) result[key] = read.value;
      wrong.push(...read.wrong);
    }
    return { value: result, wrong };
  }
  return { value, wrong: [] };
}

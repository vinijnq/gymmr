import type { Database } from "bun:sqlite";
import { randomBytes } from "node:crypto";
import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { z } from "zod";
import { Quota } from "./quota";

/** How a gym made the app of the demonstration look, in the words of its links. See `web/look.ts`, which checks each one again. */
const Look = z.object({
  academia: z.string().max(32).optional(),
  cor: z.string().regex(/^[0-9a-f]{6}$/),
  visual: z.literal("claro").optional(),
  fundo: z.enum(["cor", "foto", "ilustracao"]).optional(),
  treinador: z.string().max(18).optional(),
  frase: z.string().max(48).optional(),
  aparelhos: z.string().regex(/^[0-9a-f]{1,6}$/).optional(),
  logo: z.string().regex(/^[0-9a-f.]{0,28}$/).optional(),
});
export type Look = z.infer<typeof Look>;
type Pictures = { logo: Uint8Array | null; photo: Uint8Array | null };

/** With nobody opening the link for this long, it is erased. The page says so, from `web/look.ts`. */
export const KEPT_DAYS = 90;
/** The volume also has the training of everybody, so the demonstration can never fill it. */
const MOST = 600;
const LARGEST = { logo: 90_000, photo: 260_000 };
const SIDES = { logo: 480, photo: 1080 };
const MOST_PIXELS = 24_000_000;
const EACH_PER_DAY = 20;
const ALL_PER_DAY = 300;

/** The links with pictures. They belong to no account, and there is no way to list them. */
export class Previews {
  constructor(private readonly db: Database, private readonly today = () => new Date().toISOString().slice(0, 10)) {
    db.run("CREATE TABLE IF NOT EXISTS preview (id TEXT PRIMARY KEY, look TEXT NOT NULL, logo BLOB, photo BLOB, opened TEXT NOT NULL)");
  }

  /** Lets go of what nobody opens anymore, and takes one more if there is room. */
  save(look: Look, { logo, photo }: Pictures): string | null {
    const old = new Date(Date.parse(this.today()) - KEPT_DAYS * 86_400_000).toISOString().slice(0, 10);
    this.db.query("DELETE FROM preview WHERE opened < ?").run(old);
    if (this.db.query<{ n: number }, []>("SELECT count(*) AS n FROM preview").get()!.n >= MOST) return null;
    const id = randomBytes(9).toString("base64url");
    this.db.query("INSERT INTO preview (id, look, logo, photo, opened) VALUES (?, ?, ?, ?, ?)").run(id, JSON.stringify(look), logo, photo, this.today());
    return id;
  }

  /** Opening it is what keeps it. */
  open(id: string): { look: Look; logo: boolean; photo: boolean } | null {
    const row = this.db.query<{ look: string; logo: number; photo: number }, [string, string]>(
      "UPDATE preview SET opened = ? WHERE id = ? RETURNING look, logo IS NOT NULL AS logo, photo IS NOT NULL AS photo",
    ).get(this.today(), id);
    return row && { look: JSON.parse(row.look), logo: !!row.logo, photo: !!row.photo };
  }

  picture(id: string, which: keyof Pictures): Uint8Array | null {
    return this.db.query<{ bytes: Uint8Array | null }, [string]>(`SELECT ${which === "logo" ? "logo" : "photo"} AS bytes FROM preview WHERE id = ?`).get(id)?.bytes ?? null;
  }
}

/**
 * The picture made again from its pixels, so that nothing else that came in the file is kept, like where a photo was
 * taken. Nothing if it is not one.
 *
 * @param side the longest it may be.
 */
export async function redrawn(bytes: Uint8Array, side: number, largest: number): Promise<Uint8Array | null> {
  try {
    const { width, height, format } = await new Bun.Image(bytes).metadata();
    if (!["png", "jpeg", "webp"].includes(format) || width * height > MOST_PIXELS || width < 1 || height < 1) return null;
    const scale = Math.min(1, side / Math.max(width, height));
    const [w, h] = [Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale))];
    for (const quality of [84, 70, 50, 30]) {
      const made = await new Bun.Image(bytes).resize(w, h).webp({ quality }).bytes();
      if (made.length <= largest) return made;
    }
  } catch {
    /* Not a picture, or a broken one. */
  }
  return null;
}

const ID = /^[A-Za-z0-9_-]{12}$/;
export function previews(kept: Previews) {
  const site = new Hono();
  const each = new Quota(EACH_PER_DAY);
  const all = new Quota(ALL_PER_DAY);
  site.post("/previa", bodyLimit({ maxSize: 2_500_000, onError: (c) => c.body(null, 413) }), async (c) => {
    // Only our own page makes them.
    if (!["same-origin", undefined].includes(c.req.header("sec-fetch-site"))) return c.body(null, 403);
    if (!/^multipart\/form-data\b/i.test(c.req.header("content-type") ?? "")) return c.body(null, 415);
    const form = await c.req.formData().catch(() => null);
    const text = form?.get("look");
    let look: Look;
    try {
      look = Look.parse(JSON.parse(typeof text === "string" ? text : ""));
    } catch {
      return c.json({ error: "bad_request" }, 400);
    }
    const files = [form!.get("logo"), form!.get("photo")] as const;
    if (!files.some((file) => file instanceof File)) return c.json({ error: "bad_request" }, 400);
    // The last address is the one our own proxy saw. It is only counted, in memory, until the end of the day.
    const from = c.req.header("x-forwarded-for")?.split(",").at(-1)?.trim() || "unknown";
    if (!each.take(from, 1) || !all.take("site", 1)) return c.json({ error: "quota" }, 429);
    const again = async (file: unknown, which: keyof Pictures) =>
      file instanceof File ? redrawn(new Uint8Array(await file.arrayBuffer()), SIDES[which], LARGEST[which]) : null;
    const [logo, photo] = [await again(files[0], "logo"), await again(files[1], "photo")];
    if ((files[0] instanceof File && !logo) || (files[1] instanceof File && !photo)) return c.json({ error: "bad_picture" }, 400);
    const id = kept.save(look, { logo, photo });
    return id ? c.json({ id }) : c.json({ error: "quota" }, 429);
  });
  site.get("/previa/:id/:which{logo|photo}", (c) => {
    const { id, which } = c.req.param() as { id: string; which: keyof Pictures };
    const bytes = ID.test(id) ? kept.picture(id, which) : null;
    if (!bytes) return c.notFound();
    return new Response(bytes as Uint8Array<ArrayBuffer>, {
      headers: {
        "Content-Type": "image/webp", "Cache-Control": "private, max-age=86400", "X-Content-Type-Options": "nosniff", "X-Robots-Tag": "noindex",
        "Content-Security-Policy": "default-src 'none'; sandbox", "Cross-Origin-Resource-Policy": "same-origin",
      },
    });
  });
  return site;
}

const escaped = (text: string) => text.replace(/[&<>"']/g, (one) => `&#${one.charCodeAt(0)};`);
/** The page for gyms with the look of a link in it, so that it opens with that already there. */
export function withPreview(html: string, kept: Previews, id: string) {
  const found = ID.test(id) ? kept.open(id) : null;
  if (!found) return html;
  const { look, logo, photo } = found;
  const left = { look, ...(logo && { logo: `/previa/${id}/logo` }), ...(photo && { photo: `/previa/${id}/photo` }) };
  // In a script, only `<` could end it before its time.
  const json = JSON.stringify(left).replace(/</g, "\\u003c");
  const name = look.academia?.trim();
  const title = name && escaped(`Prévia do app: ${name}`);
  // What comes in place is given by a function, because a name may have a `$`.
  if (title) html = html.replace(/<title>[^<]*<\/title>/, () => `<title>${title}</title>`).replace(/(<meta property="og:title" content=")[^"]*/, (_, start: string) => start + title);
  return html.replace("</head>", () => `<meta name="robots" content="noindex">\n<script type="application/json" id="previa">${json}</script>\n</head>`);
}

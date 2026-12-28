import { documents, version } from "./legal";
import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { compress } from "hono/compress";
import { join } from "node:path";
import { z } from "zod";
import { previews, withPreview } from "./preview";
import { Quota } from "./quota";
import type { Store } from "./store";

/** What a person or a gym is called. */
export const Name = z
  .string()
  .trim()
  .min(2)
  .max(100)
  .regex(/^[^\p{Cc}]+$/u);
const contact = z
  .object({
    audience: z.enum(["academia", "aluno"]),
    name: Name,
    email: z.string().trim().toLowerCase().max(254).pipe(z.email()),
    gym: Name.optional(),
  })
  .refine((value) => value.audience === "aluno" || value.gym);

/** Nothing on these pages comes from anywhere else, and Google is a page of its own that people go to and come back from. */
const PRIVATE = "default-src 'none'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
/**
 * The drawings on the phones of the site, which are the ones of `web/phone/plan.ts`. RepDB lets us show its drawings
 * on a website and not hand them out, so there is no list to ask for and all the others stay behind the sign-in.
 */
export const SHOWN = new Set([
  "squat", "db-goblet-squat", "leg-press", "leg-curl", "dumbbell-calf-raise", "bench-press", "db-bench-press", "incline-db-press",
  "cable-fly", "tricep-pushdown", "lat-pulldown", "barbell-row", "barbell-curl", "incline-bench-press", "cable-chest-press",
  "dumbbell-floor-press", "db-fly", "skull-crusher", "overhead-tricep-extension", "leg-extension", "db-lunge", "bulgarian-split-squat",
  "romanian-deadlift", "dumbbell-romanian-deadlift", "cable-pull-through", "barbell-calf-raise", "straight-arm-pulldown",
  "bent-over-db-row", "cable-bent-over-row", "bicep-curl", "cable-curl",
]);

/** @param drawings the folder that `art/animate.py` filled. */
export function website(store: Store, drawings = "sprites") {
  const site = new Hono();
  for (const [slug, source] of Object.entries(documents)) {
    site.get("/" + slug, (c) => {
      c.header("Cache-Control", "no-store");
      c.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'");
      return c.html(`<!doctype html><html lang="pt-BR"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>${slug === "termos" ? "Termos de Uso" : "Política de Privacidade"} | gymmr</title>
        <style>body{font:17px/1.6 system-ui;color:#182920;margin:3rem auto;padding:0 5%;max-width:44rem}h1,h2{line-height:1.2}h2{margin-top:2em}a{color:#146346}</style>
        <main>${Bun.markdown.html(source)}<hr><small>Versão digital ${version.slice(0,12)}</small></main></html>`);
    });
  }
  site.route("/", previews(store.previews));
  const submissions = new Quota(1000);
  for (const [path, page] of [
    ["/", "index"],
    ["/academias", "academias"],
    ["/sala", "sala"],
  ] as const) {
    if (path !== "/") site.get(path + "/", (c) => c.redirect(path, 308));
    site.get(
      path,
      compress(),
      async (c) => {
        const shared = path === "/academias" && c.req.query("previa");
        if (shared) return c.html(withPreview(await Bun.file("dist/academias.html").text(), store.previews, shared), 200, { "Cache-Control": "no-store" });
        // Links with the name of a gym used to open the first page.
        if (path === "/" && c.req.query("academia") !== undefined) return c.redirect("/academias" + new URL(c.req.url).search, 302);
        return new Response(Bun.file(`dist/${page}.html`), {
          headers: { "Cache-Control": "no-cache", "Content-Type": "text/html; charset=utf-8" },
        });
      },
    );
  }
  // The page for students is the first one now.
  for (const path of ["/alunos", "/alunos/"]) site.get(path, (c) => c.redirect("/", 308));
  // The guide became the room.
  for (const path of ["/guia", "/guia/"]) site.get(path, (c) => c.redirect("/sala", 308));
  // Behind the sign-in. The pages themselves are the same for everybody, and what is in them comes from `/painel/api`.
  for (const page of ["entrar", "cadastro", "plano", "app", "painel"]) {
    const path = "/" + page;
    site.get(path + "/", (c) => c.redirect(path, 308));
    site.get(path, compress(), () =>
      new Response(Bun.file(`dist/${page}.html`), {
        headers: {
          "Cache-Control": "no-cache", "Content-Type": "text/html; charset=utf-8", "Content-Security-Policy": PRIVATE,
          "X-Content-Type-Options": "nosniff", "Referrer-Policy": "strict-origin-when-cross-origin", "Cross-Origin-Opener-Policy": "same-origin",
        },
      }),
    );
  }
  site.get("/assets/:file", compress(), async (c) => {
    const file = c.req.param("file");
    if (!/^[a-zA-Z0-9_-]+\.[a-z0-9]+$/.test(file)) return c.notFound();
    const asset = Bun.file(`dist/assets/${file}`);
    if (!(await asset.exists())) return c.notFound();
    return new Response(asset, { headers: { "Cache-Control": "public, max-age=3600" } });
  });

  site.get("/desenhos/:file{[a-z-]+\\.png}", async (c) => {
    const id = c.req.param("file").slice(0, -4);
    const drawing = Bun.file(join(drawings, `${id}.png`));
    if (!SHOWN.has(id) || !(await drawing.exists())) return c.notFound();
    return new Response(drawing, {
      headers: { "Cache-Control": "public, max-age=86400", "Content-Type": "image/png", "Cross-Origin-Resource-Policy": "same-origin", "X-Robots-Tag": "noindex" },
    });
  });

  site.post("/contato", bodyLimit({ maxSize: 2048, onError: (c) => c.body(null, 413) }), async (c) => {
    if (!/^application\/json\b/i.test(c.req.header("content-type") ?? "")) return c.body(null, 415);
    const input = contact.safeParse(await c.req.json().catch(() => null));
    if (!input.success) return c.json({ error: "bad_request" }, 400);
    if (!submissions.take("site", 1)) return c.json({ error: "quota" }, 429);
    const { audience, name, email, gym } = input.data;
    store.saveContact(audience, name, email, audience === "academia" ? gym! : null);
    return c.json({ ok: true });
  });
  return site;
}

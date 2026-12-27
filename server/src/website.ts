import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { compress } from "hono/compress";
import { z } from "zod";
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

const PRIVATE = "default-src 'none'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
/** What Google's button needs, going by its documentation. It writes its own styles into the page. */
const GOOGLE = PRIVATE.replace("script-src 'self'", "script-src 'self' https://accounts.google.com/gsi/client")
  .replace("style-src 'self'", "style-src 'self' 'unsafe-inline' https://accounts.google.com/gsi/style")
  .replace("img-src 'self'", "img-src 'self' data:")
  .replace("connect-src 'self'", "connect-src 'self' https://accounts.google.com/gsi/") + "; frame-src https://accounts.google.com/gsi/";

export function website(store: Store) {
  const site = new Hono();
  const submissions = new Quota(1000);
  for (const [path, page] of [
    ["/", "index"],
    ["/alunos", "alunos"],
    ["/sala", "sala"],
  ] as const) {
    if (path !== "/") site.get(path + "/", (c) => c.redirect(path, 308));
    site.get(
      path,
      compress(),
      (c) =>
        new Response(Bun.file(`dist/${page}.html`), {
          headers: { "Cache-Control": "no-cache", "Content-Type": "text/html; charset=utf-8" },
        }),
    );
  }
  // The guide became the room.
  for (const path of ["/guia", "/guia/"]) site.get(path, (c) => c.redirect("/sala", 308));
  // Behind the sign-in. The pages themselves are the same for everybody, and what is in them comes from `/painel/api`.
  for (const [path, page, policy] of [
    ["/entrar", "entrar", GOOGLE],
    ["/painel", "painel", PRIVATE],
  ] as const) {
    site.get(path + "/", (c) => c.redirect(path, 308));
    site.get(path, compress(), () =>
      new Response(Bun.file(`dist/${page}.html`), {
        headers: {
          "Cache-Control": "no-cache", "Content-Type": "text/html; charset=utf-8", "Content-Security-Policy": policy,
          "X-Content-Type-Options": "nosniff", "Referrer-Policy": "strict-origin-when-cross-origin",
          // Google's window has to be able to answer the page that opened it.
          "Cross-Origin-Opener-Policy": "same-origin-allow-popups",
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

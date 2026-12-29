import { acceptance, legal } from "./legal";
import { randomBytes } from "node:crypto";
import { type Context, Hono, type MiddlewareHandler } from "hono";
import { bodyLimit } from "hono/body-limit";
import { deleteCookie, getCookie, setCookie } from "hono/cookie";
import { z } from "zod";
import type { Access, Who } from "./accounts";
import type { Config } from "./config";
import { localTime } from "./data";
import type { Dietitian } from "./diet";
import { mine } from "./mine";
import { planOf, plans } from "./plans";
import { Name } from "./website";
import type { Sessions } from "./session";
import type { Store } from "./store";

type Env = { Variables: { who: Who } };

/** `__Host-` makes the browser refuse them without HTTPS, from another domain or for only a part of the site. */
const COOKIE = "__Host-gymmr";
const NONCE = "__Host-gymmr-login";
const kept = { path: "/", secure: true, httpOnly: true, sameSite: "Strict" } as const;
/** How long somebody may take on Google's pages. */
const LOGIN_SECONDS = 60 * 60;
const MOST_STUDENTS = 5_000;
/** The gyms are all here, and so is the month they pay for. */
const ZONE = "America/Sao_Paulo";

const Email = z.string().trim().toLowerCase().max(254).pipe(z.email());
const NewGym = z.object({ name: Name, owner: Email });
const Change = NewGym.partial();
const Students = z.object({ emails: z.array(z.string().max(300)).min(1).max(1_000) });

/**
 * Only our own pages may change anything: the browser says where a request comes from, and no other site can make it lie.
 * The cookie being `Strict` already keeps other sites out, and this holds if that ever fails.
 */
const ours: MiddlewareHandler = async (c, next) => {
  if (c.req.method === "GET" || c.req.method === "HEAD") return next();
  const site = c.req.header("sec-fetch-site");
  const origin = c.req.header("origin");
  const host = origin && URL.canParse(origin) ? new URL(origin).host : undefined;
  if (site ? site !== "same-origin" : !host || host !== c.req.header("host")) return c.json({ error: "forbidden" }, 403);
  if (!/^application\/json\b/i.test(c.req.header("content-type") ?? "")) return c.json({ error: "bad_request" }, 415);
  await next();
};

/**
 * What the pages behind the sign-in ask for. Each route checks by itself what the account may do, going by what is
 * true now and not when it signed in. A gym's owner never gets what a student trains, weighs, eats, feels or says.
 */
export function panel(config: Config, sessions: Sessions, store: Store, access: Access, dietitian: Dietitian, erase: (person: string) => void, now: () => Date, stop: (person: string) => void) {
  const { accounts, gyms } = store;
  const app = new Hono<Env>();
  const sent = async <T>(c: Context, shape: z.ZodType<T>) => shape.safeParse(await c.req.json().catch(() => null));

  app.use(async (c, next) => {
    await next();
    c.header("Cache-Control", "no-store");
  });
  app.use(ours, bodyLimit({ maxSize: 512 * 1024, onError: (c) => c.json({ error: "bad_request" }, 413) }));

  /** Starts a sign-in. Google puts the nonce in its answer, which is then no good to anybody without this cookie. */
  app.get("/login", (c) => {
    const nonce = randomBytes(24).toString("base64url");
    setCookie(c, NONCE, nonce, { ...kept, maxAge: LOGIN_SECONDS });
    return c.json({ clientId: config.GOOGLE_WEB_CLIENT_ID, nonce });
  });

  /**
   * Whoever Google vouches for gets in, since being in opens nothing by itself. Only signing up makes an account, and not
   * having one is what they are told, about themselves and nobody else.
   */
  app.post("/login", async (c) => {
    const login = await sent(c, z.object({ credential: z.string().min(1).max(8_192) }));
    if (!login.success) return c.json({ error: "bad_request" }, 400);
    const nonce = getCookie(c, NONCE);
    deleteCookie(c, NONCE, kept);
    const who = nonce ? await sessions.google(login.data.credential, nonce) : null;
    if (!who) return c.json({ error: "unauthorized" }, 401);
    const before = getCookie(c, COOKIE);
    if (before) gyms.close(before);
    const { token, seconds } = gyms.open(who, now().getTime());
    setCookie(c, COOKIE, token, { ...kept, maxAge: seconds });
    return c.json({ ok: true });
  });

  /** It works for whoever is out already too, so that leaving never fails. */
  app.post("/logout", (c) => {
    const token = getCookie(c, COOKIE);
    if (token) gyms.close(token);
    deleteCookie(c, COOKIE, kept);
    return c.json({ ok: true });
  });

  const whoIs = (c: Context) => {
    const token = getCookie(c, COOKIE);
    return token ? gyms.who(token, now().getTime()) : null;
  };

  /**
   * Where whoever is in goes on to from the public pages, which are the same file for everybody. It is a script so that
   * they know it before the first paint. It never says who they are, and nobody else's page may load it.
   */
  app.get("/way", (c) => {
    const who = whoIs(c);
    const state = who && access.state(who);
    // The owner of a gym has a panel without an account of their own.
    const way = !who ? null : state === "ok" || gyms.owned(who.email).length ? "painel" : state === "no_account" ? "cadastro" : "plano";
    return c.body(way ? `document.documentElement.dataset.way="${way}"` : "delete document.documentElement.dataset.way", 200, {
      "Content-Type": "text/javascript; charset=utf-8", "X-Content-Type-Options": "nosniff", "Cross-Origin-Resource-Policy": "same-origin",
    });
  });

  app.use(async (c, next) => {
    const who = whoIs(c);
    if (!who) {
      deleteCookie(c, COOKIE, kept);
      return c.json({ error: "unauthorized" }, 401);
    }
    c.set("who", who);
    await next();
  });

  app.get("/me", (c) => {
    const { person, email } = c.var.who;
    const account = accounts.of(person);
    return c.json({
      legal: { ...legal, accepted: accounts.accepted(person) },
      email, admin: access.admin(c.var.who), state: access.state(c.var.who), account: account !== null, plan: planOf(account?.plan ?? null)?.name ?? null, plans,
      gyms: gyms.owned(email).map(({ id, name }) => ({ id, name })), kept: store.holds(person), memberships: gyms.memberships(email),
    });
  });

  // --- Signing up ---

  app.delete("/consent", (c) => {
    const { person } = c.var.who;
    accounts.revoke(person, now());
    dietitian.forget(person);
    // What they posted is out of sight with it, until they turn it on again.
    store.social.profiles.show(person, false);
    stop(person);
    return c.json({ ok: true });
  });

  app.post("/account", async (c) => {
    const choice = await sent(c, acceptance);
    if (!choice.success) return c.json({ error: "consent_required" }, 400);
    accounts.signup(c.var.who, now());
    return c.json({ ok: true });
  });

  app.put("/account/plan", async (c) => {
    const choice = await sent(c, z.object({ plan: z.string().refine((id) => planOf(id)) }));
    if (!choice.success) return c.json({ error: "bad_request" }, 400);
    if (!accounts.accepted(c.var.who.person)) return c.json({ error: "no_account" }, 403);
    return accounts.choose(c.var.who.person, choice.data.plan) ? c.json({ ok: true }) : c.json({ error: "no_account" }, 403);
  });

  /** Everything of theirs goes, the account too. It is open to anybody who is in, whatever they lost. */
  app.delete("/account", (c) => {
    const { person, email } = c.var.who;
    // The account goes first, so that a phone cannot send back what is being erased.
    accounts.close(person);
    gyms.leave(email);
    // It ends the sessions too, on every computer.
    erase(person);
    deleteCookie(c, COOKIE, kept);
    return c.json({ ok: true });
  });

  // --- The admin ---

  app.use("/admin/*", async (c, next) => {
    if (!access.admin(c.var.who)) return c.json({ error: "forbidden" }, 403);
    await next();
  });

  app.get("/admin/gyms", (c) => c.json({ gyms: gyms.all() }));
  app.get("/admin/contacts", (c) => c.json({ contacts: store.contacts() }));
  app.get("/admin/accounts", (c) =>
    c.json({
      accounts: accounts.all().map(({ email, plan, created }) => ({ email, created, plan: planOf(plan)?.name ?? null, gyms: gyms.memberships(email).map(({ name }) => name) })),
    }),
  );

  app.post("/admin/gyms", async (c) => {
    const gym = await sent(c, NewGym);
    if (!gym.success) return c.json({ error: "bad_request" }, 400);
    return c.json({ id: gyms.create(gym.data.name, gym.data.owner) });
  });

  app.patch("/admin/gyms/:gym", async (c) => {
    const change = await sent(c, Change);
    if (!change.success) return c.json({ error: "bad_request" }, 400);
    return gyms.change(c.req.param("gym"), change.data) ? c.json({ ok: true }) : c.json({ error: "not_found" }, 404);
  });

  // --- The owner of a gym ---

  /** Somebody else's gym looks the same as one that does not exist. */
  const own = (c: Context<Env>, id: string) => gyms.owned(c.var.who.email).find((gym) => gym.id === id);

  app.get("/gyms/:gym", (c) => {
    const gym = own(c, c.req.param("gym"));
    if (!gym) return c.json({ error: "not_found" }, 404);
    const today = localTime(now(), ZONE).day;
    return c.json({
      id: gym.id, name: gym.name, month: today.slice(0, 7),
      students: gyms.students(gym.id).map(({ id, email, joined, shares }) => {
        const days = shares && accounts.accepted(shares) ? store.daysTrained(shares, `${today.slice(0, 7)}-01`, today) : null;
        return { id, email, joined, presence: days && { days: days.length, last: days.at(-1) ?? null } };
      }),
    });
  });

  app.post("/gyms/:gym/students", async (c) => {
    const gym = own(c, c.req.param("gym"));
    if (!gym) return c.json({ error: "not_found" }, 404);
    const list = await sent(c, Students);
    if (!list.success) return c.json({ error: "bad_request" }, 400);
    const read = list.data.emails.map((email) => ({ email, valid: Email.safeParse(email) }));
    const good = [...new Set(read.flatMap(({ valid }) => (valid.success ? [valid.data] : [])))];
    if (gyms.students(gym.id).length + good.length > MOST_STUDENTS) return c.json({ error: "too_many" }, 409);
    const added = gyms.enroll(gym.id, good);
    return c.json({ added, repeated: good.length - added, wrong: read.flatMap(({ email, valid }) => (valid.success ? [] : [email])) });
  });

  app.delete("/gyms/:gym/students/:student", (c) => {
    const gym = own(c, c.req.param("gym"));
    return gym && gyms.remove(gym.id, c.req.param("student")) ? c.json({ ok: true }) : c.json({ error: "not_found" }, 404);
  });

  // --- Whoever trains ---

  app.use("/mine/*", async (c, next) => {
    const state = access.state(c.var.who);
    if (state !== "ok") return c.json({ error: state }, 403);
    await next();
  });

  app.get("/mine", (c) => c.json(mine(store, dietitian, c.var.who.person, now())));

  /** Whether that is their gym, for whoever a gym put on its list. */
  app.put("/mine/gyms/:gym", async (c) => {
    const choice = await sent(c, z.object({ mine: z.boolean() }));
    if (!choice.success) return c.json({ error: "bad_request" }, 400);
    return gyms.answer(c.req.param("gym"), c.var.who.email, choice.data.mine) ? c.json({ ok: true }) : c.json({ error: "not_found" }, 404);
  });

  /** Whether a gym sees the days they train. It is theirs to give and to take back. */
  app.put("/mine/presence/:gym", async (c) => {
    const choice = await sent(c, z.object({ shares: z.boolean() }));
    if (!choice.success) return c.json({ error: "bad_request" }, 400);
    return gyms.share(c.req.param("gym"), c.var.who, choice.data.shares) ? c.json({ ok: true }) : c.json({ error: "not_found" }, 404);
  });

  return app;
}

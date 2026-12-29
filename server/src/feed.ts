import { type Context, Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { z } from "zod";
import type { Who } from "./accounts";
import { Id } from "./data";
import { rulesVersion } from "./legal";
import { redrawn } from "./preview";
import { About, type Card, line, PublicId } from "./profile";
import { Quota } from "./quota";
import { CHEERS, REASONS, SCENES, shown } from "./social";
import type { Store } from "./store";

type Env = { Variables: { person: string; who: Who } };

/** The volume also has the training of everybody, so photos can never fill it. */
const MOST_PICTURES = 5_000;
const FACE = { side: 512, largest: 80_000 };
const PHOTO = { side: 1440, largest: 380_000 };
const PAGE = 15;
const MOST_PEOPLE = 50;

/** Several lines of what one line may have. */
const lines = (most: number) => z.string().transform((text) => text.replace(/\r\n?/g, "\n").replace(/\n{3,}/g, "\n\n").trim())
  .refine((text) => text.length <= most && text.split("\n").every((one) => line(0, most).safeParse(one).success));
const Picture = z.string().max(6_000_000).nullish();

const Me = About.extend({ photo: Picture, rules: z.literal(rulesVersion) });
const NewPost = z.object({ workout: Id, caption: lines(300).default(""), photo: Picture, scene: z.enum(SCENES).nullish() });
const NewReport = z.object({ kind: z.enum(["post", "comment", "profile"]), id: PublicId, reason: z.enum(REASONS) });
const Settled = NewReport.omit({ reason: true }).extend({ how: z.enum(["keep", "remove", "bar"]) });

/**
 * What people show each other. Nobody is in it before they say so, and nobody sees it from outside. What somebody may
 * not see and what is not there anymore are the same answer: `gone`.
 */
export function feed(store: Store, admin: (who: Who) => boolean, now: () => Date) {
  const { social, gyms } = store;
  const { profiles } = social;
  const app = new Hono<Env>();
  // Far more than anybody needs in a day, and too little to be a nuisance with.
  const [saves, posts, comments, taps, reports, looks] = [30, 20, 200, 2_000, 50, 20_000].map((most) => new Quota(most, () => now().toISOString().slice(0, 10))) as [Quota, Quota, Quota, Quota, Quota, Quota];

  const sent = async <T>(c: Context, shape: z.ZodType<T>) => shape.safeParse(await c.req.json().catch(() => null));
  const bad = (c: Context) => c.json({ error: "bad_request" }, 400);
  const refused = (c: Context, error: string) => c.json({ error }, 409);
  const gone = (c: Context) => refused(c, "gone");
  const done = (c: Context, was: boolean) => (was ? c.json({ ok: true }) : gone(c));
  const quota = (c: Context) => c.json({ error: "quota" }, 429);
  const isAdmin = (c: Context<Env>) => admin(c.var.who);

  app.use(async (c, next) => {
    await next();
    if (!c.res.headers.has("Cache-Control")) c.header("Cache-Control", "no-store");
  });
  app.use(bodyLimit({ maxSize: 6_200_000, onError: (c) => bad(c) }));

  /** A picture that came along, made again. `undefined` is nothing said about it, and `false` one that is no good. */
  async function picture(given: string | null | undefined, size: { side: number; largest: number }): Promise<Uint8Array | null | undefined | false> {
    if (!given) return given as null | undefined;
    return (await redrawn(new Uint8Array(Buffer.from(given, "base64")), size.side, size.largest)) ?? false;
  }

  const me = (c: Context<Env>) => {
    const { person, who } = c.var;
    const own = profiles.of(person);
    return {
      audience: store.audience,
      rules: rulesVersion,
      gyms: gyms.memberships(who.email).filter(({ joined }) => joined).map(({ gym, name }) => ({ id: gym, name })),
      barred: profiles.barred(person),
      me: own && { ...profiles.profile(person, person)!, shown: own.shown !== 0, gymId: own.gym, agreed: own.rules === rulesVersion },
      news: profiles.on(person) ? social.fresh(person) : 0,
      posted: social.posted(person),
      ...(isAdmin(c) && { reports: social.waiting() }),
    };
  };

  app.get("/", (c) => c.json(me(c)));

  /** Makes the profile or changes it. Making it is what turns it on, and it takes the yes to the rules. */
  app.put("/me", async (c) => {
    const { person, who } = c.var;
    if (profiles.barred(person)) return refused(c, "barred");
    const about = await sent(c, Me);
    if (!about.success) {
      const wrong = about.error.issues[0]?.path[0];
      return wrong === "handle" || wrong === "name" || wrong === "rules" ? refused(c, wrong) : bad(c);
    }
    if (!saves.take(person, 1)) return quota(c);
    const { photo: given, rules: version, gym, ...rest } = about.data;
    const photo = await picture(given, FACE);
    if (photo === false) return refused(c, "picture");
    if (photo && profiles.pictures() >= MOST_PICTURES) return refused(c, "full");
    const theirs = gyms.memberships(who.email).some((one) => one.joined && one.gym === gym);
    return profiles.save(person, { ...rest, gym: theirs ? gym : null }, version, now(), photo) ? c.json(me(c)) : refused(c, "taken");
  });

  app.put("/me/shown", async (c) => {
    const choice = await sent(c, z.object({ shown: z.boolean() }));
    if (!choice.success) return bad(c);
    profiles.show(c.var.person, choice.data.shown);
    return c.json(me(c));
  });

  app.delete("/me", (c) => {
    store.eraseSocial(c.var.person);
    return c.json(me(c));
  });

  // --- The admin, who needs no profile for it ---

  app.use("/reports/open", async (c, next) => (isAdmin(c) ? next() : c.json({ error: "gone" }, 409)));
  app.get("/reports/open", (c) => c.json({ reports: social.reports(MOST_PEOPLE) }));
  app.put("/reports/open", async (c) => {
    const choice = await sent(c, Settled);
    if (!choice.success) return bad(c);
    const { kind, id, how } = choice.data;
    return done(c, social.settle(kind, id, how, now()));
  });

  /** Theirs to see as long as whoever is in it is. The id changes with the picture. */
  app.get("/pictures/:id", (c) => {
    const { id } = c.req.param();
    const bytes = PublicId.safeParse(id).success && (profiles.on(c.var.person) || isAdmin(c)) ? social.picture(c.var.person, id, isAdmin(c)) : null;
    if (!bytes) return gone(c);
    return c.body(bytes as Uint8Array<ArrayBuffer>, 200, { "Content-Type": "image/webp", "Cache-Control": "private, max-age=86400", "X-Content-Type-Options": "nosniff" });
  });

  // --- From here on only whoever shows up themselves ---

  app.use(async (c, next) => {
    const { person } = c.var;
    if (profiles.barred(person)) return refused(c, "barred");
    if (!profiles.on(person)) return refused(c, "off");
    if (profiles.of(person)!.rules !== rulesVersion) return refused(c, "rules");
    if (!looks.take(person, 1)) return quota(c);
    await next();
  });

  const who = (c: Context<Env>) => {
    const id = c.req.param("id") ?? "";
    return PublicId.safeParse(id).success ? profiles.find(c.var.person, id) : null;
  };
  const before = (c: Context) => Number(c.req.query("before")) || Number.MAX_SAFE_INTEGER;
  const cards = (c: Context<Env>, people: string[]) => {
    const found = profiles.cards(c.var.person, people);
    return people.flatMap((person): (Card & { me: boolean; follows: boolean; followsMe: boolean })[] => {
      const card = found.get(person);
      return card ? [{ ...card, ...profiles.tie(c.var.person, person) }] : [];
    });
  };

  app.get("/feed", (c) => {
    const { person } = c.var;
    return c.json({ posts: social.posts(person, c.req.query("of") === "following" ? "following" : "all", before(c), PAGE) });
  });

  app.get("/news", (c) => c.json({ news: social.news(c.var.person, MOST_PEOPLE, now()) }));

  // --- People ---

  app.get("/people", (c) => {
    const words = (c.req.query("q") ?? "").slice(0, 60);
    return c.json({ people: cards(c, words.trim() ? profiles.search(c.var.person, words, 30) : profiles.suggestions(c.var.person, 20)) });
  });

  app.get("/people/:id", (c) => {
    const person = who(c);
    const profile = person && profiles.profile(c.var.person, person);
    return profile ? c.json({ profile, posts: social.posts(c.var.person, { person: person! }, before(c), PAGE) }) : gone(c);
  });

  app.get("/people/:id/:way{followers|following}", (c) => {
    const person = who(c);
    return person ? c.json({ people: cards(c, profiles.follows(c.var.person, person, c.req.param("way") as "followers" | "following", 200)) }) : gone(c);
  });

  app.on(["PUT", "DELETE"], "/people/:id/follow", (c) => {
    const person = who(c);
    if (!person) return gone(c);
    if (!taps.take(c.var.person, 1)) return quota(c);
    profiles.follow(c.var.person, person, c.req.method === "PUT", now());
    return c.json({ ok: true });
  });

  app.get("/blocked", (c) => c.json({ people: profiles.blocked(c.var.person) }));
  app.on(["PUT", "DELETE"], "/people/:id/block", (c) => {
    const on = c.req.method === "PUT";
    const id = c.req.param("id");
    const person = !PublicId.safeParse(id).success ? null : on ? profiles.find(c.var.person, id) : profiles.behind(id);
    if (!person) return gone(c);
    if (!taps.take(c.var.person, 1)) return quota(c);
    profiles.block(c.var.person, person, on, now());
    return c.json({ ok: true });
  });

  // --- Posts ---

  /** What a workout would say to the others, for whoever did it to see before anybody else does. */
  app.get("/drafts/:workout", (c) => {
    const log = store.log(c.var.person, c.req.param("workout"));
    const workout = log && shown(log, store.logs(c.var.person));
    return workout ? c.json({ workout }) : refused(c, log ? "empty" : "no_workout");
  });

  /** A workout goes up only when its owner sends it, by its id: what it says comes from what is kept here. */
  app.post("/posts", async (c) => {
    const { person } = c.var;
    const post = await sent(c, NewPost);
    if (!post.success) return bad(c);
    const log = store.log(person, post.data.workout);
    // The phone sends the workout first. Without a connection at the end of it, that may still be on the way.
    if (!log) return refused(c, "no_workout");
    if (!posts.take(person, 1)) return quota(c);
    const photo = await picture(post.data.photo, PHOTO);
    if (photo === false) return refused(c, "picture");
    if (photo && profiles.pictures() >= MOST_PICTURES) return refused(c, "full");
    const made = social.post(person, log, store.logs(person), { scene: post.data.scene ?? null, caption: post.data.caption, photo: photo ?? null }, now());
    return typeof made === "string" ? refused(c, made) : c.json({ post: social.one(person, made.id) });
  });

  app.get("/posts/:id", (c) => {
    const { person } = c.var;
    const id = c.req.param("id");
    const post = social.one(person, id);
    return post ? c.json({ post, comments: social.comments(person, id, 200) ?? [] }) : gone(c);
  });

  app.delete("/posts/:id", (c) => done(c, social.drop(c.var.person, c.req.param("id"), isAdmin(c))));

  app.put("/posts/:id/cheer", async (c) => {
    const choice = await sent(c, z.object({ kind: z.enum(CHEERS).nullable() }));
    if (!choice.success) return bad(c);
    if (!taps.take(c.var.person, 1)) return quota(c);
    return done(c, social.cheer(c.var.person, c.req.param("id"), choice.data.kind, now()));
  });

  app.post("/posts/:id/comments", async (c) => {
    const said = await sent(c, z.object({ text: lines(300).refine((text) => text.length > 0) }));
    if (!said.success) return bad(c);
    if (!comments.take(c.var.person, 1)) return quota(c);
    const id = c.req.param("id");
    return social.comment(c.var.person, id, said.data.text, now()) ? c.json({ comments: social.comments(c.var.person, id, 200) ?? [] }) : gone(c);
  });

  app.delete("/comments/:id", (c) => done(c, social.uncomment(c.var.person, c.req.param("id"), isAdmin(c))));

  app.post("/reports", async (c) => {
    const report = await sent(c, NewReport);
    if (!report.success) return bad(c);
    if (!reports.take(c.var.person, 1)) return quota(c);
    const { kind, id, reason } = report.data;
    return done(c, social.report(c.var.person, kind, id, reason, now()));
  });

  return app;
}

import { z } from "zod";
import { AUDIENCES } from "./profile";

const quota = (fallback: number) => z.coerce.number().int().positive().default(fallback);

// Firebase's service account file, as it is or in base64 so that it fits on one line of an .env.
const serviceAccount = z
  .string()
  .transform((text, ctx) => {
    try {
      return JSON.parse(text.trim().startsWith("{") ? text : Buffer.from(text, "base64").toString("utf8"));
    } catch {
      ctx.addIssue("is not the service account's JSON, nor that in base64");
      return z.NEVER;
    }
  })
  .pipe(z.object({ project_id: z.string(), client_email: z.string(), private_key: z.string(), token_uri: z.url() }));

const Env = z.object({
  // Free, and answers when the main model does not: https://platform.agnes-ai.com. Without the key Particle does that.
  AGNES_API_KEY: z.string().default(""),
  AGNES_URL: z.url().default("https://apihub.agnes-ai.com"),
  // The main model, the voice and the ears: https://openrouter.ai.
  OPENROUTER_API_KEY: z.string().min(1),
  OPENROUTER_URL: z.url().default("https://openrouter.ai"),
  // One for each thing to do, so that any of them can change without touching the code. A name with a slash is
  // from OpenRouter, where only the ones that end in ":free" are free. One without is from Agnes.
  // Talks, makes the plans, reads the week and works on the diet.
  CHAT_MODEL: z.string().default("meta/muse-ember-1.1"),
  // Looks at pictures of food.
  VISION_MODEL: z.string().default("meta/muse-ember-1.1"),
  // Answers whenever one of those two does not, like when the credits are gone. Left out, it is Agnes when there is a key for it and it is not the main one, and Particle otherwise.
  FALLBACK_MODEL: z.string().optional(),
  // Writes down what people say.
  LISTEN_MODEL: z.string().default("fish-audio/transcribe-2-pro:free"),
  // The coach's voice while the text is still coming, over OpenRouter's Realtime API, which is an alpha. It holds
  // US$ 0.50 of the balance for as long as somebody is speaking. "off" leaves it all to the next one.
  LIVE_SPEECH_MODEL: z.string().default("inworld/inworld-tts-2-realtime:free"),
  // The coach's voice when that one does not answer.
  SPEECH_MODEL: z.string().default("fish-audio/s3-pro:free"),
  SESSION_SECRET: z.string().min(32, "use at least 32 characters, like `openssl rand -hex 32`"),
  GOOGLE_WEB_CLIENT_ID: z.string().default(""),
  // The admins, separated by commas. They always have the app. Everybody else signs up on the site, see accounts.ts.
  ALLOWED_EMAILS: z
    .string()
    .default("")
    .transform((list) => new Set(list.split(",").map((email) => email.trim().toLowerCase()).filter(Boolean))),
  // Push notifications. Without the account they are off.
  FCM_SERVICE_ACCOUNT: serviceAccount.optional(),
  FCM_URL: z.url().default("https://fcm.googleapis.com"),
  // Whoever has it can send a notification to every phone.
  PUSH_SECRET: z.string().min(32, "use at least 32 characters, like `openssl rand -hex 32`").optional(),
  PUSH_FILE: z.string().default("data/push-tokens.json"),
  // Profiles, plans and workouts. In the same volume as the phones, so there is nothing new to mount.
  DATA_FILE: z.string().default("data/gymmr.db"),
  // Where the image keeps what `art/animate.py` made.
  SPRITES: z.string().default("sprites"),
  // Who sees what people post: everybody with a profile, or only two people who follow each other.
  FEED_AUDIENCE: z.enum(AUDIENCES).default("everyone"),
  PORT: z.coerce.number().default(8787),
  // Where the coach's own lines are kept once somebody heard them.
  BANK_FOLDER: z.string().default("data/voice"),
  // Per person and per day. An onboarding takes around 15 turns, since each answer is noted and then
  // answered, a thousand characters and 2 minutes.
  DAILY_TURNS: quota(20_000),
  DAILY_SPEECH_CHARS: quota(1_000_000),
  DAILY_LISTEN_SECONDS: quota(36_000),
  // Months somebody can ask for. Each one is a long answer that takes minutes.
  DAILY_PLANS: quota(50),
  // Times somebody can tell the AI what they ate, corrections included. Each is a few short answers at the lowest effort.
  DAILY_MEALS: quota(1_000),
  // Diets made, talked over and reviewed. Making one is a long answer that takes minutes.
  DAILY_DIETS: quota(100),
}).transform((env) => ({ ...env, FALLBACK_MODEL: env.FALLBACK_MODEL ?? (env.AGNES_API_KEY && env.CHAT_MODEL.includes("/") ? "agnes-3.0-flash" : "particle-ai/particle-1:free") }));

export type Config = z.infer<typeof Env>;

/** The models from OpenRouter set up here that cost money each time they are used. */
export const paid = (config: Config) =>
  [...new Set([config.CHAT_MODEL, config.VISION_MODEL, config.FALLBACK_MODEL, config.LISTEN_MODEL, config.SPEECH_MODEL, config.LIVE_SPEECH_MODEL])].filter((model) => model.includes("/") && !model.endsWith(":free"));

export function readConfig(env: Record<string, string | undefined>): Config {
  // Compose passes variables left blank in .env as empty strings.
  const filled = Object.fromEntries(Object.entries(env).filter(([, value]) => value !== ""));
  const parsed = Env.safeParse(filled);
  if (!parsed.success) throw new Error(`Bad configuration\n${z.prettifyError(parsed.error)}`);
  return parsed.data;
}

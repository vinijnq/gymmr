import { z } from "zod";

const flag = z.enum(["true", "false"]).default("false").transform((value) => value === "true");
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
  MISTRAL_API_KEY: z.string().min(1),
  SESSION_SECRET: z.string().min(32, "use at least 32 characters, like `openssl rand -hex 32`"),
  GOOGLE_WEB_CLIENT_ID: z.string().default(""),
  DEV_LOGIN: flag,
  // The only Google accounts let in, separated by commas. Empty lets no Google account in.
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
  PORT: z.coerce.number().default(8787),
  MISTRAL_URL: z.url().default("https://api.mistral.ai"),
  // The coach's voice. Without the key it stays silent and everything else works.
  OPENROUTER_API_KEY: z.string().optional(),
  OPENROUTER_URL: z.url().default("https://openrouter.ai"),
  // The paid one is fish-audio/s3-pro.
  SPEECH_MODEL: z.string().default("fish-audio/s3-pro:free"),
  // Where the coach's own lines are kept once somebody heard them.
  BANK_FOLDER: z.string().default("data/voice"),
  // Per person and per day. An onboarding takes around 15 turns, since each answer is noted,
  // answered and sometimes answered again, a thousand characters and 2 minutes.
  DAILY_TURNS: quota(1_000),
  DAILY_SPEECH_CHARS: quota(30_000),
  DAILY_LISTEN_SECONDS: quota(1_800),
  // Months somebody can ask for. Each one is a long answer at the highest effort.
  DAILY_PLANS: quota(6),
  // Times somebody can tell the AI what they ate, corrections included. Each is a few short answers at the lowest effort.
  DAILY_MEALS: quota(60),
  // Diets made, talked over and reviewed. Making one is a long answer at the highest effort.
  DAILY_DIETS: quota(10),
});

export type Config = z.infer<typeof Env>;

export function readConfig(env: Record<string, string | undefined>): Config {
  // Compose passes variables left blank in .env as empty strings.
  const filled = Object.fromEntries(Object.entries(env).filter(([, value]) => value !== ""));
  const parsed = Env.safeParse(filled);
  if (!parsed.success) throw new Error(`Bad configuration\n${z.prettifyError(parsed.error)}`);
  return parsed.data;
}

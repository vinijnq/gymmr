import { z } from "zod";

const flag = z.enum(["true", "false"]).default("false").transform((value) => value === "true");
const quota = (fallback: number) => z.coerce.number().int().positive().default(fallback);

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
  PORT: z.coerce.number().default(8787),
  MISTRAL_URL: z.url().default("https://api.mistral.ai"),
  // Per person and per day. An onboarding takes around 15 turns, 3 thousand characters and 5 minutes.
  DAILY_TURNS: quota(150),
  DAILY_SPEECH_CHARS: quota(30_000),
  DAILY_LISTEN_SECONDS: quota(1_800),
});

export type Config = z.infer<typeof Env>;

export function readConfig(env: Record<string, string | undefined>): Config {
  // Compose passes variables left blank in .env as empty strings.
  const filled = Object.fromEntries(Object.entries(env).filter(([, value]) => value !== ""));
  const parsed = Env.safeParse(filled);
  if (!parsed.success) throw new Error(`Bad configuration\n${z.prettifyError(parsed.error)}`);
  return parsed.data;
}

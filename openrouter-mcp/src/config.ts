import { z } from "zod";

const quota = (fallback: number) => z.coerce.number().int().positive().default(fallback);
const origin = (fallback: string) => z.url().default(fallback).transform((url) => new URL(url).origin);

const Env = z.object({
  // Where this is on the internet. Claude connects to it with /mcp at the end.
  PUBLIC_URL: origin("https://fish.vendua.com.br"),
  // Where people sign in: Venduá's CRM, which is an OAuth server of its own.
  CRM_URL: origin("https://crm.vendua.com.br"),
  OPENROUTER_API_KEY: z.string().min(1),
  OPENROUTER_URL: z.url().default("https://openrouter.ai"),
  // Signs clients, logins and links. Changing it signs everybody out.
  SESSION_SECRET: z.string().min(32, "use at least 32 characters, like `openssl rand -hex 32`"),
  // How many dollars the models that cost money may take in one day, in UTC. At zero they are off.
  DAILY_USD: z.coerce.number().nonnegative().default(0),
  // Free calls in one day, in UTC. OpenRouter has a limit of its own for the whole account, which other apps use too.
  DAILY_FREE: quota(200),
  // What `gerar_fala` speaks with. The voices in voices.ts are Fish Audio's.
  SPEECH_MODEL: z.string().default("fish-audio/s3-pro:free"),
  // Where whoever signed in may be sent back to. Claude's apps all use this one.
  REDIRECT_URIS: z.string().default("https://claude.ai/api/mcp/auth_callback").transform((list) => list.split(",").map((uri) => uri.trim()).filter(Boolean)),
  DATA: z.string().default("data"),
  // How long a task and its files are kept, and how much room they may take.
  KEEP_DAYS: quota(7),
  MAX_STORE_MB: quota(2048),
  PORT: z.coerce.number().default(8787),
});

export type Config = z.infer<typeof Env>;

export function readConfig(env: Record<string, string | undefined>): Config {
  // Compose passes variables left blank in .env as empty strings.
  const parsed = Env.safeParse(Object.fromEntries(Object.entries(env).filter(([, value]) => value !== "")));
  if (!parsed.success) throw new Error(`Bad configuration\n${z.prettifyError(parsed.error)}`);
  return parsed.data;
}

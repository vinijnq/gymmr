import { websocket } from "@hono/bun";
import { createApp } from "./app";
import { readConfig } from "./config";
import { Sessions } from "./session";

const config = readConfig(process.env);
if (config.ALLOWED_EMAILS.size) {
  if (config.DEV_LOGIN) console.warn("DEV_LOGIN is ignored because ALLOWED_EMAILS is set.");
} else if (config.DEV_LOGIN) {
  console.warn("DEV_LOGIN is on: anybody who finds this server can spend your Mistral credits.");
} else {
  console.warn("ALLOWED_EMAILS is empty: nobody can sign in.");
}

const app = createApp(config);
const server = Bun.serve({ port: config.PORT, idleTimeout: 60, fetch: app.fetch, websocket });

// Every Sunday evening the coach reads the week. Checking often is cheap, and catches up after a restart.
let looking = false;
setInterval(async () => {
  if (looking) return;
  looking = true;
  await app.coach.tick().catch((error: Error) => console.error(`sunday ${error.name}`));
  looking = false;
}, 5 * 60_000);
console.log(`gymmr server on ${server.url}`);

if (!config.OPENROUTER_API_KEY) console.warn("OPENROUTER_API_KEY is empty: the coach has no voice.");

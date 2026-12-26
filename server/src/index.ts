import { createApp, websocket } from "./app";
import { paid, readConfig } from "./config";
import { Sessions } from "./session";

const config = readConfig(process.env);
if (config.ALLOWED_EMAILS.size) {
  if (config.DEV_LOGIN) console.warn("DEV_LOGIN is ignored because ALLOWED_EMAILS is set.");
} else if (config.DEV_LOGIN) {
  console.warn("DEV_LOGIN is on: anybody who finds this server can spend your credits and requests.");
} else {
  console.warn("ALLOWED_EMAILS is empty: nobody can sign in.");
}

const app = createApp(config);
const server = Bun.serve({ port: config.PORT, idleTimeout: 255, fetch: app.fetch, websocket });

// Every Sunday evening the coach reads the week. Checking often is cheap, and catches up after a restart.
let looking = false;
setInterval(async () => {
  if (looking) return;
  looking = true;
  await app.coach.tick().catch((error: Error) => console.error(`sunday ${error.name}`));
  looking = false;
}, 5 * 60_000);
console.log(`gymmr server on ${server.url}`);

if (!config.AGNES_API_KEY) console.warn(`AGNES_API_KEY is empty: ${config.FALLBACK_MODEL} does everything.`);
if (paid(config).length) console.warn(`These models cost money: ${paid(config).join(", ")}`);

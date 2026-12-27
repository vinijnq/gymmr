import { createApp, websocket } from "./app";
import { paid, readConfig } from "./config";
import { Sessions } from "./session";

const config = readConfig(process.env);
if (!config.ALLOWED_EMAILS.size) {
  console.warn("ALLOWED_EMAILS is empty: there is no admin, and only students of gyms with the app on can sign in.");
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

console.log(`${config.CHAT_MODEL} answers, and ${config.FALLBACK_MODEL} when it does not.`);
if (paid(config).length) console.warn(`These models cost money: ${paid(config).join(", ")}`);

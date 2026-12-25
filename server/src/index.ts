import { websocket } from "@hono/bun";
import { createApp } from "./app";
import { Bank } from "./bank";
import { readConfig } from "./config";
import { LINES } from "./lines";
import { Sessions } from "./session";

const config = readConfig(process.env);
if (config.ALLOWED_EMAILS.size) {
  if (config.DEV_LOGIN) console.warn("DEV_LOGIN is ignored because ALLOWED_EMAILS is set.");
} else if (config.DEV_LOGIN) {
  console.warn("DEV_LOGIN is on: anybody who finds this server can spend your Mistral credits.");
} else {
  console.warn("ALLOWED_EMAILS is empty: nobody can sign in.");
}

const bank = new Bank(config, LINES);
const server = Bun.serve({ port: config.PORT, idleTimeout: 60, fetch: createApp(config, new Sessions(config), bank).fetch, websocket });
console.log(`gymmr server on ${server.url}`);

if (!config.OPENROUTER_API_KEY) console.warn("OPENROUTER_API_KEY is empty: the coach has no voice.");
else if (config.BANK_RECORD) void bank.record();

import { websocket } from "@hono/bun";
import { createApp } from "./app";
import { readConfig } from "./config";

const config = readConfig(process.env);
if (config.DEV_LOGIN) console.warn("DEV_LOGIN is on: anybody who finds this server can spend your Mistral credits.");

const server = Bun.serve({ port: config.PORT, idleTimeout: 60, fetch: createApp(config).fetch, websocket });
console.log(`gymmr server on ${server.url}`);

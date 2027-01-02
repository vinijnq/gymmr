import { createApp } from "./app";
import { readConfig } from "./config";

const config = readConfig(process.env);
const app = createApp(config);
const sweep = () => app.store.sweep(config.KEEP_DAYS, config.MAX_STORE_MB);
sweep();
setInterval(sweep, 10 * 60_000);
app.runner.resume();

const server = Bun.serve({ port: config.PORT, idleTimeout: 255, maxRequestBodySize: 30 * 1024 * 1024, fetch: app.fetch });
console.log(`openrouter-mcp on ${server.url}: Claude connects to ${config.PUBLIC_URL}/mcp and people sign in at ${config.CRM_URL}`);
console.log(config.DAILY_USD ? `Paid models may take US$ ${config.DAILY_USD} a day.` : "Paid models are off, since DAILY_USD is zero.");
if (!config.SPEECH_MODEL.endsWith(":free")) console.warn(`gerar_fala costs money: ${config.SPEECH_MODEL}`);

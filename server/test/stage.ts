import { join } from "node:path";
import { NOTICE } from "../src/data";
import { Store } from "../src/store";
import { start, world } from "./world";

/**
 * The conversations with the coach between workouts, one half here and the other in the app. `WeekCoachTest.kt` plays the
 * person and the AI, and checks what the app asks the server for. `edit.test.ts` checks that this server really answers
 * that way. Both read `coach-chat.json`, so neither can drift from the other.
 *
 * To record them again, `bun test/stage.ts` in one terminal and, in another:
 * RECORD_CHAT=http://127.0.0.1:8799 ./gradlew testDebugUnitTest --tests '*WeekCoachTest'
 */
export const FILE = join(import.meta.dir, "coach-chat.json");
export const chat = (await Bun.file(FILE).json()) as { today: string; athlete: any; month: any; talks: Record<string, { asked: any; status: number; answer: any }[]> };

/** Somebody with the plan of the file, on a server of their own. */
export async function seated() {
  world.clock = new Date(`${chat.today}T19:13:00Z`);
  const store = new Store(":memory:");
  const ana = await start({}, store).as("ana");
  await ana("PUT", "/athlete", { ...chat.athlete, zone: "America/Sao_Paulo", notice: NOTICE });
  store.saveMonth("google:ana", structuredClone(chat.month));
  return ana;
}

if (import.meta.main) {
  let ana = await seated();
  Bun.serve({
    port: 8799,
    async fetch(request) {
      const path = new URL(request.url).pathname;
      if (path === "/reset") {
        ana = await seated();
        return new Response();
      }
      const body = request.method === "GET" ? undefined : await request.json();
      return ana(request.method, path.replace("/v1/training", ""), body);
    },
  });
  console.log("Ready to record on 8799");
}

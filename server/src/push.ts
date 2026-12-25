import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname } from "node:path";
import { importPKCS8, SignJWT } from "jose";
import type { Config } from "./config";

/** Plenty for one person's phones. The oldest goes first. */
const MAX_PHONES = 20;
const SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

/** Sends notifications to the phones that registered, through Firebase Cloud Messaging. */
export class Push {
  /** Firebase's address for each phone, and whose it is. Kept in a file, so a restart does not lose them. */
  private readonly phones: Map<string, string>;

  constructor(private readonly config: Config) {
    this.phones = new Map(this.load());
  }

  get on() {
    return this.config.FCM_SERVICE_ACCOUNT !== undefined;
  }

  register(token: string, person: string) {
    this.phones.delete(token);
    this.phones.set(token, person);
    for (const oldest of this.phones.keys()) {
      if (this.phones.size <= MAX_PHONES) break;
      this.phones.delete(oldest);
    }
    this.save();
  }

  /** Drops the phones of somebody who erased everything. */
  forget(person: string) {
    for (const [token, whose] of [...this.phones]) if (whose === person) this.phones.delete(token);
    this.save();
  }

  /** @param to one person, or everybody. */
  async send(title: string, body: string, to?: string): Promise<{ sent: number; failed: number }> {
    if (!this.on) return { sent: 0, failed: 0 };
    const account = this.config.FCM_SERVICE_ACCOUNT!;
    const bearer = await this.accessToken();
    let sent = 0;
    let failed = 0;
    for (const [token, person] of [...this.phones]) {
      if (to !== undefined && person !== to) continue;
      const answer = await fetch(`${this.config.FCM_URL}/v1/projects/${account.project_id}/messages:send`, {
        method: "POST",
        headers: { authorization: `Bearer ${bearer}`, "content-type": "application/json" },
        body: JSON.stringify({
          // The app makes the channel, see `Notices.kt`.
          message: { token, notification: { title, body }, android: { priority: "high", notification: { channel_id: "push" } } },
        }),
      });
      await answer.body?.cancel();
      if (answer.ok) sent++;
      else {
        failed++;
        console.error(`fcm send ${answer.status}`);
        // The app was uninstalled or Firebase gave it a new address.
        if (answer.status === 404) this.phones.delete(token);
      }
    }
    this.save();
    return { sent, failed };
  }

  private async accessToken(): Promise<string> {
    const account = this.config.FCM_SERVICE_ACCOUNT!;
    const assertion = await new SignJWT({ scope: SCOPE })
      .setProtectedHeader({ alg: "RS256" })
      .setIssuer(account.client_email)
      .setAudience(account.token_uri)
      .setIssuedAt()
      .setExpirationTime("10m")
      .sign(await importPKCS8(account.private_key, "RS256"));
    const answer = await fetch(account.token_uri, {
      method: "POST",
      body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
    });
    if (!answer.ok) throw new Error(`fcm auth ${answer.status}`);
    return ((await answer.json()) as { access_token: string }).access_token;
  }

  private load(): [string, string][] {
    try {
      return JSON.parse(readFileSync(this.config.PUSH_FILE, "utf8"));
    } catch {
      return [];
    }
  }

  private save() {
    mkdirSync(dirname(this.config.PUSH_FILE), { recursive: true });
    writeFileSync(this.config.PUSH_FILE, JSON.stringify([...this.phones]));
  }
}

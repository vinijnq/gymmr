import { createRemoteJWKSet, jwtVerify, SignJWT } from "jose";
import type { Config } from "./config";

const LIFETIME = "90d";
const googleKeys = createRemoteJWKSet(new URL("https://www.googleapis.com/oauth2/v3/certs"));

/** Turns a Google ID token into a token of our own, so the phone does not need Google on every call. */
export class Sessions {
  private readonly secret: Uint8Array;

  constructor(private readonly config: Config, private readonly keys: Parameters<typeof jwtVerify>[1] = googleKeys) {
    this.secret = new TextEncoder().encode(config.SESSION_SECRET);
  }

  async fromGoogle(idToken: string): Promise<string | null> {
    if (!this.config.GOOGLE_WEB_CLIENT_ID) return null;
    try {
      const { payload } = await jwtVerify(idToken, this.keys as ReturnType<typeof createRemoteJWKSet>, {
        issuer: ["https://accounts.google.com", "accounts.google.com"],
        audience: this.config.GOOGLE_WEB_CLIENT_ID,
      });
      const email = typeof payload.email === "string" ? payload.email.toLowerCase() : "";
      if (!payload.sub || payload.email_verified !== true || !this.config.ALLOWED_EMAILS.has(email)) return null;
      return this.issue(`google:${payload.sub}`, email);
    } catch {
      return null;
    }
  }

  /** The way in without Google. It closes for good once a list of accounts exists. */
  dev(): Promise<string> | null {
    return this.openToDev ? this.issue("dev") : null;
  }

  private get openToDev(): boolean {
    return this.config.DEV_LOGIN && this.config.ALLOWED_EMAILS.size === 0;
  }

  private issue(person: string, email?: string): Promise<string> {
    return new SignJWT({ email }).setProtectedHeader({ alg: "HS256" }).setSubject(person).setExpirationTime(LIFETIME).sign(this.secret);
  }

  /** Who a token belongs to, or null if it is not one of ours or the account is no longer on the list. */
  async person(token: string): Promise<string | null> {
    try {
      const { sub, email } = (await jwtVerify(token, this.secret, { algorithms: ["HS256"] })).payload;
      if (sub === "dev") return this.openToDev ? sub : null;
      return sub && typeof email === "string" && this.config.ALLOWED_EMAILS.has(email) ? sub : null;
    } catch {
      return null;
    }
  }
}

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
      return payload.sub ? this.issue(`google:${payload.sub}`) : null;
    } catch {
      return null;
    }
  }

  issue(person: string): Promise<string> {
    return new SignJWT().setProtectedHeader({ alg: "HS256" }).setSubject(person).setExpirationTime(LIFETIME).sign(this.secret);
  }

  /** Who a token belongs to, or null if it is not one of ours. */
  async person(token: string): Promise<string | null> {
    try {
      return (await jwtVerify(token, this.secret, { algorithms: ["HS256"] })).payload.sub ?? null;
    } catch {
      return null;
    }
  }
}

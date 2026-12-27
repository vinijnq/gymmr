import { createRemoteJWKSet, jwtVerify, SignJWT } from "jose";
import type { Config } from "./config";
import type { Who } from "./accounts";

const LIFETIME = "90d";
const googleKeys = createRemoteJWKSet(new URL("https://www.googleapis.com/oauth2/v3/certs"));

/**
 * Turns a Google ID token into a token of our own, so the phone does not need Google on every call. It only says who
 * somebody is. What they may open is up to `Access`, and has to be asked every time.
 */
export class Sessions {
  private readonly secret: Uint8Array;

  constructor(private readonly config: Config, private readonly keys: Parameters<typeof jwtVerify>[1] = googleKeys) {
    this.secret = new TextEncoder().encode(config.SESSION_SECRET);
  }

  /** Who Google says it is. With a [nonce], only if the token was made for the page that got it. */
  async google(idToken: string, nonce?: string): Promise<Who | null> {
    if (!this.config.GOOGLE_WEB_CLIENT_ID) return null;
    try {
      const { payload } = await jwtVerify(idToken, this.keys as ReturnType<typeof createRemoteJWKSet>, {
        issuer: ["https://accounts.google.com", "accounts.google.com"],
        audience: this.config.GOOGLE_WEB_CLIENT_ID,
      });
      const email = typeof payload.email === "string" ? payload.email.toLowerCase() : "";
      if (!payload.sub || !email || payload.email_verified !== true || (nonce !== undefined && payload.nonce !== nonce)) return null;
      return { person: `google:${payload.sub}`, email };
    } catch {
      return null;
    }
  }

  issue({ person, email }: Who): Promise<string> {
    return new SignJWT({ email }).setProtectedHeader({ alg: "HS256" }).setSubject(person).setExpirationTime(LIFETIME).sign(this.secret);
  }

  /** Who a token belongs to, or null if it is not one of ours. */
  async read(token: string): Promise<Who | null> {
    try {
      const { sub, email } = (await jwtVerify(token, this.secret, { algorithms: ["HS256"] })).payload;
      return sub?.startsWith("google:") && typeof email === "string" ? { person: sub, email } : null;
    } catch {
      return null;
    }
  }
}

import { SignJWT } from "jose";

export const testAccount = { SESSION_SECRET: "x".repeat(32), ALLOWED_EMAILS: "ana@example.com" };

export function testToken() {
  return new SignJWT({ email: testAccount.ALLOWED_EMAILS }).setProtectedHeader({ alg: "HS256" })
    .setSubject("google:ana").setExpirationTime("1h").sign(new TextEncoder().encode(testAccount.SESSION_SECRET));
}

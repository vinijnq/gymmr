import { ask } from "./api";

/** Goes to Google, which comes back to `/entrar` with who it is after the `#`. No script of theirs runs on our pages. */
export async function toGoogle(signup: boolean) {
  const { clientId, nonce } = await ask<{ clientId: string; nonce: string }>("/login");
  if (!clientId) throw new Error("no client");
  location.assign(
    `https://accounts.google.com/o/oauth2/v2/auth?${new URLSearchParams({
      client_id: clientId, response_type: "id_token", redirect_uri: `${location.origin}/entrar`, scope: "openid email profile",
      nonce, state: signup ? "cadastro" : "entrar", prompt: "select_account", hl: "pt-BR",
    })}`,
  );
}

/** What Google brought back, if this is somebody coming from there. It leaves the address right away. */
export function fromGoogle(): { credential: string | null; signup: boolean } | null {
  const said = new URLSearchParams(location.hash.slice(1));
  if (!said.has("id_token") && !said.has("error")) return null;
  history.replaceState(null, "", location.pathname);
  return { credential: said.get("id_token"), signup: said.get("state") === "cadastro" };
}

/**
 * The button as Google draws it, from https://developers.google.com/identity/branding-guidelines: these colors, the
 * proportions of the 40 px one and the logo untouched.
 */
export function GoogleButton({ busy, onClick }: { busy: boolean; onClick: () => void }) {
  return (
    <button className="google" aria-disabled={busy} onClick={() => !busy && onClick()}>
      <svg viewBox="0 0 48 48" aria-hidden="true">
        <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
        <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
        <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
        <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
      </svg>
      {busy ? "Abrindo o Google" : "Continuar com o Google"}
    </button>
  );
}

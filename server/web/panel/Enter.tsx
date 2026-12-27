import { useEffect, useRef, useState } from "react";
import { Mark } from "../Mark";
import { ask, Refused } from "./api";

type Google = {
  accounts: {
    id: {
      initialize: (options: { client_id: string; nonce: string; ux_mode: "popup"; callback: (answer: { credential: string }) => void }) => void;
      renderButton: (place: HTMLElement, options: Record<string, string | number>) => void;
    };
  };
};
declare global {
  interface Window {
    google?: Google;
  }
}

let script: Promise<Google> | undefined;
function load(): Promise<Google> {
  script ??= new Promise((resolve, reject) => {
    const tag = document.createElement("script");
    tag.src = "https://accounts.google.com/gsi/client";
    tag.onload = () => (window.google ? resolve(window.google) : reject(new Error("no google")));
    tag.onerror = () => reject(new Error("blocked"));
    document.head.append(tag);
  });
  return script;
}

const troubles = {
  setup: "O login ainda não foi configurado neste servidor.",
  google: "O botão do Google não carregou. Confira a internet ou algum bloqueador e recarregue a página.",
  denied: "Esta conta do Google não tem acesso. Confira se entrou com o mesmo e-mail que foi cadastrado.",
  failed: "Não deu para entrar. Tente de novo.",
};

export function Enter() {
  const place = useRef<HTMLDivElement>(null);
  const [trouble, setTrouble] = useState<keyof typeof troubles>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let gone = false;
    async function start() {
      const { clientId, nonce } = await ask<{ clientId: string; nonce: string }>("/login");
      if (gone) return;
      if (!clientId) return setTrouble("setup");
      const google = await load();
      if (gone || !place.current) return;
      google.accounts.id.initialize({ client_id: clientId, nonce, ux_mode: "popup", callback: ({ credential }) => void enter(credential) });
      place.current.replaceChildren();
      google.accounts.id.renderButton(place.current, { type: "standard", theme: "filled_black", size: "large", text: "signin_with", shape: "rectangular", width: 320, locale: "pt-BR" });
    }
    async function enter(credential: string) {
      setBusy(true);
      setTrouble(undefined);
      try {
        await ask("/login", "POST", { credential });
        location.replace("/painel");
      } catch (error) {
        setBusy(false);
        setTrouble(error instanceof Refused && error.reason === "no_access" ? "denied" : "failed");
        // Each answer from Google is only good once.
        await start().catch(() => setTrouble("google"));
      }
    }
    ask("/me").then(
      () => location.replace("/painel"),
      () => start().catch(() => !gone && setTrouble("google")),
    );
    return () => {
      gone = true;
    };
  }, []);

  return (
    <main className="enter">
      <section>
        <a className="brand" href="/" aria-label="gymmr, início">
          <Mark />
          gymmr
        </a>
        <div>
          <h1>Entrar</h1>
          <p>Use a sua conta do Google, com o e-mail que foi cadastrado. O site abre o painel que é seu.</p>
          <div className="google" ref={place} aria-busy={busy} />
          <p role="alert" className="trouble">
            {trouble && troubles[trouble]}
          </p>
        </div>
        <dl>
          <dt>É aluno?</dt>
          <dd>Quem libera o seu e-mail é a academia.</dd>
          <dt>Tem uma academia?</dt>
          <dd>
            <a className="link" href="/">
              Peça o app para ela
            </a>
          </dd>
        </dl>
      </section>
      <div className="photo-side" aria-hidden="true">
        <img src="/assets/hero.webp" alt="" />
        <i className="tint" />
      </div>
    </main>
  );
}

import { Consent, Permissions } from "./Consent";
import { type ReactNode, useEffect, useState } from "react";
import { Mark } from "../Mark";
import { money } from "../Price";
import { ask, type Me } from "./api";
import { device, download } from "./Download";
import { Erase } from "./Erase";
import { fromGoogle, GoogleButton, toGoogle } from "./Google";

const titles = { entrar: "Entrar", cadastro: "Criar conta", plano: "Plano", app: "Baixar o app" };
type View = keyof typeof titles;
const asked = () => (Object.keys(titles) as View[]).find((view) => location.pathname.startsWith("/" + view)) ?? "entrar";

/** Whether the app sent them here, which it says when it opens one of these pages. They have it already, and go back to it. */
const BACK = "from-app";
if (new URLSearchParams(location.search).get("de") === "app") sessionStorage.setItem(BACK, "yes");

/**
 * Where somebody goes on to, from what the server says of them. Null is the panel.
 *
 * @param on they are signing up. Whoever owns a gym has a panel without that, and only gets here if they want to train too.
 */
function next(me: Me, on: boolean): View | null {
  if (!me.legal.accepted && (on || (me.account && !me.admin && !me.gyms.length))) return "cadastro";
  if (me.admin || me.state === "ok" || (me.gyms.length && !on)) return null;
  return me.state === "no_account" ? "cadastro" : "plano";
}

/** Signing in, signing up, choosing the plan and getting the app: one place that somebody walks through, and the only way to the panel. */
export function Door() {
  const [view, setView] = useState<View>(asked);
  /** Nothing until the server says, and `null` for whoever is not in. */
  const [me, setMe] = useState<Me | null>();
  const [busy, setBusy] = useState(false);
  const [trouble, setTrouble] = useState<string>();

  useEffect(() => {
    document.title = `${titles[view]} | gymmr`;
    if (location.pathname + location.search !== `/${view}`) history.replaceState(null, "", `/${view}`);
  }, [view]);

  function go(to: Me, fresh = false) {
    const place = next(to, fresh || asked() !== "entrar");
    // Whoever has just signed up on a gym's list still says whether it is theirs, and then hears that it is all done.
    const pending = to.account && to.state === "ok" && to.memberships.some(({ joined }) => !joined);
    if (place) setView(place);
    else if (fresh && pending) setView("plano");
    else if (fresh && to.account && !to.admin) setView("app");
    else return location.replace("/painel");
    setMe(to);
  }

  /** Something the person asked for. What the server knows of them comes again after it. */
  async function run(act: () => Promise<unknown>, failure: string, fresh = true) {
    setBusy(true);
    setTrouble(undefined);
    try {
      await act();
      go(await ask<Me>("/me"), fresh);
    } catch {
      setTrouble(failure);
    }
    setBusy(false);
  }

  useEffect(() => {
    const back = fromGoogle();
    if (back) {
      setMe(null);
      if (back.signup) setView("cadastro");
      if (!back.credential) return setTrouble("O login foi cancelado. Dá para tentar de novo.");
      void run(() => ask("/login", "POST", { credential: back.credential }), "Não foi possível entrar. Tente novamente.", back.signup);
      return;
    }
    // Anybody may open this one, like a phone that got here from the code on a computer.
    if (asked() === "app") {
      ask<Me>("/me").then(setMe, () => setMe(null));
      return;
    }
    // Only who is not in is asked to come in, so nobody sees the button for nothing.
    ask<Me>("/me").then((to) => go(to), () => {
      setMe(null);
      setView(asked() === "cadastro" ? "cadastro" : "entrar");
    });
    // Coming back from Google with the browser's own button shows the page as it was left.
    const shown = (event: PageTransitionEvent) => event.persisted && setBusy(false);
    addEventListener("pageshow", shown);
    return () => removeEventListener("pageshow", shown);
  }, []);

  const google = (signup: boolean) => {
    setBusy(true);
    setTrouble(undefined);
    toGoogle(signup).catch(() => {
      setBusy(false);
      setTrouble("Não foi possível abrir o login. Verifique a conexão e tente novamente.");
    });
  };
  const pending = view === "plano" ? me?.memberships.find(({ joined }) => !joined) : undefined;
  const plan = me?.plans[0];
  const answer = (mine: boolean) => run(() => ask(`/mine/gyms/${pending!.gym}`, "PUT", { mine }), "Não foi possível salvar. Tente novamente.");

  if (view === "cadastro" && me) {
    return <main className="consent-page">
      <Leave me={me} />
      <Consent key={me.legal.version} me={me} busy={busy} trouble={trouble} submit={() => void run(() => ask("/account", "POST", {
        version: me.legal.version, terms: true, health: true, ai: true,
      }), "Não foi possível salvar. Atualize a página e tente novamente.")} />
    </main>;
  }

  let words: ReactNode, action: ReactNode, small: ReactNode;
  if (view === "entrar") {
    words = <h1>Bora treinar</h1>;
    action = me === null && <GoogleButton busy={busy} onClick={() => google(false)} />;
    small = (
      <>
        Primeira vez aqui?{" "}
        <button className="link" onClick={() => setView("cadastro")}>
          Criar conta
        </button>
      </>
    );
  } else if (view === "cadastro") {
    words = <h1>Crie sua conta</h1>;
    action = me === null && <GoogleButton busy={busy} onClick={() => google(true)} />;
    small = (
      <>
        Já tem conta?{" "}
        <button className="link" onClick={() => setView("entrar")}>
          Entrar
        </button>
      </>
    );
  } else if (view === "app") {
    const ready = me?.state === "ok";
    const back = ready && sessionStorage.getItem(BACK) !== null;
    words = (
      <>
        <h1>{ready ? "Tudo pronto" : "Baixe o app"}</h1>
        {ready && device !== "apple" && (
          <p>
            {back ? "Volte ao app para continuar com" : "No app, entre com"} <b>{me.email}</b>.
          </p>
        )}
      </>
    );
    action = back || device === "apple" ? ready && <Panel /> : download.act;
    small = !back && download.hint;
  } else if (pending) {
    words = (
      <>
        <h1 className={pending.name.length > 26 ? "long" : undefined}>{pending.name}</h1>
        <p>A academia cadastrou seu e-mail e vai pagar pelo plano. Você treina lá?</p>
      </>
    );
    action = (
      <button className="button" disabled={busy} onClick={() => void answer(true)}>
        Treino lá
      </button>
    );
    small = (
      <button className="link" disabled={busy} onClick={() => void answer(false)}>
        Não é a minha academia
      </button>
    );
  } else if (me && plan) {
    words = (
      <>
        <h1>
          {money(plan.cents)} <span>por mês</span>
        </h1>
        <p>Treino, dieta e coach de IA, em qualquer academia.</p>
      </>
    );
    action = (
      <button className="button" disabled={busy} onClick={() => void run(() => ask("/account/plan", "PUT", { plan: plan.id }), "Não foi possível salvar o plano. Tente novamente.")}>
        Escolher este plano
      </button>
    );
    small = "Nada é cobrado agora.";
  }

  return (
    <main className="door" data-view={pending ? "academia" : view}>
      <div className="scene" aria-hidden="true">
        <div>
          <img src="/assets/low.webp" alt="" fetchPriority="high" />
          <i className="tint" />
        </div>
      </div>
      <header>
        <a className="brand" href="/" aria-label="gymmr, início">
          <Mark />
          gymmr
        </a>
        {me && (view !== "app" ? <Leave me={me} /> : me.state === "ok" && <nav aria-label="Conta"><a className="link" href="/painel">Meu painel</a></nav>)}
      </header>
      {/* The key starts the words over when the place changes. */}
      <div className="words" key={view + (pending?.gym ?? "")}>
        {words}
      </div>
      <div className="act">
        <p role="alert">{trouble}</p>
        {me && view === "plano" && <Permissions me={me} />}
        {action || <div className="button-place" />}
        <p className="hint">{small}</p>
      </div>
    </main>
  );
}

const Panel = () => (
  <a className="button" href="/painel">
    Ver meu painel
  </a>
);

/** The way out for whoever came in with the wrong account, or wants nothing kept. */
function Leave({ me }: { me: Me }) {
  return (
    <nav aria-label="Conta">
      {(me.kept || me.account) && <Erase word="Apagar conta" />}
      <button className="link" onClick={() => void ask("/logout", "POST").finally(() => location.replace("/entrar"))}>
        Sair
      </button>
    </nav>
  );
}

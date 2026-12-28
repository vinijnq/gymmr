import { useEffect, useState } from "react";
import { Mark } from "../Mark";
import { Accounts, Contacts, Gyms } from "./Admin";
import { ask, type Me, useAsk } from "./api";
import { Mine } from "./Mine";
import { Owner } from "./Owner";
import { Loading } from "./parts";

const here = () => location.hash.replace(/^#\/?/, "");

/** The places an account may go. The server decides again on every request, so this is only what to show. */
function placesOf(me: Me) {
  return [
    ...(me.admin ? [["academias", "Academias"], ["contas", "Contas"], ["contatos", "Contatos"]] : []),
    ...me.gyms.map(({ id, name }) => [`academia/${id}`, name]),
    ...(me.state === "ok" ? [["treino", "Meu treino"]] : []),
  ] as [string, string][];
}

export function Panel() {
  const { data: me, failed, again } = useAsk<Me>("/me");
  const [path, setPath] = useState(here);
  const [stuck, setStuck] = useState(false);
  useEffect(() => {
    const moved = () => {
      setPath(here());
      scrollTo(0, 0);
    };
    addEventListener("hashchange", moved);
    return () => removeEventListener("hashchange", moved);
  }, []);
  async function leave() {
    try {
      await ask("/logout", "POST");
      location.replace("/entrar");
    } catch {
      setStuck(true);
    }
  }
  const places = me ? placesOf(me) : [];
  // With nowhere to go in here, something is missing, and that page knows what.
  useEffect(() => {
    if (me?.account && !me.legal.accepted && !me.admin && !me.gyms.length) return location.replace("/cadastro");
    if (me && !places.length) location.replace(me.account ? "/plano" : "/cadastro");
  }, [me]);
  const [place] = places.find(([id]) => id === path) ?? places[0] ?? [""];
  return (
    <div className="panel">
      <header className="top">
        <a className="brand" href="/" aria-label="gymmr, início">
          <Mark />
          gymmr
        </a>
        <nav aria-label="Painel">
          {me && !me.legal.accepted && <a href="/cadastro">Ativar treinos</a>}
          {places.map(([id, label]) => (
            <a key={id} href={`#/${id}`} aria-current={id === place ? "page" : undefined}>
              {label}
            </a>
          ))}
        </nav>
        <div className="account">
          <span>{stuck ? "Não deu para sair. Tente de novo." : me?.email}</span>
          <button className="link" onClick={() => void leave()}>
            Sair
          </button>
        </div>
      </header>
      <main>
        {!me ? <Loading failed={failed} again={again} />
        : place === "academias" ? <Gyms changed={again} />
        : place === "contas" ? <Accounts />
        : place === "contatos" ? <Contacts />
        : place === "treino" ? <Mine me={me} changed={again} />
        : place.startsWith("academia/") ? <Owner key={place} id={place.slice("academia/".length)} />
        : <Loading failed={false} again={again} />}
      </main>
    </div>
  );
}

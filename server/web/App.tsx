import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Contact } from "./Contact";
import { Home } from "./Home";
import { Room } from "./Room";
import { Students } from "./Students";
import type { Page } from "./pages";
import { cleanName, type Gym, GymContext, isColor, newGym, wallStyle } from "./theme";

const KEY = "gymmr.site.academia";

function remember({ name, color }: Gym) {
  try {
    // The logo stays in this tab.
    localStorage.setItem(KEY, JSON.stringify({ name, color }));
  } catch {
    /* Storage may be unavailable. */
  }
}

/** What the gym looks like comes from a shared link first, and from the last visit after that. */
function remembered(): Partial<Gym> {
  const link = new URLSearchParams(location.search);
  let saved: Partial<Gym> = {};
  try {
    saved = JSON.parse(localStorage.getItem(KEY) ?? "{}") ?? {};
  } catch {
    /* The page also works without browser storage. */
  }
  const name = link.get("academia") ?? saved.name;
  const color = link.has("cor") ? "#" + link.get("cor") : saved.color;
  return {
    ...(typeof name === "string" && { name: cleanName(name) }),
    ...(typeof color === "string" && isColor(color) && { color: color.toLowerCase() }),
  };
}

export function App({ page }: { page: Page }) {
  const [gym, setGym] = useState(newGym);
  const [asking, setAsking] = useState(false);
  useEffect(() => {
    const found = { ...newGym, ...remembered() };
    setGym(found);
    // The other pages keep the gym of a shared link.
    if (location.search) remember(found);
  }, []);
  const value = useMemo(
    () => ({
      gym,
      change(next: Partial<Gym>) {
        const all = { ...gym, ...next };
        setGym(all);
        remember(all);
      },
    }),
    [gym],
  );
  const ask = () => setAsking(true);
  return (
    <GymContext value={value}>
      <div className={"site " + page} style={wallStyle(gym.color)}>
        {page === "index" && <Home ask={ask} header={<Header page={page} ask={ask} />} />}
        {page === "sala" && <Room ask={ask} header={<Header page={page} ask={ask} />} />}
        {page === "alunos" && <Students ask={ask} header={<Header page={page} ask={ask} />} />}
        {asking && <Contact student={page === "alunos"} close={() => setAsking(false)} />}
      </div>
    </GymContext>
  );
}

export function Mark() {
  return (
    <svg viewBox="0 0 13 13" className="mark" aria-hidden="true">
      <path fill="currentColor" d="M13 0v13H0V8h4V4h5V0z" />
      <path className="spark" d="M0 0h4v4H0z" />
    </svg>
  );
}

const links: [Page, string, string][] = [
  ["index", "/", "Academias"],
  ["sala", "/sala", "Monta a sala"],
  ["alunos", "/alunos", "Pra quem treina"],
];

function Links({ page }: { page?: Page }): ReactNode {
  return links.map(([id, path, label]) => (
    <a key={id} href={path} aria-current={id === page ? "page" : undefined}>
      {label}
    </a>
  ));
}

function Header({ page, ask }: { page: Page; ask: () => void }) {
  return (
    <header className="top">
      <a className="brand" href="/" aria-label="gymmr, início">
        <Mark />
        gymmr
      </a>
      <nav aria-label="Páginas">
        <Links page={page} />
      </nav>
      <button className="button small" onClick={ask}>
        {page === "alunos" ? "Pedir acesso" : "Quero o app"}
      </button>
    </header>
  );
}

export function Footer({ children }: { children?: ReactNode }) {
  return (
    <footer>
      <a className="brand" href="/" aria-label="gymmr, início">
        <Mark />
        gymmr
      </a>
      <nav aria-label="Rodapé">
        <Links />
      </nav>
      {children}
    </footer>
  );
}

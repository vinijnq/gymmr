import { useRef, useState } from "react";
import { linkTo } from "./look";
import { readLogo, Refused } from "./picture";
import { cleanName, colors, isColor, NAME_LENGTH, newGym, useGym } from "./theme";

export const useNote = () => useState("");

/** The name and the color of the gym in one field, its logo, and the way to the rest. */
export function Identity() {
  const { gym, change, gone } = useGym();
  return (
    <div className="identity">
      <div className="field">
        <label>
          <span>Nome da academia</span>
          <input
            value={gym.name}
            maxLength={NAME_LENGTH}
            placeholder="Digite aqui"
            autoComplete="organization"
            spellCheck={false}
            enterKeyHint="done"
            onChange={(event) => change({ name: cleanName(event.target.value) })}
            onKeyDown={(event) => event.key === "Enter" && event.currentTarget.blur()}
          />
        </label>
        <Colors />
      </div>
      <div className="extras">
        <LogoButton />
        <a className="link" href="#personalizar">
          Personalizar mais
        </a>
        {gone && <p role="status">Esse link expirou. Dá para montar a prévia de novo aqui.</p>}
      </div>
    </div>
  );
}

export function Colors() {
  const { gym, change } = useGym();
  const own = gym.logo?.color;
  const ready = [...(own ? [["Cor do logo", own]] : []), ...colors] as [string, string][];
  const custom = !ready.some(([, color]) => color === gym.color);
  return (
    <div className="colors" role="group" aria-label="Cor da academia">
      {ready.map(([label, color]) => (
        <button key={label} aria-label={label} title={label} aria-pressed={color === gym.color} style={{ color }} onClick={() => change({ color })} />
      ))}
      <label className={custom ? "custom on" : "custom"} style={custom ? { color: gym.color } : undefined}>
        <span className="hidden">Outra cor</span>
        <input type="color" value={gym.color} onChange={(event) => isColor(event.target.value) && change({ color: event.target.value.toLowerCase() })} />
      </label>
    </div>
  );
}

export function LogoButton({ onPick }: { onPick?: () => void }) {
  const { gym, change } = useGym();
  const file = useRef<HTMLInputElement>(null);
  const [note, setNote] = useNote();
  async function pick(chosen: File) {
    setNote("");
    try {
      const logo = await readLogo(chosen);
      // The color of the logo is taken only by a gym that has not chosen one.
      const undecided = gym.color === newGym.color || gym.color === gym.logo?.color;
      change({ logo, ...(logo.color && undecided && { color: logo.color }) });
      onPick?.();
    } catch (problem) {
      setNote(problem instanceof Refused ? problem.message : "Não deu para abrir essa imagem. Tente outra.");
    }
  }
  return (
    <>
      <input
        hidden
        ref={file}
        type="file"
        accept="image/png,image/jpeg,image/webp"
        onChange={(event) => {
          const chosen = event.target.files?.[0];
          if (chosen) void pick(chosen);
          event.target.value = "";
        }}
      />
      <button className="link" onClick={() => file.current?.click()}>
        {gym.logo ? "Trocar o logo" : "Usar meu logo"}
      </button>
      {gym.logo && (
        <button
          className="link"
          onClick={() => {
            setNote("");
            change({ logo: null });
          }}
        >
          Tirar
        </button>
      )}
      <p role="status" className="aside">
        {note}
      </p>
    </>
  );
}

/** Copies the link and shows it, to open it before it is sent or to copy it by hand where the browser does not let the page do it. */
export function ShareButton({ className }: { className: string }) {
  const { gym } = useGym();
  const [state, setState] = useState<{ is: "ready" | "busy" | "copied" | "failed" | "full" | "shown"; of?: typeof gym; link?: string }>({ is: "ready" });
  // What was said about a link is no longer true once the gym changes.
  const is = state.of === gym || state.is === "busy" ? state.is : "ready";
  async function share() {
    setState({ is: "busy", of: gym });
    const link = linkTo(gym);
    try {
      // Safari only lets a page copy right after a touch, so it is given the promise and not what comes out of it.
      if (typeof ClipboardItem === "function" && navigator.clipboard?.write) {
        await navigator.clipboard.write([new ClipboardItem({ "text/plain": link.then((text) => new Blob([text], { type: "text/plain" })) })]);
      } else await navigator.clipboard.writeText(await link);
      setState({ is: "copied", of: gym, link: await link });
    } catch {
      try {
        const text = await link;
        const copied = await navigator.clipboard.writeText(text).then(() => true, () => false);
        setState({ is: copied ? "copied" : "shown", of: gym, link: text });
      } catch (problem) {
        setState({ is: (problem as Error).message === "429" ? "full" : "failed", of: gym });
      }
    }
  }
  return (
    <>
      <button className={className} disabled={is === "busy"} onClick={() => void share()}>
        {is === "busy" ? "Criando o link…" : is === "copied" ? "Link copiado" : "Copiar link da prévia"}
      </button>
      <p role="status" className="aside strong">
        {is === "copied" && "Pronto. É só colar onde quiser enviar."}
        {is === "shown" && "O link está pronto. Copie daqui:"}
        {is === "failed" && "Não deu para criar o link. Confira a internet e tente de novo."}
        {is === "full" && "Muitos links foram criados hoje. Tente de novo amanhã."}
      </p>
      {(is === "copied" || is === "shown") && (
        <a className="aside made" href={state.link} target="_blank" rel="noopener">
          {state.link}
        </a>
      )}
    </>
  );
}

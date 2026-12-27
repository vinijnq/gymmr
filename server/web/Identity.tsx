import { useRef, useState } from "react";
import { cleanName, colors, isColor, NAME_LENGTH, useGym } from "./theme";

/** The name, the color and the logo of the gym, in one field. */
export function Identity() {
  const { gym, change } = useGym();
  const file = useRef<HTMLInputElement>(null);
  const [note, setNote] = useState("");
  const custom = !colors.some(([, color]) => color === gym.color);

  async function pick(chosen: File) {
    setNote("");
    if (!/^image\/(png|jpeg|webp)$/.test(chosen.type) || chosen.size > 5 * 1024 * 1024) {
      setNote("Use uma imagem PNG, JPG ou WebP de até 5 MB.");
      return;
    }
    const image = new Image();
    image.src = URL.createObjectURL(chosen);
    try {
      await image.decode();
      if (gym.logo) URL.revokeObjectURL(gym.logo);
      change({ logo: image.src });
      setNote("O logo aparece no celular e fica só neste navegador.");
    } catch {
      URL.revokeObjectURL(image.src);
      setNote("Não deu para abrir essa imagem. Tente outra.");
    }
  }
  async function share() {
    const link = new URL("/academias", location.href);
    link.search = new URLSearchParams({ academia: gym.name.trim(), cor: gym.color.slice(1) }).toString();
    try {
      await navigator.clipboard.writeText(link.href);
      setNote("Link copiado. Ele abre com esse nome e essa cor.");
    } catch {
      setNote(link.href);
    }
  }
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
        <div className="colors" role="group" aria-label="Cor da academia">
          {colors.map(([label, color]) => (
            <button key={color} aria-label={label} aria-pressed={color === gym.color} style={{ color }} onClick={() => change({ color })} />
          ))}
          <label className={custom ? "custom on" : "custom"} style={custom ? { color: gym.color } : undefined}>
            <span className="hidden">Outra cor</span>
            <input
              type="color"
              value={gym.color}
              onChange={(event) => isColor(event.target.value) && change({ color: event.target.value.toLowerCase() })}
            />
          </label>
        </div>
      </div>
      <div className="extras">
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
        <button
          className="link"
          onClick={() => {
            setNote("");
            if (gym.logo) {
              URL.revokeObjectURL(gym.logo);
              change({ logo: "" });
            } else file.current?.click();
          }}
        >
          {gym.logo ? "Tirar o logo" : "Usar meu logo"}
        </button>
        {gym.name.trim() && (
          <button className="link" onClick={() => void share()}>
            Copiar link com esse nome
          </button>
        )}
        <p role="status">{note}</p>
      </div>
    </div>
  );
}

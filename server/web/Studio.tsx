import { useRef, useState, type ReactNode } from "react";
import { Colors, LogoButton, ShareButton, useNote } from "./Identity";
import { hasPictures, KEPT_DAYS } from "./look";
import { Launch, type Moment } from "./phone/Launch";
import { Phone } from "./phone/Phone";
import { possible } from "./equipment";
import { readPhoto, Refused } from "./picture";
import { cleanName, COACH_LENGTH, covers, type Cover, initials, PHRASE_LENGTH, useGym } from "./theme";

const names: Record<Cover, string> = { sala: "Sala", cor: "Cor lisa", foto: "Sua foto", ilustracao: "Ilustração" };
const moments: [Moment, string][] = [["home", "Celular"], ["opening", "Abertura"], ["app", "App"]];

/** Everything else that makes the app look like it belongs to the gym, next to a phone that shows each choice at once. */
export function Studio() {
  const { gym, change } = useGym();
  const [shown, setShown] = useState<{ moment: Moment; opened: boolean }>({ moment: "home", opened: false });
  const file = useRef<HTMLInputElement>(null);
  const [note, setNote] = useNote();
  const show = (moment: Moment) => setShown({ moment, opened: false });

  async function pick(chosen: File) {
    setNote("");
    try {
      change({ photo: await readPhoto(chosen), cover: "foto" });
      show("app");
    } catch (problem) {
      setNote(problem instanceof Refused ? problem.message : "Não deu para abrir essa imagem. Tente outra.");
    }
  }
  function cover(one: Cover) {
    if (one === "foto" && (!gym.photo || gym.cover === "foto")) return file.current?.click();
    change({ cover: one });
    show("app");
  }
  return (
    <section className="studio" id="personalizar">
      <h2>Personalize o app</h2>
      <figure>
        <Phone label={`O app ${gym.name.trim() || "da sua academia"} no celular do aluno`}>
          <Launch {...shown} go={(moment, opened) => setShown({ moment, opened })} />
        </Phone>
        <div className="moments" role="group" aria-label="O que o celular mostra">
          {moments.map(([moment, label]) => (
            <button key={moment} aria-pressed={moment === shown.moment} onClick={() => show(moment)}>
              {label}
            </button>
          ))}
        </div>
      </figure>
      <div className="choices">
        <Choice title="Cor">
          <Colors />
        </Choice>
        <Choice title="Logo">
          <LogoButton onPick={() => show("home")} />
        </Choice>
        <Choice title="Fundo">
          <div className="covers" role="group" aria-label="Fundo">
            {covers.map((one) => (
              <button key={one} aria-pressed={gym.cover === one} onClick={() => cover(one)}>
                <Sample of={one} />
                {names[one]}
              </button>
            ))}
          </div>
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
          <p className="aside" role="status">
            {note || (gym.cover === "foto" ? "Toque em “Sua foto” para trocar a imagem." : "")}
          </p>
        </Choice>
        <Choice title="Aparência">
          <div className="moments" role="group" aria-label="Aparência">
            {([[false, "Escura"], [true, "Clara"]] as const).map(([light, label]) => (
              <button
                key={label}
                aria-pressed={gym.light === light}
                onClick={() => {
                  change({ light });
                  show("app");
                }}
              >
                {label}
              </button>
            ))}
          </div>
        </Choice>
        <Choice title="Treinador">
          <Words label="Nome" value={gym.coach} most={COACH_LENGTH} example="Ex.: Bia" onFocus={() => show("app")} onChange={(coach) => change({ coach })} />
          <Words label="Frase" value={gym.phrase} most={PHRASE_LENGTH} example="Ex.: Bora, hoje é dia de peito." onFocus={() => show("home")} onChange={(phrase) => change({ phrase })} />
        </Choice>
        <Choice title="Aparelhos">
          <p>
            {gym.room ? `Os treinos usam o que você marcou na sua sala: ${possible(gym.room).length} exercícios possíveis.` : "Marque os aparelhos da academia para os treinos usarem só o que ela tem."}{" "}
            <a className="link" href="/sala">
              {gym.room ? "Editar a sala" : "Montar a sala"}
            </a>
          </p>
        </Choice>
        <div className="send">
          <ShareButton className="button" />
          <p className="aside">
            {hasPictures(gym)
              ? `O link abre com tudo isso. Para levar as imagens, elas são enviadas ao nosso servidor e apagadas após ${KEPT_DAYS} dias sem ninguém abrir o link.`
              : "O link abre com tudo isso em qualquer celular ou computador."}
          </p>
          <p className="aside">É uma demonstração. A versão personalizada é preparada depois de conversarmos com a academia.</p>
        </div>
      </div>
    </section>
  );
}

const Choice = ({ title, children }: { title: string; children: ReactNode }) => (
  <div className="choice">
    <h3>{title}</h3>
    <div>{children}</div>
  </div>
);

function Words({ label, value, most, example, onFocus, onChange }: { label: string; value: string; most: number; example: string; onFocus: () => void; onChange: (value: string) => void }) {
  return (
    <label className="words-of">
      <span>{label}</span>
      <input
        type="text"
        value={value}
        maxLength={most}
        placeholder={example}
        autoComplete="off"
        enterKeyHint="done"
        onFocus={onFocus}
        onChange={(event) => onChange(cleanName(event.target.value, most))}
        onKeyDown={(event) => event.key === "Enter" && event.currentTarget.blur()}
      />
    </label>
  );
}

/** What each background looks like, in small. */
function Sample({ of }: { of: Cover }) {
  const { gym } = useGym();
  if (of === "foto") return <span className="sample">{gym.photo ? <img src={gym.photo} alt="" /> : <i className="add" />}</span>;
  if (of === "cor") return <span className="sample flat">{initials(gym.name)}</span>;
  if (of === "sala")
    return (
      <span className="sample">
        <img src="/assets/low.webp" alt="" loading="lazy" />
        <i className="tint" style={{ maskImage: "url(/assets/low-tint.webp)" }} />
      </span>
    );
  return (
    <span className="sample hills">
      <svg viewBox="0 0 24 16" shapeRendering="crispEdges" aria-hidden="true">
        <path className="far" d="M0 9h2V8h3V7h4v1h3v1h3V8h4V7h3v1h2v8H0z" />
        <path className="sun" d="M14 3h4v1h1v3h-1v1h-4V7h-1V4h1z" />
        <path className="close" d="M0 12h4v-1h6v1h6v1h8v3H0z" />
      </svg>
    </span>
  );
}

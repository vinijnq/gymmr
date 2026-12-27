import { useMemo, useRef, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { drawRoom, crowd, dog, plant, promenade, type RoomName } from "./people";
import { number } from "./pen";
import { BrandedPhone, Phone } from "./Phone";
import { MOST, Total, useStudents } from "./Price";
import { Pixels, type Picture } from "./Pixels";
import { Sign } from "./Sign";
import { isColor, paint, useGym, walls } from "./theme";

const windows = Object.fromEntries(
  (["press", "pullup", "kitchen", "squat", "run", "sleep"] as const).map((room) => [
    room,
    ((w, h) => (pen, frame) => drawRoom(pen, room, frame, Math.floor(w / 2))) satisfies Picture,
  ]),
) as Record<RoomName, Picture>;

function Window({ room }: { room: RoomName }) {
  return (
    <div className="window">
      <Pixels picture={windows[room]} across={64} />
    </div>
  );
}

const street: Picture = (w, h) => (pen, frame) => {
  pen.pixels.fill(0);
  const ground = h - 22;
  promenade(pen, ground);
  // Between the door and the edge, so that neither goes missing on a phone.
  plant(pen, w * (w > 200 ? 0.35 : 0.13), ground + 3, frame);
  dog(pen, w * (w > 200 ? 0.66 : 0.87), ground + 9, frame);
};

export function Home({ header, ask }: { header: ReactNode; ask: () => void }) {
  return (
    <>
      <main>
        <section className="facade">
          <div className="bricks" />
          {header}
          <h1>
            O app da <span className="hidden">sua academia</span>
          </h1>
          <Sign />
          <Paints />
          <div className="front">
            <div className="wing">
              <Window room="press" />
              <Window room="kitchen" />
              <Window room="run" />
              <Window room="pullup" />
              <Window room="squat" />
              <Window room="sleep" />
            </div>
            <div className="door">
              <div className="awning" />
              <BrandedPhone />
            </div>
            <div className="wing">
              <Window room="squat" />
              <Window room="sleep" />
              <Window room="pullup" />
              <Window room="press" />
              <Window room="run" />
              <Window room="kitchen" />
            </div>
          </div>
          <Pixels picture={street} className="street" />
        </section>

        <div className="building">
          <div className="bricks" />
          <p className="lead">
            Cada aluno sai com um treinador no bolso, e quem assina é a sua academia.
            <button className="button" onClick={ask}>
              Quero o app
            </button>
          </p>
          <Floor room="press" title="O aluno chega e o treino já está pronto.">
            <p>A IA monta o mês com a rotina dele e com os aparelhos que a sua sala tem. Carga, séries e tempo já vêm decididos.</p>
            <Phone shot="today" alt="Tela Hoje do gymmr, com o treino de peito e tríceps e a carga de cada exercício" />
          </Floor>
          <Heavy />
          <Floor room="kitchen" title="O almoço também entra na conta.">
            <p>
              Ele tira uma foto do prato e corrige o que quiser. As calorias saem da tabela brasileira de alimentos, com arroz,
              feijão e tudo.
            </p>
            <Phone shot="food" alt="Diário de comida do gymmr, com café da manhã, almoço e o que falta comer no dia" />
          </Floor>
          <Floor room="pullup" flip title="No fim do mês, a força aparece.">
            <p>O resumo mostra quanto cada músculo subiu e o que ficou parado. É daí que sai o plano do mês seguinte.</p>
            <Phone shot="training-review" alt="Resumo do mês no gymmr, com o corpo pintado pelos músculos que ficaram mais fortes" />
          </Floor>
          <a className="floor teaser" href="/sala">
            <img src="/assets/sala-3d.webp" width="1600" height="900" loading="lazy" alt="Sala de academia em 3D com aparelhos de musculação" />
            <div className="words">
              <h2>Agora põe os aparelhos da sua sala.</h2>
              <span className="button">Montar a sala</span>
            </div>
          </a>
          <Enrolled ask={ask} />
        </div>
        <section className="honest">
          <div>
            <h2>O que já funciona</h2>
            <ul>
              <li>Treino do mês montado pela IA e revisto toda semana</li>
              <li>Coach por texto e por voz no meio da série</li>
              <li>Dieta, foto do prato e peso</li>
              <li>Celular Android 8 ou mais novo</li>
            </ul>
          </div>
          <div>
            <h2>O que a gente faz com você</h2>
            <ul>
              <li>A versão com o nome, a logo e as cores da academia. O celular lá em cima é uma prévia dela.</li>
              <li>A lista de alunos que podem entrar</li>
              <li>O jeito do seu professor acompanhar. Hoje o app não tem painel pra ele.</li>
            </ul>
          </div>
          <div className="closing">
            <button className="button" onClick={ask}>
              Quero o app da minha academia
            </button>
            <a href="/sala#perguntas">Aluno, dados e internet: o que perguntar antes</a>
          </div>
        </section>
      </main>
      <Footer />
    </>
  );
}

function Floor({ room, title, flip, children }: { room: RoomName; title: string; flip?: boolean; children: ReactNode }) {
  const picture = useMemo<Picture>(
    () => (w, h) => {
      const wide = w > h;
      const cx = Math.round(w * (wide ? (flip ? 0.47 : 0.545) : flip ? 0.84 : 0.16));
      return (pen, frame) => drawRoom(pen, room, frame, cx);
    },
    [room, flip],
  );
  return (
    <section className={`floor ${room}${flip ? " flip" : ""}`}>
      <Pixels picture={picture} />
      <h2>{title}</h2>
      {children}
    </section>
  );
}

const answers = {
  session: ["Tela do treino do gymmr, na primeira série do supino, com 62 kg", "Toca em “Tá pesado” ou “Tá doendo” no celular."],
  "session-changed": ["O supino baixou de 62 para 55 kg", "De 62 pra 55 kg, sem esperar ninguém. Esse ajuste sai até sem internet, e dá pra desfazer."],
  "session-pain": ["O app pergunta onde dói", "Ele tira do treino o que força o lugar. Dor no peito, tontura ou falta de ar param tudo."],
} as const;

/** The two buttons work like they do in the app. */
function Heavy() {
  const [shot, setShot] = useState<keyof typeof answers>("session");
  const [alt, words] = answers[shot];
  return (
    <Floor room="squat" flip title="Pesou? O treino muda na hora.">
      <div className="answer">
        <p aria-live="polite">{words}</p>
        {shot !== "session" && (
          <button className="button plain" onClick={() => setShot("session")}>
            Voltar pra série
          </button>
        )}
      </div>
      <Phone shot={shot} alt={alt}>
        {shot === "session" && (
          <>
            <button className="spot heavy" aria-label="Tá pesado" onClick={() => setShot("session-changed")} />
            <button className="spot pain" aria-label="Tá doendo" onClick={() => setShot("session-pain")} />
          </>
        )}
      </Phone>
    </Floor>
  );
}

function Paints() {
  const { gym, change } = useGym();
  const file = useRef<HTMLInputElement>(null);
  const [note, setNote] = useState("");
  const custom = !walls.some(([, wall]) => wall === gym.color);

  async function pick(chosen: File) {
    setNote("");
    if (!/^image\/(png|jpeg|webp)$/.test(chosen.type) || chosen.size > 5 * 1024 * 1024) {
      setNote("Usa uma imagem PNG, JPG ou WebP de até 5 MB.");
      return;
    }
    const image = new Image();
    image.src = URL.createObjectURL(chosen);
    try {
      await image.decode();
      if (gym.logo) URL.revokeObjectURL(gym.logo);
      change({ logo: image.src });
      setNote("A logo aparece no celular e fica só no teu navegador.");
    } catch {
      URL.revokeObjectURL(image.src);
      setNote("Essa imagem não abriu. Tenta outra.");
    }
  }
  async function share() {
    const link = new URL("/", location.href);
    link.search = new URLSearchParams({ academia: gym.name.trim(), cor: gym.color.slice(1) }).toString();
    try {
      await navigator.clipboard.writeText(link.href);
      setNote("Link copiado. Quem abrir vê o site com esse nome e essa cor.");
    } catch {
      setNote(link.href);
    }
  }
  return (
    <div className="paints">
      <div className="buckets" role="group" aria-label="Cor da academia">
        {walls.map(([label, wall]) => (
          <button key={wall} aria-label={label} aria-pressed={wall === gym.color} style={{ background: wall }} onClick={() => change({ color: wall })} />
        ))}
        <label className={custom ? "custom on" : "custom"} style={custom ? { background: gym.color } : undefined}>
          <span className="hidden">Outra cor</span>
          <input type="color" value={gym.color} onChange={(event) => isColor(event.target.value) && change({ color: event.target.value.toLowerCase() })} />
        </label>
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
      <button
        className="textual"
        onClick={() => {
          setNote("");
          if (gym.logo) {
            URL.revokeObjectURL(gym.logo);
            change({ logo: "" });
          } else file.current?.click();
        }}
      >
        {gym.logo ? "Tirar a logo" : "Pôr a logo"}
      </button>
      {gym.name.trim() && (
        <button className="textual" onClick={() => void share()}>
          Copiar o link com esse nome
        </button>
      )}
      <p role="status">{note}</p>
    </div>
  );
}

/** Everybody the price is for stands in front of the gym. */
function Enrolled({ ask }: { ask: () => void }) {
  const { gym } = useGym();
  const { count, field, slider } = useStudents();
  const people = Math.min(MOST, count);
  const shirt = number(paint(gym.color).awning);
  const picture = useMemo<Picture>(
    () => (_, h) => {
      return (pen, frame) => {
        pen.pixels.fill(0);
        promenade(pen, Math.round(h * 0.42));
        crowd(pen, people, Math.round(h * 0.34), frame, shirt);
      };
    },
    [people, shirt],
  );
  return (
    <section className="enrolled" id="preco">
      <h2>
        <label>
          Pra {field} {count === 1 ? "aluno" : "alunos"}
        </label>
      </h2>
      <Total count={count}>
        <button className="button" onClick={ask}>
          Quero o app
        </button>
      </Total>
      <div className="slide">
        {slider}
        <p>Quanto mais gente, menor o preço de todo mundo. De 150 alunos em diante, fica em R$ 5.</p>
      </div>
      <Pixels picture={picture} millis={110} className="crowd" />
    </section>
  );
}

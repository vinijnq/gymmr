import { useEffect, useRef, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { equipment, type EquipmentId, survey, total } from "./equipment";
import { Total, useStudents } from "./Price";
import type { openRoom } from "./room3d";
import { Lettering } from "./Sign";
import { useGym } from "./theme";

const KEY = "gymmr.site.sala";
const START: EquipmentId[] = ["Dumbbells", "Bench", "Barbell", "SquatRack"];
const every = equipment.map(({ id }) => id);

export function Room({ header, ask }: { header: ReactNode; ask: () => void }) {
  const [room, setRoom] = useState<EquipmentId[]>(START);
  const { found, missing, next } = survey(room);
  const { count, field, slider } = useStudents();
  useEffect(() => {
    try {
      const saved: unknown = JSON.parse(localStorage.getItem(KEY) ?? "null");
      if (Array.isArray(saved)) setRoom(every.filter((id) => saved.includes(id)));
    } catch {
      /* The room also works without browser storage. */
    }
  }, []);
  function change(room: EquipmentId[]) {
    setRoom(room);
    try {
      localStorage.setItem(KEY, JSON.stringify(room));
    } catch {
      /* Storage may be unavailable. */
    }
  }
  const toggle = (id: EquipmentId) => change(room.includes(id) ? room.filter((one) => one !== id) : [...room, id]);
  return (
    <>
      <main>
        <div className="studio">
          {header}
          <Stage room={room} toggle={toggle} />
          <section className="count-up">
            <h1>Monta a sua sala.</h1>
            <p className="found" aria-live="polite">
              <strong>{found.length}</strong> {found.length === 1 ? "exercício" : "exercícios"} dos {total} do app dá pra fazer com o que tem
              aqui.
            </p>
            <p>
              {missing.length
                ? `Ainda fica sem exercício próprio: ${missing.join(", ")}.`
                : "Todo músculo tem pelo menos um exercício."}
            </p>
            {next && next.more > 0 && (
              <button className="button plain" onClick={() => toggle(next.item.id)}>
                Pôr {next.item.name.toLowerCase()}: mais {next.more} {next.more === 1 ? "exercício" : "exercícios"}
              </button>
            )}
          </section>
          <section className="tray" aria-label="Aparelhos">
            {equipment.map(({ id, model, name }) => (
              <button key={id} aria-pressed={room.includes(id)} onClick={() => toggle(id)}>
                <img src={`/assets/eq-${model}.webp`} alt="" width="220" height="220" loading="lazy" />
                {name}
              </button>
            ))}
            <button className="all" onClick={() => change(room.length === every.length ? [] : every)}>
              {room.length === every.length ? "Esvaziar a sala" : "Pôr tudo"}
            </button>
          </section>
        </div>
        <section className="bill">
          <h2>
            <label>
              Essa sala, com {field} {count === 1 ? "aluno" : "alunos"}
            </label>
          </h2>
          <Total count={count}>
            <button className="button" onClick={ask}>
              Quero o app
            </button>
          </Total>
          <div className="slide">
            {slider}
            <p>
              O preço vai só pelo número de alunos. Aparelho não muda nada. Forma de pagamento e quem entra ou sai no meio do mês a
              gente acerta na conversa.
            </p>
          </div>
        </section>
        <section className="ask" id="perguntas">
          <h2>O que dono de academia pergunta</h2>
          <div>
            {questions.map(([question, answer]) => (
              <details key={question} name="perguntas">
                <summary>{question}</summary>
                <p>{answer}</p>
              </details>
            ))}
          </div>
        </section>
      </main>
      <Footer>
        <p className="credit">
          Aparelhos em 3D: parte do{" "}
          <a href="https://vinish.dev/free-3d-models/gym-equipment" rel="noreferrer">
            Gym Equipment Pack
          </a>
          , de{" "}
          <a href="https://vinish.dev/free-3d-models/" rel="noreferrer">
            vinish.dev
          </a>
          , licença{" "}
          <a href="https://creativecommons.org/licenses/by/4.0/" rel="noreferrer">
            CC BY 4.0
          </a>
          , com modificações. O resto é nosso.
        </p>
      </Footer>
    </>
  );
}

function Stage({ room, toggle }: { room: EquipmentId[]; toggle: (id: EquipmentId) => void }) {
  const { gym } = useGym();
  const name = gym.name.trim() || "SUA ACADEMIA";
  const canvas = useRef<HTMLCanvasElement>(null);
  const scene = useRef<ReturnType<typeof openRoom>>(undefined);
  const latest = useRef({ room, toggle, color: gym.color, name });
  latest.current = { room, toggle, color: gym.color, name };
  const [state, setState] = useState<"asking" | "loading" | "open" | "flat">("loading");
  const [wanted, setWanted] = useState(false);
  const [label, setLabel] = useState({ name: "", x: 0, y: 0 });
  const [failed, setFailed] = useState("");

  // Whoever is saving data decides when the 3D comes.
  useEffect(() => {
    const saving = (navigator as { connection?: { saveData?: boolean } }).connection?.saveData;
    if (saving) setState("asking");
    else setWanted(true);
  }, []);
  useEffect(() => {
    if (!wanted) return;
    let gone = false;
    setState("loading");
    import("./room3d")
      .then(({ openRoom }) => {
        if (gone) return;
        const opened = openRoom(canvas.current!, {
          toggle: (id) => latest.current.toggle(id),
          point: (name, x, y) => setLabel((now) => (now.name || name ? { name, x, y } : now)),
          fail: setFailed,
        });
        opened.dress(latest.current.color, latest.current.name);
        opened.place(latest.current.room);
        scene.current = opened;
        setState("open");
      })
      .catch(() => !gone && setState("flat"));
    return () => {
      gone = true;
      scene.current?.close();
      scene.current = undefined;
    };
  }, [wanted]);
  useEffect(() => scene.current?.place(room), [room]);
  useEffect(() => scene.current?.dress(gym.color, name), [gym.color, name]);

  return (
    <div className={"stage " + state}>
      <canvas ref={canvas} aria-label="Sala em 3D. Os botões dos aparelhos fazem o mesmo que tocar no chão." role="img" />
      {state !== "open" && (
        <div className="waiting">
          <div className="sign">
            <Lettering name={name} />
          </div>
          {state === "loading" && <p>Abrindo a sala…</p>}
          {state === "asking" && (
            <button className="button" onClick={() => setWanted(true)}>
              Abrir a sala em 3D
            </button>
          )}
          {state === "flat" && <p>O 3D não abriu nesse navegador. A conta funciona igual pelos aparelhos da lista.</p>}
        </div>
      )}
      {label.name && (
        <span className="label" style={{ left: label.x, top: label.y }}>
          {label.name}
        </span>
      )}
      {failed && <p role="alert">Não deu pra carregar: {failed}. Tira e põe de novo.</p>}
    </div>
  );
}

const questions = [
  [
    "Funciona em iPhone?",
    "Ainda não. É só Android 8 ou mais novo, então vale contar quantos alunos seus usam Android antes de decidir.",
  ],
  [
    "Como o aluno entra?",
    "Com a conta Google dele. Só entra quem está na lista de e-mails liberados. Hoje essa lista não conversa com catraca nem com sistema de gestão. Se você usa algum, conta pra gente qual é.",
  ],
  [
    "Precisa de internet na sala?",
    "Pra entrar, montar o plano e falar com o coach, sim. O treino que já começou continua sem sinal e as séries sobem quando a conexão volta. Você não instala servidor nem aparelho nenhum.",
  ],
  [
    "Eu vejo os dados dos alunos?",
    "Não. Treino, peso e comida ficam na conta de cada um, e contratar o app não abre isso pra academia. O aluno apaga tudo quando quiser, em “Apagar meus dados”.",
  ],
  [
    "O que vai pra IA?",
    "O que o aluno conta, fala ou fotografa pra montar treino e dieta passa por empresas de IA de fora. Algumas podem guardar isso ou usar pra treinar os modelos delas. A foto do prato vai reduzida, sem os dados da câmera, e a gente não guarda. Vale combinar com quem cuida de privacidade na academia como avisar os alunos.",
  ],
  [
    "E o meu professor?",
    "Continua sendo quem corrige a execução. A IA pode errar, e com dor no peito, tontura ou falta de ar o app manda parar. Hoje não existe painel pro professor acompanhar. É uma das coisas que a gente quer desenhar com você.",
  ],
  [
    "Quando fica pronto?",
    "O app já funciona. A versão com a sua marca tem data combinada na conversa, depois de um teste com um grupo pequeno. Só anuncia pros alunos depois desse teste.",
  ],
] as const;

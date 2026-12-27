import { useEffect, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { equipment, type EquipmentId, gain, groups, survey, total } from "./equipment";
import { Price } from "./Price";
import { Stage } from "./Stage";

const KEY = "gymmr.site.sala";
const START: EquipmentId[] = ["Dumbbells", "Bench", "Barbell", "SquatRack"];
const every = equipment.map(({ id }) => id);

export function Room({ header, ask }: { header: ReactNode; ask: () => void }) {
  const [room, setRoom] = useState<EquipmentId[]>(START);
  const [pointed, setPointed] = useState<EquipmentId>();
  const { found, next } = survey(room);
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
      <main className="configurator">
        {header}
        <div className="view">
          <Stage room={room} pointed={pointed} point={setPointed} toggle={toggle} />
          <p className="tally" aria-hidden="true">
            <strong>{found.length}</strong> de {total} exercícios
          </p>
        </div>
        <div className="sheet">
          <section className="result">
            <h1>Monte a sua sala</h1>
            <p aria-live="polite">
              <strong>{found.length}</strong>
              <span>dos {total} exercícios do app cabem na sua sala.</span>
            </p>
            <p className="hint">Toque no que a sua academia tem.</p>
            {next && next.more > 0 ? (
              <button className="link" onClick={() => toggle(next.item.id)}>
                Com {next.item.name.toLowerCase()}, seriam {found.length + next.more}
              </button>
            ) : (
              <button className="link" onClick={() => change([])}>
                Esvaziar a sala
              </button>
            )}
          </section>
          {groups.map((group) => (
            <section key={group} className="group">
              <h2>{group}</h2>
              <ul>
                {equipment
                  .filter((item) => item.group === group)
                  .map(({ id, name }) => {
                    const on = room.includes(id);
                    const more = on ? 0 : gain(room, id);
                    return (
                      <li key={id}>
                        <button
                          role="switch"
                          aria-checked={on}
                          className={pointed === id ? "pointed" : undefined}
                          onClick={() => toggle(id)}
                          onPointerEnter={(event) => event.pointerType === "mouse" && setPointed(id)}
                          onPointerLeave={() => setPointed(undefined)}
                        >
                          <span>{name}</span>
                          {more > 0 && <small aria-label={`mais ${more} exercícios`}>+{more}</small>}
                          <i />
                        </button>
                      </li>
                    );
                  })}
              </ul>
            </section>
          ))}
        </div>
        <Price ask={ask} title="Quanto fica essa sala">
          O preço vai só pelo número de alunos, e aparelho não muda nada. Forma de pagamento e quem entra ou sai no meio do mês a gente
          acerta na conversa.
        </Price>
        <section className="questions" id="perguntas">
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
      <Footer />
    </>
  );
}

const questions = [
  [
    "Funciona em iPhone?",
    "Ainda não. É só Android 8 ou mais novo, então vale contar quantos alunos seus usam Android antes de decidir.",
  ],
  [
    "Como o aluno entra?",
    "Com a conta Google dele. Você cadastra o e-mail de cada um no seu painel, e ele cria a conta neste site com o mesmo e-mail, sem escolher plano. Quem você remove perde na hora o acesso que tinha pela academia. Hoje essa lista não conversa com catraca nem com sistema de gestão. Se você usa algum, conte para a gente qual é.",
  ],
  [
    "Precisa de internet na sala?",
    "Para entrar, montar o plano e falar com o coach, sim. O treino que já começou continua sem sinal e as séries sobem quando a conexão volta. Você não instala servidor nem aparelho nenhum.",
  ],
  [
    "Eu vejo os dados dos alunos?",
    "Não. Exercício, carga, peso, comida, dor e conversa com o coach ficam na conta de cada um e nunca aparecem para a academia. No seu painel aparecem o e-mail do aluno e quando ele confirmou que treina aí. Se ele aceitar, aparecem também os dias em que treinou no mês, e ele desliga isso quando quiser. Ele apaga os dados dele quando quiser, no app ou neste site, mesmo depois que você remove o acesso.",
  ],
  [
    "O que vai para a IA?",
    "O que o aluno conta, fala ou fotografa para montar treino e dieta passa por empresas de IA de fora. Algumas podem guardar isso ou usar para treinar os modelos delas. A foto do prato vai reduzida, sem os dados da câmera, e a gente não guarda. Vale combinar com quem cuida de privacidade na academia como avisar os alunos.",
  ],
  [
    "E o meu professor?",
    "Continua sendo quem corrige a execução. A IA pode errar, e com dor no peito, tontura ou falta de ar o app manda parar. Hoje não existe painel para o professor acompanhar, só o seu, com a lista de alunos. É uma das coisas que a gente quer desenhar com você.",
  ],
  [
    "Quando fica pronto?",
    "O app já funciona. A versão com a sua marca tem data combinada na conversa, depois de um teste com um grupo pequeno. Só anuncie para os alunos depois desse teste.",
  ],
] as const;

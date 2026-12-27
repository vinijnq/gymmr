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
            <p className="hint">Selecione os aparelhos disponíveis na academia.</p>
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
        <Price ask={ask} title="Simule a mensalidade">
          O preço vai só pelo número de alunos, e aparelho não muda nada. Forma de pagamento e quem entra ou sai no meio do mês a gente
          acerta na conversa.
        </Price>
        <section className="questions" id="perguntas">
          <h2>Perguntas frequentes</h2>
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
    "Funciona no iPhone?",
    "Por enquanto, os alunos precisam de um celular com Android 8 ou superior.",
  ],
  [
    "Como o aluno entra?",
    "Cadastre o e-mail Google do aluno no painel. Ele usa esse e-mail para criar a conta no site, sem precisar escolher um plano. A remoção da lista encerra o acesso pela academia imediatamente. Ainda não há integração com catracas ou sistemas de gestão.",
  ],
  [
    "Precisa de internet na sala?",
    "É preciso estar online para entrar, montar o plano e falar com o treinador. O aluno pode terminar o treino sem sinal. As séries são sincronizadas quando a conexão volta. Não é preciso instalar equipamentos na academia.",
  ],
  [
    "Eu vejo os dados dos alunos?",
    "O painel mostra o e-mail do aluno e a data de confirmação do vínculo. Se ele aceitar, aparecem também os dias em que treinou no mês. O aluno pode retirar a autorização a qualquer momento. Exercícios, cargas, peso, alimentação, dores e conversas nunca aparecem para a academia. Mesmo após perder o acesso, ele pode excluir os dados no app ou no site.",
  ],
  [
    "O que vai para a IA?",
    "Empresas de IA processam mensagens, áudios e fotos dos alunos. Algumas podem armazenar esse conteúdo ou usar para treinar os modelos. O gymmr reduz as fotos, remove os dados da câmera e não as armazena no servidor.",
  ],
  [
    "Qual é o papel do professor?",
    "O professor continua responsável por orientar os movimentos. A IA pode errar. Em caso de dor no peito, tontura ou falta de ar, o app orienta o aluno a parar. Hoje não existe painel para o professor acompanhar os treinos.",
  ],
  [
    "Quando fica pronto?",
    "O app já está disponível. Para a versão personalizada, definimos a data com a academia depois de um teste com um grupo pequeno de alunos.",
  ],
] as const;

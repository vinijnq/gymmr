import { useState, type ReactNode } from "react";
import { Footer } from "./App";
import { Identity } from "./Identity";
import { BrandedPhone, Phone } from "./Phone";
import { Price } from "./Price";
import { useGym } from "./theme";

export function Home({ header, ask }: { header: ReactNode; ask: () => void }) {
  const { gym } = useGym();
  const name = gym.name.trim();
  return (
    <>
      <main>
        <section className="hero">
          <div className="place" aria-hidden="true">
            <img src="/assets/hero.webp" alt="" width="2000" height="1250" fetchPriority="high" />
            <i className="tint" style={{ maskImage: "url(/assets/hero-tint.webp)" }} />
          </div>
          {header}
          <div className="pitch">
            <h1>
              O app da <span className={"name" + (name.length > 20 ? " long wrap" : name.length > 13 ? " long" : "")}>{name || "sua academia"}</span>
            </h1>
            <p>Treino, dieta e um coach com IA no celular de cada aluno. Com o nome da sua academia, não o nosso.</p>
            <Identity />
            <div className="act">
              <button className="button" onClick={ask}>
                Quero o app
              </button>
              <p>O celular é uma prévia. A versão com a sua marca a gente prepara com você.</p>
            </div>
          </div>
          <figure>
            <BrandedPhone />
          </figure>
        </section>
        <Heavy />
        <section className="month">
          <h2>O aluno treina, come e vê o resultado no mesmo lugar.</h2>
          <div>
            <article>
              <h3>O treino já está pronto</h3>
              <p>A IA monta o mês com a rotina dele e com os aparelhos da sua sala. Carga, séries e tempo já vêm decididos.</p>
              <Phone shot="training" alt="O mês no gymmr, com quatro semanas e o treino de cada dia" />
            </article>
            <article>
              <h3>O almoço entra na conta</h3>
              <p>Ele tira uma foto do prato e corrige o que quiser. As calorias saem da tabela brasileira de alimentos.</p>
              <Phone shot="food" alt="Diário de comida do gymmr, com café da manhã, almoço e o que falta comer no dia" />
            </article>
            <article>
              <h3>A força aparece no fim do mês</h3>
              <p>O resumo mostra o que subiu e o que ficou parado em cada músculo. É daí que sai o plano do mês seguinte.</p>
              <Phone shot="training-review" alt="Resumo do mês no gymmr, com o corpo pintado pelos músculos que ficaram mais fortes" />
            </article>
          </div>
        </section>
        <a className="tour-room" href="/sala">
          <span className="whole-room">
            <img src="/assets/sala.webp" alt="Sala de musculação com os aparelhos na cor da academia" width="2000" height="1000" loading="lazy" />
            <i className="tint" style={{ maskImage: "url(/assets/sala-tint.webp)" }} />
          </span>
          <span className="invite">
            <strong>O treino sai com os aparelhos que você tem.</strong>
            <span className="button">Monte sua sala</span>
          </span>
        </a>
        <Price ask={ask} title="Quanto fica">
          Quanto mais alunos, menor o preço de todos. De 150 em diante, fica em R$ 5.
        </Price>
        <section className="ready">
          <div>
            <h2>O que já funciona</h2>
            <ul>
              <li>Treino do mês montado pela IA e revisto toda semana</li>
              <li>Coach por texto e por voz no meio da série</li>
              <li>Dieta, foto do prato e peso</li>
              <li>Um painel para você cadastrar e remover alunos</li>
              <li>Celular Android 8 ou mais novo</li>
            </ul>
          </div>
          <div>
            <h2>O que a gente prepara com você</h2>
            <ul>
              <li>A versão com o nome, o logo e a cor da academia. O celular no topo da página é uma prévia dela.</li>
              <li>O jeito de o seu professor acompanhar. Hoje não existe painel para ele, só o seu.</li>
            </ul>
          </div>
          <p>
            <a className="link" href="/sala#perguntas">
              iPhone, internet, dados dos alunos: as respostas antes de fechar
            </a>
          </p>
        </section>
      </main>
      <Footer />
    </>
  );
}

const answers = {
  session: ["Na série", "Supino a 62 kg, a carga que o app escolheu para hoje.", "Tela do treino do gymmr, na primeira série do supino, com 62 kg"],
  "session-changed": ["Tá pesado", "A carga cai de 62 para 55 kg na hora, até sem internet. Dá para desfazer.", "O supino baixou de 62 para 55 kg"],
  "session-pain": ["Tá doendo", "O app pergunta onde e tira do treino o que força o lugar. Dor no peito, tontura ou falta de ar param tudo.", "O app pergunta onde dói"],
} as const;
type Answer = keyof typeof answers;

/** The two buttons of the app work here too, on the phone and beside it. */
function Heavy() {
  const [shot, setShot] = useState<Answer>("session");
  return (
    <section className="heavy">
      <div className="words">
        <h2>Pesou? O treino muda na hora.</h2>
        <p>O aluno toca no que aconteceu e segue treinando.</p>
        <div className="choices" role="group" aria-label="O que aconteceu na série">
          {(Object.keys(answers) as Answer[]).map((id) => (
            <button key={id} aria-pressed={shot === id} onClick={() => setShot(id)}>
              <b>{answers[id][0]}</b>
              <span>{answers[id][1]}</span>
            </button>
          ))}
        </div>
        {/* On a phone only the chosen answer is spelled out, so that the screen it changes stays in sight. */}
        <p className="chosen" aria-hidden="true">
          {answers[shot][1]}
        </p>
      </div>
      <figure>
        <Phone shot={shot} alt={answers[shot][2]}>
          {shot === "session" && (
            <>
              <button className="press too-heavy" aria-label="Tá pesado" onClick={() => setShot("session-changed")} />
              <button className="press hurts" aria-label="Tá doendo" onClick={() => setShot("session-pain")} />
            </>
          )}
        </Phone>
      </figure>
    </section>
  );
}

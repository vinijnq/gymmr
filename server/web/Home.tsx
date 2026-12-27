import type { ReactNode } from "react";
import { Footer } from "./App";
import { Identity } from "./Identity";
import { ProgressScreen } from "./phone/Growth";
import { Brand } from "./phone/parts";
import { Phone } from "./phone/Phone";
import { chestDay } from "./phone/plan";
import { AppScreens } from "./phone/Tabs";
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
            <Phone label={`Prévia do app com o nome ${name || "da sua academia"}`} eager>
              <Brand value={gym}>
                <AppScreens workout={chestDay} />
              </Brand>
            </Phone>
          </figure>
        </section>
        <Heavy />
        <section className="month">
          <h2>O aluno treina, come e vê o resultado no mesmo lugar.</h2>
          <div>
            <article>
              <h3>O treino já está pronto</h3>
              <p>A IA monta o mês com a rotina dele e com os aparelhos da sua sala. Carga, séries e tempo já vêm decididos.</p>
              <Phone label="O mês de treino no gymmr">
                <AppScreens tab="Treino" />
              </Phone>
            </article>
            <article>
              <h3>O almoço entra na conta</h3>
              <p>Ele conta o que comeu ou tira uma foto, e corrige o que quiser. As calorias saem da tabela brasileira de alimentos.</p>
              <Phone label="O diário de comida do gymmr">
                <AppScreens tab="Dieta" />
              </Phone>
            </article>
            <article>
              <h3>A força fica registrada</h3>
              <p>Ele abre o exercício e vê a carga de cada treino. O resumo do mês diz o que subiu e o que parou.</p>
              <Phone label="A evolução de cada exercício no gymmr">
                <ProgressScreen />
              </Phone>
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

function Heavy() {
  return (
    <section className="heavy">
      <div className="words">
        <h2>Pesou? O treino muda na hora.</h2>
        <p>O aluno toca em “Tá pesado” e a carga cai de 62 para 55 kg, até sem internet. Dá para desfazer.</p>
        <p>Se alguma coisa dói, o app pergunta onde e tira do treino o que força o lugar. Dor no peito, tontura ou falta de ar param tudo.</p>
      </div>
      <figure>
        <Phone label="Um treino de peito no gymmr">
          <AppScreens workout={chestDay} going hint="heavy" />
        </Phone>
      </figure>
    </section>
  );
}

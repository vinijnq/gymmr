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
            <p>Ofereça treinos, acompanhamento por IA e um diário alimentar em um app com a marca da academia.</p>
            <Identity />
            <div className="act">
              <button className="button" onClick={ask}>
                Quero o app
              </button>
              <p>Teste a prévia e veja como ficam o nome e as cores da academia.</p>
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
          <h2>O que o aluno acompanha no app</h2>
          <div>
            <article>
              <h3>Plano de treino</h3>
              <p>O plano mensal define cargas, séries e duração de cada treino de acordo com a rotina do aluno e os aparelhos da academia.</p>
              <Phone label="O mês de treino no gymmr">
                <AppScreens tab="Treino" />
              </Phone>
            </article>
            <article>
              <h3>Diário alimentar</h3>
              <p>O aluno registra as refeições por texto, voz ou foto e pode corrigir as porções. A estimativa de calorias usa a tabela brasileira de alimentos.</p>
              <Phone label="O diário de comida do gymmr">
                <AppScreens tab="Dieta" />
              </Phone>
            </article>
            <article>
              <h3>Histórico de cargas</h3>
              <p>O aluno compara as cargas de cada exercício e acompanha a evolução de força no resumo mensal.</p>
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
            <strong>Veja quais exercícios cabem na sua academia.</strong>
            <span className="button">Monte sua sala</span>
          </span>
        </a>
        <Price ask={ask} title="Quanto fica">
          O valor por aluno diminui conforme o número de matrículas. A partir de 150 alunos, a mensalidade é de R$ 5 por pessoa.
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
            <h2>Personalização para academias</h2>
            <ul>
              <li>A versão com o nome, o logo e a cor da academia. O celular no topo da página é uma prévia dela.</li>
              <li>Podemos discutir como os professores acompanhariam os treinos. Hoje, o painel é exclusivo da administração.</li>
            </ul>
          </div>
          <p>
            <a className="link" href="/sala#perguntas">
              Dúvidas sobre compatibilidade, internet e privacidade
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
        <h2>Ajustes durante o treino</h2>
        <p>Nesta demonstração, ao tocar em “Tá pesado”, a carga passa de 62 para 55 kg. O ajuste funciona sem internet e pode ser desfeito.</p>
        <p>Se o aluno relata dor, o app evita exercícios que forçam a região. Dor no peito, tontura ou falta de ar interrompem o treino.</p>
      </div>
      <figure>
        <Phone label="Um treino de peito no gymmr">
          <AppScreens workout={chestDay} going hint="heavy" />
        </Phone>
      </figure>
    </section>
  );
}

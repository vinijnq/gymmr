import { useEffect, useRef, useState, type ReactNode } from "react";
import { X } from "lucide-react";
import { Footer } from "./App";
import { ProgressScreen } from "./phone/Growth";
import { Phone } from "./phone/Phone";
import { Setup } from "./phone/Setup";
import { AppScreens } from "./phone/Tabs";
import { CLOSED, STRIP } from "./strip";
import { Way } from "./Way";

/** Each phone shows what the words next to it say, and answers when it is touched. */
const steps: { title: string; text: string; label: string; screen: ReactNode }[] = [
  {
    title: "Quatro semanas de treino",
    text: "O plano considera o tempo disponível, os aparelhos da academia e os exercícios que prefere evitar. A cada semana, o gymmr ajusta a próxima com base nos treinos realizados.",
    label: "O mês de treino no gymmr, semana por semana", screen: <AppScreens tab="Treino" />,
  },
  {
    title: "Ajustes entre as séries",
    text: "A carga ficou pesada? Peça um ajuste por voz ou texto. Dá para mudar o peso ou o descanso e desfazer a alteração na hora.",
    label: "Um treino no gymmr, com o coach", screen: <AppScreens going hint="talk" />,
  },
  {
    title: "Diário de refeições",
    text: "Descreva a refeição ou envie uma foto. O gymmr estima as calorias com base na tabela brasileira de alimentos. Confira a porção e ajuste se precisar.",
    label: "O diário de comida do gymmr", screen: <AppScreens tab="Dieta" />,
  },
  {
    title: "Evolução por exercício",
    text: "Compare as cargas de um treino para o outro e veja o resumo mensal de força por grupo muscular.",
    label: "A evolução de cada exercício no gymmr", screen: <ProgressScreen />,
  },
];

export function Students({ header }: { header: ReactNode }) {
  const [at, setAt] = useState(0);
  const list = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const seen = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) if (entry.isIntersecting) setAt(Number((entry.target as HTMLElement).dataset.step));
      },
      { rootMargin: "-50% 0px -50% 0px" },
    );
    list.current!.querySelectorAll("[data-step]").forEach((part) => seen.observe(part));
    return () => seen.disconnect();
  }, []);
  return (
    <>
      <Strip />
      <main>
        <section className="hero">
          <div className="place" aria-hidden="true">
            <img src="/assets/low.webp" alt="" width="2000" height="1250" fetchPriority="high" />
            <i className="tint" style={{ maskImage: "url(/assets/low-tint.webp)" }} />
          </div>
          {header}
          <div className="pitch">
            <h1>Um treino que acompanha sua rotina</h1>
            <p>O gymmr monta o plano de treino e alimentação, acompanha cada série e sugere quando aumentar a carga.</p>
            <div className="act">
              <Way className="button" href="/cadastro">
                Criar conta
              </Way>
              <p>Android · R$ 19,90 por mês. Nada é cobrado por enquanto.</p>
            </div>
          </div>
          <figure>
            <Phone label="Demonstração interativa do treino, do plano mensal e da dieta" eager>
              <AppScreens />
            </Phone>
          </figure>
        </section>
        <section className="month">
          <h2>Como o plano é montado</h2>
          <div>
            <article>
              <h3>Dias de treino</h3>
              <p>Escolha quantas vezes quer treinar e marque os dias disponíveis. Dias incertos também entram no planejamento.</p>
              <Phone label="Dias de treino no gymmr">
                <Setup from="week" />
              </Phone>
            </article>
            <article>
              <h3>Dores e limitações</h3>
              <p>Indique onde sente dor e quais movimentos incomodam. O plano evita exercícios que forçam essas regiões.</p>
              <Phone label="Onde dói, no gymmr">
                <Setup from="pain" />
              </Phone>
            </article>
            <article>
              <h3>Academia</h3>
              <p>Selecione os aparelhos disponíveis. O plano inclui apenas exercícios que dá para fazer nessa academia.</p>
              <Phone label="Os aparelhos da academia no gymmr">
                <Setup from="gym" />
              </Phone>
            </article>
          </div>
        </section>
        <section className="steps">
          <div ref={list}>
            {steps.map(({ title, text, label, screen }, i) => (
              <article key={title} data-step={i} data-now={i === at}>
                <h2>{title}</h2>
                <p>{text}</p>
                <Phone label={label}>{screen}</Phone>
              </article>
            ))}
          </div>
          {/* On a wide screen one phone stays and changes its screen. On a small one each has its own, above. */}
          <figure>
            <Phone label={steps[at]!.label}>
              {steps.map(({ title, screen }, i) => (
                <div key={title} data-shown={i === at}>
                  {screen}
                </div>
              ))}
            </Phone>
          </figure>
        </section>
        <section className="join">
          <h2>Um plano só, em qualquer academia</h2>
          <div className="total">
            <p>
              <strong>R$ 19,90</strong>
              por mês
              <span>Nada é cobrado por enquanto.</span>
            </p>
            <Way className="button" href="/cadastro">
              Criar conta
            </Way>
          </div>
        </section>
        <section className="questions">
          <h2>Antes de começar</h2>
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

/** One line above everything, for whoever has a gym. Once closed, it stays closed in this browser. */
function Strip() {
  return (
    <aside className="strip" aria-label="Para donos de academia">
      <a href="/academias">
        Você é dono de academia?
        <span>
          Conheça<i> o gymmr para academias</i>
        </span>
      </a>
      <button
        aria-label="Fechar aviso"
        onClick={() => {
          document.documentElement.classList.add(CLOSED);
          try {
            localStorage.setItem(STRIP, "1");
          } catch {
            /* It comes back on the next visit. */
          }
        }}
      >
        <X aria-hidden="true" />
      </button>
    </aside>
  );
}

const questions = [
  [
    "Como eu começo?",
    "Crie uma conta com o Google, escolha o plano e baixe o app. Entre com o mesmo e-mail e informe os dias disponíveis, as limitações e os aparelhos da academia.",
  ],
  ["Quando começa a cobrança?", "Ainda não há data para o início da cobrança. A mensalidade será de R$ 19,90."],
  ["Funciona no iPhone?", "Por enquanto, o app funciona no Android 8 ou superior."],
  [
    "E se a internet da academia cair?",
    "É possível concluir o treino em andamento. As cargas e séries ficam salvas no celular. Para montar um plano ou falar com o treinador, é preciso estar online.",
  ],
  [
    "Posso começar sem experiência?",
    "Sim. A semana zero serve para conhecer os aparelhos e praticar os movimentos. A IA pode errar. Se sentir dor, pare e procure orientação profissional.",
  ],
  [
    "Quais dados são enviados à IA?",
    "As mensagens, os áudios e as fotos enviados à IA passam por empresas que podem armazenar esse conteúdo e usá-lo para treinar os modelos. Você pode apagar os dados da sua conta no app ou no site.",
  ],
  ["Minha academia já tem o gymmr. Muda algo?", "Use o e-mail cadastrado pela academia. Depois de confirmar o vínculo, não é preciso escolher um plano individual."],
] as const;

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
    title: "Quatro semanas, nos dias que tu pode",
    text: "Teu tempo, teus aparelhos e o que tu odeia entram na conta. Toda semana ele olha o que tu fez e ajeita a próxima.",
    label: "O mês de treino no gymmr, semana por semana", screen: <AppScreens tab="Treino" />,
  },
  {
    title: "Pesou? Fala que ele muda",
    text: "Escreve ou manda voz no meio da série. Ele mexe na carga e no descanso, e tu desfaz se não curtir.",
    label: "Um treino no gymmr, com o coach", screen: <AppScreens going hint="talk" />,
  },
  {
    title: "Comeu? Conta ou tira uma foto",
    text: "As calorias saem da tabela brasileira de alimentos, e tu corrige a porção se ele errar.",
    label: "O diário de comida do gymmr", screen: <AppScreens tab="Dieta" />,
  },
  {
    title: "Cada quilo que sobe fica anotado",
    text: "Tu abre o exercício e vê a carga treino por treino. No fim do mês, ele resume o que cada músculo ganhou.",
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
            <h1>Cada treino, um pouco mais de carga</h1>
            <p>O gymmr monta teu treino e tua dieta, e te diz a hora de subir o peso.</p>
            <div className="act">
              <Way className="button" href="/cadastro">
                Criar conta
              </Way>
              <p>R$ 19,90 por mês, pra Android. Nada é cobrado por enquanto.</p>
            </div>
          </div>
          <figure>
            <Phone label="O gymmr, pra mexer: treino, mês e dieta" eager>
              <AppScreens />
            </Phone>
          </figure>
        </section>
        <section className="month">
          <h2>Antes do primeiro treino, ele te conhece</h2>
          <div>
            <article>
              <h3>Tua semana</h3>
              <p>Tu marca os dias que dá, os que talvez dê e quantas vezes quer treinar. O mês se encaixa nisso.</p>
              <Phone label="Tua semana no gymmr">
                <Setup from="week" />
              </Phone>
            </article>
            <article>
              <h3>Teu corpo</h3>
              <p>Tu toca onde dói e conta quando. O treino já nasce desviando do que machuca.</p>
              <Phone label="Onde dói, no gymmr">
                <Setup from="pain" />
              </Phone>
            </article>
            <article>
              <h3>Tua academia</h3>
              <p>Tu diz o que tem lá, e só entra exercício que dá pra fazer com aqueles aparelhos.</p>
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
    "Cria tua conta aqui no site, com o Google, escolhe o plano e baixa o app. Lá tu entra com a mesma conta: tu conta tua rotina, o que dói e os aparelhos que tem, e ele monta teu mês.",
  ],
  ["Quando começa a cobrar?", "Ainda não tem data, e não existe pagamento no app. O preço vai ser R$ 19,90 por mês."],
  ["Funciona em iPhone?", "Ainda não. É pra Android 8 ou mais novo."],
  [
    "E se a internet da academia cair?",
    "O treino que já começou continua, com as cargas e as séries salvas no celular. Montar o plano e falar com o coach precisam de internet.",
  ],
  [
    "Tô começando agora. Serve pra mim?",
    "Serve. Dá pra começar pela semana zero, só pra conhecer a academia e pegar o jeito. A IA pode errar, então dor é sinal de parar e procurar um profissional.",
  ],
  [
    "O que vai pra IA?",
    "O que tu conta, fala ou fotografa pra ela passa por empresas de fora, e algumas podem guardar ou usar isso pra treinar os modelos delas. Teus dados tu apaga quando quiser, no app ou aqui no site.",
  ],
  ["Minha academia já tem o gymmr. Muda algo?", "Cria tua conta com o mesmo e-mail que ela cadastrou, e tu não precisa escolher plano."],
] as const;

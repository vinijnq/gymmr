import { useEffect, useRef, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { Phone, type Shot } from "./Phone";
import { accent, colors } from "./theme";

const steps: { shot: Shot; alt: string; title: string; text: string }[] = [
  {
    shot: "training", alt: "O mês no gymmr, com quatro semanas e o treino de cada dia",
    title: "Quatro semanas, nos dias que tu pode",
    text: "Teu tempo, teus aparelhos e o que tu odeia entram na conta. Toda semana ele olha o que tu fez e ajeita a próxima.",
  },
  {
    shot: "session-coach", alt: "O coach baixou o agachamento de 80 para 72 kg e aumentou o descanso",
    title: "Pesou? Fala que ele muda",
    text: "Escreve ou manda voz no meio da série. Ele mexe na carga e no descanso, e tu desfaz se não curtir.",
  },
  {
    shot: "food", alt: "Diário de comida do gymmr, com as calorias que sobram no dia",
    title: "Comeu? Tira uma foto",
    text: "Ou conta o que foi. As calorias saem da tabela brasileira de alimentos, e tu corrige a porção.",
  },
  {
    shot: "training-review", alt: "Resumo do mês no gymmr, com o corpo pintado pelos músculos que ficaram mais fortes",
    title: "No fim do mês, tu vê o que subiu",
    text: "Músculo por músculo, o que ficou mais forte e o que parou. O próximo mês sai daí.",
  },
  {
    shot: "week-zero", alt: "Semana 0 no gymmr, com adaptação e medidas",
    title: "Tá começando? Tem a semana zero",
    text: "Pra anotar teu peso, conhecer a academia e pegar o jeito. Os treinos dela são opcionais.",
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
              <a className="button" href="/cadastro">
                Criar conta
              </a>
              <p>R$ 19,90 por mês, pra Android. Nada é cobrado por enquanto.</p>
            </div>
          </div>
          <figure>
            <Phone shot="today" alt="Treino de hoje no gymmr, perna completa, com a carga de cada exercício" eager />
          </figure>
        </section>
        <Owners />
        <section className="month">
          <h2>Antes do primeiro treino, ele te conhece</h2>
          <div>
            <article>
              <h3>Tua semana</h3>
              <p>Tu marca os dias que dá, os que talvez dê e quantas vezes quer treinar. O mês se encaixa nisso.</p>
              <Phone shot="week" alt="O gymmr pergunta como é a semana, dia por dia, e quantos treinos cabem nela" />
            </article>
            <article>
              <h3>Teu corpo</h3>
              <p>Tu toca onde dói e conta quando. O treino já nasce desviando do que machuca.</p>
              <Phone shot="pain" alt="O gymmr mostra o corpo pra marcar onde dói, aqui com joelho e ombro direitos" />
            </article>
            <article>
              <h3>Tua academia</h3>
              <p>Tu diz o que tem lá, e só entra exercício que dá pra fazer com aqueles aparelhos.</p>
              <Phone shot="gym-list" alt="Lista de aparelhos no gymmr, pra marcar o que a academia tem" />
            </article>
          </div>
        </section>
        <section className="steps">
          <div ref={list}>
            {steps.map(({ shot, alt, title, text }, i) => (
              <article key={shot} data-step={i} data-now={i === at}>
                <h2>{title}</h2>
                <p>{text}</p>
                <Phone shot={shot} alt={alt} />
              </article>
            ))}
          </div>
          {/* On a wide screen one phone stays and changes its screen. The pictures are the ones described above. */}
          <figure aria-hidden="true">
            <div className="phone">
              <div className="screen">
                {steps.map(({ shot }, i) => (
                  <img key={shot} src={`/assets/${shot}.webp`} width="720" height="1562" alt="" loading="lazy" data-now={i === at} />
                ))}
              </div>
            </div>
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
            <a className="button" href="/cadastro">
              Criar conta
            </a>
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

/** Calls whoever has a gym. The equipment goes through the colors once, since any gym can have its own. */
function Owners() {
  const [turn, setTurn] = useState(0);
  const banner = useRef<HTMLAnchorElement>(null);
  useEffect(() => {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let clock: ReturnType<typeof setInterval> | undefined;
    const seen = new IntersectionObserver(
      ([entry]) => {
        if (!entry!.isIntersecting) return;
        seen.disconnect();
        clock = setInterval(() => setTurn((now) => (now + 1 < colors.length ? now + 1 : (clearInterval(clock), 0))), 1500);
      },
      { threshold: 0.5 },
    );
    seen.observe(banner.current!);
    return () => {
      seen.disconnect();
      clearInterval(clock);
    };
  }, []);
  return (
    <a ref={banner} className="tour-room owners" href="/academias" style={accent(colors[turn]![1])}>
      <span className="whole-room">
        <img src="/assets/sala.webp" alt="" width="2000" height="1000" loading="lazy" />
        <i className="tint" style={{ maskImage: "url(/assets/sala-tint.webp)" }} />
      </span>
      <span className="invite">
        <strong>Essa academia é sua?</strong>
        <span className="offer">O app pode ter o nome e a cor dela.</span>
        <span className="button">Conhecer o gymmr para academias</span>
      </span>
    </a>
  );
}

const questions = [
  [
    "Como eu começo?",
    "Cria tua conta aqui no site, com o Google, e escolhe o plano. Depois entra no app com a mesma conta: tu conta tua rotina, o que dói e os aparelhos que tem, e ele monta teu mês.",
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
    "O que tu conta, fala ou fotografa pra ela passa por empresas de fora, e algumas podem guardar ou usar isso pra treinar os modelos delas. Teus dados tu apaga no próprio app.",
  ],
  ["Minha academia já tem o gymmr. Muda algo?", "Entra com o mesmo e-mail que ela cadastrou, e tu não precisa escolher plano."],
] as const;

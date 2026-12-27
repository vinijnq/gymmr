import { useEffect, useRef, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { Phone, type Shot } from "./Phone";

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

export function Students({ header, ask }: { header: ReactNode; ask: () => void }) {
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
              <button className="button" onClick={ask}>
                Pedir acesso
              </button>
              <p>R$ 19,90 por mês, em qualquer academia. Pra Android.</p>
            </div>
          </div>
          <figure>
            <Phone shot="today" alt="Treino de hoje no gymmr, perna completa, com a carga de cada exercício" eager />
          </figure>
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
          <div>
            <h2>R$ 19,90 por mês, em qualquer academia</h2>
            <button className="button" onClick={ask}>
              Pedir acesso
            </button>
          </div>
          <div>
            <p>
              É pra Android 8 ou mais novo. Tu deixa teu e-mail, a gente responde com o acesso, e nada é cobrado agora. Se a tua academia
              já tem o gymmr, fala com ela antes.
            </p>
            <p>
              A IA pode errar, então dor é sinal de parar e procurar um profissional. O que tu conta, fala ou fotografa pra ela passa por
              empresas de fora, e algumas podem guardar ou usar isso pra treinar os modelos delas. Teus dados tu apaga no próprio app.
            </p>
          </div>
        </section>
      </main>
      <Footer />
    </>
  );
}

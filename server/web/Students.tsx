import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { Footer } from "./App";
import { bayer, landscape, type PaintLandscape, pose, type SceneName, scenes } from "./landscape";
import { Phone, type Shot } from "./Phone";
import { Pixels, type Picture } from "./Pixels";

const steps: { scene: SceneName; shot: Shot; alt: string; title: string; text: string }[] = [
  {
    scene: "sunset", shot: "today", alt: "Treino de hoje no gymmr, peito e tríceps, com a carga de cada exercício",
    title: "Cada treino, um pouco mais alto.",
    text: "O gymmr monta teu treino e tua dieta, e te diz a hora de subir a carga.",
  },
  {
    scene: "dusk", shot: "session-coach", alt: "O coach baixou o agachamento de 80 para 72 kg e aumentou o descanso",
    title: "Pesou? Fala que ele muda.",
    text: "Escreve ou manda voz no meio da série. Ele mexe na carga e no descanso, e tu desfaz se não curtir.",
  },
  {
    scene: "night", shot: "today-night", alt: "Treino de costas e bíceps no gymmr, com o céu da noite",
    title: "Quatro semanas, nos dias que tu pode.",
    text: "Teu tempo, teus aparelhos e o que tu odeia entram na conta. Toda semana ele olha o que tu fez e ajeita a próxima.",
  },
  {
    scene: "valley", shot: "food", alt: "Diário de comida do gymmr, com as calorias que sobram no dia",
    title: "Comeu? Tira uma foto.",
    text: "Ou conta o que foi. As calorias saem da tabela brasileira de alimentos, e tu corrige a porção.",
  },
  {
    scene: "beach", shot: "week-zero", alt: "Semana 0 no gymmr, com adaptação e medidas",
    title: "Tá começando? Tem a semana zero.",
    text: "Pra anotar teu peso, conhecer a academia e pegar o jeito. Os treinos dela são opcionais.",
  },
];

/** The sky of each part of the page. The last one changes into the next pixel by pixel. */
function Sky({ scene }: { scene: SceneName }) {
  const now = useRef({ from: scene, to: scene, at: 0 });
  if (now.current.to !== scene) now.current = { from: now.current.to, to: scene, at: 0 };
  const picture = useMemo<Picture>(
    () => (w, h) => {
      const ready: Partial<Record<SceneName, PaintLandscape>> = {};
      // Between the words and the phone, or beside the phone where the words are above it.
      const wide = w > h * 1.1;
      const middle = wide ? 0.56 : 0.79;
      const sun = wide ? 0.72 : 0.12;
      const paint = (name: SceneName) =>
        (ready[name] ??= landscape({ ...scenes[name], sunX: middle }, w, h, "athlete", 1 - middle));
      const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
      return (pen, frame) => {
        const { from, to } = now.current;
        const share = calm ? 1 : (now.current.at = Math.min(1, now.current.at + 0.14));
        const lift = pose(frame * 100);
        if (share < 1 && from !== to) {
          paint(from)(pen, frame, sun, lift);
          paint(to)(pen, frame, sun, lift, (x, y) => bayer(x, y) < share);
        } else paint(to)(pen, frame, sun, lift);
      };
    },
    [],
  );
  return <Pixels picture={picture} millis={100} className="sky" again={scene} />;
}

export function Students({ header, ask }: { header: ReactNode; ask: () => void }) {
  const [at, setAt] = useState(0);
  const main = useRef<HTMLElement>(null);
  useEffect(() => {
    const parts = [...main.current!.querySelectorAll<HTMLElement>("[data-step]")];
    const seen = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) if (entry.isIntersecting) setAt(Number((entry.target as HTMLElement).dataset.step));
      },
      { rootMargin: "-50% 0px -50% 0px" },
    );
    parts.forEach((part) => seen.observe(part));
    return () => seen.disconnect();
  }, []);
  const scene = steps[at]?.scene ?? "sunset";
  return (
    <>
      <main ref={main} className={"trip " + scene}>
        <div className="behind">
          <Sky scene={scene} />
        </div>
        {header}
        {steps.map(({ shot, alt, title, text }, i) => (
          <section key={shot} data-step={i} className={i === 0 ? "step first" : "step"}>
            <div className="words">
              {i === 0 ? <h1>{title}</h1> : <h2>{title}</h2>}
              <p>{text}</p>
              {i === 0 && (
                <button className="button" onClick={ask}>
                  Pedir acesso por R$ 19,90
                </button>
              )}
            </div>
            <Phone shot={shot} alt={alt} eager={i === 0} />
          </section>
        ))}
        <section className="step last" data-step={steps.length}>
          <div className="words">
            <h2>R$ 19,90 por mês, em qualquer academia.</h2>
            <p>
              É pra Android 8 ou mais novo. Tu deixa teu <span className="whole">e-mail</span>, a gente responde com o acesso, e nada é cobrado agora. Se a tua academia
              já tem o gymmr, fala com ela antes.
            </p>
            <button className="button" onClick={ask}>
              Pedir acesso
            </button>
            <p className="fine">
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

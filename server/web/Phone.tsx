import { useMemo, type ReactNode } from "react";
import { landscape, pose, sceneOf } from "./landscape";
import { Pixels, type Picture } from "./Pixels";
import { useGym } from "./theme";

export type Shot = "today" | "training" | "session" | "session-changed" | "session-pain" | "session-coach" | "food" | "training-review" | "week-zero" | "week" | "pain" | "gym-list";

/** A real screen of the app. */
export function Phone({ shot, alt, eager, children }: { shot: Shot; alt: string; eager?: boolean; children?: ReactNode }) {
  return (
    <div className="phone">
      <div className="screen">
        <img src={`/assets/${shot}.webp`} width="720" height="1562" alt={alt} loading={eager ? "eager" : "lazy"} decoding="async" />
        {children}
      </div>
    </div>
  );
}

const routine = [
  ["bench", "Supino reto com barra", "4 × 8", "62 kg"],
  ["dumbbells", "Supino inclinado com halteres", "3 × 10", "22 kg"],
  ["crossover", "Crucifixo no cabo", "3 × 12", "12,5 kg"],
] as const;

/** The app's first screen as it could look with the name and the colors of a gym. */
export function BrandedPhone() {
  const { gym } = useGym();
  const picture = useMemo<Picture>(() => {
    // The sun keeps clear of the name.
    const scene = { ...sceneOf(gym.color), sunX: 0.62 };
    return (w, h) => {
      const paint = landscape(scene, w, h, "athlete");
      return (pen, frame) => paint(pen, Math.trunc(frame / 2), 0.12, pose(frame * 90));
    };
  }, [gym.color]);
  return (
    <div className="phone branded">
      <div className="screen" role="img" aria-label={`Prévia do app com o nome ${gym.name.trim() || "da sua academia"}`}>
        <Pixels picture={picture} across={134} millis={90} className="scene" />
        <div className="own">
          {gym.logo ? <img src={gym.logo} alt="" /> : <b>{gym.name.trim() || "Sua academia"}</b>}
          <i>R</i>
        </div>
        <div className="plan">
          <strong>Peito e tríceps</strong>
          <span>Hoje, uns 55 minutos</span>
          <em>Começar treino</em>
          <div className="raise">
            <b>+2 kg</b>
            <p>
              Supino reto vai pra 62 kg
              <small>Fechou quatro de oito com 60 kg achando fácil, então sobe.</small>
            </p>
          </div>
          {routine.map(([id, name, sets, load]) => (
            <div className="line" key={id}>
              <img src={`/assets/eq-${id}.webp`} alt="" width="160" height="160" />
              <span>{name}</span>
              <small>
                {sets}
                <br />
                {load}
              </small>
            </div>
          ))}
        </div>
        <div className="bar">
          <b>Hoje</b>
          <span>Treino</span>
          <span>Dieta</span>
        </div>
      </div>
    </div>
  );
}

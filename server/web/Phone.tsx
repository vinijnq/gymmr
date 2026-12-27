import { ArrowRight, BatteryFull, ChartNoAxesColumn, Clock3, Dumbbell, House, Salad, Signal, Wifi } from "lucide-react";
import { Lifter, Pixel } from "./Pixel";

const routine = [
  ["bench", "Supino reto", "4 × 8"],
  ["dumbbell", "Supino inclinado", "3 × 10"],
  ["bench", "Tríceps no banco", "3 × 12"],
] as const;

export type Identity = { name: string; logo: string; color: string };

export function Phone({ student, demo, identity }: { student: boolean; demo: () => void; identity?: Identity }) {
  const customName = identity?.name.trim();
  return (
    <div className="product">
      <div className="note" aria-hidden="true">
        {student ? (
          <>
            Seu treino
            <br />
            de hoje
          </>
        ) : (
          <>
            Sua marca
            <br />
            aqui!
          </>
        )}
        <svg
          viewBox="0 0 112 55"
          fill="none"
          stroke="currentColor"
          strokeWidth="2.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        >
          <path d="M4 18C19 52 65 45 60 22C55 1 19 42 68 41Q91 40 105 12M89 18Q101 15 106 10L107 28" />
        </svg>
      </div>
      <button
        type="button"
        className="device"
        onClick={demo}
        aria-label={identity ? "Próxima tela do app" : "Abrir demonstração do app"}
      >
        <span className="screen" aria-hidden="true" style={{ "--peach": identity?.color } as React.CSSProperties}>
          <span className="phoneSky">
            <span className="status">
              9:41 <i />
              <Signal />
              <Wifi />
              <BatteryFull />
            </span>
            {student ? (
              <span className="brand">
                <img src="/assets/logo.svg" alt="" />
                gymmr
              </span>
            ) : (
              <span className="gymLogo">
                {identity?.logo ? (
                  <img className="customLogo" src={identity.logo} alt="" />
                ) : (
                  <svg viewBox="0 0 42 31" fill="currentColor">
                    <path d="M0 30 16 1h8L9 30zm13 0L26 6l15 24H30l-5-10-5 10z" />
                  </svg>
                )}
                {customName ? (
                  <b className="customName" style={{ fontSize: Math.min(0.7, 8 / customName.length) + "em" }}>
                    {customName}
                  </b>
                ) : (
                  !identity?.logo && (
                    <b>
                      ATLAS<small>GYM</small>
                    </b>
                  )
                )}
              </span>
            )}
            <Lifter />
          </span>
          <span className="routine">
            <span className="today">Treino de hoje</span>
            <strong>Peito e tríceps</strong>
            <span className="meta">
              <Dumbbell /> 5 exercícios <i /> <Clock3 /> 55 min
            </span>
            {routine.map(([icon, exercise, reps]) => (
              <span className="exercise" key={exercise}>
                <span>
                  <Pixel icon={icon} />
                </span>
                {exercise}
                <small>{reps}</small>
              </span>
            ))}
            <span className="start">
              Iniciar treino <ArrowRight />
            </span>
          </span>
          <span className="tabs">
            <span>
              <House />
              Hoje
            </span>
            <span>
              <Dumbbell />
              Treino
            </span>
            <span>
              <Salad />
              Dieta
            </span>
            <span>
              <ChartNoAxesColumn />
              Progresso
            </span>
          </span>
        </span>
      </button>
    </div>
  );
}

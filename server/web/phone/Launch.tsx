import { useContext, useEffect, type ReactNode } from "react";
import { Camera, CalendarDays, Globe, Map, MessageCircle, Music, Phone } from "lucide-react";
import { AppIcon, Brand, Logo } from "./parts";
import { WEEK } from "./plan";
import { opening } from "../theme";
import { AppScreens } from "./Tabs";

/** The three moments of the app that the studio shows. */
export type Moment = "home" | "opening" | "app";
/** For how long the opening stays when the app was opened from its icon. */
const OPENING_MS = 1500;
const DAY = 0;

const others = [[MessageCircle, "Mensagens"], [Camera, "Câmera"], [CalendarDays, "Agenda"], [Map, "Mapas"], [Music, "Música"], [Globe, "Internet"], [Phone, "Telefone"]] as const;

/**
 * The app of a gym from outside: its icon among others, its notification and its opening, on the way in.
 * @param opened whether it was opened on the phone itself, and goes on by itself.
 */
export function Launch({ moment, opened, go }: { moment: Moment; opened: boolean; go: (moment: Moment, opened: boolean) => void }) {
  const gym = useContext(Brand)!;
  const name = gym.name.trim() || "Sua academia";
  useEffect(() => {
    if (moment !== "opening" || !opened) return;
    const timer = setTimeout(() => go("app", true), OPENING_MS);
    return () => clearTimeout(timer);
  }, [moment, opened]);
  if (moment === "app") return <AppScreens day={DAY} />;
  if (moment === "opening")
    return (
      <button className="opening" aria-label={`Abertura do app ${name}. Toque para continuar.`} onClick={() => go("app", true)}>
        {gym.logo ? <Logo behind={opening(gym)} /> : <b className={name.length > 14 ? "long" : ""}>{name}</b>}
      </button>
    );
  const workout = WEEK.workouts.find(({ day }) => day === DAY)!;
  const coach = gym.coach.trim();
  return (
    <div className="home-screen">
      <p className="hour" aria-hidden="true">
        18:32
      </p>
      <button className="notice" onClick={() => go("opening", true)}>
        <AppIcon />
        <span>
          <small>
            <span>{name}</span> · agora
          </small>
          <b>Hora do treino: {workout.title.toLowerCase()}</b>
          <span className="phrase">
            {coach && `${coach}: `}
            {gym.phrase.trim() || "Confira os exercícios de hoje."}
          </span>
        </span>
      </button>
      <div className="icons">
        <button className="nudge-icon" onClick={() => go("opening", true)} aria-label={`Abrir o app ${name}`}>
          <AppIcon />
          <small>{name}</small>
        </button>
        {others.map(([Glyph, label]) => (
          <Other key={label} label={label}>
            <Glyph />
          </Other>
        ))}
      </div>
    </div>
  );
}

const Other = ({ label, children }: { label: string; children: ReactNode }) => (
  <span aria-hidden="true">
    <span className="app-icon">{children}</span>
    <small>{label}</small>
  </span>
);

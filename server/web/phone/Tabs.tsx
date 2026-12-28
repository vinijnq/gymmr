import { useContext, useMemo, useRef, useState, type ReactNode } from "react";
import type { SceneName } from "../landscape";
import { FoodTab } from "./Food";
import { Growth, ProgressScreen } from "./Growth";
import { Body, Brand, Button, Chip, Scene, Thing, Thumb, useLook, Wordmark } from "./parts";
import { days, exercises, kilos, lastOf, TODAY, WEEK, weeksIn, type Workout } from "./plan";
import { doneSets, start, totalSets, type Block, type Session } from "./session";
import { WorkoutScreen } from "./Workout";

type Tab = "Hoje" | "Treino" | "Dieta";
const tabs: Tab[] = ["Hoje", "Treino", "Dieta"];

/**
 * The app from its first screen: the day, the month, the food and the workout itself.
 * @param day whose workout it has, in the week it is on.
 * @param tab where it starts.
 * @param going whether the workout is already going on.
 */
type Start = { day?: number; tab?: Tab; going?: boolean; hint?: "feel" | "heavy" | "talk" };
export function AppScreens(props: Start) {
  const room = useContext(Brand)?.room ?? null;
  // A gym with other equipment has other workouts, and the one going on is not one of them.
  return <Screens key={room?.join()} {...props} />;
}

function Screens({ day = TODAY, tab: from = "Hoje", going = false, hint }: Start) {
  const room = useContext(Brand)?.room ?? null;
  const workout = useMemo(() => weeksIn(room)[WEEK.number - 1]!.workouts.find((one) => one.day === day)!, [room, day]);
  const [tab, setTab] = useState(from);
  const [session, setSession] = useState<Session | null>(() => (going ? start(workout) : null));
  const [training, setTraining] = useState(going);
  const [growing, setGrowing] = useState(false);
  const [saved, setSaved] = useState<Session | null>(null);
  const scene: SceneName = tab === "Dieta" ? "valley" : workout.scene;
  const { style } = useLook(scene);
  function train() {
    setSession((now) => now ?? start(workout));
    setTraining(true);
  }
  if (training && session)
    return (
      <WorkoutScreen
        session={session} hint={hint}
        change={(step) => setSession((now) => now && step(now))}
        onClose={() => {
          setTraining(false);
          setTab("Hoje");
        }}
        onEnd={(keep) => {
          if (keep) setSaved(session);
          setSession(null);
          setTraining(false);
          setTab("Hoje");
        }}
      />
    );
  if (growing) return <ProgressScreen onBack={() => setGrowing(false)} />;
  return (
    <div className="face" style={style}>
      {tab === "Hoje" && <TodayTab workout={workout} going={session} saved={saved} onTrain={train} />}
      {tab === "Treino" && <TrainingTab today={workout} done={!!saved} onTrain={train} onGrowth={() => setGrowing(true)} />}
      {tab === "Dieta" && <FoodTab />}
      <TabBar tab={tab} onTab={setTab} />
    </div>
  );
}

function TabBar({ tab, onTab }: { tab: Tab; onTab: (tab: Tab) => void }) {
  return (
    <div className="tabs" role="group" aria-label="Abas do app">
      {tabs.map((one) => (
        <button key={one} aria-pressed={one === tab} onClick={() => onTab(one)}>
          {one}
        </button>
      ))}
    </div>
  );
}

/** What to train today, how much to load and why. See TodayTab.kt. */
function TodayTab({ workout, going, saved, onTrain }: { workout: Workout; going: Session | null; saved: Session | null; onTrain: () => void }) {
  const { place } = useLook(workout.scene);
  const gym = useContext(Brand);
  const [coach, phrase] = [gym?.coach.trim(), gym?.phrase.trim()];
  const shown = going ?? saved;
  const sets = shown ? doneSets(shown) : 0;
  const up = workout.items.map((item) => ({ item, by: item.kg - (lastOf(item) ?? item.kg) })).sort((a, b) => b.by - a.by)[0]!;
  const rows: (Workout["items"][number] & Partial<Block>)[] = shown?.blocks ?? workout.items;
  return (
    <Body>
      <div className="sky today">
        <Scene place={place} actor={saved ? "dog" : "athlete"} sun={saved ? 1 : shown ? sets / totalSets(shown) : 0} ceiling={90} />
        <div className="over">
          <Wordmark />
          <span className="letter veil">R</span>
        </div>
      </div>
      <div className="column">
        {(coach || phrase) && (
          <p className="greets">
            {coach && <b>{coach}:</b>} {phrase || "Bora treinar?"}
          </p>
        )}
        <h4 className="display">{workout.title}</h4>
        <p className="muted">
          {going ? `${sets} de ${totalSets(going)} séries feitas` : saved ? `Treino feito, ${sets} ${sets === 1 ? "série" : "séries"}.` : `Hoje, uns ${workout.minutes}\u00a0minutos`}
        </p>
        {!saved && (
          <Button className="nudge" onClick={onTrain}>
            {going ? "Continuar treino" : "Começar treino"}
          </Button>
        )}
        {!going && (
          <div className="raise">
            {!saved && up.by > 0 && <b>+{kilos(up.by)}</b>}
            <p>
              <strong>{saved ? WEEK.focus : `${exercises[up.item.id]!.name} ${up.by > 0 ? "vai pra" : "fica em"} ${kilos(up.item.kg)}`}</strong>
              <span>{saved ? workout.why : up.item.why}</span>
            </p>
          </div>
        )}
        <ul className="rows">
          {rows.map((item) => (
            <li key={item.key ?? item.id}>
              <Thumb id={item.id} />
              <span>
                <b>{exercises[item.id]!.name}</b>
                <span className="sets small-sets" aria-label={`${item.done?.length ?? 0} de ${item.sets} séries feitas`}>
                  {Array.from({ length: item.sets }, (_, i) => (
                    <i key={i} data-is={i < (item.done?.length ?? 0) ? "done" : "next"} />
                  ))}
                </span>
              </span>
              <span className="load">
                <b>
                  {item.sets} × {item.reps}
                </b>
                <small>{kilos(item.done?.at(-1)?.kg ?? item.kg)}</small>
              </span>
            </li>
          ))}
        </ul>
      </div>
    </Body>
  );
}

/** The whole month, a week at a time and one card per day. See TrainingTab.kt. */
function TrainingTab({ today, done, onTrain, onGrowth }: { today: Workout; done: boolean; onTrain: () => void; onGrowth: () => void }) {
  const [at, setAt] = useState(2);
  const [open, setOpen] = useState<number | null>(null);
  const list = useRef<HTMLDivElement>(null);
  const room = useContext(Brand)?.room ?? null;
  const weeks = useMemo(() => weeksIn(room), [room]);
  const week = weeks[at - 1]!;
  const now = at === WEEK.number;
  function toggle(day: number) {
    setOpen(open === day ? null : day);
    const card = list.current!.children[day] as HTMLElement;
    const body = card.closest(".body")!;
    const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
    // A finger on the screen moves the page, so the card that opens comes up by itself.
    const scale = body.getBoundingClientRect().width / 411;
    body.scrollTo({ top: body.scrollTop + card.getBoundingClientRect().top - body.getBoundingClientRect().top - 84 * scale, behavior: calm ? "auto" : "smooth" });
  }
  return (
    <Body className="plain">
      <div className="column month-tab">
        <div>
          <p className="small">Mês 2</p>
          <h4 className="title">Base forte</h4>
          <p className="muted">São quatro treinos por semana, com dois dias de peito e dois de pernas.</p>
        </div>
        <div className="week-row" role="group" aria-label="Semana">
          <span className="muted">Semana</span>
          {weeks.map(({ number }) => (
            <Chip key={number} on={number === at} className={number === 3 ? "nudge" : ""} aria-label={`Semana ${number}`} onClick={() => (setAt(number), setOpen(null))}>
              {number}
            </Chip>
          ))}
        </div>
        <div className="focus" aria-live="polite">
          <strong>{week.focus}</strong>
          {week.note && <p>{week.note}</p>}
        </div>
        <Growth onOpen={onGrowth} />
        <div className="days" ref={list}>
          {days.map((name, day) => {
            const workout = week.workouts.find((one) => one.day === day);
            const isToday = now && day === TODAY;
            const over = at < WEEK.number || (now && (day < TODAY || (isToday && done)));
            const label = (isToday ? "Hoje" : name) + (workout && over ? ", feito" : "");
            return (
              <Day key={at + name} label={label} workout={workout} open={open === day} onClick={() => toggle(day)}>
                {isToday && !over && today.day === day && (
                  <button className="text accent-text" onClick={onTrain}>
                    Fazer esse agora
                  </button>
                )}
              </Day>
            );
          })}
        </div>
      </div>
    </Body>
  );
}

function Day({ label, workout, open, onClick, children }: { label: string; workout?: Workout; open: boolean; onClick: () => void; children: ReactNode }) {
  const { place, style, painted } = useLook(workout?.scene ?? "beach");
  const summary = (
    <>
      {painted ? <Scene place={place} actor={workout ? "athlete" : null} sun={0.6} across={75} still /> : <i className="day-of">{workout && <Thing model={exercises[workout.items[0]!.id]!.picture} />}</i>}
      <span>
        <small>{label}</small>
        <b>{workout?.title ?? "Descanso"}</b>
        <small>
          {workout
            ? `${workout.items.length} exercícios, ${workout.items.reduce((sum, item) => sum + item.sets, 0)} séries, uns\u00a0${workout.minutes}\u00a0minutos`
            : "Dorme bem e bate a proteína. O músculo cresce hoje."}
        </small>
      </span>
    </>
  );
  if (!workout) return <div className="day" style={style}>{<div>{summary}</div>}</div>;
  return (
    <div className="day" style={style}>
      <button aria-expanded={open} onClick={onClick}>
        {summary}
      </button>
      {open && (
        <div className="opened">
          <p className="small">{workout.why}</p>
          {workout.items.map((item) => (
            <div className="planned" key={item.id}>
              <Thumb id={item.id} />
              <span>
                <b>{exercises[item.id]!.name}</b>
                <small className="white">
                  {item.sets} × {item.reps} com {kilos(item.kg)}
                </small>
                <small>{item.why}</small>
              </span>
            </div>
          ))}
          {children}
        </div>
      )}
    </div>
  );
}

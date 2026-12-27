import { useEffect, useId, useRef, useState, type KeyboardEvent } from "react";
import { equipment, possible, type EquipmentId } from "../equipment";
import { scenes } from "../landscape";
import { Bar, Button, Care, Chip, Icon, Round, Scene, SceneScreen, Thing } from "./parts";

const steps = (at: number, back?: () => void) => (
  <>
    {back && <Round icon="back" label="Voltar" className="veil" onClick={back} />}
    <Bar share={at / 13} parts={13} />
  </>
);
type Step = { onBack?: () => void; onNext?: () => void };

/** What the app asks before the first workout, from one of its questions on. */
export function Setup({ from }: { from: "pain" | "week" | "gym" }) {
  const all = ["pain", "week", "gym"] as const;
  const first = all.indexOf(from);
  const [at, setAt] = useState(first);
  const Screen = { pain: PainScreen, week: WeekScreen, gym: GymScreen }[all[at]!];
  return <Screen onBack={at > first ? () => setAt(at - 1) : undefined} onNext={() => setAt(at + 1)} />;
}

// --- The week ---

type Day = "Dá" | "Talvez" | "Nunca";
const kinds: Day[] = ["Dá", "Talvez", "Nunca"];
const names = ["Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo"];

/** See WeekStep in Onboarding.kt. */
function WeekScreen({ onBack, onNext }: Step) {
  const [week, setWeek] = useState<Day[]>(["Dá", "Dá", "Dá", "Dá", "Dá", "Talvez", "Nunca"]);
  const [times, setTimes] = useState(4);
  const room = week.filter((day) => day !== "Nunca").length;
  return (
    <SceneScreen
      scene="dusk" actor="athlete" sun={0.71} bar={steps(10, onBack)}
      title="Como é tua semana?" subtitle="Toca no dia pra trocar entre dá, talvez e nunca."
      footer={<Button disabled={times > room} onClick={onNext}>Continuar</Button>}
    >
      <div className="week">
        {week.map((day, i) => (
          <button key={names[i]} data-is={day} aria-label={`${names[i]}: ${day}`} className={i === 3 ? "nudge" : ""} onClick={() => setWeek(week.map((one, at) => (at === i ? kinds[(kinds.indexOf(one) + 1) % 3]! : one)))}>
            <small>{names[i]!.slice(0, 3)}</small>
            <span>{day === "Nunca" ? <i /> : <Scene key={day} place={day === "Dá" ? scenes.sunset : scenes.night} actor={null} sun={day === "Dá" ? 0.8 : 0.2} across={31} still />}</span>
            <small>{day}</small>
          </button>
        ))}
      </div>
      <h4 className="label">Quantos treinos por semana?</h4>
      <div className="count" role="group" aria-label="Quantos treinos por semana?">
        {[1, 2, 3, 4, 5, 6, 7].map((one) => (
          <Chip key={one} on={one === times} onClick={() => setTimes(one)}>
            {one}
          </Chip>
        ))}
      </div>
      <p className="small" role="status">
        {room === 0 ? "Libera pelo menos um dia." : times > room ? `Só cabem ${room} com os dias que tu marcou.` : times === 1 ? "Um por semana mantém. Dois já fazem crescer." : times <= 3 ? "Dá pra treinar o corpo todo em cada um." : times >= 6 ? "Quase todo dia. O descanso vai entrar na conta." : "Dá pra pegar cada músculo duas vezes na semana."}
      </p>
    </SceneScreen>
  );
}

// --- What hurts ---

type Side = "Left" | "Right";
type Figure = { reach: number; outline: string; pieces: { part: string; side: Side | null; path: string }[]; joints: { part: string; side: Side; x: number; y: number }[] };
type Body = { front: Figure; back: Figure };
/** The names of Body.kt: what one is called, whether it is a she, and whether left and right are worth telling apart. */
const parts: Record<string, [name: string, she?: 1, single?: 1]> = {
  Chest: ["Peito", , 1], Shoulders: ["Ombro"], Traps: ["Trapézio"], Back: ["Costas", , 1], LowerBack: ["Lombar", , 1], Biceps: ["Bíceps"], Triceps: ["Tríceps"], Forearms: ["Antebraço"],
  Abs: ["Abdômen", , 1], Obliques: ["Oblíquo"], Glutes: ["Glúteo"], Quads: ["Quadríceps"], Hamstrings: ["Posterior"], Adductors: ["Adutor"], Calves: ["Panturrilha", 1],
  Neck: ["Pescoço", , 1], Elbow: ["Cotovelo"], Wrist: ["Punho"], Hip: ["Quadril"], Knee: ["Joelho"], Shin: ["Canela", 1], Ankle: ["Tornozelo"], Hand: ["Mão", 1], Foot: ["Pé"],
};
const called = (part: string, side: Side | null) => {
  const [name, she, single] = parts[part] ?? [];
  if (!name || single || !side) return name;
  return `${name} ${(side === "Left" ? "esquerd" : "direit") + (she ? "a" : "o")}`;
};
const aches = ["Incomoda", "No treino", "Sempre"] as const;
type Ache = (typeof aches)[number];

/** See PainStep.kt and BodyMap.kt. */
function PainScreen({ onBack, onNext }: Step) {
  const [body, setBody] = useState<Body | null>(null);
  const [pains, setPains] = useState<Record<string, Ache>>({ "Joelho direito": "Incomoda" });
  const [open, setOpen] = useState<string | undefined>("Joelho direito");
  const [urgent, setUrgent] = useState(false);
  useEffect(() => {
    let gone = false;
    fetch("/assets/body.json")
      .then((answer) => answer.json())
      .then((found: Body) => gone || setBody(found))
      .catch(() => {});
    return () => {
      gone = true;
    };
  }, []);
  function tap(name: string) {
    if (name in pains) {
      const { [name]: _, ...rest } = pains;
      setPains(rest);
      setOpen(Object.keys(rest).at(-1));
    } else {
      setPains({ ...pains, [name]: "No treino" });
      setOpen(name);
      // A muscle or the heart, this is not the place to tell them apart.
      if (name === "Peito") setUrgent(true);
    }
  }
  const none = !Object.keys(pains).length;
  return (
    <SceneScreen
      scene="dusk" actor="athlete" sun={0.64} bar={steps(9, onBack)} tall={urgent ? 60 : 118} title="Onde dói?" subtitle="Toca no músculo ou na junta."
      footer={<Button onClick={onNext}>{none && !urgent ? "Nada dói" : "Continuar"}</Button>}
    >
      <div className="figures-of" data-small={urgent} role="group" aria-label="Corpo de frente e de costas">
        {body && <Figures body={body} pains={pains} onTap={tap} />}
      </div>
      <div className="aches" aria-live="polite">
        {open ? (
          <>
            <p>
              {Object.keys(pains).slice(-3).map((name) => (
                <button key={name} aria-pressed={name === open} onClick={() => setOpen(name)}>
                  {name}
                </button>
              ))}
            </p>
            <div className="count" role="group" aria-label={`Quanto dói: ${open}`}>
              {aches.map((ache) => (
                <Chip key={ache} on={pains[open] === ache} onClick={() => setPains({ ...pains, [open]: ache })}>
                  {ache}
                </Chip>
              ))}
            </div>
          </>
        ) : (
          <span className="muted">Se nada dói, só segue.</span>
        )}
      </div>
      <Chip className="center" on={urgent} onClick={() => setUrgent(!urgent)}>
        Dor no peito, tontura ou desmaio
      </Chip>
      {urgent && <Care />}
    </SceneScreen>
  );
}

function Figures({ body, pains, onTap }: { body: Body; pains: Record<string, Ache>; onTap: (name: string) => void }) {
  const id = useId();
  const box = useRef<HTMLDivElement>(null);
  const [at, setAt] = useState("Ombro direito");
  const seen = new Set<string>();
  // One stop for the Tab key, and the arrows from part to part.
  function key(event: KeyboardEvent) {
    const all = [...box.current!.querySelectorAll<SVGGElement>("[data-name]")];
    const now = all.findIndex((one) => one.dataset.name === at);
    const way = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[event.key];
    if (way) {
      const next = all[(now + way + all.length) % all.length]!;
      setAt(next.dataset.name!);
      next.focus({ preventScroll: true });
    } else if (event.key === " " || event.key === "Enter") onTap(at);
    else return;
    event.preventDefault();
  }
  return (
    <div ref={box} onKeyDown={key}>
      <svg width="0" height="0" aria-hidden="true">
        {(["skin", "Incomoda", "No treino", "Sempre"] as const).map((kind) => (
          <linearGradient key={kind} id={id + kind[0]} className={"lit " + kind.replace(" ", "-")} x1="0" y1="0" x2="0" y2={kind === "skin" ? 1000 : 1} gradientUnits={kind === "skin" ? "userSpaceOnUse" : "objectBoundingBox"}>
            <stop offset="0" />
            <stop offset="0.5" />
            <stop offset="1" />
          </linearGradient>
        ))}
      </svg>
      {[body.front, body.back].map((figure, i) => {
        const groups = new Map<string, Figure["pieces"]>();
        for (const piece of figure.pieces) {
          const name = called(piece.part, piece.side) ?? "";
          groups.set(name, [...(groups.get(name) ?? []), piece]);
        }
        const paint = (name: string) => `url(#${id + (pains[name]?.[0] ?? "s")})`;
        const press = (name: string) => {
          const again = seen.has(name);
          seen.add(name);
          const pointer = { onClick: () => (setAt(name), onTap(name)), "data-on": name in pains };
          return again ? pointer : { ...pointer, "data-name": name, role: "checkbox", "aria-label": name, "aria-checked": name in pains, tabIndex: name === at ? 0 : -1 };
        };
        return (
          <svg key={i} viewBox={`${-figure.reach} 0 ${figure.reach * 2} 1000`}>
            <path className="outline" d={figure.outline} />
            {[...groups].map(([name, pieces]) => (
              <g key={name} {...(name ? press(name) : {})} fill={paint(name)}>
                {pieces.map(({ path }, at) => (
                  <path key={at} d={path} />
                ))}
              </g>
            ))}
            {figure.joints.map(({ part, side, x, y }) => {
              const name = called(part, side)!;
              return (
                <g key={name} className="joint" {...press(name)}>
                  <circle cx={x} cy={y} r="34" />
                  <circle cx={x} cy={y} r="10.5" />
                </g>
              );
            })}
          </svg>
        );
      })}
    </div>
  );
}

// --- What the gym has ---

type Has = "yes" | "no" | "unsure";
const order: EquipmentId[] = ["Dumbbells", "Barbell", "Bench", "SquatRack", "PullUpBar", "LatPulldown", "CableCrossover", "LegPress", "LegExtension", "LegCurl", "Treadmill", "ExerciseBike", "Elliptical", "Rower"];
const things = order.map((id) => equipment.find((one) => one.id === id)!);
const answers = [["no", "close", "Não tem"], ["unsure", "unsure", "Não sei"], ["yes", "check", "Tem"]] as const;

/** See EquipmentList in GymScreen.kt, and the numbers that MakeScreen.kt shows before the plan. */
function GymScreen({ onBack }: Step) {
  const [has, setHas] = useState<Record<string, Has>>(() => Object.fromEntries(order.map((id) => [id, id === "Barbell" ? "no" : id === "Bench" ? "unsure" : "yes"])));
  const [saved, setSaved] = useState(false);
  const there = things.filter(({ id }) => has[id] === "yes");
  const doubts = things.filter(({ id }) => has[id] === "unsure");
  if (saved)
    return (
      <SceneScreen
        scene="sunset" actor="athlete" sun={0.85} title="Pronto pra montar o treino" subtitle="Já te conheço e já sei o que tem na academia. Monto um mês inteiro, semana por semana."
        footer={<Button onClick={() => setSaved(false)}>Editar academia</Button>}
      >
        <div className="card gym">
          <h4 className="title">Tua academia</h4>
          <p className="small">
            {there.length} de {things.length} aparelhos
          </p>
          <div>
            {there.map(({ id, model }) => (
              <Thing key={id} model={model} />
            ))}
          </div>
          <p className="fits">
            <Icon of="check" />
            {possible(there.map(({ id }) => id)).length} exercícios dá pra fazer na tua academia
          </p>
          {doubts.length > 0 && <p className="small">{doubts.length === 1 ? `Ficou um aparelho na dúvida: ${doubts[0]!.name.toLowerCase()}.` : `Ficaram ${doubts.length} aparelhos na dúvida.`}</p>}
        </div>
      </SceneScreen>
    );
  return (
    <SceneScreen
      scene="sunset" actor="dog" sun={1} tall={92} bar={onBack && <Round icon="back" label="Voltar" className="veil" onClick={onBack} />} title="O que tem na tua academia" subtitle="Na dúvida, deixa em não sei. Eu não uso o aparelho e te pergunto de novo quando tu estiver lá."
      footer={
        <Button disabled={!there.length} onClick={() => setSaved(true)}>
          {there.length ? "Salvar academia" : "Marca o que ela tem"}
        </Button>
      }
    >
      <ul className="gym-list">
        {things.map(({ id, model, name }) => (
          <li key={id}>
            <Thing model={model} />
            <b>{name}</b>
            <span role="group" aria-label={name}>
              {answers.map(([kind, icon, label]) => (
                <button key={kind} data-is={kind} className={id === "Barbell" && kind === "yes" ? "nudge" : ""} aria-pressed={has[id] === kind} aria-label={`${name}: ${label}`} onClick={() => setHas({ ...has, [id]: kind })}>
                  <Icon of={icon} />
                </button>
              ))}
            </span>
          </li>
        ))}
      </ul>
    </SceneScreen>
  );
}

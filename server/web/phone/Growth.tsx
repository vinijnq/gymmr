import { useContext, useMemo, useRef, useState, type CSSProperties, type KeyboardEvent, type PointerEvent } from "react";
import { Brand, Round, SceneScreen, Thumb, useLook } from "./parts";
import { exercises, kilos, number, standIn, stepOf } from "./plan";

/** Four months of made-up workouts, one a week, the last one two days before the Wednesday of the site. */
const DAY = 86_400_000;
const LAST = Date.UTC(2026, 2, 9);
const months = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];
const history: [id: string, loads: number[], reps: number][] = [
  ["bench-press", [48, 50, 50, 52, 46, 52, 54, 54, 56, 48, 56, 58, 58, 60, 52, 60, 62], 8],
  ["squat", [64, 66, 66, 68, 60, 68, 70, 72, 72, 62, 74, 74, 76, 76, 66, 76, 76], 8],
  ["leg-press", [140, 140, 145, 145, 130, 150, 150, 150, 155, 135, 155, 155, 160, 160, 140, 160, 160], 12],
  ["lat-pulldown", [45, 45, 47.5, 47.5, 42.5, 47.5, 50, 50, 50, 45, 52.5, 52.5, 52.5, 52.5, 47.5, 52.5, 55], 10],
  ["incline-db-press", [18, 18, 18, 20, 16, 20, 20, 20, 20, 18, 22, 22, 22, 22, 20, 22, 22], 10],
];
type Mark = { at: number; kg: number };
const progressOf = ([id, loads, reps]: (typeof history)[number]) => {
  const marks: Mark[] = loads.map((kg, i) => ({ kg, at: LAST - (loads.length - 1 - i) * 7 * DAY }));
  // A light day in between is not a step back, so it is the best of the last three.
  const now = Math.max(...loads.slice(-3));
  return { id, reps, marks, now, top: Math.max(...loads), change: now - loads[0]! };
};
type Progress = ReturnType<typeof progressOf>;
/** What went up, with what the gym has. */
export function progressIn(room: readonly string[] | null): Progress[] {
  const taken = room ? history.map(([id]) => id).filter((id) => standIn(id, room)?.[0] === id) : [];
  const there = history.flatMap(([id, loads, reps]): typeof history => {
    if (!room || taken.includes(id)) return [[id, loads, reps]];
    const [other, share] = standIn(id, room, taken) ?? [];
    if (!other || !share) return [];
    taken.push(other);
    const step = stepOf(other);
    const own = loads.map((kg) => Math.max(step, Math.round((kg * share) / step) * step));
    return own.at(-1)! > own[0]! ? [[other, own, reps]] : [];
  });
  return (there.length < 2 ? history : there).map(progressOf);
}
const short = (at: number) => `${new Date(at).getUTCDate()} de ${months[new Date(at).getUTCMonth()]!.slice(0, 3)}`;
function useProgress() {
  const room = useContext(Brand)?.room ?? null;
  return useMemo(() => {
    const progress = progressIn(room);
    const star = [...progress].sort((a, b) => b.change / b.marks[0]!.kg - a.change / a.marks[0]!.kg)[0]!;
    return { progress, words: `${exercises[star.id]!.name} foi o que mais subiu: +${kilos(star.change)} desde ${short(star.marks[0]!.at)}.` };
  }, [room]);
}

/** The way in, from the plan. */
export function Growth({ onOpen }: { onOpen: () => void }) {
  const { style } = useLook("valley");
  const { words } = useProgress();
  return (
    <button className="growth" style={style} onClick={onOpen}>
      <b>Evolução</b>
      <span>{words}</span>
    </button>
  );
}

/** How every exercise is going, and one of them up close. See ProgressScreen.kt. */
export function ProgressScreen({ onBack }: { onBack?: () => void }) {
  const { progress, words } = useProgress();
  const [open, setPicked] = useState<Progress | null>(null);
  // The gym may lose the equipment of the one that is open.
  const picked = open && progress.includes(open) ? open : null;
  const back = picked ? () => setPicked(null) : onBack;
  return (
    <SceneScreen
      scene="valley" actor="dog" sun={picked ? 0.8 : 0.5} tall={picked ? 150 : 215}
      title={picked ? exercises[picked.id]!.name : "Evolução"}
      subtitle={picked ? `+${kilos(picked.change)} desde ${short(picked.marks[0]!.at)}.` : words}
      bar={back && <Round icon="back" label="Voltar" className="veil" onClick={back} />}
    >
      {picked ? (
        <Closer one={picked} />
      ) : (
        <>
          <p className="small tap">Selecione um exercício para ver a evolução mensal.</p>
          <ul className="card growing">
            {progress.map((one, i) => (
              <li key={one.id}>
                <button className={i ? "" : "nudge"} onClick={() => setPicked(one)}>
                  <Thumb id={one.id} />
                  <span>
                    <b>{exercises[one.id]!.name}</b>
                    <small>{one.marks.length} treinos</small>
                  </span>
                  <span className="load">
                    <b>{kilos(one.now)}</b>
                    <small className="up">+{kilos(one.change)}</small>
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </SceneScreen>
  );
}

function Closer({ one }: { one: Progress }) {
  const best = new Map<number, number>();
  for (const { at, kg } of one.marks) {
    const month = new Date(at).getUTCMonth();
    best.set(month, Math.max(best.get(month) ?? 0, kg));
  }
  const rows = [...best].map(([month, kg], i, all) => ({ month, kg, by: i ? kg - all[i - 1]![1] : null })).reverse();
  return (
    <>
      <div className="figures">
        <p className="card">
          <small>Agora</small>
          <b>{kilos(one.now)}</b>
        </p>
        <p className="card">
          <small>Recorde</small>
          <b>{kilos(one.top)}</b>
        </p>
      </div>
      <Chart one={one} />
      <p className="small">Cada ponto é um treino: a série mais pesada.</p>
      <h4 className="title by-month">Mês a mês</h4>
      <ul className="card months">
        {rows.map(({ month, kg, by }) => (
          <li key={month}>
            <span>{months[month]![0]!.toUpperCase() + months[month]!.slice(1) + (month > 5 ? " de 2025" : "")}</span>
            <small className={by && by > 0 ? "up" : ""}>{by === null ? "primeira vez" : by > 0 ? `+${kilos(by)}` : by < 0 ? `−${kilos(-by)}` : "igual"}</small>
            <b>{kilos(kg)}</b>
          </li>
        ))}
      </ul>
    </>
  );
}

const WIDE = 371;
const HIGH = 190;
const plot = { w: WIDE - 34, h: HIGH - 22, pad: 6 };

/** A dot for every workout. Any of them can be read by touching it, sliding over it or with the arrows. */
function Chart({ one }: { one: Progress }) {
  const { marks } = one;
  const [picked, setPicked] = useState<number | null>(null);
  const box = useRef<SVGSVGElement>(null);
  const at = picked ?? marks.length - 1;
  const loads = marks.map(({ kg }) => kg);
  const lowest = Math.min(...loads);
  const highest = Math.max(...loads);
  // Never zoomed in so far that one more kilo looks like a mountain.
  const room = Math.max(highest * 0.25 - (highest - lowest), (highest - lowest) * 0.2, 2) / 2;
  const low = Math.max(0, Math.floor((lowest - room) / 2) * 2);
  const high = Math.max(low + 4, Math.ceil((highest + room) / 2) * 2);
  const spot = (i: number) => [plot.pad + (i / (marks.length - 1)) * (plot.w - 2 * plot.pad), plot.pad + ((high - marks[i]!.kg) / (high - low)) * (plot.h - 2 * plot.pad)] as const;
  const [x, y] = spot(at);
  const shown = marks[at]!;
  function touch(event: PointerEvent) {
    if (event.type === "pointermove" && !event.buttons) return;
    const { left, width } = box.current!.getBoundingClientRect();
    const across = ((event.clientX - left) / width) * WIDE;
    setPicked(Math.min(marks.length - 1, Math.max(0, Math.round((across / plot.w) * (marks.length - 1)))));
  }
  function key(event: KeyboardEvent) {
    const way = { ArrowLeft: -1, ArrowRight: 1 }[event.key];
    if (!way) return;
    event.preventDefault();
    setPicked(Math.min(marks.length - 1, Math.max(0, at + way)));
  }
  return (
    <div className="chart">
      <p className="small">
        <span>{`Seg, ${short(shown.at)}${new Date(shown.at).getUTCFullYear() === 2025 ? " de 2025" : ""}`}</span>
        <span className="white">{kilos(shown.kg)}</span>
      </p>
      <svg
        ref={box} viewBox={`0 0 ${WIDE} ${HIGH}`} style={{ touchAction: "pan-y" } as CSSProperties}
        role="slider" tabIndex={0} aria-label={`Carga de ${exercises[one.id]!.name} em cada treino`}
        aria-valuemin={0} aria-valuemax={marks.length - 1} aria-valuenow={at} aria-valuetext={`${short(shown.at)}, ${kilos(shown.kg)}`}
        onPointerDown={touch} onPointerMove={touch} onKeyDown={key}
      >
        {[low, (low + high) / 2, high].map((value, i) => {
          const line = plot.h - plot.pad - (i / 2) * (plot.h - 2 * plot.pad);
          return (
            <g key={value}>
              <path className="grid" d={`M0 ${line}H${plot.w}`} />
              <text x={WIDE} y={line + 4} textAnchor="end">
                {number(value)}
              </text>
            </g>
          );
        })}
        <text x="0" y={HIGH - 3}>
          {short(marks[0]!.at)}
        </text>
        <text x={plot.w} y={HIGH - 3} textAnchor="end">
          hoje
        </text>
        {picked !== null && <path className="grid" d={`M${x} 0V${plot.h}`} />}
        <path className="line-of" d={"M" + marks.map((_, i) => spot(i).map((n) => n.toFixed(1)).join(" ")).join("L")} />
        {marks.map((mark, i) => (
          <circle key={mark.at} cx={spot(i)[0]} cy={spot(i)[1]} r="3" />
        ))}
        <circle className="ring" cx={x} cy={y} r="6" />
      </svg>
    </div>
  );
}

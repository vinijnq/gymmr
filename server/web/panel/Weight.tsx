import { useEffect, useRef, useState, type PointerEvent } from "react";
import { dayOf, said } from "./api";

type Point = { day: string; kg: number };
const HEIGHT = 220;
const PAD = { top: 26, right: 74, bottom: 30, left: 44 };
const at = (day: string) => Date.parse(`${day}T00:00:00Z`);

/** Round steps, at most four of them. */
function ticksOf(low: number, high: number) {
  const step = [0.5, 1, 2, 5, 10, 20, 50, 100].find((one) => (high - low) / one <= 4) ?? 200;
  const first = Math.ceil(low / step) * step;
  return Array.from({ length: Math.floor((high - first) / step) + 1 }, (_, i) => first + i * step);
}

export function WeightChart({ points }: { points: Point[] }) {
  const box = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(640);
  const [seen, setSeen] = useState<number>();
  useEffect(() => {
    const watch = new ResizeObserver(([entry]) => setWidth(entry!.contentRect.width));
    watch.observe(box.current!);
    return () => watch.disconnect();
  }, []);
  const values = points.map(({ kg }) => kg);
  const [low, high] = [Math.min(...values) - 1, Math.max(...values) + 1];
  const [from, to] = [at(points[0]!.day), at(points.at(-1)!.day)];
  const x = (day: string) => PAD.left + ((at(day) - from) / (to - from || 1)) * (width - PAD.left - PAD.right);
  const y = (kg: number) => PAD.top + ((high - kg) / (high - low)) * (HEIGHT - PAD.top - PAD.bottom);
  const last = points.at(-1)!;
  const shown = seen === undefined ? undefined : points[seen];

  function point(event: PointerEvent) {
    const across = event.clientX - box.current!.getBoundingClientRect().left;
    setSeen(points.reduce((best, one, i) => (Math.abs(x(one.day) - across) < Math.abs(x(points[best]!.day) - across) ? i : best), 0));
  }
  return (
    <div
      className="chart"
      ref={box}
      role="img"
      tabIndex={0}
      aria-label={`Peso de ${dayOf(points[0]!.day)} a ${dayOf(last.day)}: de ${said(points[0]!.kg)} para ${said(last.kg)} quilos. Todos os dias estão na lista abaixo.`}
      onPointerMove={point}
      onPointerDown={point}
      onPointerLeave={() => setSeen(undefined)}
      onBlur={() => setSeen(undefined)}
      onKeyDown={(event) => {
        const step = event.key === "ArrowLeft" ? -1 : event.key === "ArrowRight" ? 1 : 0;
        if (!step) return;
        event.preventDefault();
        setSeen(Math.min(points.length - 1, Math.max(0, (seen ?? points.length) + step)));
      }}
    >
      <svg width={width} height={HEIGHT} aria-hidden="true">
        {ticksOf(low, high).map((tick) => (
          <g key={tick}>
            <line x1={PAD.left} x2={width - PAD.right} y1={y(tick)} y2={y(tick)} className="grid" />
            <text x={PAD.left - 10} y={y(tick)} dy="0.35em" textAnchor="end">
              {said(tick)}
            </text>
          </g>
        ))}
        <text x={PAD.left} y={HEIGHT - 6}>
          {dayOf(points[0]!.day)}
        </text>
        <text x={width - PAD.right} y={HEIGHT - 6} textAnchor="end">
          {dayOf(last.day)}
        </text>
        {shown && <line x1={x(shown.day)} x2={x(shown.day)} y1={PAD.top} y2={HEIGHT - PAD.bottom} className="cross" />}
        <polyline points={points.map(({ day, kg }) => `${x(day)},${y(kg)}`).join(" ")} />
        <circle cx={x((shown ?? last).day)} cy={y((shown ?? last).kg)} r="5" />
        <text x={x(last.day) + 12} y={y(last.kg)} dy="0.35em" className="end">
          {said(last.kg)} kg
        </text>
      </svg>
      {shown && (
        <p className="tip" style={{ left: Math.min(Math.max(x(shown.day), 50), width - 50) }}>
          <b>{said(shown.kg)} kg</b> {dayOf(shown.day)}
        </p>
      )}
    </div>
  );
}

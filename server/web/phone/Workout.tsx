import { useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { adjust, answer, asks, busy, complete, current, doneSets, easier, fewer, first, hurry, hurts, moreRest, over, placesAround, skipRest, totalSets, undo, undoSet, type Feel, type Session } from "./session";
import { clock, eachOf, exercises, kilos, lastOf, number, stepOf } from "./plan";
import { Drawing, useStrip } from "./Drawing";
import { Bar, Body, Brand, Button, Care, Chip, Icon, Round, Scene, SceneScreen, Thinking, Thumb, useLook } from "./parts";

const feels: Feel[] = ["Fácil", "Na medida", "Pesado"];

/** Seconds left, by the clock on the wall. */
function useRest(until: number) {
  const [now, setNow] = useState(0);
  useEffect(() => {
    if (!until) return;
    setNow(Date.now());
    const timer = setInterval(() => setNow(Date.now()), 200);
    return () => clearInterval(timer);
  }, [until]);
  return until ? Math.max(0, Math.ceil((until - Math.max(now, Date.now())) / 1000)) : 0;
}

/** The workout going on, one exercise at a time. See SessionScreen.kt. */
export function WorkoutScreen({ session, change, onClose, onEnd, hint }: {
  session: Session;
  change: (step: (session: Session) => Session) => void;
  onClose: () => void;
  /** @param saved whether there was anything to keep. */
  onEnd: (saved: boolean) => void;
  /** The button that calls for a first touch. */
  hint?: "feel" | "heavy" | "talk";
}) {
  const { place, style } = useLook(session.workout.scene);
  const [sheet, setSheet] = useState<"list" | "pain" | null>(null);
  const [ending, setEnding] = useState(false);
  const rest = useRest(session.restUntil);
  const block = current(session);
  const strip = useStrip(block?.id);

  if (session.stopped)
    return (
      <SceneScreen
        scene="night" actor="dog" sun={0.4} title="Pare e sente-se" subtitle="Treino interrompido. Respire devagar e avise alguém por perto."
        footer={
          <>
            <Button onClick={() => onEnd(doneSets(session) > 0)}>Encerrar treino</Button>
            <button className="text" onClick={() => change((now) => ({ ...now, stopped: false }))}>
              Toquei sem querer, tô bem
            </button>
          </>
        }
      >
        <Care />
      </SceneScreen>
    );
  if (!block || ending) return <Summary session={session} onEnd={onEnd} onBack={() => (block ? setEnding(false) : change(undoSet))} />;

  const exercise = exercises[block.id]!;
  const set = block.done.length + 1;
  const reps = session.repsNow ?? block.reps;
  const step = stepOf(block.id);
  return (
    <div className="face workout" style={style}>
      <div className="sky" data-drawn={strip !== null}>
        <Scene place={place} actor={strip === null ? "athlete" : "guest"} sun={doneSets(session) / totalSets(session)} at={0.62} ceiling={90} />
        {strip && <Drawing key={block.id} strip={strip} />}
        <div className="over">
          <Round icon="back" label="Voltar pro início, o treino fica salvo" className="veil" onClick={onClose} />
          <button className="pill veil" onClick={() => setSheet("list")} aria-label="Ver o treino todo">
            <Icon of="list" />
            {session.blocks.filter(over).length + 1} de {session.blocks.length}
          </button>
        </div>
      </div>
      <div className="column">
        <div className="naming">
          <span>
            {rest > 0 && "Depois do descanso, série "}
            {rest === 0 && "Série "}
            {set} de {block.sets}
          </span>
          <span className="sets" aria-hidden="true">
            {Array.from({ length: block.sets }, (_, i) => (
              <i key={i} data-is={i < block.done.length ? "done" : i === block.done.length ? "now" : "next"} />
            ))}
          </span>
        </div>
        <h4 className="title">{exercise.name}</h4>
        {!session.note && <p className="small">{exercise.cue}</p>}
        {rest > 0 ? (
          <>
            <div className="resting">
              <div>
                <p role="timer">
                  <span className="small">Descansa</span>
                  <b>{clock(rest)}</b>
                </p>
                <p>
                  <strong>{block.reps} repetições</strong>
                  <strong>{kilos(block.kg)}</strong>
                  <span className="small">{eachOf(block.id)}</span>
                </p>
              </div>
              <Bar share={rest / Math.max(1, session.restFor)} />
            </div>
            <div className="asked">
              <span>Aviso no fim do descanso</span>
              <Undo onClick={() => change(undoSet)}>Desfazer série</Undo>
            </div>
            <div className="feels">
              <Button outlined onClick={() => change(moreRest)}>
                +30 s
              </Button>
              <Button className="grow" onClick={() => change(skipRest)}>
                Continuar treino
              </Button>
            </div>
          </>
        ) : (
          <>
            <div className="dials">
              <Dial value={number(block.kg)} unit={"kg " + eachOf(block.id)} what="carga" step={(way) => change((now) => adjust(now, current(now)!.kg + way * step, now.repsNow ?? current(now)!.reps))} />
              <Dial value={String(reps)} unit="repetições" what="repetições" step={(way) => change((now) => adjust(now, current(now)!.kg, (now.repsNow ?? current(now)!.reps) + way))} />
            </div>
            <div className="asked">
              <span>Como foi a série?</span>
              {session.order.length > 0 && <Undo onClick={() => change(undoSet)}>Desfazer série</Undo>}
            </div>
            <div className="feels">
              {feels.map((feel) => (
                <Button key={feel} outlined={feel !== "Na medida"} className={hint === "feel" && feel === "Na medida" ? "nudge" : ""} onClick={() => change((now) => complete(now, feel, Date.now()))}>
                  {feel}
                </Button>
              ))}
            </div>
          </>
        )}
        <Asking session={session} change={change} onPain={() => setSheet("pain")} hint={hint} />
      </div>
      {sheet && (
        <Sheet onClose={() => setSheet(null)}>
          {sheet === "list" ? (
            <>
              <h4 className="title">{session.workout.title}</h4>
              <p className="small">Selecione um exercício para começar agora.</p>
              <ul className="picks">
                {session.blocks.map((one) => (
                  <li key={one.key}>
                    <button
                      disabled={over(one) || one === block}
                      data-done={over(one)}
                      onClick={() => {
                        change((now) => first(now, one.key));
                        setSheet(null);
                      }}
                    >
                      <Thumb id={one.id} />
                      <span>
                        <b data-now={one === block}>{exercises[one.id]!.name}</b>
                        <small>
                          {one.sets} × {one.reps} com {kilos(over(one) ? one.done.at(-1)!.kg : one.kg)}
                        </small>
                      </span>
                      {over(one) ? <Icon of="check" /> : <small>{one === block ? "Agora" : `${one.done.length}/${one.sets}`}</small>}
                    </button>
                  </li>
                ))}
              </ul>
              {block.why && (
                <div className="card why">
                  <small>Por que essa carga</small>
                  <p>{block.why}</p>
                </div>
              )}
              <Button outlined onClick={() => (setSheet(null), setEnding(true))}>
                Encerrar treino
              </Button>
            </>
          ) : (
            <>
              <h4 className="title">Onde sente dor?</h4>
              <p className="small">Tiro do treino o que força esse lugar. Ardência no fim da série é normal, dor em junta não.</p>
              <div className="flow">
                {placesAround(block.id).map(([label, part]) => (
                  <Chip
                    key={part}
                    onClick={() => {
                      change((now) => hurts(now, label, part));
                      setSheet(null);
                    }}
                  >
                    {label}
                  </Chip>
                ))}
              </div>
              <Button onClick={() => (setSheet(null), change((now) => ({ ...now, stopped: true, restUntil: 0 })))}>Dor no peito, tontura ou falta de ar</Button>
            </>
          )}
        </Sheet>
      )}
    </div>
  );
}

const Undo = ({ onClick, children }: { onClick: () => void; children: ReactNode }) => (
  <button className="undo" onClick={onClick}>
    <Icon of="undo" />
    {children}
  </button>
);

/** A number with a big minus and a big plus under it. Holding one keeps going, faster and faster. */
function Dial({ value, unit, what, step }: { value: string; unit: string; what: string; step: (way: 1 | -1) => void }) {
  const timer = useRef(0);
  const held = useRef(false);
  const latest = useRef(step);
  latest.current = step;
  const stop = () => clearTimeout(timer.current);
  useEffect(() => stop, []);
  const hold = (way: 1 | -1, wait = 420) => {
    timer.current = window.setTimeout(() => {
      held.current = true;
      latest.current(way);
      hold(way, Math.max(70, wait * 0.7));
    }, wait);
  };
  const button = (way: 1 | -1) => (
    <button
      aria-label={(way < 0 ? "Menos " : "Mais ") + what}
      onPointerDown={() => (stop(), (held.current = false), hold(way))}
      onPointerUp={stop}
      onPointerLeave={stop}
      onPointerCancel={stop}
      onContextMenu={(event) => event.preventDefault()}
      onClick={() => (held.current ? (held.current = false) : step(way))}
    >
      <Icon of={way < 0 ? "minus" : "plus"} />
    </button>
  );
  return (
    <div className="dial">
      <p aria-live="polite">
        <b>{value}</b>
        <span className="small">{unit}</span>
      </p>
      {button(-1)}
      {button(1)}
    </div>
  );
}

/** What the coach did and said, the quick buttons, and the way to talk to it. */
function Asking({ session, change, onPain, hint }: { session: Session; change: (step: (session: Session) => Session) => void; onPain: () => void; hint?: string }) {
  const [asked, setAsked] = useState(0);
  const [thinking, setThinking] = useState(false);
  const timer = useRef(0);
  useEffect(() => () => clearTimeout(timer.current), []);
  const ask = asks[asked];
  const coach = useContext(Brand)?.coach.trim();
  const { note } = session;
  function send() {
    if (!ask || thinking) return;
    setThinking(true);
    timer.current = window.setTimeout(() => {
      setThinking(false);
      setAsked(asked + 1);
      change((now) => answer(now, ask));
    }, 1300);
  }
  return (
    <>
      {note || thinking ? (
        <div className="note">
          <div role="status">
            {!thinking &&
              note!.changes.map((words) => (
                <p key={words}>
                  <Icon of="check" />
                  <b>{words}</b>
                </p>
              ))}
            {coach && (thinking || note!.say) && <small className="who">{coach}</small>}
            {thinking ? <Thinking /> : note!.say && <p>{note!.say}</p>}
          </div>
          {!thinking && (
            <button aria-label="Fechar" onClick={() => change((now) => ({ ...now, note: null }))}>
              <Icon of="close" />
            </button>
          )}
          {!thinking && note!.changes.length > 0 && (
            <button className="take-back" onClick={() => change(undo)}>
              <Icon of="undo" />
              Desfazer
            </button>
          )}
        </div>
      ) : (
        <div className="quick" role="group" aria-label="O que aconteceu">
          <Chip className={hint === "heavy" ? "nudge" : ""} onClick={() => change(easier)}>
            Tá pesado
          </Chip>
          <Chip onClick={() => change(busy)}>Aparelho ocupado</Chip>
          <Chip onClick={onPain}>Tá doendo</Chip>
          <Chip onClick={() => change(fewer)}>Menos repetições</Chip>
          <Chip onClick={() => change(hurry)}>Pouco tempo</Chip>
          <Chip onClick={() => change((now) => ({ ...now, stopped: true, restUntil: 0 }))}>Passando mal</Chip>
        </div>
      )}
      <div className="talk">
        <button className="says" data-empty={!ask} disabled={!ask || thinking} onClick={send}>
          {thinking || !ask ? `Fala com ${coach || "o coach"}` : ask}
        </button>
        <Round icon="send" label="Enviar" className={"big accent" + (hint === "talk" ? " nudge" : "")} disabled={!ask || thinking} onClick={send} />
      </div>
    </>
  );
}

/** Comes up from the bottom, where the thumb is. */
export function Sheet({ onClose, children }: { onClose: () => void; children: ReactNode }) {
  const box = useRef<HTMLDivElement>(null);
  useEffect(() => {
    box.current!.focus({ preventScroll: true });
  }, []);
  return (
    <div className="drawer" onKeyDown={(event) => event.key === "Escape" && onClose()}>
      <button className="behind" aria-label="Fechar" tabIndex={-1} onClick={onClose} />
      <div ref={box} role="dialog" tabIndex={-1}>
        <Body>{children}</Body>
      </div>
    </div>
  );
}

function Summary({ session, onEnd, onBack }: { session: Session; onEnd: (saved: boolean) => void; onBack: () => void }) {
  const sets = doneSets(session);
  const finished = !current(session);
  return (
    <SceneScreen
      scene={session.workout.scene} actor="dog" sun={sets / Math.max(1, totalSets(session))}
      title={finished ? "Treino feito." : "Fechar por hoje?"}
      subtitle={`${sets} ${sets === 1 ? "série" : "séries"}` + (finished ? "" : `, de ${totalSets(session)} planejadas`)}
      footer={
        <>
          <Button onClick={() => onEnd(sets > 0)}>{sets ? "Salvar treino" : "Sair sem salvar"}</Button>
          <button className="text" onClick={onBack}>
            {finished ? "Desfazer última série" : "Continuar treinando"}
          </button>
        </>
      }
    >
      <ul className="done-list">
        {session.blocks
          .filter((block) => block.done.length)
          .map((block) => {
            const up = Math.max(...block.done.map(({ kg }) => kg)) - (lastOf(block) ?? Infinity);
            return (
              <li key={block.key}>
                <Thumb id={block.id} />
                <span>
                  <b>{exercises[block.id]!.name}</b>
                  <small>{block.done.map(({ kg, reps }) => `${reps}×${number(kg)}`).join("  ")}</small>
                </span>
                {up > 0 && <em>+{kilos(up)}</em>}
              </li>
            );
          })}
      </ul>
    </SceneScreen>
  );
}

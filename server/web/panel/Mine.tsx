import { useState } from "react";
import type { Measure, Mine as Data } from "../../src/mine";
import { ask, count, dayOf, type Me, said, useAsk } from "./api";
import { Loading, Switch } from "./parts";
import { WeightChart } from "./Weight";

const DAYS = ["Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo"];
const FIRST = 12;

export function Mine({ me, changed }: { me: Me; changed: () => void }) {
  const { data, failed, again } = useAsk<Data>("/mine");
  if (!data) return <Loading failed={failed} again={again} />;
  const { month, progress, weight, diet, numbersOff } = data;
  const nothing = !month && !progress.length && !weight && !diet;
  return (
    <>
      <div className="title">
        <h1>{month?.title ?? "Meu treino"}</h1>
      </div>
      {month && <p className="lede">{month.why}</p>}
      {nothing && (
        <p className="lede">
          {me.app
            ? "Ainda não tem nada teu aqui. Entra no app com esta mesma conta e monta teu treino: ele aparece nesta página."
            : "O app ainda não foi liberado para a tua conta. Quando a tua academia avisar, entra nele com este mesmo e-mail."}
        </p>
      )}
      {month && <Weeks month={month} today={data.today} />}
      {progress.length > 0 && <Evolution all={progress} />}
      {weight && <Weight {...weight} />}
      {diet && <Diet {...diet} />}
      {numbersOff && <p className="note">Peso, calorias e metas ficam escondidos aqui, do mesmo jeito que no app.</p>}
      {me.memberships.length > 0 && <Sharing me={me} changed={changed} />}
      <p className="note">Aqui é só para ver. Para mudar o treino, anotar comida ou apagar teus dados, usa o app.</p>
    </>
  );
}

type Month = NonNullable<Data["month"]>;
type Workout = Month["weeks"][number]["workouts"][number];

function Weeks({ month, today }: { month: Month; today: string }) {
  const now = month.weeks.findLastIndex((week) => week.start <= today);
  const [at, setAt] = useState(Math.max(0, now));
  const week = month.weeks[at]!;
  const next = week.workouts.find((workout) => !workout.done)?.id;
  return (
    <section className="weeks">
      <h2 className="hidden">Treinos do mês</h2>
      <div className="tabs" role="group" aria-label="Semana">
        {month.weeks.map(({ number, start }, i) => (
          <button key={start} aria-pressed={i === at} onClick={() => setAt(i)}>
            Semana {number}
            <small>{dayOf(start)}</small>
          </button>
        ))}
      </div>
      <p className="focus">{week.focus}</p>
      {/* The key opens the right workout again when the week changes. */}
      <div key={at}>
        {week.workouts.map((workout) => (
          <details key={workout.id} open={workout.id === next}>
            <summary>
              <span>
                {workout.title}
                <small>
                  {DAYS[workout.day]}, {workout.minutes} min
                </small>
              </span>
              {workout.done && <b className="done">Feito</b>}
            </summary>
            <Items of={workout} />
          </details>
        ))}
      </div>
    </section>
  );
}

const units = { reps: "", s: " s", min: " min" };
const measured = (value: number, measure: Measure) =>
  measure === "kg" ? `${said(value)} kg` : measure === "reps" ? count(value, "repetição", "repetições") : `${said(value)} ${measure}`;

function Items({ of }: { of: Workout }) {
  return (
    <table className="list items">
      <thead className="hidden">
        <tr>
          <th>Exercício</th>
          <th>Séries</th>
          <th>Carga</th>
        </tr>
      </thead>
      <tbody>
        {of.items.map(({ id, name, sets, reps, unit, kg, each }) => (
          <tr key={id}>
            <th scope="row">{name}</th>
            <td>{unit === "min" && sets === 1 ? `${reps} min` : `${sets} × ${reps}${units[unit]}`}</td>
            <td>{kg !== null && `${said(kg)} kg${each ? " em cada mão" : ""}`}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function Evolution({ all }: { all: Data["progress"] }) {
  const [whole, setWhole] = useState(false);
  return (
    <section>
      <h2>Evolução</h2>
      <table className="list evolution">
        <thead>
          <tr>
            <th>Exercício</th>
            <th className="wide">No começo</th>
            <th>Agora</th>
            <th>Mudou</th>
            <th className="wide">Última vez</th>
          </tr>
        </thead>
        <tbody>
          {(whole ? all : all.slice(0, FIRST)).map(({ id, name, measure, times, first, last, day }) => {
            const change = last - first;
            return (
              <tr key={id}>
                <th scope="row">{name}</th>
                <td className="wide">{measured(first, measure)}</td>
                <td>{measured(last, measure)}</td>
                <td className={change > 0 ? "up" : undefined}>
                  {times < 2 ? "Primeira vez" : change === 0 ? "Igual" : `${change > 0 ? "+" : "−"}${said(Math.abs(change))}${measure === "reps" ? "" : ` ${measure}`}`}
                </td>
                <td className="wide">{dayOf(day)}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
      {!whole && all.length > FIRST && (
        <button className="link" onClick={() => setWhole(true)}>
          Ver os {all.length} exercícios
        </button>
      )}
      <p className="note">Conta a melhor série de cada treino. “Agora” é a melhor das últimas três vezes.</p>
    </section>
  );
}

function Weight({ now, all }: NonNullable<Data["weight"]>) {
  const going = now?.perWeek ?? null;
  return (
    <section>
      <h2>Peso</h2>
      {now && (
        <p className="lead">
          <strong>{said(now.kg)} kg</strong>
          {going === null
            ? "na média da semana da última pesagem. Com 4 pesagens em 10 dias já dá para dizer para onde vai."
            : Math.abs(going) <= (now.margin ?? 0)
              ? "na média da última semana. Peso parado nas últimas quatro."
              : `na média da última semana, ${going > 0 ? "subindo" : "descendo"} uns ${Math.round(Math.abs(going) * 100) * 10} g por semana.`}
        </p>
      )}
      {all.length > 1 && <WeightChart points={all} />}
      <details>
        <summary>Todas as pesagens</summary>
        <table className="list">
          <thead className="hidden">
            <tr>
              <th>Dia</th>
              <th>Peso</th>
            </tr>
          </thead>
          <tbody>
            {all.toReversed().map(({ day, kg }) => (
              <tr key={day}>
                <th scope="row">{dayOf(day)}</th>
                <td>{said(kg)} kg</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </section>
  );
}

function Diet({ goals, menu }: NonNullable<Data["diet"]>) {
  return (
    <section>
      <h2>Dieta</h2>
      <dl className="goals">
        {(
          [
            ["Calorias por dia", said(goals.kcal), "kcal"], ["Proteína", said(goals.protein), "g"],
            ["Carboidrato", said(goals.carbs), "g"], ["Gordura", said(goals.fat), "g"],
          ] as const
        ).map(([name, value, unit]) => (
          <div key={name}>
            <dt>{name}</dt>
            <dd>
              {value} <small>{unit}</small>
            </dd>
          </div>
        ))}
      </dl>
      {goals.why && <p className="focus">{goals.why}</p>}
      {menu.map((day, i) => (
        <details key={i}>
          <summary>{day.name}</summary>
          <table className="list menu rows">
            <thead className="hidden">
              <tr>
                <th>Refeição</th>
                <th>O que comer</th>
                <th>Calorias</th>
              </tr>
            </thead>
            <tbody>
              {day.meals.map((meal, at) => (
                <tr key={at}>
                  <th scope="row">
                    {meal.name}
                    <small>{meal.time}</small>
                  </th>
                  <td>{meal.items.map(({ name, amount }) => `${name}, ${amount}`).join("; ")}</td>
                  <td>{said(meal.total.kcal)} kcal</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      ))}
    </section>
  );
}

function Sharing({ me, changed }: { me: Me; changed: () => void }) {
  const [trouble, setTrouble] = useState(false);
  async function share(gym: string, shares: boolean) {
    setTrouble(false);
    await ask(`/mine/presence/${gym}`, "PUT", { shares }).catch(() => setTrouble(true));
    changed();
  }
  return (
    <section className="sharing">
      <h2>O que a academia vê</h2>
      <p>
        Se tu ligar, ela vê quantos dias tu treinou neste mês e qual foi o último. Ela não vê os exercícios, as cargas, o peso, a comida, as dores nem o que tu fala com o coach.
        Tu desliga quando quiser, e ela para de ver na hora.
      </p>
      <ul>
        {me.memberships.map(({ gym, name, shares }) => (
          <li key={gym}>
            <span>Mostrar os dias que eu treino para {name}</span>
            <Switch on={shares} label={`Mostrar os dias que eu treino para ${name}`} onChange={(on) => void share(gym, on)} />
          </li>
        ))}
      </ul>
      {trouble && <p role="alert">Não deu para mudar. Tenta de novo.</p>}
    </section>
  );
}

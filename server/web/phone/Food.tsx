import { useEffect, useRef, useState } from "react";
import { Bar, Body, Chip, Icon, Round, Scene, Thinking, useLook } from "./parts";
import { number } from "./plan";

type Meal = { name: string; items: string; kcal: number; protein: number; carbs: number; fat: number };
const goals = { kcal: 2100, protein: 160, carbs: 225, fat: 62 };
const breakfast: Meal = { name: "Café da manhã", items: "Pão francês, Ovo de galinha cozido", kcal: 296, protein: 17.3, carbs: 29.8, fat: 11.1 };
const lunch: Meal = { name: "Almoço", items: "Arroz tipo 1 cozido, Feijão carioca cozido, Frango, peito, grelhado", kcal: 466, protein: 55.2, carbs: 47.4, fat: 4.3 };
/** Two unpeeled and medium of 80 g and a glass of 200 g, by the numbers of TACO in server/food. */
export const snack: Meal = { name: "Lanche", items: "Banana prata, Iogurte natural", kcal: 259, protein: 10.3, carbs: 45.4, fat: 6.2 };
const dinner: Meal = { ...lunch, name: "Janta" };
const before: Meal[] = [breakfast, lunch, { ...snack, name: "Lanche" }, { ...dinner, name: "Janta" }];

type Line = { mine?: boolean; text: string };
const sections = ["Diário", "Conversa", "Plano"] as const;
const SAID = "Duas bananas e um iogurte";
const ideas: [ask: string, answer: string][] = [
  ["Café da manhã rápido", "Dois ovos mexidos no pão francês e uma banana. Cinco minutos numa frigideira só."],
  ["Lanche antes do treino", "Banana amassada com aveia e um copo de leite, uma hora antes."],
  ["Janta simples", "Omelete de três ovos com tomate e queijo, e o arroz que sobrou do almoço."],
  ["Marmita pra semana", "Arroz, feijão e patinho moído com cenoura. Faz domingo, separa em cinco potes e congela três."],
];
const total = (meals: Meal[], of: "kcal" | "protein" | "carbs" | "fat") => meals.reduce((sum, meal) => sum + meal[of], 0);

/** What was eaten, and how to write more of it down. See FoodTab.kt. The answers here are ready, no AI writes them. */
export function FoodTab() {
  const { place } = useLook("valley");
  const [section, setSection] = useState<(typeof sections)[number]>("Diário");
  const [today, setToday] = useState(true);
  const [added, setAdded] = useState<Meal[]>([]);
  const [lines, setLines] = useState<Line[]>([]);
  const [draft, setDraft] = useState(SAID);
  const [photo, setPhoto] = useState(false);
  const [onlyIdeas, setOnlyIdeas] = useState(false);
  const [thinking, setThinking] = useState(false);
  const [full, setFull] = useState(false);
  const timer = useRef(0);
  useEffect(() => () => clearTimeout(timer.current), []);
  const meals = today ? [breakfast, lunch, ...added] : before;
  const eaten = total(meals, "kcal");
  const left = goals.kcal - eaten;

  function say(text: string, answer: string, meal?: Meal) {
    setSection("Conversa");
    setToday(true);
    setLines((now) => [...now, { mine: true, text }]);
    setThinking(true);
    timer.current = window.setTimeout(() => {
      setThinking(false);
      if (meal) setAdded((now) => [...now, meal]);
      setLines((now) => [...now, { text: answer }]);
    }, 1500);
  }
  function send() {
    if (thinking || (!photo && !draft)) return;
    const rest = goals.kcal - total([breakfast, lunch, ...added], "kcal");
    if (photo) {
      setPhoto(false);
      say("Foto", `Vi arroz, feijão e frango grelhado: ${dinner.kcal} kcal. Anotei como janta, e ${rest >= dinner.kcal ? `sobram ${number(rest - dinner.kcal)}` : "passou um pouco da meta"} hoje. Se a porção foi outra, me diz que eu corrijo.`, dinner);
    } else {
      setDraft("");
      say(draft, `Anotei o lanche: duas bananas e um copo de iogurte, ${snack.kcal} kcal. Ainda sobram ${number(rest - snack.kcal)} hoje.`, snack);
    }
  }
  const fresh = added.length > 0 && section === "Conversa" && !thinking;
  return (
    <div className="food">
      <div className="column sections" role="group" aria-label="Dieta">
        {sections.map((one) => (
          <Chip key={one} on={one === section} className={fresh && one === "Diário" ? "nudge again" : ""} onClick={() => setSection(one)}>
            {one}
          </Chip>
        ))}
      </div>
      <div className="column picker">
        <Round icon="back" label="Dia anterior" disabled={!today} onClick={() => setToday(false)} />
        <b aria-live="polite">{today ? "Hoje" : "Ontem"}</b>
        <Round icon="back" label="Dia seguinte" className="next" disabled={today} onClick={() => setToday(true)} />
      </div>
      {section === "Conversa" ? (
        <>
          <div className="column chat-bar">
            <button className="text accent-text" onClick={() => setLines([])} disabled={thinking}>
              Nova conversa
            </button>
          </div>
          <Body className="chat">
            <div className="column" role="log">
              {!lines.length && (
                <>
                  <h4 className="title">O que tem por aí?</h4>
                  <p className="muted">Manda uma foto, conta o que tu comeu ou pede uma receita com o que tem em casa.</p>
                  <div className="flow">
                    {ideas.map(([ask, answer]) => (
                      <Chip key={ask} onClick={() => say(`Me dá uma receita simples pra isso: ${ask}.`, answer)}>
                        {ask}
                      </Chip>
                    ))}
                  </div>
                </>
              )}
              {lines.map((line, i) => (
                <p key={i} className={line.mine ? "mine" : i < lines.length - 1 ? "muted" : ""}>
                  {line.text}
                </p>
              ))}
              {thinking && (
                <p className="doing">
                  <Thinking />
                  <span className="small">Procurando na tabela</span>
                </p>
              )}
            </div>
          </Body>
        </>
      ) : (
        <Body id={section}>
          <div className="sky strip-of">
            <Scene place={place} actor={null} sun={Math.min(1, eaten / goals.kcal)} />
          </div>
          <div className="column plate">
            {section === "Diário" ? (
              <>
                <h4 className="display">{number(Math.abs(left))} kcal</h4>
                <p className="muted">
                  {left >= 0 ? "sobrando de" : "acima de"} {number(goals.kcal)}
                </p>
                <Bar share={eaten / goals.kcal} />
                <div className="macros">
                  {([["Proteína", "protein"], ["Carbo", "carbs"], ["Gordura", "fat"]] as const).map(([name, of]) => (
                    <p key={of}>
                      <small>{name}</small>
                      <b>
                        {Math.round(total(meals, of))} de {goals[of]}&nbsp;g
                      </b>
                    </p>
                  ))}
                </div>
                <ul className="card meals">
                  {meals.map((meal) => (
                    <li key={meal.name} data-new={added.includes(meal)}>
                      <span>
                        <b>{meal.name}</b>
                        <small>{meal.items}</small>
                      </span>
                      <b>{meal.kcal}</b>
                    </li>
                  ))}
                  <li>
                    <button role="checkbox" aria-checked={full || !today} disabled={!today} onClick={() => setFull(!full)}>
                      <i className="tick">{(full || !today) && <Icon of="check" />}</i>
                      <span>
                        <b>Anotei tudo desse dia</b>
                        <small>Só dia completo conta na hora de ajustar a dieta.</small>
                      </span>
                    </button>
                  </li>
                </ul>
              </>
            ) : (
              <Plan ate={(name) => meals.some((meal) => meal.name === name)} eat={(meal) => setAdded((now) => [...now, meal])} />
            )}
          </div>
        </Body>
      )}
      <div className="column composer">
        <div>
          <Chip on={!onlyIdeas} onClick={() => setOnlyIdeas(false)}>
            Anotar e conversar
          </Chip>
          <Chip on={onlyIdeas} onClick={() => (setOnlyIdeas(true), setSection("Conversa"), !thinking && setLines([]))}>
            Só ideias
          </Chip>
        </div>
        {photo && (
          <p className="ready-photo">
            <Icon of="check" />
            <span className="small">Foto pronta</span>
            <button className="text" onClick={() => setPhoto(false)}>
              Tirar
            </button>
          </p>
        )}
        <div className="talk">
          {!photo && !added.some((meal) => meal.name === "Janta") && <Round icon="camera" label="Foto da comida" className="mid" disabled={thinking} onClick={() => (setPhoto(true), setOnlyIdeas(false))} />}
          <button className="says" data-empty={!draft || photo || onlyIdeas} disabled={thinking || !draft || photo || onlyIdeas} onClick={send}>
            {onlyIdeas ? "Pede uma ideia" : draft && !photo ? draft : "O que tu comeu?"}
          </button>
          <Round icon="send" label="Enviar" className="mid white nudge" disabled={thinking || onlyIdeas || (!photo && !draft)} onClick={send} />
        </div>
      </div>
    </div>
  );
}

const menu: (Meal & { time: string; what: string[]; swap?: string })[] = [
  { ...breakfast, time: "07:30", what: ["Pão francês, 1", "Ovos, 2"] },
  { ...lunch, time: "12:30", what: ["Arroz, 5 colheres de sopa", "Feijão, 1 concha", "Frango grelhado, 1 filé grande"], swap: "patinho moído no lugar do frango" },
  { ...dinner, time: "20:00", what: ["Arroz, 5 colheres de sopa", "Feijão, 1 concha", "Frango grelhado, 1 filé grande"], swap: "patinho moído no lugar do frango" },
];

function Plan({ ate, eat }: { ate: (name: string) => boolean; eat: (meal: Meal) => void }) {
  return (
    <>
      <div className="card goals">
        <h4 className="title">Perder gordura</h4>
        <p className="muted">2.100 kcal por dia, −0,4&nbsp;kg por semana</p>
        <b>Proteína 160&nbsp;g, carbo 225&nbsp;g, gordura 62&nbsp;g</b>
        <p className="small">Déficit pequeno, pra perna continuar subindo enquanto a gordura desce.</p>
      </div>
      <ul className="card menu">
        <li>
          <h4 className="title">Cardápio</h4>
        </li>
        {[...menu].reverse().map((meal) => (
          <li key={meal.name}>
            <p>
              <b>
                {meal.name}, {meal.time}
              </b>
              <b>{meal.kcal} kcal</b>
            </p>
            {meal.what.map((what) => (
              <small key={what}>{what}</small>
            ))}
            {meal.swap && <small className="up">Ou troca: {meal.swap}</small>}
            {ate(meal.name) ? (
              <strong className="eaten">
                <Icon of="check" />
                Comido
              </strong>
            ) : (
              <Chip onClick={() => eat({ name: meal.name, items: meal.items, kcal: meal.kcal, protein: meal.protein, carbs: meal.carbs, fat: meal.fat })}>Comi isso</Chip>
            )}
          </li>
        ))}
      </ul>
    </>
  );
}

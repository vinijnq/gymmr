import { useContext, useEffect, useRef, useState } from "react";
import { Bar, Body, Brand, Chip, Icon, Round, Scene, Thinking, useLook } from "./parts";
import { number } from "./plan";

type Meal = { name: string; items: string; kcal: number; protein: number; carbs: number; fat: number };
const goals = { kcal: 2100, protein: 160, carbs: 225, fat: 62 };
const breakfast: Meal = { name: "Café da manhã", items: "Pão francês e ovo cozido", kcal: 296, protein: 17.3, carbs: 29.8, fat: 11.1 };
const lunch: Meal = { name: "Almoço", items: "Arroz, feijão carioca e peito de frango grelhado", kcal: 466, protein: 55.2, carbs: 47.4, fat: 4.3 };
/** Two unpeeled and medium of 80 g and a glass of 200 g, by the numbers of TACO in server/food. */
export const snack: Meal = { name: "Lanche", items: "Banana-prata e iogurte natural", kcal: 259, protein: 10.3, carbs: 45.4, fat: 6.2 };
const dinner: Meal = { ...lunch, name: "Janta" };
const before: Meal[] = [breakfast, lunch, { ...snack, name: "Lanche" }, { ...dinner, name: "Janta" }];

type Line = { mine?: boolean; text: string };
const sections = ["Diário", "Conversa", "Plano"] as const;
const SAID = "Duas bananas e um iogurte";
const ideas: [ask: string, answer: string][] = [
  ["Café da manhã rápido", "Pão francês com dois ovos mexidos e uma banana de sobremesa."],
  ["Lanche antes do treino", "Banana amassada com aveia e um copo de leite, uma hora antes."],
  ["Jantar simples", "Omelete de três ovos com tomate e queijo. Para acompanhar, aproveite o arroz do almoço."],
  ["Marmita para a semana", "Arroz, feijão e patinho moído com cenoura. Prepare no domingo, divida em cinco porções e congele três."],
];
const total = (meals: Meal[], of: "kcal" | "protein" | "carbs" | "fat") => meals.reduce((sum, meal) => sum + meal[of], 0);

/** What was eaten, and how to write more of it down. See FoodTab.kt. The answers here are ready, no AI writes them. */
export function FoodTab() {
  const { place, painted } = useLook("valley");
  const coach = useContext(Brand)?.coach.trim();
  const [section, setSection] = useState<(typeof sections)[number]>("Diário");
  const [today, setToday] = useState(true);
  const [added, setAdded] = useState<Meal[]>([]);
  const [lines, setLines] = useState<Line[]>([]);
  const [draft, setDraft] = useState(SAID);
  const [photo, setPhoto] = useState(false);
  const [onlyIdeas, setOnlyIdeas] = useState(false);
  const [search, setSearch] = useState(false);
  const [thinking, setThinking] = useState(false);
  const [full, setFull] = useState(false);
  const timer = useRef(0);
  useEffect(() => () => clearTimeout(timer.current), []);
  const meals = today ? [breakfast, lunch, ...added] : before;
  const eaten = total(meals, "kcal");
  const left = goals.kcal - eaten;
  const preview = section === "Conversa" && onlyIdeas;
  const canSend = today && !thinking && (photo || !!draft);
  function add(meal: Meal) {
    setAdded((now) => [...now, meal]);
    setFull(false);
    if (meal.name === snack.name) setDraft("");
    if (meal.name === dinner.name) setPhoto(false);
  }

  function say(text: string, answer: string, meal?: Meal) {
    setSection("Conversa");
    setToday(true);
    setLines((now) => [...now, { mine: true, text }]);
    setThinking(true);
    timer.current = window.setTimeout(() => {
      setThinking(false);
      if (meal) add(meal);
      setLines((now) => [...now, { text: answer }]);
    }, 1500);
  }
  function send() {
    if (!canSend) return;
    const meal = photo ? dinner : snack;
    const text = photo ? "Foto" : draft;
    const remaining = left - meal.kcal;
    setPhoto(false);
    if (preview) {
      say(text, `A estimativa é de ${meal.kcal} kcal. Nada foi registrado no diário.`);
      return;
    }
    setOnlyIdeas(false);
    const balance = remaining >= 0 ? `Restam ${number(remaining)} kcal hoje.` : `São ${number(-remaining)} kcal acima da meta.`;
    say(text, `${meal.name} registrado${photo ? "a" : ""} com ${meal.kcal} kcal. ${balance}`, meal);
  }
  const fresh = added.length > 0 && section === "Conversa" && !thinking;
  return (
    <div className="food">
      <div className="column sections" role="group" aria-label="Dieta">
        {sections.map((one) => (
          <Chip key={one} on={one === section} className={fresh && one === "Diário" ? "nudge again" : ""} onClick={() => { setSection(one); setSearch(false); }}>
            {one}
          </Chip>
        ))}
      </div>
      <div className="column picker">
        <Round icon="back" label="Dia anterior" disabled={!today} onClick={() => { setToday(false); setSearch(false); }} />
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
                  <h4 className="title">{onlyIdeas ? "Só ideias" : coach ? `Oi, aqui é ${coach}` : "Vamos conversar?"}</h4>
                  <p className="muted">{onlyIdeas ? "Peça receitas ou estimativas sem registrar nada no diário." : "Peça uma receita ou descreva uma refeição para registrá-la no diário."}</p>
                  <div className="flow">
                    {ideas.map(([ask, answer]) => (
                      <Chip key={ask} onClick={() => say(`Quero uma sugestão de ${ask.toLowerCase()}.`, answer)}>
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
          <div className="column plate">
            {section === "Diário" ? (
              <>
                <div className="card summary">
                  <div className="energy">
                    {painted && (
                      <div className="sky strip-of">
                        <Scene place={place} actor={null} across={122} sun={Math.min(1, eaten / goals.kcal)} />
                      </div>
                    )}
                    <b className="up">{left < 0 ? "Acima da meta" : left === 0 ? "Meta atingida" : "Calorias restantes"}</b>
                    <h4 className="display">{number(Math.abs(left) || eaten)} <span className="label">kcal</span></h4>
                  </div>
                  <div className="totals">
                    <p className="small"><span>{number(eaten)} kcal consumidas</span><span>Meta de {number(goals.kcal)} kcal</span></p>
                    <Bar share={eaten / goals.kcal} />
                    <div className="macros">
                      {([["Proteína", "protein"], ["Carbo", "carbs"], ["Gordura", "fat"]] as const).map(([name, of]) => (
                        <div key={of}>
                          <small>{name}</small>
                          <b>{Math.round(total(meals, of))} de {goals[of]}&nbsp;g</b>
                          <Bar share={total(meals, of) / goals[of]} />
                        </div>
                      ))}
                    </div>
                  </div>
                </div>
                <h4 className="title">Refeições</h4>
                <ul className="card meals">
                  {meals.map((meal) => (
                    <li key={meal.name} data-new={added.includes(meal)}>
                      <span>
                        <b>{meal.name}</b>
                        <small>{meal.items}</small>
                      </span>
                      <b>{meal.kcal}&nbsp;kcal</b>
                    </li>
                  ))}
                  <li>
                    <button role="checkbox" aria-checked={full || !today} disabled={!today} onClick={() => setFull(!full)}>
                      <i className="tick">{(full || !today) && <Icon of="check" />}</i>
                      <span>
                        <b>Registrei todas as refeições</b>
                        <small>A revisão considera apenas dias completos.</small>
                      </span>
                    </button>
                  </li>
                </ul>
              </>
            ) : (
              <Plan ate={(name) => meals.some((meal) => meal.name === name)} eat={add} busy={thinking} />
            )}
          </div>
        </Body>
      )}
      {section !== "Plano" && (today ? <div className="column composer">
        {section === "Diário" ? (
          <>
            <div className="log-head">
              <b>Anotar refeição</b>
              <button className="text accent-text" aria-expanded={search} onClick={() => setSearch(!search)}>{search ? "Fechar" : "Buscar alimento"}</button>
            </div>
            {search && <FoodSearch meals={meals} disabled={thinking} onAdd={(meal) => { add(meal); setSearch(false); }} />}
          </>
        ) : (
          <button className="log-head" role="switch" aria-checked={!onlyIdeas} disabled={thinking} onClick={() => setOnlyIdeas(!onlyIdeas)}>
            Registrar refeições no diário <i />
          </button>
        )}
        {photo && (
          <p className="ready-photo">
            <Icon of="check" />
            <span className="small">Foto pronta</span>
            <button className="text" onClick={() => setPhoto(false)}>
              Remover
            </button>
          </p>
        )}
        <div className="talk">
          {!photo && !added.some((meal) => meal.name === "Janta") && <Round icon="camera" label="Foto da comida" className="mid" disabled={thinking} onClick={() => setPhoto(true)} />}
          <button className="says" data-empty={!draft || photo} disabled={!canSend || photo} onClick={send}>
            {draft && !photo ? draft : preview ? "Pedir uma ideia" : "O que você comeu?"}
          </button>
          <Round icon="send" label="Enviar" className="mid white nudge" disabled={!canSend} onClick={send} />
        </div>
      </div> : <button className="text accent-text" onClick={() => setToday(true)}>Voltar para hoje</button>)}
    </div>
  );
}

function FoodSearch({ meals, disabled, onAdd }: { meals: Meal[]; disabled: boolean; onAdd: (meal: Meal) => void }) {
  const [query, setQuery] = useState("");
  const matches = [snack, dinner].filter((meal) => !meals.some((item) => item.name === meal.name) && meal.items.toLowerCase().includes(query.trim().toLowerCase()));
  return (
    <div className="food-search">
      <input aria-label="Buscar alimento" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Banana, iogurte, arroz…" />
      {matches.map((meal) => <button key={meal.name} disabled={disabled} onClick={() => onAdd(meal)}>+ {meal.name} · {meal.items} ({meal.kcal} kcal)</button>)}
      {!matches.length && <p className="small">Nenhuma outra refeição disponível nesta demonstração.</p>}
    </div>
  );
}

const menu: (Meal & { time: string; what: string[]; swap?: string })[] = [
  { ...breakfast, time: "07:30", what: ["Pão francês, 1", "Ovos, 2"] },
  { ...lunch, time: "12:30", what: ["Arroz, 5 colheres de sopa", "Feijão, 1 concha", "Frango grelhado, 1 filé grande"], swap: "patinho moído no lugar do frango" },
  { ...dinner, time: "20:00", what: ["Arroz, 5 colheres de sopa", "Feijão, 1 concha", "Frango grelhado, 1 filé grande"], swap: "patinho moído no lugar do frango" },
];

function Plan({ ate, eat, busy }: { busy: boolean; ate: (name: string) => boolean; eat: (meal: Meal) => void }) {
  return (
    <>
      <div className="card goals">
        <h4 className="title">Perder gordura</h4>
        <p className="muted">2.100 kcal por dia, −0,4&nbsp;kg por semana</p>
        <b>Proteína 160&nbsp;g, carbo 225&nbsp;g, gordura 62&nbsp;g</b>
        <p className="small">O objetivo é perder gordura aos poucos e manter a força nos treinos.</p>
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
            {meal.swap && <small className="up">Alternativa • {meal.swap}</small>}
            {ate(meal.name) ? (
              <strong className="eaten">
                <Icon of="check" />
                Registrado
              </strong>
            ) : (
              <Chip disabled={busy} onClick={() => eat({ name: meal.name, items: meal.items, kcal: meal.kcal, protein: meal.protein, carbs: meal.carbs, fat: meal.fat })}>Comi isso</Chip>
            )}
          </li>
        ))}
      </ul>
    </>
  );
}

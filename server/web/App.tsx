import { Guide } from "./Guide";
import type { Page } from "./pages";
import { Demo } from "./Demo";
import { useState } from "react";
import { ArrowRight, ArrowUpRight, Menu, Play, Plus, X } from "lucide-react";
import { Contact } from "./Contact";
import { Phone } from "./Phone";
import { Pixel } from "./Pixel";
import { Pricing } from "./Pricing";

function Brand() {
  return (
    <a className="brand" href="/" aria-label="gymmr, início">
      <img width="36" height="36" src="/assets/logo.svg" alt="" />
      gymmr
    </a>
  );
}

function Header({ page, contact }: { page: Page; contact: () => void }) {
  const [open, setOpen] = useState(false);
  return (
    <header className="wrap">
      <Brand />
      <nav id="menu" className={open ? "open" : ""} onClick={() => setOpen(false)}>
        <a href="/" aria-current={page === "index" ? "page" : undefined}>
          Para academias
        </a>
        <a href="/alunos" aria-current={page === "alunos" ? "page" : undefined}>
          Para alunos
        </a>
        <a href="/guia" aria-current={page === "guia" ? "page" : undefined}>
          Guia técnico
        </a>
        <a href="#planos">Planos</a>
        <a href="#duvidas">Dúvidas</a>
      </nav>
      <button
        className="talk"
        onClick={() => {
          setOpen(false);
          contact();
        }}
      >
        Fale com a gente <ArrowUpRight />
      </button>
      <button
        className="toggle"
        aria-expanded={open}
        aria-controls="menu"
        aria-label={open ? "Fechar menu" : "Abrir menu"}
        onClick={() => setOpen(!open)}
      >
        {open ? <X /> : <Menu />}
      </button>
    </header>
  );
}

const benefits = [
  ["palette", "Sua identidade", "Seu logo, suas cores e o nome da sua academia."],
  ["dumbbell", "Treinos com IA", "Treinos adaptados à rotina de cada aluno."],
  ["apple", "Nutrição integrada", "Dieta e registro de refeições por foto."],
  ["chart", "Evolução visível", "Força e progresso por grupo muscular."],
] as const;
const personal = [
  ["dumbbell", "Treino sob medida", "Seu objetivo, seus horários e seus aparelhos."],
  ["fire", "Coach com IA", "Ajustes de carga e descanso entre as séries."],
  ["apple", "Dieta na mão", "Fotografe seu prato e registre a refeição."],
  ["chart", "Seu progresso", "Compare seu desempenho mês a mês."],
] as const;

const gymFAQ = [
  [
    "O que posso personalizar no aplicativo?",
    "Criamos uma versão do app com o nome, o logo e a paleta de cores da sua academia. A Atlas Gym que aparece no exemplo é uma marca fictícia. Na sua versão, os alunos vão ver a sua identidade.",
  ],
  [
    "Como funciona o desconto progressivo?",
    "O desconto cresce mais rápido nas primeiras matrículas e vale para a turma inteira. Com 50 alunos, cada um custa R$ 7,25 por mês. Com 100, custa R$ 5,56. A partir de 150, o preço fica em R$ 5 por aluno.",
  ],
  [
    "O treino considera os aparelhos da minha academia?",
    "Sim. O aluno indica os aparelhos que tem à disposição e o plano leva essa seleção em conta, junto com a experiência, a rotina e o objetivo dele.",
  ],
  [
    "Como começo a personalização?",
    "Clique em “Quero meu app” e deixe seu nome, e-mail e o nome da academia. Nossa equipe entra em contato para combinar os detalhes da identidade visual, do plano e da implantação no Android.",
  ],
];
const studentFAQ = [
  [
    "Preciso treinar em uma academia filiada?",
    "Não. Se a sua academia não faz parte do gymmr, você pode solicitar o plano individual de R$ 19,90 por mês. Se ela já é parceira, procure a equipe da academia para saber como acessar.",
  ],
  [
    "Como o gymmr monta meu treino?",
    "Você informa seu objetivo, os dias disponíveis, a experiência e os equipamentos que usa. O coach monta um plano a partir dessas informações e acompanha como você se sai nas séries.",
  ],
  [
    "Posso mudar o exercício no meio do treino?",
    "Sim. Se o aparelho estiver ocupado ou a série estiver pesada, fale com o coach por texto ou voz para adaptar o treino.",
  ],
  [
    "Como consigo acesso?",
    "O gymmr é para Android. Solicite acesso com o seu nome e e-mail. Nossa equipe vai entrar em contato com as orientações. O pedido não gera cobrança automática.",
  ],
];

export function App({ page }: { page: Page }) {
  const student = page === "alunos";
  const [showContact, setContact] = useState(false);
  const contact = () => setContact(true);
  return (
    <>
      <main>
        {page === "guia" ? (
          <Guide contact={contact} header={<Header page={page} contact={contact} />} />
        ) : (
          <Landing page={page} contact={contact} />
        )}
      </main>
      <footer>
        <div className="wrap">
          <Brand />
          <a href="/">Para academias</a>
          <a href="/alunos">Para alunos</a>
          <a href="/guia">Guia técnico</a>
          <a href="#planos">Planos</a>
          <a href="#duvidas">Dúvidas</a>
        </div>
      </footer>
      {showContact && <Contact student={student} close={() => setContact(false)} />}
    </>
  );
}

function Landing({ page, contact }: { page: Page; contact: () => void }) {
  const student = page === "alunos";
  return (
    <>
      <div className="hero">
        <Header page={page} contact={contact} />
        <div className="wrap stage">
          <div className="intro">
            <div className="eyebrow">
              <Pixel icon={student ? "fire" : "dumbbell"} />
              {student ? "Para alunos" : "Para donos de academia"}
            </div>
            <h1>
              {student ? (
                <>
                  Seu treino.
                  <br />
                  <em>Seu ritmo.</em>
                </>
              ) : (
                <>
                  Sua academia.
                  <br />
                  <em>Seu app.</em>
                </>
              )}
            </h1>
            <p>
              {student ? (
                <>
                  Treinos sob medida, alimentação e um coach com IA no seu bolso. Mesmo sem academia filiada, por{" "}
                  <b>R$ 19,90 por mês.</b>
                </>
              ) : (
                <>
                  Um aplicativo com a <b>sua marca</b>, treinos personalizados, nutrição e coach com IA para cada aluno da sua
                  academia.
                </>
              )}
            </p>
            <div className="actions">
              <button className="primary" onClick={contact}>
                {student ? "Quero treinar" : "Quero meu app"} <ArrowRight />
              </button>
              <a className="watch" href="#demo">
                <span>
                  <Play fill="currentColor" />
                </span>
                Ver demonstração
              </a>
            </div>
          </div>
          <Phone
            student={student}
            demo={() => {
              location.hash = "demo";
            }}
          />
        </div>
      </div>
      <div className="strip">
        <div className="wrap">
          {(student ? personal : benefits).map(([icon, title, details]) => (
            <div className="benefit" key={icon}>
              <Pixel icon={icon} />
              <div>
                <h3>{title}</h3>
                <p>{details}</p>
              </div>
            </div>
          ))}
        </div>
      </div>
      <Demo student={student} />
      {!student && (
        <div className="wrap">
          <a href="/guia" className="guideLink">
            <span className="kicker">Guia técnico para academias</span>
            <strong>Como implantar o gymmr na sua unidade</strong>
            <span>Confira os requisitos, teste a lista de aparelhos e planeje o orçamento.</span>
            <span className="readGuide">
              Abrir guia <ArrowRight />
            </span>
          </a>
        </div>
      )}
      <Pricing student={student} contact={contact} />
      <section id="duvidas" className="wrap split">
        <div>
          <span className="kicker">Perguntas frequentes</span>
          <h2>
            Ficou com <em>dúvidas?</em>
          </h2>
          <button className="textLink" onClick={contact}>
            Fale com a gente <ArrowUpRight />
          </button>
        </div>
        <div>
          {(student ? studentFAQ : gymFAQ).map(([question, answer]) => (
            <details key={question}>
              <summary>
                {question}
                <Plus />
              </summary>
              <p>{answer}</p>
            </details>
          ))}
        </div>
      </section>
    </>
  );
}

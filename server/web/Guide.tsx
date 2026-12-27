import { useEffect, useState, type ReactNode } from "react";
import {
  ArrowDown,
  ArrowUpRight,
  Check,
  ChevronDown,
  Plus,
  Printer,
  BookOpen,
  CircleHelp,
  Calculator,
  ClipboardCheck,
  Dumbbell,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from "lucide-react";
import exercises from "../catalog/exercises.json";
import { Plan } from "./Pricing";

const chapters = [
  ["implantacao", "Implantação", ClipboardCheck],
  ["acesso", "Acesso e requisitos", Smartphone],
  ["equipamentos", "Equipamentos", Dumbbell],
  ["treino", "Treino e IA", Sparkles],
  ["dados", "Dados e privacidade", ShieldCheck],
  ["planos", "Custo mensal", Calculator],
  ["duvidas", "Dúvidas técnicas", CircleHelp],
] as const;

function Contents() {
  const [active, setActive] = useState<string>("implantacao");
  useEffect(() => {
    const sections = chapters.map(([id]) => document.getElementById(id)!);
    function update() {
      const bottom = window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 2;
      const current = sections.filter((section) => section.getBoundingClientRect().top <= 120).at(-1);
      setActive(bottom ? "duvidas" : (current?.id ?? "implantacao"));
    }
    update();
    window.addEventListener("scroll", update, { passive: true });
    window.addEventListener("resize", update);
    return () => {
      window.removeEventListener("scroll", update);
      window.removeEventListener("resize", update);
    };
  }, []);
  return (
    <aside className="contents" aria-label="Índice do guia">
      <div className="contentsList">
        <b>Neste guia</b>
        {chapters.map(([id, label, Icon]) => (
          <a key={id} href={"#" + id} aria-current={id === active ? "location" : undefined}>
            <Icon />
            {label}
          </a>
        ))}
      </div>
      <label className="chapterPicker">
        <BookOpen />
        <select
          aria-label="Ir para o capítulo"
          value={active}
          onChange={(event) => {
            const id = event.target.value;
            history.pushState(null, "", "#" + id);
            document.getElementById(id)?.scrollIntoView();
          }}
        >
          {chapters.map(([id, label], i) => (
            <option key={id} value={id}>
              0{i + 1} · {label}
            </option>
          ))}
        </select>
        <ChevronDown />
      </label>
    </aside>
  );
}

const steps = [
  [
    "Separe a identidade visual",
    "Reúna o nome da unidade, o arquivo do logo e as cores da marca. Combine com a equipe do gymmr onde cada elemento deve aparecer.",
  ],
  [
    "Defina o grupo inicial",
    "Escolha quem vai testar o app, confirme quais alunos usam Android e combine um canal para solicitar a liberação dos e-mails.",
  ],
  [
    "Confira a sala de treino",
    "Valide a lista de aparelhos com um professor. O aluno vai indicar no app quais deles tem à disposição.",
  ],
  [
    "Faça um treino piloto",
    "Teste o login, confira o plano com o professor e registre uma série. Simule um aparelho ocupado e verifique a alternativa sugerida.",
  ],
  [
    "Combine a abertura da turma",
    "Antes de divulgar, acerte com o gymmr o canal de instalação, a data, o atendimento e a forma de comunicar entradas e saídas.",
  ],
] as const;

function Rollout() {
  const [done, setDone] = useState<string[]>([]);
  const key = "gymmr.guia.implantacao.v1";
  useEffect(() => {
    try {
      const saved = JSON.parse(localStorage.getItem(key) ?? "[]");
      if (Array.isArray(saved)) setDone(steps.map(([title]) => title).filter((title) => saved.includes(title)));
    } catch {
      /* The checklist also works without browser storage. */
    }
  }, []);
  function update(next: string[]) {
    setDone(next);
    try {
      localStorage.setItem(key, JSON.stringify(next));
    } catch {
      /* Storage may be unavailable. */
    }
  }
  return (
    <div className="checklist">
      <div className="progressTitle">
        <strong>Checklist da unidade</strong>
        <span aria-live="polite">
          {done.length} de {steps.length}
        </span>
      </div>
      <progress aria-label="Etapas concluídas" value={done.length} max={steps.length} />
      {steps.map(([title, text]) => (
        <label key={title}>
          <input
            type="checkbox"
            checked={done.includes(title)}
            onChange={(event) => update(event.target.checked ? [...done, title] : done.filter((item) => item !== title))}
          />
          <span>
            <strong>{title}</strong>
            {text}
          </span>
        </label>
      ))}
      <div className="checkFoot">
        <a href="/#demo">
          Testar minha marca <ArrowUpRight />
        </a>
        <button disabled={!done.length} onClick={() => update([])}>
          Desmarcar tudo
        </button>
      </div>
    </div>
  );
}

const equipment: Record<string, string> = {
  Dumbbells: "Halteres",
  Bench: "Banco",
  Barbell: "Barra",
  SquatRack: "Rack de agachamento",
  PullUpBar: "Barra fixa",
  CableCrossover: "Crossover",
  LatPulldown: "Puxador",
  LegPress: "Leg press",
  LegExtension: "Cadeira extensora",
  LegCurl: "Flexora",
  Treadmill: "Esteira",
  ExerciseBike: "Bicicleta",
  Elliptical: "Elíptico",
  Rower: "Remo",
};
const devices = Object.keys(equipment);

function Equipment() {
  const [selected, setSelected] = useState(["Dumbbells", "Bench", "Barbell", "SquatRack"]);
  const matches = exercises.filter((exercise) => exercise.needs.every((item) => selected.includes(item)));
  return (
    <div className="inventory">
      <div className="progressTitle">
        <strong>Aparelhos disponíveis</strong>
        <button onClick={() => setSelected(selected.length === devices.length ? [] : devices)}>
          {selected.length === devices.length ? "Limpar seleção" : "Selecionar todos"}
        </button>
      </div>
      <div className="equipment">
        {devices.map((id) => (
          <button
            key={id}
            aria-pressed={selected.includes(id)}
            onClick={() => setSelected(selected.includes(id) ? selected.filter((item) => item !== id) : [...selected, id])}
          >
            {selected.includes(id) ? <Check /> : <Plus />}
            {equipment[id]}
          </button>
        ))}
      </div>
      <div className="matchCount" aria-live="polite">
        <strong>{matches.length}</strong> de {exercises.length} exercícios compatíveis
      </div>
      <details>
        <summary>
          Ver exercícios disponíveis <ChevronDown />
        </summary>
        <ul>
          {matches.map((item) => (
            <li key={item.id}>{item.name}</li>
          ))}
        </ul>
      </details>
    </div>
  );
}

const specs = [
  [
    "Celular",
    "Android 8.0 ou superior. Confira os celulares do grupo antes de divulgar o piloto. A versão atual não atende iPhones.",
  ],
  [
    "Login",
    "O aluno entra com uma conta Google de e-mail verificado. O servidor confere se o endereço está na lista autorizada, inclusive nas próximas requisições.",
  ],
  [
    "Conexão",
    "Login, criação do plano e conversa com o coach precisam de internet. Durante um treino já iniciado, as séries ficam no celular e sincronizam quando a conexão volta.",
  ],
  [
    "Permissões",
    "Com notificações ativadas, o aluno controla séries e descanso pela tela bloqueada. A conversa por voz usa o microfone. Também é possível escrever.",
  ],
  [
    "Infraestrutura",
    "O gymmr hospeda o serviço. A unidade não precisa instalar um servidor local. Teste o sinal de internet na sala de treino durante o horário de pico.",
  ],
] as const;

const privacy = [
  [
    "Perfil e treinos",
    "Ao aceitar montar o treino, o aluno autoriza o armazenamento de perfil, academia, planos, sessões e evolução por músculo no servidor. Peso e alimentação têm aceite separado.",
  ],
  [
    "Acesso aos registros",
    "Os dados ficam vinculados à conta do aluno. Contratar o app não dá à academia acesso aos treinos, ao peso ou às refeições de cada pessoa.",
  ],
  [
    "Fotos, voz e IA",
    "Os recursos de IA enviam informações a provedores externos. O gymmr reduz as fotos de refeições, remove os metadados da câmera e não guarda essas imagens no servidor. Alguns provedores podem reter dados ou usá-los para treinar modelos.",
  ],
  [
    "Exclusão",
    "O aluno pode escolher “Apagar meus dados” no menu da conta. A exclusão abrange celular e servidor. Se estiver offline, o app conclui o pedido no servidor quando a conexão voltar.",
  ],
] as const;

function Facts({ items }: { items: readonly (readonly [string, string])[] }) {
  return (
    <dl className="facts">
      {items.map(([title, text]) => (
        <div key={title}>
          <dt>{title}</dt>
          <dd>{text}</dd>
        </div>
      ))}
    </dl>
  );
}

const questions = [
  [
    "O gymmr sincroniza matrículas com meu sistema de gestão?",
    "Hoje, o acesso depende da lista de e-mails autorizados. Sincronização com sistemas de gestão, catracas ou cobrança recorrente exige uma avaliação à parte. Informe o sistema e os dados que deseja integrar ao pedir a proposta.",
  ],
  [
    "Quem libera ou remove o acesso de um aluno?",
    "Combine com a equipe do gymmr quem na unidade pode pedir alterações e por qual canal. Depois que o e-mail sai da lista, o servidor recusa as próximas solicitações dessa conta. Remover o acesso e apagar os dados são ações diferentes.",
  ],
  [
    "O aluno consegue trocar de celular?",
    "Sim. Em outro Android compatível, ele entra com a mesma conta Google autorizada para recuperar os registros sincronizados. Antes da troca, conecte o aparelho antigo à internet para enviar as séries pendentes.",
  ],
  [
    "Já posso anunciar uma data de lançamento?",
    "A data de entrega, a distribuição do aplicativo, os prazos de atendimento e eventuais custos de implantação precisam ser confirmados na proposta. Valide o piloto antes de divulgar uma data aos alunos.",
  ],
] as const;

export function Guide({ header, contact }: { header: ReactNode; contact: () => void }) {
  return (
    <div className="guide">
      <div className="guideHero">
        {header}
        <div className="wrap guideIntro">
          <div className="eyebrow">
            <BookOpen />
            Para gestores de academias
          </div>
          <h1>
            Guia técnico
            <br />
            <em>para academias.</em>
          </h1>
          <p>
            Da personalização ao primeiro treino, veja o que sua equipe precisa preparar e quanto custa levar o gymmr para a sua
            unidade.
          </p>
          <div className="actions">
            <a className="primary" href="#implantacao">
              Explorar guia <ArrowDown />
            </a>
            <button className="watch" onClick={() => window.print()}>
              <Printer />
              Imprimir guia
            </button>
          </div>
        </div>
      </div>
      <div className="wrap manual">
        <Contents />
        <div className="chapters">
          <section id="implantacao">
            <span className="kicker">01 / Implantação</span>
            <h2>Da sua marca ao primeiro treino</h2>
            <p>
              O gymmr prepara o app com o nome, o logo e as cores da academia. Use este roteiro para organizar um piloto com sua
              equipe antes de incluir todos os alunos.
            </p>
            <Rollout />
          </section>
          <section id="acesso">
            <span className="kicker">02 / Acesso e requisitos</span>
            <h2>O que o aluno precisa ter</h2>
            <Facts items={specs} />
          </section>
          <section id="equipamentos">
            <span className="kicker">03 / Equipamentos</span>
            <h2>O que dá para treinar na sua sala?</h2>
            <p>
              Marque os equipamentos da unidade. O simulador consulta o catálogo do app e só conta exercícios que usam itens
              disponíveis. Movimentos sem aparelho entram mesmo com a lista vazia.
            </p>
            <Equipment />
            <p className="hint">
              Por exemplo, o supino reto com barra exige banco, barra e rack. A contagem mostra possibilidades. O plano
              individual também considera experiência, tempo e restrições.
            </p>
          </section>
          <section id="treino">
            <span className="kicker">04 / Treino e IA</span>
            <h2>Como o coach adapta o plano</h2>
            <div className="trainingFlow">
              <p>
                <strong>No cadastro</strong>O aluno informa objetivos, rotina, equipamentos e movimentos que evita. A IA monta
                quatro semanas de treino. O app e o servidor conferem os exercícios do catálogo, os aparelhos necessários e as
                restrições informadas.
              </p>
              <p>
                <strong>Entre as séries</strong>O aluno registra carga, repetições e esforço. Se o aparelho estiver ocupado, ele
                pode usar uma troca prevista no plano mesmo sem internet. Com conexão, pode pedir novos ajustes por texto ou voz
                e desfazer a mudança.
              </p>
              <p>
                <strong>Na revisão semanal</strong>O coach considera o que foi feito, as faltas e as dificuldades registradas.
                Ao fim do ciclo, o aluno acompanha a evolução por grupo muscular e recebe o próximo plano.
              </p>
              <p>
                <strong>Na alimentação</strong>O aluno pode registrar refeições por foto, texto ou voz. A IA estima as porções,
                e o app usa a Tabela Brasileira de Composição de Alimentos (TACO) para calcular nutrientes. O aluno pode
                corrigir as quantidades.
              </p>
            </div>
            <p className="hint">
              Combine com o professor como orientar a execução dos movimentos e revisar as sugestões. A IA pode errar. Em caso
              de dor ou sinal de alerta, interrompa o exercício e busque avaliação profissional.
            </p>
          </section>
          <section id="dados">
            <span className="kicker">05 / Dados e privacidade</span>
            <h2>Quem vê os dados do aluno?</h2>
            <Facts items={privacy} />
            <p className="hint">
              Antes do piloto, revise com o responsável pela privacidade da unidade quais serviços externos serão usados, como
              informar os alunos e quem atenderá aos pedidos sobre dados pessoais.
            </p>
          </section>
          <section id="planos">
            <span className="kicker">06 / Custo mensal</span>
            <h2>Quanto custa para sua turma?</h2>
            <p>
              O desconto vale para a turma inteira. O preço começa em R$ 10 por aluno e cai mais rápido nas primeiras
              matrículas. Com 150 alunos ou mais, fica em R$ 5 por pessoa.
            </p>
            <Plan student={false} contact={contact} />
            <p className="hint">
              O total multiplica o número de alunos pelo valor individual arredondado em centavos. Confirme na proposta a data
              de contagem, a forma de pagamento e o tratamento de entradas e saídas durante o mês.
            </p>
          </section>
          <section id="duvidas">
            <span className="kicker">07 / Dúvidas técnicas</span>
            <h2>Antes de contratar</h2>
            {questions.map(([question, answer]) => (
              <details key={question}>
                <summary>
                  {question}
                  <Plus />
                </summary>
                <p>{answer}</p>
              </details>
            ))}
            <button className="primary" onClick={contact}>
              Falar sobre minha academia <ArrowUpRight />
            </button>
          </section>
        </div>
      </div>
    </div>
  );
}

import { type CSSProperties, useState, type ReactNode } from "react";
import { rate } from "./rate";

const brl = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
export const money = (cents: number) => brl.format(cents / 100);
/** The number stays with the slider up to here. Bigger gyms can type theirs. */
export const MOST = 300;

/** What a gym pays, for any number of students. */
export function Price({ title, ask, start = 150, children }: { title: string; ask: () => void; start?: number; children: ReactNode }) {
  const [input, setInput] = useState(String(start));
  const count = Number(input);
  const each = rate(count);
  const at = Math.min(MOST, count || 1);
  return (
    <section className="price" id="preco">
      <h2>{title}</h2>
      <div className="how-many">
        <label>
          <input
            type="text"
            inputMode="numeric"
            aria-label="Número de alunos"
            value={input}
            size={Math.max(1, input.length)}
            onChange={(event) => setInput(event.target.value.replace(/\D/g, "").replace(/^0+/, "").slice(0, 5))}
            onBlur={() => !input && setInput("1")}
          />
          {count === 1 ? "aluno" : "alunos"}
        </label>
        <input
          type="range"
          min="1"
          max={MOST}
          aria-label="Arraste para mudar o número de alunos"
          value={at}
          onChange={(event) => setInput(event.target.value)}
          style={{ "--at": (at - 1) / (MOST - 1) } as CSSProperties}
        />
        <p>{children}</p>
      </div>
      <div className="total">
        <p aria-live="polite">
          <strong>{count ? money(each) : "R$ …"}</strong>
          por aluno, todo mês
          <span>{count ? `${money(each * count)} por mês, no total` : "Quantos alunos você tem?"}</span>
        </p>
        <button className="button" onClick={ask}>
          Quero o app
        </button>
      </div>
    </section>
  );
}

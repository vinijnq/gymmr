import { useState, type ReactNode } from "react";
import { rate } from "./rate";

const brl = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
export const money = (cents: number) => brl.format(cents / 100);
/** The number stays with the slider up to here. Bigger gyms can type theirs. */
export const MOST = 300;

export function useStudents(start = 150) {
  const [input, setInput] = useState(String(start));
  const count = Number(input);
  return {
    count,
    field: (
      <input
        className="count"
        type="text"
        inputMode="numeric"
        aria-label="Número de alunos"
        value={input}
        size={Math.max(1, input.length)}
        onChange={(event) => setInput(event.target.value.replace(/\D/g, "").replace(/^0+/, "").slice(0, 5))}
        onBlur={() => !input && setInput("1")}
      />
    ),
    slider: (
      <input
        type="range"
        min="1"
        max={MOST}
        aria-label="Arrasta pra mudar o número de alunos"
        value={Math.min(MOST, count || 1)}
        onChange={(event) => setInput(event.target.value)}
        style={{ "--at": (Math.min(MOST, count || 1) - 1) / (MOST - 1) } as React.CSSProperties}
      />
    ),
  };
}

export function Total({ count, children }: { count: number; children?: ReactNode }) {
  const each = rate(count);
  return (
    <div className="total" aria-live="polite">
      <strong>{count ? money(each) : "R$ …"}</strong>
      <p>
        por aluno, todo mês.
        <br />
        {count ? `A turma toda sai por ${money(each * count)}.` : "Quantos alunos você tem?"}
      </p>
      {children}
    </div>
  );
}

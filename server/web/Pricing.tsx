import { rate } from "./rate";
import { ArrowRight, Check } from "lucide-react";
import { useState } from "react";

const brl = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });

export function Pricing({ student, contact }: { student: boolean; contact: () => void }) {
  const [input, setInput] = useState("150");
  const count = Number(input);
  const price = rate(count) / 100;
  const benefits = student
    ? ["Plano de treino que evolui com você", "Coach com IA por texto e voz", "Diário alimentar com registro por foto"]
    : ["App personalizado com a sua marca", "Treino e alimentação para cada aluno", "Preço reduzido para a turma inteira"];
  return (
    <section id="planos">
      <div className="wrap split">
        <div>
          <span className="kicker">{student ? "Plano individual" : "Desconto progressivo"}</span>
          <h2>
            {student ? (
              <>
                Treine onde
                <br /> <em>você quiser.</em>
              </>
            ) : (
              <>
                Mais alunos.
                <br /> <em>Menor preço por aluno.</em>
              </>
            )}
          </h2>
          <p>
            {student
              ? "Sua academia ainda não é parceira? Use o gymmr por conta própria, com os aparelhos que você tem à disposição."
              : "Comece com R$ 10 por mês para o primeiro aluno. Com 50 alunos, o valor já cai para R$ 7,25 por pessoa. A partir de 150, você paga R$ 5 por aluno."}
          </p>
          <ul>
            {benefits.map((item) => (
              <li key={item}>
                <Check />
                {item}
              </li>
            ))}
          </ul>
        </div>
        <div className="plan">
          {student ? (
            <>
              <b>gymmr individual</b>
              <div className="price">
                R$ 19,90 <small>/ mês</small>
              </div>
              <p>Para quem treina sem academia filiada. Disponível para Android mediante liberação de acesso.</p>
            </>
          ) : (
            <>
              <div className="row">
                <label htmlFor="alunos">Número de alunos</label>
                <input
                  id="alunos"
                  type="text"
                  inputMode="numeric"
                  value={input}
                  onChange={(event) => {
                    const digits = event.target.value.replace(/\D/g, "").replace(/^0+/, "").slice(0, 6);
                    setInput(digits);
                  }}
                  onBlur={() => {
                    if (!input) setInput("1");
                  }}
                />
              </div>
              <input
                type="range"
                min="1"
                max="300"
                aria-label="Simular número de alunos"
                value={Math.min(300, count || 1)}
                onChange={(e) => setInput(e.target.value)}
                style={{ backgroundSize: ((Math.min(300, count || 1) - 1) / 299) * 100 + "% 100%" }}
              />
              <div className="row scale">
                <span>1</span>
                <span>150</span>
                <span>300+</span>
              </div>
              <div aria-live="polite">
                <div className="price">
                  {count ? brl.format(price) : "—"} <small>/ aluno ao mês</small>
                </div>
                <div className="row total">
                  Total mensal <b>{count ? brl.format(count * price) : "Informe a quantidade"}</b>
                </div>
              </div>
            </>
          )}
          <button className="primary" onClick={contact}>
            {student ? "Solicitar acesso" : "Quero meu app"}
            <ArrowRight />
          </button>
        </div>
      </div>
    </section>
  );
}

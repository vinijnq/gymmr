import { useState, type FormEvent } from "react";
import { money } from "../Price";
import { rate } from "../rate";
import { ask, count, dateOf, dayOf, type OwnGym, Refused, type Student, useAsk } from "./api";
import { Dialog, Loading } from "./parts";

/** With fewer than this the list fits on the screen. */
const WORTH_SEARCHING = 12;

export function Owner({ id }: { id: string }) {
  const { data: gym, failed, again } = useAsk<OwnGym>(`/gyms/${id}`);
  const [find, setFind] = useState("");
  const [leaving, setLeaving] = useState<Student>();
  const [trouble, setTrouble] = useState(false);
  if (!gym) return <Loading failed={failed} again={again} />;
  const total = gym.students.length;
  const each = rate(total);
  const shown = gym.students.filter(({ email }) => email.includes(find.trim().toLowerCase()));

  async function remove(student: Student) {
    setLeaving(undefined);
    setTrouble(false);
    await ask(`/gyms/${id}/students/${student.id}`, "DELETE").catch(() => setTrouble(true));
    await again();
  }
  return (
    <>
      <div className="title">
        <h1>{gym.name}</h1>
      </div>
      <p className="lede">{gym.app ? "O app está ligado para os seus alunos." : "O app ainda está desligado. Os alunos já podem entrar no site, e o app abre quando a gente liberar."}</p>
      <section className="bill" aria-label="Conta do mês">
        <p>
          <strong>{total}</strong>
          {total === 1 ? "aluno cadastrado" : "alunos cadastrados"}
        </p>
        <p>
          <strong>{money(total * each)}</strong>
          {total ? `por mês, ${money(each)} por aluno` : "por mês"}
        </p>
        <p className="note">Valor para quem está cadastrado hoje. Nada é cobrado por aqui. De 150 alunos em diante, fica em R$ 5 por aluno.</p>
      </section>
      <Enroll id={id} done={again} />
      <section className="students">
        <div className="title">
          <h2>Alunos</h2>
          {total >= WORTH_SEARCHING && <input type="search" aria-label="Procurar aluno pelo e-mail" placeholder="Procurar pelo e-mail" value={find} onChange={(event) => setFind(event.target.value)} />}
        </div>
        {trouble && <p role="alert">Não deu para remover. Tente de novo.</p>}
        {total > 0 && (
          <table className="list rows">
            <thead>
              <tr>
                <th>E-mail</th>
                <th>Entrou em</th>
                <th>Treinos neste mês</th>
                <th>
                  <span className="hidden">Remover</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {shown.map((student) => (
                <tr key={student.id}>
                  <th scope="row" className="email">
                    {student.email}
                  </th>
                  <td data-label="Entrou em">{student.joined ? dateOf(student.joined) : <span className="soft">Ainda não</span>}</td>
                  <td data-label="Treinos neste mês">
                    <Presence of={student} />
                  </td>
                  <td className="act-on">
                    <button className="link" onClick={() => setLeaving(student)} aria-label={`Remover ${student.email}`}>
                      Remover
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
        {!total ? <p className="empty">Nenhum aluno cadastrado.</p> : !shown.length && <p className="empty">Nenhum aluno com esse e-mail.</p>}
        <p className="note">Você só vê os dias de treino de quem aceitou mostrar. Exercícios, peso, comida, dores e conversas com o coach nunca aparecem aqui.</p>
      </section>
      {leaving && (
        <Dialog title="Remover este aluno?" close={() => setLeaving(undefined)}>
          <p>
            <b className="email">{leaving.email}</b> perde o acesso que tem por esta academia na hora. O que já treinou continua guardado na conta dele, e você pode cadastrar de novo
            quando quiser.
          </p>
          <button className="button" onClick={() => void remove(leaving)}>
            Remover aluno
          </button>
        </Dialog>
      )}
    </>
  );
}

function Presence({ of: { presence } }: { of: Student }) {
  if (!presence) return <span className="soft">Não mostra</span>;
  if (!presence.last) return <>Nenhum</>;
  return (
    <>
      {count(presence.days, "dia", "dias")}
      <small>último em {dayOf(presence.last)}</small>
    </>
  );
}

function Enroll({ id, done }: { id: string; done: () => void }) {
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<{ text: string; bad?: boolean }>();
  async function send(event: FormEvent) {
    event.preventDefault();
    const emails = text.split(/[\s,;]+/).filter(Boolean);
    if (!emails.length) return;
    setBusy(true);
    try {
      const { added, repeated, wrong } = await ask<{ added: number; repeated: number; wrong: string[] }>(`/gyms/${id}/students`, "POST", { emails });
      // Only what has to be put right stays.
      setText(wrong.join("\n"));
      setNote({
        text: [
          added ? `${count(added, "aluno cadastrado", "alunos cadastrados")}.` : "Ninguém novo.",
          repeated ? `${count(repeated, "já estava na lista", "já estavam na lista")}.` : "",
          wrong.length ? `${count(wrong.length, "e-mail está errado e ficou", "e-mails estão errados e ficaram")} aí para você corrigir.` : "",
        ].filter(Boolean).join(" "),
        bad: wrong.length > 0,
      });
      done();
    } catch (error) {
      const many = error instanceof Refused && (error.reason === "too_many" || emails.length > 1_000);
      setNote({ text: many ? "São e-mails demais. Cadastre até 1.000 por vez e 5.000 no total." : "Não deu para cadastrar. Tente de novo.", bad: true });
    }
    setBusy(false);
  }
  return (
    <section className="enroll">
      <form onSubmit={send}>
        <label htmlFor="emails">Cadastrar alunos</label>
        <textarea id="emails" rows={3} spellCheck={false} autoCapitalize="none" placeholder="Um ou vários e-mails" value={text} onChange={(event) => setText(event.target.value)} aria-describedby="emails-hint" />
        <small id="emails-hint">Use o e-mail da conta do Google de cada um. Dá para colar uma lista inteira.</small>
        <button className="button" disabled={busy || !text.trim()}>
          {busy ? "Cadastrando…" : "Cadastrar"}
        </button>
        <p role={note?.bad ? "alert" : "status"}>{note?.text}</p>
      </form>
    </section>
  );
}

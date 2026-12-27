import { useState, type FormEvent } from "react";
import { type AccountRow, ask, type ContactRow, count, dateOf, type GymRow, useAsk } from "./api";
import { Dialog, Loading, WORTH_SEARCHING } from "./parts";

type Draft = { id?: string; name: string; owner: string };

/** Comes from a contact, and is picked up by the list of gyms. */
let started: Draft | undefined;

export function Gyms({ changed }: { changed: () => void }) {
  const { data, failed, again } = useAsk<{ gyms: GymRow[] }>("/admin/gyms");
  const [draft, setDraft] = useState<Draft | undefined>(() => {
    const from = started;
    started = undefined;
    return from;
  });
  if (!data) return <Loading failed={failed} again={again} />;
  return (
    <>
      <div className="title">
        <h1>Academias</h1>
        <button className="button" onClick={() => setDraft({ name: "", owner: "" })}>
          Criar academia
        </button>
      </div>
      {data.gyms.length ? (
        <table className="list rows">
          <thead>
            <tr>
              <th>Academia</th>
              <th>Dono</th>
              <th>Alunos</th>
              <th>
                <span className="hidden">Editar</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {data.gyms.map((gym) => (
              <tr key={gym.id}>
                <th scope="row">{gym.name}</th>
                <td className="email" data-label="Dono">{gym.owner}</td>
                <td>
                  {count(gym.students, "aluno", "alunos")}
                  <small>{count(gym.joined, "confirmou", "confirmaram")}</small>
                </td>
                <td className="act-on">
                  <button className="link" onClick={() => setDraft(gym)} aria-label={`Editar ${gym.name}`}>
                    Editar
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <p className="empty">Para cadastrar a primeira academia, informe o nome e o e-mail Google do responsável.</p>
      )}
      {draft && (
        <Edit
          draft={draft}
          close={() => setDraft(undefined)}
          done={() => {
            void again();
            changed();
          }}
        />
      )}
    </>
  );
}

function Edit({ draft, close, done }: { draft: Draft; close: () => void; done: () => void }) {
  const [state, setState] = useState<"ready" | "sending" | "failed">("ready");
  async function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const { name, owner } = Object.fromEntries(new FormData(event.currentTarget));
    setState("sending");
    try {
      await (draft.id ? ask(`/admin/gyms/${draft.id}`, "PATCH", { name, owner }) : ask("/admin/gyms", "POST", { name, owner }));
      done();
      close();
    } catch {
      setState("failed");
    }
  }
  return (
    <Dialog title={draft.id ? "Editar academia" : "Criar academia"} close={close}>
      <form onSubmit={send}>
        <label>
          Nome da academia
          <input name="name" defaultValue={draft.name} minLength={2} maxLength={100} autoComplete="off" required />
        </label>
        <label>
          E-mail do Google do dono
          <input name="owner" type="email" defaultValue={draft.owner} maxLength={254} autoComplete="off" required />
        </label>
        <small>{draft.id ? "Ao trocar o e-mail, o responsável anterior perde o acesso imediatamente." : "O responsável usa essa conta para cadastrar alunos. Alunos vinculados não precisam escolher um plano individual."}</small>
        {state === "failed" && <div role="alert">Confira o nome e o e-mail antes de tentar novamente.</div>}
        <button className="button" disabled={state === "sending"}>
          {draft.id ? "Salvar" : "Criar academia"}
        </button>
      </form>
    </Dialog>
  );
}

export function Contacts() {
  const { data, failed, again } = useAsk<{ contacts: ContactRow[] }>("/admin/contacts");
  if (!data) return <Loading failed={failed} again={again} />;
  return (
    <>
      <div className="title">
        <h1>Contatos</h1>
      </div>
      {data.contacts.length ? (
        <table className="list rows">
          <thead>
            <tr>
              <th>Nome</th>
              <th>E-mail</th>
              <th>Quem é</th>
              <th>Pedido em</th>
              <th>
                <span className="hidden">O que fazer</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {data.contacts.map(({ name, email, audience, gym, created }) => (
              <tr key={audience + email}>
                <th scope="row">{name}</th>
                <td className="email">
                  <a href={`mailto:${email}`}>{email}</a>
                </td>
                <td>{audience === "academia" ? gym : "Aluno"}</td>
                <td data-label="Pedido em">{dateOf(created)}</td>
                <td className="act-on">
                  {audience === "academia" && (
                    <button
                      className="link"
                      aria-label={`Criar a academia ${gym}`}
                      onClick={() => {
                        started = { name: gym ?? "", owner: email };
                        location.hash = "#/academias";
                      }}
                    >
                      Criar academia
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <p className="empty">Ninguém preencheu o formulário do site ainda.</p>
      )}
    </>
  );
}

/** Everybody who signed up. */
export function Accounts() {
  const { data, failed, again } = useAsk<{ accounts: AccountRow[] }>("/admin/accounts");
  const [find, setFind] = useState("");
  if (!data) return <Loading failed={failed} again={again} />;
  const shown = data.accounts.filter(({ email }) => email.includes(find.trim().toLowerCase()));
  return (
    <>
      <div className="title">
        <h1>Contas</h1>
        {data.accounts.length >= WORTH_SEARCHING && (
          <input type="search" aria-label="Procurar conta pelo e-mail" placeholder="Procurar pelo e-mail" value={find} onChange={(event) => setFind(event.target.value)} />
        )}
      </div>
      {data.accounts.length ? (
        <table className="list rows">
          <thead>
            <tr>
              <th>E-mail</th>
              <th>Plano</th>
              <th>Criada em</th>
            </tr>
          </thead>
          <tbody>
            {shown.map(({ email, plan, gyms, created }) => (
              <tr key={email + created}>
                <th scope="row" className="email">
                  {email}
                </th>
                <td data-label="Plano">{[plan, ...gyms].filter(Boolean).join(", ") || <span className="soft">Não escolheu</span>}</td>
                <td data-label="Criada em">{dateOf(created)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <p className="empty">Ninguém criou conta ainda.</p>
      )}
      {data.accounts.length > 0 && !shown.length && <p className="empty">Nenhuma conta com esse e-mail.</p>}
    </>
  );
}

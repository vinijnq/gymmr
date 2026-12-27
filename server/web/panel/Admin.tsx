import { useState, type FormEvent } from "react";
import { ask, type ContactRow, count, dateOf, type GymRow, useAsk } from "./api";
import { Dialog, Loading, Switch } from "./parts";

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
  const [turning, setTurning] = useState<GymRow>();
  const [trouble, setTrouble] = useState(false);
  if (!data) return <Loading failed={failed} again={again} />;

  async function turn(gym: GymRow, app: boolean) {
    setTurning(undefined);
    setTrouble(false);
    await ask(`/admin/gyms/${gym.id}`, "PATCH", { app }).catch(() => setTrouble(true));
    await again();
  }
  return (
    <>
      <div className="title">
        <h1>Academias</h1>
        <button className="button" onClick={() => setDraft({ name: "", owner: "" })}>
          Criar academia
        </button>
      </div>
      {trouble && <p role="alert">Não deu para mudar. Tenta de novo.</p>}
      {data.gyms.length ? (
        <table className="list rows">
          <thead>
            <tr>
              <th>Academia</th>
              <th>Dono</th>
              <th>Alunos</th>
              <th>App dos alunos</th>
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
                  <small>{count(gym.joined, "já entrou", "já entraram")}</small>
                </td>
                <td>
                  <Switch on={gym.app} label={`App para os alunos de ${gym.name}`} onChange={(on) => (on ? setTurning(gym) : void turn(gym, false))} />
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
        <p className="empty">Nenhuma academia ainda. Cria a primeira com o nome dela e o e-mail do Google do dono.</p>
      )}
      <p className="note">Com o app desligado, os alunos entram no site, mas não no app, e não gastam a tua IA.</p>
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
      {turning && (
        <Dialog title={`Ligar o app para ${turning.name}?`} close={() => setTurning(undefined)}>
          <p>
            {turning.students
              ? `${count(turning.students, "aluno passa", "alunos passam")} a poder usar o app, e quem o dono cadastrar depois também.`
              : "Quem o dono cadastrar passa a poder usar o app."}{" "}
            O que eles usarem de IA sai do teu crédito.
          </p>
          <button className="button" onClick={() => void turn(turning, true)}>
            Ligar o app
          </button>
        </Dialog>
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
        <small>{draft.id ? "Se trocar o e-mail, o dono de antes perde o acesso na hora." : "O dono entra com essa conta e cadastra os alunos. O app começa desligado."}</small>
        {state === "failed" && <div role="alert">Não foi. Confere o nome e o e-mail e tenta de novo.</div>}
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
                <span className="hidden">Criar academia</span>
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

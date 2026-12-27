import { useEffect, useRef, useState, type FormEvent } from "react";
import { ArrowRight, CircleCheck, X } from "lucide-react";

export function Contact({ student, close }: { student: boolean; close: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [state, setState] = useState<"ready" | "sending" | "sent" | "failed">("ready");
  useEffect(() => {
    dialog.current?.showModal();
  }, []);

  async function send(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const values = Object.fromEntries(new FormData(e.currentTarget));
    setState("sending");
    try {
      const response = await fetch("/contato", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ ...values, audience: student ? "aluno" : "academia" }),
      });
      setState(response.ok ? "sent" : "failed");
    } catch {
      setState("failed");
    }
  }

  return (
    <dialog
      ref={dialog}
      onClose={close}
      aria-labelledby="modal-title"
      onClick={(event) => {
        if (event.target === event.currentTarget) dialog.current?.close();
      }}
    >
      <div className="modal">
        <button className="dismiss" aria-label="Fechar" onClick={() => dialog.current?.close()}>
          <X />
        </button>
        {state === "sent" ? (
          <div role="status">
            <CircleCheck className="success" />
            <h2 id="modal-title">Pedido recebido!</h2>
            <p>
              Vamos entrar em contato pelo e-mail informado para{" "}
              {student ? "explicar como acessar o gymmr." : "conversar sobre o app da sua academia."}
            </p>
            <button className="primary" onClick={() => dialog.current?.close()}>
              Voltar ao site
            </button>
          </div>
        ) : (
          <>
            <span className="kicker">{student ? "Plano individual" : "Para academias"}</span>
            <h2 id="modal-title">{student ? "Solicite seu acesso" : "Vamos criar seu app?"}</h2>
            <p>
              {student
                ? "R$ 19,90 por mês para Android. Envie seu pedido e aguarde o contato por e-mail. Não há cobrança agora."
                : "Deixe seus dados para falar com a equipe do gymmr sobre personalização e valores."}
            </p>
            <form onSubmit={send}>
              <label>
                Seu nome
                <input name="name" autoComplete="name" minLength={2} maxLength={100} pattern=".*\S.*\S.*" required />
              </label>
              {!student && (
                <label>
                  Nome da academia
                  <input name="gym" autoComplete="organization" minLength={2} maxLength={100} pattern=".*\S.*\S.*" required />
                </label>
              )}
              <label>
                E-mail
                <input name="email" autoComplete="email" type="email" maxLength={254} pattern=".+@.+\..+" required />
              </label>
              <small>Usaremos seus dados apenas para responder a esse pedido.</small>
              {state === "failed" && <div role="alert">Não foi possível enviar. Confira os dados e tente novamente.</div>}
              <button type="submit" disabled={state === "sending"} className="primary">
                {state === "sending" ? "Enviando…" : "Enviar pedido"}
                <ArrowRight />
              </button>
            </form>
          </>
        )}
      </div>
    </dialog>
  );
}

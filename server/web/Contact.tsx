import { useEffect, useRef, useState, type FormEvent } from "react";
import { X } from "lucide-react";
import { useGym } from "./theme";

export function Contact({ student, close }: { student: boolean; close: () => void }) {
  const { gym } = useGym();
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
            <h2 id="modal-title">Recebido.</h2>
            <p>
              {student ? "A gente te escreve no e-mail que tu deixou, com o acesso." : "A gente escreve no e-mail que você deixou."}
            </p>
            <button className="button" onClick={() => dialog.current?.close()}>
              Voltar ao site
            </button>
          </div>
        ) : (
          <>
            <h2 id="modal-title">{student ? "Pede teu acesso" : "Vamos fazer o app da sua academia"}</h2>
            <p>
              {student
                ? "R$ 19,90 por mês, pra Android. A gente responde por e-mail e nada é cobrado agora."
                : "Deixe seu contato e a gente responde por e-mail para combinar a marca, o teste e os valores."}
            </p>
            <form onSubmit={send}>
              <label>
                Seu nome
                <input name="name" autoComplete="name" minLength={2} maxLength={100} pattern=".*\S.*\S.*" required />
              </label>
              {!student && (
                <label>
                  Nome da academia
                  <input name="gym" defaultValue={gym.name.trim()} autoComplete="organization" minLength={2} maxLength={100} pattern=".*\S.*\S.*" required />
                </label>
              )}
              <label>
                E-mail
                <input name="email" autoComplete="email" type="email" maxLength={254} pattern=".+@.+\..+" required />
              </label>
              <small>Só usamos isso para responder o pedido.</small>
              {state === "failed" && <div role="alert">Não foi. Confere os dados e tenta de novo.</div>}
              <button type="submit" disabled={state === "sending"} className="button">
                {state === "sending" ? "Enviando…" : "Enviar pedido"}
              </button>
            </form>
          </>
        )}
      </div>
    </dialog>
  );
}

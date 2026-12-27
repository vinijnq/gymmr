import { useState } from "react";
import { ask } from "./api";
import { Dialog } from "./parts";

/** Closes the account with everything in it. Whatever somebody lost here, this stays with them. */
export function Erase({ word }: { word: string }) {
  const [state, setState] = useState<"ready" | "asking" | "erasing" | "gone" | "failed">("ready");
  async function erase() {
    setState("erasing");
    try {
      await ask("/account", "DELETE");
      setState("gone");
    } catch {
      setState("failed");
    }
  }
  const leave = () => location.replace("/entrar");
  return (
    <>
      <button className="link" onClick={() => setState("asking")}>
        {word}
      </button>
      {state === "gone" ? (
        <Dialog title="Conta apagada" close={leave}>
          <p>Os dados da conta foram apagados do servidor. Para remover também os dados do celular, apague-os pelo app ou desinstale o gymmr.</p>
          <button className="button" onClick={leave}>
            Fechar
          </button>
        </Dialog>
      ) : (
        state !== "ready" && (
          <Dialog title="Excluir conta?" close={() => setState((now) => (now === "gone" ? now : "ready"))}>
            <p>O plano, os treinos, as pesagens, as refeições e a dieta serão excluídos. Essa ação é permanente.</p>
            {state === "failed" && <p role="alert">Não foi possível excluir a conta. Tente novamente.</p>}
            <button className="button" disabled={state === "erasing"} onClick={() => void erase()}>
              {state === "erasing" ? "Apagando…" : "Apagar tudo"}
            </button>
          </Dialog>
        )
      )}
    </>
  );
}

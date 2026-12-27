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
          <p>Teu plano, os treinos, o peso e a comida saíram do servidor. O que ficou no celular sai quando tu apaga no app ou desinstala.</p>
          <button className="button" onClick={leave}>
            Fechar
          </button>
        </Dialog>
      ) : (
        state !== "ready" && (
          <Dialog title="Apagar tua conta?" close={() => setState((now) => (now === "gone" ? now : "ready"))}>
            <p>Vão junto teu plano, os treinos, o peso, as refeições e a dieta. Não tem volta.</p>
            {state === "failed" && <p role="alert">Não deu para apagar. Tenta de novo.</p>}
            <button className="button" disabled={state === "erasing"} onClick={() => void erase()}>
              {state === "erasing" ? "Apagando…" : "Apagar tudo"}
            </button>
          </Dialog>
        )
      )}
    </>
  );
}

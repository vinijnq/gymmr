import { X } from "lucide-react";
import { useEffect, useRef, type ReactNode } from "react";

/** With fewer than this a list fits on the screen. */
export const WORTH_SEARCHING = 12;

export function Loading({ failed, again }: { failed: boolean; again: () => void }) {
  return (
    <div className="waiting" role="status">
      {failed ? (
        <>
          <p>Não foi possível carregar os dados.</p>
          <button className="link" onClick={again}>
            Tentar de novo
          </button>
        </>
      ) : (
        <p>Carregando…</p>
      )}
    </div>
  );
}

export function Dialog({ title, close, children }: { title: string; close: () => void; children: ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  return (
    <dialog ref={dialog} onClose={close} aria-labelledby="dialog-title">
      <div className="modal">
        <button className="dismiss" aria-label="Fechar" onClick={() => dialog.current?.close()}>
          <X />
        </button>
        <h2 id="dialog-title">{title}</h2>
        {children}
      </div>
    </dialog>
  );
}

export function Switch({ on, label, onChange, disabled }: { on: boolean; label: string; onChange: (on: boolean) => void; disabled?: boolean }) {
  return (
    <button className="switch" role="switch" aria-checked={on} aria-label={label} disabled={disabled} onClick={() => onChange(!on)}>
      <span aria-hidden="true">{on ? "Ligado" : "Desligado"}</span>
      <i />
    </button>
  );
}

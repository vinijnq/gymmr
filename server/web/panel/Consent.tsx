import { useState } from "react";
import { ask, type Me } from "./api";

export function Documents() {
  return <p><a href="/termos" target="_blank" rel="noopener">Termos de Uso</a> · <a href="/privacidade" target="_blank" rel="noopener">Política de Privacidade</a></p>;
}

export function Consent({ me, submit, busy, trouble }: { me: Me; submit: () => void; busy: boolean; trouble?: string }) {
  const [checked, setChecked] = useState<Record<string, boolean>>({});
  const keys = ["terms", "health", "ai"] as const;
  return <section className="consent">
    <h1>{me.account ? "Revise os termos" : "Crie sua conta"}</h1>
    <p>{me.email}</p>
    <Documents />
    <p>Leia os documentos antes de continuar. A personalização depende dos dois consentimentos. Você pode retirá-los no painel e interromper o acesso aos treinos.</p>
    {keys.map(key => <label key={key}>
      <input type="checkbox" disabled={busy} checked={!!checked[key]} onChange={e => setChecked({ ...checked, [key]: e.target.checked })} />
      <span>{me.legal.choices[key]}</span>
    </label>)}
    {trouble && <p role="alert">{trouble}</p>}
    <button className="button" disabled={busy || !keys.every(key => checked[key])} onClick={submit}>
      {busy ? "Salvando…" : me.account ? "Confirmar e continuar" : "Criar conta"}
    </button>
  </section>;
}

export function Permissions({ me }: { me: Me }) {
  const [failed, setFailed] = useState(false);
  async function revoke() {
    if (!confirm("Retirar os dois consentimentos? O acesso aos treinos e o compartilhamento de frequência serão suspensos. Seu histórico será mantido até a exclusão.")) return;
    try {
      await ask("/consent", "DELETE");
      location.replace("/cadastro");
    } catch {
      setFailed(true);
    }
  }
  return <>
    <Documents />
    {me.legal.accepted && <>
      <p>Aceite de {new Date(me.legal.accepted).toLocaleString("pt-BR")} · versão {me.legal.version.slice(0, 12)}</p>
      <button className="link" onClick={() => void revoke()}>Retirar consentimentos de saúde e IA</button>
      {failed && <p role="alert">Não foi possível retirar os consentimentos. Tente novamente.</p>}
    </>}
  </>;
}

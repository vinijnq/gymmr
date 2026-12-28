import { useCallback, useEffect, useState } from "react";

export type Me = {
  legal: { version: string; accepted: string | null; choices: Record<"terms" | "health" | "ai", string> };
  email: string; admin: boolean;
  /** What is missing for the app to open. */
  state: "ok" | "no_account" | "no_plan";
  account: boolean;
  /** What their own plan is called. */
  plan: string | null;
  plans: { id: string; name: string; cents: number }[];
  /** There is something of theirs on the server. */
  kept: boolean;
  gyms: { id: string; name: string }[];
  memberships: { gym: string; name: string; joined: boolean; shares: boolean }[];
};
export type GymRow = { id: string; name: string; owner: string; students: number; joined: number };
export type ContactRow = { created: string; audience: "academia" | "aluno"; name: string; gym: string | null; email: string };
export type AccountRow = { email: string; created: string; plan: string | null; gyms: string[] };
export type Student = { id: string; email: string; joined: string | null; presence: { days: number; last: string | null } | null };
export type OwnGym = { id: string; name: string; month: string; students: Student[] };

export class Refused extends Error {
  constructor(readonly status: number, readonly reason: string) {
    super(reason);
  }
}

/** Asks our own server. Whoever is not signed in any more goes back to the sign-in page. */
export async function ask<T>(path: string, method = "GET", body?: unknown): Promise<T> {
  const answer = await fetch("/painel/api" + path, {
    method,
    ...(method !== "GET" && { headers: { "Content-Type": "application/json" }, body: body === undefined ? undefined : JSON.stringify(body) }),
  });
  const said = await answer.json().catch(() => ({}));
  if (answer.status === 401 && location.pathname.startsWith("/painel")) {
    location.replace("/entrar");
    return new Promise(() => {});
  }
  if (!answer.ok) throw new Refused(answer.status, said.error ?? "");
  return said;
}

/** What is at a path, and how to get it again. What was there stays on the screen in the meantime. */
export function useAsk<T>(path: string) {
  const [data, setData] = useState<T>();
  const [failed, setFailed] = useState(false);
  const again = useCallback(async () => {
    try {
      setData(await ask<T>(path));
      setFailed(false);
    } catch {
      setFailed(true);
    }
  }, [path]);
  useEffect(() => void again(), [again]);
  return { data, failed, again };
}

const number = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 1 });
export const said = (value: number) => number.format(value);
const short = new Intl.DateTimeFormat("pt-BR", { day: "2-digit", month: "2-digit", timeZone: "UTC" });
/** A calendar day, like 2027-01-04. */
export const dayOf = (day: string) => short.format(new Date(`${day}T00:00:00Z`));
/** A moment, on the calendar of whoever is looking. */
export const dateOf = (moment: string) => new Date(moment).toLocaleDateString("pt-BR", { day: "2-digit", month: "2-digit", year: "numeric" });
export const count = (many: number, one: string, more: string) => `${said(many)} ${many === 1 ? one : more}`;

// A voz dita o filme. Cada passo do roteiro começa quando o anterior acaba, e a fala gravada troca
// a duração estimada pela de verdade. Nenhuma cena usa segundo solto: tudo parte daqui.
import roteiro from './roteiro.json'
import gravado from './audio/gravado.json'
import { clamp, ease, ramp } from '../desenho'

type Passo = {
  id: string
  dur: number
  cena?: string
  quem?: string
  texto?: string
  legenda?: string[][]
}
export type Trecho = { i: number; f: number; d: number }
type Gravado = Record<string, { dur: number; boca: number[] }>
const vozes = gravado as Gravado
export const FPS = 30
const quadro = (s: number) => Math.round(s * FPS) / FPS

let agora = 0
export const passos = (roteiro.passos as Passo[]).map((p) => {
  const d = quadro(vozes[p.id]?.dur ?? p.dur)
  const passo = { ...p, i: agora, d, f: agora + d }
  agora = passo.f
  return passo
})
export const DURACAO = agora
export const b = Object.fromEntries(passos.map(({ id, i, f, d }) => [id, { i, f, d }])) as Record<
  string,
  Trecho
>

const inicios = passos.filter((p) => p.cena)
export const cenas = inicios.map((p, n) => ({
  nome: p.cena!,
  i: p.i,
  f: inicios[n + 1]?.i ?? DURACAO,
}))
export const cena = (t: number) => cenas.findLast((c) => t >= c.i - 1e-6) ?? cenas[0]

/** 0 a 1 ao longo de um passo, ou de um pedaço dele. */
export const em = (t: number, id: string, a = 0, z = 1) =>
  ramp(t, b[id].i + b[id].d * a, b[id].i + b[id].d * z)
/** Entra no começo de `de` e sai no fim de `ate`. */
export const entre = (t: number, de: string, ate = de, d = 0.16) =>
  ease(ramp(t, b[de].i, b[de].i + d)) * (1 - ease(ramp(t, b[ate].f, b[ate].f + d)))
/** Mola que passa do ponto e assenta. */
export const mola = (t: number, t0: number, f = 2.6, z = 0.42) => {
  const x = t - t0
  if (x <= 0) return 0
  const w = 2 * Math.PI * f
  const wd = w * Math.sqrt(1 - z * z)
  return 1 - Math.exp(-z * w * x) * (Math.cos(wd * x) + ((z * w) / wd) * Math.sin(wd * x))
}

export const falaEm = (t: number) => passos.find((p) => p.quem && t >= p.i && t < p.f)
/** Abertura da boca, de 0 a 1. Vem do volume da gravação. Sem gravação, abre por sílaba. */
export function boca(t: number, quem: string) {
  const p = falaEm(t)
  if (!p || p.quem !== quem) return 0
  const voz = vozes[p.id]
  if (voz) return (voz.boca[Math.round((t - p.i) * FPS)] ?? 0) / 100
  const silabas = p.texto!.replace(/<[^>]+>/g, '').match(/[aeiouáéíóúâêôãõ]+/gi)!.length
  const x = ((t - p.i) / p.d) * silabas
  return clamp(Math.sin(Math.PI * (x % 1)) * (0.62 + 0.38 * Math.sin(Math.floor(x) * 2.4)))
}
/** O pedaço de legenda da vez, dividido pelo tamanho de cada parte. */
export function legenda(t: number) {
  const p = falaEm(t)
  if (!p?.legenda?.length) return null
  const pesos = p.legenda.map((l) => l.join(' ').length + 3)
  const soma = pesos.reduce((a, x) => a + x, 0)
  let i = p.i
  for (const [n, linhas] of p.legenda.entries()) {
    const f = i + (p.d * pesos[n]) / soma
    if (t < f || n === p.legenda.length - 1) return { linhas, i, quem: p.quem!, id: p.id }
    i = f
  }
  return null
}

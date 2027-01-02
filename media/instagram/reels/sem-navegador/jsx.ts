// JSX que vira texto SVG. Serve pros desenhos dos Reels, que são funções puras de `t`, sem hooks.
const MANTEM = new Set([
  'viewBox',
  'preserveAspectRatio',
  'patternUnits',
  'patternTransform',
  'patternContentUnits',
  'gradientUnits',
  'gradientTransform',
  'spreadMethod',
  'clipPathUnits',
  'maskUnits',
  'textLength',
  'lengthAdjust',
  'pathLength',
  'stdDeviation',
  'refX',
  'refY',
])
const nome = (k: string) => (MANTEM.has(k) ? k : k.replace(/[A-Z]/g, (c) => '-' + c.toLowerCase()))
const limpa = (s: unknown) =>
  String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
class Svg {
  constructor(public s: string) {}
}
function filhos(x: unknown): string {
  if (x == null || x === true || x === false) return ''
  if (Array.isArray(x)) return x.map(filhos).join('')
  return x instanceof Svg ? x.s : limpa(x)
}
export const Fragment = ({ children }: { children?: unknown }) => new Svg(filhos(children))
export function jsx(tipo: unknown, { children, ...p }: Record<string, unknown>): Svg {
  if (typeof tipo === 'function') return tipo({ ...p, children })
  let s = '<' + tipo
  for (const [k, v] of Object.entries(p)) {
    if (v == null || v === false) continue
    if (typeof v === 'number' && !Number.isFinite(v)) throw new Error(`${tipo} ${k} = ${v}`)
    const valor =
      k === 'style'
        ? Object.entries(v as object)
            .map(([a, b]) => `${nome(a)}:${b}`)
            .join(';')
        : v
    if (/NaN|undefined|Infinity/.test(String(valor))) throw new Error(`${tipo} ${k} = ${valor}`)
    s += ` ${nome(k)}="${limpa(valor)}"`
  }
  const dentro = filhos(children)
  return new Svg(dentro ? `${s}>${dentro}</${tipo}>` : s + '/>')
}
export const jsxs = jsx
export const jsxDEV = jsx
export const texto = (x: unknown) => filhos(x)

// O filme inteiro como função do tempo. O Remotion (Filme.tsx) e o renderizador sem navegador usam este arquivo.
import { Logo } from '../Art'
import { ink, milk, red, gold, pen, ramp, ease, wave, clamp } from '../desenho'
import { Impact, Paint } from '../milagre/Sala'
import {
  CenaBolao,
  CenaCasa,
  CenaFevereiro,
  CenaFim,
  CenaLigacao,
  CenaPadaria,
  CenaPesames,
  CenaPorta,
  CenaPromessas,
  diaDe,
} from './Cenas'
import { Coxinha, Etiqueta } from './Coisas'
import { Tintas } from './Lugares'
import { Renan } from './Renan'
import { Mascote } from './Mascote'
import { b, cena, em, legenda, mola } from './tempos'
export { FPS, DURACAO } from './tempos'

const CENAS: Record<string, (p: { t: number }) => React.ReactNode> = {
  porta: CenaPorta,
  pesames: CenaPesames,
  promessas: CenaPromessas,
  bolao: CenaBolao,
  dia2: CenaCasa,
  dia3: CenaCasa,
  dia4: CenaCasa,
  ligacao: CenaLigacao,
  outra: CenaCasa,
  fevereiro: CenaFevereiro,
  padaria: CenaPadaria,
  fim: CenaFim,
}

function Gancho({ t }: { t: number }) {
  const some = ramp(t, b.morreu.i - 0.12, b.morreu.i)
  if (some >= 1) return null
  return (
    <g
      transform={`translate(270 ${134 - 200 * some}) rotate(-3) scale(${1 + 0.012 * wave(t * 1.2)})`}
      textAnchor="middle"
      paintOrder="stroke"
      stroke={ink}
      strokeLinejoin="round"
    >
      <text fontSize="52" strokeWidth="15" fill={milk}>
        TODO MUNDO TEM
      </text>
      <text y="66" fontSize="74" strokeWidth="18" fill={gold}>
        UM RENAN
      </text>
    </g>
  )
}

/** Quantos dias passaram e quantos treinos ele fez. O segundo número nunca muda. */
function Placar({ t, nome }: { t: number; nome: string }) {
  const dia = nome === 'dia2' ? 2 : nome === 'dia3' ? 3 : nome === 'fevereiro' ? diaDe(t) : 4
  const i = nome === 'dia2' ? b.sofa.i : nome === 'dia3' ? b.gota.i : nome === 'dia4' ? b.coberta.i : -9
  const bate = nome === 'outra' || nome === 'fevereiro' ? 1 : 1.35 - 0.35 * mola(t, i, 3.2, 0.5)
  return (
    <g transform="translate(150 152)">
      <g transform={`rotate(-5) scale(${bate})`}>
        <rect x="-98" y="-45" width="196" height="88" rx="16" fill={red} {...pen} strokeWidth="6" />
        <text y="22" textAnchor="middle" fontSize="62" fill="white">
          DIA {dia}
        </text>
      </g>
      <g transform="translate(222 2)">
        <rect x="-104" y="-38" width="236" height="76" rx="14" fill={milk} {...pen} strokeWidth="5" />
        <text x="-88" y="-7" fontSize="23" fill={ink}>
          TREINOS: 1 DE 365
        </text>
        <rect x="-88" y="6" width="204" height="18" rx="9" fill="#e2d6c0" {...pen} strokeWidth="3.5" />
        <rect x="-86" y="8" width="9" height="14" rx="4" fill={red} />
      </g>
    </g>
  )
}

/** As chamadas pra quem assiste: comentar o palpite e conferir se acertou. */
function Chamadas({ t }: { t: number }) {
  const abre = mola(t, b.otimista.f - 0.05, 2.8, 0.5)
  const fecha = ramp(t, b.palpite.f - 0.12, b.palpite.f)
  const certo =
    t >= b['virou-vaso'].i && t < b['virou-vaso'].f ? mola(t, b['virou-vaso'].i + 0.12, 2.8, 0.5) : 0
  return (
    <>
      {abre > 0 && fecha < 1 && t < b.palpite.f && (
        <g
          transform={`translate(270 ${716 + 260 * fecha}) scale(${abre * (1 + 0.02 * wave(t * 1.9))}) rotate(-2)`}
        >
          <path
            d="M-232-62H232Q246-62 246-48V44Q246 58 232 58H-150L-196 96L-190 58H-232Q-246 58-246 44V-48Q-246-62-232-62Z"
            fill={milk}
            {...pen}
            strokeWidth="6"
          />
          <text y="-14" textAnchor="middle" fontSize="35" fill={ink}>
            E TU? QUANTOS DIAS?
          </text>
          <text y="36" textAnchor="middle" fontSize="44" fill={red}>
            COMENTA TEU PALPITE
          </text>
        </g>
      )}
      {certo > 0 && (
        <g transform={`scale(1) translate(270 762) rotate(-2) scale(${certo})`}>
          <rect x="-238" y="-50" width="476" height="94" rx="16" fill={gold} {...pen} strokeWidth="6" />
          <text y="-10" textAnchor="middle" fontSize="28" fill={ink}>
            QUEM APOSTOU 1 DIA
          </text>
          <text y="30" textAnchor="middle" fontSize="39" fill={ink}>
            ACERTOU
          </text>
        </g>
      )}
    </>
  )
}

const CORES: Record<string, string> = { renan: gold, mascote: '#ff9a5c', dono: '#9be0ee' }
function Legenda({ t }: { t: number }) {
  const l = legenda(t)
  if (!l) return null
  const grita = ['morreu', 'coxinha', 'renan'].includes(l.id)
  const maior = Math.max(...l.linhas.map((s) => s.length))
  const tam = Math.min(grita ? 70 : 54, 850 / maior)
  const a = mola(t, l.i - 0.03, 3.6, 0.6)
  return (
    <g
      transform={`translate(270 738) scale(${0.8 + 0.2 * a}) rotate(${grita ? -3 : 0})`}
      fontSize={tam}
      textAnchor="middle"
      stroke="#150f20"
      strokeWidth={tam * 0.27}
      strokeLinejoin="round"
      paintOrder="stroke"
    >
      {l.linhas.map((s, i) => (
        <text
          key={i}
          y={tam * 1.06 * (i - (l.linhas.length - 1) / 2 + 0.3)}
          fill={i === l.linhas.length - 1 ? CORES[l.quem] : 'white'}
        >
          {s}
        </text>
      ))}
    </g>
  )
}

/** Círculo que fecha no girassol e abre na coxinha. */
function Iris({ t }: { t: number }) {
  const a = em(t, 'virou-vaso', 0.86, 1)
  const z = ramp(t, b.sininho.i, b.sininho.i + 0.3)
  const fora = t < b['virou-vaso'].i || z >= 1
  if (fora || (a <= 0 && t < b.sininho.i)) return null
  const r = t < b.sininho.i ? 760 * (1 - a) ** 1.6 : 760 * ease(z)
  const [x, y] = t < b.sininho.i ? [341, 334] : [382, 420]
  return (
    <path
      fillRule="evenodd"
      fill={ink}
      d={`M-10-10H550V970H-10Z M${x - r} ${y}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0Z`}
    />
  )
}

const BATIDAS = ['encara', 'virada', 'cinco-litros', 'coxinha', 'quadro', 'sofa', 'gota', 'coberta']
function Clarao({ t }: { t: number }) {
  const k = Math.max(
    0,
    ...BATIDAS.slice(1).map((id) => (t >= b[id].i ? 1 - ramp(t, b[id].i, b[id].i + 0.11) : 0)),
  )
  return k > 0 ? <rect width="540" height="960" fill="#fff7d6" opacity={0.6 * k} /> : null
}

function Tela({ children }: { children: React.ReactNode }) {
  return (
    <svg viewBox="0 0 540 960" width="1080" height="1920" fontFamily="Lilita One">
      <Paint />
      <Tintas />
      <rect width="540" height="960" fill={ink} />
      {children}
    </svg>
  )
}

export function Quadro({ t }: { t: number }) {
  const { nome } = cena(t)
  const Cena = CENAS[nome]
  const placar = ['dia2', 'dia3', 'dia4', 'outra', 'fevereiro'].includes(nome)
  return (
    <Tela>
      <Cena t={t} />
      {nome !== 'fim' && nome !== 'promessas' && (
        <rect width="540" height="960" fill="url(#vinheta)" opacity=".5" />
      )}
      {placar && <Placar t={t} nome={nome} />}
      <Chamadas t={t} />
      <Iris t={t} />
      <Clarao t={t} />
      <Gancho t={t} />
      <Legenda t={t} />
      {nome === 'fim' && (
        <g transform={`translate(182 ${872 + 120 * (1 - clamp(mola(t, b.assina.i, 2.4, 0.6)))}) scale(.96)`}>
          <rect x="-50" y="-49" width="290" height="90" rx="46" fill={milk} {...pen} />
          <Logo />
        </g>
      )}
    </Tela>
  )
}

export function Capa() {
  return (
    <Tela>
      <rect width="540" height="960" fill="#ffb52e" />
      <g transform="translate(10 120)">
        <Impact t={0.2} c="#fff3b0" />
      </g>
      <g transform="translate(270 578) scale(1.34)">
        <Renan
          t={0.6}
          cabeca={-4}
          cara={{ talk: 0.9, riso: 1, sobe: -0.8, pisca: false }}
          esq={{ em: [-98, -118], tipo: 'punho' }}
          dir={{ em: [98, -118], tipo: 'punho' }}
        />
      </g>
      <path d="M0 716L540 672V970H0Z" fill="#21132e" {...pen} strokeWidth="6" />
      <g transform="translate(112 640) scale(1.06)">
        <Mascote t={1} humor={{ serio: 0.7, riso: 0, olhar: [0.6, -0.5] }} />
      </g>
      <g transform="translate(446 716) rotate(10) scale(1.1)">
        <Coxinha rosto />
      </g>
      <g
        textAnchor="middle"
        paintOrder="stroke"
        stroke={ink}
        strokeLinejoin="round"
        transform="translate(270 168) rotate(-4)"
      >
        <text fontSize="84" strokeWidth="20" fill={milk}>
          O RENAN
        </text>
        <text y="88" fontSize="104" strokeWidth="22" fill={red}>
          NOVO
        </text>
      </g>
      <Etiqueta x={398} y={296} w={200} tam={29} r={5}>
        ATÉ DIA 1
      </Etiqueta>
      <g transform="translate(180 858) scale(.96)">
        <rect x="-50" y="-49" width="290" height="90" rx="46" fill={milk} {...pen} />
        <Logo />
      </g>
    </Tela>
  )
}

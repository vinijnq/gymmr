import { ink, milk, red, pen, wave } from '../desenho'
import { Foot, PhoneGlove, RestingGlove } from '../Art'

type Ponto = [number, number]
export type Luva = {
  em: Ponto
  tipo?: 'solta' | 'celular' | 'punho' | 'aponta' | 'aberta' | 'caneta' | 'pinca'
  giro?: number
  /** Quanto o braço de borracha cai no meio. */
  cai?: number
}
export type Humor = {
  talk?: number
  choque?: number
  triste?: number
  bravo?: number
  /** Olho fechado e sorriso de canto. */
  calmo?: number
  /** Pálpebra no meio do olho, cara de quem não acredita. */
  serio?: number
  olhar?: Ponto
  riso?: number
}

function Mao({ tipo }: { tipo: Luva['tipo'] }) {
  if (tipo === 'celular') return <PhoneGlove />
  if (!tipo || tipo === 'solta') return <RestingGlove x={0} y={0} mirror />
  return (
    <g {...pen} fill="white">
      {tipo === 'aponta' ? (
        <>
          <path d="M-13 9Q-21-3-13-15L-8-18L-8-43Q-7-52 1-52Q9-51 8-42L7-21Q22-23 21-11Q22 4 16 11Q2 18-13 9Z" />
          <path d="M-12-6Q0-11 6-6Q8 0 0 2L-5 3M8-11H19M8-2H19" fill="none" strokeWidth="3" />
        </>
      ) : tipo === 'aberta' ? (
        <>
          <path d="M-12 8Q-30 3-31-10Q-29-18-20-12L-13-8L-17-31Q-17-40-9-39Q-4-38-3-30L-1-20L2-37Q5-44 12-41Q17-38 15-30L12-17L19-29Q25-34 29-29Q32-24 28-18L18 0Q17 14 3 15Q-6 15-12 8Z" />
          <path d="M-8 1Q0 7 8 2" fill="none" strokeWidth="3" />
        </>
      ) : tipo === 'pinca' || tipo === 'caneta' ? (
        <>
          <path d="M-15 11Q-24-3-15-15Q-7-22 1-16Q8-23 15-16Q24-11 20-1Q22 11 12 16Q-3 21-15 11Z" />
          <path d="M-2-16L-2-5M9-17L9-5M-15 5Q-25 0-21-10Q-14-18-7-9" strokeWidth="3" />
          {tipo === 'caneta' && (
            <g transform="rotate(24) translate(-8 -24)">
              <rect x="-7" y="-24" width="14" height="46" rx="4" fill={red} />
              <path d="M-5-24L-2-37H3L5-24Z" fill={ink} />
            </g>
          )}
        </>
      ) : (
        <>
          <path d="M-16 9Q-23-9-13-17Q-1-25 13-17Q23-9 17 8Q2 19-16 9Z" />
          <path d="M-4-18V-7M7-18V-7M-15-2Q-4-7 5-1Q7 5-2 8" fill="none" strokeWidth="3" />
        </>
      )}
      <rect x="-14" y="11" width="28" height="11" rx="5" />
    </g>
  )
}

export function Mascote({
  t,
  humor = {},
  esq = { em: [-89, 60] },
  dir = { em: [90, 60] },
  chapeu = [0, 0, 0],
  naMao = false,
  inclina = 0,
  desce = 0,
  pula = 0,
  passo = 0,
  semPernas = false,
}: {
  t: number
  humor?: Humor
  esq?: Luva
  dir?: Luva
  /** O quadrado laranja é o chapéu. Deslocamento e giro a partir da cabeça. */
  chapeu?: [number, number, number]
  /** Desenha o chapéu por cima do corpo, quando ele sai da cabeça. */
  naMao?: boolean
  inclina?: number
  desce?: number
  pula?: number
  passo?: number
  semPernas?: boolean
}) {
  const {
    talk = 0,
    choque = 0,
    triste = 0,
    bravo = 0,
    calmo = 0,
    serio = 0,
    olhar = [0, 0],
    riso = 0.25,
  } = humor
  const dy = 2 * wave(t * 0.62) + desce - 5 * talk - pula
  const pisca = t % 2.63 > 2.52 && choque < 0.3
  const s = passo
  const Chapeu = (
    <g transform={`translate(${-28 + chapeu[0]} ${-70 + chapeu[1] - 9 * choque}) rotate(${chapeu[2]})`}>
      <path d="M-29-24H29V23H-29Z" fill={red} stroke="#211324" strokeWidth="3.4" />
      <path d="M-27-22H27V-6L-27 10Z" fill="#ff7236" />
    </g>
  )
  const braco = (m: Luva, lado: number) => {
    const [x, y] = m.em
    const ox = lado * 52,
      oy = 24 + dy
    const cai = m.cai ?? 22
    return (
      <path
        d={`M${ox} ${oy}Q${(ox + x) / 2 + lado * cai * 0.9} ${(oy + y) / 2 + cai} ${x} ${y + 4}`}
        fill="none"
        stroke="#100d19"
        strokeWidth="16"
        strokeLinecap="round"
      />
    )
  }
  const luva = (m: Luva, lado: number) => (
    <g
      transform={`translate(${m.em[0]} ${m.em[1]}) scale(${m.tipo === 'celular' ? 1 : lado} 1) rotate(${m.giro ?? 0})`}
    >
      <Mao tipo={m.tipo} />
    </g>
  )
  return (
    <g>
      {!semPernas && (
        <>
          <path
            d={`M-24 ${44 + desce}Q-58 ${70 + desce / 2} ${-42 + s * 34} ${118 - Math.max(s, 0) * 20 - pula}M28 ${48 + desce}Q52 ${78 + desce / 2} ${46 - s * 34} ${118 + Math.min(s, 0) * 20 - pula}`}
            fill="none"
            stroke={ink}
            strokeWidth="20"
          />
          <Foot x={-46 + s * 34} y={126 - Math.max(s, 0) * 22 - pula} angle={-4 + s * 18} />
          <Foot x={44 - s * 34} y={126 + Math.min(s, 0) * 22 - pula} angle={-4 - s * 18} />
        </>
      )}
      {braco(esq, -1)}
      {braco(dir, 1)}
      <g transform={`translate(0 ${dy}) rotate(${inclina} 0 55)`}>
        <path d="M-68 71V4H-34V-35H12V-82H69V71Z" fill="url(#body)" stroke="#100c18" strokeWidth="3" />
        <path d="M-66 65V5H-33V-33H13V-80H67" fill="none" stroke="#ffb374" strokeWidth="2" />
        <path d="M-65 45Q-4 69 67 33V70H-66Z" fill="url(#pontos)" opacity=".95" />
        {!naMao && Chapeu}
        <g transform={`translate(${18 + olhar[0] * 6} ${-1 + triste * 4 + olhar[1] * 4})`}>
          {[-1, 1].map((j) => (
            <g key={j} transform={`translate(${j * 14} 0)`}>
              {pisca || calmo > 0.7 ? (
                <path
                  d={calmo > 0.7 ? 'M-8 0Q-1-10 9 1' : 'M-9 1H10'}
                  fill="none"
                  stroke={milk}
                  strokeWidth="4.4"
                  strokeLinecap="round"
                />
              ) : (
                <>
                  <ellipse
                    rx={9 + choque * 2}
                    ry={17 + 6 * choque - 3 * bravo - 5 * triste - 2 * serio}
                    fill="white"
                  />
                  <ellipse
                    cx={olhar[0] * 4}
                    cy={olhar[1] * 6}
                    rx={4.2 - 1.2 * choque}
                    ry={7 - 2 * choque}
                    fill="#171320"
                  />
                  {serio > 0.05 && <path d={`M-12-22H12V${-17 + 15 * serio}H-12Z`} fill="#15111f" />}
                  {serio > 0.05 && (
                    <path
                      d={`M-10 ${-17 + 15 * serio}H10`}
                      stroke={milk}
                      strokeWidth="3.6"
                      strokeLinecap="round"
                    />
                  )}
                </>
              )}
              {serio < 0.5 && (
                <path
                  d={`M${-j * 10} ${-24 + 10 * bravo - 7 * triste - 9 * choque} L${8 * j} ${-25 - 3 * bravo + 7 * triste - 5 * choque}`}
                  fill="none"
                  stroke={milk}
                  strokeWidth="4.3"
                  strokeLinecap="round"
                />
              )}
            </g>
          ))}
          {talk > 0.07 || choque > 0.55 ? (
            <g>
              <ellipse
                cy="34"
                rx={7 + talk * 11}
                ry={3 + 13 * talk + 8 * choque}
                fill="#521c33"
                stroke={milk}
                strokeWidth="2.5"
              />
              <ellipse
                cy={35 + 7 * talk + 4 * choque}
                rx={4 + 6 * talk}
                ry={1 + 4 * talk + 3 * choque}
                fill="#ff715e"
              />
            </g>
          ) : (
            <path
              d={`M-17 32Q${6 * calmo} ${32 + 30 * riso + 10 * calmo - 20 * triste - 12 * bravo} 17 ${32 - 5 * calmo}`}
              stroke={milk}
              strokeWidth="4.4"
              strokeLinecap="round"
              fill="none"
            />
          )}
        </g>
      </g>
      {naMao && Chapeu}
      {luva(esq, -1)}
      {luva(dir, 1)}
    </g>
  )
}

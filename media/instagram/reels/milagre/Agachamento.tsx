import { ramp, wave, ink, red, milk, gold } from '../desenho'
import { line } from './Sala'

type P = { x: number; y: number }
type Lado = -1 | 1
const rad = Math.PI / 180
const { sin, cos, sqrt, hypot, atan2 } = Math
// Projeção em três quartos. O pé fica no chão e a barra sobe sobre o meio do pé.
const camera = 59 * rad
const projeta = (frente: number, altura: number, lado = 0): P => ({
  x: 255 - frente * sin(camera) + lado * cos(camera),
  y: 775 - altura + 0.122 * (frente * cos(camera) + lado * sin(camera)),
})
function entre(a: P, b: P, f: number): P {
  return { x: a.x + f * (b.x - a.x), y: a.y + f * (b.y - a.y) }
}
function segmento(a: P, b: P) {
  const angulo = atan2(b.x - a.x, a.y - b.y) / rad
  return {
    comprimento: hypot(b.x - a.x, b.y - a.y),
    eixo: `translate(${a.x} ${a.y}) rotate(${angulo})`,
  }
}
function flexao(t: number) {
  // Preparação, descida controlada, mudança de direção e saída do ponto de maior esforço.
  const descida = ramp(t, 0.14, 1.41)
  const subida = ramp(t, 1.47, 2.57)
  const curva = (p: number) => p * (1.14 + p * (0.72 - 0.86 * p)) * (1 - (1 - p) ** 9)
  const volta = 1 - subida
  return t < 1.45 ? curva(descida) : curva(volta)
}
export function pose(t: number) {
  const q = flexao(t)
  const canela = (2.5 + 33 * q) * rad
  const coxa = (4 + 91 * q) * rad
  const base = 83,
    quadril = 44
  const joelho = 70 + 25 * q
  const tibiaXZ = sqrt(154 ** 2 - (joelho - base) ** 2)
  const femurXZ = sqrt(161 ** 2 - (joelho - quadril) ** 2)
  const xK = tibiaXZ * sin(canela),
    yK = tibiaXZ * cos(canela)
  const xH = xK - femurXZ * sin(coxa),
    yH = yK + femurXZ * cos(coxa)
  const meioPe = 18
  const yB = yH + sqrt(164 ** 2 - (meioPe - xH) ** 2)
  const lado = (s: Lado) => ({
    tornozelo: projeta(0, 0, s * base),
    joelho: projeta(xK, yK, s * joelho),
    quadril: projeta(xH, yH, s * quadril),
  })
  return { q, lado, centro: projeta(xH, yH), barra: projeta(meioPe, yB) }
}
type Pose = ReturnType<typeof pose>
function Perna({ pose: p, s }: { pose: Pose; s: Lado }) {
  const { tornozelo: a, joelho: j, quadril: h } = p.lado(s)
  const perto = s === 1
  const canela = segmento(a, j)
  const coxa = segmento(j, h)
  const L = canela.comprimento,
    C = coxa.comprimento
  const pele = perto ? '#e7844b' : '#a04432'
  return (
    <g {...line}>
      <g transform={canela.eixo}>
        <path
          d={`M-21 4L-30 ${-L + 9} Q-25 ${-L - 29} 25 ${-L - 13} Q42 ${-0.54 * L} 19 -29L17 4Z`}
          fill={pele}
        />
        <path
          d={`M9 ${-L + 21}Q23 ${-0.55 * L} 4 -13H17L29 ${-L + 10}Z`}
          fill="#7d3032"
          stroke="none"
          opacity=".32"
        />
        <path d="M-21 5L-27-74Q0-64 29-74L19 4Z" fill={perto ? '#fff8e2' : '#cec0cd'} />
        <path
          d="M-24-58Q0-49 25-58M-24-48Q0-39 25-48"
          fill="none"
          stroke="#f15c38"
          strokeWidth="6"
        />
        <path
          d={`M-33 ${-L - 3}L-32 ${-L + 35}Q0 ${-L + 44} 33 ${-L + 31}L33 ${-L - 8}Z`}
          fill="#342039"
        />
        <path
          d={`M-26 ${-L + 24}Q-2 ${-L + 31} 27 ${-L + 22}`}
          fill="none"
          stroke="#73516e"
          strokeWidth="5"
        />
      </g>
      <g transform={coxa.eixo}>
        <path
          d={`M-29 5Q-46 ${-0.59 * C} -36 ${-C}L32 ${-C - 4}Q50 ${-0.67 * C} 26 7Q1 27-29 5Z`}
          fill={pele}
        />
        <path
          d={`M-37 ${-0.39 * C}L-48 ${-C - 6}Q-22 ${-C - 49} 31 ${-C - 28}L45 ${-0.37 * C}Q-2 ${-0.26 * C} -37 ${-0.39 * C}Z`}
          fill={perto ? '#262542' : '#171731'}
        />
        <path
          d={`M24 ${-C - 13}L28 ${-0.39 * C}`}
          stroke={perto ? '#43c6ad' : '#24656f'}
          strokeWidth="8"
        />
      </g>
      <g transform={`translate(${a.x} ${a.y}) scale(${perto ? 0.85 : 1.08} 1)`}>
        <path
          d="M-22-12Q-4 2 15-9L25-13Q36 3 36 35H-86Q-92 16-72 12L-56 9Q-38 2-32-16Z"
          fill={perto ? '#fb5524' : '#b93e24'}
        />
        <path d="M-85 25Q-50 31-9 26L34 24L37 38Q-20 43-86 37Z" fill={milk} />
        <path
          d="M-52 7L-39 14M-40 1L-27 9M-29-5L-16 4"
          stroke="#fff6db"
          fill="none"
          strokeWidth="6"
        />
        <path d="M10 13H24V-1H17V5H10Z" fill={milk} stroke="none" />
      </g>
    </g>
  )
}

function Joelheira({ pose: p, s }: { pose: Pose; s: Lado }) {
  const { joelho: j } = p.lado(s)
  return (
    <g transform={`translate(${j.x} ${j.y}) rotate(${3 - 17 * p.q})`} {...line}>
      <path d="M-32 16Q-43-10-23-26Q-6-40 25-24L34 10Q4 31-32 16Z" fill="#30223d" />
      <path d="M-27-1Q-24-20 3-21" stroke="#755172" strokeWidth="5" fill="none" />
    </g>
  )
}
function Anilha({ s }: { s: Lado }) {
  const perto = s === 1
  return (
    <g
      {...line}
      transform={`translate(${s * 172} 0) scale(${perto ? 1 : -0.91} ${perto ? 1 : 0.935})`}
    >
      <rect x="-56" y="-19" rx="4" width="16" height="38" fill={gold} />
      {[-19, 2].map((x, i) => (
        <g key={i} transform={`translate(${x} 0)`}>
          <path d="M0-75H20V75H0A56 75 0 0 1 0-75" fill="#342b50" />
          <path d="M-46-35Q-36-60-17-64" stroke="#836e99" strokeWidth="6" fill="none" />
          <ellipse cx="15" rx="56" ry="75" fill="#26203b" />
        </g>
      ))}
      <ellipse cx="17" rx="43" ry="60" fill="#373153" stroke="#65597d" strokeWidth="5" />
      <ellipse cx="17" rx="28" ry="37" fill="#21172f" />
      <path d="M-15-29Q0-64 22-55M50 28Q38 57 17 55" fill="none" stroke="#ff6a4e" strokeWidth="7" />
      <path d="M18-16H45V16H18Q0 12 18-16" fill="#8e8ca7" />
      <ellipse cx="45" rx="12" ry="16" fill="#ccc7d5" />
      <ellipse cx="46" rx="5" ry="8" fill="#544769" stroke="none" />
    </g>
  )
}
function Rosto({ q, t }: { q: number; t: number }) {
  const r = 1 - ramp(t, 2.27, 2.6)
  return (
    <g
      {...line}
      transform={`translate(${-29 - 18 * q} ${-56 + 7 * q}) rotate(${-4 - 8 * q + 2 * wave(t * 0.5)}) scale(.74)`}
    >
      <path d="M-77-74Q-94-36-82-10L-64 37L-28 52L28 36L62-17L60-86Z" fill="url(#skin)" />
      <path d="M29-67L54-41L48-9L28 17L46-61" fill="#9a3739" stroke="none" />
      <path
        d="M-80-78Q-108-116-64-119Q15-155 64-122Q110-111 82-83Q110-58 57-21L20-72Z"
        fill={ink}
      />
      <path d="M-94-77C-104-170 67-179 78-89L127-74L86-55Q-6-85-94-63Z" fill={red} />
      <path d="M-92-86Q-31-108 66-86L68-58Q-36-75-94-59Z" fill="#c93929" />
      <path d="M-73-62Q-59-98-34-67Z" fill={ink} />
      <path d="M-63-110Q-26-151 32-119" stroke="#ffaf6b" fill="none" />
      <path d="M40-34Q77-71 81-34Q80-11 52-9" fill="#e38149" />
      <circle cx="65" cy="-12" r="6" fill={gold} />
      <path d="M-81-43L-61-36M-30-38L7-49" strokeWidth="9" />
      {q > 0.957 ? (
        <path d="M-76-21L-62-22M-30-21L-7-25" fill="none" strokeWidth="7" />
      ) : (
        <>
          <path
            d="M-77-34L-57-28Q-60-9-73-15Q-80-18-77-34ZM-33-29L5-35Q3-8-22-14Q-30-16-33-29"
            fill="white"
            strokeWidth="4"
          />
          <ellipse cx="-71" cy="-24" rx="4.8" ry="8" fill={ink} stroke="none" />
          <ellipse cx="-22" cy="-23" rx="6" ry="9" fill={ink} stroke="none" />
        </>
      )}
      <path d="M-47-27L-63-4L-45-2" fill="#cf6237" />
      <path
        d="M-79-5Q-78 16-68 9Q-50 0-17 13Q11 21 42-23Q43 46-26 55Q-80 58-79-5Z"
        fill="#2c2034"
      />
      <path
        d={`M-60 23Q-39 ${13 - r * 8} -15 20Q-31 ${54 - r * 28} -60 27Z`}
        fill="white"
        strokeWidth="3"
      />
      {q > 0.38 && (
        <g transform={`translate(26 ${-29 + 31 * ramp(t, 0.88, 1.99)})`}>
          <path d="M0-11Q-19 12 0 11Q13 10 0-11Z" fill="#8de9ff" stroke="none" />
        </g>
      )}
    </g>
  )
}
function Mao({ s }: { s: Lado }) {
  return (
    <g {...line} transform={`translate(${s * 82} ${s * 16}) scale(${s} 1)`}>
      <path
        d="M-20 1L-18-12Q-15-25-6-19Q6-28 12-18Q25-22 25-9L22 9L16 20H-14Q-30 10-20 1Z"
        fill={s > 0 ? '#f6995a' : '#c26741'}
      />
      <path d="M-6-17L-7-2M9-16L8-3M-17 7Q-15-7-4 3L5 9" fill="none" strokeWidth="3" />
    </g>
  )
}
export function Agachamento({ t }: { t: number }) {
  const p = pose(t),
    { q, barra: b, centro: h } = p
  const torso = segmento(h, b)
  const tronco = `rotate(${atan2(b.x - h.x, h.y - b.y) / rad}) scale(1 ${torso.comprimento / 164})`

  const braco = entre({ x: 59, y: 78 }, { x: 101, y: 57 }, q)
  const inclina = atan2(0.122 * sin(camera), cos(camera)) / rad
  return (
    <g>
      <ellipse cx="236" cy="811" rx="177" ry="27" opacity=".65" fill="#19132c" />
      <Perna pose={p} s={-1} />
      <Joelheira pose={p} s={-1} />
      <g transform={`translate(${h.x} ${h.y})`} {...line}>
        <path d="M-65-23Q-43-68 57-36L69 4Q58 44 5 36L-50 14Z" fill="#22203d" />
      </g>
      <Perna pose={p} s={1} />
      <g transform={`translate(${b.x} ${b.y})`} {...line}>
        <path d="M-43-1Q-114 9-92 63Q-62 92-32 25" fill="#a94b32" />
        <path d="M-61 54Q-72 86-95 61Q-114 26-101-14H-72Z" fill="#d97342" />
        <g transform={`rotate(${inclina})`}>
          <Anilha s={-1} />
          <rect x="-153" y="-7" width="314" height="14" rx="5" fill="#b6aec2" />
          <path d="M-142-3H136" stroke="#ffebc5" strokeWidth="3" />
        </g>
        <Mao s={-1} />
        <g transform={tronco}>
          <path
            d="M-53 154Q-55 118-77 71Q-98 4-41 -5L-35-53H23V-16Q78-15 68 59L53 152Q25 155-53 154"
            fill="url(#skin)"
          />
          <path
            d="M-67 0L-46-8Q-19 47 18-10L49-10Q2 54 65 87L56 148Q17 168-55 148L-78 68Q-91 29-67 0"
            fill="#166d70"
          />
          <path
            d="M-48 1Q-17 57 23 0M38-6Q-1 55 58 88"
            fill="none"
            stroke="#68dbb4"
            strokeWidth="6"
          />
          <path d="M-67 98L27 54L43 84L-57 132Z" fill="#153d55" stroke="none" />
          <path d="M-47 72H-25V53H-34V62H-47Z" fill={red} stroke="none" />
          <path d="M-61 122Q-19 136 62 114L64 145Q-5 169-58 150Z" fill="#433145" />
          <rect x="-49" y="127" width="35" height="26" rx="6" fill="#ffb854" />
        </g>
        <path
          d={`M27-2Q62-23 81 18L${braco.x + 15} ${braco.y - 2}Q${braco.x + 3} ${braco.y + 26} ${braco.x - 23} ${braco.y + 8}Q2 55 27-2Z`}
          fill="url(#skin)"
        />
        <path
          d={`M${braco.x - 23} ${braco.y}Q${braco.x + 4} ${braco.y + 38} ${braco.x + 23} ${braco.y}L104 25L70 21Z`}
          fill="#e47d44"
        />
        <path d="M64 37L104 46L109 27L68 18Z" fill="#382435" />
        <path d="M0 0L153 31" strokeWidth="19" stroke={ink} />
        <path d="M0 0L153 31" strokeWidth="10" stroke="#d4cede" />
        <g transform={tronco}>
          <path d="M-35-37H23V-4Q16 34-36-3Z" fill="#e7874d" stroke="none" />
          <path d="M23-35V-3" stroke="#140f22" strokeWidth="5" />
        </g>
        <Rosto t={t} q={q} />
        <Mao s={1} />
        <g transform={`rotate(${inclina})`}>
          <Anilha s={1} />
        </g>
      </g>
      <Joelheira pose={p} s={1} />
    </g>
  )
}

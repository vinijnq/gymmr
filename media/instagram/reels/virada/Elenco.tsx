import { milk, red, ink, wave, ramp, ease, star } from '../desenho'
import { Foot } from '../Art'
import { Leo } from '../milagre/Dupla'
import { line, seq, rnd, cores, ice, night, arco } from './Palco'
import bocas from './bocas.json'

export const fala = (t: number, p = 0) => (bocas[p][Math.round(30 * t)] || 0) / 100
function Punho({ x, y, angle, s = 1 }: { x: number; y: number; angle: number; s?: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${angle}) scale(${s} 1)`} fill="#fff8e5" {...line}>
      <rect x="-13" y="7" width="27" height="12" rx="5" />
      <path d="M-13 11Q-22 8-20-7Q-22-19-10-16Q-2-26 6-17Q17-22 19-8L18 3Q28-12 31-3Q34 9 12 15Z" />
      <path d="M-10-15V-5M5-16L7-6M17 2Q7-2 3 3" strokeWidth="3" fill="none" />
    </g>
  )
}
export function Gota({ x, y, s = 1 }: { x: number; y: number; s?: number }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${s})`}>
      <path
        d="M0-12Q-14 5-5 10Q9 15 8 4Q6-3 0-12"
        fill="#62dfff"
        stroke="#183064"
        strokeWidth="1.4"
      />
      <ellipse cx="-2" cy="3" rx="2" ry="4" fill="white" />
    </g>
  )
}
export function Heroi({
  t,
  pose = 'festa',
  phase = 0,
}: {
  t: number
  pose?: 'festa' | 'abraco' | 'pulo' | 'corre' | 'para' | 'capa' | 'costas' | 'fim'
  phase?: number
}) {
  const run = pose === 'corre',
    sto = pose === 'para',
    hug = pose === 'abraco',
    back = pose === 'costas',
    cam = pose === 'fim',
    fly = pose === 'pulo',
    up = pose === 'festa' || pose === 'capa'
  const susto = sto ? ease(ramp(t, 24.96, 25.22)) : cam ? 1 : 0
  const blink = [
    1.64, 3.56, 4.92, 6.02, 8.24, 12.83, 20.2, 21.82, 23.8, 25.63, 26.17, 31.51, 34.16, 36.4,
  ].some((k) => Math.abs(t - k) < 0.054)
  const v = back || cam || pose === 'capa' ? 0 : Math.max(fala(t), !hug && t < 12 ? fala(t, 2) : 0)
  const cry = hug || run || fly || cam
  const waveRun = wave(phase)
  const bob = up
    ? wave(t * 1.7) * 8
    : run
      ? -Math.abs(waveRun) * 15
      : hug
        ? wave(t * 0.78) * 3
        : sto
          ? 6 * Math.sin((t - 24.8) * 12) * Math.exp(-3 * (t - 24.8))
          : wave(t * 0.67) * 2
  const turn = run
    ? 8 + 5 * waveRun
    : sto
      ? -8 + 9 * susto
      : fly
        ? -12 + 9 * wave(0.81 * t)
        : cam
          ? 5 + 2 * wave(0.66 * t)
          : hug
            ? 8 + v * 5
            : -5 + 4 * wave(t * 0.51)
  const jerk = sto ? arco(t, 24.97, 25.14, 0.19) : 0
  const y = bob - 5 * v - 12 * jerk
  const olhar = run
    ? 8
    : sto
      ? 6 - 12 * ease(ramp(t, 26.55, 26.89))
      : cam
        ? 4 - 9 * ease(ramp(t, 31.14, 31.51))
        : hug
          ? 4
          : 0
  const hx = up || fly ? 109 : run ? 118 : cam ? 92 : 95
  const ay =
    back || cam
      ? 63
      : fly
        ? -90
        : up
          ? -77
          : sto
            ? -59 + 129 * susto
            : run
              ? -38 + 15 * waveRun
              : 63
  return (
    <g>
      {[-1, 1].map((j) => {
        const a = run ? j * waveRun : 0
        const heel = run ? Math.max(0, -a) * 46 : fly ? (j === -1 ? 62 : 31) : 0
        const x = j * (fly ? 79 : 40) + a * 51 - (run ? 13 : 0)
        const fy = 122 - heel - (run ? 12 * Math.abs(a) : 0)
        return (
          <g key={j} opacity={run && j === -1 ? 0.86 : 1}>
            <path
              d={`M${23 * j} ${44 + y}Q${34 * j + (run ? 36 : 0)} ${85 + y - heel * 0.85} ${x} ${fy}`}
              stroke={night}
              strokeWidth="18"
              fill="none"
            />
            <g transform={`translate(${x} ${fy}) scale(${run ? 1 : j} 1)`}>
              <Foot x={0} y={0} angle={run ? -13 - 41 * Math.min(0, a) : fly ? -22 : -4} />
            </g>
          </g>
        )
      })}
      <g transform={`translate(0 ${y})`}>
        {[-1, 1].map((j) => {
          if (hug && j > 0) return null
          const x = hug ? -91 : hx * j + (up ? 5 * wave(t * 2) : 0),
            ye = hug ? 59 : ay + j * 5 * wave(t * 0.87)
          return (
            <g key={j}>
              <path
                d={`M${j * 51} 23Q${x + 4 * j} ${41 + 10 * waveRun} ${x} ${ye}`}
                fill="none"
                stroke="#100b21"
                strokeWidth="16"
              />
              <Punho
                x={x}
                y={ye}
                angle={j * (sto ? 57 + 104 * susto : ye > 28 ? 161 : ye > -63 ? 57 : 26)}
                s={-j}
              />
            </g>
          )
        })}
        <g transform={`rotate(${turn} 0 34) scale(${back ? -1 : 1} ${1 + jerk * 0.055})`}>
          <path
            d="M-69 72V4H-33V-36H11V-81H69V72Z"
            stroke="#0f0921"
            strokeWidth="4"
            fill="url(#body)"
          />
          <path d="M-66 68V7H-30V-33H14V-78H67" fill="none" stroke="#ffbf81" strokeWidth="2.6" />
          <path d="M-62 40Q8 71 66 36V70H-65Z" fill="url(#pontos)" />
          <path d="M68 70V-79" stroke="#56dfda" strokeWidth="2" opacity=".63" />
          <g
            transform={`translate(0 ${-3 - 5 * wave(t * 0.88) - 5 * jerk}) rotate(${3 * wave(t * 0.9) - 8 * jerk} -29 -67)`}
          >
            <path d="M-58-91H0V-48H-58Z" stroke="#170d1d" strokeWidth="4" fill={red} />
            <path d="M-56-89H-2V-80L-56-55Z" fill="#ff8a31" />
            <path d="M-55-87H-8" stroke="#ffd185" strokeWidth="2" />
          </g>
          {!back && (
            <g transform={`translate(${16 + olhar} -1)`}>
              {[-1, 1].map((j) => (
                <g key={j} transform={`translate(${j * 14.8} 1)`}>
                  <path
                    d={`M${-j * 10} ${-27 - 7 * susto - (cry ? 5 : 0)}L${j * 9} ${-27 - 4 * susto + 6 * (cry ? 1 : wave(t * 0.56))}`}
                    fill="none"
                    stroke={milk}
                    strokeLinecap="round"
                    strokeWidth="4"
                  />
                  {blink ||
                  fly ||
                  (run && t > 21.1 && t < 22.2) ||
                  (hug && t > 4.73 && t < 5.71) ? (
                    <path
                      d="M-9 0Q0-10 9 0"
                      stroke={milk}
                      fill="none"
                      strokeWidth="4.8"
                      strokeLinecap="round"
                    />
                  ) : (
                    <>
                      <ellipse rx={10 + 2 * susto} ry={17 + 6 * susto + 1.8 * v} fill="white" />
                      {susto > 0.1 ? (
                        <ellipse cx={olhar * 0.72} rx="3.4" ry="5.7" fill="#1d142c" />
                      ) : (
                        <g>
                          <ellipse cy="-1" rx="7.7" ry="13" fill={night} />
                          <circle cx="3" cy="-7" r="4.1" fill="white" />
                          <circle cx="-4" cy="3" r="2" fill="white" />
                        </g>
                      )}
                    </>
                  )}
                  {cry && (
                    <path
                      d="M-10 8Q-5 5 0 8Q7 3 10 8Q9 19-1 19Q-9 19-10 8"
                      fill="#6fe9ff"
                      stroke="#b2fcff"
                      strokeWidth="1.5"
                    />
                  )}
                </g>
              ))}
              {v > 0.105 || fly || up || (run && t < 22.35) ? (
                <g>
                  <path
                    d={`M-21 27Q-5 ${34 - v * 15} 21 25C21 ${43 + 19 * v} -15 ${56 + 14 * v} -21 27`}
                    fill="#751c36"
                    stroke={milk}
                    strokeWidth="2.9"
                  />
                  <path
                    d={`M-12 ${40 + v * 11}Q2 ${33 + v * 10} 11 ${40 + v * 8}Q-2 ${51 + v * 16} -12 ${40 + v * 11}`}
                    fill="#ff856c"
                  />
                  <path
                    d={`M-19 27Q-3 ${33 - v * 15} 20 25L17 30Q-2 ${39 - v * 12} -17 32`}
                    fill={milk}
                  />
                </g>
              ) : (
                <path
                  d={`M-17 34Q0 ${sto || cam ? 34 - 9 * susto : 52} 17 33`}
                  fill="none"
                  stroke={milk}
                  strokeWidth="4"
                  strokeLinecap="round"
                />
              )}
              {cry &&
                [-1, 1].map((j) => {
                  const h = cam
                    ? Math.min(1.45, (t - 31) * 0.77)
                    : (t * 1.02 + (j === 1 ? 0.43 : 0)) % 1
                  return (
                    <g
                      key={j}
                      opacity={Math.max(0, 1 - ramp(h, 0.88, 1.21))}
                      transform={`translate(${j * 20 - (run ? h * 69 : 0)} ${15 + 53 * h * h}) rotate(${run ? 52 : 0})`}
                    >
                      <Gota x={0} y={0} s={0.56 + h * 0.43} />
                    </g>
                  )
                })}
            </g>
          )}
        </g>
        {hug && (
          <g>
            <path d="M47 44Q78 75 131 47" stroke={night} fill="none" strokeWidth="15" />
            <Punho x={133} y={47} angle={63} s={-1} />
          </g>
        )}
      </g>
    </g>
  )
}

export function Abraco({ t, cover = false }: { t: number; cover?: boolean }) {
  const q = cover ? 1 : arco(t, 3, 8.2, 0.71)
  const bounce = wave(t * 0.73)
  return (
    <g>
      <g
        transform={`translate(${379 - 30 * q} ${403 + bounce * 4}) rotate(${-4 - 5 * q}) scale(1.15)`}
      >
        <path d="M-112 232H101L104 494H40L-14 301L-40 484H-99Z" fill="#1e1435" {...line} />
        <path
          d="M-102 90Q-129 138-162 123L-273 50"
          fill="none"
          stroke={night}
          strokeWidth="64"
          strokeLinecap="round"
        />
        <path
          d="M-102 90Q-129 138-162 123L-273 50"
          fill="none"
          stroke="#ca733e"
          strokeWidth="54"
          strokeLinecap="round"
        />
        <Leo t={t} smile />
        <Gota x={-41} y={-15 + 30 * ((t * 0.73) % 1)} s={0.95} />
        <path
          d="M87 72Q169 78 122 208Q61 277-8 205L-12 171L62 165L79 139"
          fill="url(#skin)"
          {...line}
        />
        <path d="M83 141Q116 139 129 168" stroke={ink} strokeWidth="5" fill="none" />
      </g>
      <g transform={`translate(${129 + 45 * q} ${524 + bounce * 3}) rotate(-6) scale(1.47)`}>
        <Heroi t={t} pose="abraco" />
      </g>
      <g transform={`translate(${118 - 26 * q} ${446 + 7 * bounce}) rotate(-28)`} {...line}>
        <path
          d="M-17 33Q-36 15-17-11Q-10-24 6-20L43-18Q57-13 47 0Q62 14 47 22Q46 36 30 34Q12 50-17 33Z"
          fill="#f8a364"
        />
        <path d="M46 0H18M46 19H22M28 33L11 31" fill="none" strokeWidth="3" />
      </g>
    </g>
  )
}

function Pessoa({ i }: { i: number }) {
  const pele = ['#fdab63', '#9c543f', '#cd7449', '#ffb88e', '#713637', '#ff985e'][i % 6]
  const cabelo = ['#311b36', '#28132b', '#7b3043', '#281322', '#241831', '#3f273c'][i % 6]
  const cor = ['#7541a6', '#1995a3', '#d44939', '#d16193', '#1b7077', '#d18827'][i % 6]
  return (
    <g stroke={night} strokeWidth="3.5" strokeLinejoin="round">
      <path d="M-21 80L-27 167H-9L0 111L9 167H24L20 74" fill="#221934" />
      <path d="M-10 160H-27L-43 172H-11ZM10 160H27L43 172H11Z" fill={milk} />
      {i % 3 === 1 && <path d="M15-40Q43-69 50-34L43 30L10 19Z" fill={cabelo} />}
      <path
        d="M-13-8L-17 19Q-39 19-44 40L-47 87H-32L-21 43H24L33 88H46L43 36Q42 19 14 16V-3Z"
        fill={pele}
      />
      <path d="M-18 17Q0 40 17 16L33 20L26 86Q0 94-27 86L-33 24Z" fill={cor} />
      <path d="M-12 39L12 38L17 51L-7 52Z" fill={milk} stroke="none" opacity=".55" />
      <path
        d="M-30-22Q-40-11-30-6Q-27 14-2 19Q23 15 27-5Q42-26 29-20L27-40Q-29-61-30-22"
        fill={pele}
      />
      {i % 2 ? (
        <path
          d="M-32-19Q-47-26-36-41Q-29-58-13-51Q-3-66 9-52Q32-60 34-43Q49-37 33-18L23-10L17-26Q2-31-7-33Q-10-21-32-19"
          fill={cabelo}
        />
      ) : (
        <path d="M-33-21Q-42-50-12-49Q17-61 31-39L31-13L22-31Q3-24-33-21" fill={cabelo} />
      )}
      {i % 3 === 2 && <path d="M-32-34Q-3-44 32-36L31-24L-32-20Z" fill={ice} />}
      <path d="M-21-10q6-7 12-1M5-11q7-6 11 0" fill="none" strokeLinecap="round" />
      <path d="M-13 0Q-1 4 7 0Q3 17-8 10Z" fill="white" strokeWidth="2" />
    </g>
  )
}
export function Multidao({ t, show = false }: { t: number; show?: boolean }) {
  return (
    <g>
      <defs>
        {seq(6).map((i) => (
          <g id={`cliente${i}`} key={i}>
            <Pessoa i={i} />
          </g>
        ))}
      </defs>
      {seq(show ? 9 : 4).map((row) => {
        const z = show ? 0.29 + 0.103 * row + 0.01 * row ** 2 : 0.8 + row * 0.41
        const cols = Math.ceil(575 / (74 * z)) + 2
        return (
          <g key={row}>
            {seq(cols).map((k) => {
              const i = k + row * 43
              const sumiu = show
                ? ease(
                    ramp(
                      t,
                      17.17 + 0.133 * (8 - row) + rnd(i) * 0.26,
                      17.55 + 0.133 * (8 - row) + rnd(i) * 0.26,
                    ),
                  )
                : 0
              if (sumiu === 1) return null
              const pulso = Math.max(0, wave(t * 1.09 + 0.11 * i))
              const x = 270 + (k - cols * 0.5 + (row % 2) * 0.37) * z * 77
              const y = show ? 404 + z * 224 - z * pulso * 22 : 485 + row * 97 - 29 * z * pulso
              return (
                <g key={i} transform={`translate(${x} ${y}) scale(${z})`}>
                  <g
                    transform={`translate(0 ${135 * sumiu}) scale(${1 - sumiu} ${1 - sumiu ** 2}) rotate(${6 * wave(0.61 * t + i * 0.37)})`}
                  >
                    <use href={`#cliente${(i * 5 + row * 3) % 6}`} />
                  </g>
                  {sumiu > 0 && (
                    <path
                      d={star}
                      fill={cores(i)}
                      transform={`scale(${Math.sin(sumiu * Math.PI) * 1.85})`}
                    />
                  )}
                </g>
              )
            })}
          </g>
        )
      })}
    </g>
  )
}
export function Torcida({ t, baixo = 0 }: { t: number; baixo?: number }) {
  return (
    <g transform={`translate(0 ${baixo})`}>
      {seq(3).map((j) => (
        <g key={j} fill={['#3b1b48', '#231336', '#100f28'][j]}>
          {seq(13).map((i) => {
            const z = 0.7 + j * 0.37,
              h = wave(t * 1.47 + i * 0.35 + j * 0.13)
            return (
              <g
                key={i}
                transform={`translate(${-56 + 53 * i} ${681 + j * 103 + 23 * h}) scale(${z})`}
              >
                <circle r={30 + 6 * rnd(i)} cy="-20" />
                <path d="M-51 172Q-65 20-13 9V-8H13V8Q65 16 55 172Z" />
                {[-1, 1].map((k) => (
                  <g
                    key={k}
                    transform={`translate(${34 * k} 32) rotate(${k * (20 + 20 * h) + 14 * wave(t * 1.11 + 0.83 * i)})`}
                  >
                    <path d="M-13 6L-11-113Q-21-148-10-144Q5-154 13-142L15-127L22-133Q32-126 9-108L13 5Z" />
                    {i % 3 === 0 && (
                      <path d="M-10-111H10" stroke={cores(i + j + 3)} strokeWidth="6" />
                    )}
                  </g>
                ))}
              </g>
            )
          })}
        </g>
      ))}
    </g>
  )
}

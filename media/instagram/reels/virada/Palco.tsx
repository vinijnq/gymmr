import { star, pen, milk, ramp, ease, wave, clamp } from '../desenho'
import { Logo } from '../Art'
import { Paint, seq } from '../milagre/Sala'
export { seq }
export const line = { ...pen, stroke: '#120e23' }
export const rnd = (i: number) => {
  const k = Math.sin(i * 274.21 + 1721) * 8291.7
  return k - Math.floor(k)
}
export const pop = (x: number) => 1 - (1 - clamp(x)) ** 3 * Math.cos(6.6 * clamp(x))
export const arco = (t: number, a: number, b: number, d = 0.3) =>
  ease(ramp(t, a, a + d)) * (1 - ease(ramp(t, b, b + d)))
export const pink = '#ff6968',
  ice = '#62efe0',
  sun = '#ffbf38',
  night = '#100d24'
const palette = [sun, ice, pink, '#ffc971', milk, '#ea83f9']
export const cores = (i: number) => palette[(i + 6) % 6]
export function Defs() {
  const fills = {
    sky: ['#0b0a31', '#351155', '#a02757', '#ff754c'],
    hairlight: ['#ffffbb', '#ffe481', '#ff8e2e'],
    stage: ['#191a4c', '#363467', '#6f3573', '#ff826c'],
    amber: ['#fffbb4', '#ffdc67', '#ffab21', '#ff641e'],
    floor: ['#242343', '#443359', '#2a2445', '#191833'],
    garden: ['#215f63', '#103039', '#0c161d'],
    sleeve: ['#fffde9', '#fcbc82', '#d07457'],
  }
  return (
    <>
      <Paint />
      <defs>
        {Object.entries(fills).map(([id, cc]) => (
          <linearGradient key={id} id={id} x2="0" y2="1">
            {cc.map((c, i) => (
              <stop key={i} offset={i / (cc.length - 1)} stopColor={c} />
            ))}
          </linearGradient>
        ))}
        <pattern id="office" width="18" height="23" patternUnits="userSpaceOnUse">
          <rect width="6" height="8" fill="#fed789" opacity=".67" />
          <rect x="9" y="12" width="6" height="7" fill="#eb62ac" opacity=".4" />
        </pattern>
        <pattern id="mesh" width="8" height="8" patternUnits="userSpaceOnUse">
          <circle cx="4" cy="4" r="1.7" fill="#5d2a66" opacity=".33" />
        </pattern>
        <radialGradient id="peach">
          <stop stopColor="#fffda6" stopOpacity=".9" />
          <stop offset=".35" stopColor="#ff923e" stopOpacity=".5" />
          <stop offset="1" stopColor="#f33e70" stopOpacity="0" />
        </radialGradient>
        <radialGradient id="borda" r=".72">
          <stop offset=".48" stopColor="#12061d" stopOpacity="0" />
          <stop offset="1" stopColor="#0b001e" stopOpacity=".56" />
        </radialGradient>
      </defs>
    </>
  )
}
function Fogo({
  x,
  y,
  age,
  r,
  hue,
  turn,
}: {
  x: number
  y: number
  age: number
  r: number
  hue: string
  turn: number
}) {
  if (age < -0.32 || age > 1.6) return null
  if (age < 0) return <path d={`M${x} ${y - 820 * age}l-8 66`} stroke={hue} strokeWidth="3" />
  const s = ease(age / 1.5),
    opacity = 1 - ramp(age, 0.55, 1.6)
  return (
    <g transform={`translate(${x} ${y + 42 * age * age})`} opacity={opacity}>
      <circle fill="url(#peach)" r={r * 1.38} opacity={0.85 - 0.42 * s} />
      <circle fill="url(#brilho)" opacity={1 - ramp(age, 0, 0.68)} r={r} />
      {seq(28).map((i) => {
        const a = i * 2.399 + turn,
          l = r * (0.41 + 0.59 * rnd(i)),
          dx = Math.cos(a) * l,
          dy = Math.sin(a) * l
        const d = Math.max(0, s - 0.47 + 0.38 * clamp(age))
        return (
          <g key={i}>
            <path
              d={`M${dx * d} ${dy * d}Q${(dx * (s + d)) / 2} ${(dy * (s + d)) / 2 - 14 * s} ${dx * s} ${dy * s}`}
              stroke={i % 4 ? hue : milk}
              strokeWidth={i % 3 ? 2.7 : 1.6}
              strokeLinecap="round"
              strokeDasharray={age > 0.7 ? '6 6' : 'none'}
              fill="none"
            />
            <circle cx={dx * s} cy={dy * s} r={1.6 + 1.4 * wave(3 * age + 0.24 * i)} fill={milk} />
          </g>
        )
      })}
    </g>
  )
}
export function Noite({ t, quiet = false }: { t: number; quiet?: boolean }) {
  return (
    <>
      <rect x="-640" y="-340" width="1800" height="1160" fill="url(#sky)" />
      {seq(62).map((i) => (
        <circle
          key={i}
          cx={rnd(i) * 730 - 90}
          cy={rnd(i + 262) * 540 - 55}
          r={1 + 1.2 * rnd(5 * i)}
          opacity={0.49 + 0.37 * wave(t * 0.53 + i * 0.28)}
          fill={milk}
        />
      ))}
      {!quiet && (
        <g>
          <Fogo x={54} y={194} age={((t + 0.51) % 2.87) - 0.33} r={166} hue="#ffbb48" turn={2} />
          <Fogo x={467} y={114} age={((t + 1.85) % 2.2) - 0.33} r={163} hue="#ff648e" turn={4} />
          <Fogo x={370} y={315} age={((t + 0.23) % 3.4) - 0.33} r={178} hue={ice} turn={6} />
          <Fogo x={165} y={81} age={((t + 1.23) % 3.24) - 0.33} r={139} hue={milk} turn={3} />
        </g>
      )}
      <path
        d="M-200 548Q-12 355 97 451Q147 489 209 359Q248 271 286 376Q327 484 411 417Q496 338 720 513V696H-200"
        fill="#3e2454"
      />
      <rect x="-360" width="1280" y="581" height="260" fill="#151439" />
      {seq(29).map((i) => {
        const h = 73 + rnd(150 + i) * 179
        return (
          <g key={i} transform={`translate(${i * 35 - 202} ${644 - h})`}>
            <path d="M16 2V-20" stroke={night} strokeWidth="2" />
            <rect width="37" height={h} fill={i % 2 ? '#241437' : '#1b1838'} />
            <rect
              x="5"
              width="28"
              y="7"
              height={h - 10}
              fill="url(#office)"
              opacity={0.3 + 0.65 * rnd(i)}
            />
          </g>
        )
      })}
    </>
  )
}
export function Fitinhas({
  t,
  seed = 0,
  quant = 58,
  start = 0,
}: {
  t: number
  seed?: number
  quant?: number
  start?: number
}) {
  const u = t - start
  if (u < 0) return null
  return (
    <g>
      {seq(quant).map((k) => {
        const i = k + seed,
          a = rnd(i + 52),
          speed = 111 + 179 * rnd(i + 374)
        const y = ((u * speed + 1330 * rnd(i + 731)) % 1330) - 260
        const x = a * 670 - 60 + 46 * wave(u * 0.345 + 0.45 * k)
        const size = 0.43 + rnd(i + 159) * 1.24
        return (
          <g
            key={i}
            transform={`translate(${x} ${y}) rotate(${u * (k % 2 ? -1 : 1) * (87 + 257 * a) + k * 59}) scale(${size})`}
            opacity={0.68 + 0.32 * a}
          >
            {k % 9 === 0 ? (
              <path
                d="M0 0C14-22 21 0 13 8S4 32 20 29"
                fill="none"
                stroke={cores(k)}
                strokeWidth="5"
              />
            ) : (
              <rect width={4 + 4 * wave(t * 0.9 + k * 0.73)} height={13} rx="1" fill={cores(k)} />
            )}
          </g>
        )
      })}
    </g>
  )
}
export function Explosao({ t }: { t: number }) {
  return (
    <>
      {seq(74).map((i) => {
        const a = rnd(i) * Math.PI * 2,
          l = 195 + 555 * rnd(i + 782)
        const x = 270 + Math.cos(a) * l * t,
          y = 437 + Math.sin(a) * l * t + 266 * t * t - 198 * t
        return (
          <path
            key={i}
            d={i % 6 ? 'M-4-7H4V8H-4Z' : star}
            transform={`translate(${x} ${y}) rotate(${t * 500 + i * 23}) scale(${0.39 + rnd(i + 24)})`}
            fill={cores(i)}
          />
        )
      })}
    </>
  )
}
export function Luzes({ t }: { t: number }) {
  return (
    <>
      {[0, 1].map((j) => (
        <g
          key={j}
          transform={`translate(${j ? 570 : -30} ${j ? -13 : 34}) rotate(${j ? 17 : -15})`}
        >
          <path d="M-360 2Q0 111 399 0" fill="none" stroke="#170e22" strokeWidth="4" />
          {seq(15).map((i) => {
            const x = i * 50 - 338,
              y = 60 - (x * x) / 2582
            return (
              <g
                key={i}
                transform={`translate(${x} ${y}) rotate(${10 * wave(t * 0.35 + i * 0.08)})`}
              >
                <rect x="-5" width="11" height="13" fill={night} />
                <circle cy="17" r="31" fill="url(#peach)" />
                <ellipse cy="19" rx="6" ry="9" fill="#fffbc2" />
              </g>
            )
          })}
        </g>
      ))}
    </>
  )
}
export function Dourado({
  s,
  x = 270,
  y,
  size,
  ang = 0,
  cor = 'url(#hairlight)',
}: {
  s: string
  x?: number
  y: number
  size: number
  ang?: number
  cor?: string
}) {
  return (
    <g
      transform={`translate(${x} ${y}) rotate(${ang})`}
      textAnchor="middle"
      fontSize={size}
      paintOrder="stroke"
      strokeLinejoin="round"
      letterSpacing={-0.036 * size}
    >
      <text y={size * 0.08} stroke="#160927" strokeWidth={0.145 * size} fill="#6f252c">
        {s}
      </text>
      <text stroke="#160927" strokeWidth={size * 0.125} fill={cor}>
        {s}
      </text>
    </g>
  )
}
function Aparelho({ s = 1 }: { s?: number }) {
  return (
    <g transform={`scale(${s} 1)`} {...line}>
      <path d="M-105 12H103L124-20H-73Z" fill="#43547a" />
      <rect x="-89" y="-275" width="18" height="279" rx="5" fill="#7983aa" />
      <rect x="62" y="-281" width="19" height="271" fill="#9aa4be" />
      <rect x="-77" y="-281" width="145" height="18" rx="7" fill="#485472" />
      <path d="M-51-265L-86-168M35-265L80-162" fill="none" stroke="#9ba6bf" strokeWidth="4" />
      <rect x="-60" y="-226" width="58" height="201" rx="10" fill="#172641" />
      {seq(7).map((i) => (
        <path key={i} d={`M-55 ${-37 - i * 13}h49`} stroke="#535774" strokeWidth="8" />
      ))}
      <path d="M-1-33V-109H22V-33" fill="#95a7c4" />
      <path d="M-31-81H58L71-58H-35Z" fill="#f4703d" />
      <rect x="-27" y="-181" width="51" height="92" rx="12" fill="#c44532" />
      <path d="M-91-165L-65-151M83-165L53-152" strokeWidth="12" />
    </g>
  )
}
function Corre() {
  return (
    <g {...line}>
      <path d="M-120 0L22-27H127L-5 10H-120Z" fill="#252345" />
      <path d="M-112-3L12-28H80L-12-4Z" fill="#646282" />
      <path d="M12-27L-23-152H5L34-25M94-22L62-152H88L118-20Z" fill="#97a5ca" />
      <path d="M-53-194H68L93-145H-22Z" fill="#373353" />
      <path d="M-27-178H54L65-160H-14Z" fill="#148c92" />
      <path d="M-50-125H22M40-125H108" strokeWidth="12" strokeLinecap="round" stroke="#4d5d84" />
    </g>
  )
}
export function Academia({
  t,
  scroll = 0,
  side = false,
}: {
  t: number
  scroll?: number
  side?: boolean
}) {
  return (
    <>
      <rect x="-1300" y="-650" width="3100" height="1910" fill="#151335" />
      <g transform={`translate(${side ? -scroll * 0.11 : 0} -104)`}>
        <Noite t={t} quiet={t > 22} />
      </g>
      <rect x="-1300" y="425" width="3100" height="801" fill="url(#floor)" />
      {seq(19).map((i) => (
        <path
          key={i}
          d={`M270 467L${(i - 9) * 217 + 270 - (scroll % 217)} 1110`}
          fill="none"
          stroke="#170e29"
          strokeWidth="3"
        />
      ))}
      {[545, 574, 626, 715, 868, 1092].map((i) => (
        <path key={i} d={`M-1130 ${i}H1770`} stroke="#170e29" strokeWidth="3" />
      ))}
      <rect y="421" x="-1250" width="3200" height="117" fill="#281a40" />
      <path d="M-1222 430H1820" stroke="#ed6976" strokeWidth="7" />
      <path d="M-1222 519H1820" stroke={ice} strokeWidth="5" />
      <g transform={`translate(${-((scroll * 0.35) % 180)} 0)`}>
        {seq(11).map((i) => (
          <g key={i} transform={`translate(${i * 180 - 621} 0)`}>
            <rect y="90" width="15" height="358" fill="#1b112d" />
            <path d="M0 137h180M0 376h180" stroke="#201737" strokeWidth="10" />
            <path
              d="M19 195L169 141V195L15 247ZM16 272L168 224V237L15 287Z"
              fill={ice}
              opacity=".088"
            />
          </g>
        ))}
      </g>
      <rect x="-1100" width="2800" y="-400" height="536" fill="#17132b" />
      {seq(6).map((i) => (
        <g key={i} transform={`translate(${i * 300 - 546 - ((scroll * 0.28) % 300)} 0)`}>
          <path d="M30 37H269L254 50H17Z" fill="#899fc5" />
          <path d="M0 102H243L227 119H-10Z" fill="#87e6ef" />
          <path d="M0 121H227L356 666H-125Z" fill={ice} opacity=".045" />
          <ellipse cx="118" cy="107" rx="220" ry="75" fill="url(#azul)" opacity=".18" />
        </g>
      ))}
      {!side && (
        <g transform="translate(193 212) scale(.9)">
          <rect
            x="-64"
            y="-49"
            width="299"
            height="94"
            rx="26"
            fill="#171328"
            stroke={ice}
            strokeWidth="4"
          />
          <Logo color={milk} />
        </g>
      )}
      <g transform={`translate(${-((scroll * 0.58) % 408)} 0)`}>
        {seq(6).map((i) => (
          <g key={i} transform={`translate(${i * 408 - 762} 552)`}>
            <g transform="scale(.78)">
              <Aparelho />
            </g>
            {side && (
              <g transform="translate(190 0) scale(.84)">
                <Corre />
              </g>
            )}
          </g>
        ))}
      </g>
      <g transform={`translate(${-scroll % 810} 0)`}>
        {seq(3).map((i) => (
          <g key={i} transform={`translate(${i * 810 - 860} 680)`}>
            <g transform="scale(1.16)">
              <AparehoEsq />
            </g>
            <g transform="translate(622 -34) scale(-1.04 1.04)">
              <Corre />
            </g>
            {side && (
              <g transform="translate(334 0) scale(1.12)">
                <Corre />
              </g>
            )}
          </g>
        ))}
      </g>
      <path d="M-650 876H1290M-650 893H1290" stroke="#e48266" strokeWidth="6" opacity=".71" />
      <circle cx="480" cy="438" r="383" fill="url(#peach)" opacity=".15" />
    </>
  )
}
function AparehoEsq() {
  return <Aparelho s={-1} />
}

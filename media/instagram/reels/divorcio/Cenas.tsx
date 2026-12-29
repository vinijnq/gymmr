import { ink, milk, wave, pen, ramp, ease } from '../desenho'
import { Mascot } from '../Art'
import { Leo, Pot, Star } from './Atores'
import { seq, small, House, line, Skyline } from './Noite'
import { Print } from './Memoria'

export function Message({ t }: { t: number }) {
  const i = t < 3.94 ? 0 : t < 7.9 ? 1 : 2
  const start = [0, 3.94, 7.9][i]
  const u = ramp(t, start, [2.22, 6.52, 9.57][i])
  const a = i === 0 ? 1 : ease(ramp(t, start, start + 0.2))
  const words = [
    ['A gente precisa', 'conversar.'],
    ['Eu... conheci', 'outra pessoa.'],
    ['É que ela treina', 'no meu horário.'],
  ][i]
  return (
    <g transform={`translate(52 ${101 + 39 * (1 - a)}) rotate(-2 209 105)`} opacity={a}>
      <path
        d="M0 33Q0 0 33 0H386Q420 0 420 34V149Q420 181 386 181H89Q63 211 20 211Q46 196 44 181H30Q0 181 0 148Z"
        fill="#08051b"
        transform="translate(1 9)"
        opacity=".58"
      />
      <path
        d="M0 33Q0 0 33 0H386Q420 0 420 34V149Q420 181 386 181H89Q63 211 20 211Q46 196 44 181H30Q0 181 0 148Z"
        fill={milk}
        {...line}
      />
      <circle cx="34" cy="33" r="17" fill="#08615b" />
      <path d="M30 25L42 33L30 41Z" fill="white" />
      <text x="62" y="42" fontFamily={small} fontSize="24" fontWeight="900" fill="#084b51">
        Léo
      </text>
      {seq(42).map((j) => {
        let h = 4 + Math.abs(wave(j * 0.129)) * 18 + 6 * wave(j * 0.39)
        return (
          <rect
            key={j}
            x={127 + 6.4 * j}
            y={33 - h / 2}
            width="4.5"
            height={h}
            rx="2"
            fill={j / 42 <= u ? '#13847c' : '#cabab0'}
          />
        )
      })}
      <circle cx={127 + 264 * u} cy="33" r="6" fill="#ee541f" />
      <text x="26" y="104" fill={ink} fontSize="47">
        {words[0]}
      </text>
      <text x="26" y="153" fontSize="47" fill={i === 0 ? ink : '#b73420'}>
        {words[1]}
      </text>
    </g>
  )
}
function Seated({ t }: { t: number }) {
  const sober = t >= 18.2
  return (
    <>
      <House t={t} />
      <ellipse cx="232" cy="629" rx="163" ry="31" fill="#0f1025" opacity=".59" />
      <g transform={`translate(${sober ? 256 : 222} ${sober ? 431 : 482}) scale(1.76)`}>
        <Star t={t} />
      </g>
      <g transform="translate(444 887) rotate(12) scale(.32)">
        <Print i={0} t={10.8} suffix="desk" />
      </g>
      {!sober && (
        <g transform="translate(97 851) rotate(-5) scale(.8)">
          <Pot />
        </g>
      )}
    </>
  )
}
export function Home({ t }: { t: number }) {
  let z = 1,
    x = 270,
    y = 480
  const reply1 = t >= 2.28 && t < 3.94,
    reply2 = t >= 6.6 && t < 7.9
  if (reply1 || reply2) {
    z = reply1 ? 1.43 : 1.52 + 0.24 * ease((t - 6.6) * 2)
    x = reply1 ? 248 : 266
    y = 463
  } else if (t < 9.7) {
    const reveal = ease(ramp(t, 8.38, 9.64))
    z = 1.24 + 0.05 * ramp(t, 0, 2.3) + 0.07 * ramp(t, 4, 6.6) - 0.32 * reveal
    x = 250 + 22 * reveal
    y = 413 + 63 * reveal
  } else if (t < 18.2) {
    const p = ease(ramp(t, 16.31, 17.18))
    z = 1.49 + 0.98 * p
    x = 255 - 158 * p
    y = 475 + 392 * p
  } else if (t < 23.8) {
    z = 1.15 + 0.26 * ease(ramp(t, 18.2, 19.75))
    y = 504
  } else {
    z = 1.51 + 0.07 * ease(t - 23.8)
    x = 259
    y = 516
  }
  return (
    <>
      <g transform={`translate(270 480) scale(${z}) translate(${-x} ${-y})`}>
        <Seated t={t} />
      </g>
      {t < 9.7 && !reply1 && !reply2 && <Message t={t} />}
    </>
  )
}

function Gym({ t, empty = false }: { t: number; empty?: boolean }) {
  return (
    <>
      <rect x="-180" y="-180" width="930" height="1450" fill="#183753" />
      {seq(8).map((i) => (
        <g key={i} transform={`translate(${-160 + i * 121} 0) skewX(-7)`}>
          <rect y="22" width="100" height="751" fill="#116969" />
          <rect y="53" width="100" height="22" fill="#7ecac0" />
          <path d="M0 128L100 91V195L0 334Z" fill="#348888" />
          <path d="M12 450V965M64 450V965" stroke="#1a2341" strokeWidth="12" />
          {seq(4).map((j) => (
            <rect
              key={j}
              x="4"
              y={463 + j * 105}
              width="75"
              height="94"
              rx="23"
              fill="#312643"
              stroke={ink}
              strokeWidth="4"
            />
          ))}
        </g>
      ))}
      <path d="M-180 130L695 12" fill="none" stroke="#dbffed" strokeWidth="14" />
      <circle cx="88" cy="97" r="235" fill="url(#white)" opacity=".41" />
      {!empty && (
        <g transform={`translate(274 486) scale(${1.81 + 0.13 * ease((t - 20.31) / 1.76)})`}>
          <Leo t={t} />
          <g transform={`translate(-105 ${82 + wave(0.5 * t) * 3}) rotate(-8)`} {...line}>
            <path d="M-67 153V48Q-73 19-55-2L-25 2L47 36Q60 63 33 98L11 154Z" fill="url(#skin)" />
            <rect x="-35" y="-105" width="77" height="132" rx="12" fill="#1b1927" />
            <path d="M-28-14L30-73V-44L-25 9" fill="#302843" stroke="none" />
            <rect x="-27" y="-96" width="31" height="31" rx="6" fill="#4e4360" strokeWidth="2" />
            <circle cx="-17" cy="-85" r="5" />
            <circle cx="-6" cy="-75" r="5" />
            <path d="M-44 27Q-70 9-54-42Q-46-64-33-53Q-27-47-33-23V2" fill="#d27b4b" />
            {[-34, -14, 6].map((y, i) => (
              <rect
                key={y}
                x={13 + i * 3}
                y={y}
                width={47 - i * 5}
                height="22"
                rx="10"
                fill="#e09159"
              />
            ))}
          </g>
        </g>
      )}
    </>
  )
}
export function Custody({ t }: { t: number }) {
  if (t < 22.12) return <Gym t={t} />
  const p = ease(ramp(t, 22.12, 22.4))
  return (
    <>
      <g transform={`translate(${30 * p} ${-222 * p}) scale(${1 - 0.09 * p})`}>
        <Gym t={t} />
      </g>
      <clipPath id="cut">
        <path d={`M0 ${1040 - 540 * p}l540-92V1060H0Z`} />
      </clipPath>
      <g clipPath="url(#cut)">
        <g transform={`translate(0 ${720 - 570 * p})`}>
          <House t={t} />
          <g transform="translate(259 507) scale(1.48) rotate(-4)">
            <Star t={t} />
          </g>
        </g>
      </g>
      <path d={`M0 ${1040 - 540 * p}l540-92`} stroke={milk} strokeWidth="10" />
    </>
  )
}
export function Finale({ t }: { t: number }) {
  const k = t - 25.8
  if (t >= 28.28)
    return (
      <>
        <Gym t={t} empty />
        <path d="M-20 651H560V990H-20Z" fill="#32445e" {...line} />
        <path
          d="M0 772H540M0 924H540M134 651L68 980M406 651L472 980"
          stroke="#192841"
          strokeWidth="5"
        />
        <path d="M0 0H540V50L154 825H0Z" fill="#fffada" opacity=".09" />
        <circle cx="250" cy="466" r="390" fill="url(#amber)" opacity=".39" />
        <ellipse cx="270" cy="776" rx="165" ry="28" fill="#14182b" opacity=".74" />
        <g transform={`translate(270 545) scale(${1.46 + 0.065 * ease((t - 28.28) / 1.35)})`}>
          <Mascot t={k - 0.23} pose="lift" />
        </g>
      </>
    )
  const stop = ease(ramp(k, 1.96, 2.49))
  const step = wave(1.68 * k) * (1 - stop)
  const x = 162 + 130 * ease(k / 2.65)
  return (
    <>
      <Skyline t={k} day />
      <path d="M-20 696H565V1030H-20Z" fill="#6c3552" />
      <path d="M-50 670H600V709H-50Z" fill="#ff9f52" {...line} />
      <path d="M-60 843H600V1040H-60Z" fill="#28182e" />
      <g transform={`translate(${-k * 30} 0)`}>
        {seq(6).map((i) => (
          <path key={i} d={`M${137 * i} 706l${i * 16 - 44} 136`} stroke="#512141" strokeWidth="4" />
        ))}
      </g>
      <ellipse cx={x} cy="746" rx={159} ry="21" fill="#301a38" opacity=".72" />
      <g transform={`translate(${x} ${512 - 22 * Math.abs(step) - stop * 6}) scale(1.52)`}>
        <Mascot t={k + 4.45} pose="thumb" walk={step} />
        <g transform={`translate(-93 ${78 + wave(k) * 4}) rotate(-8)`}>
          <rect x="-42" y="0" width="109" height="60" rx="19" fill="#197471" {...pen} />
          <path d="M-16 2Q-12-23 17-19Q31-15 37 2" fill="none" {...pen} />
          <path d="M-20 3V58M39 3V58" stroke="#12323e" strokeWidth="10" />
          <path d="M0 37H22V15H13V23H6V29H0Z" fill={milk} />
        </g>
      </g>
      <circle cx="454" cy="351" r="232" fill="url(#amber)" opacity=".29" />
    </>
  )
}

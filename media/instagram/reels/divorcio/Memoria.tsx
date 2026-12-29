import { ink, milk, wave, pen, ramp, ease } from '../desenho'
import { RestingGlove, HoldWeight } from '../Art'
import { Face, Leo } from './Atores'
import { seq, small, line } from './Noite'

function Bar({ y }: { y: number }) {
  return (
    <g transform={`translate(0 ${y})`} {...line}>
      <rect x="-255" y="-10" width="510" height="20" rx="6" fill="#88859b" />
      <path d="M-241-4H247" fill="none" stroke="#eae0c8" strokeWidth="3" />
      {[-1, 1].map((s) => (
        <g key={s} transform={`scale(${s} 1)`}>
          <rect x="163" y="-82" width="42" height="164" rx="11" fill="url(#lid)" />
          <rect x="205" y="-64" width="29" height="128" rx="10" fill="#53465b" />
          <path d="M178-68V-31M216-51V-24" stroke="#938399" fill="none" strokeWidth="6" />
          <rect x="125" y="-19" width="34" height="39" rx="8" fill="#db7948" />
          <path d="M131-15V0M146-15V0" fill="none" strokeWidth="3" />
          <g transform="translate(85 0) rotate(180) scale(1.34)">
            <RestingGlove x={0} y={0} />
          </g>
        </g>
      ))}
    </g>
  )
}
function Spot({ t }: { t: number }) {
  const push = 0.5 - 0.5 * Math.cos((t - 10.2) * 3.7)
  const y = 6 - 89 * push
  return (
    <>
      <g transform={`translate(0 ${-111 + push * 11}) scale(.76)`}>
        <Leo smile t={t} />
      </g>
      <g {...line}>
        <rect x="-79" y="-25" width="158" height="300" rx="44" fill="#983c47" />
        <rect x="-67" y="-14" width="134" height="300" rx="42" fill="#ee6836" />
        {[-1, 1].map((s) => (
          <g key={s} transform={`scale(${s} 1)`}>
            <path d={`M82 -44Q164 14 143 ${y}L128 ${y}Q132 -22 96-59`} fill="#cd6c45" />
            <path d={`M42 131Q${173 - push * 70} 123 85 ${y}`} fill="none" strokeWidth="24" />
          </g>
        ))}
      </g>
      <g transform={`translate(-14 ${118 - push * 7}) scale(1.14)`}>
        <Face t={t} happy />
      </g>
      <Bar y={y} />
    </>
  )
}
function Pump({ t }: { t: number }) {
  const flex = wave(t * 0.45)
  return (
    <>
      <g transform="translate(107 12) scale(.95)">
        <Leo t={t} smile />
      </g>
      <g transform={`translate(-107 ${75 + 4 * flex}) scale(1.19) rotate(-9)`}>
        <path
          d={`M-43 32Q-80 58-91 ${-24 + flex * 24} M50 30Q94 43 86 105`}
          stroke={ink}
          strokeWidth="17"
          fill="none"
        />
        <HoldWeight x={-91} y={-26 + flex * 24} side={-1} />
        <Face t={t} happy />
        <RestingGlove x={86} y={111} />
      </g>
      <g transform="translate(139 153) rotate(9) scale(2.2)">
        <path d="M-32 10Q-48-4-27-25H16L28 22H-28Z" fill="#c86041" {...pen} />
        <rect x="-31" y="-77" width="60" height="101" rx="11" fill="#322841" {...pen} />
        <circle cx="-16" cy="-61" r="7" fill="#101332" stroke="#8c8186" strokeWidth="2" />
        {[-30, -15, 0].map((y) => (
          <rect
            key={y}
            x="7"
            y={y}
            width="33"
            height="16"
            rx="8"
            fill="#db7647"
            {...pen}
            strokeWidth="2"
          />
        ))}
      </g>
    </>
  )
}
export function Photo({ t, i }: { t: number; i: number }) {
  const flash = 1 - ramp(t, i === 0 ? 9.84 : 12.28, i === 0 ? 10.17 : 12.61)
  return (
    <g>
      <rect x="-260" width="520" y="-250" height="500" fill="url(#peach)" />
      <path
        d="M-250-250H-211V250H-250M250-250H215V250H250M-250 34H250V53H-250M-250-178H250V-159H-250"
        fill="#b55547"
      />
      <path
        d="M-40-245L-210 213H-125L44-245M48-245L-122 210H-82L89-245"
        fill="white"
        opacity=".4"
      />
      <path d="M-250 168H250V250H-250" fill="#7b4355" />
      {i === 0 ? <Spot t={t} /> : <Pump t={t} />}
      <rect x="-260" width="520" y="-250" height="500" fill="#ff9019" opacity=".12" />
      <rect x="-260" width="520" y="-250" height="500" fill="url(#dots2)" opacity=".23" />
      {t > 9.6 && t < 15.6 && <circle cx="123" cy="5" r="505" fill="url(#white)" opacity={flash} />}
    </g>
  )
}
export function Print({ t, i, suffix = '' }: { t: number; i: number; suffix?: string }) {
  const id = 'foto' + i + suffix
  return (
    <g>
      <defs>
        <clipPath id={id}>
          <rect x="-244" width="488" height="469" y="-232" />
        </clipPath>
      </defs>
      <rect x="-266" y="-244" width="542" height="583" fill="#0b0d19" opacity=".49" rx="6" />
      <rect
        x="-264"
        y="-252"
        width="528"
        height="564"
        fill="#ffefd1"
        rx="5"
        stroke="#482538"
        strokeWidth="4"
      />
      <g clipPath={`url(#${id})`}>
        <Photo t={t} i={i} />
      </g>
      <text
        textAnchor="middle"
        x="-20"
        y="283"
        fontFamily={small}
        fontStyle="italic"
        fontWeight="870"
        fontSize="29"
        fill="#453044"
      >
        {i === 0 ? 'PRIMEIRO TREINO' : 'PROJETO GIGANTE'}
      </text>
      <path
        transform="translate(185 270) rotate(12)"
        fill="#ea4533"
        d="M0 18Q-36-4-18-16Q-7-22 0-9Q13-26 21-13Q29-3 0 18"
      />
    </g>
  )
}
export function Memories({ t }: { t: number }) {
  const a = ease(ramp(t, 9.7, 10.48)),
    b = ease(ramp(t, 12.04, 12.57)),
    c = ease(ramp(t, 14.84, 15.65))
  return (
    <>
      <path d="M0 0H540V960H0" fill="url(#floor)" />
      {seq(9).map((i) => (
        <path key={i} d={`M-50 ${i * 132}l690 -209`} stroke="#412035" strokeWidth="6" />
      ))}
      <g
        transform={`translate(${274 - 102 * b} ${353 + 110 * (1 - a) - 38 * b}) rotate(${-9 + 5 * a - 9 * b}) scale(${0.76 + 0.2 * a + 0.034 * (t - 10) - 0.24 * b})`}
      >
        <Print t={t} i={0} />
      </g>
      {b > 0 && (
        <g
          transform={`translate(${280 + 326 * (1 - b)} ${349 + 635 * (1 - b) - 30 * c}) rotate(${19 - 15 * b - 3 * c}) scale(${0.92 + 0.13 * ease((t - 12.5) / 2)})`}
        >
          <Print t={t} i={1} />
        </g>
      )}
      <circle cx={60 + 300 * c} cy="145" r="523" fill="url(#amber)" opacity=".38" />
      {seq(16).map((i) => (
        <circle
          key={i}
          cx={10 + ((i * 131) % 511) + 10 * wave(t * 0.37 + i * 0.13)}
          cy={(319 * i + 1250 - t * 47) % 1060}
          r={2 + (i % 6)}
          fill={milk}
          opacity={0.23 + 0.19 * wave(0.4 * t + i * 0.34)}
        />
      ))}
      {t >= 14.42 && (
        <g transform={`translate(218 ${235 + 290 * ramp(t, 14.42, 14.95) ** 2})`}>
          <ellipse rx={7 + 10 * c} ry={19 - 7 * c} fill="#b5f9ff" opacity=".75" />
          <ellipse cx="-4" cy="-4" rx="3" ry="5" fill="white" />
          <ellipse
            rx={48 * c}
            ry={22 * c}
            fill="none"
            stroke="white"
            strokeWidth="3"
            opacity={1 - c}
          />
        </g>
      )}
    </>
  )
}

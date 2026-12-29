import { ink, pen, wave, milk } from '../desenho'
import { Weight } from '../Art'

export const seq = (n: number) => Array.from({ length: n }, (_, i) => i)
export const small = 'Mona Sans Variable'
export const line = { ...pen, stroke: '#140f22', strokeWidth: 5 }

export function Paint() {
  const fills = {
    entardecer: ['#322050', '#9e4669', '#ff8968', '#ffcc82'],
    parede: ['#235a69', '#317d80', '#19354c'],
    piso: ['#b55a51', '#6d3750', '#1f1830'],
    body: ['#20213a', '#0c0816', '#130e20'],
    skin: ['#ffb875', '#cb6245'],
    metal: ['#ffe291', '#cc7048', '#462334'],
    ceu: ['#793d86', '#e47179', '#ffe595'],
    violeta: ['#242146', '#464c99', '#ac63a2'],
  }
  return (
    <defs>
      {Object.entries(fills).map(([id, c]) => (
        <linearGradient key={id} id={id} x2="0%" y2="100%">
          {c.map((v, i) => (
            <stop key={v} offset={i / (c.length - 1)} stopColor={v} />
          ))}
        </linearGradient>
      ))}
      {['#ffae50', '#fff9c8', '#92e7ff'].map((c, i) => (
        <radialGradient key={i} id={['luz', 'brilho', 'azul'][i]}>
          <stop stopColor={c} />
          <stop offset="100%" stopColor={c} stopOpacity="0" />
        </radialGradient>
      ))}
      <radialGradient id="vinheta" r=".73">
        <stop offset=".47" stopColor="#10091a" stopOpacity="0" />
        <stop offset="1" stopColor="#10091a" stopOpacity=".63" />
      </radialGradient>
      <pattern id="pontos" width="5" height="5" patternUnits="userSpaceOnUse">
        <circle cx="2" cy="2" r=".96" fill="#0f0921" />
      </pattern>
      <pattern id="brick" width="108" height="52" patternUnits="userSpaceOnUse">
        <path
          d="M0 0H108M0 26H108M32 0V26M86 26V52"
          fill="none"
          stroke="#270f28"
          strokeWidth="2"
          opacity=".4"
        />
      </pattern>
    </defs>
  )
}
function Palm({ t }: { t: number }) {
  return (
    <g fill="#4c2944">
      <path d="M-16 230Q21 155-4 0Q12 122-40 230Z" />
      {seq(10).map((j) => (
        <path
          key={j}
          d="M0 3Q26-48 85-24L57-23L47-14L49-21L29-12L34-22Z"
          transform={`scale(${j % 2 ? 1 : -1} 1) rotate(${-39 + Math.floor(j / 2) * 30 + wave(t * 0.39 + j * 0.12) * 4})`}
        />
      ))}
    </g>
  )
}
export function Sala({ t }: { t: number }) {
  return (
    <>
      <path d="M-350-200H900V970H-350" fill="url(#parede)" />
      <rect x="-340" y="-200" width="1200" height="850" fill="url(#brick)" />
      <g>
        <rect x="-50" y="45" width="650" height="458" fill="url(#entardecer)" />
        <circle cx={133 + 7 * wave(t * 0.02)} cy={245 + t * 1.15} r="86" fill="#fff5b2" />
        <circle cx="137" cy="262" r="241" fill="url(#luz)" opacity=".6" />
        {seq(7).map((i) => (
          <path
            key={i}
            transform={`translate(${-235 + i * 123 + wave(t * 0.029 + i * 0.16) * 57} ${130 + ((71 * i) % 173)})`}
            d="M-47 0H-21Q-7-20 21-13Q47-9 81 0"
            fill="#ffc092"
            opacity=".45"
          />
        ))}
        <path
          d="M-130 411L63 263L109 304L214 222L265 294L296 256L487 362L567 299L645 370V516H-130Z"
          fill="#ae4c5a"
        />
        <path
          d="M-100 333L27 293L109 386L280 309L355 368L444 310L576 354L648 455V517H-100"
          fill="#74334f"
        />
        {seq(15).map((i) => (
          <g key={i} transform={`translate(${i * 46 - 64} ${348 + Math.sin(i * 2.26) * 36})`}>
            <path d="M0 178V0H52V180M12 0V-16H36V0" fill="#48213e" />
            {seq(8).map((j) => (
              <rect
                key={j}
                x={9 + 18 * (j % 2)}
                y={8 + 16 * Math.floor(j / 2)}
                width="10"
                height="7"
                fill={(j * 4 + i) % 3 ? '#96425a' : '#ffb06f'}
              />
            ))}
          </g>
        ))}
        <g transform="translate(451 228)">
          <Palm t={t} />
        </g>
        <g transform="translate(47 327) scale(.68)">
          <Palm t={t} />
        </g>
        <path d="M-140 48H675V133H-140ZM-110 483H680V517H-110Z" fill="#21192e" />
        <path
          d="M-128 164H690M-50 350H621M-33 118V502M111 117V502M282 117V501M459 117V501M587 117V501"
          stroke="#24152a"
          strokeWidth="13"
        />
        <path
          d="M-50 359H600M120 165V490M291 165V490M469 165V490"
          stroke="#ffb76e"
          strokeWidth="3"
        />
        <path
          d="M-180 29L299 150L764 37M-135 118H632"
          fill="none"
          stroke="#202033"
          strokeWidth="22"
        />
        <path d="M-68 66L146 112M370 123L643 66" stroke="#ffe8bb" strokeWidth="9" />
      </g>
      <path d="M-150 542H730M-150 561H730" stroke="#ff894c" strokeWidth="10" />
      <path d="M-400 598H919V1200H-400Z" fill="url(#piso)" />
      <path d="M-333 598H885" stroke="#25132b" strokeWidth="18" />
      <g stroke="#431e3a" strokeWidth="3" opacity=".65">
        {[635, 701, 815, 981].map((y) => (
          <path d={`M-350 ${y}H900`} key={y} />
        ))}
        {seq(11).map((i) => (
          <path key={i} d={`M${(i - 5) * 83 + 270} 604l${(i - 5) * 186} 510`} />
        ))}
      </g>
      <path
        d="M79 612L-260 977H-45L166 612M194 612L126 940H161L223 612M367 612L578 955H729L465 612"
        fill="#ffc779"
        opacity=".27"
      />
      {[-58, 605].map((x) => (
        <g key={x} transform={`translate(${x} 425) scale(.77)`}>
          <path d="M-117-15V244M110-16V244" stroke={ink} strokeWidth="20" />
          {[0, 80, 160].map((y) => (
            <g key={y}>
              <Weight x={-66} y={y} />
              <Weight x={74} y={y} />
            </g>
          ))}
        </g>
      ))}
      <path
        d="M34 169L-221 653H-64L119 169M150 169L24 600H51L173 169M364 169L249 647H345L418 169Z"
        fill={milk}
        opacity=".115"
      />
      <circle cx="135" cy="277" r="260" fill="url(#luz)" opacity=".43" />
      {seq(25).map((i) => (
        <circle
          key={i}
          cx={((i * 113) % 565) + 12 * wave(0.11 * t + i * 0.17)}
          cy={660 - ((i * 177 + t * 22) % 492)}
          r={(i % 3) + 1}
          opacity={0.34 + 0.22 * wave(0.27 * t + i * 0.37)}
          fill={milk}
        />
      ))}
    </>
  )
}
export function Impact({ t, c = '#ffe168' }: { t: number; c?: string }) {
  return (
    <g transform={`translate(260 429) rotate(${t * 18})`}>
      {seq(30).map((i) => (
        <path
          key={i}
          d={`M-32 -799L0 -${120 + ((i * 47) % 183)}L27 -799Z`}
          transform={`rotate(${i * 12})`}
          opacity={0.18 + (i % 5) * 0.05}
          fill={c}
        />
      ))}
    </g>
  )
}

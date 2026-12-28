import { wave, ramp } from './desenho'

const fill = (n: number) => Array.from({ length: n }, (_, i) => i)
const colors = [
  ['#68bcd7', '#fff1b3', '#91a4ac', '#827f91', '#385972', '#346858', '#739d5c', '#bad06b'],
  ['#a94164', '#ffb23e', '#c4715c', '#ad5753', '#603955', '#503241', '#ab4b26', '#ed8431'],
  ['#536681', '#d7d7d1', '#8698aa', '#626b87', '#3e435f', '#834434', '#d46023', '#ffb72f'],
  ['#192853', '#869fc9', '#667ba1', '#37496d', '#1d2949', '#384866', '#607e9d', '#cae9fa'],
  ['#78c3de', '#ffeaba', '#a9a0b2', '#8f879f', '#655275', '#ae4578', '#ed739a', '#ffbdc4'],
]
export function season(t: number) {
  return t < 5.32 ? 0 : t < 7.23 ? 1 : t < 9.04 ? 2 : t < 10.69 ? 3 : t < 12.32 ? 4 : 0
}

function Tree({ p, t }: { p: number; t: number }) {
  const c = colors[p]
  const autumn = p === 2,
    winter = p === 3
  const branches = [
    [0, 210, 1.36],
    [74, 203, 0.96],
    [141, 275, 0.85],
    [59, 307, 1.15],
    [196, 195, 0.68],
    [-40, 360, 1.3],
    [108, 117, 0.88],
    [16, 121, 1.2],
  ]
  return (
    <g transform={`rotate(${(autumn ? 3 : 0.65) * wave(t * (autumn ? 0.77 : 0.37))} -5 471)`}>
      <path
        fill={c[4]}
        d="M-40 495Q23 373 -18 232L-31 186L13 247L19 300L43 266L63 181L96 128L72 198L57 268L113 250L159 215L215 185L157 229L128 255L166 284L109 265L55 293Q3 346 -4 495Z"
      />
      {branches.map(([x, y, s], i) => (
        <g
          key={i}
          transform={`translate(${x} ${y}) rotate(${wave(i + t * 0.6) * (autumn ? 11 : 3)}) scale(${s})`}
        >
          <path stroke={c[4]} strokeWidth="5" fill="none" d="M-28 48L-5 15L29 -11M-5 15L-19 -12" />
          {winter ? (
            <path
              d="M-17 -13L-4 11L26 -12"
              fill="none"
              stroke="#deecff"
              strokeWidth="6"
              strokeLinecap="round"
            />
          ) : (
            <g
              transform={`scale(${autumn ? 0.59 : p === 4 ? 0.58 + 0.48 * ramp(t, 10.68 + i * 0.062, 11.52 + i * 0.05) : 1})`}
            >
              {[0, 1, 2].map((j) => (
                <path
                  key={j}
                  transform={`translate(0 ${4 - 13 * j}) scale(${1 - j * 0.125})`}
                  fill={c[5 + j]}
                  d="M-67 17Q-76 -2 -58 -9Q-57 -29 -38 -29Q-37 -51 -10 -46Q14 -69 37 -40Q62 -40 60 -16Q89 0 66 21Q64 42 38 37Q21 57 -3 40Q-29 57 -38 31Q-56 42 -67 17"
                />
              ))}
              <path
                d="M-39 0l10 9m23 -20l9 10M23 -26l15 5M11 8l16 -7"
                stroke={c[6]}
                strokeWidth="6"
                strokeLinecap="round"
                fill="none"
              />
            </g>
          )}
        </g>
      ))}
    </g>
  )
}
function Sky({ p, t }: { p: number; t: number }) {
  const c = colors[p],
    night = p === 3
  const h = p === 1 ? ramp(t, 5.32, 7.23) : 0
  const k = p === 0 ? t * 5 : 110 * t
  return (
    <g clipPath="url(#glass)">
      <defs>
        <linearGradient id="horizon" x1="0" x2="0" y1="0" y2="1">
          <stop stopColor={c[0]} />
          <stop offset=".82" stopColor={c[1]} />
        </linearGradient>
        <pattern id="lit" patternUnits="userSpaceOnUse" width="18" height="22">
          <path fill={night ? '#ffd18e' : c[2]} d="M2 2h5v8H2zM10 2h4v8h-4zM1 14h4v5H1z" />
        </pattern>
      </defs>
      <rect x="-280" y="-50" width="1110" height="540" fill="url(#horizon)" />
      {night &&
        fill(35).map((i) => (
          <circle
            key={i}
            cx={(97 * i) % 551}
            cy={(i * 71) % 321}
            r={0.7 + (i % 3) * 0.43}
            fill="#fffde7"
            opacity={0.65 + 0.3 * wave(t + i * 0.21)}
          />
        ))}
      <g
        transform={`translate(${night ? 143 + 25 * (t - 9) : 163 + h * 110} ${night ? 246 - 35 * (t - 9) : 214 + h * 194})`}
      >
        <circle r={night ? 47 : 77} fill="#fff0b7" opacity=".18" />
        <circle r={night ? 37 : 60} fill={night ? '#e9f4ff' : '#fff6bf'} />
        {night && <circle r="33" cx="-15" cy="-12" fill={c[0]} />}
      </g>
      {fill(7).map((i) => (
        <path
          key={i}
          transform={`translate(${((i * 211 + k) % 1050) - 240} ${97 + i * 35}) scale(${0.6 + (i % 3) * 0.37})`}
          fill={night ? '#9aacc3' : '#fff5da'}
          opacity={night ? 0.24 : 0.69}
          d="M-79 0Q-66 -12 -50 -8Q-33 -34 -12 -18Q12 -55 42 -19Q63 -22 67 -7L112 0Z"
        />
      ))}
      <path
        d="M-350 411L-102 259L37 355L94 322L151 338L246 263L271 286L321 233L481 345L558 304L650 394L834 280V490H-350Z"
        fill={c[2]}
      />
      {night && (
        <path
          d="M184 312L246 263L271 286L321 233L421 307L342 274L334 281L318 264L296 295L283 287L257 312L245 284Z"
          fill="#deecff"
        />
      )}
      <path d="M-280 342L0 391L165 337L218 359L389 279L479 336L581 260L786 375V492H-280" fill={c[3]} />
      <g transform={`translate(${-ramp(t, 5.32, 12.32) * 17} 0)`}>
        {fill(19).map((i) => (
          <g key={i} transform={`translate(${i * 49 - 173} ${317 + 50 * wave(i * 0.354)})`}>
            <path d="M0 189V21H7V11H27V21H46V189Z" fill={i % 2 ? c[4] : c[3]} />
            <path d="M7 30H38V127H7Z" fill="url(#lit)" opacity={0.23 + (i % 3) * 0.17} />
            {night && <path d="M0 22H46" stroke="#b6d5eb" strokeWidth="4" />}
          </g>
        ))}
      </g>
      <path d="M-300 429H811M-300 453H811" stroke={c[4]} strokeWidth="5" />
      <g transform={`translate(${((t * 116 + 205) % 1500) - 690} 411)`}>
        {fill(5).map((i) => (
          <g key={i} transform={`translate(${-93 * i} 0)`}>
            <rect x="0" y="-20" width="91" height="33" rx="7" fill={night ? '#7290a1' : '#ffddad'} />
            <path d="M0 7H90" stroke="#ce4932" strokeWidth="5" />
            <path
              d="M6 -8H85"
              strokeWidth="11"
              stroke={night ? '#ffd783' : c[4]}
              strokeDasharray="10 4"
            />
          </g>
        ))}
      </g>
      <path d="M-280 425H820V438H-280Z" fill={c[4]} />
      <Tree p={p} t={t} />
      <g opacity=".13" fill="#fff">
        <path d="M22 478L256 -40H301L67 478ZM85 478L316 -40H326L95 478ZM285 478L520 -40H614L379 478Z" />
      </g>
      {p === 2 &&
        fill(86).map((i) => (
          <path
            key={i}
            transform={`translate(${((i * 157 + 900 - t * 153) % 730) + 110} ${((i * 77 + t * 610) % 530) - 20})`}
            d="M0 0l-10 28"
            stroke="#dddde9"
            strokeWidth={1 + (i % 2)}
            opacity=".55"
          />
        ))}
      {night &&
        fill(105).map((i) => (
          <circle
            key={i}
            fill="#f5f7ff"
            cx={((i * 71 + 56 * t) % 690) - 50 + 12 * wave(t * 0.4 + i * 0.12)}
            cy={(i * 81 + (63 + (i % 9) * 14) * t) % 467}
            r={1 + (i % 5) * 0.64}
          />
        ))}
      {p !== 2 &&
        !night &&
        fill(4).map((i) => (
          <path
            key={i}
            transform={`translate(${((t * 75) % 930) - 172 - i * 23} ${255 + i * 12 + 7 * wave(0.6 * t + i * 0.2)})`}
            d={`M-13 ${-10 * wave(2.3 * t + 0.27 * i)} Q-5 -3 0 2 Q6 -3 13 ${-10 * wave(2.3 * t + 0.27 * i)}`}
            stroke={c[4]}
            strokeWidth="3"
            fill="none"
            strokeLinecap="round"
          />
        ))}
    </g>
  )
}
export function Window({ t, p }: { t: number; p: number }) {
  const c = colors[p]
  return (
    <>
      <defs>
        <clipPath id="glass">
          <rect x="-256" y="22" width="1090" height="453" />
        </clipPath>
      </defs>
      <Sky t={t} p={p} />
      <g stroke="#452d35" strokeWidth="10" fill="none">
        <path d="M-252 23H811M-252 473H811M-252 86H811M4 25V472M235 25V472M523 25V472" />
        <path
          d="M-252 30H811M-252 480H811M-252 93H811M10 28V472M241 28V472M529 28V472"
          stroke={p === 3 ? '#63688d' : '#b96e47'}
          strokeWidth="4"
        />
      </g>
      <rect x="-286" y="478" width="1200" height="12" fill={c[4]} />
      {p === 3 && (
        <path
          fill="#eef7fc"
          d="M2 469Q30 447 61 462Q92 439 138 461Q177 449 231 469ZM247 469Q279 448 301 458T367 463T521 469Z"
        />
      )}
    </>
  )
}

export function Drift({ p, t, front }: { p: number; t: number; front: boolean }) {
  if (p !== 2 && p !== 4) return null
  const size = front ? 1.6 : 0.66
  const n = front ? 8 : 27
  const speed = p === 4 ? 117 : 310
  return (
    <g>
      {fill(n).map((i) => {
        const x = ((151 * i + t * speed * (front ? 1.6 : 1)) % 834) - 127
        const y = 79 + ((i * 179 + t * (74 + 13 * (i % 4))) % 585) + wave(0.8 * t + i * 0.45) * 28
        const edge = Math.max(86 - x, x - 437, 246 - y)
        const opacity = ramp(y, 108, 155) * (1 - ramp(y, 590, 633)) * (front ? ramp(edge, 0, 53) : 1)
        return (
          <g
            key={i}
            opacity={opacity}
            transform={`translate(${x} ${y}) rotate(${(p === 2 ? 176 : 95) * t + i * 99}) scale(${size} ${size * (0.68 + 0.32 * wave(t + i * 0.7))})`}
          >
            {p === 2 ? (
              <>
                <path d="M-18 0Q-9 -14 14 -1Q-3 13 -18 0" fill={i % 2 ? '#cc471c' : '#ffa72e'} />
                <path d="M-10 1L18 -1" stroke="#8c3b28" strokeWidth="1.6" />
              </>
            ) : (
              <path
                d="M-9 0C-18 -12 -2 -13 8 0C-3 10 -17 11 -9 0"
                fill={i % 2 ? '#ffe9cb' : '#fe85af'}
              />
            )}
          </g>
        )
      })}
    </g>
  )
}

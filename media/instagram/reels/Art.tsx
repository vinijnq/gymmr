import { Reactions, fatigue } from './Espera'
import { ink, red, milk, gold, pen, wave, ramp, ease, star } from './desenho'

export function Logo({ color = ink }: { color?: string }) {
  return (
    <g fill={color}>
      <path d="M-22 18H22V-24H5V-9H-10V2H-22Z" />
      <path fill={red} d="M-20 -28H0V-13H-20Z" />
      <text
        fontFamily="Mona Sans Variable"
        fontWeight="850"
        x="30"
        y="17"
        fontSize="58"
        letterSpacing="-3"
      >
        gymmr
      </text>
    </g>
  )
}
export function Foot({ x, y, angle = 0 }: { x: number; y: number; angle?: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${angle})`} {...pen}>
      <path fill="white" d="M-27 -9 Q-33 19 -19 23 Q0 28 37 23 Q53 21 46 5Z" />
      <path
        fill={red}
        d="M-28 -2Q-30 -20 -17 -23C-2 -19 1 -28 12 -19C16 -13 47 -13 46 11Q43 20 -21 15Q-31 13 -28 -2"
      />
      <path d="M10 -17q-7 1 -8 9m17 -6q-7 1 -8 9" stroke="white" fill="none" />
    </g>
  )
}
// Local wrist positions follow the forearm. Keep the fingers in front of each prop.
export function RestingGlove({ x, y, mirror = false }: { x: number; y: number; mirror?: boolean }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${mirror ? -1 : 1} 1) rotate(-15)`} fill="white" {...pen}>
      <rect x="-14" y="-20" width="27" height="10" rx="5" />
      <path d="M-11 -11 Q-23 -2 -18 12 C-17 19 -11 22 -6 18 Q1 26 7 19 C15 23 21 14 16 6 Q27 0 13 -10 Q4 -16 -11 -11Z" />
      <path d="M-6 18L-8 10 M7 19L5 11 M16 6Q10 8 5 1" fill="none" strokeWidth="3" />
    </g>
  )
}

function Gesture({ ask }: { ask: boolean }) {
  return (
    <g {...pen} fill="white">
      {ask ? (
        <>
          <path d="M-15 9Q-25 -6 -24 -13 C-22 -21 -15 -18 -11 -11 Q-7 -5 1 -5 L20 -13 C29 -17 33 -10 25 -4 C36 -8 37 1 29 6 L16 14 Q3 22 -10 18Z" />
          <path d="M25 -4L11 2 M-10 -3 Q-1 -4 3 4" strokeWidth="3" fill="none" />
          <rect x="-22" y="3" width="11" height="24" rx="5" transform="rotate(-38 -16 14)" />
        </>
      ) : (
        <>
          <path d="M-15 15 Q-22 2 -12 -12 Q-6 -20 -7 -31 C-8 -45 3 -43 6 -34 Q9 -26 5 -16 C27 -20 29 -10 21 -4 Q29 2 21 8 Q25 18 12 19 L-4 21Z" />
          <path d="M21 -4L11 -3 M21 8L11 8 M5 -16 Q-1 -14 -2 -8" fill="none" strokeWidth="3" />
          <rect x="-20" y="12" width="25" height="11" rx="5" transform="rotate(28 -8 17)" />
        </>
      )}
    </g>
  )
}

function CaneGlove() {
  return (
    <g {...pen} fill="white">
      <rect x="-24" y="-16" width="11" height="26" rx="5" transform="rotate(-20 -18 -3)" />
      <path d="M-16 -10 Q-10 -21 5 -17 Q22 -15 21 -2 L20 7 C20 16 12 17 9 12 C8 21 -2 20 -4 13 Q-14 17 -16 6 Z" />
      <path d="M9 12L9 1 M-4 13L-4 1 M-15 4 Q-9 1 -10 -5" strokeWidth="3" fill="none" />
    </g>
  )
}

export function PhoneGlove() {
  return (
    <g {...pen} fill="white" transform="rotate(-12)">
      <rect x="-23" y="9" width="28" height="11" rx="5" transform="rotate(33 -9 14)" />
      <path d="M-19 7 Q-34 -11 -20 -26 L20 -16 Q31 13 5 16 Q-7 19 -19 7" />
      <rect x="-19" y="-60" width="43" height="70" rx="8" fill={red} />
      <circle cx="-8" cy="-49" r="4" fill={ink} />
      <path d="M-22 1 Q-33 -9 -26 -27 Q-22 -36 -15 -32 Q-9 -29 -13 -19 L-14 -10" />
      {[-30, -18, -6].map((y) => (
        <rect key={y} x="11" y={y} width="19" height="13" rx="6" strokeWidth="3" />
      ))}
    </g>
  )
}

export function HoldWeight({ x, y, side }: { x: number; y: number; side: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${side * 9}) scale(${side} 1)`} {...pen} fill="white">
      <rect x="-14" y="13" width="28" height="11" rx="5" />
      <path d="M-15 13 Q-25 -5 -9 -13 L13 -11 Q25 -2 14 14Z" />
      <Weight x={0} y={0} />
      <path d="M-16 11 Q-22 4 -17 -7 C-18 -16 -11 -22 -5 -16 Q2 -24 8 -16 C16 -21 21 -13 19 -4 L18 3 Q16 17 3 17 Q-10 18 -16 11Z" />
      <path d="M-5 -16L-5 -7 M8 -16L8 -7" fill="none" strokeWidth="3" />
      <path d="M-17 9 Q-25 5 -19 -6 Q-13 -14 -4 -8 Q2 -2 -7 3 L-9 6" />
    </g>
  )
}
export function Weight({ x, y, r = 0 }: { x: number; y: number; r?: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${r})`} {...pen}>
      <rect x="-65" y="-6" width="130" height="12" rx="3" fill="#aaa4b5" />
      {[-1, 1].map((i) => (
        <g key={i} transform={`scale(${i} 1)`}>
          <rect x="30" y="-36" width="21" height="72" rx="6" fill="#484553" />
          <rect x="51" y="-27" width="11" height="54" rx="4" fill="#706977" />
          <path d="M36 -26V-11" stroke="#ada3b0" strokeWidth="3" />
        </g>
      ))}
    </g>
  )
}
export function Mascot({
  t,
  age = 0,
  talk = 0,
  pose = 'wait',
  fear = 0,
  walk = 0,
  look = 1,
}: {
  t: number
  age?: number
  talk?: number
  pose?: string
  fear?: number
  walk?: number
  look?: number
}) {
  const lift = pose === 'lift',
    ask = pose === 'ask',
    thumb = pose === 'thumb',
    phone = pose === 'phone'
  const story = !lift
  const tired = story ? fatigue(t) : 0
  const exhale = story ? ramp(t, 20.46, 20.8) * (1 - ramp(t, 21.08, 21.36)) : 0
  const nod = thumb ? Math.sin((t - 4.11) * Math.PI * 2) * 9 : 0
  const bob = 3 * wave(t * 0.8) + Math.abs(walk) * -9 + nod + exhale * 12 - fear * 12 - 4 * talk,
    handY = lift ? 12 + 62 * wave(t - 0.05) : 0
  const lean =
    age * 5 +
    (ask ? -7 + 3 * wave(t * 0.84) : 0) +
    2 * wave(t * 0.75) +
    tired * 4 +
    exhale * 9 -
    fear * 8
  const reach = phone ? ease((t - 21.45) / 0.4) : 0
  const smile = ask || thumb || phone || lift
  const lx = lift ? -109 : -85,
    ly = lift ? handY : 58 + bob,
    rx = lift ? 110 : phone ? 73 + 30 * reach : age > 0.6 ? 98 : ask ? 92 : thumb ? 107 : 88
  const ry = lift
    ? handY
    : phone
      ? 65 - 84 * reach + bob
      : age > 0.6
        ? 41
        : ask
          ? -25 + 6 * wave(t * 1.5)
          : thumb
            ? -22 + bob + 45 * (1 - ease((t - 4.11) * 4))
            : 62 + bob
  const armL = lift
    ? `M-55 12 Q-106 ${Math.max(52, ly + 54)} ${lx} ${ly + 13}`
    : `M-52 13 C-81 8 -101 13 ${lx} ${ly}`
  const armR = lift
    ? `M55 12 Q106 ${Math.max(52, ry + 54)} ${rx} ${ry + 13}`
    : ask
      ? `M54 12 Q65 24 ${rx - 14} ${ry + 11}`
      : thumb || phone
        ? `M54 12 Q85 34 ${rx - 7} ${ry + 11}`
        : age > 0.6
          ? 'M54 12 Q75 31 94 40'
          : `M54 12 C92 10 99 20 ${rx} ${ry}`
  const blink = (t % 2.7 > 2.54 && t % 2.7 < 2.68) || exhale > 0.79 || (t > 9.28 && t < 9.61)
  const open = 3 + 12 * talk
  return (
    <g {...pen}>
      <path
        d={`M-26 56 Q-32 91 ${-45 + walk * 40} ${122 - Math.max(walk, 0) * 20} M27 53 Q35 88 ${40 - walk * 40} ${122 + Math.min(walk, 0) * 20}`}
        strokeWidth="18"
        fill="none"
      />
      <Foot x={-48 + walk * 40} y={132 - Math.max(walk, 0) * 22} angle={walk * 26} />
      <Foot x={43 - walk * 40} y={132 + Math.min(walk, 0) * 22} angle={-walk * 26} />
      <path d={armL + armR} strokeWidth="15" fill="none" />
      {age > 0.6 && (
        <g>
          <path d="M81 48q7 -19 24 -4l-4 108" strokeWidth="13" fill="none" />
          <path d="M81 48q7 -19 24 -4l-4 108" strokeWidth="6" stroke="#b96835" fill="none" />
        </g>
      )}
      <g transform={`translate(0 ${bob}) rotate(${lean} 0 45)`} stroke="none">
        <path fill="#100f12" d="M-68 71 V4H-34V-35H12V-82H69V71Z" />
        <path fill={red} d="M-57 -94H1V-47H-57Z" />
        {story && <Reactions t={t} />}
        <g transform={`translate(${look * 9} ${tired * 4 - 4 * fear})`}>
          {[0, 1].map((i) => (
            <g key={i} transform={`translate(${6 + i * 26} -2)`}>
              <ellipse
                rx={8 + fear * 2}
                ry={blink ? 1 : 21 + fear * 4 - age * 8 - tired * 5}
                fill="white"
              />
              {fear > 0.3 && <ellipse rx="2.8" ry="6" fill={ink} />}
              {age > 0.1 && <path stroke="white" strokeWidth={6 * age} d="M-9 -19L9 -15" />}
            </g>
          ))}
          {age > 0 && (
            <g transform={`translate(16 31) scale(${age})`}>
              <path
                d="M-48 -12Q-34 5 -22 -1 Q1 -7 20 1 Q32 6 43 -12Q53 10 41 27Q48 39 32 48Q34 65 15 66Q12 83 -5 87Q-6 75 -19 72Q-42 64 -37 49Q-55 43 -47 27Q-58 12 -48 -12"
                fill="#fffdf3"
                stroke={ink}
                strokeWidth="3"
              />
              <path
                d="M-31 30q-4 16 10 17m10 5q-5 12 4 16m25 -33q4 8 -3 13"
                fill="none"
                stroke="#d3c5be"
                strokeWidth="3"
              />
            </g>
          )}
          {talk > 0.08 || fear > 0.2 ? (
            <g>
              <ellipse
                cx="19"
                cy="35"
                rx={talk ? 9 + 6 * talk : 10}
                ry={talk ? open : 14}
                fill="#521a23"
                stroke={age > 0.5 ? ink : 'white'}
                strokeWidth="2.7"
              />
              <ellipse
                cx="19"
                cy={35 + (talk ? open : 14) * 0.48}
                rx="6"
                ry={Math.min(open * 0.34, 3)}
                fill="#fc7661"
              />
            </g>
          ) : (
            <path
              d={smile ? 'M-5 30Q13 53 42 26' : age > 0.5 ? 'M3 40Q17 31 32 40' : 'M8 34L31 34'}
              stroke={age > 0.5 ? ink : 'white'}
              strokeWidth="4.5"
              fill="none"
            />
          )}
          {age > 0.4 && (
            <path
              fill="white"
              stroke={ink}
              strokeWidth="2"
              d="M17 21Q2 10 -3 19Q-9 27 -17 24Q-5 40 17 27Q38 38 48 23Q41 25 36 18Q27 10 17 21"
            />
          )}
        </g>
      </g>
      {lift ? (
        <>
          <HoldWeight x={lx} y={ly} side={-1} />
          <HoldWeight x={rx} y={ry} side={1} />
        </>
      ) : (
        <>
          <RestingGlove x={lx} y={ly} />
          {ask || thumb || phone || age > 0.6 ? (
            <g transform={`translate(${rx} ${ry}) rotate(${phone ? 48 * (1 - reach) : 0})`}>
              {phone ? (
                <PhoneGlove />
              ) : age > 0.6 ? (
                <CaneGlove />
              ) : (
                <g transform={ask ? 'rotate(-12) scale(.9)' : undefined}>
                  <Gesture ask={ask} />
                </g>
              )}
            </g>
          ) : (
            <RestingGlove x={rx} y={ry} mirror />
          )}
        </>
      )}
    </g>
  )
}
const skin = '#d67a4f',
  shade = '#af503b',
  hair = '#29202a'
export function Bro({ t, talk = 0 }: { t: number; talk?: number }) {
  const glance = ramp(t, 16.47, 16.73) * (1 - ramp(t, 19.82, 20.12))
  const blink = t % 3.1 > 2.91 && t % 3.1 < 3.04
  const nod = 3 * wave(0.67 * t) - 4 * talk,
    tilt = 10 - 18 * glance - 5 * talk + 1.5 * wave(t * 0.6),
    swipe = wave(t * 1.3),
    mouth = 2.7 + 10.2 * talk
  const headX = -6 - 6 * glance
  const headY = nod * 0.7 - 7 * glance
  // Keep the nape tucked behind the ear at (51, -117) as the head turns around (-5, -84).
  const angle = (tilt * Math.PI) / 180
  const napeX = headX - 5 + 56 * Math.cos(angle) + 33 * Math.sin(angle)
  const napeY = headY - 84 + 56 * Math.sin(angle) - 33 * Math.cos(angle)
  const nape = `Q36 -96 ${napeX} ${napeY}`
  const neck = `M-30 -115 Q-27 -94 -28 -80 Q-100 -73 -98 -12 L-55 36 L61 27 L95 -26 Q94 -72 39 -78 ${nape} Z`
  return (
    <g {...pen}>
      {/* Bench and bar */}
      <g fill="#827986">
        <path d="M-102 246H127L144 258H-120Z" />
        <path d="M-80 245V-81H-61V245M73 245V-81H92V245" />
        <path d="M-156 -60H165V-49H-156Z" fill="#d9d2cb" />
        {[-1, 1].map((i) => (
          <g key={i} transform={`scale(${i} 1)`}>
            <rect x="97" y="-112" width="28" height="115" rx="8" fill="#393445" />
            <rect x="125" y="-101" width="18" height="91" rx="5" fill="#5e5668" />
            <path d="M105 -99v30m27 -20v18" stroke="#918a9c" strokeWidth="3" />
            <path d="M85 -33V111" stroke={ink} strokeDasharray="2 14" strokeWidth="5" />
          </g>
        ))}
        <path d="M-15 137V249H14V137" />
        <rect x="-89" y="107" width="181" height="38" rx="14" fill={red} />
        <path d="M-85 134H88" />
      </g>
      {/* legs and trainers */}
      {[-1, 1].map((i) => (
        <g key={i} transform={`scale(${i} 1)`}>
          <path fill={skin} d="M13 109L54 73Q99 67 103 98L82 223H44L47 131Z" />
          <path d="M44 185l47-3 -8 54H41Z" fill="white" />
          <path d="M48 195l37-2m-37 9l36-2" stroke={red} strokeWidth="3" />
          <path
            d="M43 222Q62 230 81 218Q92 233 119 238Q137 241 133 261H40Q34 241 43 222"
            fill="#373040"
          />
          <path d="M38 251H133V263H38Z" fill={milk} />
          <path d="M91 230l-7 5m16 -1l-7 6" stroke="white" strokeWidth="3" />
        </g>
      ))}
      <path d="M-69 41Q-102 52 -110 85L-43 125L-5 114L39 127L104 74L62 35Z" fill="#373243" />
      <path d="M-102 76l63 37M41 114L96 69" fill="none" stroke="#756780" strokeWidth="5" />
      <g transform={`translate(0 ${nod})`}>
        <path d={neck} fill={skin} stroke="none" />
        <path d={`M-28 -76 Q6 -51 39 -78 ${nape} L-28 -109 Z`} stroke="none" fill={shade} />
        <path d={neck} fill="none" />
        <path
          d="M-41 -75Q-20 2 39 -75L61 -70Q41 -23 78 -11L66 69Q5 87 -67 66L-74 -14Q-43 -25 -61 -69Z"
          fill={gold}
        />
        <path d="M-60 43Q-19 85 59 40L65 65Q6 85 -61 64" fill="#ef8a25" stroke="none" />
        <path
          d="M-53 -33 Q-64 -68 -90 -52 Q-118 -43 -111 -16 Q-136 19 -104 41L-59 38L-46 6L-65 -7"
          fill={skin}
        />
        <path d="M-103 -13Q-78 -29 -65 -7" fill="none" />
        <g transform={`translate(${headX} ${headY}) rotate(${tilt} -5 -84)`}>
          <path
            d="M-66 -151Q-59 -205 18 -184L51 -156L44 -100Q40 -68 -11 -70Q-51 -64 -53 -94Z"
            fill={skin}
          />
          <path
            d="M-61 -150Q-98 -153 -86 -184Q-83 -162 -64 -180Q-48 -211 -20 -198 Q22 -230 47 -196Q80 -202 67 -170Q86 -154 52 -119L43 -125L32 -154Q-7 -141 -48 -158Z"
            fill={hair}
          />
          <path
            d="M-61 -179Q-47 -197 -29 -188M-15 -195Q18 -213 36 -192"
            fill="none"
            stroke="#59404a"
            strokeWidth="6"
          />
          <path d="M41 -119Q58 -144 67 -122Q74 -103 47 -101" fill={skin} />
          <circle cx="58" cy="-103" r="5" fill={gold} />
          <path
            d={`M-52 ${-134 - 6 * glance}L-25 -134 M-8 -137L18 ${-140 + 3 * glance}`}
            fill="none"
            strokeWidth="8"
          />
          {[-39, 4].map((x) => (
            <g
              key={x}
              transform={`translate(0 -123) scale(1 ${blink ? 0.06 : 1 + glance * 0.21}) translate(0 123)`}
            >
              <path
                d={`M${x - 11} -126 h23 q-2 18 -13 16 q-11 0 -10 -16`}
                fill="white"
                strokeWidth="2.5"
              />
              <ellipse cx={x - 2 - 4 * glance} cy={-119 + glance * 2} rx="4" ry="6" />
            </g>
          ))}
          <path d="M-19 -122l-11 13q-1 6 11 5" fill={shade} strokeWidth="3" />
          {talk > 0.09 ? (
            <g>
              <ellipse cx="-12" cy="-87" rx={7 + 8 * talk} ry={mouth} fill="#521d2b" strokeWidth="3" />
              <ellipse
                cx="-12"
                cy={-87 + mouth * 0.53}
                rx={4 + talk * 2}
                ry={mouth * 0.26}
                fill="#eb7267"
                stroke="none"
              />
            </g>
          ) : (
            <path d="M-19 -86q14 3 24 -6" fill="none" strokeWidth="3" />
          )}
          <path
            d="M-19 -103Q-29 -109 -43 -94Q-35 -87 -18 -96Q-7 -86 10 -96Q-6 -109 -19 -103"
            fill={hair}
            strokeWidth="2"
          />
        </g>
        {/* The camera faces the viewer. Both thumbs work on the far side of the
            phone. The curled fingertips and the wrists stay fixed to its edges. */}
        <g fill={skin}>
          <path d="M-110 8 Q-98 -8 -69 -3 L-55 -14 L-39 20 Q-48 43 -92 45 Q-119 39 -110 8Z" />
          <path d="M65 -62 Q106 -61 105 -23 Q130 31 84 44 Q51 56 6 26 L-6 13 L9 -15 L28 -4 L55 5 Q50 -16 61 -30" />
          <path d="M58 6q22 -16 39 -7 M65 -25q19 -12 33 -2" fill="none" strokeWidth="3" />
          <g transform={`translate(-32 ${-17 + glance * 6}) rotate(${-10 + 2 * glance})`}>
            {/* Palms and thumbs behind the screen */}
            <path d="M-60 21 Q-51 5 -41 1 Q-38 -22 -28 -23 L-17 -16 L-12 28 Q-25 46 -51 46" />
            <path
              d={`M54 28 Q43 15 39 5 C35 -4 37 ${-21 + swipe * 10} 25 ${-24 + swipe * 10} L9 -7 L9 29 Q19 48 45 47`}
            />
            <rect x="-26" y="-43" width="52" height="86" rx="9" fill="#332b3c" />
            <rect x="-21" y="-38" width="20" height="21" rx="6" fill="#71647a" strokeWidth="2" />
            <circle cx="-15" cy="-32" r="3" fill={ink} />
            <circle cx="-7" cy="-24" r="3" fill={ink} />
            <path d={star} fill={gold} transform="translate(0 7) scale(.36)" stroke="none" />
            {/* Index to little finger, seen wrapping around the two edges */}
            {[-1, 1].map((side) => (
              <g key={side} transform={`scale(${side} 1) translate(0 ${side === 1 ? 3 : 0})`}>
                <path
                  d="M41 9 Q40 -7 32 -10 L16 -13 C6 -15 5 -3 12 0 C4 2 5 11 13 13 C6 16 10 24 17 25 C10 30 16 37 22 37 Q32 40 40 36 L49 29"
                  strokeWidth="3.4"
                />
                <path d="M12 0 Q23 2 31 4 M13 13 L30 16 M17 25 L30 27" strokeWidth="3.2" fill="none" />
              </g>
            ))}
          </g>
        </g>
      </g>
    </g>
  )
}

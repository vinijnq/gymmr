import React from 'react'
import { Bro, Mascot, Weight, ink, gold, milk, red, wave, ramp, ease, pop, pen, star } from './Art'
const seasons = [
  ['#ffb669', '#ffe8b2', '#ec9364', '#ffc882'],
  ['#6c5194', '#ff9367', '#974863', '#ca7274'],
  ['#eb8d54', '#ffdf8f', '#bb5651', '#e18e5b'],
  ['#658bb5', '#c7eeef', '#6785a6', '#95b4ca'],
  ['#ffb669', '#ffe8b2', '#ec9364', '#ffc882'],
]
function Background({ t, period }: { t: number; period: number }) {
  const [sky, light, far, near] = seasons[period]
  const clock = period ? ((t - 5.3) * 120) ** 1.16 : 0
  const sunX = period ? 270 + 185 * wave(t * 0.34) : 138
  return (
    <>
      <defs>
        <linearGradient id="sky" x1="0" x2="0" y1="0" y2="1">
          <stop stopColor={sky} />
          <stop offset="1" stopColor={light} />
        </linearGradient>
        <pattern id="dots" width="6" height="6" patternUnits="userSpaceOnUse">
          <circle cx="2" cy="2" r=".88" fill={ink} />
        </pattern>
        <linearGradient id="floor" x1="0" x2="0" y1="0" y2="1">
          <stop stopColor="#fbc586" />
          <stop offset="1" stopColor="#ed8753" />
        </linearGradient>
      </defs>
      <rect x="-600" y="-200" width="1800" height="1050" fill="#ffe7bd" />
      <path d="M-500 45H1060" stroke="#ce8a57" strokeWidth="16" />
      <rect x="-480" y="77" width="1450" height="415" fill="url(#sky)" />
      <circle cx={sunX} cy={period ? 290 - 118 * wave(t * 0.54) : 290} r="60" fill="#fffaad" />
      <path d="M-400 360L20 291L91 349L242 251L302 304L341 280L470 357L701 250V489H-400" fill={near} />
      <g fill={far}>
        {Array.from({ length: 20 }, (_, i) => (
          <g key={i} transform={`translate(${i * 55 - 255} ${330 + 34 * Math.sin(9 * i)})`}>
            <path d="M0 158V12H12V0H48V158Z" />
            <path d="M12 32H42M12 48H42M12 64H42" stroke={near} strokeWidth="7" strokeDasharray="6 4" />
          </g>
        ))}
      </g>
      <path
        d="M-350 480l230 -402h42l-222 402M-90 480L140 78h60L-30 480M50 480L280 78h15L65 480M308 480L538 78h89L397 480"
        fill={milk}
        opacity=".25"
      />
      <path
        d="M-450 77H1000M-450 465H1000M-450 213H1000M25 80V465M225 80V465M513 80V465"
        stroke="#623a36"
        strokeWidth="10"
      />
      <path
        d="M-450 84H1000M-450 472H1000M-450 220H1000M32 87V467M232 87V467M520 87V467"
        stroke="#c57751"
        strokeWidth="5"
      />
      <rect x="-500" y="475" width="1600" height="145" fill="#ffc982" />
      <rect x="-500" y="491" width="1600" height="120" fill="url(#dots)" opacity=".17" />
      <path d="M-440 506H980M-440 538H980" stroke="#d34f26" strokeWidth="21" />
      <rect x="-500" y="603" width="1600" height="710" fill="url(#floor)" />
      <g stroke="#af583b" strokeWidth="2" opacity=".68">
        {[610, 656, 748, 887, 1090].map((y) => (
          <path key={y} d={`M-460 ${y}H1000`} />
        ))}
        {Array.from({ length: 16 }, (_, i) => (
          <path key={i} d={`M${(i - 8) * 85 + 270} 604l${(i - 8) * 260} 580`} />
        ))}
      </g>
      <path d="M-450 600H1000" stroke="#693b34" strokeWidth="13" />
      <path
        d="M53 606L-250 887H-115L156 606M290 606L62 960H104L323 606M391 606L265 970H475L489 606"
        fill={milk}
        opacity=".25"
      />
      <g transform="translate(129 301)" {...pen}>
        <circle r="46" cy="4" fill="#7a4030" />
        <circle r="46" fill={milk} />
        {Array.from({ length: 12 }, (_, i) => (
          <path key={i} d="M0 -39V-34" transform={`rotate(${30 * i})`} strokeWidth="2.5" />
        ))}
        <path d="M0 0V-23" transform={`rotate(${clock / 12 - 68})`} />
        <path d="M0 0V-31" transform={`rotate(${clock + 42})`} />
        <path d="M0 7V-36" stroke={red} strokeWidth="2" transform={`rotate(${t * 10 + clock * 3})`} />
        <circle r="3" fill={red} stroke={red} />
      </g>
      <g transform="translate(-52 468) scale(.68)">
        <path d="M-108 -25L-156 216M77 -25L125 216" stroke="#5c3e41" strokeWidth="18" />
        {[0, 1, 2].map((i) => (
          <g key={i} transform={`translate(-40 ${i * 79})`}>
            <Weight x={-49} y={0} />
            <Weight x={83} y={0} />
          </g>
        ))}
      </g>
    </>
  )
}
function Weather({ t, p }: { t: number; p: number }) {
  if (p < 2 || p > 4) return null
  return (
    <g>
      {Array.from({ length: p === 3 ? 84 : 21 }, (_, i) => {
        const x = ((i * 113 + t * 68) % 640) - 60 + 13 * wave(t + i * 4),
          y = ((i * 317 + t * (101 + (i % 5) * 17)) % 716) - 40
        return (
          <g key={i} transform={`translate(${x} ${y}) rotate(${i * 141 + t * 117})`}>
            {p === 3 ? (
              <circle r={1 + (i % 4)} fill="white" />
            ) : (
              <path
                d="M-13 1Q-5 -14 12 -3Q5 11 -13 1"
                stroke={p === 2 ? '#ab4720' : '#cd4755'}
                strokeWidth="1.5"
                fill={p === 2 ? '#ff8a19' : '#ffc5d1'}
              />
            )}
          </g>
        )
      })}
    </g>
  )
}
export function Room({ t }: { t: number }) {
  const period = t < 5.32 || t >= 12.32 ? 0 : t < 7.23 ? 1 : t < 9.04 ? 2 : t < 10.69 ? 3 : 4
  const start = [0, 5.32, 7.23, 9.04, 10.69][period]
  const age = t < 7.23 ? 0 : t < 9.04 ? 0.38 : t < 10.69 ? 0.7 : t < 20.46 ? 1 : 0
  const heroTalk =
    (t > 0.13 && t < 2.26 && !(t > 0.65 && t < 1)) ||
    (t >= 12.47 && t < 14.98 && !(t > 13.7 && t < 14.09))
  const broTalk =
    (t >= 2.65 && t < 3.81) ||
    (t >= 15.18 && t < 16.35) ||
    (t >= 17.13 && t < 19.83 && !(t > 18.7 && t < 19))
  const shock = t >= 16.46 && t < 20.45 ? 1 : 0
  const heroX = 144 - 87 * (1 - ease(t / 0.43)),
    heroY = 542
  const pose = t < 2.5 ? 'ask' : t >= 4.2 && t < 5.32 ? 'thumb' : t >= 21.46 ? 'phone' : 'wait'
  let x = 270,
    y = 480,
    z = 1
  if (t < 0.94) {
    z = 1 + 0.045 * ease(t)
    y = 470
  } else if (t < 2.5) {
    x = 161
    y = 511
    z = 1.9 + 0.12 * (t - 0.94)
  } else if (t < 4.2 || (t >= 15.06 && t < 16.46) || (t >= 17.06 && t < 20.02)) {
    x = 366
    y = 366
    z = t >= 19 ? 2.52 : 1.79 + 0.11 * wave(t * 0.29)
  } else if (t < 5.32 || (t >= 12.32 && t < 15.06) || (t >= 16.46 && t < 17.06) || t >= 20.02) {
    x = 166
    y = 528
    z = shock ? 2.72 : 1.86 + 0.15 * wave(t * 0.42)
  } else {
    z = 1.005 + 0.055 * ease((t - start) * 0.9)
    y = 482
  }
  const shake = shock ? 5 * wave(t * 19) : 0
  return (
    <g transform={`translate(${270 + shake} 480) scale(${z}) translate(${-x} ${-y})`}>
      <Background t={t} period={period} />
      <ellipse cx="368" cy="695" rx="163" ry="23" fill="#ad5333" opacity=".55" />
      <ellipse cx={heroX} cy="697" rx="118" ry="19" fill="#ad5333" opacity=".55" />
      <g transform="translate(370 430)">
        <Bro t={t} talk={broTalk} />
      </g>
      <g transform={`translate(${heroX} ${heroY})`}>
        <Mascot
          t={t}
          talk={heroTalk}
          age={age}
          pose={pose}
          fear={shock}
          walk={t < 0.43 ? wave(t * 3.5) : 0}
        />
        {pose === 'thumb' && (
          <path
            d={star}
            transform={`translate(133 -82) scale(${pop((t - 4.2) * 5) * 0.48})`}
            fill="white"
            stroke={ink}
            strokeWidth="3"
          />
        )}
        {t >= 20.46 && t < 21.51 && (
          <g transform={`translate(79 -113) scale(${pop((t - 20.46) * 4)})`} {...pen}>
            <path d="M-12 13C-12 0 -25 -1 -25 -20A25 25 0 0 1 25 -20C25 -1 12 0 12 13Z" fill={gold} />
            <path
              d="M-9 20H9M-6 26H6M0 -56V-65M35 -40l7 -6M-35 -40l-7 -6M34 -11l11 3M-34 -11l-11 3"
              fill="none"
            />
          </g>
        )}
      </g>
      {t >= 20.45 &&
        t < 20.99 &&
        Array.from({ length: 14 }, (_, i) => {
          const a = (t - 20.45) * 2
          return (
            <circle
              key={i}
              cx={153 + Math.sin(i * 2) * 169 * a}
              cy={532 + Math.cos(i * 2) * 148 * a}
              r={Math.max(0, 39 * (1 - a))}
              fill={milk}
              stroke={ink}
              strokeWidth="1.6"
            />
          )
        })}
      <Weather t={t} p={period} />
    </g>
  )
}

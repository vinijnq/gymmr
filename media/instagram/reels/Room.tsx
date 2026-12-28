import { Bro, Mascot, Weight } from './Art'
import { ink, milk, wave, ramp, ease } from './desenho'
import { Window, Drift, season } from './Janela'
import { cold, Light, fatigue } from './Espera'
import mouths from './bocas.json'
function Background({ t, period }: { t: number; period: number }) {
  return (
    <>
      <defs>
        <pattern id="dots" width="6" height="6" patternUnits="userSpaceOnUse">
          <circle cx="2" cy="2" r=".88" fill={ink} />
        </pattern>
        <linearGradient id="floor" x1="0" x2="0" y1="0" y2="1">
          <stop stopColor="#fbc586" />
          <stop offset="1" stopColor="#ed8753" />
        </linearGradient>
      </defs>
      <rect x="-600" y="-200" width="1800" height="1050" fill="#ffe7bd" />
      <Window t={t} p={period} />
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
        opacity={period === 3 ? 0 : 0.22}
        transform={`translate(${period === 1 ? 200 - 185 * (t - 5.32) : 0} 0)`}
      />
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
export function Room({ t }: { t: number }) {
  const period = season(t)
  const frame = Math.round(t * 30)
  const age =
    (0.37 * ramp(t, 6.92, 7.83) + 0.36 * ramp(t, 8.45, 9.23) + 0.27 * ramp(t, 10.29, 11.28)) *
    (1 - ease(ramp(t, 21.33, 21.67)))
  const heroTalk = mouths[0][frame] / 100
  const broTalk = mouths[1][frame] / 100
  const surprise = ease(ramp(t, 16.13, 16.4)) * (1 - ramp(t, 16.92, 17.49))
  const shock = surprise + ease(ramp(t, 19.88, 20.11)) * (1 - ramp(t, 20.23, 20.52))
  const heroX = 144 - 118 * (1 - ease(t / 0.66)) + cold(t) * wave(t * 8) * 3
  const heroY = 542 + fatigue(t) * 8 + 3 * cold(t) * wave(7 * t)
  const pose = t < 2.38 ? 'ask' : t >= 4.11 && t < 5.32 ? 'thumb' : t >= 21.45 ? 'phone' : 'wait'
  let x = 270,
    y = 480,
    z = 1
  // Cut on eye-lines. The wide shot holds across the seasons as daylight moves.
  if (t < 0.86) {
    z = 1 + 0.046 * ease(t)
    y = 470
  } else if (t < 2.38) {
    x = 162
    y = 586
    z = 1.8 + 0.13 * ease((t - 0.86) / 1.48)
  } else if (
    t < 4.11 ||
    (t >= 15.05 && t < 16.16) ||
    (t >= 16.46 && t < 17.61) ||
    (t >= 17.97 && t < 20.01)
  ) {
    x = 366
    y = 361
    z = t >= 18.98 ? 2.34 : t >= 17.97 ? 1.97 : 1.76 + 0.055 * ease(t - (t < 4.11 ? 2.38 : 15.05))
  } else if (
    t < 5.32 ||
    (t >= 12.32 && t < 15.05) ||
    (t >= 16.16 && t < 16.46) ||
    (t >= 17.61 && t < 17.97) ||
    t >= 20.01
  ) {
    x = 164
    y = t >= 16.16 ? 600 : 586
    z =
      t < 5.32
        ? 1.75
        : t < 15.05
          ? 1.81 + 0.1 * ease((t - 12.32) / 2)
          : t < 17.97
            ? 2.29
            : t < 21.43
              ? 2.22
              : 1.99
  } else {
    const u = ramp(t, 5.32, 12.32)
    x = 270 - 30 * u
    y = 480 + 12 * u
    z = 1 + 0.18 * u * u
  }
  return (
    <g transform={`translate(270 480) scale(${z}) translate(${-x} ${-y})`}>
      <Background t={t} period={period} />
      <Drift t={t} p={period} front={false} />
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
          walk={t < 0.66 ? wave(t * 3) * ramp(0.66 - t, 0, 0.2) : 0}
          look={
            1 -
            2.1 * ramp(t, 17.61, 17.68) * (1 - ramp(t, 17.89, 17.97)) -
            1.3 * ramp(t, 20.06, 20.44) * (1 - ramp(t, 21.18, 21.42))
          }
        />
      </g>
      <Light t={t} p={period} />
      <Drift t={t} p={period} front />
    </g>
  )
}

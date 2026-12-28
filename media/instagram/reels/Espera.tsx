import { ink, red, milk, wave, ramp, ease, pen } from './desenho'

export const warm = (t: number) => ramp(t, 5.32, 5.83) * (1 - ramp(t, 6.86, 7.22))
export const cold = (t: number) => ramp(t, 9.04, 9.25) * (1 - ramp(t, 10.47, 10.69))
export const fatigue = (t: number) => ramp(t, 5.4, 7.9) * (1 - ramp(t, 12, 12.66))

// A sparrow finds a new perch, then takes off as the mascot starts speaking.
export function Sparrow({ t }: { t: number }) {
  if (t < 10.72 || t > 13.39) return null
  const land = ease(ramp(t, 10.72, 11.44))
  const fly = ramp(t, 12.34, 13.32) ** 1.55
  const x = -270 * (1 - land) + 12 + 119 * fly,
    y = -84 - (1 - land) * 115 - 6 * Math.sin(Math.PI * land) - 294 * fly
  const flap = wave(t * 7)
  const settled = land === 1 && fly === 0
  const peck = t >= 11.52 && t < 12.04 ? Math.sin(((t - 11.52) * Math.PI) / 0.26) ** 4 : 0
  return (
    <g
      transform={`translate(${x} ${y}) scale(.8) rotate(${peck * 26 - 38 * fly})`}
      {...pen}
      strokeWidth="3"
    >
      <path d="M-3 -12L-5 -1H2 M9 -12V-1H16" fill="none" />
      <path fill="#b96d32" d="M-14 -15L-42 -30L-35 -17L-10 -10Z" />
      <path fill="#ffcb57" d="M-30 -29Q-9 -28 0 -41C12 -59 35 -47 28 -27Q23 1 1 -5Q-22 -7 -30 -29" />
      <path fill="#fff5d6" stroke="none" d="M-11 -12Q-4 -27 25 -25Q15 3 -11 -12" />
      <circle cx={18} cy={-36} r={3.6} fill={ink} stroke="none" />
      <path d="M28 -36L40 -31L27 -28Z" fill={red} />
      <path
        d="M3 -27Q-8 -35 -28 -24Q-22 -13 -8 -14Q4 -14 3 -27Z"
        fill="#be652d"
        transform={`rotate(${settled ? 0 : 36 + 52 * flap} 2 -24)`}
      />
    </g>
  )
}
export function Reactions({ t }: { t: number }) {
  if (t >= 5.5 && t < 7.22) {
    const k = ((t - 5.5) * 1.6) % 1
    return (
      <g opacity={warm(t)}>
        <path
          d="M-6 0Q-17 22 0 20Q14 20 5 4L0 -9Z"
          fill="#8ed8ee"
          stroke={ink}
          strokeWidth="3"
          transform={`translate(${-14 - 6 * k} ${-24 + 66 * k}) scale(${0.46 + 0.37 * k})`}
        />
      </g>
    )
  }
  if (t >= 7.23 && t < 9.04)
    return (
      <g transform={`translate(-28 -93) rotate(${wave(t * 2) * 12 + 12})`}>
        <path d="M-22 -6Q8 -31 31 -1Q3 14 -22 -6" stroke="#693027" strokeWidth="2.4" fill="#ee8728" />
        <path d="M-29 -5L21 -6" stroke="#783829" strokeWidth="2.4" />
      </g>
    )
  if (t >= 9.04 && t < 10.69)
    return (
      <>
        <g {...pen} strokeWidth="3">
          <path d="M-70 -63Q-73 -110 -20 -116Q39 -121 68 -72L31 -69L8 -56L-68 -54" fill="#107990" />
          <circle cx="-19" cy="-120" r="14" fill={milk} />
          <path
            d="M-59 -80Q-53 -97 -41 -100M-31 -79L-27 -102M-2 -80L-6 -100M29 -83L15 -98"
            stroke="#5ac1bc"
            fill="none"
            strokeWidth="5"
          />
          <rect x="-76" y="-78" rx="9" width="149" height="24" fill="#42b5b9" transform="rotate(-5)" />
        </g>
        {[-1, 1].map((i) => (
          <path
            key={i}
            transform={`scale(${i} 1) translate(${88 + wave(t * 8) * 3} 0)`}
            d="M-2 -42L4 -32L0 -25L7 -11"
            fill="none"
            stroke={ink}
            strokeWidth="3.5"
            strokeLinecap="round"
          />
        ))}
      </>
    )
  return <Sparrow t={t} />
}
export function Light({ p, t }: { p: number; t: number }) {
  const color = ['#000000', '#ff6226', '#49344e', '#151947', '#ff9e7d'][p]
  const opacity = [0, 0.14, 0.14, 0.38, 0.07][p]
  const frame = t - 5.32
  return (
    <g>
      <rect x="-300" width="1200" height="1160" y="-60" fill={color} opacity={opacity} />
      {p === 1 && (
        <path
          d="M-170 0H-104L498 960H-46Z"
          transform={`translate(${420 - frame * 371} 0)`}
          fill="#ffe497"
          opacity=".18"
        />
      )}
      {p === 3 && (
        <>
          <defs>
            <radialGradient id="phoneLight">
              <stop stopColor="#b5edff" stopOpacity=".48" />
              <stop offset="1" stopColor="#b5edff" stopOpacity="0" />
            </radialGradient>
          </defs>
          <ellipse cx={345} cy={377} rx={118} ry={152} fill="url(#phoneLight)" />
        </>
      )}
    </g>
  )
}

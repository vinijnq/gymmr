import { wave, red, ink, gold, milk, ramp, ease } from '../desenho'
import { Foot, PhoneGlove, RestingGlove } from '../Art'
import { line, seq } from './Noite'
import boca from './bocas.json'

export const talk = (t: number, id = 0) => boca[id][Math.min(Math.round(t * 30), 899)] / 100 || 0
export function Pot() {
  return (
    <g {...line}>
      <path
        d="M-69-78H69V-62Q84-53 84-31V80Q82 95 0 95T-84 80V-31Q-84-53-69-62Z"
        fill="url(#lid)"
      />
      <rect x="-80" width="160" y="-95" height="39" fill="url(#lid)" rx="8" />
      {seq(17).map((i) => (
        <path key={i} d={`M${-71 + i * 9} -88v23`} stroke="#615775" strokeWidth="3" />
      ))}
      <path d="M-83-35Q0-21 83-35V69Q0 88-83 69Z" stroke="none" fill="#f34522" />
      <path d="M-83-35L-55-29L-78 66H-84ZM84 29L29 76L81 69Z" fill="#a21e3c" stroke="none" />
      <path d="M-64-26L-64 70" stroke="white" opacity=".13" strokeWidth="12" />
      <g textAnchor="middle" transform="rotate(-6)" strokeWidth="5" paintOrder="stroke">
        <text y="2" fontSize="26" fill="#ffe030">
          PRÉ-TREINO
        </text>
        <path d="M-68 14H67L62 21L67 29L62 38L66 47H-68L-64 37L-70 26Z" fill={milk} stroke="none" />
        <text y="38" fontSize="19" fill={ink} stroke="none">
          EU + LÉO
        </text>
      </g>
      <path d="M-43 58H40" stroke="#ff9c47" strokeWidth="4" />
    </g>
  )
}
function Tear({ t, side }: { t: number; side: number }) {
  const g = (Math.max(0, t - 5.61 + side * 0.21) * 0.74) % 1
  const a = Math.min(1, g * 4) * (1 - ramp(g, 0.8, 1))
  return (
    <g transform={`translate(${side * 5} ${11 + 79 * g * g}) scale(${a})`}>
      <path d="M0-10Q-11 4-4 7Q7 11 5 2Z" fill="#72e2ff" stroke="#14304a" strokeWidth="1.4" />
      <ellipse rx="2" ry="3" fill="white" cx="-2" />
    </g>
  )
}
export function Face({ t, happy = false }: { t: number; happy?: boolean }) {
  const sad = happy ? 0 : ramp(t, 4.74, 6.32) * (1 - ramp(t, 22.38, 23.12))
  const strong = !happy && t >= 23.32
  const panic = !happy && ((t >= 5.61 && t < 8) || (t >= 22.3 && t < 23.31))
  const blink =
    !happy &&
    [1.76, 3.47, 5.7, 8.73, 15.64, 17.8, 20.61, 22.81, 24.93].some(
      (time) => Math.abs(time - t) < 0.062,
    )
  const v = happy ? 0 : talk(t)
  const eyes = happy ? 0 : 3 * wave(t * 0.37)
  return (
    <>
      <path
        d="M-68 71 V4H-34V-35H12V-82H69V71Z"
        fill="url(#body)"
        stroke="#100e19"
        strokeWidth="3"
      />
      <path d="M13-80H67V66" stroke="#ffb25c" strokeWidth="2" fill="none" />
      <path d="M-68 70V4H-33V-35" stroke="#77cff8" strokeWidth="2" fill="none" />
      <path d="M-57-94H1V-47H-57Z" fill={red} stroke="#170e21" strokeWidth="2" />
      <path d="M-55-92H-1V-74L-55-63Z" fill="#ff6938" />
      <path d="M-58 40Q-6 70 71 24V72H-58Z" fill="url(#dots2)" />
      <g transform={`translate(${21 + eyes} ${-3 + sad * 4})`}>
        {[-1, 1].map((s) => (
          <g key={s} transform={`translate(${s * 14} 0)`}>
            {happy || blink ? (
              <path
                d="M-9 2Q0-13 9 2"
                fill="none"
                stroke={milk}
                strokeWidth="4.6"
                strokeLinecap="round"
              />
            ) : (
              <>
                <ellipse
                  rx={panic ? 10.5 : 8.6}
                  ry={strong ? 13 : 18 + 4 * Number(panic)}
                  fill="white"
                />
                {panic && <ellipse rx="3.2" ry="7" cy="3" cx="2" fill={ink} />}
                {sad > 0.65 && <path d="M-8 11Q0 8 8 11Q0 24-8 11" fill="#69deff" />}
              </>
            )}
            {!happy && (
              <path
                d={`M${-s * 9} ${-24 - 7 * sad + 10 * Number(strong)}L${s * 8} ${-24 + 5 * sad - 2 * Number(strong) + (t < 5 && s === 1 ? -7 : 0)}`}
                stroke={milk}
                strokeWidth="4"
                strokeLinecap="round"
              />
            )}
            {sad > 0.75 && <Tear t={t} side={s} />}
          </g>
        ))}
        {v > 0.087 ? (
          <g>
            <ellipse
              cy="35"
              rx={8 + 10 * v}
              ry={2 + 12 * v}
              fill="#631e32"
              stroke={milk}
              strokeWidth="2"
            />
            <ellipse cy={36 + 5 * v} rx={4 + 6 * v} ry={1 + 3 * v} fill="#ff786e" />
          </g>
        ) : (
          <path
            d={`M-20 32Q0 ${happy ? 67 : strong ? 34 : 51 - 41 * Math.sqrt(sad) + 2 * wave(t * 5)} 20 31`}
            stroke={milk}
            strokeWidth="5"
            strokeLinecap="round"
            fill="none"
          />
        )}
      </g>
    </>
  )
}
export function Star({ t }: { t: number }) {
  const hugs = t >= 18.2
  const sad = ramp(t, 4.9, 6.4) * (1 - ramp(t, 22, 23.4))
  const bounce = 2 * wave(t * 0.8) - talk(t) * 4 + sad * 7 - (t >= 23.6 ? 6 : 0)
  const tip = 3 * wave(t * 0.42) + sad * 8 - 11 * ramp(t, 5.73, 6.4) * (1 - ramp(t, 7.4, 7.8))
  const py = 10 + wave(t * 0.58) * 5 + sad * 17 - 18 * ease(ramp(t, 0, 1.4))
  const px = 102 + wave(t * 0.61) * 3
  const kick = wave(t * 0.71) * (1 - sad) * 8
  return (
    <g>
      <path
        d={`M-23 44Q-53 65 -42 ${112 + kick}M27 46Q56 68 54 ${111 - kick}`}
        stroke={ink}
        strokeWidth="19"
        fill="none"
      />
      <Foot x={-48} y={118 + kick} angle={-6 - kick} />
      <Foot x={49} y={116 - kick} angle={-10 + kick} />
      {hugs && (
        <path
          d={`M-52 39Q-125 61-63 ${106 + bounce}M59 42Q104 87 19 ${99 + bounce}`}
          stroke="#100d1b"
          strokeWidth="17"
          fill="none"
        />
      )}
      {!hugs && (
        <path
          d={`M-58 25Q-109 16-89 64M62 36Q91 67 ${px} ${py + 8}`}
          fill="none"
          stroke="#0c0a15"
          strokeWidth="16"
        />
      )}
      <g transform={`translate(0 ${bounce}) rotate(${tip} 0 53)`}>
        <Face t={t} />
      </g>
      {hugs ? (
        <g transform={`translate(-22 ${104 + bounce}) rotate(${-6 + wave(t) * 2})`}>
          <g transform="scale(.56)">
            <Pot />
          </g>
          {[-1, 1].map((s) => (
            <g key={s} transform={`scale(${s} 1)`}>
              <g transform="translate(41 -2) rotate(80) scale(.86)">
                <RestingGlove x={0} y={0} />
              </g>
            </g>
          ))}
        </g>
      ) : (
        <>
          <RestingGlove x={-88} y={63} />
          <g transform={`translate(${px} ${py}) rotate(${-6 + wave(t * 0.34) * 4})`}>
            <PhoneGlove />
          </g>
          <ellipse cx="73" cy={py - 32} rx="63" ry="74" fill="url(#blue)" opacity=".23" />
        </>
      )}
    </g>
  )
}
export function Leo({ t, smile = false }: { t: number; smile?: boolean }) {
  const voice = smile ? 0 : talk(t, 1)
  const glance = smile ? 0 : -6 + 7 * ramp(t, 21.94, 22.36)
  const tilt = smile ? 7 : -7 + 4 * wave(t * 0.39) + voice * 4
  const blink = !smile && t > 22.28 && t < 22.43
  return (
    <g {...line}>
      <path
        d="M-155 254L-137 106Q-135 65-42 56V5H40V52Q123 51 135 100L161 254Z"
        fill="url(#skin)"
      />
      <path d="M-39 12H37L43 57Q17 98-40 65Z" fill="#963b3b" stroke="none" />
      <path
        d="M-120 254L-91 167Q-68 105-93 65L-39 47Q-47 110 33 88Q56 81 43 51L82 56Q50 148 115 167L132 254Z"
        fill="#1b6971"
      />
      <path d="M-85 63Q-62 130-112 179M-47 54Q-52 105 14 99T53 57" fill="none" stroke="#71cebd" />
      <path d="M-96 181L102 120L115 168L-111 226Z" stroke="none" fill="#113b55" />
      <path d="M-10 126H8V142H-9Z" fill={red} stroke="none" />
      <g transform={`translate(0 ${voice * 5 + wave(t * 0.5) * 2}) rotate(${tilt})`}>
        <path d="M-79-60Q-83-131 7-119T77-35L63 13Q48 60-20 50Q-71 46-79-60" fill="url(#skin)" />
        <path d="M51-62Q69 3 22 39L46 34L72-9Z" fill="#a74038" stroke="none" />
        <path d="M54-40Q85-71 93-43Q99-17 64-9" fill="#df814d" />
        <circle cx="79" cy="-15" r="6" fill={gold} />
        <path
          d="M-81-67Q-119-91-82-111Q-70-144-49-128Q23-157 64-119Q96-125 90-96Q119-70 64-34L52-72Z"
          fill={ink}
        />
        <path d="M-90-79C-99-192 89-183 91-87L134-72L92-58L75-69Q8-92-90-68Z" fill="#ef5430" />
        <path d="M-89-98Q-12-120 84-92L85-70Q21-90-89-71Z" fill="#bb3428" />
        <path d="M-55-78Q-36-123-6-83Z" fill={ink} />
        <path d="M-43-127Q4-159 49-125" stroke="#ff9156" fill="none" />
        {[-1, 1].map((s) => (
          <g key={s} transform={`translate(${-16 + 35 * s} -36)`}>
            <path
              d={`M-22 ${-19 - s * 5}Q-6 ${-22 - s * 4 - voice * 5} 16 -20`}
              fill="none"
              strokeWidth="9"
            />
            {blink || smile ? (
              <path d="M-16 3Q0-11 15 2" fill="none" />
            ) : (
              <>
                <path d="M-18-7H17Q20 13 0 13T-18-7" fill="#fff5e3" />
                <ellipse cx={glance} cy="1" rx="6" ry="10" fill="#160e23" />
              </>
            )}
          </g>
        ))}
        <path d="M-19-36L-28-13L-14-10" fill="#aa493c" />
        <path
          d="M-69-10Q-58 22-46 14Q-15-7 13 14Q39 24 61-14Q59 58-3 58Q-61 58-69-10Z"
          fill="#292034"
        />
        <path
          d={
            smile
              ? 'M-38 13Q-14 25 19 10Q8 49-28 34Z'
              : `M-33 17Q-11 ${13 - voice * 9} 11 15Q-11 ${17 + voice * 39} -33 17Z`
          }
          fill={smile ? 'white' : '#f47475'}
          stroke="#110d17"
          strokeWidth="3"
        />
      </g>
    </g>
  )
}

import { ink, milk, red, pen, ramp, ease, wave } from '../desenho'
import { Foot, PhoneGlove, RestingGlove } from '../Art'
import boca from './bocas.json'
export const talk = (t: number, person = 0) =>
  (boca[person][Math.max(0, Math.round(t * 30))] || 0) / 100
const arc = (t: number, a: number, b: number, d = 0.21) =>
  ease(ramp(t, a, a + d)) * (1 - ease(ramp(t, b, b + d)))
export function Mascote({ t }: { t: number }) {
  const v = t >= 34 ? 0 : talk(t)
  const mad = arc(t, 18.2, 21.35) + arc(t, 22.91, 27.46)
  const shock = arc(t, -1, 0.46) + arc(t, 8.45, 17.43) + arc(t, 33.53, 36)
  const cool = arc(t, 3.6, 6.1)
  const sad = arc(t, 27.49, 33.49, 0.55)
  const blink = [
    0.7, 1.9, 3.85, 5.29, 7.6, 13.87, 16.25, 18.59, 22.42, 25.49, 27.91, 29.36, 31.25, 32.78,
  ].some((k) => Math.abs(t - k) < 0.061)
  const take = ease(ramp(t, 7.74, 8.61))
  const shiver = shock * wave(t * 8.4) * 1.33
  const turn = 3.8 * wave(t * 0.53) + cool * -8 + mad * 7 + sad * 11 - shock * 8 + v * 3
  const dy = 2 * wave(t * 0.74) + sad * 17 - mad * (7 + 6 * v) - v * 5 + shiver
  const look = 4 * wave(0.44 * t) + 4 * mad - 5 * shock
  const px = 100 - 14 * sad + wave(0.48 * t) * 3,
    py = 13 + wave(0.62 * t) * 6 + sad * 66 + cool * 39 - take * 17 + mad * 14 + shiver
  const gest = arc(t, 4.45, 5.91) + arc(t, 17.54, 20.98) + arc(t, 22.89, 27.41)
  const ask = arc(t, 29, 31.94)
  const ax = -89 - gest * 13 + sad * 9,
    ay = 59 - gest * 88 - ask * 38 + dy * 0.5
  return (
    <g>
      <path
        d={`M-24 42Q-64 67-42 119M28 49Q53 78 48 120`}
        fill="none"
        stroke={ink}
        strokeWidth="20"
      />
      <Foot x={-44} y={125} angle={-5 + mad * 3} />
      <Foot x={43} y={125} angle={-5} />
      <path
        d={`M-48 ${26 + dy}Q-102 ${29 + dy + 14 * gest} ${ax} ${ay}M50 ${18 + dy}Q96 ${74 + 14 * sad} ${px} ${py}`}
        fill="none"
        stroke="#100d19"
        strokeWidth="16"
      />
      <g transform={`translate(${shiver} ${dy}) rotate(${turn} 0 55)`}>
        <path
          d="M-68 71V4H-34V-35H12V-82H69V71Z"
          fill="url(#body)"
          stroke="#100c18"
          strokeWidth="3"
        />
        <path d="M-66 65V5H-33V-33H13V-80H67" fill="none" stroke="#ffb374" strokeWidth="2" />
        <path d="M-65 45Q-4 69 67 33V70H-66Z" fill="url(#pontos)" opacity=".95" />
        <g
          transform={`translate(0 ${-4 * wave(t * 0.71) - 10 * shock - 5 * mad}) rotate(${-6 * shock} -21 -68)`}
        >
          <path d="M-57-94H1V-47H-57Z" fill={red} stroke="#211324" strokeWidth="3" />
          <path d="M-55-92H-1V-76L-55-60Z" fill="#ff7236" />
        </g>
        <g transform={`translate(${18 + look} ${-1 + sad * 4})`}>
          {[-1, 1].map((j) => (
            <g key={j} transform={`translate(${j * 14} 0)`}>
              {blink || cool > 0.76 ? (
                <path
                  d={cool > 0.76 ? 'M-8 0Q-1-10 9 1' : 'M-9 1H10'}
                  fill="none"
                  stroke={milk}
                  strokeWidth="4.4"
                  strokeLinecap="round"
                />
              ) : (
                <>
                  <ellipse
                    rx={9 + shock * 2}
                    ry={17 + 6 * shock - 3 * mad - 6 * sad}
                    fill="white"
                  />
                  {shock + mad > 0 && (
                    <ellipse
                      cx={2 * wave(0.63 * t)}
                      cy={2 * wave(0.35 * t)}
                      rx={3 * (shock + mad)}
                      ry={5 * (shock + mad)}
                      fill="#171320"
                    />
                  )}
                  {sad > 0.45 && <path d="M-8 5Q0 2 8 5Q0 16-8 5" fill="#74e6ff" />}
                </>
              )}
              <path
                d={`M${-j * 10} ${-24 + 10 * mad - 7 * sad - 8 * shock} L${8 * j} ${-25 - 3 * mad + 7 * sad - 3 * shock + (j === 1 ? 5 * wave(0.48 * t) : 0)}`}
                fill="none"
                stroke={milk}
                strokeWidth="4.3"
                strokeLinecap="round"
              />
            </g>
          ))}
          {v > 0.082 || (shock > 0.62 && t < 33) ? (
            <g>
              <ellipse
                cy="34"
                rx={7 + v * 12 + mad * 2}
                ry={3 + 14 * v + 8 * shock}
                fill="#521c33"
                stroke={milk}
                strokeWidth="2.5"
              />
              <ellipse
                cy={35 + 7 * v + 4 * shock}
                rx={4 + 7 * v}
                ry={1 + 4 * v + 3 * shock}
                fill="#ff715e"
              />
              {mad > 0.18 && (
                <path
                  d={`M${-6 - v * 7} ${32 - 10 * v}Q0 ${24 - 18 * v} ${6 + v * 7} ${32 - 10 * v}Z`}
                  fill="white"
                />
              )}
            </g>
          ) : (
            <path
              d={`M-18 32Q0 ${32 + 31 * cool - 17 * sad - 11 * mad} 17 ${32 - 4 * cool}`}
              stroke={milk}
              strokeWidth="4.4"
              strokeLinecap="round"
              fill="none"
            />
          )}
          {sad > 0.7 && (
            <g transform={`translate(-18 ${10 + 61 * (((t - 28.02) * 0.7) % 1) ** 2})`}>
              <path d="M0-8Q-12 8 0 7Q10 8 0-8Z" fill="#6cdaff" />
              <circle cx="-2" cy="2" r="2" fill="white" />
            </g>
          )}
        </g>
      </g>
      <g transform={`translate(${ax} ${ay}) rotate(${-15 + 151 * gest + 48 * ask})`} {...pen}>
        {gest > 0.23 || ask > 0.21 ? (
          <g fill="white">
            <rect x="-11" y="-21" width="22" height="9" rx="4" />
            <path d="M-13-10Q-24 0-19 14Q-15 20-9 13L-5 9L0 25Q4 31 9 26Q15 24 15 16Q23 16 21 4Q21-13 9-14L-8-14Z" />
            <path d="M9 25L6 10M15 17L14 7M-6 9L-2 5" fill="none" strokeWidth="3" />
          </g>
        ) : (
          <RestingGlove x={0} y={0} />
        )}
      </g>
      <g transform={`translate(${px} ${py}) rotate(${wave(t * 0.73) * 4 + sad * 19 + 4 * mad})`}>
        <PhoneGlove />
      </g>
      <circle cx={px - 40} cy={py - 22} r="66" fill="url(#azul)" opacity={0.14 + 0.12 * shock} />
    </g>
  )
}

import { wave, gold, pen } from '../desenho'

export const seq = (n: number) => Array.from({ length: n }, (_, i) => i)
export const line = { ...pen, stroke: '#140f22', strokeWidth: 5 }
export const small = 'Mona Sans Variable'
export function Palette() {
  return (
    <defs>
      {Object.entries({
        night: ['#122049', '#3d5487', '#de816a'],
        dawn: ['#7b5596', '#ff8758', '#ffcf77'],
        couch: ['#12616a', '#153449'],
        skin: ['#df854b', '#ba5146'],
        wall: ['#164a5a', '#15122f'],
        body: ['#252638', '#090813'],
        lid: ['#49435b', '#181729'],
        floor: ['#986257', '#462638'],
        peach: ['#ffe8ab', '#ff7751'],
      }).map(([id, stops]) => (
        <linearGradient key={id} id={id} x2="0%" y2="100%">
          {stops.map((color, i) => (
            <stop key={color} offset={i / (stops.length - 1)} stopColor={color} />
          ))}
        </linearGradient>
      ))}
      {Object.entries({
        amber: '#ffb443',
        white: '#fff9d2',
        sun: '#ff8e39',
        blue: '#73e3ff',
        shade: '#130720',
      }).map(([id, c]) => (
        <radialGradient key={id} id={id}>
          <stop stopColor={c} />
          <stop offset="1" stopColor={c} stopOpacity={0} />
        </radialGradient>
      ))}
      <pattern id="dots2" width="5" height="5" patternUnits="userSpaceOnUse">
        <circle cx="1.7" cy="1.7" r="1.15" fill="#16072a" opacity=".42" />
      </pattern>
      <pattern id="fabric" width="29" height="29" patternUnits="userSpaceOnUse">
        <path d="M15 1L28 14L15 28L1 14Z" stroke="#ffa052" strokeWidth="3" fill="none" />
      </pattern>
      <radialGradient id="edges">
        <stop offset=".53" stopColor="#190d33" stopOpacity="0" />
        <stop offset="1" stopColor="#090217" stopOpacity=".5" />
      </radialGradient>
    </defs>
  )
}
export function Skyline({ t, day = false }: { t: number; day?: boolean }) {
  return (
    <g>
      <rect x="-150" y="-240" width="880" height="970" fill={day ? 'url(#dawn)' : 'url(#night)'} />
      <g transform={`translate(373 ${day ? 285 - 12 * t : 155})`}>
        <circle r="170" fill="url(#white)" opacity=".35" />
        <circle r={day ? 89 : 41} fill="#ffefb2" />
        <path
          d="M-200 24q52-3 57-18q18-22 49-2q12-6 25 7l32 4l83 10zM-12 -28h186q-34-3-56-18q-13-8-30-1q-16-22-50 1Z"
          fill="#fdecdb"
          opacity=".37"
          transform={`translate(${wave(t * 0.03) * 38} 0)`}
        />
      </g>
      {[0, 1].map((k) => (
        <g key={k} transform={`translate(${day ? -t * (k + 1) * 18 : 0} 0)`}>
          {seq(13).map((i) => {
            const y = 203 + Math.sin(i * 7.94 + k) * 63 + 125 * k + Number(day) * 137
            return (
              <g key={i} transform={`translate(${-130 + i * 70 + k * 20} ${y})`}>
                <path
                  d="M0 445V0H18V-16H41V0H72V445M32-16V-55"
                  fill={day ? ['#c35857', '#623254'][k] : ['#343364', '#191e45'][k]}
                  stroke={day ? '#884253' : '#27254c'}
                  strokeWidth="3"
                />
                <circle cy="-55" cx="32" r="2" fill="#ff774d" />
                {seq(18).map((j) => (
                  <rect
                    key={j}
                    x={10 + (j % 3) * 20}
                    y={9 + Math.floor(j / 3) * 24}
                    width="10"
                    height="13"
                    fill={(j * 17 + i * 31 + k) % 5 < 2 ? '#ffd79b' : '#947abd'}
                    opacity={0.22 + ((j * 17 + i * 31) % 9) * 0.067}
                  />
                ))}
              </g>
            )
          })}
        </g>
      ))}
    </g>
  )
}

function Rain({ t }: { t: number }) {
  return (
    <g strokeLinecap="round">
      {seq(80).map((i) => {
        const slow = i % 4 === 0
        const p = (i * 169 + t * (slow ? 28 : 510 + (i % 6) * 46)) % 745
        return (
          <path
            key={i}
            d={`M${((i * 73 + 51) % 716) - p * (slow ? 0.008 : 0.23)} ${p - 90}l${slow ? 0 : -6} ${slow ? 6 : 26}`}
            stroke="#b3eeff"
            strokeWidth={slow ? 3 : 1.8}
            opacity={0.16 + (i % 5) * 0.072}
          />
        )
      })}
    </g>
  )
}
function Plant() {
  return (
    <g {...line}>
      {seq(7).map((i) => (
        <g key={i} transform={`rotate(${(i - 3) * 21}) scale(${0.65 + ((i * 13) % 5) / 9})`}>
          <path d="M0 0Q-70-71 0-135Q57-91 0 0" fill={i % 2 ? '#218277' : '#145864'} />
          <path d="M0 0V-104M0-48L-23-73M0-73L17-87" stroke="#47aca2" strokeWidth="3" />
        </g>
      ))}
      <path d="M-47-10H47L34 69H-34Z" fill="#c96048" />
      <rect x="-52" y="-16" width="104" height="24" rx="5" fill="#f79054" />
    </g>
  )
}
export function House({ t }: { t: number }) {
  return (
    <>
      <Skyline t={t} />
      <Rain t={t} />
      <path d="M-40 100L230-11L-40 500ZM310 0L95 522H181L366 0Z" fill="#b9eeff" opacity=".07" />
      <g {...line} fill="#30233f">
        <path d="M130-100V460H109V-100M325-100V460H309V-100M-60 81H640V104H-60Z" />
        <path d="M-60 430H680V930H-60Z" fill="url(#wall)" />
        <rect x="-50" y="406" width="740" height="27" fill="#704058" />
        <path
          d="M-40 -20H110Q101 195 49 334L81 470H-40ZM580 -30H430Q469 232 531 323L481 483H580Z"
          fill="#742f53"
        />
        <path
          d="M39-25L14 277M70-25L43 170M488-10L512 190M513-12L540 118"
          stroke="#ae4563"
          strokeWidth="11"
        />
        <g transform="translate(33 385) scale(.73)">
          <Plant />
        </g>
        <g transform="translate(465 259)">
          <ellipse rx="230" ry="260" fill="url(#amber)" stroke="none" opacity=".75" />
          <path d="M0 24V357" stroke="#462135" strokeWidth="16" />
          <path d="M0 24V343" stroke="#c87546" strokeWidth="5" />
          <path d="M-93 51L-53-73Q-5-82 53-73L91 51Z" fill="url(#peach)" />
          <path
            d="M-71 47L-41-71M-31 43L-18-72M17 44L11-72M58 44L37-72"
            stroke="#f29b4d"
            strokeWidth="3"
          />
          <ellipse cy="52" rx="92" ry="13" fill="#ffef9d" />
          <circle r="135" cy="55" fill="url(#amber)" opacity=".59" stroke="none" />
          <path d="M46 65v61" strokeWidth="2" />
          <circle cx="46" cy="125" r="5" fill={gold} />
        </g>
        <path
          d="M-80 450Q-82 413-25 409Q184 398 376 413Q420 417 425 474L463 816H-60Z"
          fill="url(#couch)"
        />
        <path
          d="M-44 424Q208 401 391 427M196 423L198 607"
          fill="none"
          stroke="#388e8c"
          strokeWidth="7"
        />
        <path d="M-70 471Q39 401 129 466Q87 540 116 618H-50Z" fill="#ab403f" />
        <path d="M-70 471Q39 401 129 466Q87 540 116 618H-50Z" fill="url(#fabric)" />
        <rect x="-70" y="594" rx="52" width="541" height="141" fill="#1b6572" />
        <path d="M-40 657Q142 626 464 657V840H-40" fill="url(#couch)" />
        <path d="M376 758V567Q360 503 431 496Q516 493 507 581V793" fill="url(#couch)" />
        <path d="M376 578Q419 547 504 570M-40 724H377" fill="none" stroke="#133048" />
      </g>
      <path d="M-50 782L581 720V1100H-50Z" fill="url(#floor)" {...pen} />
      <path d="M-50 797L581 735" stroke="#d7855c" strokeWidth="7" />
      <ellipse cx="456" cy="374" rx="241" ry="226" fill="url(#amber)" opacity=".18" />
    </>
  )
}

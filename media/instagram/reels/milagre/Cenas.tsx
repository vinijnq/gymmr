import { Img, staticFile } from 'remotion'
import { Bro } from '../Art'
import { ease, ramp, ink, red, milk, pen, gold, wave, star } from '../desenho'
import { Impact, Sala, line, small, seq } from './Sala'
import { Mascote, talk } from './Mascote'
import { AcademiaStory, Leo, Parceiro } from './Dupla'

function Gancho({ t }: { t: number }) {
  return (
    <g
      transform={`translate(271 ${143 + 4 * wave(t * 0.43)}) rotate(-4)`}
      textAnchor="middle"
      paintOrder="stroke"
      stroke={ink}
      strokeLinejoin="round"
      strokeWidth="13"
    >
      <text y="-29" fontSize="44" fill={milk}>
        EXISTE UMA TRAIÇÃO
      </text>
      <text y="21" fontSize="48" fill={milk}>
        PIOR QUE A DE UM
      </text>
      <text y="80" fontSize="49" fill={gold}>
        RELACIONAMENTO.
      </text>
    </g>
  )
}
function Lente({ t }: { t: number }) {
  const bro =
    (t >= 6 && t < 8.75) ||
    (t >= 21.45 && t < 23) ||
    (t > 31.8 && t < 33.77) ||
    (t > 15.35 && t < 16.43)
  const mad = t >= 23 && t < 27.6
  const morto = t >= 33.77
  const tenta = t >= 3.53 && t < 6
  const espanto = t >= 13 && t < 15.5
  const pose = bro
    ? t > 31
      ? 20.3 + t - 31.8
      : t < 9
        ? 17.06 + (t - 6) * 0.89
        : t < 17
          ? 16.99 + t - 15.46
          : 17.49 + t - 21.5
    : t < 3.6
      ? 17.2 + t * 0.47
      : t < 6
        ? 19.45 + t - 4
        : t > 28.38 && t < 31.9
          ? 16.2 + (t - 28.38) * 0.36
          : 5 + t * 0.13
  let x = 270,
    y = 480,
    z = 1
  if (t < 3.53) {
    const a = ease(t / 3.53)
    z = 0.97 + 0.046 * a
    x = 260 + 7 * a
    y = 458 - 11 * a
  } else if (bro) {
    const looking = t < 31
    z = looking
      ? 1.65 + 0.21 * ease((t - (t < 9 ? 6 : t < 17 ? 15.46 : 21.5)) * 0.71)
      : 1.91 + 0.1 * ease((t - 31.8) / 2)
    x = 356
    y = 356
  } else if (tenta || espanto || mad || morto) {
    x = 134
    y = 515
    z = tenta
      ? 1.69 + 0.12 * ease(t - 3.52)
      : espanto
        ? 2.13 + 0.22 * ease(t - 13.44)
        : morto
          ? 2.45 + 0.51 * ease((t - 33.77) * 4)
          : 1.78 + 0.114 * ease((t - 25.9) * 2)
    if (mad && t > 26.02) {
      y = 525 + 4 * wave(t * 10)
      x = 131 + 4 * wave(t * 9)
    }
  } else if (t >= 17.3 && t < 21) {
    x = 131
    y = 521
    z = 1.78 + 0.115 * ease(t - 17.34)
  } else if (t >= 27.6) {
    const a = ease((t - 27.61) / 2.24)
    z = 1.54 - 0.51 * a
    x = 154 + 106 * a
    y = 542 - 69 * a
  }
  const foot = 683
  return (
    <>
      <g transform={`translate(270 480) scale(${z}) translate(${-x} ${-y})`}>
        <Sala t={t} />
        <ellipse cx="368" cy={foot - 5} rx="140" ry="24" fill="#271328" opacity=".65" />
        <ellipse cx="145" cy={foot - 3} rx="105" ry="15" fill="#271328" opacity=".71" />
        <g transform="translate(375 417) scale(.99)">
          <Bro t={pose} talk={talk(t, 1)} />
        </g>
        {mad && (
          <g transform="translate(20 332) scale(.52)">
            <Impact t={t} />
          </g>
        )}
        <g transform="translate(131 521) scale(1.069)">
          <Mascote t={t} />
        </g>
        <g transform="translate(51 804) rotate(-8)">
          <path d="M-66 47Q-70-26-19-23H60Q107-20 104 50V94H-67Z" fill="#204256" {...pen} />
          <path
            d="M-28-20Q2-94 58-21M-32-16V93M66-20V88"
            strokeWidth="10"
            fill="none"
            stroke="#1b142b"
          />
          <g transform="translate(8 15)">
            <rect x="-19" y="-14" width="50" height="34" rx="8" fill="#b13f34" />
            <path d="M-10 7H16V-10H9V-4H1V1H-10Z" fill={milk} />
          </g>
        </g>
        <circle cx="0" cy="267" r="300" fill="url(#luz)" opacity=".13" />
      </g>
      {t < 3.53 && <Gancho t={t} />}
      {morto && (
        <g transform="translate(264 144) rotate(-5)">
          <path
            d="M-50-38H50Q76-38 76-11V17Q76 40 53 40H23L4 63L-4 40H-55Q-77 40-77 12V-14Q-77-38-50-38Z"
            fill={milk}
            {...pen}
          />
          {[-1, 0, 1].map((i) => (
            <circle cx={i * 32} key={i} r="9" fill={ink} />
          ))}
        </g>
      )}
    </>
  )
}
export const Academia = Lente

function Painel({ t }: { t: number }) {
  const replay = t >= 14
  const share = t >= 11.58 && t < 14
  const u = replay ? Math.max(0.15, 2.15 - 3.1 * (t - 14.55)) : t - 8.78
  const progress = share ? ramp(t, 11.58, 13.41) : ramp(u, 0, 2.87)
  return (
    <g>
      {share ? (
        <foreignObject x="0" y="0" width="540" height="960">
          <Img src={staticFile('recorde.png')} style={{ width: 540, height: 960 }} />
        </foreignObject>
      ) : (
        <>
          <AcademiaStory t={u} />
          <g
            transform="translate(273 880) rotate(-3)"
            textAnchor="middle"
            fontSize="46"
            fontFamily={small}
            fontWeight="900"
            letterSpacing="-1.4"
            stroke="#25132c"
            paintOrder="stroke"
            strokeWidth="11"
            strokeLinejoin="round"
          >
            <text fill="white">{replay ? '100 KG' : '100 KG NO AGACHA'}</text>
          </g>
        </>
      )}
      <g fill="white">
        {[0, 1].map((i) => (
          <g key={i} transform={`translate(${19 + i * 254} 19)`}>
            <rect width="247" height="6" opacity=".32" rx="3" />
            <rect
              width={(share ? (i === 0 ? 1 : progress) : i === 0 ? progress : 0) * 247}
              height="6"
              rx="3"
            />
          </g>
        ))}
        <circle cx="54" cy="72" r="32" fill="#126069" stroke="#ff955e" strokeWidth="4" />
        <clipPath id="perfil">
          <circle cx="54" cy="72" r="29" />
        </clipPath>
        <g clipPath="url(#perfil)">
          <g transform="translate(54 84) scale(.236)">
            <Leo t={1} smile />
          </g>
        </g>
        <text x="103" y="84" fontSize="35" fontWeight="820" fontFamily={small}>
          Léo
        </text>
        <text x="179" y="82" fontSize="28" opacity=".84" fontWeight="520" fontFamily={small}>
          1 min
        </text>
        <path
          d="M471 57L502 88M502 57L471 88"
          stroke="white"
          strokeWidth="5"
          strokeLinecap="round"
        />
      </g>
    </g>
  )
}

export function Stories({ t }: { t: number }) {
  const replay = t >= 14
  const show = ease(ramp(t, 8.67, 8.99))
  const q = ease(ramp(t, 11.58, 12.01))
  const size = replay ? 0.67 : 0.678 + 0.033 * wave((t - 9.24) * 0.17)
  return (
    <>
      <rect width="540" height="960" fill="url(#violeta)" />
      <Impact t={t * 0.3} />
      <circle cx="240" cy="507" r="500" fill="url(#brilho)" opacity=".48" />
      <g
        transform={`translate(270 ${(replay ? 424 : 456) + (1 - show) * 446}) rotate(${replay ? -4 : 3.4 * wave(0.19 * t)}) scale(${size}) translate(-270 -480)`}
      >
        <rect
          x="-20"
          y="-19"
          width="580"
          height="1004"
          rx="63"
          fill="#0d0a1a"
          stroke="#aa6f84"
          strokeWidth="8"
        />
        <rect x="-33" y="201" width="13" height="123" rx="5" fill="#e49168" />
        <clipPath id="visor">
          <rect width="540" height="960" rx="42" />
        </clipPath>
        <g clipPath="url(#visor)">
          <Painel t={t} />
        </g>
      </g>
      {q > 0 && !replay && (
        <g transform={`translate(262 ${689 + 23 * (1 - q)}) scale(${0.58 + 0.42 * q}) rotate(-4)`}>
          <rect
            x="-215"
            y="-43"
            width="430"
            height="101"
            rx="22"
            fill="#171328"
            stroke="#ff9cbd"
            strokeWidth="5"
          />
          <text y="-5" textAnchor="middle" fill="#ffa9ca" fontSize="32">
            NOVO RECORDE
          </text>
          <text y="38" textAnchor="middle" fill={milk} fontSize="37">
            AGACHAMENTO • 100 KG
          </text>
          {[0, 1].map((i) => (
            <path
              key={i}
              d={star}
              transform={`translate(${i ? 210 : -200} -32) scale(${0.6 + wave(t * 1.4) * 0.17})`}
              fill={gold}
            />
          ))}
        </g>
      )}
      {replay && (
        <g transform="translate(277 399)" fill={milk}>
          <circle r="63" fill={ink} opacity=".59" />
          <path d="M-46 0L-5-29V29ZM-6 0L35-29V29Z" />
        </g>
      )}
    </>
  )
}

export function Amigo({ t }: { t: number }) {
  return (
    <>
      <rect width="540" height="960" fill="url(#violeta)" />
      <Impact t={t} c="#da89fa" />
      <circle cx="270" cy="308" r="310" fill="url(#azul)" opacity=".64" />
      <g transform={`translate(261 403) scale(${1.51 + 0.25 * ease(t - 16.43)})`}>
        <path d="M-109 243Q-130 299 -136 421H115Q116 289 94 247Z" fill="#322751" {...line} />
        <path d="M-19 275L-46 337M-16 275L-4 332" fill="none" stroke="#b7db53" strokeWidth="6" />
        <Parceiro t={t} />
      </g>
      <g transform="translate(74 194) rotate(-14)" fill={gold}>
        {seq(3).map((i) => (
          <path key={i} transform={`rotate(${70 * i - 103} 40 75)`} d="M24-12L35 61L58-12Z" />
        ))}
      </g>
    </>
  )
}
export function Memoria({ t }: { t: number }) {
  const q = ease(ramp(t, 24.5, 26.14))
  return (
    <>
      <rect width="540" height="960" fill="url(#ceu)" />
      <Impact t={t * 0.4} />
      <g transform={`translate(270 412) rotate(${-8 + 6 * q}) scale(${0.92 + 0.12 * q})`}>
        <rect x="-222" y="-326" width="465" height="600" fill={ink} opacity=".48" />
        <rect x="-232" y="-336" width="464" height="600" fill="#fffae2" {...pen} />
        <clipPath id="foto">
          <rect x="-215" y="-281" width="430" height="524" />
        </clipPath>
        <g clipPath="url(#foto)">
          <rect x="-216" y="-282" width="432" height="527" fill="url(#parede)" />
          <path
            d="M-216-161L215-249V-214L-216-116ZM-216-92L215-181V-165L-216-72Z"
            fill="#ffeaa2"
            opacity=".3"
          />
          <g transform={`translate(8 ${9 - 10 * q}) rotate(-4) scale(.92)`}>
            <path
              d="M-181 0L-213 383M-207-9L-125 3"
              stroke="#31152c"
              strokeWidth="24"
              strokeLinecap="round"
            />
            <path d="M-181 0L-213 383" stroke="#fcb054" strokeWidth="12" />
            <g transform="translate(0 -103)">
              <Leo t={t} />
            </g>
            <path d="M-47-85Q-16-104 5-81" stroke="#210e20" strokeWidth="11" fill="none" />
            <path d="M-60-123Q-76-100-60-104Q-49-106-60-123" fill="#71dbff" />
            <g {...line}>
              <path d="M-108 217L-112 311H-36L-21 215" fill="#dd824a" />
              <path d="M-111 102H108L150 248L30 291L0 239H-126Z" fill="#252040" />
              <path
                d="M-108-9Q-137-20-162 4L-178 123Q-170 142-152 133L-97 62Q-90 38-108-9"
                fill="#cb6b3e"
              />
              <path
                d="M-145 105Q-157 91-171 95L-189 99Q-208 103-201 117Q-211 127-201 135Q-205 150-180 150L-154 144Q-132 133-145 105Z"
                fill="#f18c52"
              />
              <path
                d="M-201 117L-182 115M-201 135L-187 131M-165 99Q-193 109-184 120Q-181 125-165 119"
                strokeWidth="4"
                fill="none"
              />
              <path d="M91-35Q164 4 123 108L84 97Q91 12 75 14" fill="#d47249" />
              <path d="M42 296L41 152Q50 91 115 98Q161 116 153 172L129 327" fill="#dd824a" />
              <path d="M49 157Q97 177 150 149L140 238Q64 269 38 224Z" fill="#ffeed4" />
              <path d="M51 181L142 216M42 210L101 231M98 166L152 188" fill="none" strokeWidth="3" />
              <path d="M48 56L119 42L142 112Q105 154 37 125Z" fill="#77d9ff" />
              <path d="M45 59L119 43L111 26L42 34Z" fill="#1954b0" />
              <path
                d="M93 82L112 79L114 89L124 89L126 103L114 105L112 117L99 116L96 106L85 109L83 95L95 94"
                fill={red}
                stroke="none"
              />
              <path
                d="M136 59Q128 49 116 52L100 63Q93 74 105 77Q100 86 111 91Q110 104 124 104Q143 97 146 80Q147 66 136 59Z"
                fill="#ee9357"
              />
              <path d="M105 77L117 70M111 91L124 84" fill="none" strokeWidth="3" />
            </g>
          </g>
          <rect x="-215" y="-281" width="430" height="524" fill="#ffcd87" opacity=".1" />
        </g>
        <path d="M-72 -366L85 -358L78 -326L-83 -334Z" fill="#ffd99a" opacity=".74" />
        <text y="-293" fontSize="36" textAnchor="middle" fill={ink}>
          DOIS ANOS ATRÁS
        </text>
      </g>
      <rect width="540" height="960" fill="#ffc05f" opacity=".12" />
    </>
  )
}

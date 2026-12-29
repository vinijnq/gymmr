import { ink, red, gold, milk, wave, ease, ramp, star } from '../desenho'
import { line, seq, Impact, small } from './Sala'
export function Leo({ t, smile = false }: { t: number; smile?: boolean }) {
  const voice = 0
  const glance = -5 + 3 * wave(t * 0.56)
  const tilt = (smile ? 5 : -4) + 4 * wave(t * 0.44)
  const blink = t % 2.1 < 0.085
  return (
    <g {...line}>
      <path d="M-94 218L-116 161Q-152 71-42 56V5H40V52Q141 61 116 147L94 218Z" fill="url(#skin)" />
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
export function Parceiro({ t }: { t: number }) {
  const bob = 4 * wave(t * 0.85)
  const point = wave(t * 0.77)
  return (
    <g {...line}>
      <path d="M-43 44Q-106 42-115 125L-124 269H110L109 117Q96 39 38 42V4H-45Z" fill="#935038" />
      <path d="M-38 31Q-16 69 32 41L29 18" fill="#582940" stroke="none" />
      <path
        fill="#7e60dc"
        d="M-49 38Q-2 106 45 40L73 51Q59 125 106 137L100 274H-112L-109 136Q-58 113-80 50Z"
      />
      <path
        d="M-65 46Q0 135 64 47M-95 139Q-55 117-64 54"
        fill="none"
        stroke="#d7b0fd"
        strokeWidth="5"
      />
      <path d="M11 125H66V75H43V90H27V108H11Z" fill="#3c2961" stroke="none" />
      <g transform={`translate(0 ${bob}) rotate(${7 + point * 4})`}>
        <path d="M-78-84L-62-10Q-34 40-6 42Q42 41 72-24L68-94Z" fill="#b66842" />
        <path d="M53-64Q95-94 87-46Q80-21 62-24" fill="#bd7042" />
        <path
          d="M-78-46Q-117-54-96-77Q-130-112-99-124Q-101-150-68-148Q-64-183-31-169Q4-197 19-177Q68-197 69-156Q112-149 93-120Q123-92 90-73L69-54L55-90H-68Z"
          fill="#251327"
        />
        <path
          d="M-72-129q-2-24 21-14m22 6q0-27 26-20m28-4q31-13 26 16m3 23q18-12 23 4"
          fill="none"
          stroke="#5b3547"
          strokeWidth="9"
        />
        <path d="M-82-102Q7-121 82-95L76-64Q-12-87-82-71Z" fill="#c2f04e" />
        <path d="M-78-89Q-13-107 80-80" stroke="#579651" fill="none" strokeWidth="4" />
        <path d="M-66-51l36 1M-4-50l36-8" strokeWidth="8" />
        <path d="M-62-30Q-51-46-36-33M-2-33Q12-46 27-33M-21-42L-30-20L-14-17" fill="none" />
        <path d="M-36-3Q-4 7 24-10Q13 24-13 18Q-32 13-36-3Z" fill="white" />
        <path d="M-37-5L24-12" stroke="none" />
        <circle cx="71" cy="-28" r="6" fill="#cbf94e" />
      </g>
      <g transform={`rotate(${6 * point} 86 139)`}>
        <path d="M88 79Q133 81 119 132Q105 155 71 139" fill="#b96740" />
        <path d="M75 139Q56 71 86 33L120 36Q147 139 111 152Q87 159 75 139Z" fill="#b16441" />
        <path d="M68 86L129 82L127 62L70 64Z" fill="#27182b" />
        <path
          d="M77 57Q60 38 70 13L87-15Q99-26 103-13L99 12L123 19Q141 26 125 44Q130 66 77 57Z"
          fill="#cb764a"
        />
        <path d="M100 12L89 27Q97 33 102 27L125 32M101 42L123 45" fill="none" strokeWidth="3" />
      </g>
    </g>
  )
}

function Bar() {
  return (
    <g {...line}>
      <rect x="-245" y="-8" width="490" height="16" rx="6" fill="#afb7ca" />
      <path d="M-240-4H240" stroke="#ffe9b7" strokeWidth="3" />
      {[-1, 1].map((i) => (
        <g key={i} transform={`scale(${i} 1)`}>
          {[0, 1].map((j) => (
            <g key={j} transform={`translate(${171 + j * 32} 0)`}>
              <rect x="0" y="-75" width="32" height="150" rx="8" fill="#27243c" />
              <path d="M10-63V55" stroke="#5b5078" strokeWidth="5" />
              <path d="M2 34H29M2 51H29" stroke="#df5449" strokeWidth="9" />
            </g>
          ))}
          <rect x="153" y="-20" width="17" height="40" rx="5" fill="#ffad32" />
        </g>
      ))}
    </g>
  )
}

export function Squat({ t }: { t: number }) {
  const down = 0.5 - 0.5 * Math.cos((2 * Math.PI * (t - 0.24)) / 2.34)
  const hip = 491 + 171 * down,
    knee = 644 - 24 * down
  const shoulder = hip - 140 + 15 * down
  return (
    <g transform="translate(250 0)">
      <ellipse rx="225" ry="24" cy="832" fill="#151429" opacity=".6" />
      {[-1, 1].map((side) => (
        <g key={side} transform={`scale(${side} 1)`} {...line}>
          <path
            d={`M${70 + 39 * down} ${knee}Q109 704 91 801H40L${39 + 32 * down} ${knee}Z`}
            fill="#b35733"
          />
          <path d={`M48 794L46 725L99 735L91 802Z`} fill="white" />
          <path d="M49 744L96 750" stroke="#e7552f" strokeWidth="8" />
          <path d="M42 784L84 780Q126 805 144 805Q164 810 158 834H38Z" fill="#ef5e29" />
          <path
            d="M41 821H158M91 796L100 786M107 802L115 793"
            fill="none"
            stroke="white"
            strokeWidth="7"
          />
          <path
            d={`M7 ${hip - 30}Q${65 + 58 * down} ${hip - 77} ${96 + 38 * down} ${knee}Q${82 + 47 * down} ${knee + 42} ${30 + 30 * down} ${knee + 27}L-8 ${hip + 26}Z`}
            fill="#dc7b46"
          />
          <path
            d={`M-4 ${hip - 55}H61L${92 + 36 * down} ${knee - 49}L${23 + 9 * down} ${knee - 21}L-5 ${hip + 22}Z`}
            fill="#1c2244"
          />
          <path
            d={`M56 ${hip - 37}L${76 + 33 * down} ${knee - 41}`}
            stroke="#4ec2af"
            strokeWidth="7"
          />
          <path d={`M${33 + 28 * down} ${knee - 8}l68 -12l6 39l-71 14Z`} fill="#20172e" />
        </g>
      ))}
      <g transform={`translate(0 ${shoulder})`}>
        <Bar />
        <g transform="translate(0 -44) scale(.735)">
          <Leo t={t} smile={down < 0.1} />
        </g>
        <g {...line}>
          <path d="M-74 104Q0 123 75 105L80 137Q-4 159-79 133Z" fill="#493142" />
          <rect x="-20" y="116" width="44" height="26" rx="6" fill="#ffb346" />
        </g>
        {[-1, 1].map((side) => (
          <g key={side} transform={`scale(${side} 1)`} {...line}>
            <path d="M65 9Q110 0 111 41L101 54L85 69Q59 64 65 9Z" fill="#aa5034" />
            <path d="M86 49Q93 18 116 2L144 8Q144 59 118 78Q78 93 86 49Z" fill="#dd7542" />
            <path d="M97 18L139 32L146 14L103 0Z" fill="#261f35" />
            <path
              d="M101 4L99-12Q102-24 114-18Q124-27 131-18Q146-24 148-10L146 10Q125 25 101 4Z"
              fill="#e99053"
            />
            <path d="M115-15V-4M130-13V-2M104 1L128 5" strokeWidth="3" fill="none" />
          </g>
        ))}
      </g>
    </g>
  )
}

export function Milagre({ t }: { t: number }) {
  const p = ease(ramp(t, 18.92, 19.63))
  return (
    <>
      <rect width="540" height="960" fill="url(#ceu)" />
      <g transform="translate(0 -62)">
        <Impact t={t * 0.37} c="#fff9bf" />
      </g>
      <circle cx="270" cy="325" r="450" fill="url(#brilho)" />
      <g transform={`translate(268 ${454 + 8 * wave(t * 0.5)}) scale(${1.55 + 0.14 * p})`}>
        <ellipse
          cy={-222 + 5 * wave(t * 0.55)}
          rx={104 * p}
          ry="19"
          stroke="#ffbb26"
          strokeWidth="18"
          fill="none"
        />
        <ellipse
          cy={-222 + 5 * wave(t * 0.55)}
          rx={104 * p}
          ry="19"
          stroke="white"
          strokeWidth="7"
          fill="none"
        />
        <Parceiro t={t} />
      </g>
      {seq(10).map((i) => (
        <circle
          key={i}
          cx={i * 75 - 56}
          cy={714 + 47 * wave(0.017 * t + i * 0.22)}
          r={82 + 12 * wave(i * 0.22)}
          fill="#fff2cf"
        />
      ))}
      <rect y="730" width="540" height="230" fill="#fff2cf" />
      {seq(13).map((i) => (
        <path
          key={i}
          d={star}
          transform={`translate(${i % 2 ? 40 : 489} ${99 + i * 47}) scale(${0.35 + 0.28 * wave(t * 1.25 + i * 0.37)})`}
          fill={milk}
        />
      ))}
    </>
  )
}

export function AcademiaStory({ t }: { t: number }) {
  return (
    <>
      <path d="M0 0H540V970H0" fill="url(#violeta)" />
      {seq(6).map((i) => (
        <g key={i} transform={`translate(${i * 113} 0) skewX(-9)`}>
          <rect width="97" height="641" y="140" fill="#34747c" />
          <path d="M2 210V330L97 219V154M0 351V416L97 261V242" fill="#66a1aa" />
        </g>
      ))}
      <path d="M0 580H540V960H0Z" fill="#43385f" />
      <path
        d="M0 656H540M0 742H540M0 878H540M127 580L76 970M435 580L501 970"
        stroke="#272041"
        strokeWidth="6"
      />
      <path d="M0 145H540M113 181H464" stroke="#ffdfa4" strokeWidth="14" />
      <path d="M0 110L540 362V404L0 159Z" fill="white" opacity=".08" />
      <text
        x="269"
        y="309"
        textAnchor="middle"
        fontSize="72"
        fontFamily={small}
        letterSpacing="-5"
        fontWeight="900"
        fill="#e8f6ce"
        opacity=".2"
      >
        gymmr
      </text>
      <g {...line}>
        <path d="M315 466H470L450 709H411L395 531L376 710H328Z" fill="#322751" />
        <path d="M406 700H447L485 723H406ZM377 700H338L300 723H377Z" fill="#b7db53" />
      </g>
      <g transform="translate(398 280) scale(.79)">
        <Parceiro t={t} />
      </g>
      <Squat t={t} />
    </>
  )
}

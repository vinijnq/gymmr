import { Agachamento } from './Agachamento'
import { ink, red, gold, wave, ease, ramp } from '../desenho'
import { line, seq, small } from './Sala'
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
export function Parceiro({ t, medico = false }: { t: number; medico?: boolean }) {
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
      {medico && <Jaleco />}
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
        <path
          d="M75 139Q56 71 86 33L120 36Q147 139 111 152Q87 159 75 139Z"
          fill={medico ? '#e1ebf6' : '#b16441'}
        />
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

function Jaleco() {
  return (
    <g {...line}>
      <path d="M-52 39Q-122 47-125 112L-135 240H-70L-43 81Z" fill="#b4cedf" />
      <path d="M46 40Q112 45 111 110L115 230H74L39 84Z" fill="#b4cedf" />
      <path d="M-57 39L-89 57L-109 250H-3L-12 159Z" fill="#fbfffb" />
      <path d="M52 40L88 58L97 251H-22L-18 171Z" fill="#fbfffb" />
      <path
        d="M-54 37L-91 79L-69 83L-77 103L-12 167Z M47 37L72 77L50 82L56 103L-17 171Z"
        fill="#deecf6"
        strokeWidth="3"
      />
      <path
        d="M-49 45Q-92 42-90 107M-104 148Q-115 104-90 107Q-63 108-76 150M47 44Q60 74 41 133"
        fill="none"
        stroke="#16394f"
        strokeWidth="7"
      />
      <circle cx="41" cy="138" r="15" fill="#82b9cc" />
      <circle cx="41" cy="138" r="8" fill="#fbfffb" strokeWidth="2" />
      <path d="M67 94Q54 117 58 163Q90 196 130 153L132 91Z" fill="#f4f8fb" />
      <path d="M64 90L132 86L130 111L62 116Z" fill="#cce3fa" />
    </g>
  )
}
export function Consulta({ t }: { t: number }) {
  const entra = ease(ramp(t, 19, 19.55))
  return (
    <>
      <rect width="540" height="960" fill="#84c1cf" />
      <path d="M0 174H540V111H0Z" fill="#51879e" />
      <path d="M0 626H540V911H0Z" fill="#44758a" />
      <g transform="translate(270 123)" {...line}>
        <rect x="-205" y="-49" width="410" height="98" rx="15" fill="#effcef" />
        <path
          d="M-178-9H-158V-28H-139V-9H-120V10H-139V29H-158V10H-178Z"
          fill="#188a91"
          stroke="none"
        />
        <text x="-105" y="19" fontSize="53" fill="#113348" stroke="none">
          ORTOPEDIA
        </text>
      </g>
      <g transform={`translate(${-53 + 85 * entra} 239)`} {...line}>
        <rect width="165" height="253" rx="8" fill="#edf8ff" />
        <rect x="12" y="12" width="141" height="229" rx="6" fill="#223759" strokeWidth="3" />
        <g fill="#9dd4ea" stroke="#eafcff" strokeWidth="4">
          <path d="M54 13L57 80Q18 143 80 121Q145 132 106 83L102 13" />
          <path d="M52 238L61 172Q24 127 79 137Q140 125 106 166L99 238" />
          <path d="M121 241L119 178Q140 150 142 181L131 241" />
        </g>
        <path
          d="M68 79L83 94L73 106M105 166L82 182L87 204"
          fill="none"
          stroke="#426a90"
          strokeWidth="4"
        />
        <path
          d="M123 91C73 59-2 104 28 161C45 192 153 187 150 128Q149 96 92 86"
          stroke="#fc694d"
          fill="none"
          strokeWidth="8"
          strokeDasharray={`${530 * ease(ramp(t, 19.46, 20.4))} 600`}
        />
      </g>
      <g transform={`translate(333 ${427 + 21 * (1 - entra)}) scale(1.25)`}>
        <Parceiro t={t} medico />
      </g>
      <g {...line}>
        <path d="M0 643H540V960H0Z" fill="#bd614c" />
        <path d="M0 627H540V664H0Z" fill="#ffa260" />
        <path d="M29 632L49 563H212L237 632Z" fill="#ffd067" />
        <rect x="28" y="571" width="183" height="65" fill="#60303a" rx="5" />
        <text x="119" y="616" textAnchor="middle" fill="#ffe7bb" fontSize="36" stroke="none">
          DR. LEG
        </text>
      </g>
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
      <g transform="translate(40 -80)" {...line}>
        <path d="M315 466H470L450 709H411L395 531L376 710H328Z" fill="#322751" />
        <path d="M406 700H447L485 723H406ZM377 700H338L300 723H377Z" fill="#b7db53" />
      </g>
      <g transform="translate(436 246) scale(.635)">
        <Parceiro t={t} />
      </g>
      <Agachamento t={t} />
    </>
  )
}

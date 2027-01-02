import { ink, milk, red, gold, wave, clamp } from '../desenho'
import { line, seq } from '../milagre/Sala'
import { Weight } from '../Art'
import { Coxinha } from './Coisas'

/** Gradientes que só este Reel usa. Os da série vêm de `Paint`. */
export function Tintas() {
  const lin = {
    'luz-porta': ['#fff7c4', '#ffd24a', '#ff9a3c'],
    casa: ['#4b3a78', '#7a4b8f', '#b2618b'],
    manha: ['#7fd3ff', '#c9f1ff', '#fff1b8'],
    sofa: ['#37a58c', '#1f7466'],
    chao: ['#8a5a44', '#4c2f3a'],
    padoca: ['#fff0cf', '#ffd79a'],
    balcao: ['#b8643a', '#7c3a2b'],
  }
  return (
    <defs>
      {Object.entries(lin).map(([id, c]) => (
        <linearGradient key={id} id={id} x2="0%" y2="100%">
          {c.map((v, i) => (
            <stop key={v} offset={i / (c.length - 1)} stopColor={v} />
          ))}
        </linearGradient>
      ))}
      <pattern id="xadrez" width="56" height="56" patternUnits="userSpaceOnUse" patternTransform="rotate(-7)">
        <rect width="56" height="56" fill="#3f6fd8" />
        <path d="M0 14H56M14 0V56" stroke="#2c4fae" strokeWidth="15" />
        <path d="M0 40H56M40 0V56" stroke="#ffc534" strokeWidth="4" />
      </pattern>
      <pattern id="azulejo" width="54" height="54" patternUnits="userSpaceOnUse">
        <rect width="54" height="54" fill="#ffe9c2" />
        <path d="M0 0H54V54" fill="none" stroke="#eebf7c" strokeWidth="3" />
        <path d="M27 17L37 27L27 37L17 27Z" fill="#f6a25f" opacity=".55" />
      </pattern>
    </defs>
  )
}

/** A porta da academia, vista de dentro. `abre` de 0 a 1, com mola pra bater na parede. */
export function Porta({ t, abre, tremor = 0 }: { t: number; abre: number; tremor?: number }) {
  const a = Math.min(abre, 1.12)
  const fora = 128 * (1 - a) // largura que a folha ainda cobre
  return (
    <>
      <rect x="-200" y="-200" width="940" height="900" fill="url(#parede)" />
      <rect x="-200" y="-200" width="940" height="900" fill="url(#brick)" />
      <path d="M-200 640H740V1300H-200Z" fill="url(#piso)" />
      <path d="M-200 640H740" stroke="#25132b" strokeWidth="16" />
      <g stroke="#431e3a" strokeWidth="3" opacity=".6">
        {[682, 752, 866, 1040].map((y) => (
          <path key={y} d={`M-200 ${y}H740`} />
        ))}
        {seq(9).map((i) => (
          <path key={i} d={`M${270 + (i - 4) * 86} 646L${270 + (i - 4) * 260} 1200`} />
        ))}
      </g>
      {/* A luz que entra */}
      <path d="M130 640H410L640 1200H-100Z" fill="#ffd24a" opacity={0.62 * clamp(a)} />
      <path d="M176 640H364L470 1200H70Z" fill="#fff3b0" opacity={0.6 * clamp(a)} />
      <rect x="112" y="186" width="316" height="462" fill="#1e1730" {...line} strokeWidth="6" />
      <clipPath id="vao">
        <rect x="130" y="204" width="280" height="440" />
      </clipPath>
      <g clipPath="url(#vao)">
        <rect x="130" y="204" width="280" height="440" fill="url(#luz-porta)" />
        <g transform={`translate(270 452) rotate(${t * 9})`}>
          {seq(16).map((i) => (
            <path
              key={i}
              d="M-26-620L0-20L26-620Z"
              transform={`rotate(${i * 22.5})`}
              fill="white"
              opacity=".42"
            />
          ))}
        </g>
        <circle cx="270" cy="430" r="150" fill="url(#brilho)" />
      </g>
      {[-1, 1].map((s) => (
        <g
          key={s}
          transform={`translate(${270 + s * 140} ${tremor * 5 * wave(t * 13 + s * 0.2)}) scale(${s} 1)`}
          {...line}
        >
          {fora > 3 ? (
            <path d={`M0 204L${-fora} 204V644L0 644Z`} fill="#2b6f86" />
          ) : (
            <>
              <path d="M0 200L74 158V700L0 646Z" fill="#2b6f86" />
              <path d="M14 226L60 202V430L14 424Z" fill="#9be0ee" />
              <path d="M22 400L50 240" stroke="white" strokeWidth="6" opacity=".7" />
              <path d="M0 470L74 486V512L0 492Z" fill="#d9d2cb" />
              <path d="M14 540L60 566V662L14 630Z" fill="#1f5468" />
            </>
          )}
        </g>
      ))}
      {[-34, 574].map((x) => (
        <g key={x} transform={`translate(${x} 470) scale(.8)`}>
          <path d="M-72-20V222M68-20V222" stroke={ink} strokeWidth="20" />
          {[0, 76, 152].map((y) => (
            <g key={y} transform={`translate(0 ${tremor * 6 * wave(t * 11 + y)})`}>
              <Weight x={-2} y={y} />
            </g>
          ))}
        </g>
      ))}
    </>
  )
}

export function Casa({
  t,
  sol = 1,
  noite = 0,
  gota = -1,
  children,
  mesa,
  parede,
}: {
  t: number
  sol?: number
  noite?: number
  /** 0 a 1 enquanto a única gota do dia desce o vidro. */
  gota?: number
  children?: React.ReactNode
  mesa?: React.ReactNode
  parede?: React.ReactNode
}) {
  return (
    <>
      <rect x="-200" y="-200" width="940" height="900" fill="url(#casa)" />
      {seq(9).map((i) => (
        <path key={i} d={`M${-20 + i * 74}-200V620`} stroke="#3a2c63" strokeWidth="26" opacity=".16" />
      ))}
      {/* Janela */}
      <g>
        <rect x="26" y="212" width="196" height="216" rx="8" fill="#f2e6d8" {...line} />
        <clipPath id="vidro">
          <rect x="40" y="226" width="168" height="188" />
        </clipPath>
        <g clipPath="url(#vidro)">
          <rect x="40" y="226" width="168" height="188" fill="url(#manha)" />
          <g transform={`translate(160 276) scale(${0.9 + 0.1 * sol})`}>
            {seq(10).map((i) => (
              <path
                key={i}
                d="M-7-38L0-60L7-38Z"
                fill={gold}
                transform={`rotate(${i * 36 + t * 24}) scale(${1 + 0.25 * sol})`}
              />
            ))}
            <circle r="31" fill={gold} {...line} strokeWidth="4" />
            <path d="M-12-4h.1M12-4h.1" stroke={ink} strokeWidth="8" strokeLinecap="round" />
            <path d="M-9 8Q0 18 9 8" fill="none" stroke={ink} strokeWidth="4" strokeLinecap="round" />
          </g>
          <path d="M20 414L74 356L112 392L158 342L230 414Z" fill="#5bb37c" />
          <path d="M20 424Q90 376 230 414V430H20Z" fill="#3c8f68" />
          {noite > 0 && (
            <>
              <rect x="40" y="226" width="168" height="188" fill="#141339" opacity={0.86 * noite} />
              <circle cx="92" cy="272" r="20" fill={milk} opacity={noite} />
            </>
          )}
        </g>
        <path d="M124 226V414M40 318H208" stroke="#f2e6d8" strokeWidth="9" />
        {gota >= 0 && gota < 1 && (
          <g transform={`translate(82 ${232 + 168 * gota * gota})`} {...line} strokeWidth="4">
            <path d="M0-20Q-17 6 0 9Q17 6 0-20Z" fill="#6fd3ff" />
            <path d="M-5-1Q-6 3-2 4" stroke="white" strokeWidth="3" fill="none" />
          </g>
        )}
        {gota >= 1 && gota < 1.9 && (
          <g fill="none" stroke="#dff6ff" strokeWidth="5" strokeLinecap="round" opacity={1.9 - gota}>
            <path
              d={`M66 404l${-20 * (gota - 0.9)}-16M82 400v${-24 * (gota - 0.8)}M98 404l${20 * (gota - 0.9)}-16`}
            />
          </g>
        )}
        <rect x="18" y="424" width="212" height="17" rx="5" fill="#fff6e6" {...line} />
      </g>
      {parede}
      {/* Chão e sofá */}
      <path d="M-200 612H740V1300H-200Z" fill="url(#chao)" />
      <path d="M-200 612H740" stroke="#2d1a2c" strokeWidth="12" />
      <ellipse cx="270" cy="724" rx="300" ry="52" fill="#d8577e" opacity=".75" />
      <ellipse cx="270" cy="724" rx="262" ry="40" fill="none" stroke="#ffb1c4" strokeWidth="6" opacity=".7" />
      <g {...line}>
        <path d="M70 690V716M470 690V716" stroke="#140f22" strokeWidth="18" />
        <path d="M58 470Q56 404 120 402H420Q484 404 482 470V650H58Z" fill="url(#sofa)" />
        <path d="M270 410V560" stroke="#15594e" />
        <path d="M84 430Q100 418 130 418" stroke="#7fdcc4" strokeWidth="6" fill="none" />
        <rect x="76" y="556" width="388" height="86" rx="20" fill="#2f957f" />
      </g>
      {children}
      <g {...line}>
        <path d="M22 530Q24 492 62 492Q100 494 100 534V690H22Z" fill="#37a58c" />
        <path d="M440 534Q440 494 478 492Q516 492 518 530V690H440Z" fill="#37a58c" />
        <path
          d="M38 524Q42 508 60 508M456 526Q460 508 478 508"
          stroke="#7fdcc4"
          strokeWidth="6"
          fill="none"
        />
      </g>
      {mesa}
      {noite > 0 && (
        <rect x="-200" y="-200" width="940" height="1400" fill="#141339" opacity={0.42 * noite} />
      )}
    </>
  )
}

/** Coberta. `alto` é onde a borda de cima fica. */
export function Coberta({ alto, t, w = 166 }: { alto: number; t: number; w?: number }) {
  const o = 3 * wave(t * 0.4)
  return (
    <g {...line}>
      <path
        d={`M${270 - w} ${alto + 26}Q${270 - w * 0.7} ${alto - 8 + o} ${270 - 46} ${alto + 6}Q270 ${alto + 16 - o} ${270 + 48} ${alto + 4}Q${270 + w * 0.72} ${alto - 10 + o} ${270 + w} ${alto + 26}L${270 + w + 14} 678Q${270 + w * 0.5} 700 270 690Q${270 - w * 0.5} 702 ${270 - w - 14} 678Z`}
        fill="url(#xadrez)"
      />
      <path
        d={`M${270 - w} ${alto + 26}Q${270 - w * 0.7} ${alto - 8 + o} ${270 - 46} ${alto + 6}Q270 ${alto + 16 - o} ${270 + 48} ${alto + 4}Q${270 + w * 0.72} ${alto - 10 + o} ${270 + w} ${alto + 26}`}
        fill="none"
        stroke="#140f22"
        strokeWidth="24"
      />
      <path
        d={`M${270 - w} ${alto + 26}Q${270 - w * 0.7} ${alto - 8 + o} ${270 - 46} ${alto + 6}Q270 ${alto + 16 - o} ${270 + 48} ${alto + 4}Q${270 + w * 0.72} ${alto - 10 + o} ${270 + w} ${alto + 26}`}
        fill="none"
        stroke="#fff6e6"
        strokeWidth="14"
      />
    </g>
  )
}

export function Mesinha({ children }: { children?: React.ReactNode }) {
  return (
    <g {...line}>
      <path d="M352 716V800M512 716V800" stroke="#140f22" strokeWidth="20" />
      <path d="M352 716V800M512 716V800" stroke="#b8743f" strokeWidth="10" />
      <rect x="328" y="698" width="208" height="26" rx="9" fill="#d98f4e" />
      {children}
    </g>
  )
}

export function Padaria({
  t,
  children,
  frente,
}: {
  t: number
  children?: React.ReactNode
  frente?: React.ReactNode
}) {
  return (
    <>
      <rect x="-200" y="-200" width="940" height="1000" fill="url(#padoca)" />
      <rect x="-200" y="330" width="940" height="330" fill="url(#azulejo)" />
      <path d="M-200 330H740" stroke="#c9803f" strokeWidth="10" />
      {/* Toldo */}
      <g {...line}>
        {seq(10).map((i) => (
          <path
            key={i}
            d={`M${-90 + i * 72}-60H${-18 + i * 72}V84Q${-54 + i * 72} 124 ${-90 + i * 72} 84Z`}
            fill={i % 2 ? '#fffaf0' : red}
          />
        ))}
      </g>
      {/* Prateleira */}
      <g {...line}>
        <path d="M150 314H560V334H150Z" fill="#b8643a" />
        {[186, 230, 274].map((x, i) => (
          <g key={x} transform={`translate(${x} 312) rotate(${[-7, 2, 8][i]})`}>
            <path d="M-17 0L-13-92Q0-112 13-92L17 0Z" fill="#dd9340" />
            <path d="M-8-74l16-9M-9-50l18-9M-10-26l20-9" stroke="#ffe0a0" strokeWidth="5" />
          </g>
        ))}
        <path d="M462 312Q460 262 508 262Q558 262 556 312Z" fill="#dd9340" />
        <path d="M486 276l10 20M508 270l6 22M530 276l4 18" stroke="#ffe0a0" strokeWidth="5" />
      </g>
      <path d="M-200 656H740V1300H-200Z" fill="#a9573f" />
      <g stroke="#7f3b30" strokeWidth="4" opacity=".7">
        {[700, 772, 880].map((y) => (
          <path key={y} d={`M-200 ${y}H740`} />
        ))}
      </g>
      {/* Lâmpadas */}
      {[96, 300].map((x, i) => (
        <g key={x} transform={`rotate(${1.4 * wave(t * 0.3 + i * 0.3)} ${x} -60)`}>
          <path d={`M${x}-60V150`} stroke="#140f22" strokeWidth="5" />
          <circle cx={x} cy="182" r="92" fill="url(#brilho)" opacity=".55" />
          <path
            d={`M${x - 34} 176Q${x - 32} 142 ${x} 140Q${x + 32} 142 ${x + 34} 176Z`}
            fill="#2b6f86"
            {...line}
          />
        </g>
      ))}
      {children}
      {frente}
    </>
  )
}

/** Vitrine de coxinhas, na frente dos dois. */
export function Vitrine({ y = 620 }: { y?: number }) {
  return (
    <g transform={`translate(0 ${y})`} {...line}>
      <path d="M-120 0H660V26H-120Z" fill="#ffdf9e" />
      <path d="M-120 26H660V420H-120Z" fill="url(#balcao)" />
      <rect x="-60" y="44" width="660" height="118" rx="8" fill="#5c2b2c" />
      {seq(9).map((i) => (
        <g key={i} transform={`translate(${2 + i * 68} 150) scale(.78)`}>
          <Coxinha />
        </g>
      ))}
      <rect x="-60" y="44" width="660" height="118" rx="8" fill="#bdeaf2" opacity=".2" />
      <path d="M40 48L0 158M70 48L30 158M396 48L356 158" stroke="white" strokeWidth="9" opacity=".35" />
      <path d="M-120 186H660" stroke="#5c2b2c" strokeWidth="6" />
    </g>
  )
}

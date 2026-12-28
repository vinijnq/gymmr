import React from 'react'
import {
  AbsoluteFill,
  Composition,
  Sequence,
  Img,
  staticFile,
  registerRoot,
  useCurrentFrame,
} from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { Room } from './Room'
import { Mascot, ink, red, milk, star, gold, Logo, wave, ramp, ease, pop, pen } from './Art'
const fps = 30
const Toon = ({ children }: { children: React.ReactNode }) => (
  <svg
    viewBox="0 0 540 960"
    width="1080"
    height="1920"
    style={{ position: 'absolute', inset: 0, fontFamily: 'Lilita One' }}
  >
    {children}
  </svg>
)
function Caption({
  lines,
  y = 738,
  size = 44,
  start = 0,
  t,
  accent = 0,
  tilt = -3,
}: {
  lines: string[]
  y?: number
  size?: number
  start?: number
  t: number
  accent?: number
  tilt?: number
}) {
  const q = pop((t - start + 0.03) / 0.16)
  return (
    <g transform={`translate(260 ${y}) rotate(${tilt}) scale(${0.78 + 0.22 * q})`} textAnchor="middle">
      {lines.map((l, i) => (
        <text
          key={i}
          y={(i - (lines.length - 1) / 2) * size + size * 0.28}
          fontSize={size}
          stroke={ink}
          strokeWidth={size * 0.21}
          strokeLinejoin="round"
          paintOrder="stroke"
          fill={accent === i ? gold : 'white'}
        >
          {l}
        </text>
      ))}
    </g>
  )
}
function Dialogue() {
  const t = useCurrentFrame() / fps
  return (
    <Toon>
      <Room t={t} />
      {t < 2.5 && <Caption t={t} lines={['O DONO', 'DO SUPINO']} y={148} size={54} accent={1} />}
      {t < 0.94 ? (
        <Caption t={t} lines={['Ô, IRMÃO!']} y={753} size={45} />
      ) : t < 2.5 ? (
        <Caption
          t={t}
          lines={['FALTAM QUANTAS', 'SÉRIES AÍ?']}
          size={42}
          start={0.94}
          accent={1}
          y={750}
        />
      ) : t < 4.2 ? (
        <Caption t={t} lines={['SÓ MAIS DUAS,', 'CHEFE.']} start={2.5} tilt={3} />
      ) : t < 5.32 ? (
        <g transform={`translate(265 187) scale(${pop((t - 4.2) * 5)})`}>
          <path
            fill={milk}
            stroke={ink}
            strokeWidth="5"
            d="M-80 -34Q-118 -5 -74 33Q-45 51 22 39L50 57L46 33Q106 21 80 -28Q57 -57 -39 -47Z"
          />
          <text fontSize="45" textAnchor="middle" y="13">
            BOA!
          </text>
        </g>
      ) : t < 12.32 ? (
        <Passage t={t} />
      ) : t < 14 ? (
        <Caption t={t} lines={['E AGORA,', 'MEU FILHO?']} start={12.32} accent={1} />
      ) : t < 15.06 ? (
        <Caption t={t} lines={['FALTA QUANTO?']} start={14} size={43} />
      ) : t < 16.46 ? (
        <Caption t={t} lines={['SÓ MAIS DUAS,', 'CHEFE.']} start={15.06} tilt={3} />
      ) : t < 17.06 ? (
        <Caption t={t} lines={['?!']} y={205} start={16.46} size={104} />
      ) : t < 18.1 ? (
        <Caption t={t} lines={['DUAS SÉRIES?']} start={17.06} />
      ) : t < 19 ? (
        <Caption t={t} lines={['NÃO, PÔ.']} start={18.1} />
      ) : t < 20.05 ? (
        <Caption t={t} lines={['DOIS VÍDEOS.']} start={19} size={55} />
      ) : null}
    </Toon>
  )
}
function Passage({ t }: { t: number }) {
  const n = t < 7.23 ? 0 : t < 9.04 ? 1 : t < 10.69 ? 2 : 3
  const time = ['5 MINUTOS', '3 MESES', '10 ANOS', '40 ANOS'][n]
  const start = [5.32, 7.23, 9.04, 10.69][n]
  return (
    <>
      <Caption t={t} start={start} lines={[time, 'DEPOIS...']} size={55} y={150} tilt={n % 2 ? 4 : -4} />
      <g
        transform={`translate(270 769) rotate(-3) scale(${pop((t - start) * 5)})`}
        stroke={ink}
        strokeWidth="4"
      >
        <rect x="-141" y="-38" rx="12" width="282" height="76" fill={milk} />
        <path d="M-141 -11H141" fill="none" />
        <g textAnchor="middle" stroke="none" fill={ink}>
          <text y="-18" fontSize="15" fontFamily="Mona Sans Variable" fontWeight="900" letterSpacing="2">
            SÉRIES FEITAS
          </text>
          <text y="25" fontSize="37" fill="#cf370e">
            0
          </text>
        </g>
      </g>
    </>
  )
}
function Rays({ t }: { t: number }) {
  return (
    <>
      <rect width="540" height="960" fill={red} />
      <g transform={`translate(270 470) rotate(${t * 9})`}>
        {Array.from({ length: 19 }, (_, i) => (
          <path key={i} d="M0 0L-51 -800H64Z" transform={`rotate(${(i * 360) / 19})`} fill="#ff762b" />
        ))}
      </g>
    </>
  )
}
function Demo() {
  const t = useCurrentFrame() / fps
  const enter = ease(t / 0.34),
    touch = ramp(t, 2.02, 2.34),
    swapped = t >= 2.4
  const zoom = ease(ramp(t, 1.42, 2.16)) * (1 - ease(ramp(t, 2.4, 2.93)))
  const hit = ease(ramp(t, 2.41, 3.14))
  const w = 330 + zoom * 322 + hit * (131 + 14 * Math.sin(t * 3))
  const y = 115 + 900 * (1 - enter) - zoom * 825 + hit * 2
  const idx = [0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 8, 8, 7, 6, 5, 4, 3, 2, 1][
    Math.floor((t - (swapped ? 2.4 : 0)) / 0.09) % 19
  ]
  const cx = 270 - 23 * zoom
  const tapY = y + w * (748 / 360),
    tapX = cx + w * (18 / 360)
  return (
    <AbsoluteFill>
      <Toon>
        <Rays t={t} />
      </Toon>
      <div
        style={{
          position: 'absolute',
          left: (cx - w / 2) * 2,
          top: y * 2,
          width: w * 2,
          height: (w * 2 * 2338) / 1078,
          backgroundColor: ink,
          borderRadius: 77,
          overflow: 'hidden',
          boxShadow:
            '0 0 0 17px #151418,0 0 0 22px #82747c, 0 0 0 26px #211c22, 11px 31px 0 22px #9e381a',
        }}
      >
        <Img
          src={staticFile((swapped ? 'halter' : 'barra') + idx + '.png')}
          style={{ width: '100%', height: '100%' }}
        />
      </div>
      <Toon>
        {!swapped && (
          <g transform={`translate(${tapX} ${tapY}) scale(${w / 360})`}>
            <rect
              x="-77"
              y="-21"
              rx="21"
              width="154"
              height="42"
              fill={gold}
              fillOpacity={0.06 + 0.06 * wave(t * 2)}
              stroke={gold}
              strokeWidth="3"
            />
            {t > 1.82 && (
              <g
                transform={`translate(${140 * (1 - touch)} ${230 * (1 - touch)}) rotate(-29) scale(.93)`}
                {...pen}
              >
                <path
                  fill="white"
                  d="M0 0Q-9 0 -9 11V49Q-28 22 -35 37Q-38 43 -21 64L1 91H50Q74 65 68 42Q65 29 51 35Q49 22 33 28Q27 15 12 23V10Q12 0 0 0Z"
                />
              </g>
            )}
          </g>
        )}
        {t >= 2.4 && t < 2.77 && (
          <circle
            cx={tapX}
            cy={tapY}
            r={100 * (t - 2.4) * 3}
            stroke={gold}
            strokeWidth="6"
            opacity={1 - ramp(t, 2.4, 2.77)}
            fill="none"
          />
        )}
        {t >= 0.73 && t < 2.4 ? (
          <Caption
            t={t}
            start={0.73}
            y={t < 1.68 ? 178 : 233}
            lines={['O APARELHO', 'TÁ OCUPADO?']}
            size={42}
            accent={1}
          />
        ) : t >= 2.4 && t < 4.35 ? (
          <Caption
            t={t}
            start={2.4}
            lines={['SEU TREINO NÃO', 'PRECISA FICAR PARADO.']}
            y={169}
            size={34}
            accent={1}
          />
        ) : t >= 4.35 ? (
          <Caption
            t={t}
            start={4.35}
            lines={['TROCA O EXERCÍCIO', 'NO GYMMR']}
            y={169}
            size={39}
            accent={1}
          />
        ) : null}
      </Toon>
    </AbsoluteFill>
  )
}
function End() {
  const t = useCurrentFrame() / fps
  return (
    <Toon>
      <Rays t={t} />
      <circle cx="270" cy="462" r={240 * pop(t * 4 + 0.2)} fill={milk} {...pen} />
      <g transform={`translate(270 ${440 - 12 * wave(t)}) scale(${1.37 * pop(t * 5 + 0.3)})`}>
        <Mascot t={t} pose="lift" look={-0.35} />
      </g>
      <g transform="translate(270 715) rotate(-4)">
        <rect x="-197" y="-54" width="394" height="108" fill={milk} rx="53" {...pen} />
        <g transform="translate(-120 6) scale(1.26)">
          <Logo />
        </g>
      </g>
      <Caption t={t} lines={['E BORA', 'TREINAR!']} y={147} size={57} accent={1} />
      <path d={star} transform="translate(77 299)" fill="white" />
      <path d={star} transform="translate(446 283)" fill={gold} stroke={ink} strokeWidth="3" />
    </Toon>
  )
}
const Film = () => (
  <AbsoluteFill style={{ backgroundColor: milk }}>
    <Sequence name="O dono do supino" durationInFrames={660}>
      <Dialogue />
    </Sequence>
    <Sequence name="Aparelho ocupado" from={660} durationInFrames={188}>
      <Demo />
    </Sequence>
    <Sequence name="Bora treinar" from={848} durationInFrames={52}>
      <End />
    </Sequence>
    <Audio src={staticFile('som.mp3')} />
  </AbsoluteFill>
)
const Root = () => (
  <Composition
    id="Espera"
    component={Film}
    width={1080}
    height={1920}
    fps={fps}
    durationInFrames={900}
  />
)
registerRoot(Root)

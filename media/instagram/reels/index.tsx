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
import { Mascot, Logo } from './Art'
import { ink, red, milk, gold, wave, ramp, ease, pen } from './desenho'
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
  accent = 0,
  y = 752,
  size = 42,
}: {
  lines: string[]
  accent?: number
  y?: number
  size?: number
}) {
  return (
    <g transform={`translate(259 ${y})`} textAnchor="middle">
      {lines.map((line, i) => (
        <text
          key={i}
          y={(i - (lines.length - 1) / 2) * size + size * 0.29}
          fontSize={size}
          stroke={ink}
          strokeWidth={size * 0.18}
          strokeLinejoin="round"
          paintOrder="stroke"
          fill={i === accent ? gold : 'white'}
        >
          {line}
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
      {t < 2.38 && (
        <g
          transform="translate(261 151) rotate(-4)"
          textAnchor="middle"
          strokeLinejoin="round"
          stroke={ink}
          strokeWidth="10"
          paintOrder="stroke"
        >
          <text fontSize="48" y="-13" fill={milk}>
            O DONO
          </text>
          <text fontSize="58" y="39" fill={gold}>
            DO SUPINO
          </text>
        </g>
      )}
      {t < 0.92 ? (
        <Caption lines={['Ô, IRMÃO!']} y={751} />
      ) : t < 2.38 ? (
        <Caption lines={['FALTAM QUANTAS', 'SÉRIES AÍ?']} size={41} accent={1} />
      ) : t < 4.11 ? (
        <Caption lines={['SÓ MAIS DUAS,', 'CHEFE.']} />
      ) : t < 5.27 ? (
        <Caption lines={['AH, BELEZA!']} />
      ) : t < 12.32 ? (
        <Passage t={t} />
      ) : t < 14.04 ? (
        <Caption lines={['E AGORA,', 'MEU FILHO?']} accent={1} />
      ) : t < 15.05 ? (
        <Caption lines={['FALTA QUANTO?']} />
      ) : t < 16.19 ? (
        <Caption lines={['SÓ MAIS DUAS.']} />
      ) : t < 16.46 ? null : t < 17.61 ? (
        <Caption lines={['DUAS SÉRIES?']} />
      ) : t < 17.98 ? null : t < 18.98 ? (
        <Caption lines={['NÃO, PÔ.']} />
      ) : t < 20.14 ? (
        <Caption lines={['DOIS VÍDEOS.']} size={53} />
      ) : t < 20.18 ? null : t < 21.74 ? (
        <Caption lines={['AI, MEU DEUS...']} />
      ) : null}
    </Toon>
  )
}
// The same paper calendar stays in place. Each new sheet folds over the rings.
function Passage({ t }: { t: number }) {
  const i = t < 7.23 ? 0 : t < 9.04 ? 1 : t < 10.69 ? 2 : 3
  const start = [5.32, 7.23, 9.04, 10.69][i]
  const flip = ease((t - start) / 0.29)
  const time = ['5 MINUTOS', '3 MESES', '10 ANOS', '40 ANOS']
  return (
    <g
      transform={`translate(152 ${100 - 180 * (1 - ease((t - 5.29) * 4))}) rotate(-5)`}
      textAnchor="middle"
      {...pen}
    >
      <rect x="-105" y="10" width="210" height="96" rx="9" fill="#d8a472" />
      <rect x="-105" y="0" width="210" height="99" rx="9" fill={milk} />
      <path d="M-105 31V7Q-105 0 -96 0H96Q105 0 105 7V31Z" fill="#df451c" />
      <text y="63" fontSize={i === 0 ? 32 : 36} fill={ink} stroke="none">
        {time[i]}
      </text>
      <text
        y="87"
        fontFamily="Mona Sans Variable"
        letterSpacing="2"
        fontSize="17"
        fontWeight="900"
        stroke="none"
        fill="#a43b22"
      >
        DEPOIS
      </text>
      {i !== 0 && flip < 1 && (
        <g transform={`translate(0 31) scale(1 ${Math.cos(flip * Math.PI)})`}>
          <path
            fill={flip > 0.5 ? '#f9e1c6' : milk}
            d={`M-104 0H104V63Q${-12 - 50 * flip} ${68 + 45 * flip} -104 65Z`}
          />
          {flip < 0.5 && (
            <text y="39" fontSize="30" stroke="none" fill={ink}>
              {time[i - 1]}
            </text>
          )}
        </g>
      )}
      {[-67, 67].map((k) => (
        <rect key={k} x={k - 6} y="-11" width="12" height="29" fill="#efddc3" rx="6" />
      ))}
    </g>
  )
}
function BrandPaper({ t }: { t: number }) {
  return (
    <>
      <rect width="540" height="960" fill={red} />
      <g fill="none" stroke={milk} strokeWidth="2.5" opacity=".84" transform={`translate(${t * 8} 0)`}>
        {[0, 1, 2, 3, 4].map((i) => (
          <path key={i} d="M-300 0C100 20 85 560 730 639" transform={`translate(0 ${i * 70})`} />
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
  const w = 330 + zoom * 322 + hit * 131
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
        <BrandPaper t={t} />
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
              fillOpacity={0.08}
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
        {t >= 0.77 && t < 2.4 ? (
          <Caption lines={['O APARELHO', 'TÁ OCUPADO?']} y={171} size={41} accent={1} />
        ) : t >= 2.4 && t < 4.51 ? (
          <Caption lines={['SEU TREINO NÃO', 'PRECISA FICAR PARADO.']} y={162} size={34} accent={1} />
        ) : t >= 4.51 ? (
          <Caption lines={['TROCA O EXERCÍCIO', 'NO GYMMR']} y={162} size={39} accent={1} />
        ) : null}
      </Toon>
    </AbsoluteFill>
  )
}
function End() {
  const t = useCurrentFrame() / fps
  return (
    <Toon>
      <BrandPaper t={t} />
      <circle cx="270" cy="452" r={245} fill={milk} {...pen} />
      <g transform={`translate(270 ${443 - 5 * wave(t)}) scale(1.34)`}>
        <Mascot t={t} pose="lift" look={-0.35} />
      </g>
      <Caption lines={['E BORA TREINAR!']} y={148} size={49} />
      <g transform="translate(270 733)">
        <rect x="-174" y="-48" width="348" height="96" fill={milk} rx="48" {...pen} />
        <g transform="translate(-113 6) scale(1.2)">
          <Logo />
        </g>
      </g>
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

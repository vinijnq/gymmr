import {
  AbsoluteFill,
  Composition,
  Still,
  Sequence,
  registerRoot,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { ink, red, milk, gold, wave, ramp, ease, pen } from '../desenho'
import { Logo } from '../Art'
import { Mascote } from './Mascote'
import { Impact, Paint } from './Sala'
import { Leo, Parceiro, Consulta } from './Dupla'
import { Academia, Stories, Amigo, Memoria } from './Cenas'
import texto from './falas.json'

function Fala({ t }: { t: number }) {
  const index = texto.findIndex((c) => t >= c.inicio && t < c.fim)
  if (index < 0 || t >= 34.4) return null
  const { linhas, inicio } = texto[index]
  const explode = t >= 23 && t < 27.6
  const y = t >= 28 && t < 32 ? 748 : 741
  const size = Math.min(explode ? 60 : 48, 750 / Math.max(...linhas.map((s) => s.length)))
  const a = ease(ramp(t, inicio, inicio + 0.117))
  return (
    <g
      transform={`translate(258 ${y + (1 - a) * 10}) scale(${0.95 + 0.05 * a}) rotate(${explode ? -3 : 0})`}
      fontSize={size}
      textAnchor="middle"
      stroke="#150f20"
      strokeWidth={size * 0.18}
      strokeLinejoin="round"
      paintOrder="stroke"
    >
      {linhas.map((s, i) => (
        <text
          key={i}
          y={size * (i - (linhas.length - 1) / 2 + 0.3)}
          fill={i === linhas.length - 1 ? gold : 'white'}
        >
          {s}
        </text>
      ))}
    </g>
  )
}

function Fim({ t }: { t: number }) {
  const k = t - 34.4
  return (
    <>
      <rect width="540" height="960" fill="#090810" />
      <circle cx="270" cy="447" r="353" fill="url(#luz)" opacity={0.09 * ease(k)} />
      <g transform={`translate(266 387) rotate(${-5 + ease(k) * 2})`} textAnchor="middle">
        {texto[texto.length - 1].linhas.map((s, i) => {
          const p = ease(ramp(k, [0, 1.12, 1.76, 2.38][i], [0.21, 1.31, 1.94, 2.6][i]))
          return (
            <text
              key={s}
              y={[-69, 3, 116, 195][i]}
              fontSize={[54, 61, 102, 56][i]}
              fill={i < 2 ? milk : gold}
              letterSpacing="-1.7"
              transform={`scale(${0.85 + 0.15 * p})`}
              opacity={p}
            >
              {s}
            </text>
          )
        })}
      </g>
      <g
        transform={`translate(262 ${168 + 7 * wave(k * 0.78)}) scale(${ease(k / 0.4)}) rotate(-8)`}
      >
        <rect x="-65" y="-51" width="130" height="106" rx="14" fill={milk} />
        <path d="M-65-29Q-65-51-51-51H50Q65-51 65-29V-20H-65Z" fill={red} />
        <path d="M-35-64V-38M35-64V-38" strokeWidth="12" strokeLinecap="round" stroke="#d0c9d0" />
        <text y="30" textAnchor="middle" fontSize="38" fill={ink}>
          PERNA
        </text>
        <path d="M-59 38L58-9" strokeWidth="9" stroke={red} strokeLinecap="round" />
      </g>
      <g opacity={ease(ramp(k, 2.54, 3.06))} transform="translate(173 719) scale(.94)">
        <Logo color="white" />
      </g>
    </>
  )
}
function Canvas({ children }: { children: React.ReactNode }) {
  return (
    <svg
      viewBox="0 0 540 960"
      style={{ position: 'absolute', background: '#170f27', fontFamily: 'Lilita One' }}
      width="1080"
      height="1920"
    >
      <Paint />
      {children}
    </svg>
  )
}
function Cena({ start, Action }: { start: number; Action: React.ComponentType<{ t: number }> }) {
  const t = start + useCurrentFrame() / useVideoConfig().fps
  const flash = Math.max(...[8.67, 11.6, 19, 24.5].map((c) => 1 - ramp(Math.abs(c - t), 0, 0.118)))
  return (
    <Canvas>
      <Action t={t} />
      <rect width="540" height="960" fill="url(#vinheta)" opacity=".76" />
      <Fala t={t} />
      {flash > 0 && <rect width="540" height="960" fill="#fff7d6" opacity={flash * 0.84} />}
    </Canvas>
  )
}
function Filme() {
  return (
    <AbsoluteFill>
      <Sequence name="Já superei" durationInFrames={260}>
        <Cena start={0} Action={Academia} />
      </Sequence>
      <Sequence name="O story do Léo" from={260} durationInFrames={143}>
        <Cena start={260 / 30} Action={Stories} />
      </Sequence>
      <Sequence name="Pera, pera" from={403} durationInFrames={34}>
        <Cena start={403 / 30} Action={Academia} />
      </Sequence>
      <Sequence name="Rebobina" from={437} durationInFrames={27}>
        <Cena start={437 / 30} Action={Stories} />
      </Sequence>
      <Sequence name="O parceiro" from={464} durationInFrames={29}>
        <Cena start={464 / 30} Action={Academia} />
      </Sequence>
      <Sequence name="Ele mesmo" from={493} durationInFrames={30}>
        <Cena start={493 / 30} Action={Amigo} />
      </Sequence>
      <Sequence name="Parceiro?" from={523} durationInFrames={47}>
        <Cena start={523 / 30} Action={Academia} />
      </Sequence>
      <Sequence name="O convênio" from={570} durationInFrames={75}>
        <Cena start={19} Action={Consulta} />
      </Sequence>
      <Sequence name="Por quê?" from={645} durationInFrames={90}>
        <Cena start={21.5} Action={Academia} />
      </Sequence>
      <Sequence name="O joelho" from={735} durationInFrames={49}>
        <Cena start={24.5} Action={Memoria} />
      </Sequence>
      <Sequence name="Só mais duas" from={784} durationInFrames={248}>
        <Cena start={784 / 30} Action={Academia} />
      </Sequence>
      <Sequence name="Manda pro amigo" from={1032} durationInFrames={138}>
        <Cena start={34.4} Action={Fim} />
      </Sequence>
      <Audio src={staticFile('milagre.mp3')} />
    </AbsoluteFill>
  )
}
function Capa() {
  return (
    <Canvas>
      <rect width="540" height="960" fill="url(#entardecer)" />
      <Impact t={0.23} />
      <circle cx="253" cy="402" r="358" fill="url(#brilho)" opacity=".68" />
      <g transform="translate(405 456) scale(.84)">
        <Parceiro t={0.44} />
      </g>
      <g transform="translate(150 450) scale(.94)">
        <Leo t={1} smile />
      </g>
      <path d="M0 588L540 656V970H0Z" fill="#21132e" {...pen} />
      <g transform="translate(246 596) scale(1.28)">
        <Mascote t={13.34} />
      </g>
      <rect width="540" height="960" fill="url(#vinheta)" />
      <g
        transform="translate(265 219) rotate(-5)"
        textAnchor="middle"
        fill={milk}
        stroke={ink}
        strokeWidth="16"
        paintOrder="stroke"
        strokeLinejoin="round"
      >
        <text fontSize="80">A TRAIÇÃO</text>
        <text fontSize="69" y="65" fill={gold}>
          DO LEG DAY
        </text>
      </g>
      <g transform="translate(84 99) scale(.76)">
        <path
          d="M252 373Q217 321 194 366Q178 400 251 442L237 407L261 394L243 381Z"
          fill={red}
          {...pen}
        />
        <path
          d="M264 375Q306 315 327 370Q330 403 265 444L250 415L274 397L258 381Z"
          fill={red}
          {...pen}
        />
      </g>
      <g transform="translate(171 840) scale(.96)">
        <rect x="-50" y="-49" width="306" height="90" rx="46" fill={milk} {...pen} />
        <Logo />
      </g>
    </Canvas>
  )
}
function Root() {
  return (
    <>
      <Composition
        id="Milagre"
        component={Filme}
        width={1080}
        height={1920}
        durationInFrames={1170}
        fps={30}
      />
      <Still id="CapaMilagre" component={Capa} width={1080} height={1920} />
    </>
  )
}
registerRoot(Root)

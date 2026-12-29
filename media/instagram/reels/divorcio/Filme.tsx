import {
  AbsoluteFill,
  Composition,
  Still,
  Sequence,
  registerRoot,
  useCurrentFrame,
  useVideoConfig,
  staticFile,
} from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { gold, ink, milk, pen, ease } from '../desenho'
import { Logo } from '../Art'
import { Palette, House } from './Noite'
import { Home, Custody, Finale } from './Cenas'
import { Memories, Print } from './Memoria'
import { Star } from './Atores'

function Words({
  rows,
  y = 730,
  size = 43,
  last = gold,
}: {
  rows: string[]
  y?: number
  size?: number
  last?: string
}) {
  return (
    <g textAnchor="middle" transform={`translate(259 ${y})`}>
      {rows.map((s, i) => (
        <text
          key={s}
          fontSize={size}
          fill={i === rows.length - 1 ? last : 'white'}
          y={(i - (rows.length - 1) / 2 + 0.31) * size}
          stroke={ink}
          strokeWidth={size * 0.19}
          strokeLinejoin="round"
          paintOrder="stroke"
        >
          {s}
        </text>
      ))}
    </g>
  )
}
function Sub({ t }: { t: number }) {
  if (t < 2.28) return null
  if (t < 3.94) return <Words rows={['IH, LÁ VEM...']} />
  if (t < 6.6) return null
  if (t < 7.9) return <Words rows={['COMO ASSIM?']} size={49} />
  if (t < 9.9) return null
  if (t < 12.19) return <Words rows={['DOIS ANOS DE', 'PARCERIA, MANO...']} size={39} y={756} />
  if (t < 13.99) return <Words rows={['CÊ FALOU QUE', 'A GENTE IA FICAR']} size={40} y={756} />
  if (t < 15.6) return <Words rows={['GIGANTE JUNTO!']} size={47} y={755} />
  if (t < 16.83) return <Words rows={['E...']} />
  if (t < 18.2) return <Words rows={['O NOSSO', 'PRÉ-TREINO?']} y={743} />
  if (t < 20.26) return <Words rows={['VAI FICAR', 'COM QUEM?']} size={51} y={766} />
  if (t < 21.77) return <Words rows={['A GENTE PODE', 'FAZER...']} />
  if (t < 23.8)
    return (
      <Words
        rows={['GUARDA', 'COMPARTILHADA.']}
        size={43}
        y={730 - 287 * ease((t - 22.12) / 0.28)}
      />
    )
  if (t < 25.8) return <Words rows={['TERÇA E QUINTA', 'É MEU.']} size={42} y={767} />
  if (t < 28.28) return <Words rows={['SEU PARCEIRO', 'PODE TE ABANDONAR.']} y={196} size={37} />
  return (
    <g transform={`translate(0 ${22 * (1 - ease((t - 28.28) * 5))})`}>
      <rect x="73" y="105" height="122" width="394" rx="61" fill={milk} {...pen} />
      <g transform="translate(130 173) scale(1.46)">
        <Logo />
      </g>
      <Words rows={['NÃO.']} y={283} size={74} />
    </g>
  )
}
function Canvas({ children }: { children: React.ReactNode }) {
  return (
    <svg
      viewBox="0 0 540 960"
      width="1080"
      height="1920"
      style={{ position: 'absolute', inset: 0, fontFamily: 'Lilita One', background: '#291629' }}
    >
      <Palette />
      {children}
    </svg>
  )
}
function Shot({ start, Scene }: { start: number; Scene: React.ComponentType<{ t: number }> }) {
  const { fps } = useVideoConfig()
  const t = useCurrentFrame() / fps + start
  const flare = 1 - Math.min(1, Math.abs(t - 9.7) / 0.19)
  return (
    <Canvas>
      <Scene t={t} />
      <rect width="540" height="960" fill="url(#edges)" opacity=".78" />
      <Sub t={t} />
      {flare > 0 && <rect width="540" height="960" fill={milk} opacity={flare} />}
    </Canvas>
  )
}
function Film() {
  return (
    <AbsoluteFill>
      <Sequence name="As mensagens do Léo" durationInFrames={291}>
        <Shot Scene={Home} start={0} />
      </Sequence>
      <Sequence name="Dois anos de parceria" from={291} durationInFrames={177}>
        <Shot Scene={Memories} start={9.7} />
      </Sequence>
      <Sequence name="O pré-treino" from={468} durationInFrames={141}>
        <Shot Scene={Home} start={15.6} />
      </Sequence>
      <Sequence name="A proposta" from={609} durationInFrames={105}>
        <Shot Scene={Custody} start={20.3} />
      </Sequence>
      <Sequence name="O acordo" from={714} durationInFrames={60}>
        <Shot Scene={Home} start={23.8} />
      </Sequence>
      <Sequence name="Gymmr" from={774} durationInFrames={126}>
        <Shot Scene={Finale} start={25.8} />
      </Sequence>
      <Audio src={staticFile('divorcio.mp3')} />
    </AbsoluteFill>
  )
}
function Cover() {
  return (
    <Canvas>
      <House t={2} />
      <g transform="translate(366 453) rotate(11) scale(.59)">
        <Print t={13.22} i={1} />
      </g>
      <g transform="translate(180 512) scale(1.48)">
        <Star t={19.96} />
      </g>
      <rect width="540" height="960" fill="url(#edges)" />
      <g transform="translate(0 24) rotate(-5 260 210)">
        <Words rows={['O DIVÓRCIO']} y={172} size={81} last={milk} />
        <Words rows={['DA MAROMBA']} y={247} size={65} />
      </g>
      <g transform="translate(270 780)">
        <rect x="-136" y="-37" width="272" height="75" rx="39" fill={milk} {...pen} />
        <g transform="translate(-94 5) scale(.97)">
          <Logo />
        </g>
      </g>
    </Canvas>
  )
}
function Root() {
  return (
    <>
      <Composition
        id="Divorcio"
        component={Film}
        width={1080}
        height={1920}
        durationInFrames={900}
        fps={30}
      />
      <Still id="CapaDivorcio" component={Cover} width={1080} height={1920} />
    </>
  )
}
registerRoot(Root)

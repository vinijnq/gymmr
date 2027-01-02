import {
  AbsoluteFill,
  Sequence,
  Composition,
  Still,
  registerRoot,
  staticFile,
  useVideoConfig,
  useCurrentFrame,
} from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { Defs, Dourado } from './Palco'
import { Banco, Capa, Corrida, Festa, Ficha, Final, Folhinha, Vazio, Virada } from './Cenas'
import { milk, ramp, ease } from '../desenho'
const falas: [number, number, string[]][] = [
  [3.2, 3.72, ['MANO...']],
  [3.72, 5.42, ['A GENTE', 'CONSEGUIU!']],
  [5.42, 6.49, ['ACHEI QUE ESSE DIA']],
  [6.49, 7.89, ['NUNCA FOSSE', 'CHEGAR.']],
  [20.4, 21.55, ['OLHA ISSO, LÉO!']],
  [21.55, 22.15, ['HAHAHA!']],
  [22.15, 23.07, ['EU VOU CONSEGUIR']],
  [23.07, 24.44, ['TREINAR PEITO!']],
  [29.52, 31.04, ['SÓ MAIS DUAS,', 'CHEFE.']],
]
function Texto({ t }: { t: number }) {
  const sub = falas.find(([a, b]) => a <= t && b > t)
  if (!sub) return null
  const [a, , ls] = sub
  const d = ease((t - a) / 0.13)
  return (
    <g transform={`translate(258 ${730 + (1 - d) * 12}) scale(${0.93 + 0.07 * d})`}>
      {ls.map((s, i) => (
        <Dourado
          key={s}
          x={0}
          s={s}
          y={(i - (ls.length - 1) * 0.5) * 54}
          size={Math.min(56, 810 / s.length)}
          cor={i === ls.length - 1 ? undefined : milk}
        />
      ))}
    </g>
  )
}
function Tela({ children }: { children: React.ReactNode }) {
  return (
    <svg
      width="1080"
      height="1920"
      viewBox="0 0 540 960"
      style={{ fontFamily: 'Lilita One', position: 'absolute', background: '#100b25' }}
    >
      <Defs />
      {children}
    </svg>
  )
}
function Cena({ start, Arte }: { start: number; Arte: React.ComponentType<{ t: number }> }) {
  const t = (start + useCurrentFrame()) / useVideoConfig().fps
  const luz = Math.max(...[11.9, 14.166, 15.9].map((a) => 1 - ramp(Math.abs(t - a), 0, 0.13)))
  return (
    <Tela>
      <Arte t={t} />
      <rect width="540" height="960" opacity=".63" fill="url(#borda)" />
      <Texto t={t} />
      {luz > 0 && <rect width="540" height="960" fill="#fff8de" opacity={luz * 0.81} />}
    </Tela>
  )
}
function Filme() {
  return (
    <AbsoluteFill>
      <Sequence name="A contagem" durationInFrames={357}>
        <Cena Arte={Festa} start={0} />
      </Sequence>
      <Sequence name="Feliz fevereiro" from={357} durationInFrames={68}>
        <Cena Arte={Virada} start={357} />
      </Sequence>
      <Sequence name="O calendário" from={425} durationInFrames={52}>
        <Cena Arte={Folhinha} start={425} />
      </Sequence>
      <Sequence name="Todo mundo sumiu" from={477} durationInFrames={126}>
        <Cena Arte={Vazio} start={477} />
      </Sequence>
      <Sequence name="A corrida" from={603} durationInFrames={220}>
        <Cena Arte={Corrida} start={603} />
      </Sequence>
      <Sequence name="Ele ainda está aqui" from={823} durationInFrames={107}>
        <Cena Arte={Banco} start={823} />
      </Sequence>
      <Sequence name="A ficha cai" from={930} durationInFrames={33}>
        <Cena Arte={Ficha} start={930} />
      </Sequence>
      <Sequence name="Manda pro amigo" from={963} durationInFrames={147}>
        <Cena Arte={Final} start={963} />
      </Sequence>
      <Audio src={staticFile('virada.mp3')} />
    </AbsoluteFill>
  )
}
function Poster() {
  return (
    <Tela>
      <Capa />
    </Tela>
  )
}
function Root() {
  return (
    <>
      <Composition
        id="Virada"
        component={Filme}
        fps={30}
        durationInFrames={1110}
        width={1080}
        height={1920}
      />
      <Still id="CapaVirada" component={Poster} width={1080} height={1920} />
    </>
  )
}
registerRoot(Root)

import { AbsoluteFill, Composition, Still, registerRoot, staticFile, useCurrentFrame } from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/mona-sans/index.css'
import { Capa, DURACAO, FPS, Quadro } from './Quadro'

function Filme() {
  return (
    <AbsoluteFill>
      <Quadro t={useCurrentFrame() / FPS} />
      <Audio src={staticFile('renan.mp3')} />
    </AbsoluteFill>
  )
}
registerRoot(() => (
  <>
    <Composition
      id="Renan"
      component={Filme}
      width={1080}
      height={1920}
      fps={FPS}
      durationInFrames={Math.round(DURACAO * FPS)}
    />
    <Still id="CapaRenan" component={Capa} width={1080} height={1920} />
  </>
))

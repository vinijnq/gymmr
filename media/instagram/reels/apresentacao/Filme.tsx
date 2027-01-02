import {
  AbsoluteFill,
  Composition,
  Still,
  Sequence,
  registerRoot,
  staticFile,
  useVideoConfig,
} from 'remotion'
import { Audio } from '@remotion/media'
import '@fontsource-variable/mona-sans/index.css'
import { Intro, Focus, Session, Chat } from './Treino'
import { Meal, Progress, Story, End } from './Resultado'
import { Vista, useSeconds, move } from './Palco'
import type { SceneName } from '../../../../server/web/landscape'

function Shot({
  place,
  duration,
  children,
  opening = false,
  final = false,
}: {
  place: SceneName
  duration: number
  children: React.ReactNode
  opening?: boolean
  final?: boolean
}) {
  const t = useSeconds()
  const enter = opening ? 1 : move(t, 0, 0.5)
  const exit = final ? 0 : move(t, duration - 0.5, duration)
  // Shrink toward the center during the handoff. Keep both devices inside the frame.
  const entering = 1 - enter
  // Match on the beat instead of dissolving two sets of type over each other.
  const { fps } = useVideoConfig()
  const change = Math.round(0.25 * fps) / fps
  const visible = (opening || t >= change) && (final || t < duration - 0.5 + change)
  const zoom = final ? 1 : 1 - 0.18 * entering - 0.17 * exit
  return (
    <AbsoluteFill>
      <AbsoluteFill style={{ opacity: enter }}>
        <Vista place={place} t={t} final={final} />
      </AbsoluteFill>
      <AbsoluteFill
        style={{
          transform: `scale(${zoom})`,
          opacity: visible ? 1 : 0,
          zIndex: 1,
        }}
      >
        {children}
      </AbsoluteFill>
    </AbsoluteFill>
  )
}
const style = {
  fontFamily: 'Mona Sans Variable',
  color: '#fff',
  background: '#10081a',
  overflow: 'hidden',
} as const
function Movie() {
  const { fps } = useVideoConfig()
  return (
    <AbsoluteFill style={style}>
      <Sequence name="Conheça o Gymmr" durationInFrames={Math.round(3.75 * fps)}>
        <Shot opening place="sunset" duration={3.75}>
          <Intro />
        </Shot>
      </Sequence>
      <Sequence name="Foco" from={Math.round(3.25 * fps)} durationInFrames={3.5 * fps}>
        <Shot place="dusk" duration={3.5}>
          <Focus />
        </Shot>
      </Sequence>
      <Sequence name="Treino guiado" from={Math.round(6.25 * fps)} durationInFrames={5 * fps}>
        <Shot place="sunset" duration={5}>
          <Session />
        </Shot>
      </Sequence>
      <Sequence name="Treinador" from={Math.round(10.75 * fps)} durationInFrames={5 * fps}>
        <Shot place="night" duration={5}>
          <Chat />
        </Shot>
      </Sequence>
      <Sequence name="Diário alimentar" from={Math.round(15.25 * fps)} durationInFrames={4.5 * fps}>
        <Shot place="valley" duration={4.5}>
          <Meal />
        </Shot>
      </Sequence>
      <Sequence name="Progresso mensal" from={Math.round(19.25 * fps)} durationInFrames={4.5 * fps}>
        <Shot place="valley" duration={4.5}>
          <Progress />
        </Shot>
      </Sequence>
      <Sequence name="Compartilhar" from={Math.round(23.25 * fps)} durationInFrames={5 * fps}>
        <Shot place="dusk" duration={5}>
          <Story />
        </Shot>
      </Sequence>
      <Sequence name="Android" from={Math.round(27.75 * fps)}>
        <Shot place="sunset" duration={2.25} final>
          <End />
        </Shot>
      </Sequence>
      <Audio src={staticFile('ritmo.wav')} />
    </AbsoluteFill>
  )
}
function Cover() {
  return (
    <AbsoluteFill style={style}>
      <Vista place="sunset" t={2} />
      <Intro cover />
    </AbsoluteFill>
  )
}
function Root() {
  return (
    <>
      <Composition
        id="GymmrApp"
        component={Movie}
        width={1080}
        height={1920}
        durationInFrames={900}
        fps={30}
      />
      <Still id="CapaApp" component={Cover} width={1080} height={1920} />
    </>
  )
}
registerRoot(Root)

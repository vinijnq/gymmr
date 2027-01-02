import { useLayoutEffect, useMemo, useRef, type ReactNode, type CSSProperties } from 'react'
import {
  AbsoluteFill,
  Img,
  staticFile,
  Easing,
  interpolate,
  useCurrentFrame,
  useVideoConfig,
} from 'remotion'
import { landscape, scenes, type SceneName } from '../../../../server/web/landscape'
import { Pen } from '../../../../server/web/pen'

export function useSeconds() {
  return useCurrentFrame() / useVideoConfig().fps
}
export const ramp = (t: number, start: number, end: number) =>
  interpolate(t, [start, end], [0, 1], { extrapolateLeft: 'clamp', extrapolateRight: 'clamp' })
const swing = Easing.bezier(0.64, 0, 0.21, 1)
export const move = (t: number, start: number, end: number) => swing(ramp(t, start, end))
export const slide = (t: number, start: number, end: number) => 1 - (1 - ramp(t, start, end)) ** 4
export const abs = { position: 'absolute' } as const
export const color = {
  sunset: '#ffac69',
  dusk: '#ffa0d1',
  valley: '#96f0b3',
  night: '#b0baff',
  beach: '#9ae9fb',
}
export function Vista({
  place,
  t,
  final = false,
}: {
  place: SceneName
  t: number
  final?: boolean
}) {
  const ref = useRef<HTMLCanvasElement>(null)
  const w = 198,
    h = 322
  const draw = useMemo(
    () => landscape(scenes[place], w, h, final ? 'athlete' : 'guest', 0.71),
    [place, final],
  )
  useLayoutEffect(() => {
    const pen = new Pen(w, h)
    draw(
      pen,
      Math.floor(12 * t),
      final ? 0.07 + 0.17 * slide(t, 0, 3) : 0.39 + 0.09 * Math.sin(t),
      0.5 - 0.5 * Math.cos(t * Math.PI),
    )
    ref.current!.getContext('2d')!.putImageData(pen.image, 0, 0)
  }, [draw, t, final])
  return (
    <AbsoluteFill style={{ backgroundColor: '#140f1b', overflow: 'hidden' }}>
      <canvas
        ref={ref}
        width={w}
        height={h}
        style={{
          ...abs,
          width: 1230,
          height: 2000,
          imageRendering: 'pixelated',
          left: -75 + 47 * Math.sin(0.42 * t),
          top: -38,
          scale: final ? 1 : 1.09 + 0.022 * Math.cos(1.17 * t),
        }}
      />
      <AbsoluteFill
        style={{
          background: final
            ? 'linear-gradient(#100a29c9,#100a2900 47%)'
            : 'linear-gradient(180deg,#100a21d9 0%,#0a051960 29%,#10051d11 56%,#0f051241 90%)',
        }}
      />
    </AbsoluteFill>
  )
}
export function Brand({
  width = 300,
  top = 144,
  alpha = 1,
}: {
  width?: number
  top?: number
  alpha?: number
}) {
  return (
    <div
      style={{
        ...abs,
        left: (1080 - width) / 2,
        top,
        width,
        opacity: alpha,
        display: 'flex',
        alignItems: 'center',
        gap: width * 0.04,
        fontSize: width * 0.258,
        fontWeight: 830,
        lineHeight: 1,
        letterSpacing: '-.07em',
      }}
    >
      <svg
        viewBox="0 0 13 13"
        width={width * 0.175}
        style={{ flexShrink: 0, marginTop: width * 0.025 }}
      >
        <path fill="white" d="M13 0v13H0V8h4V4h5V0z" />
        <path fill="#ff5825" d="M0 0h4v4H0z" />
      </svg>
      gymmr
    </div>
  )
}
export function Head({
  t,
  a,
  b,
  accent,
  top = 176,
  size = 111,
  alpha = 1,
}: {
  t: number
  a: string
  b: string
  accent: string
  top?: number
  size?: number
  alpha?: number
}) {
  return (
    <div
      style={{
        ...abs,
        top,
        width: 1080,
        opacity: alpha,
        textAlign: 'center',
        fontWeight: 765,
        letterSpacing: '-.065em',
        fontSize: size,
        lineHeight: 1.02,
        textShadow: '0 5px 34px #1b071736',
      }}
    >
      {[a, b].map((s, i) => {
        const p = slide(t, i * 0.105, 0.52 + i * 0.105)
        return (
          <div
            key={i}
            style={{
              color: i ? accent : 'white',
              opacity: p,
              transform: 'translateY(' + (1 - p) * 85 + 'px)',
            }}
          >
            {s}
          </div>
        )
      })}
    </div>
  )
}
export const Screen = ({ name, style }: { name: string; style?: CSSProperties }) => (
  <Img
    src={staticFile(name + '.png')}
    style={{ ...abs, left: 0, top: 0, width: 1078, height: 2338, ...style }}
  />
)
type Camera = { x?: number; center?: number; w: number; z?: number; yaw?: number; pitch?: number }
export function Device({
  x = 540,
  center = 1050,
  detail,
  w,
  z = 0,
  yaw = 0,
  pitch = 0,
  children,
}: { children: ReactNode; detail?: ReactNode } & Camera) {
  const sheen = 22 + yaw * 1.15
  const side = yaw * 1.45
  return (
    <div
      style={{
        ...abs,
        left: x - 539,
        top: center - 1169,
        width: 1078,
        height: 2338,
        transform: `perspective(3300px) scale3d(${w / 1078},${w / 1078},${w / 1078}) rotateZ(${z}deg) rotateY(${yaw}deg) rotateX(${pitch}deg)`,
      }}
    >
      <div
        style={{
          ...abs,
          inset: -38,
          borderRadius: 162,
          boxShadow: '0 46px 90px #14061877,0 6px 11px #08030cb0',
          background:
            'linear-gradient(#29262b,#ece9f3 7%,#655b61 15%,#141316 62%,#aba7a6 94%,#1c1518)',
          transform: 'translate(' + side + 'px,' + Math.abs(pitch) + 'px)',
        }}
      />
      {[510, 775, 998].map((y, i) => (
        <div
          key={y}
          style={{
            ...abs,
            left: i === 0 ? 1110 : -49,
            top: y,
            width: 16,
            height: i === 0 ? 276 : 170,
            borderRadius: 8,
            background: 'linear-gradient(#eee,#4b4447 10%,#0f0e13 96%,#cfc8dc)',
            border: '2px solid #312c37',
          }}
        />
      ))}
      <div
        style={{
          ...abs,
          inset: -40,
          borderRadius: 166,
          background: `linear-gradient(${110 + yaw}deg,#514a52,#c9c4bb 4%,#564953 7%,#252333 12%,#ded4d9 29%,#4d4448 52%,#151317 66%,#9b8c8e 87%,#e8e4ed 96%,#2a2632)`,
          border: '2px solid #25222c',
        }}
      />
      <div
        style={{
          ...abs,
          inset: -30,
          borderRadius: 156,
          background: '#08070a',
          boxShadow: '0 0 0 2px #131116, inset 0 0 0 3px #2f2a31',
        }}
      />
      <div
        style={{ ...abs, inset: 0, overflow: 'hidden', borderRadius: 126, background: '#120d17' }}
      >
        {children}
        <div
          style={{
            ...abs,
            inset: 0,
            background: `linear-gradient(118deg, #ffffff1c, transparent ${sheen + 20}%, transparent 76%, #ffffff09)`,
          }}
        />
        <div
          style={{
            ...abs,
            left: 514,
            top: 16,
            width: 50,
            height: 50,
            background:
              'radial-gradient(circle at 58% 42%,#222031 2%, #040308 29%, #0e0c14 50%,#030207 59%)',
            borderRadius: '50%',
          }}
        />
      </div>
      {detail}
    </div>
  )
}

// Pull the selected rows forward without moving the phone or its bottom navigation.
export function Detail({
  name,
  top,
  height,
  amount,
  accent,
  children,
}: {
  name: string
  top: number
  height: number
  amount: number
  accent: string
  children?: ReactNode
}) {
  if (amount <= 0) return null
  return (
    <div
      style={{
        ...abs,
        top,
        left: 40,
        width: 998,
        height,
        overflow: 'hidden',
        borderRadius: 46,
        transform: `scale(${1 + 0.59 * amount})`,
        boxShadow: `0 0 0 3px ${accent}99, 0 24px 58px #0009`,
        opacity: slide(amount, 0, 0.28),
      }}
    >
      <Screen name={name} style={{ left: -40, top: -top }} />
      {children}
    </div>
  )
}
export function Touch({ x, y, t }: { x: number; y: number; t: number }) {
  if (t < 0 || t > 0.5) return null
  const p = slide(t, 0, 0.48)
  return (
    <div
      style={{
        ...abs,
        left: x - 92,
        top: y - 92,
        width: 184,
        height: 184,
        border: '5px solid white',
        borderRadius: '100%',
        background: '#ffffff45',
        boxShadow: '0 0 1px 3px #19132244',
        opacity: 1 - ramp(t, 0.07, 0.46),
        scale: 0.17 + p * 0.88,
      }}
    />
  )
}

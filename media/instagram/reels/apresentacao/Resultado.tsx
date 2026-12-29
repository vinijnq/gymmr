import { AbsoluteFill } from 'remotion'
import {
  Brand,
  Device,
  Detail,
  Screen,
  Head,
  Touch,
  move,
  slide,
  color,
  abs,
  useSeconds,
} from './Palco'

export function Meal() {
  const t = useSeconds() - 0.25
  const near = move(t, -0.16, 1.18)
  const sheet = slide(t, 1.23, 1.91)
  const settle = move(t, 1.6, 3.75)
  return (
    <>
      <Device
        w={468 + 42 * near + 33 * settle}
        detail={
          <Detail
            name="food-meal"
            top={650}
            height={370}
            amount={move(t, 1.93, 2.46) * (1 - move(t, 3.25, 3.83))}
            accent={color.valley}
          />
        }
        center={1074 - 30 * near + 12 * settle}
        yaw={12 - 21 * near + 13 * settle}
        pitch={3 - 6 * near}
        z={6 - 9 * near + 4 * settle}
      >
        <Screen name="food" />
        <Touch x={120} y={2075} t={t - 0.93} />
        {sheet > 0 && (
          <>
            <Screen name="food-meal" style={{ clipPath: 'inset(0 0 1710px 0)', opacity: sheet }} />
            <Screen
              name="food-meal"
              style={{
                clipPath: 'inset(626px 0 0 0)',
                translate: '0 ' + (1 - sheet) * 1712 + 'px',
              }}
            />
          </>
        )}
      </Device>
      <Head
        t={t + 0.18}
        a="Registre a refeição"
        b="com uma foto."
        size={94}
        accent={color.valley}
      />
    </>
  )
}
export function Progress() {
  const t = useSeconds() - 0.25
  const p = move(t, 0.47, 2.18)
  const drift = move(t, 1.9, 4.15)
  const trace = slide(t, 0.54, 1.8)
  return (
    <>
      <Device
        w={461 + 77 * p + 3 * drift}
        detail={
          <Detail
            name="training-review"
            top={1374}
            height={330}
            amount={move(t, 1.86, 2.37) * (1 - move(t, 3.38, 3.91))}
            accent={color.valley}
          >
            <div
              style={{
                ...abs,
                left: 23,
                top: 6,
                width: 950,
                height: 103,
                borderRadius: 24,
                background: '#81ffc429',
                border: '3px solid #81ffc485',
                opacity: slide(t, 2.17, 2.66),
              }}
            />
          </Detail>
        }
        center={1075 - 30 * p + 10 * drift}
        z={-6 + 6 * p + 2 * drift}
        yaw={-16 + 20 * p + 3 * drift}
        pitch={4 - 6 * p}
      >
        <Screen name="training-review" />
        <div
          style={{
            ...abs,
            left: 63,
            top: 1380,
            width: 950,
            height: 103,
            borderRadius: 24,
            background: '#81ffc429',
            border: '3px solid #81ffc485',
            opacity: slide(t, 2.17, 2.66),
          }}
        />
        <Screen
          name="training-review"
          style={{
            filter: 'saturate(0)',
            opacity: 1 - trace,
            maskImage:
              'linear-gradient(transparent 490px,black 600px,black 1200px,transparent 1348px)',
          }}
        />
        {[0, 1, 2, 3, 4, 5].map((i) => {
          const up = slide(t, 0.87 + i * 0.105, 1.27 + i * 0.105)
          return (
            <div
              key={i}
              style={{
                ...abs,
                left: 60,
                width: 950,
                top: 1370 + i * 110,
                height: 110,
                background: '#081a1b',
                opacity: 0.96 * (1 - up),
              }}
            />
          )
        })}
      </Device>
      <Head t={t + 0.2} a="Veja onde" b="ganhou força." accent={color.valley} />
    </>
  )
}
export function Story() {
  const t = useSeconds() - 0.25
  const tilt = move(t, -0.3, 1.1)
  const p = move(t, 1.11, 1.61)
  const hero = move(t, 1.86, 2.74)
  const out = move(t, 3.86, 4.4)
  const w = 474 + 61 * tilt + 81 * hero
  return (
    <>
      <Device
        w={474 + 61 * tilt - 7 * hero}
        center={1073 - 18 * tilt}
        z={5 - 6 * tilt - 3 * hero}
        yaw={15 - 20 * tilt + 5 * hero}
      >
        {p < 1 && (
          <>
            <Screen name="history" />
            <Touch t={t - 0.79} x={529} y={1305} />
          </>
        )}
        {p > 0 && (
          <div style={{ ...abs, inset: 0, translate: (1 - p) * 1078 + 'px' }}>
            <Screen name="history-share" />
          </div>
        )}
      </Device>
      <AbsoluteFill style={{ background: '#160d28', opacity: hero * 0.4 }} />
      {hero > 0 && (
        <div
          style={{
            ...abs,
            top: 1055 - w * 0.745,
            left: 540 - w * 0.42,
            width: w * 0.84,
            height: w * 1.49,
            borderRadius: 38,
            overflow: 'hidden',
            opacity: slide(hero, 0, 0.2) * (1 - out),
            boxShadow: '0px 40px 90px #0b062d8f',
            transform: `rotate(${-2 + 6 * hero}deg) scale(${1 - 0.35 * out})`,
          }}
        >
          <div
            style={{
              ...abs,
              top: -w * 0.176,
              left: -w * 0.081,
              scale: w / 1078,
              transformOrigin: '0 0',
            }}
          >
            <Screen name="history-share" />
          </div>
        </div>
      )}
      <Head t={t + 0.2} a="Bateu recorde?" b="Posta nos stories." size={97} accent={color.dusk} />
    </>
  )
}
export function End() {
  const t = useSeconds() - 0.25
  const p = slide(t, -0.14, 0.46),
    q = slide(t, 0.09, 0.76)
  return (
    <>
      <Brand top={246 + 111 * (1 - p)} width={675 + 61 * p} alpha={p} />
      <div
        style={{
          ...abs,
          top: 499 + 62 * (1 - q),
          width: 1080,
          textAlign: 'center',
          fontSize: 57,
          fontWeight: 620,
          letterSpacing: '-.045em',
          opacity: q,
          textShadow: '0 3px 11px #41132099',
        }}
      >
        Baixe no Android
      </div>
    </>
  )
}

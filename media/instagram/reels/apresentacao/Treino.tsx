import { AbsoluteFill } from 'remotion'
import { Brand, Device, Screen, Head, Touch, move, slide, color, abs, useSeconds } from './Palco'

export function Intro({ cover = false }: { cover?: boolean }) {
  const t = useSeconds()
  const open = cover ? 1 : slide(t, 0.2, 1.48)
  const rise = cover ? 1 : slide(t, -0.54, 1.2)
  const drift = cover ? 0 : move(t, 1.9, 3.65)
  return (
    <>
      <Brand top={cover ? 168 : 129} width={258} />
      <Head
        a="Treino e dieta"
        b="no seu ritmo."
        top={cover ? 277 : 248}
        size={113}
        accent={color.sunset}
        t={cover ? 1 : t + 0.33}
      />
      {[-1, 1].map((side) => (
        <Device
          key={side}
          w={cover ? 511 : 473 + open * 24}
          top={780 - 126 * open + 38 * drift}
          x={540 + side * (125 + 305 * open)}
          z={side * (3 + 9 * open)}
          yaw={-side * 18}
          pitch={-4}
        >
          <Screen name={side < 0 ? 'today-night' : 'food'} />
          <AbsoluteFill style={{ backgroundColor: '#0b021e33' }} />
        </Device>
      ))}
      <Device
        top={cover ? 614 : 548 + 188 * (1 - rise) + 54 * open - 72 * drift}
        x={540 - 100 * (1 - rise)}
        w={cover ? 655 : 780 + 195 * (1 - rise) - 192 * open + 120 * drift}
        z={-14 * (1 - rise) + 2 * drift}
        pitch={4 - 4 * rise}
        yaw={24 * (1 - rise) - 8 * drift}
      >
        <Screen name="today" />
      </Device>
    </>
  )
}

export function Focus() {
  const t = useSeconds() - 0.25
  const zoom = move(t, 0.28, 1.17)
  const pan = move(t, 1.8, 3.14)
  const y = move(t, 0.04, 1.66)
  return (
    <>
      <Device
        w={664 + 208 * zoom - 80 * pan}
        top={538 - 467 * zoom - 18 * pan}
        z={-5 + 6 * zoom + 4 * pan}
        yaw={-18 + 22 * zoom + 10 * pan}
        pitch={6 - 6 * zoom}
      >
        <Screen name="onboarding-focus" />
        <div
          style={{
            ...abs,
            inset: 0,
            background: '#180d26',
            opacity: 0.95 * zoom,
            clipPath: 'inset(0 0 74% 0)',
          }}
        />
        <Screen
          name="onboarding-focus"
          style={{
            filter: 'saturate(0)',
            opacity: 0.76 * (1 - slide(t, 1.18, 1.43)),
            maskImage: `linear-gradient(transparent ${870 + y * 1095}px,black ${1000 + y * 1095}px,black 1740px, transparent 1850px)`,
            clipPath: 'inset(870px 0 487px 0)',
          }}
        />
        <div
          style={{
            ...abs,
            inset: 0,
            clipPath: 'inset(1850px 0 206px 0)',
            background: '#160c26',
            opacity: 1 - slide(t, 0.66, 1.47),
          }}
        />
        <Touch x={251} y={1090} t={t - 0.42} />
        <Touch x={750} y={1200} t={t - 0.91} />
        <Touch x={267} y={1460} t={t - 1.4} />
      </Device>
      <AbsoluteFill
        style={{
          background: 'linear-gradient(#160c26 10%,#160c26f7 18%,transparent 35%)',
          opacity: zoom,
        }}
      />
      <Head t={t + 0.22} a="Escolha o que" b="quer fortalecer." size={107} accent={color.dusk} />
    </>
  )
}
export function Session() {
  const t = useSeconds() - 0.25
  const p = move(t, 0.1, 1.4),
    q = move(t, 1.39, 2.17)
  const focus = move(t, 2.4, 4.38)
  const r = move(t, 1.34, 1.84)
  const cycle = [0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 8, 8, 7, 6, 5, 4, 3, 2, 1]
  const i = cycle[Math.max(0, Math.floor((t - 1.45) / 0.09)) % cycle.length]
  return (
    <>
      <Device
        top={552 - 316 * p + 321 * q - 86 * focus}
        w={738 + 267 * p - 305 * q + 120 * focus}
        yaw={16 - 19 * p - 10 * q + 14 * focus}
        z={4 - 6 * p - 3 * q + 5 * focus}
        pitch={-4 + 7 * p - 3 * q}
      >
        {r < 1 && (
          <div style={{ ...abs, inset: 0, translate: -r * 410 + 'px' }}>
            <Screen name="today" />
            <Touch x={591} y={1034} t={t - 1.12} />
          </div>
        )}
        {r > 0 && (
          <div
            style={{
              ...abs,
              inset: 0,
              translate: (1 - r) * 1078 + 'px',
              boxShadow: '-35px 0 65px #0d0917a6',
            }}
          >
            <Screen name={'barra' + i} />
          </div>
        )}
      </Device>
      <AbsoluteFill
        style={{
          background: 'linear-gradient(#2d1729 9%,#33172af9 19%,transparent 33%)',
          opacity: p * (1 - q) + 0.6 * focus,
        }}
      />
      <Head t={t + 0.23} a="Seu treino," b="série por série." size={109} accent={color.sunset} />
    </>
  )
}
export function Chat() {
  const t = useSeconds() - 0.25
  const p = slide(t, 0.33, 0.93)
  const close = move(t, 0.95, 2.19)
  const lift = move(t, 2.17, 4.41)
  const answer = slide(t, 1.38, 2.04)
  const more = slide(t, 1.98, 2.87)
  const last = slide(t, 2.6, 3.21)
  return (
    <>
      <Device
        w={800 + 174 * close + 18 * lift}
        top={540 - 307 * close - 137 * lift}
        yaw={-12 + 14 * close}
        z={-4 + 4 * close}
        pitch={4 - 4 * close}
      >
        <Screen name="week-changed" style={{ clipPath: 'inset(0 0 1720px 0)' }} />
        <div style={{ ...abs, top: 618, left: 0, bottom: 0, width: 1078, background: '#0a0c20' }} />
        <Screen
          name="week-changed"
          style={{
            clipPath: 'inset(618px 0 1520px 0)',
            opacity: p,
            translate: '0 ' + (1 - p) * 65 + 'px',
          }}
        />
        <Screen
          name="week-changed"
          style={{
            clipPath: 'inset(818px 0 1349px 0)',
            opacity: answer,
            translate: '0 ' + (1 - answer) * 38 + 'px',
          }}
        />
        <div
          style={{
            ...abs,
            left: 380,
            top: 974,
            width: 264 * slide(t, 2.05, 2.48),
            height: 6,
            background: color.night,
            borderRadius: 6,
          }}
        />
        <Screen
          name="week-changed"
          style={{
            clipPath: 'inset(989px 0 1116px 0)',
            opacity: more,
            translate: '0 ' + (1 - more) * 32 + 'px',
          }}
        />
        <Screen
          name="week-changed"
          style={{
            clipPath: 'inset(1222px 0 0 0)',
            opacity: last,
            translate: '0 ' + (1 - last) * 30 + 'px',
          }}
        />
        {t > 0.88 &&
          t < 1.4 &&
          [0, 1, 2].map((i) => (
            <div
              key={i}
              style={{
                ...abs,
                left: 70 + i * 42,
                top: 864 + 10 * Math.sin(t * 14 - i),
                background: color.night,
                width: 18,
                height: 18,
                borderRadius: 12,
              }}
            />
          ))}
      </Device>
      <AbsoluteFill
        style={{
          background: 'linear-gradient(#0b0e2c 10%,#0b0e2ce6 19%,transparent 33%)',
          opacity: close,
        }}
      />
      <Head t={t + 0.2} a="Pouco tempo?" b="A IA adapta." size={113} accent={color.night} />
    </>
  )
}

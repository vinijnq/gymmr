import { Logo, Bro } from '../Art'
import { milk, red, ink, ease, wave, ramp, clamp, gold, star } from '../desenho'
import {
  Academia,
  Dourado,
  Explosao,
  Fitinhas,
  Luzes,
  Noite,
  arco,
  ice,
  line,
  night,
  pop,
  rnd,
  seq,
} from './Palco'
import { Abraco, fala, Heroi, Multidao, Torcida } from './Elenco'
type Tempo = { t: number }
const contagem = [0.0, 1.12, 2.1, 3.32, 4.73, 6.1, 7.51, 8.86, 10.03, 11.1]
function Numero({ t, mini = false }: { t: number; mini?: boolean }) {
  const idx = contagem.filter((q) => q <= t).length - 1
  const k = t - contagem[idx]
  const escala = (0.715 + 0.28 * pop((k + 0.033) / 0.24)) * (1 + 0.062 * k)
  const y = mini ? 202 : idx > 6 ? 239 : 440 - 10 * idx
  const z = mini ? 0.57 : idx > 6 ? 0.79 : 1
  const n = String(10 - idx)
  return (
    <g transform={`translate(270 ${y}) scale(${escala * z}) rotate(${3 * wave(t * 0.65)})`}>
      <ellipse rx="310" ry="272" fill="url(#peach)" opacity={0.68 + 0.3 * wave(t * 0.65)} />
      {seq(27).map((i) => (
        <path
          key={i}
          d="M-1-192L2-281L6-194Z"
          fill="#ffc465"
          opacity={0.74 * (1 - ramp(k, 0.14, 0.59))}
          transform={`rotate(${(i * 360) / 27 + t * 19}) scale(${0.58 + 0.31 * ease(k / 0.56) + rnd(i) * 0.23})`}
        />
      ))}
      <g
        textAnchor="middle"
        paintOrder="stroke"
        strokeLinejoin="round"
        fontSize={idx === 0 ? 341 : 415}
        letterSpacing="-18"
      >
        <text x="-8" y="124" fill="#983234" stroke={night} strokeWidth="42">
          {n}
        </text>
        <text x="-8" y="105" fill="url(#amber)" stroke={milk} strokeWidth="12">
          {n}
        </text>
        <text x="-8" y="105" fill="url(#mesh)" opacity=".5">
          {n}
        </text>
      </g>
      {[1, -1].map((j) => (
        <path
          d={star}
          key={j}
          fill="white"
          transform={`translate(${j * (idx ? 102 : 141)} ${-113 * j - 38}) scale(${0.91 + 0.52 * wave(t * 1.8)})`}
        />
      ))}
    </g>
  )
}
function Espumante({ t, x, s }: { t: number; x: number; s: number }) {
  const k = ramp(t, 11.89, 12.58)
  return (
    <g
      transform={`translate(${x} ${858 + 24 * wave(0.53 * t)}) scale(${s} 1) rotate(${24 + 9 * wave(t * 0.75) + 16 * k})`}
    >
      <g {...line}>
        <path
          d="M-43 112V-129Q-47-161-20-181Q-14-190-12-274H13Q12-200 23-181Q42-160 43-123V112Z"
          fill="url(#garden)"
        />
        <path d="M-17-289H16L21-193Q0-164-21-191Z" fill="url(#amber)" />
        <path d="M-20-288H21V-274H-20Z" fill={gold} />
        <path d="M-42-125Q-2-103 41-125V-43Q0-28-42-43Z" fill={milk} />
        <path d="M-15-67H15V-97H4V-86H-6V-77H-15Z" fill={red} stroke="none" />
        <path d="M-25-126V-149L-10-168" fill="none" stroke="#a0e1a7" strokeWidth="5" />
        <g transform={`translate(${-73 * k} ${-286 - 772 * k + 136 * k * k}) rotate(${k * 500})`}>
          <rect x="-14" y="-25" width="28" height="23" rx="8" fill="#ce8849" />
        </g>
      </g>
      {seq(23).map((i) => (
        <circle
          key={i}
          cx={(rnd(i) - 0.5) * 375 * k}
          cy={-288 - k * (329 + 531 * rnd(i + 80)) + 201 * k * k}
          r={k > 0 ? 11 * rnd(i) * Math.sin(Math.PI * k) : 0}
          fill="#fff3b4"
        />
      ))}
    </g>
  )
}

function ChamadaInicial({ t }: Tempo) {
  const entrada = ease(ramp(t, 0, 0.28))
  const envio = ramp(t, 2.38, 2.93) ** 2
  const pulso = 1 + 0.018 * wave(t * 0.93)
  return (
    <g transform={`translate(258 150) rotate(-4) scale(${pulso})`}>
      <Dourado s="MANDA PRO AMIGO" size={46} x={27} y={0} cor={milk} />
      <Dourado s="QUE TREINA ÀS 18H!" size={48} x={0} y={54} />
      <g
        transform={`translate(${-202 - 105 * (1 - entrada) + 270 * envio ** 2} ${-20 + 28 * (1 - entrada) + 3 * wave(t) - 206 * envio}) rotate(${6 * wave(t * 0.9) - 12 * envio}) scale(0.91)`}
        {...line}
        strokeWidth="4.5"
      >
        <path d="M-25 -9L25 -22L9 23L-5 10L-13 17L-13 3Z" fill={ice} />
        <path d="M-13 3L25 -22L-5 10" fill="#2696ae" strokeWidth="3" />
        <path d="M-25 -9L25 -22L-13 3Z" fill={milk} />
      </g>
    </g>
  )
}

export function Festa({ t }: Tempo) {
  const hug = t >= 3.03 && t < 8.86
  const k = ease(ramp(t, 3.03, 7.64))
  return (
    <>
      <g
        transform={`translate(270 480) scale(${hug ? 1.24 : 1.09 + (0.064 * t) / 10}) translate(-270 -480)`}
      >
        <Noite t={t} />
        <Multidao t={t} />
      </g>
      <Luzes t={t} />
      {t < 3.03 && (
        <>
          <Torcida t={t} baixo={70} />
          <Numero t={t} />
          <g transform={`translate(261 ${682 + 13 * wave(t * 1.1)}) scale(1.21)`}>
            <Heroi t={t} />
          </g>
          <Espumante t={t} x={-56} s={1} />
          <Espumante t={t + 0.1} x={588} s={-1} />
        </>
      )}
      {hug && (
        <>
          <g
            transform={`translate(270 493) scale(${1 + 0.13 * k + 0.31 * ease(ramp(t, 5.25, 6.88))}) translate(${-270 + 51 * k} -493)`}
          >
            <Abraco t={t} />
          </g>
          <Torcida t={t} baixo={267} />
          <Numero t={t} mini />
        </>
      )}
      {t >= 8.86 && (
        <>
          <Torcida t={t} baixo={52} />
          <Numero t={t} />
          <g
            transform={`translate(270 576) rotate(${3 * wave(t)}) scale(${1.36 + 0.22 * ramp(t, 8.86, 11.06) - 0.21 * ease(ramp(t, 11.51, 11.91))})`}
          >
            <Heroi t={t} pose="festa" />
          </g>
          <Espumante t={t} x={-23} s={1} />
          <Espumante t={t} x={560} s={-1} />
        </>
      )}
      <Fitinhas t={t} quant={hug ? 12 : 32} />
      {t < 3.03 && <ChamadaInicial t={t} />}
    </>
  )
}
export function Virada({ t }: Tempo) {
  const f = t - 11.9
  const h = clamp(f / 1.24)
  const y = 640 - 191 * (4 * h * (1 - h)) + 27 * wave(t * 1.16)
  return (
    <>
      <Noite t={t + 0.42} />
      <Luzes t={t} />
      <Multidao t={t} />
      <Torcida t={t} baixo={70} />
      <g transform={`translate(261 ${y}) scale(1.39)`}>
        <Heroi t={t} pose="pulo" />
      </g>
      <Espumante t={t} x={-51} s={1} />
      <Espumante t={t} x={573} s={-1} />
      <Explosao t={f} />
      <Fitinhas t={t} quant={75} />
      <g transform={`translate(264 193) rotate(-5) scale(${pop((f + 0.035) / 0.32)})`}>
        <Dourado s="FELIZ" x={0} y={0} size={110} cor={milk} />
        <g transform={`scale(${pop((f - 0.42) / 0.38)})`}>
          <Dourado s="FEVEREIRO" x={0} y={94} size={89} />
        </g>
      </g>
      {f > 1.36 && (
        <g transform={`translate(266 757) scale(${pop((f - 1.36) / 0.29)}) rotate(5)`}>
          <Dourado s="PORRA!" x={0} y={0} size={96} cor={milk} />
        </g>
      )}
    </>
  )
}
export function Folhinha({ t }: Tempo) {
  const flip = ramp(t, 14.53, 15.05)
  const p = 1 - flip
  return (
    <>
      <rect width="540" height="960" fill="url(#stage)" />
      <circle cx="255" cy="522" r="581" fill="url(#peach)" />
      {seq(41).map((i) => (
        <path
          key={i}
          d="M-7 5L35 897L-18 843Z"
          fill={milk}
          opacity=".135"
          transform={`translate(270 456) rotate(${(i * 360) / 41 + t * 10})`}
        />
      ))}
      <g
        transform={`translate(270 446) rotate(${-10 + 10 * ease(ramp(t, 14.1, 15.84))}) scale(${0.91 + flip * 0.15})`}
      >
        <rect x="-184" y="-150" width="387" height="395" rx="23" fill={night} />
        <rect x="-194" y="-184" width="388" height="408" rx="24" fill="#f6b068" {...line} />
        <rect x="-194" y="-191" width="388" height="386" rx="24" fill={milk} {...line} />
        <text y="99" textAnchor="middle" fontSize="276" fill={night}>
          01
        </text>
        <text y="161" textAnchor="middle" fontSize="57" fill="#dc3125">
          FEVEREIRO
        </text>
        {p > 0 && (
          <g
            transform={`translate(${-flip * 408} ${-154 - flip * 417}) rotate(${flip * 47}) skewX(${17 * flip})`}
          >
            <path
              d="M-194 0H194V326Q186 356 146 356H-170Q-194 349-194 325Z"
              fill="#fffae9"
              {...line}
            />
            <text y="252" textAnchor="middle" fontSize="277" fill={night}>
              31
            </text>
            <text y="317" textAnchor="middle" fontSize="57" fill="#b83747">
              JANEIRO
            </text>
          </g>
        )}
        <path d="M-195-113V-178Q-195-210-164-210H166Q195-210 195-178V-113Z" fill={red} {...line} />
        <text textAnchor="middle" y="-133" fontSize="51" fill={milk}>
          {flip < 0.23 ? '23:59' : '00:00'}
        </text>
        {[-1, 1].map((s) => (
          <rect
            key={s}
            x={s * 125 - 14}
            y="-248"
            rx="15"
            width="28"
            height="81"
            fill={milk}
            {...line}
          />
        ))}
      </g>
      <Fitinhas t={t} quant={47} />
    </>
  )
}
export function Vazio({ t }: Tempo) {
  const j = ease(ramp(t, 15.9, 17.1)),
    k = ease(ramp(t, 18.3, 20.3))
  const z = 1.29 - 0.29 * j + 0.24 * k
  return (
    <>
      <g transform={`translate(270 490) scale(${z}) translate(-270 -490)`}>
        <Academia t={t} />
        <Multidao t={t} show />
      </g>
      <Fitinhas t={t} quant={32} />
      <g transform={`translate(267 ${766 - 43 * k}) scale(${1.24 - 0.41 * k})`}>
        <ellipse cy="141" rx="112" ry="23" fill={night} opacity=".48" />
        <Heroi t={t} pose="costas" />
      </g>
      <g opacity={arco(t, 17.11, 19.07, 0.6)}>
        {seq(72).map((i) => (
          <path
            key={i}
            d={star}
            transform={`translate(${20 + 500 * rnd(i)} ${330 + 421 * rnd(i + 37) - 113 * (t - 17.1)}) scale(${0.16 + 0.42 * rnd(i + 59) * Math.abs(wave(t * 0.94 + i * 0.16))})`}
            fill={coresParticula(i)}
          />
        ))}
      </g>
    </>
  )
}
function coresParticula(i: number) {
  return [ice, '#ffdc9f', milk][i % 3]
}
export function Corrida({ t }: Tempo) {
  const a = t - 20.1
  const stopping = t >= 24.8
  const z =
    1.51 +
    0.23 * ease(ramp(t, 20.1, 21.45)) -
    0.18 * ease(ramp(t, 22, 23.65)) +
    0.12 * ease(ramp(t, 24.8, 25.34))
  const shift = stopping ? 4456 + 243 * ease(ramp(t, 24.8, 25.29)) : 948 * a
  const ph = 0.98 * a + 0.085 * Math.sin(1.58 * a)
  const px = stopping
    ? 264 + 37 * arco(t, 24.8, 25.17, 0.43) - 39 * ease(ramp(t, 25.02, 25.55))
    : 94 + 175 * ease(a / 0.59) + 7 * wave(0.35 * t)
  const py = 431 + 11 * wave(0.3 * t) + 64 * ease(ramp(t, 24.38, 25.22))
  const shadow = stopping ? ease(ramp(t, 25.5, 26.42)) : 0
  return (
    <>
      <g transform="translate(0 -40)">
        <Academia side t={t} scroll={shift} />
      </g>
      <ellipse
        cx={px}
        cy={py + 139 * z}
        rx={149 + 7 * wave(ph * 2)}
        ry="23"
        fill="#0c0b20"
        opacity=".68"
      />
      {!stopping &&
        seq(15).map((i) => (
          <path
            key={i}
            d={`M${438 - ((t * 1157 + 764 * rnd(i)) % 745)} ${171 + 604 * rnd(i + 52)}h${99 + 112 * rnd(i + 101)}`}
            stroke={milk}
            strokeWidth={2.5 + rnd(i) * 4}
            strokeLinecap="round"
            opacity=".29"
          />
        ))}
      <g transform={`translate(${px} ${py}) scale(${z})`}>
        <Heroi t={t} pose={stopping ? 'para' : 'corre'} phase={ph} />
      </g>
      {!stopping && (
        <g transform={`translate(${360 - ((shift * 2.5) % 1030)} 885) scale(1.44)`} fill="#0c0a1c">
          <rect x="-58" y="-45" width="333" height="19" rx="8" />
          {[-23, 208].map((x) => (
            <rect key={x} x={x} y="-102" width="44" height="160" rx="9" />
          ))}
        </g>
      )}
      {stopping && (
        <path
          d={`M860 1090L${860 - 1036 * shadow} 987L${750 - 991 * shadow} 408Q${806 - 1020 * shadow} 260 ${1043 - 1008 * shadow} 228Q${1240 - 1022 * shadow} 11 ${1440 - 980 * shadow} 230L990 352Z`}
          fill="#170d35"
          opacity=".43"
        />
      )}
      <Fitinhas t={t} quant={stopping ? 5 : 17} />
    </>
  )
}
export function Banco({ t }: Tempo) {
  const x = ease(ramp(t, 27.45, 28.1))
  const zoom = 1.09 + 0.69 * ease(ramp(t, 28.46, 29.71))
  const time = 14.85 + (t - 27.33) * 0.95
  return (
    <>
      <g
        transform={`translate(270 480) scale(${zoom}) translate(${52 - 367 * x} ${-465 + 91 * ease(ramp(t, 28.46, 29.71))})`}
      >
        <Academia t={t} />
        <ellipse cx="315" cy="737" rx="183" ry="31" fill="#0d1029" opacity=".76" />
        <g transform="translate(315 414) scale(1.18)">
          <Bro t={time} talk={fala(t, 1)} />
          <circle cx="-41" cy="-69" r="81" fill="url(#azul)" opacity=".23" />
        </g>
        <g transform="translate(51 695) scale(1.31)">
          <Heroi t={t} pose="costas" />
        </g>
      </g>
      <Fitinhas t={t} quant={6} />
    </>
  )
}
export function Ficha({ t }: Tempo) {
  const q = ease(ramp(t, 31.06, 31.36))
  return (
    <>
      <g transform="translate(0 -101)">
        <Academia t={t} side scroll={4699} />
      </g>
      <g transform={`translate(226 446) scale(${2.37 + 0.58 * q})`}>
        <Heroi t={t} pose="fim" />
      </g>
      <g transform={`translate(270 145) rotate(-5) scale(${pop((t - 31.32) / 0.21)})`} {...line}>
        <path
          d="M-68-37H59Q85-37 85-12V16Q85 41 52 41H19L2 61L-4 41H-61Q-82 41-82 16V-11Q-82-37-68-37"
          fill={milk}
        />
        {[-1, 0, 1].map((i) => (
          <circle key={i} cx={i * 28} r="7" fill={ink} />
        ))}
      </g>
    </>
  )
}
export function Final({ t }: Tempo) {
  const k = t - 32.09
  return (
    <>
      <rect width="540" height="960" fill="#171029" />
      <circle cx="284" cy="469" r="546" fill="url(#peach)" opacity=".45" />
      <Fitinhas t={t} quant={25} />
      <g transform="translate(270 322) rotate(-4)">
        {['MANDA PRO AMIGO', 'QUE TÁ CONTANDO', 'OS DIAS PRA', 'FEVEREIRO', 'CHEGAR!'].map(
          (s, i) => {
            const a = pop((k - [0.07, 0.86, 1.32, 2, 2.75][i]) / 0.24)
            return (
              <g key={i} transform={`scale(${a})`}>
                <Dourado
                  s={s}
                  size={[53, 53, 64, 89, 87][i]}
                  x={0}
                  y={[-34, 29, 101, 197, 282][i]}
                  cor={i < 3 ? milk : undefined}
                />
              </g>
            )
          },
        )}
      </g>
      <g
        transform={`translate(263 153) rotate(${6 * wave(k * 0.7)}) scale(${pop(k / 0.4) * 0.46})`}
      >
        <Heroi pose="capa" t={t} />
      </g>
      <g opacity={ease(ramp(k, 2, 2.5))} transform="translate(178 732) scale(.96)">
        <Logo color={milk} />
      </g>
    </>
  )
}
export function Capa() {
  return (
    <>
      <Noite t={0.04} />
      <Multidao t={0.3} />
      <Luzes t={0} />
      <g transform="translate(0 88)">
        <Abraco t={4} cover />
      </g>
      <Torcida t={0.33} baixo={226} />
      <Dourado s="O RÉVEILLON" size={74} y={198} ang={-5} cor={milk} />
      <Dourado s="DOS MAROMBAS" size={64} y={275} ang={-5} />
      <Fitinhas t={0.94} quant={35} />
      <g transform="translate(179 793) scale(.85)">
        <rect x="-18" y="-44" width="284" height="80" rx="26" fill={night} />
        <Logo color={milk} />
      </g>
    </>
  )
}

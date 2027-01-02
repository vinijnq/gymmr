// Os objetos da história: galão, coxinha, celular, coberta, calendário.
import { ink, red, milk, gold, wave } from '../desenho'
import { line, small, seq } from '../milagre/Sala'

/** Galão de 5 litros. Origem no meio da alça. `cheio` de 0 a 1. */
export function Galao({
  cheio = 1,
  t = 0,
  mexe = 0,
  giro = 0,
}: {
  cheio?: number
  t?: number
  mexe?: number
  giro?: number
}) {
  const y = 148 - 104 * cheio
  const o = mexe * 7
  return (
    <g {...line} transform={`rotate(${giro})`}>
      <path d="M-25 10V-3Q-25-16-10-16H10Q25-16 25-3V10" fill="none" stroke="#140f22" strokeWidth="18" />
      <path d="M-25 10V-3Q-25-16-10-16H10Q25-16 25-3V10" fill="none" stroke="#1e7fd1" strokeWidth="9" />
      <rect x="-17" y="2" width="34" height="18" rx="5" fill="#1e7fd1" />
      <path
        d="M-16 20H16Q20 34 44 42Q56 48 56 62V146Q56 158 44 158H-44Q-56 158-56 146V62Q-56 48-44 42Q-20 34-16 20Z"
        fill="#d9f5ff"
      />
      {cheio > 0.02 && (
        <path
          stroke="none"
          fill="#5cc8f5"
          d={`M-53 ${y + o * wave(t * 1.3)}Q-26 ${y - 7 + o * wave(t * 1.3 + 0.3)} 0 ${y}T53 ${y - o * wave(t * 1.3)}V146Q53 155 44 155H-44Q-53 155-53 146Z`}
        />
      )}
      <path d="M-56 84H56M-56 118H56" stroke="#8fd7f0" strokeWidth="4" fill="none" />
      <path d="M-42 60V138" stroke="white" strokeWidth="8" opacity=".8" />
      <g transform="translate(6 103) rotate(-5)">
        <rect x="-33" y="-23" width="66" height="44" rx="7" fill="white" strokeWidth="4" />
        <text textAnchor="middle" y="11" fontSize="31" fill="#1e7fd1" stroke="none" fontFamily="Lilita One">
          5 L
        </text>
      </g>
    </g>
  )
}

/** Origem na base. `mordidas` come pela ponta. */
export function Coxinha({ mordidas = 0, rosto = false }: { mordidas?: number; rosto?: boolean }) {
  return (
    <g {...line}>
      <path
        d={
          mordidas > 1
            ? 'M-38-14Q-44-44-24-58Q-15-50-8-58Q0-48 8-57Q16-49 24-58Q44-44 38-14Q28 6 0 6Q-28 6-38-14Z'
            : mordidas
              ? 'M-38-14Q-44-46-16-72Q-8-64-1-73Q6-63 15-70Q44-46 38-14Q28 6 0 6Q-28 6-38-14Z'
              : 'M-38-14Q-44-48-12-76Q-2-86 3-104Q10-86 17-72Q44-46 38-14Q28 6 0 6Q-28 6-38-14Z'
        }
        fill="#e59a35"
      />
      {mordidas > 0 && (
        <path
          d={
            mordidas > 1
              ? 'M-24-58Q-15-50-8-58Q0-48 8-57Q16-49 24-58Q28-44 10-40Q-12-36-24-58Z'
              : 'M-16-72Q-8-64-1-73Q6-63 15-70Q16-56 1-54Q-12-56-16-72Z'
          }
          fill="#fff1cf"
          strokeWidth="3.5"
        />
      )}
      <path d="M-27-12Q-30-34-14-52" fill="none" stroke="#ffd27a" strokeWidth="7" />
      <path d="M10-22h.1M20-36h.1M-4-10h.1M22-14h.1M4-44h.1" stroke="#a75f16" strokeWidth="6" />
      {rosto && (
        <g stroke="none">
          <ellipse cx="-11" cy="-30" rx="4" ry="6" fill={ink} />
          <ellipse cx="13" cy="-30" rx="4" ry="6" fill={ink} />
          <path d="M-8-15Q1-7 11-15" stroke={ink} strokeWidth="4" fill="none" strokeLinecap="round" />
        </g>
      )}
    </g>
  )
}

/** A foto que ele rasga. `lado` -1 ou 1 desenha só uma metade. */
export function Foto({ lado = 0 }: { lado?: number }) {
  const id = lado < 0 ? 'rasgo-e' : 'rasgo-d'
  const denteado = 'L6-76L-7-52L7-30L-6-6L8 18L-5 42L6 66L0 92'
  return (
    <g>
      {lado !== 0 && (
        <clipPath id={id}>
          <path d={lado < 0 ? `M-120-100H0${denteado}H-120Z` : `M120-100H0${denteado}H120Z`} />
        </clipPath>
      )}
      <g clipPath={lado ? `url(#${id})` : undefined}>
        <g {...line}>
          <rect x="-74" y="-92" width="148" height="176" rx="5" fill="#fffdf3" />
          <rect x="-60" y="-78" width="120" height="118" fill="#8fd7c9" strokeWidth="4" />
          <path d="M-60 12Q0-4 60 14V40H-60Z" fill="#4ba895" strokeWidth="3" />
          <g transform="translate(0 30) scale(.86)">
            <Coxinha rosto />
          </g>
          <text y="70" textAnchor="middle" fontSize="23" fill={ink} stroke="none" fontFamily="Lilita One">
            EU + ELA
          </text>
          <path d="M44-60Q34-76 28-64Q24-54 44-44Q62-56 56-66Q50-74 44-60Z" fill={red} strokeWidth="3.4" />
        </g>
      </g>
      {lado !== 0 && (
        <path d={`M0-92${denteado}`} fill="none" stroke="#140f22" strokeWidth="5" strokeLinejoin="round" />
      )}
    </g>
  )
}

/** Aviso igual ao que o app manda hoje. */
export function Aviso({ t }: { t: number }) {
  return (
    <g fontFamily={small}>
      <rect x="-118" y="-34" width="262" height="68" rx="20" fill="#fffdf6" {...line} strokeWidth="4" />
      <rect x="-104" y="-20" width="40" height="40" rx="11" fill={ink} />
      <g transform={`translate(-84 2) scale(.72) rotate(${2 * wave(t)})`} fill="white">
        <path d="M-22 18H22V-24H5V-9H-10V2H-22Z" />
        <path fill={red} d="M-20-28H0V-13H-20Z" />
      </g>
      <text x="-52" y="-3" fontSize="20" fontWeight="800" fill={ink}>
        Hora do treino
      </text>
      <text x="-52" y="17" fontSize="12.5" fontWeight="600" fill="#6d6678">
        Confira os exercícios de hoje.
      </text>
    </g>
  )
}

/** Folhinha de parede. 1º de janeiro de 2027 caiu numa sexta, então dia 4 é segunda de verdade. */
export function Folhinha({
  dia,
  mes,
  semana,
  vira = 0,
}: {
  dia: string
  mes: string
  semana: string
  vira?: number
}) {
  return (
    <g {...line}>
      <rect x="-70" y="-78" width="140" height="160" rx="8" fill="#e9dfcb" transform="translate(5 7)" />
      <rect x="-70" y="-78" width="140" height="160" rx="8" fill="#fffdf6" />
      <path d="M-70-42V-70Q-70-78-62-78H62Q70-78 70-70V-42Z" fill={red} />
      <text
        y="-51"
        textAnchor="middle"
        fontSize="24"
        fill="white"
        stroke="none"
        fontFamily="Lilita One"
        letterSpacing="1"
      >
        {mes}
      </text>
      <text y="39" textAnchor="middle" fontSize="82" fill={ink} stroke="none" fontFamily="Lilita One">
        {dia}
      </text>
      <text y="69" textAnchor="middle" fontSize="24" fill={red} stroke="none" fontFamily="Lilita One">
        {semana}
      </text>
      <path d="M-38-90V-68M38-90V-68" stroke="#cfc7d6" strokeWidth="9" />
      {vira > 0 && vira < 1 && (
        <path
          d={`M-70-42H70L${70 - 20 * vira} ${82 - 150 * vira}Q0 ${50 - 190 * vira} ${-70 + 30 * vira} ${82 - 170 * vira}Z`}
          fill="#f3ead6"
        />
      )}
    </g>
  )
}

/** O planta que nasceu no galão. `cresce` de 0 a 1. */
export function Planta({ cresce, t }: { cresce: number; t: number }) {
  const h = 176 * cresce
  return (
    <g {...line}>
      <path
        d={`M0 6Q${10 * wave(t * 0.4)} ${-h / 2} ${5 * wave(t * 0.4)} ${-h}`}
        fill="none"
        stroke="#140f22"
        strokeWidth="17"
      />
      <path
        d={`M0 6Q${10 * wave(t * 0.4)} ${-h / 2} ${5 * wave(t * 0.4)} ${-h}`}
        fill="none"
        stroke="#3f9b4b"
        strokeWidth="8"
      />
      {[
        [0.28, -1],
        [0.5, 1],
        [0.72, -1],
      ].map(([p, s]) => {
        const k = Math.max(0, Math.min(1, (cresce - p * 0.7) * 3))
        return (
          <path
            key={p}
            d="M0 0Q24-34 62-22Q48 12 0 0Z"
            fill="#54b85c"
            transform={`translate(${4 * wave(t * 0.4) * p} ${-h * p}) scale(${s * k} ${k}) rotate(${-8 + 5 * wave(t * 0.5 + p)})`}
          />
        )
      })}
      {cresce > 0.6 && (
        <g
          transform={`translate(${5 * wave(t * 0.4)} ${-h}) scale(${Math.min(1, (cresce - 0.6) * 3)}) rotate(${6 * wave(t * 0.35)})`}
        >
          {seq(12).map((i) => (
            <path
              key={i}
              d="M-11-20Q0-62 11-20Z"
              fill={gold}
              transform={`rotate(${i * 30})`}
              strokeWidth="4"
            />
          ))}
          <circle r="25" fill="#8a4b25" />
          <circle cx="-8" cy="-4" r="3.4" fill={ink} stroke="none" />
          <circle cx="8" cy="-4" r="3.4" fill={ink} stroke="none" />
          <path d="M-9 7Q0 15 9 7" fill="none" strokeWidth="4" />
        </g>
      )}
    </g>
  )
}

export function Etiqueta({
  x,
  y,
  r = -4,
  cor = milk,
  children,
  tam = 34,
  letra = ink,
  w,
}: {
  x: number
  y: number
  r?: number
  cor?: string
  letra?: string
  tam?: number
  w: number
  children: string
}) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${r})`}>
      <rect x={-w / 2} y={-tam * 0.78} width={w} height={tam * 1.5} rx={tam * 0.3} fill={cor} {...line} />
      <text y={tam * 0.33} textAnchor="middle" fontSize={tam} fill={letra} fontFamily="Lilita One">
        {children}
      </text>
    </g>
  )
}

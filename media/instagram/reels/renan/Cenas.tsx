import { Bro } from '../Art'
import { ink, milk, red, gold, ramp, ease, wave, clamp } from '../desenho'
import { Impact, Sala, line, seq } from '../milagre/Sala'
import { Aviso, Coxinha, Etiqueta, Folhinha, Foto, Galao, Planta } from './Coisas'
import { Casa, Coberta, Mesinha, Padaria, Porta, Vitrine } from './Lugares'
import { Mascote } from './Mascote'
import { MaoRenan, Renan } from './Renan'
import { b, boca, em, entre, mola } from './tempos'

type Cena = { t: number }
const mix = (a: number, z: number, k: number) => a + (z - a) * k
const sai = (x: number) => clamp(x) ** 2.2
const vai = (x: number) => {
  const k = clamp(x)
  return k * k * (3 - 2 * k)
}

/** Ponto do cenário que fica no meio da tela, zoom e giro. */
export function Camera({
  x = 270,
  y = 480,
  z = 1,
  r = 0,
  treme = 0,
  t = 0,
  children,
}: {
  x?: number
  y?: number
  z?: number
  r?: number
  treme?: number
  t?: number
  children: React.ReactNode
}) {
  const tx = treme * 9 * wave(t * 15),
    ty = treme * 11 * wave(t * 12.4 + 0.3)
  return (
    <g transform={`translate(${270 + tx} ${480 + ty}) rotate(${r}) scale(${z}) translate(${-x} ${-y})`}>
      {children}
    </g>
  )
}

/* ---------- 1. Ele chuta a porta ---------- */
export function CenaPorta({ t }: Cena) {
  const t0 = b.chute.i
  const abre = 0.72 + 0.28 * mola(t, t0 - 0.02, 3.4, 0.35)
  const cai = ramp(t, t0, t0 + 0.24)
  const pousa = t0 + 0.24
  const baque = t < pousa ? 0 : Math.exp(-(t - pousa) * 7)
  const morre = entre(t, 'morreu', 'eco', 0.1)
  const fala = boca(t, 'renan')
  const gesto = entre(t, 'esquece', 'esquece', 0.18)
  const corte = vai(em(t, 'morreu', 0.1, 0.62))
  const aproxima = ease(em(t, 'morreu', 0, 0.22))
  const z = mix(0.93 + 0.04 * em(t, 'esquece'), 1.72, aproxima) + 0.05 * em(t, 'eco')
  const y = mix(402, 348, aproxima)
  return (
    <>
      <Camera
        t={t}
        x={270}
        y={y}
        z={z}
        r={-3 * aproxima}
        treme={baque + 0.5 * Math.exp(-Math.max(0, t - t0) * 9)}
      >
        <Porta t={t} abre={abre} tremor={baque} />
        <ellipse cx="270" cy="690" rx={118 - 40 * (1 - cai)} ry="14" fill="#5a2436" opacity={0.35 * cai} />
        <g transform={`translate(270 ${430 - 78 * (1 - cai * cai)}) rotate(${-7 * (1 - cai)})`}>
          <Renan
            t={t}
            agacha={0.95 * baque - 0.14 * (1 - cai)}
            inclina={3 * wave(t * 0.9) * gesto - 6 * morre}
            cabeca={4 * wave(t * 1.3) * gesto + 7 * morre}
            cara={{
              talk: fala,
              riso: morre > 0.5 ? 0.15 : 1,
              sobe: -0.75 - 0.25 * morre,
              olhar: [0, morre * 0.35],
              pisca: false,
            }}
            pes={[
              [-36 - 16 * (1 - cai), 246 - 16 * (1 - cai)],
              [38 + 16 * (1 - cai), 246 - 42 * (1 - cai)],
            ]}
            esq={{
              em: [mix(-100, -66, morre), mix(-122 + 10 * wave(t * 1.9) * gesto, 62, morre) + 30 * baque],
              tipo: 'punho',
            }}
            dir={{
              em: [
                mix(mix(100, 92, gesto), mix(66, -42, corte), morre),
                mix(mix(-126, -58 + 20 * wave(t * 1.6), gesto), -24 + 10 * Math.sin(corte * Math.PI), morre) +
                  30 * baque,
              ],
              tipo: morre > 0.4 ? 'aponta' : gesto > 0.4 ? 'aberta' : 'punho',
              giro: morre > 0.4 ? -84 : gesto > 0.4 ? 20 + 14 * wave(t * 1.6) : undefined,
            }}
          />
        </g>
        {/* Poeira do pouso */}
        {seq(10).map((i) => {
          const k = clamp((t - pousa) * 2.6)
          const s = i % 2 ? 1 : -1
          return k > 0 && k < 1 ? (
            <circle
              key={i}
              cx={270 + s * (60 + (40 + i * 14) * ease(k))}
              cy={690 - (6 + ((i * 37) % 40)) * ease(k)}
              r={(13 - i * 0.6) * (1 - k)}
              fill="#ffe9c0"
              stroke={ink}
              strokeWidth="3"
            />
          ) : null
        })}
      </Camera>
      {morre > 0 && <rect width="540" height="960" fill="#160822" opacity={0.3 * morre} />}
    </>
  )
}

/* ---------- 2. O chapéu no peito ---------- */
export function CenaPesames({ t }: Cena) {
  const tira = vai(em(t, 'chapeu', 0.05, 0.85))
  const arco = Math.sin(tira * Math.PI)
  const luto = entre(t, 'pesames', 'luto', 0.3)
  const fala = boca(t, 'mascote')
  // O chapéu e a luva andam juntos: a luva segura a borda dele o tempo todo.
  const cx = mix(0, -14, tira) - 34 * arco,
    cy = mix(0, 116, tira) + 4 * luto,
    cr = mix(0, -9, tira)
  const pega = ease(em(t, 'encara', 0.62, 1))
  const mx = mix(-96, -60 + cx, pega),
    my = mix(60, -60 + cy, pega)
  return (
    <Camera
      t={t}
      x={mix(262, 272, em(t, 'pesames'))}
      y={500}
      z={1.98 + 0.1 * vai(ramp(t, b.encara.i, b.luto.f))}
    >
      <g transform="translate(0 -6)">
        <Sala t={t * 0.6} />
        <g transform="translate(452 452) scale(.66)">
          <Bro t={6} />
        </g>
      </g>
      <g transform="translate(250 540)">
        <Mascote
          t={t}
          naMao
          chapeu={[cx, cy, cr]}
          inclina={5 * luto}
          desce={8 * luto}
          humor={{
            talk: fala,
            serio: 0.55 * (1 - tira) + 0.35,
            triste: 0.55 * tira,
            riso: 0,
            olhar: [0.2 * (1 - tira), tira * 0.9],
          }}
          esq={{
            em: [mx, my],
            tipo: pega > 0.4 ? 'pinca' : 'solta',
            giro: pega > 0.4 ? -24 : 0,
            cai: mix(22, 6, pega),
          }}
          dir={{ em: [90, 64] }}
        />
      </g>
    </Camera>
  )
}

/* ---------- 3. As três promessas ---------- */
function Fundo({ c, r, t }: { c: string; r: string; t: number }) {
  return (
    <>
      <rect x="-200" y="-200" width="940" height="1400" fill={c} />
      <g transform="translate(10 51)">
        <Impact t={t * 0.9} c={r} />
      </g>
    </>
  )
}
export function CenaPromessas({ t }: Cena) {
  const fala = boca(t, 'renan')
  if (t < b['cinco-litros'].i - 0.05) {
    const k = em(t, 'todo-dia')
    const risca = Math.floor(k * 1.25 * 28)
    const entra = mola(t, b.virada.i, 2.4, 0.5)
    return (
      <>
        <Fundo c="#2f5fe0" r="#a9d4ff" t={t} />
        <g transform={`translate(270 350) scale(${0.8 + 0.2 * entra}) rotate(-3)`} {...line}>
          <rect x="-222" y="-206" width="444" height="420" rx="14" fill="#fffdf6" />
          <path d="M-222-146V-192Q-222-206-208-206H208Q222-206 222-192V-146Z" fill={red} />
          <text y="-164" textAnchor="middle" fontSize="38" fill="white" stroke="none" letterSpacing="3">
            JANEIRO
          </text>
          {seq(28).map((i) => {
            const x = -183 + (i % 7) * 61,
              y = -106 + Math.floor(i / 7) * 82
            const p = i <= risca ? 1 : 0
            return (
              <g key={i} transform={`translate(${x} ${y})`}>
                <rect x="-25" y="-33" width="50" height="66" rx="6" fill="#efe6d4" strokeWidth="3" />
                {p > 0 && <path d="M-15 2L-4 15L18-16" fill="none" stroke="#1fa35a" strokeWidth="11" />}
              </g>
            )
          })}
        </g>
        <g transform={`translate(270 ${mix(760, 590, entra)}) scale(1.14)`}>
          <Renan
            t={t}
            pernas={false}
            inclina={4 * wave(t * 1.6)}
            cabeca={-4 * wave(t * 1.6)}
            cara={{ talk: fala, riso: 1, sobe: -0.6 }}
            esq={{ em: [-104, -84 + 12 * wave(t * 2.4)], tipo: 'aponta', giro: -14 }}
            dir={{ em: [104, -84 - 12 * wave(t * 2.4)], tipo: 'aponta', giro: 14 }}
          />
        </g>
      </>
    )
  }
  if (t < b.coxinha.i - 0.08) {
    const k = ramp(t, b['cinco-litros'].i - 0.05, b['respira-2'].f)
    const vira = vai(k * 3.4)
    const bebe = vai((k - 0.24) * 1.45)
    const gole = k > 0.25 ? Math.max(0, wave(t * 2.6)) : 0
    return (
      <>
        <Fundo c="#ff8a2a" r="#fff0a6" t={t} />
        <g transform="translate(262 560) scale(1.32)">
          <Renan
            t={t}
            pernas={false}
            barriga={2.1 * bebe}
            cabeca={-13 * vira}
            cara={{
              talk: Math.max(fala * 0.6, 0.45 * vira),
              riso: 0.4,
              sobe: 0.4,
              cheia: 0.55 * bebe * (0.6 + 0.4 * gole),
              olhar: [0.35, -0.7 * vira],
            }}
            esq={{ em: [-86, 86], tipo: 'punho' }}
            dir={{ em: [mix(92, 96, vira), mix(40, -96, vira)], tipo: 'segura', giro: 10 }}
          >
            <g
              transform={`translate(${mix(94, 34, vira)} ${mix(36, -88, vira)}) rotate(${-118 * vira}) scale(.84)`}
            >
              <Galao cheio={mix(0.92, 0.08, bebe)} t={t} mexe={1} />
            </g>
          </Renan>
          {k > 0.27 && k < 0.95 && (
            <g fill="#6fd3ff" {...line} strokeWidth="3.4">
              <path d={`M26-96Q10-92 2-76Q${8 + 4 * gole}-62 20-68Q24-80 32-84Z`} />
              {[0, 1, 2].map((i) => {
                const q = (t * 2.2 + i / 3) % 1
                return <circle key={i} cx={-14 - 26 * q - i * 5} cy={-66 + 130 * q * q} r={6 - 3 * q} />
              })}
            </g>
          )}
        </g>
      </>
    )
  }
  // A despedida. A foto rasga exatamente no "nunca mais".
  const r = vai(em(t, 'rasgo', 0, 0.5))
  const corte = b.coxinha.i + b.coxinha.d * 0.5
  const puxa = sai(ramp(t, corte, b.coxinha.f))
  const rasgou = t >= corte
  const solta = Math.max(0, t - b.coxinha.f)
  const ab = rasgou ? 26 + 92 * puxa : 0
  return (
    <>
      <Fundo c={rasgou ? '#d8264d' : '#6a4bb5'} r={rasgou ? '#ffb39a' : '#cdb2ff'} t={t} />
      <Camera
        t={t}
        z={1 + 0.06 * em(t, 'coxinha') + (rasgou ? 0.05 : 0)}
        treme={rasgou ? 0.7 * Math.exp(-(t - corte) * 6) : 0}
      >
        <g transform="translate(270 470) scale(1.3)">
          <Renan
            t={t}
            pernas={false}
            cabeca={rasgou ? 3 * wave(t * 5) * (1 - r) : 7}
            inclina={rasgou ? -2 : 3}
            cara={{
              talk: fala,
              riso: rasgou ? -0.2 : -0.9,
              sobe: rasgou ? -1 : 1,
              sono: rasgou ? 0 : 0.25,
              olhar: rasgou ? [0, 0] : [0, 0.9],
              pisca: false,
            }}
            esq={{ em: [-62 - ab * 0.72, 92 - ab * 0.5], tipo: 'segura', giro: -20 }}
            dir={{ em: [62 + ab * 0.72, 92 - ab * 0.5], tipo: 'segura', giro: -20 }}
          >
            {rasgou ? (
              [-1, 1].map((s) => (
                <g
                  key={s}
                  transform={`translate(${s * ab * 0.72} ${84 - ab * 0.5 + 420 * solta * solta * 1.6}) rotate(${s * (ab * 0.2 + 60 * solta)}) scale(.86)`}
                >
                  <Foto lado={s} />
                </g>
              ))
            ) : (
              <g transform={`translate(0 ${84 + 3 * wave(t * 0.8)}) rotate(${3 * wave(t * 0.5)}) scale(.86)`}>
                <Foto />
              </g>
            )}
          </Renan>
          {/* Uma lágrima que ele finge que não caiu */}
          {[-1, 1].map((s) => {
            const q = clamp((t - b.coxinha.i - 0.15 * s - 0.2) * 0.9)
            return q > 0 && !rasgou ? (
              <path
                key={s}
                transform={`translate(${s * 27 + 6} ${-100 + 46 * q}) scale(${1.1 * Math.min(1, q * 5)})`}
                d="M0-9Q-10 5 0 7Q10 5 0-9Z"
                fill="#6fd3ff"
                stroke={ink}
                strokeWidth="2.6"
              />
            ) : null
          })}
        </g>
      </Camera>
    </>
  )
}

/* ---------- 4. O bolão ---------- */
export function CenaBolao({ t }: Cena) {
  const cam = vai(ramp(t, b.escreve.i - 0.1, b.escreve.i + 0.35))
  const volta = vai(ramp(t, b.otimista.f, b.otimista.f + 0.35))
  const foco = cam * (1 - volta)
  const dono = entre(t, 'semana', 'semana', 0.2) * (1 - cam)
  const risco = em(t, 'escreve', 0.35, 0.95)
  const fala = boca(t, 'mascote')
  const cara = entre(t, 'otimista', 'otimista', 0.14)
  const px = 166 + 10 * risco,
    py = 313 + 34 * Math.sin(risco * Math.PI * 0.5) * 1.1
  // O quadro fica na altura do braço dele. A luva encosta a caneta na linha de baixo.
  return (
    <Camera
      t={t}
      x={mix(mix(270, 356, dono), 176, foco)}
      y={mix(mix(470, 430, dono), 438, foco)}
      z={1 + 0.42 * dono + 0.42 * foco}
    >
      <Sala t={t} />
      <g transform="translate(20 166) rotate(-2)" {...line}>
        <path d="M30 240L0 470M230 240L262 470" stroke="#140f22" strokeWidth="18" />
        <path d="M30 240L0 470M230 240L262 470" stroke="#b8743f" strokeWidth="9" />
        <rect x="-12" y="-12" width="290" height="262" rx="12" fill="#b8743f" />
        <rect width="266" height="238" rx="6" fill="#fffdf6" />
        <g textAnchor="middle" stroke="none" fill={ink}>
          <text x="133" y="40" fontSize="30" fill={red}>
            BOLÃO DO RENAN
          </text>
          <text x="133" y="68" fontSize="20">
            QUANTOS DIAS ELE DURA?
          </text>
        </g>
        <path d="M20 84H246M20 156H246" stroke="#d6cdbb" strokeWidth="4" />
        <g stroke="none" fill={ink} fontSize="25">
          <text x="24" y="130">
            SUPINO
          </text>
          <text x="24" y="206">
            EU
          </text>
        </g>
        {t > b.semana.i + b.semana.d * 0.5 && (
          <text
            x="244"
            y="133"
            textAnchor="end"
            fontSize="42"
            fill="#2f5fe0"
            stroke="none"
            transform={`translate(244 118) scale(${mola(t, b.semana.i + b.semana.d * 0.5, 3)}) translate(-244 -118)`}
          >
            7 DIAS
          </text>
        )}
        {risco > 0 && (
          <g fill="none" stroke={red} strokeWidth="9">
            <path
              d="M150 182L166 168V212"
              strokeDasharray="70"
              strokeDashoffset={70 * (1 - ramp(risco, 0, 0.45))}
            />
            {risco > 0.5 && (
              <text x="186" y="212" fontSize="38" fill={red} stroke="none" opacity={ramp(risco, 0.5, 0.7)}>
                DIA
              </text>
            )}
          </g>
        )}
      </g>
      <g transform="translate(418 446) scale(.86)">
        <Bro t={17.2 + 0.25 * wave(t * 0.2)} talk={boca(t, 'dono')} />
      </g>
      <g transform="translate(150 574) scale(1.02)">
        <Mascote
          t={t}
          humor={{
            talk: fala,
            serio: 0.25 + 0.35 * cara,
            calmo: 0,
            riso: 0.5 + 0.5 * cara,
            olhar: cara > 0.4 || volta > 0.5 ? [0.5, 0] : t < b.escreve.i ? [1, -0.4] : [0.2, -1],
          }}
          esq={{ em: [-90, 62] }}
          dir={{
            em: [mix(92, (px - 150 + 36) / 1.02, foco), mix(34, (py - 574 + 92) / 1.02, foco)],
            tipo: 'caneta',
            giro: mix(8, -26, foco),
            cai: mix(20, 6, foco),
          }}
        />
      </g>
    </Camera>
  )
}

/* ---------- 5. A casa, três dias seguidos no mesmo enquadramento ---------- */
function Telefone({ r = 0 }: { r?: number }) {
  return (
    <g transform={`rotate(${r})`} {...line}>
      <rect x="-19" y="-54" width="38" height="72" rx="8" fill="#332b3c" />
      <circle cx="-8" cy="-43" r="4" fill="#71647a" strokeWidth="2.5" />
    </g>
  )
}
const Garrafa = ({ cheio = 0.92, children }: { cheio?: number; children?: React.ReactNode }) => (
  <Mesinha>
    <g transform="translate(446 538)">
      {children}
      <Galao cheio={cheio} />
    </g>
  </Mesinha>
)
export function CenaCasa({ t }: Cena) {
  const fala = boca(t, 'renan')
  if (t < b.gota.i) {
    // Dia 2: rosca direta com o controle remoto
    const sobeC = vai(0.5 + 0.5 * wave((t - b.sofa.i) * 1.25 - 0.25))
    const desliga = ramp(t, b.controle.i, b.controle.i + 0.16)
    const chega = mola(t, b.sofa.i + 0.16, 2.6, 0.45)
    const mao: [number, number] = [
      mix(mix(100, 84, sobeC), 92, desliga),
      mix(mix(48, -40, sobeC), -36, desliga),
    ]
    return (
      <Camera t={t} z={1.04 + 0.03 * em(t, 'descanso')}>
        <Casa t={t} mesa={<Garrafa />}>
          <g transform="translate(280 492)">
            <Renan
              t={t}
              pernas={false}
              inclina={-3}
              cara={{
                talk: fala,
                riso: 0.55,
                sono: 0.34,
                olhar: desliga > 0 ? [0.8, -0.6] : [0, 0.2],
                sobe: 0.3,
              }}
              esq={{ em: [-74, 92], tipo: 'punho' }}
              dir={{ em: mao, tipo: 'segura', giro: mix(-10, 24, desliga) }}
            >
              <g transform={`translate(${mao[0]} ${mao[1] - 6}) rotate(${mix(-64, 30, desliga)})`} {...line}>
                <rect x="-11" y="-58" width="22" height="92" rx="8" fill="#332b3c" />
                <circle cy="-45" r="4.5" fill={red} strokeWidth="2" />
                <path d="M-4-28h.1M4-28h.1M-4-17h.1M4-17h.1" stroke="#c9c2d4" strokeWidth="5" />
              </g>
            </Renan>
          </g>
          <Coberta alto={584} t={t} />
        </Casa>
        {chega > 0 && desliga < 1 && (
          <g
            transform={`translate(350 ${mix(120, 243, Math.min(chega, 1.06))}) rotate(${1.5 * wave(t * 6) * Math.exp(-(t - b.sofa.i - 0.16) * 3)}) scale(${1.1 * (1 + 0.1 * desliga)} ${1.1 * (1 - desliga) + 0.02})`}
          >
            <Aviso t={t} />
          </g>
        )}
        {desliga > 0 && desliga < 1 && (
          <path
            d="M378 438L362 300"
            stroke={red}
            strokeWidth="5"
            strokeDasharray="10 9"
            opacity={1 - desliga * 0.5}
          />
        )}
      </Camera>
    )
  }
  if (t < b.coberta.i) {
    // Dia 3: uma gota. Uma.
    const g = (t - b.gota.i - 0.18) / 0.52
    const brilha = entre(t, 'sol', 'sol', 0.2)
    return (
      <Camera
        t={t}
        z={1.04 + 0.16 * vai(ramp(t, b.gota.i, b.gota.i + 0.3)) * (1 - vai(em(t, 'garoando', 0, 0.35)))}
        x={mix(270, 236, 1 - em(t, 'garoando', 0, 0.35))}
        y={mix(480, 440, 1 - em(t, 'garoando', 0, 0.35))}
      >
        <Casa t={t} sol={1 + brilha} gota={g} mesa={<Garrafa />}>
          <g transform="translate(292 540) rotate(5)">
            <Renan
              t={t}
              pernas={false}
              cabeca={6}
              cara={{
                talk: fala,
                riso: -0.3,
                sono: 0.3,
                sobe: 0.9,
                olhar: t < b.garoando.i + b.garoando.d * 0.35 ? [-1, -0.5 + 0.8 * clamp(g)] : [0, 0.1],
              }}
              esq={{
                em: [-108, 26 - 52 * entre(t, 'garoando', 'garoando', 0.16)],
                tipo: 'aponta',
                giro: -52,
              }}
              dir={{ em: [70, 92], tipo: 'punho' }}
            />
          </g>
          <Coberta alto={584} t={t} />
        </Casa>
      </Camera>
    )
  }
  // Dia 4: só a cabeça e o telefone. Depois, nem isso.
  const pego = t >= b.pego.i
  const esconde = pego ? vai(em(t, 'some', 0, 0.7)) : 0
  const culpa = pego ? em(t, 'pego') : 0
  const olho: [number, number] = pego
    ? culpa < 0.3
      ? [0, 0]
      : culpa < 0.62
        ? [-1, 0]
        : t < b['a-outra'].i
          ? [1, 0]
          : [0, 0.2]
    : [0.2, 0.3]
  const puxa = esconde * 152
  return (
    <Camera t={t} z={pego ? 1.34 : 1.04 + 0.05 * em(t, 'segunda')} x={pego ? 282 : 270} y={pego ? 506 : 480}>
      <Casa t={t} mesa={<Garrafa />}>
        <clipPath id="no-sofa">
          <rect x="-200" y="-200" width="940" height="870" />
        </clipPath>
        <g clipPath="url(#no-sofa)">
          <g transform={`translate(270 ${632 - 4 * esconde}) rotate(-8)`}>
            <Renan
              t={t}
              pernas={false}
              cara={{
                talk: fala * 0.8,
                riso: pego ? -0.4 : 0.2,
                sono: pego ? 0 : 0.72,
                susto: pego ? 0.5 * (1 - esconde) : 0,
                olhar: olho,
                sobe: pego ? 0.9 : 0.2,
                pisca: false,
              }}
              esq={{ em: [-60, 30], tipo: 'punho' }}
              dir={{ em: [84, -92 + 60 * esconde], tipo: 'segura', giro: -14 }}
            >
              <g transform={`translate(82 ${-104 + 60 * esconde})`}>
                <Telefone r={-10} />
              </g>
            </Renan>
          </g>
        </g>
        <Coberta alto={582 - puxa} t={t} w={166 + 4 * esconde} />
        {pego && esconde > 0.1 && (
          <g fill="#ffc39a">
            {[-1, 1].map((s) => (
              <g
                key={s}
                transform={`translate(${270 + s * 74} ${592 - puxa}) scale(${s} 1)`}
                opacity={ramp(esconde, 0.1, 0.2)}
              >
                <MaoRenan tipo="punho" />
              </g>
            ))}
          </g>
        )}
      </Casa>
    </Camera>
  )
}

/* ---------- 6. "Hoje é segunda" ---------- */
export function CenaLigacao({ t }: Cena) {
  const fala = boca(t, 'mascote')
  const seco = ramp(t, b['hoje-segunda'].i + b['hoje-segunda'].d * 0.42, b['hoje-segunda'].f)
  return (
    <Camera t={t} x={302} y={478} z={1.4 + 0.1 * vai(ramp(t, b.calendario.i, b.silencio.f))}>
      <Sala t={t} />
      <g transform="translate(402 352) rotate(4) scale(.96)">
        <Folhinha dia="4" mes="JANEIRO" semana="SEGUNDA" />
      </g>
      <g transform="translate(236 528) scale(1.16)">
        <Mascote
          t={t}
          humor={{ talk: fala, serio: 0.4 + 0.45 * seco, riso: -0.1, olhar: [0.35 * (1 - seco), 0] }}
          esq={{ em: [-90, 62] }}
          dir={{ em: [84, 4], tipo: 'celular', cai: 30 }}
        />
      </g>
    </Camera>
  )
}

/* ---------- 7. Um mês em um segundo ---------- */
const DIAS = ['SEGUNDA', 'TERÇA', 'QUARTA', 'QUINTA', 'SEXTA', 'SÁBADO', 'DOMINGO']
export const diaDe = (t: number) => Math.min(32, 5 + Math.floor(27.01 * em(t, 'folhas') ** 1.7))
export function CenaFevereiro({ t }: Cena) {
  const k = em(t, 'folhas')
  const dia = diaDe(t)
  const mes = dia > 31
  const perto = vai(em(t, 'folhas', 0.35, 1))
  const giro = 27 * k ** 1.7
  const noite = k < 1 ? Math.max(0, wave(Math.min(giro, 26.5) * 0.24 - 0.25)) * 0.9 : 0
  return (
    <Camera t={t} x={mix(270, 392, perto)} y={mix(480, 470, perto)} z={1.04 + 0.28 * perto}>
      <Casa
        t={t}
        noite={noite}
        parede={
          <g transform="translate(330 318) rotate(3) scale(.8)">
            <Folhinha
              dia={mes ? '1' : String(dia)}
              mes={mes ? 'FEVEREIRO' : 'JANEIRO'}
              semana={DIAS[(dia - 4) % 7]}
              vira={k < 1 ? giro % 1 : 0}
            />
          </g>
        }
        mesa={
          <Garrafa cheio={mix(0.92, 0.3, k)}>
            <Planta
              cresce={ease(em(t, 'folhas', 0.25, 1)) * 0.94 + 0.06 * em(t, 'virou-vaso', 0, 0.3)}
              t={t}
            />
          </Garrafa>
        }
      >
        <g transform="translate(206 590) rotate(-4)" {...line}>
          <path d="M-106 22Q-92-26-38-18Q6-40 52-14Q100-22 112 30Z" fill="url(#xadrez)" />
        </g>
      </Casa>
      {/* A faixa 2027 ficou no galão */}
      <g transform="translate(446 583) rotate(-4)" {...line}>
        <path d="M-26-9Q0 4 26-9L27 9Q0 22-27 9Z" fill="#fff8ec" strokeWidth="4" />
        <path d="M24 0Q40 2 44 20L34 18Q30 8 22 8Z" fill="#fff8ec" strokeWidth="4" />
        <text y="10" textAnchor="middle" fontSize="15" fill={ink} stroke="none" letterSpacing="1">
          2027
        </text>
      </g>
    </Camera>
  )
}

/* ---------- 8. A padaria ---------- */
function RenanDeCostas({ t }: { t: number }) {
  return (
    <g {...line}>
      <path d="M-26-36Q-64-34-64-8L-52 34Q-70 72-48 130H48Q70 72 52 34L64-8Q64-34 26-36Z" fill="#8d93a5" />
      <path
        d="M-64-8L-92 52Q-96 74-76 84M64-8L92 30Q96 52 66 50"
        fill="none"
        stroke="#140f22"
        strokeWidth="36"
      />
      <path
        d="M-64-8L-92 52Q-96 74-76 84M64-8L92 30Q96 52 66 50"
        fill="none"
        stroke="#ffc39a"
        strokeWidth="24"
      />
      <path
        d="M-66-14L-84 24M66-14L82 18"
        fill="none"
        stroke="#8d93a5"
        strokeWidth="32"
        strokeLinecap="butt"
      />
      <g transform={`translate(0 ${-46 + 2 * wave(t * 2.2)})`}>
        {[-1, 1].map((s) => (
          <path key={s} d="M54-98Q82-104 82-78Q80-58 56-60Z" transform={`scale(${s} 1)`} fill="#ffc39a" />
        ))}
        <path d="M-24-20H24V8H-24Z" fill="#e58d68" />
        <path
          d="M-62-58Q-90-84-74-122Q-84-170-42-180Q-20-206 14-188Q62-196 70-152Q92-112 66-62Q70-34 42-26Q0-10-44-26Q-72-36-62-58Z"
          fill="#c9582b"
        />
        <path d="M-40-150Q-14-172 18-162M-34-58Q-4-46 30-58" stroke="#ee8a4c" fill="none" strokeWidth="7" />
      </g>
    </g>
  )
}
export function CenaPadaria({ t }: Cena) {
  const anda = vai(em(t, 'sininho', 0.05, 0.78))
  const passo = anda < 1 ? wave(em(t, 'sininho', 0.05, 0.78) * 2.2) * Math.sin(anda * Math.PI) : 0
  const ve = ease(ramp(t, b.sininho.i + b.sininho.d * 0.8, b.renan.i + 0.1))
  const pulo = Math.sin(clamp((t - b.sininho.i - b.sininho.d * 0.8) / 0.3) * Math.PI) * 30
  const viraK = em(t, 'vira', 0.3, 0.62)
  const frenteDele = viraK > 0.5
  const gira = Math.abs(Math.cos(viraK * Math.PI))
  const falaR = boca(t, 'renan'),
    falaM = boca(t, 'mascote')
  const engole = em(t, 'engole', 0.25, 0.85)
  const cheia = 1 - vai(engole)
  const orgulho = entre(t, 'antigo', 'antigo', 0.2)
  const tira =
    vai(em(t, 'chapeu-2', 0.1, 0.65)) *
    (1 - vai(ramp(t, b['outra-pessoa'].i + 0.1, b['outra-pessoa'].i + 0.6)))
  const arco = Math.sin(tira * Math.PI)
  const amigo = t >= b['outra-pessoa'].i && t < b.pensa.i
  const fecha = ramp(t, b.fechado.i, b.fechado.i + 0.12)
  const segunda = t >= b.fechado.i + b.fechado.d * 0.52
  const seco = ease(ramp(t, b.fechado.f, b.fechado.f + 0.3))

  // Plano: aberto, close nele, aberto, close no mascote, aberto, close no olhar pra câmera
  const planos: [string, number, number, number][] = [
    ['sininho', 270, 478, 1.05],
    ['renan', 150, 498, 1.7 + 0.1 * em(t, 'renan')],
    ['vira', 318, 440, 1.18 + 0.1 * em(t, 'vira')],
    ['novo-morreu', 376, 408, 1.72 + 0.12 * ramp(t, b['novo-morreu'].i, b.engole.f)],
    ['antigo', 280, 470, 1.1 + 0.03 * em(t, 'antigo')],
    ['outra-pessoa', 160, 500, 1.6 + 0.06 * em(t, 'outra-pessoa')],
    ['amanha', 272, 472, 1.1 + 0.05 * ramp(t, b.amanha.i, b.fechado.f)],
    ['camera', 158, 498, 1.7 + 0.5 * vai(em(t, 'camera'))],
  ]
  const [, x, y, z] = planos.findLast(([id]) => t >= b[id].i) ?? planos[0]

  const cx = mix(0, -14, tira) - 30 * arco,
    cy = mix(0, 114, tira)
  const pega = clamp(tira * 6)
  return (
    <Camera t={t} x={x} y={y} z={z}>
      <Padaria t={t} frente={<Vitrine />}>
        <g transform="translate(240 402) rotate(-3) scale(.7)">
          <Folhinha dia="1" mes="FEVEREIRO" semana="SEGUNDA" />
        </g>
        <g transform={`translate(382 490) scale(${Math.max(gira, 0.12)} 1)`}>
          {frenteDele ? (
            <Renan
              t={t}
              roupa="velho"
              barriga={1}
              pernas
              cabeca={orgulho * 4 * wave(t * 0.9) - 5 * (amigo ? 1 : 0)}
              cara={{
                talk: falaR,
                cheia: t < b.antigo.i ? cheia : 0,
                riso: orgulho || fecha ? 0.9 : t < b.antigo.i ? 0 : 0.35,
                susto: t < b['novo-morreu'].i ? 0.75 : 0,
                sobe: t < b['novo-morreu'].i ? 1 : amigo ? 0.8 : 0.2,
                olhar: segunda
                  ? [0, 0]
                  : t >= b['novo-morreu'].i && t < b['novo-morreu'].f
                    ? [-0.2, 0.6]
                    : [-0.9, 0.35],
                sono: t >= b['novo-morreu'].i && t < b.antigo.i ? 0.25 : 0,
              }}
              esq={
                orgulho > 0.1
                  ? { em: [mix(-82, -18, orgulho), mix(88, 46, orgulho)], tipo: 'aberta', giro: -70 }
                  : fecha
                    ? {
                        em: [-92, 10 - 18 * mola(t, b.fechado.i)],
                        tipo: segunda ? 'aponta' : 'joia',
                        giro: segunda ? 8 : 0,
                      }
                    : { em: [-82, 88], tipo: 'punho' }
              }
              dir={{ em: [102, mix(14, -14, orgulho)], tipo: 'segura', giro: -6 }}
            >
              <g transform={`translate(101 ${mix(-8, -36, orgulho)}) rotate(6) scale(1.15)`}>
                <Coxinha mordidas={2} />
              </g>
            </Renan>
          ) : (
            <RenanDeCostas t={t} />
          )}
        </g>
        {engole > 0 && engole < 1 && (
          <ellipse
            cx="382"
            cy={mix(442, 470, engole)}
            rx="21"
            ry="9"
            fill="#e58d68"
            stroke={ink}
            strokeWidth="4"
          />
        )}
        {/* Farelo enquanto mastiga */}
        {t > b['novo-morreu'].i &&
          t < b.engole.f &&
          seq(4).map((i) => {
            const q = (t * 1.3 + i * 0.27) % 1
            return (
              <circle
                key={i}
                cx={376 + (i - 1.5) * 16}
                cy={430 + 96 * q * q}
                r={3.6 - 2 * q}
                fill="#e59a35"
                stroke={ink}
                strokeWidth="1.6"
              />
            )
          })}
        <g transform={`translate(${mix(-120, 130, anda)} 528)`}>
          <Mascote
            t={t}
            passo={passo}
            pula={pulo}
            naMao={tira > 0.02}
            chapeu={tira > 0.02 ? [cx, cy, -9 * tira] : [0, -pulo * 0.9 - 7 * ve * (t < b.vira.i ? 1 : 0), 0]}
            inclina={5 * tira + 4 * passo}
            desce={6 * tira}
            humor={{
              talk: falaM,
              choque: t < b['novo-morreu'].i ? ve : 0,
              triste: 0.6 * tira,
              serio: seco * 0.9 + (amigo || t < b['novo-morreu'].i ? 0 : 0.2),
              riso: amigo ? 0.8 : seco ? 0 : 0.1,
              olhar: seco ? [0, 0] : tira > 0.5 ? [0.3, 0.9] : [1, -0.3],
            }}
            esq={
              tira > 0.02
                ? {
                    em: [mix(-92, -60 + cx, pega), mix(60, -60 + cy, pega)],
                    tipo: 'pinca',
                    giro: -24,
                    cai: 6,
                  }
                : { em: [-92, 60 - 30 * ve * (t < b.vira.i ? 1 : 0)] }
            }
            dir={amigo ? { em: [96, 10 + 8 * wave(t * 0.9)], tipo: 'aberta', giro: 18 } : { em: [90, 62] }}
          />
        </g>
      </Padaria>
    </Camera>
  )
}

/* ---------- 9. Manda pro teu Renan ---------- */
export function CenaFim({ t }: Cena) {
  const k = t - b.cartao.i
  const e = mola(t, b.cartao.i, 2.2, 0.5)
  const aviao = vai((k - 0.9) / 0.9)
  const linha = mola(t, b.manda.i, 2.8, 0.5)
  const segunda = mola(t, b.manda.i + b.manda.d * 0.55, 2.8, 0.5)
  return (
    <>
      <rect width="540" height="960" fill={red} />
      <g opacity=".5" transform="translate(10 51)">
        <Impact t={t * 0.5} c="#ff8a3c" />
      </g>
      <g textAnchor="middle" paintOrder="stroke" stroke={ink} strokeLinejoin="round">
        <text
          transform={`translate(270 212) rotate(-4) scale(${linha})`}
          fontSize="66"
          strokeWidth="17"
          fill={milk}
        >
          MANDA PRO
        </text>
        <text
          transform={`translate(270 296) rotate(-4) scale(${segunda})`}
          fontSize="86"
          strokeWidth="19"
          fill={gold}
        >
          TEU RENAN
        </text>
      </g>
      <g transform={`translate(270 ${mix(1020, 676, e)}) scale(1.3)`}>
        <Renan
          t={t}
          roupa="velho"
          pernas={false}
          barriga={1}
          cabeca={4 * wave(t * 0.7)}
          cara={{
            cheia: 1,
            riso: 0.9,
            olhar: [aviao > 0.02 && aviao < 1 ? 0.8 : 0, aviao > 0.02 ? -0.5 : 0],
            sobe: 0.5,
          }}
          esq={{ em: [-84, 20 + 4 * wave(t)], tipo: 'joia', giro: 0 }}
          dir={{ em: [100, 10], tipo: 'segura', giro: -6 }}
        >
          <g transform="translate(99 -12) rotate(6) scale(1.15)">
            <Coxinha mordidas={1} />
          </g>
        </Renan>
      </g>
      <g
        opacity={ramp(k, 0.9, 1.05)}
        transform={`translate(${mix(96, 462, aviao)} ${mix(700, 372, aviao) - 60 * Math.sin(aviao * Math.PI)}) rotate(${mix(-30, 6, aviao) + 4 * wave(t * 0.8)}) scale(1.25)`}
        {...line}
      >
        <path d="M-38-6L38-34L10 34L-4 8Z" fill="white" />
        <path d="M-4 8L38-34" fill="none" />
      </g>
      <g transform={`translate(0 ${mix(330, 0, e)})`}>
        <Etiqueta x={270} y={776} w={330} tam={30} r={-2} cor={milk}>
          ANTES DE SEGUNDA
        </Etiqueta>
      </g>
    </>
  )
}

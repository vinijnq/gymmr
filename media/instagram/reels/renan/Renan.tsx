import { ink, wave } from '../desenho'
import { line } from '../milagre/Sala'

const PELE = '#ffc39a',
  SOMBRA = '#e58d68',
  CABELO = '#c9582b',
  MECHA = '#ee8a4c',
  ROSA = '#ff4b87',
  AZUL = '#2f5fe0'

type Ponto = [number, number]
export type Mao = {
  /** Onde o pulso fica, a partir do meio do peito. */
  em: Ponto
  /** Lado pra onde o cotovelo dobra. */
  dobra?: number
  tipo?: 'punho' | 'aberta' | 'aponta' | 'segura' | 'joia'
  giro?: number
  atras?: boolean
}

/** Dois ossos do ombro ao pulso. O braço nunca solta: se a mão fica longe, ele estica. */
function cotovelo([ax, ay]: Ponto, [bx, by]: Ponto, dobra: number, osso = 62): Ponto {
  const dx = bx - ax,
    dy = by - ay,
    d = Math.hypot(dx, dy) || 1,
    h = Math.sqrt(Math.max(0, osso * osso - (d * d) / 4))
  return [(ax + bx) / 2 - (dy / d) * h * dobra, (ay + by) / 2 + (dx / d) * h * dobra]
}
function Membro({ p, cor, w }: { p: Ponto[]; cor: string; w: number }) {
  const [a, c, z] = p
  const perto = (u: Ponto, k: number): Ponto => [c[0] + (u[0] - c[0]) * k, c[1] + (u[1] - c[1]) * k]
  const [e, f] = [perto(a, 0.3), perto(z, 0.3)]
  const reto = `M${a[0]} ${a[1]}L${e[0]} ${e[1]}Q${c[0]} ${c[1]} ${f[0]} ${f[1]}L${z[0]} ${z[1]}`
  return (
    <g fill="none" strokeLinecap="round" strokeLinejoin="round">
      <path d={reto} stroke="#140f22" strokeWidth={w + 10} />
      <path d={reto} stroke={cor} strokeWidth={w} />
    </g>
  )
}
export function MaoRenan({ tipo = 'punho', giro = 0 }: { tipo?: Mao['tipo']; giro?: number }) {
  return (
    <g transform={`rotate(${giro})`} {...line} fill={PELE}>
      {tipo === 'aberta' ? (
        <>
          <path d="M-13 6Q-32 2-34-12Q-32-21-22-15L-15-10L-20-37Q-20-47-12-46Q-6-45-5-36L-3-22L-1-43Q1-52 8-50Q14-48 13-39L11-22L18-37Q23-44 28-40Q33-36 29-28L19-5Q18 12 4 14Q-7 14-13 6Z" />
          <path d="M-9-2Q0 5 9-1" fill="none" stroke={SOMBRA} strokeWidth="3" />
        </>
      ) : tipo === 'aponta' ? (
        <>
          <path d="M-14 9Q-22-4-14-16L-9-20L-9-52Q-8-62 0-62Q9-61 9-51L8-24Q23-26 22-14Q23 2 17 11Q3 19-14 9Z" />
          <path d="M-13-7Q-1-13 7-7Q9 0 1 2L-6 3" />
          <path d="M9-13H20M9-3H20" fill="none" strokeWidth="3" />
        </>
      ) : tipo === 'joia' ? (
        <>
          <path d="M-15-8Q-9-22-9-38Q-5-51 4-46Q12-40 7-20L20-19Q30-15 24-6Q30 1 22 7Q24 16 13 17L-10 15Q-19 6-15-8Z" />
          <path d="M8-7H22M8 5H21" fill="none" strokeWidth="3" />
        </>
      ) : tipo === 'segura' ? (
        <>
          <path d="M-18 8Q-26-10-15-20Q-6-26 2-19Q9-25 16-18Q25-14 21-3Q24 10 13 15Q-5 20-18 8Z" />
          <path d="M-5-18L-5-6M6-18L7-6M16-14L15-3" fill="none" strokeWidth="3" />
          <path d="M-18 4Q-31-2-25-14Q-18-23-11-13L-9-2" />
        </>
      ) : (
        <>
          <path d="M-17 9Q-24-9-14-18Q-1-26 14-18Q24-9 18 8Q2 20-17 9Z" />
          <path d="M-4-19V-7M7-19V-7M-16-2Q-4-7 5-1Q7 6-2 8" fill="none" strokeWidth="3" />
        </>
      )}
    </g>
  )
}

export type Cara = {
  talk?: number
  /** -1 triste, 0 reta, 1 sorriso aberto. */
  riso?: number
  /** 0 a 1: olho fechando de cima pra baixo. */
  sono?: number
  olhar?: Ponto
  /** Sobrancelha: -1 brava e convencida, 1 assustada. */
  sobe?: number
  /** Bochecha cheia de coxinha. */
  cheia?: number
  susto?: number
  faixa?: boolean
  pisca?: boolean
}
export function Cabeca({
  t,
  talk = 0,
  riso = 0.6,
  sono = 0,
  olhar = [0, 0],
  sobe = 0,
  cheia = 0,
  susto = 0,
  faixa = true,
  pisca = true,
}: Cara & { t: number }) {
  const c = cheia
  const fecha = pisca && t % 2.9 > 2.77 && susto < 0.3 ? 1 : sono
  const mastiga = c * (0.5 + 0.5 * wave(t * 2.3)) * (talk > 0 ? 0.3 : 1)
  const queixo = 6 * talk + 3 * mastiga
  const lado = 52 + 21 * c
  const raio = 23 + 3 * susto
  const abre = Math.max(talk, susto * 0.55)
  return (
    <g {...line}>
      {/* Cabelo de trás e orelhas */}
      <path
        d={
          faixa
            ? 'M-57-112Q-92-128-77-154Q-94-182-60-192Q-58-224-26-211Q-8-240 16-214Q47-229 53-197Q90-194 76-160Q92-132 57-112Z'
            : 'M-58-58Q-92-84-76-122Q-86-170-44-180Q-20-206 14-188Q62-196 70-152Q92-112 72-84Q72-66 58-54Z'
        }
        fill={CABELO}
      />
      {[-1, 1].map((s) => (
        <g key={s} transform={`translate(${s * (61 + 6 * c)} -76) scale(${s} 1)`}>
          <path d="M-8-20Q18-28 20-4Q20 18-4 20Z" fill={PELE} />
          <path d="M1-9Q11-9 8 5" fill="none" stroke={SOMBRA} strokeWidth="4" />
        </g>
      ))}
      <path
        d={`M-57-112Q-58-150 0-150Q58-150 57-112L${lado}-58Q${lado + 5 * c} ${-16 + 6 * c} 24 ${2 + queixo}Q0 ${9 + queixo}-24 ${2 + queixo}Q${-lado - 5 * c} ${-16 + 6 * c}-${lado}-58Z`}
        fill={PELE}
      />
      {/* Bochechas e sardas */}
      <g stroke="none">
        {[-1, 1].map((s) => (
          <g key={s} transform={`translate(${s * (36 + 12 * c)} -44)`}>
            <ellipse rx={13 + 6 * c} ry={9 + 7 * c} fill="#ff8f78" opacity=".55" />
            <path d="M-7-3h.1M0 3h.1M7-4h.1" stroke="#b5583a" strokeWidth="4" strokeLinecap="round" />
          </g>
        ))}
      </g>
      {faixa ? (
        <>
          <path
            d="M-59-113Q-76-138-54-136Q-61-158-31-149Q-26-171-6-152Q10-173 25-150Q48-164 50-138Q72-142 59-113Z"
            fill={CABELO}
          />
          <path
            d="M-38-172Q-30-192-14-188M10-196Q28-204 38-184M-60-168Q-64-176-56-182"
            stroke={MECHA}
            fill="none"
            strokeWidth="7"
          />
          <path d="M-60-134Q0-154 60-134L58-107Q0-126-58-107Z" fill="#fff8ec" />
          <path d="M-59-127Q0-147 60-127M-58-114Q0-133 58-114" stroke={ROSA} strokeWidth="4" fill="none" />
          <text
            y="-122"
            textAnchor="middle"
            fontSize="20"
            fontFamily="Lilita One"
            fill={ink}
            stroke="none"
            letterSpacing="2"
          >
            2027
          </text>
        </>
      ) : (
        <>
          <path
            d="M-63-98Q-82-146-44-164Q-10-188 32-170Q76-160 66-98Q56-112 50-122Q46-106 32-104Q34-118 26-126Q12-104-8-106Q-2-120-10-128Q-24-104-42-104Q-38-116-46-122Q-58-114-63-98Z"
            fill={CABELO}
          />
          <path d="M-42-146Q-22-166 2-160M24-156Q44-150 50-134" stroke={MECHA} fill="none" strokeWidth="7" />
        </>
      )}
      {/* Óculos. O branco do olho é a própria lente. */}
      {[-1, 1].map((s) => (
        <g key={s} transform={`translate(${s * 25} -78)`}>
          <circle r={raio} fill="white" strokeWidth="6" />
          {fecha < 0.95 && (
            <g transform={`translate(${olhar[0] * 10} ${olhar[1] * 9 + 2})`}>
              <circle r={susto > 0.4 ? 5 : 9} fill={ink} stroke="none" />
              {susto <= 0.4 && <circle cx="-3" cy="-4" r="3" fill="white" stroke="none" />}
            </g>
          )}
          {fecha > 0.02 && (
            <>
              <path
                d={`M${-raio + 2} ${-3}A${raio - 2} ${raio - 2} 0 0 1 ${raio - 2}-3Q0 ${-3 + 24 * fecha * 1.6 - 12} ${-raio + 2}-3Z`}
                fill={SOMBRA}
                strokeWidth="3.4"
              />
            </>
          )}
          <circle r={raio} fill="none" strokeWidth="6" />
          <path d="M-13-10Q-8-17 0-17" stroke="white" strokeWidth="4" fill="none" opacity=".9" />
          <path
            d={`M${-s * 19} ${-31 - 9 * sobe - 4 * susto + (sobe < 0 ? -sobe * 7 : 0)}Q0 ${-39 - 8 * sobe - 6 * susto} ${s * 19} ${-32 - 3 * sobe - 3 * susto + (sobe < 0 ? sobe * 9 : 0)}`}
            stroke="#8d3517"
            strokeWidth="9"
            fill="none"
          />
        </g>
      ))}
      <path d="M-5-80Q0-85 5-80" fill="none" strokeWidth="6" />
      {/* Nariz */}
      <path d="M-7-66Q-19-43 0-42Q20-42 10-64" fill={SOMBRA} strokeWidth="4" />
      {/* Boca */}
      {abre > 0.07 ? (
        <g transform={`translate(0 ${-21 + 2 * c})`}>
          <path
            d={`M${-16 - 9 * abre} ${-4 - 5 * riso * abre}Q0 ${2 - 7 * abre} ${16 + 9 * abre} ${-4 - 5 * riso * abre}Q${15 + 6 * abre} ${8 + 21 * abre} 0 ${8 + 21 * abre}Q${-15 - 6 * abre} ${8 + 21 * abre} ${-16 - 9 * abre} ${-4 - 5 * riso * abre}Z`}
            fill="#5b1830"
            strokeWidth="4"
          />
          {c > 0.4 ? (
            <path
              d={`M-12 ${4 + 12 * abre}Q-6-4 2 3Q10-3 13 ${5 + 10 * abre}Q0 ${14 + 14 * abre}-12 ${4 + 12 * abre}Z`}
              fill="#f2bd55"
              strokeWidth="3"
            />
          ) : (
            <path
              d={`M-9 ${5 + 18 * abre}Q0 ${-1 + 13 * abre} 9 ${5 + 18 * abre}Q0 ${9 + 20 * abre}-9 ${5 + 18 * abre}Z`}
              fill="#ff7c77"
              stroke="none"
            />
          )}
          <path d="M-9-4L-8 5H0V-3M0-3V5H8L9-4" fill="white" strokeWidth="3" />
        </g>
      ) : c > 0.3 ? (
        <path
          d={
            riso > 0.7
              ? 'M-18-22Q0-6 18-22'
              : `M-13 ${-18 + 3 * mastiga}Q-5 ${-24 + 5 * mastiga} 1-19Q7 ${-14 - 4 * mastiga} 14 ${-19 + 2 * mastiga}`
          }
          fill="none"
          strokeWidth="5"
        />
      ) : riso > 0.45 ? (
        <g>
          <path d="M-27-27Q0-15 27-28Q21 0 0 0Q-21 0-27-27Z" fill="#5b1830" strokeWidth="4" />
          <path d="M-24-25Q0-14 24-26L21-16Q0-7-20-15Z" fill="white" strokeWidth="2.5" />
        </g>
      ) : (
        <path d={`M-17-18Q0 ${-18 + 22 * riso} 17-19`} fill="none" strokeWidth="5" />
      )}
    </g>
  )
}

export function Renan({
  t,
  roupa = 'novo',
  cara = {},
  esq,
  dir,
  inclina = 0,
  cabeca = 0,
  agacha = 0,
  pernas = true,
  passo = 0,
  pes = [
    [-34, 246],
    [36, 246],
  ],
  barriga = 0,
  children,
  frente,
}: {
  t: number
  roupa?: 'novo' | 'velho'
  cara?: Cara
  esq: Mao
  dir: Mao
  inclina?: number
  cabeca?: number
  /** Amassa o corpo no impacto. Negativo estica. */
  agacha?: number
  pernas?: boolean
  passo?: number
  pes?: [Ponto, Ponto]
  barriga?: number
  /** Objeto atrás das mãos, na frente do corpo. */
  children?: React.ReactNode
  /** Objeto na frente de tudo. */
  frente?: React.ReactNode
}) {
  const novo = roupa === 'novo'
  const ar = 2 * wave(t * 0.42)
  const desce = 46 * agacha
  const g = barriga * 22
  const ombros: Ponto[] = [
    [-50, -18 + ar + desce],
    [50, -18 + ar + desce],
  ]
  const gira = ([x, y]: Ponto): Ponto => {
    const a = (inclina * Math.PI) / 180,
      cx = 0,
      cy = 100 + desce
    return [
      cx + (x - cx) * Math.cos(a) - (y - cy) * Math.sin(a),
      cy + (x - cx) * Math.sin(a) + (y - cy) * Math.cos(a),
    ]
  }
  const braco = (m: Mao, i: number) => {
    const o = gira(ombros[i])
    const c = cotovelo(o, m.em, (m.dobra ?? 1) * (i ? -1 : 1))
    const ang = (Math.atan2(m.em[1] - c[1], m.em[0] - c[0]) * 180) / Math.PI + 90
    return (
      <g>
        <Membro p={[o, c, m.em]} cor={novo ? PELE : PELE} w={23} />
        {novo ? (
          <g transform={`translate(${m.em[0]} ${m.em[1]}) rotate(${ang})`}>
            <rect x="-17" y="6" width="34" height="17" rx="6" fill="#fff8ec" {...line} />
            <path d="M-15 14H15" stroke={ROSA} strokeWidth="4" />
          </g>
        ) : (
          <g
            transform={`translate(${o[0]} ${o[1]}) rotate(${(Math.atan2(c[1] - o[1], c[0] - o[0]) * 180) / Math.PI})`}
          >
            <path d="M-16-20Q6-27 34-22L36 22Q8 27-16 20Z" fill="#8d93a5" {...line} />
            <path d="M28-20L30 20" stroke="#6b7186" strokeWidth="4" fill="none" />
          </g>
        )}
        <g transform={`translate(${m.em[0]} ${m.em[1]})`}>
          <g transform={i ? undefined : 'scale(-1 1)'}>
            <MaoRenan tipo={m.tipo} giro={(i ? 1 : -1) * (m.giro ?? ang)} />
          </g>
        </g>
      </g>
    )
  }
  const quadril = 108 + desce
  return (
    <g>
      {esq.atras && braco(esq, 0)}
      {dir.atras && braco(dir, 1)}
      {pernas &&
        [0, 1].map((i) => {
          const s = i ? 1 : -1
          const [px, py] = pes[i]
          const q: Ponto = [s * 23, quadril + 20]
          const sobe = Math.max(0, s * passo) * 26
          const fx = px + passo * s * -20
          const fy = py - sobe
          const k: Ponto = [(q[0] + fx) / 2 + s * (4 + 26 * agacha), (q[1] + fy) / 2 - 2]
          return (
            <g key={i}>
              <Membro p={[q, k, [fx, fy - 12]]} cor={PELE} w={24} />
              <g transform={`translate(${fx} ${fy})`} {...line}>
                {novo ? (
                  <>
                    <path d="M-15-62H15L16-8H-15Z" fill="white" transform={`rotate(${s * -3})`} />
                    <path d="M-14-52H14M-14-43H14" stroke={ROSA} strokeWidth="4" />
                    <g transform={`scale(${s} 1)`}>
                      <path d="M-20-15Q-2-22 16-16Q26-3 45-1Q55 3 52 15H-22Q-27 0-20-15Z" fill="#fffdf6" />
                      <path d="M-23 9H53V18H-22Z" fill={ROSA} />
                      <path d="M14-10l-7 6m15 0l-7 6" stroke="#a9a2b8" strokeWidth="3.5" />
                    </g>
                  </>
                ) : (
                  <>
                    <path d="M-15-42H15L16-6H-15Z" fill="#f2eee6" />
                    <g transform={`scale(${s} 1)`}>
                      <path d="M-16-12Q6-20 32-6Q44 2 40 12H-18Q-22 0-16-12Z" fill="#f2eee6" />
                      <path d="M-24 9H46V18H-24Z" fill="#3a63b8" />
                      <path d="M-8 10Q8-22 34 10" fill="none" stroke="#3a63b8" strokeWidth="9" />
                    </g>
                  </>
                )}
              </g>
            </g>
          )
        })}
      <g transform={`rotate(${inclina} 0 ${100 + desce})`}>
        <g transform={`translate(0 ${desce})`}>
          {pernas && (
            <path
              d={`M-40 ${92}Q0 104 40 92L55 162Q32 172 6 164L0 132L-6 164Q-32 172-55 162Z`}
              fill={novo ? AZUL : '#5a5f75'}
              {...line}
            />
          )}
          {pernas && novo && <path d="M-46 116L-51 158M46 116L51 158" stroke="white" strokeWidth="5" />}
          <path d="M-15-62H15V-22Q0-10-15-22Z" fill={SOMBRA} {...line} />
          {novo ? (
            <>
              <path
                d={`M-22-34Q-62-36-60-8L-46 30Q${-42 - g} 70-42 104H42Q${42 + g} 70 46 30L60-8Q62-36 22-34Q0-14-22-34Z`}
                fill={PELE}
                {...line}
              />
              <path
                d={`M-37-34L-20-35Q-16 6 0 6Q16 6 20-35L37-34Q34 4 50 26Q${44 + g} 64 44 108Q0 118-44 108Q${-44 - g} 64-50 26Q-34 4-37-34Z`}
                fill={ROSA}
                {...line}
              />
              <path d="M-43 100Q0 110 43 100" stroke="#b81f5c" fill="none" strokeWidth="5" />
              <g textAnchor="middle" fontFamily="Lilita One" fill="white" transform="rotate(-4)">
                <text y="48" fontSize="30">
                  NOVO
                </text>
                <text y="80" fontSize="35">
                  EU
                </text>
              </g>
            </>
          ) : (
            <>
              <path
                d={`M-26-36Q-64-34-64-8L-50 34Q${-46 - g} 72-46 112Q0 122 46 112Q${46 + g} 72 50 34L64-8Q64-34 26-36Q0-16-26-36Z`}
                fill="#8d93a5"
                {...line}
              />
              <path d="M-26-36Q0-10 26-36" fill="none" stroke="#6b7186" strokeWidth="6" />
              <g
                textAnchor="middle"
                fontFamily="Lilita One"
                fill="#d9dce6"
                opacity=".9"
                transform="rotate(-3)"
              >
                <text y="40" fontSize="21">
                  FÉRIAS
                </text>
                <text y="72" fontSize="33">
                  2019
                </text>
              </g>
              <path d="M22 90q10-8 16 2q-6 10-16-2" fill="#c98a3c" stroke="none" opacity=".8" />
            </>
          )}
          <g transform={`translate(0 ${-46 + ar}) rotate(${cabeca})`}>
            <Cabeca t={t} faixa={novo} {...cara} />
          </g>
        </g>
        {novo && <Etiqueta t={t} y={desce} />}
      </g>
      {children}
      {!esq.atras && braco(esq, 0)}
      {!dir.atras && braco(dir, 1)}
      {frente}
    </g>
  )
}
/** A roupa é tão nova que ainda tem o preço. */
function Etiqueta({ t, y }: { t: number; y: number }) {
  return (
    <g transform={`translate(47 ${34 + y}) rotate(${-16 + 13 * wave(t * 1.1)})`} {...line}>
      <path d="M0 0Q6 12 4 20" fill="none" strokeWidth="3" />
      <path d="M-12 30L4 18L20 30V62H-12Z" fill="#ffc534" strokeWidth="4" />
      <circle cx="4" cy="30" r="3" fill="white" strokeWidth="2.5" />
      <text x="4" y="52" textAnchor="middle" fontSize="12.5" fontFamily="Lilita One" fill={ink} stroke="none">
        R$39
      </text>
    </g>
  )
}

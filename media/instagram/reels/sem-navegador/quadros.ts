// Renderiza um Reel sem navegador: cada quadro vira SVG, e o FFmpeg (com librsvg) vira imagem ou vídeo.
//   bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx saida.mp4
//   bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx capa.png --capa
//   bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx pasta --em=0,1.5,3 [--largura=360]
import { mkdirSync, rmSync, writeFileSync, mkdtempSync } from 'node:fs'
import { spawn } from 'node:child_process'
import { cpus, tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const [entrada, saida, ...resto] = process.argv.slice(2)
const opt = Object.fromEntries(resto.map((a) => `${a.replace(/^--/, '')}=`.split('=')))
const aqui = import.meta.dir
const pacote = await Bun.build({
  entrypoints: [resolve(entrada)],
  target: 'bun',
  plugins: [
    {
      name: 'jsx-svg',
      setup(b) {
        b.onResolve({ filter: /^react\/jsx(-dev)?-runtime$/ }, () => ({ path: join(aqui, 'jsx.ts') }))
      },
    },
  ],
})
if (!pacote.success) throw new AggregateError(pacote.logs, 'não compilou')
const trab = mkdtempSync(join(tmpdir(), 'reel-'))
writeFileSync(join(trab, 'filme.mjs'), await pacote.outputs[0].text())
const { Quadro, Capa, FPS, DURACAO } = await import(join(trab, 'filme.mjs'))
const svg = (no: { s: string }) => no.s.replace('<svg', '<svg xmlns="http://www.w3.org/2000/svg"')
const roda = (args: string[]) =>
  new Promise<void>((ok, erro) => {
    const p = spawn('ffmpeg', ['-v', 'error', '-nostdin', '-y', ...args], {
      stdio: ['ignore', 'inherit', 'inherit'],
    })
    p.on('exit', (c) => (c ? erro(new Error(`ffmpeg saiu com ${c}`)) : ok()))
  })

try {
  if (opt.capa !== undefined) {
    writeFileSync(join(trab, 'capa.svg'), svg(Capa({})))
    await roda(['-i', join(trab, 'capa.svg'), '-frames:v', '1', saida])
  } else if (opt.em) {
    mkdirSync(saida, { recursive: true })
    const tempos = opt.em.split(',').map(Number)
    tempos.forEach((t, i) =>
      writeFileSync(join(trab, `q${String(i).padStart(5, '0')}.svg`), svg(Quadro({ t }))),
    )
    await roda([
      '-c:v',
      'librsvg',
      '-width',
      String(opt.largura ?? 1080),
      '-framerate',
      '30',
      '-i',
      join(trab, 'q%05d.svg'),
      '-start_number',
      '0',
      join(saida, '%03d.png'),
    ])
  } else {
    const total = Math.round(DURACAO * FPS)
    const partes = Math.min(Number(opt.partes ?? cpus().length), total)
    for (let f = 0; f < total; f++)
      writeFileSync(join(trab, `q${String(f).padStart(5, '0')}.svg`), svg(Quadro({ t: f / FPS })))
    const corte = (i: number) => Math.round((i * total) / partes)
    const arq = (i: number) => join(trab, `p${i}.mkv`)
    await Promise.all(
      Array.from({ length: partes }, (_, i) =>
        roda([
          '-threads',
          '1',
          '-c:v',
          'librsvg',
          '-width',
          String(opt.largura ?? 1080),
          '-framerate',
          String(FPS),
          '-start_number',
          String(corte(i)),
          '-i',
          join(trab, 'q%05d.svg'),
          '-frames:v',
          String(corte(i + 1) - corte(i)),
          '-c:v',
          'ffv1',
          '-pix_fmt',
          'bgr0',
          arq(i),
        ]),
      ),
    )
    writeFileSync(
      join(trab, 'lista.txt'),
      Array.from({ length: partes }, (_, i) => `file '${arq(i)}'`).join('\n'),
    )
    await roda([
      '-f',
      'concat',
      '-safe',
      '0',
      '-i',
      join(trab, 'lista.txt'),
      ...(opt.som
        ? ['-i', opt.som, '-af', 'loudnorm=I=-15:TP=-2:LRA=10,aresample=48000', '-c:a', 'aac', '-b:a', '256k']
        : []),
      '-vf',
      'scale=out_color_matrix=bt709:out_range=tv,format=yuv420p',
      '-c:v',
      'libx264',
      '-crf',
      String(opt.crf ?? 16),
      '-preset',
      String(opt.preset ?? 'medium'),
      '-colorspace',
      'bt709',
      '-color_primaries',
      'bt709',
      '-color_trc',
      'bt709',
      '-movflags',
      '+faststart',
      saida,
    ])
  }
} finally {
  rmSync(trab, { recursive: true, force: true })
}

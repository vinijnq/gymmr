# Gymmr · Treino e dieta no seu ritmo

[Capa](Capa-03.png) · [Texto para o Instagram](Legenda-03.txt) · [Títulos em SRT](Gymmr-03.srt)

O vídeo renderizado não fica no repositório. Para gerar o MP4 e o ZIP para postar, siga a [reprodução](#reprodução).

O Reel tem 30 segundos em 1080 × 1920 a 30 fps. O áudio é instrumental. Os títulos já aparecem no vídeo. O SRT é uma cópia para edição.

## Como o vídeo foi feito

A animação usa capturas do aplicativo Android com dados de demonstração. Os toques, as transições, a entrada das mensagens e os destaques são animações de apresentação feitas no Remotion. A conversa de 50 minutos, a estimativa da refeição e o relatório mensal vêm de exemplos diferentes do app.

- [Filme.tsx](Filme.tsx) registra o vídeo e a capa. Cada cena tem sua própria entrada na linha do tempo.
- [Palco.tsx](Palco.tsx) desenha a moldura do celular e usa o [cenário do Gymmr](../../../../server/web/landscape.ts) para animar o fundo, inclusive o atleta no encerramento.
- [Treino.tsx](Treino.tsx) apresenta o app, a escolha dos músculos, o supino e o treinador. [Resultado.tsx](Resultado.tsx) mostra o diário, a evolução de força e o compartilhamento.
- [preparar.py](preparar.py) reúne as telas e edita a [trilha original do Sound](pulso.wav) a 120 bpm. O último acorde entra com a marca aos 28 segundos.

### Enquadramento

A posição do celular é definida pelo centro do aparelho. Preserve pelo menos 200 px entre a base da moldura e a borda inferior do vídeo, inclusive nos quadros de transição. Para mostrar texto pequeno, use `Detail` em [Palco.tsx](Palco.tsx). Ele amplia um trecho da tela sem deslocar o celular.

## Reprodução

Execute em `media/instagram/reels`. Use Node.js, Bun para as dependências do site, Python com NumPy, SciPy e Pillow, Chromium, FFmpeg e o ambiente Android do projeto. Os arquivos temporários devem ficar fora do checkout.

```bash
npm ci
(cd ../../../server && bun install --frozen-lockfile)
export PROD=$(mktemp -d)
export REPDB=/caminho/externo/para/repdb
python ../../../server/art/animate.py "$REPDB" "$PROD/sprites" --only bench-press,db-bench-press
python capturar.py "$PROD"
python apresentacao/preparar.py "$PROD/screen"
npx remotion studio apresentacao/Filme.tsx --public-dir="$PROD/screen"
```

A captura é feita com o teste de tela do Android em uma cópia temporária do código. Para montar apenas a capa, basta instalar as dependências JavaScript e rodar `preparar.py` com o diretório de destino. Os arquivos da sessão são necessários para o vídeo completo.

### Exportar

Ajuste o caminho do Chromium para a sua máquina. Se o navegador do Remotion estiver instalado, pode omitir `--browser-executable`.

```bash
browser=/usr/bin/chromium
npx remotion render apresentacao/Filme.tsx GymmrApp "$PROD/raw.mp4" \
  --public-dir="$PROD/screen" --rspack --concurrency=2 --crf=15 \
  --jpeg-quality=97 --browser-executable="$browser" --muted
ffmpeg -v error -y -i "$PROD/screen/ritmo.wav" \
  -af 'loudnorm=I=-14:TP=-1.8:LRA=9,aresample=48000,atrim=end_sample=1440000' "$PROD/mix.wav"
ffmpeg -v error -y -i "$PROD/raw.mp4" -i "$PROD/mix.wav" \
  -map 0:v -map 1:a -c:v copy -c:a aac -b:a 256k -movflags +faststart -t 30 apresentacao/Gymmr-03.mp4
npx remotion still apresentacao/Filme.tsx CapaApp apresentacao/Capa-03.png \
  --public-dir="$PROD/screen" --rspack --browser-executable="$browser" --overwrite
cd apresentacao
python -m zipfile -c Gymmr-Reel-03.zip Gymmr-03.mp4 Capa-03.png Legenda-03.txt Gymmr-03.srt
```

**Exercise data by RepDB ([repdb.co](https://repdb.co))**. A animação do supino aparece dentro da interface do app. Os desenhos, as tiras e os quadros individuais da demonstração ficam fora do Git e do ZIP. Mantenha o crédito no texto da publicação. Veja a [nota de licença](../../../../licenses/REPDB.md) e confirme a cobertura de campanhas externas antes de publicar.

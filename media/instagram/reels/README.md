# O cara que mora no aparelho

Episódio 1 dos [Reels do gymmr](../ideias.md). O título de capa é “O dono do supino”. O vídeo dura 30 segundos em 1080 × 1920, 30 fps. As legendas ficam no próprio vídeo. O SRT é opcional.

O projeto usa Remotion, React, Lilita One e Mona Sans. O áudio em `public/som.mp3` já está mixado. As falas foram geradas com Fish Audio S3 Pro gratuito, nas duas vozes masculinas brasileiras de `server/src/voices.ts`. Trilha original gerada no Sound. Não é preciso usar uma chave para renderizar.

## Downloads

[Vídeo em MP4](Gymmr-01.mp4) · [Pacote em ZIP](Gymmr-Reel-01.zip) · [Capa](Capa-01.png) · [Texto do post](Legenda-01.txt) · [Legendas](episodio-01.srt)

No GitHub, abra o MP4 e use **Download raw file**. O ZIP reúne o vídeo, a capa, o texto do post, as legendas e as três ideias da série.

## Captura do aplicativo

**Exercise data by RepDB ([repdb.co](https://repdb.co))**. O MP4 mostra a animação dentro da tela do app. Os arquivos de origem do RepDB, as tiras de animação e as capturas individuais ficam fora do Git. Veja [as condições de uso](../../../licenses/REPDB.md). A versão gratuita prevê o uso dentro do app. Confirme o alcance da licença antes de publicar a demonstração em campanhas externas.

Use a mesma revisão do RepDB de `server/Dockerfile` em uma pasta externa. Para refazer a captura, use o ambiente Android do projeto, Java 21, Python com NumPy, SciPy e Pillow. Substitua os caminhos abaixo. O script usa o código Android de HEAD em uma pasta temporária, avança o relógio do exercício quadro a quadro e aciona o botão real. Não altera o app.

```bash
export PROD=/workspace/prod
export REPDB=/workspace/prod/repdb
mkdir -p "$PROD"
python ../../../server/art/animate.py "$REPDB" "$PROD/sprites" --only bench-press,db-bench-press
python capturar.py "$PROD"
```

## Renderização

Com as capturas já prontas, execute desta pasta. O diretório screen contém barra0.png a barra8.png, halter0.png a halter8.png e som.mp3. A capa só usa as ilustrações originais.

```bash
export PROD=/workspace/prod
npm ci
npm run render -- "$PROD/Gymmr-01.mp4" --public-dir="$PROD/screen" --browser-executable=/usr/bin/chromium
npm run capa -- "$PROD/Capa-01.png" --browser-executable=/usr/bin/chromium
```

Em outra máquina, ajuste o caminho do Chromium ou remova a opção para o Remotion baixar o navegador. Para editar na linha do tempo, use `npm run studio -- --public-dir="$PROD/screen"`. As cenas são independentes e os movimentos dos personagens são controlados pelo código em Art.tsx e Room.tsx.

## Áudio editável

A pasta `audio` inclui os cinco trechos de voz, a trilha original e o código dos efeitos sonoros. O script opcional `vozes.py` pede uma chave da OpenRouter no terminal para gerar novas tomadas em outra pasta, caso o modelo gratuito esteja disponível.

Para refazer a mixagem com os WAVs incluídos, use NumPy, SciPy e FFmpeg. Se já tiver gerado a pasta de capturas, atualize também o áudio de lá.

```bash
cd audio
python mix.py
ffmpeg -y -i mix.wav -af loudnorm=I=-15:TP=-1.6:LRA=8 -ar 48000 -c:a libmp3lame -b:a 256k ../public/som.mp3
cp ../public/som.mp3 "$PROD/screen/som.mp3"
```

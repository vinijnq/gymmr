# O cara que mora no aparelho

[Episódio 2 · O divórcio do parceiro de treino](divorcio/README.md)

Episódio 1 dos [Reels do gymmr](../ideias.md). O título de capa é “O dono do supino”. O vídeo dura 30 segundos em 1080 × 1920, 30 fps. As legendas ficam no próprio vídeo. O SRT é opcional.

O projeto usa Remotion, React, Lilita One e Mona Sans. O áudio em `public/som.mp3` já está mixado. A dublagem usa Inworld TTS-2 Realtime em português do Brasil, com Enzo como mascote e Leandro como dono do supino. O som ambiente de academia e o violão foram gerados no Sound. Não é preciso usar uma chave para renderizar.

## Downloads

[Vídeo em MP4](Gymmr-01.mp4) · [Ouvir a mixagem](public/som.mp3) · [Pacote em ZIP](Gymmr-Reel-01.zip) · [Capa](Capa-01.png) · [Texto do post](Legenda-01.txt) · [Legendas](episodio-01.srt)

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

Em outra máquina, ajuste o caminho do Chromium ou remova a opção para o Remotion baixar o navegador. Para editar na linha do tempo, use `npm run studio -- --public-dir="$PROD/screen"`. As cenas são independentes e os movimentos dos personagens são controlados por `Art.tsx` e `Room.tsx`. O cenário e as reações do mascote durante as estações ficam em `Janela.tsx` e `Espera.tsx`.

## Áudio editável

A pasta `audio` inclui oito falas, o ambiente da academia e o violão. O script opcional `python audio/vozes.py tomadas` usa NumPy, SciPy e `websockets>=14`. Ele pede uma chave da OpenRouter no terminal e grava novas tomadas em uma pasta separada. Usa o mesmo modelo gratuito do app, `inworld/inworld-tts-2-realtime:free`, e encerra em caso de erro. Não troca de provedor ou de voz.

A duração das tomadas varia. Nos arquivos incluídos, os silêncios foram ajustados para acompanhar os cortes sem acelerar a fala. Ao trocar uma gravação, confira as pausas, os tempos de entrada em `audio/mix.py`, os cortes em `Room.tsx` e as legendas em `index.tsx` e `episodio-01.srt` antes de renderizar novamente.

Para refazer a mixagem, use NumPy, SciPy e FFmpeg. O script gera `audio/mix.wav`, o MP3 de prévia e `bocas.json`. Este último arquivo controla a abertura da boca de cada personagem a 30 quadros por segundo. Se já tiver gerado as capturas, atualize o MP3 da pasta externa.

```bash
(cd audio && python mix.py)
cp public/som.mp3 "$PROD/screen/som.mp3"
```

Para reproduzir o MP4 de publicação com áudio direto do WAV, execute após a mixagem e a captura.

```bash
npm run render -- "$PROD/silent.mp4" --public-dir="$PROD/screen" --browser-executable=/usr/bin/chromium --muted
ffmpeg -y -i "$PROD/silent.mp4" -i audio/mix.wav -map 0:v -map 1:a -c:v copy \
  -af 'loudnorm=I=-15:TP=-2:LRA=9,aresample=48000,atrim=end_sample=1440000' \
  -c:a aac -b:a 256k -movflags +faststart -t 30 "$PROD/Gymmr-01.mp4"
```

# O Réveillon dos Marombas

**Reel 05 do Gymmr** · 37 segundos · 1080 × 1920 · 30 fps · português do Brasil

[**Baixar o vídeo em MP4**](Gymmr-05.mp4?raw=true) · [Capa](Capa-05.png) · [Texto do post](Legenda-05.txt) · [Legendas](Gymmr-05.srt) · [Ouvir o áudio](../public/virada.mp3)

Durante os três primeiros segundos, a tela já convida a compartilhar o vídeo com quem treina às 18h. A contagem continua em voz alta. No fim, o mascote pede pra mandar o vídeo pro amigo que está contando os dias pra fevereiro chegar.

O mascote abraça o Léo, chorando de alegria no meio de uma contagem regressiva. A festa é na noite de 31 de **janeiro**. Quando chega fevereiro, a academia esvazia e ele já se imagina treinando peito. Mas ainda tem alguém no banco.

## Onde editar

- [Filme.tsx](Filme.tsx) organiza os oito cortes, as legendas na tela e as composições `Virada` e `CapaVirada`. O SRT traz a transcrição e indicações visuais pra quem for editar ou adaptar o vídeo. As falas já aparecem na imagem.
- [Cenas.tsx](Cenas.tsx) controla a contagem, os movimentos de câmera, a virada do calendário, a corrida, a pausa antes do bordão e o pedido de compartilhamento.
- [Elenco.tsx](Elenco.tsx) anima o mascote, as fileiras de alunos e o abraço com o [Léo](../milagre/Dupla.tsx). O [dono do supino](../Art.tsx) volta com a pose do primeiro Reel. As bocas seguem a intensidade de cada fala em [bocas.json](bocas.json).
- [Palco.tsx](Palco.tsx) desenha a cidade, os fogos, a academia e os aparelhos em SVG. A corrida desloca as janelas, o chão e os aparelhos em velocidades diferentes.

## Exportação

Execute os comandos na pasta `media/instagram/reels`. O projeto já inclui a mixagem e os dados de sincronia. A exportação funciona sem chave de API. Os comandos abaixo usam o Chromium do sistema no Linux. Remova a opção `--browser-executable` para usar o navegador padrão do Remotion.

```bash
export OUT="$HOME/Gymmr/Reel-05"
mkdir -p "$OUT"
npm ci
npx remotion studio virada/Filme.tsx
```

Em outro terminal na mesma pasta, defina `OUT` como acima e exporte o vídeo e a capa.

```bash
npx remotion render virada/Filme.tsx Virada "$OUT/Gymmr-05.mp4" \
  --rspack --concurrency=2 --crf=16 --jpeg-quality=96 --browser-executable=/usr/bin/chromium
npx remotion still virada/Filme.tsx CapaVirada "$OUT/Capa-05.png" \
  --rspack --browser-executable=/usr/bin/chromium
```

## Como remontar o áudio

O Fish Audio S3 Pro gerou a dublagem via OpenRouter com o modelo `fish-audio/s3-pro:free`. As três vozes brasileiras vêm do [catálogo do Gymmr](../../../../server/src/voices.ts). A voz masculina interpreta o mascote. A voz mais grave faz o dono do supino. A terceira voz se junta às duas na contagem e na festa. O Sound gerou a trilha instrumental com metais e percussão de samba. O ambiente vem de [academia.wav](../audio/academia.wav).

Pra remixar, extraia o pacote separado `Audio-editavel-05.zip` em `$OUT`. Ele contém a trilha original `trilha.wav` e dez tomadas em `fish/`. O script requer FFmpeg, NumPy e SciPy. Ele atualiza `public/virada.mp3`, `virada/bocas.json` e cria `$OUT/som.wav`. A exportação final usou esse WAV para evitar uma segunda compressão do MP3.

```bash
python virada/mix.py "$OUT"
npx remotion render virada/Filme.tsx Virada "$OUT/silent.mp4" \
  --rspack --concurrency=2 --crf=16 --jpeg-quality=96 --muted --browser-executable=/usr/bin/chromium
ffmpeg -i "$OUT/silent.mp4" -i "$OUT/som.wav" -map 0:v -map 1:a -c:v copy \
  -af 'loudnorm=I=-15:TP=-2:LRA=9,aresample=48000,atrim=end_sample=1776000' \
  -c:a aac -b:a 256k -movflags +faststart -t 37 "$OUT/Gymmr-05.mp4"
```

Pra gravar uma fala alternativa, rode `python virada/vozes.py "$OUT/teste" peito`. O script pede a chave no terminal e preserva as tomadas existentes. Confira a duração antes de substituir uma tomada. Ao regravar a contagem, ajuste os cortes de cada número em [mix.py](mix.py).

O MP4 final está nesta pasta para download. Os ZIPs e as tomadas individuais ficam fora do Git.

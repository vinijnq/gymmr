# A traição do dia de perna

**Reel 04 do Gymmr** · 39 segundos · 1080 × 1920 · 30 fps · áudio em português do Brasil

[Vídeo](Gymmr-04.mp4) · [Pacote para publicar](Gymmr-Reel-04.zip) · [Capa](Capa-04.png) · [Texto do post](Legenda-04.txt) · [Legendas em SRT](Gymmr-04.srt) · [Mixagem](../public/milagre.mp3)

No GitHub, abra o MP4 ou o ZIP e selecione **Download raw file**. O ZIP contém o vídeo, a capa, o texto do post e o SRT. As falas já aparecem no próprio vídeo. Evite ativar uma segunda camada de legendas por cima delas.

## A história

O mascote jura que superou o fim da parceria com o Léo. O dono do supino avisa que é melhor pular o próximo story. O Léo, que sempre reclamava do joelho, está agachando com 100 kg ao lado de outro parceiro. Até o recorde foi parar no story do Gymmr.

O mascote pede pra voltar o vídeo. Ele quer saber se o novo parceiro aceita convênio. Afinal, em dois treinos, o cara curou um joelho que doía havia dois anos. Na imaginação do mascote, ele já tem consultório de ortopedia e uma placa de “Dr. Leg”. O mascote só quer se sentar um pouquinho, mas o dono do supino ainda tem “só mais duas”.

## Arte e som

- A capa diz “A traição do leg day”. As cenas de academia, o agachamento, a foto antiga do Léo e o novo parceiro são ilustrações animadas em SVG. O dono do supino, a luva com o celular e os tênis vêm do primeiro episódio.
- [Agachamento.tsx](Agachamento.tsx) calcula a posição dos tornozelos, joelhos, quadris e ombros do Léo a cada quadro. A câmera mostra a repetição em três quartos. Os pés ficam no chão e a barra segue uma linha vertical sobre o meio dos pés. O replay usa a mesma trajetória em sentido inverso até a posição mais baixa.
- A arte do segundo story em [recorde.png](../public/recorde.png) foi gerada no Android pelo `StoryPainter` do Gymmr com `Look.Number` e `Scene.Dusk`. O treino do Léo é fictício. Quatro séries de oito repetições com 100 kg somam 3.200 kg. O destaque rosa de recorde e a interface dos stories são parte da animação. Nenhum arquivo do RepDB é necessário.
- A dublagem usa o Inworld TTS-2 Realtime com Enzo no mascote e Leandro no dono do supino. O bordão e o ambiente de academia vêm de [duas.wav](../audio/duas.wav) e [academia.wav](../audio/academia.wav). A trilha original em [trama.wav](audio/trama.wav) foi gerada com o Sound.
- As cenas e a capa ficam em [Filme.tsx](Filme.tsx). As falas na tela ficam em [falas.json](falas.json). A mixagem gera [bocas.json](bocas.json) com o movimento de cada boca a 30 fps.

## Edição e exportação

Execute na pasta `media/instagram/reels`. A composição já inclui fontes e áudio de prévia. Não é preciso usar chave de API para editar ou exportar.

```bash
npm ci
npx remotion studio milagre/Filme.tsx
```

Para gerar o MP4 diretamente dos WAVs, instale FFmpeg e Python com NumPy e SciPy. Ajuste o caminho do Chromium se necessário. Os comandos abaixo salvam a exportação em uma pasta temporária.

```bash
OUT="$(mktemp -d)"
python milagre/mix.py
npx remotion still milagre/Filme.tsx CapaMilagre "$OUT/Capa-04.png" \
  --rspack --browser-executable=/usr/bin/chromium
npx remotion render milagre/Filme.tsx Milagre "$OUT/silent.mp4" \
  --rspack --concurrency=2 --crf=16 --jpeg-quality=96 \
  --browser-executable=/usr/bin/chromium --muted
ffmpeg -i "$OUT/silent.mp4" -i milagre/audio/mix.wav \
  -map 0:v -map 1:a -c:v copy \
  -af 'loudnorm=I=-15:TP=-2:LRA=10,aresample=48000,atrim=end_sample=1872000' \
  -c:a aac -b:a 256k -movflags +faststart -t 39 "$OUT/Gymmr-04.mp4"
printf '%s\n' "$OUT"
```

Para gravar outras tomadas, instale também `websockets>=14` e execute `python milagre/vozes.py tomadas` com um diretório novo. O gerador pede uma chave da OpenRouter no terminal. Ao trocar uma fala, revise sua duração, ajuste os tempos em `mix.py`, `falas.json` e `Gymmr-04.srt`, e gere outra mixagem antes de exportar.

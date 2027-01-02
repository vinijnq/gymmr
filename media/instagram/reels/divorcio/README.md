# O divórcio do parceiro de treino

Episódio 2 dos Reels do Gymmr. Léo conheceu outra pessoa que treina no horário dele. Depois de dois anos de parceria, o que vai ser do pote de pré-treino?

[Capa](Capa-02.png) · [Texto do post](Legenda-02.txt) · [Legendas](Gymmr-02.srt) · [Áudio](../public/divorcio.mp3)

O vídeo renderizado não fica no repositório. Para gerar o MP4 e o pacote para postar, siga [como renderizar](#como-renderizar).

O vídeo tem 30 segundos, 1080 × 1920, 30 fps e legendas incorporadas. O SRT no pacote serve para edição. Sobrepor o SRT ao vídeo duplicaria as legendas.

## Edição

- [Filme.tsx](Filme.tsx) organiza as cenas, as legendas na tela e a composição da capa.
- [Cenas.tsx](Cenas.tsx) controla as mensagens de voz, a câmera, a tela dividida e a ida à academia.
- [Atores.tsx](Atores.tsx) anima o mascote e o Léo. [Noite.tsx](Noite.tsx) desenha o apartamento, a chuva e o nascer do sol. [Memoria.tsx](Memoria.tsx) anima as fotos da dupla.
- [audio](audio) guarda as 12 falas em português brasileiro, a música original e o ambiente de chuva. O Inworld TTS-2 Realtime deu voz ao mascote com Enzo e ao Léo com Leandro. A música e a chuva foram geradas no Sound.
- [mix.py](mix.py) posiciona as falas, simula o som do celular nas três primeiras mensagens do Léo e abaixa a música até o silêncio na hora da negociação. Gera a mixagem WAV, o MP3 para o Studio e os movimentos de boca em [bocas.json](bocas.json).

O projeto inclui os áudios prontos. Não requer chave de API, capturas do aplicativo ou arquivos do RepDB. Para trocar uma fala, use WAV mono PCM de 16 bits a 48 kHz no mesmo intervalo. Se a duração mudar, revise também os tempos em `mix.py`, `Filme.tsx` e no SRT.

## Como renderizar

Execute a partir de `media/instagram/reels`, com Node.js, Python, NumPy, SciPy, FFmpeg e Chromium. Ajuste o caminho do Chromium se necessário.

```bash
npm ci
python divorcio/mix.py
npx remotion studio divorcio/Filme.tsx
```

Para a exportação final, combine a imagem com o WAV para evitar uma segunda compressão do MP3 do Studio.

```bash
browser=/usr/bin/chromium
out=divorcio
tmp=$(mktemp -d)
npx remotion render "$out/Filme.tsx" Divorcio "$tmp/silent.mp4" \
  --rspack --concurrency=2 --crf=16 --jpeg-quality=95 --browser-executable="$browser" --muted
ffmpeg -v error -y -i "$tmp/silent.mp4" -i "$out/audio/mix.wav" \
  -map 0:v -map 1:a -c:v copy \
  -af 'loudnorm=I=-15:TP=-2:LRA=9,aresample=48000,atrim=end_sample=1440000' \
  -c:a aac -b:a 256k -movflags +faststart -t 30 "$out/Gymmr-02.mp4"
npx remotion still "$out/Filme.tsx" CapaDivorcio "$out/Capa-02.png" \
  --rspack --browser-executable="$browser" --overwrite
cd "$out"
python -m zipfile -c Gymmr-Reel-02.zip Gymmr-02.mp4 Capa-02.png Legenda-02.txt Gymmr-02.srt
```

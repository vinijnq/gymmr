# O Renan novo

**Reel 05 do Gymmr** · 1080 × 1920 · 30 fps · humor de ano novo

[Capa](Capa-05.png) · [Texto do post](Legenda-05.txt) · [Mixagem](../public/renan.mp3)

O Renan chuta a porta da academia no dia 1º e avisa que o Renan antigo morreu. O mascote tira o chapéu. No dia 2 é descanso ativo, no dia 3 caiu uma gota, no dia 4 ele promete voltar segunda, e já é segunda. Em fevereiro o mascote encontra ele na padaria. “O novo morreu. Esse aqui é o antigo.”

A piada é com a promessa gigante, nunca com quem tá começando.

## A voz dita o filme

[roteiro.json](roteiro.json) tem os passos na ordem: falas, pausas e cenas. Cada passo começa quando o anterior acaba. Quando uma fala é gravada, a duração dela vai pra `audio/gravado.json` e troca a estimativa. Cena, gesto, boca, legenda, trilha e efeitos usam o nome do passo, então tudo anda junto. Nenhuma cena usa segundo solto.

Enquanto `audio/gravado.json` estiver vazio, o vídeo é um rascunho com tempos estimados e sem voz.

```bash
export OPENROUTER_API_KEY=...           # só no ambiente
python renan/audio/dublar.py            # grava o que falta, com o modelo e as vozes de roteiro.json
python renan/audio/dublar.py morreu     # grava outra tomada de uma fala
python renan/audio/dublar.py --medir    # só mede os WAVs mono de 48 kHz postos em audio/vozes
```

O modelo é `fish-audio/s3-pro:free`, o mesmo do app. O mascote e o dono do supino usam vozes brasileiras de `server/src/voices.ts`. A do Renan ainda precisa ser escolhida em `roteiro.json`.

## Chamadas dentro do vídeo

- **Gancho:** “Todo mundo tem um Renan” já está no primeiro quadro.
- **Comentário:** no bolão, o dono do supino aposta 7 dias e o mascote aposta 1. O balão pede o palpite de quem assiste. Em fevereiro, quem apostou 1 dia descobre que acertou.
- **Retenção:** o placar conta os dias, e o número de treinos nunca sai de 1.
- **Envio:** “Manda pro teu Renan antes de segunda”.

As datas são de verdade. Em 2027, 4 de janeiro e 1º de fevereiro caem numa segunda. O aviso “Hora do treino” copia o que o app manda.

## Arquivos

- [Quadro.tsx](Quadro.tsx) monta o filme, as legendas, o placar e a capa. [Cenas.tsx](Cenas.tsx) tem as nove cenas.
- [Renan.tsx](Renan.tsx) e [Mascote.tsx](Mascote.tsx) são os atores, com cara, mãos e roupa por parâmetro. Servem pros próximos episódios.
- [Lugares.tsx](Lugares.tsx) e [Coisas.tsx](Coisas.tsx) são cenários e objetos.
- [audio/gerar.py](audio/gerar.py) cria os efeitos e as notas com o [earshot](https://github.com/Leonxlnx/earshot). [audio/mix.py](audio/mix.py) toca a trilha, feita em código, e mistura tudo.

## Edição e exportação

Na pasta `media/instagram/reels`, com Python, NumPy, SciPy e FFmpeg com librsvg:

```bash
pip install "earshot @ git+https://github.com/Leonxlnx/earshot@613c86743cc912c1dbbbf7a8c54ac472184b5b05"
python renan/audio/gerar.py             # uma vez
python renan/audio/mix.py
bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx saida.mp4 --som=renan/audio/mix.wav
bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx capa.png --capa
bun --no-install sem-navegador/quadros.ts renan/Quadro.tsx pasta --em=0,1.5,3    # quadros soltos
```

Esse caminho não abre navegador. As fontes Lilita One e Mona Sans precisam estar instaladas no sistema. No Remotion, `npx remotion studio renan/Filme.tsx` mostra o mesmo filme.

O vídeo renderizado não fica no repositório.

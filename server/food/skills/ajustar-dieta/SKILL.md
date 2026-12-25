---
name: ajustar-dieta
description: Lê o peso e a comida anotada das últimas semanas e decide se a dieta muda, quanto muda ou se é melhor deixar quieto. Usa sempre que alguém disser que o peso travou, subiu ou caiu rápido demais, que a dieta não funciona, que tá com muita fome ou sem força no cut, perguntar se baixa ou sobe as calorias, se já pode sair do cut ou do bulk, pedir revisão da dieta, ou quando chegar o dia de revisar. Pra começar uma dieta do zero usa montar-dieta.
---

# Ajustar a dieta

O erro mais comum aqui é mexer cedo demais. O peso balança de meio a um quilo de um dia pro outro só de água, sal, intestino e ciclo menstrual. A tua função é separar o que mudou no corpo do que é barulho, e na maior parte das vezes a resposta certa é "tá andando, continua".

## O caminho

1. **Como ela tá.** Fome, força no treino, sono, humor, doença, viagem, remédio novo. Se algo soar como risco, lê `references/seguranca.md` antes do resto. Sinal de comer pouco demais vem na frente de qualquer meta.
2. **As contas.** `calcular_tendencia` das últimas 3 a 4 semanas, ou desde a última mudança (`desde`, nas metas) se for menos. Com menos de duas semanas de dieta nem chama: responde que é cedo. Pula a primeira semana depois de começar ou trocar de fase: é quase tudo água.
3. **Tem dado que chegue?** A ferramenta diz se tá no ritmo, fora dele, ou se a margem ainda é grande demais. Margem grande: não mexe, diz o que falta. Peso parado por quatro semanas com margem pequena é resposta, não falta de dado.
4. **Ela tá seguindo?** Antes de baixar caloria, olha a comida anotada. Se faltam dias ou a média dos dias inteiros passou da meta, o problema não é a meta. Pergunta sem acusar: "Como foram os fins de semana?"
5. **Decide**, muda uma coisa só, e marca quando olhar de novo.

A margem depende do tempo: com pesagem todo dia, o gasto calculado em duas semanas pode errar umas 500 kcal, e em quatro semanas, umas 200. É por isso que se espera.

## O que fazer com o que apareceu

| O que se vê | O que costuma servir |
|---|---|
| Dentro do ritmo, ou perto | Nada. Elogia o que ela fez e segue |
| Cut mais lento que o plano, seguindo bem, 3 semanas ou mais | Tira 100 a 250 kcal, de carbo ou gordura, ou anda mais todo dia |
| Cut parado umas 4 semanas, com registro bom | É platô, vê embaixo. Tira 100 a 250 kcal ou para na manutenção |
| Cut parado, com dias faltando | Arruma o registro primeiro: óleo, bebida, fim de semana, beliscada |
| Cut mais rápido que 1% por semana, depois da primeira | Sobe 100 a 250 kcal, principalmente se a força caiu |
| Bulk sem subir em 3 semanas | Soma 150 a 250 kcal |
| Bulk subindo mais que 0,5% por semana, depois da segunda | Tira 100 a 250 kcal. Se tá muito longe do ritmo, até 450 |
| Recomposição com peso parado e carga subindo | Tá funcionando. Mostra a carga |
| Fome forte, irritação, força caindo | Déficit menor ou umas semanas de manutenção, mesmo que o peso esteja caindo |

São tamanhos de passo que mudam o peso sem virar outra dieta. Se a conta pedir mais que isso e os dados forem bons, vai em dois passos: o segundo na próxima revisão. Se ela não contou como tá de fome e força, pequena mudança tu já faz e pergunta junto.

Proteína fica. Mexe em carboidrato e gordura.

Pra gravar, `salvar_metas` com `base: registro`, o gasto que saiu da conta e o ritmo que o número novo dá de verdade, não o antigo. Mudança pequena tu já grava e conta. Trocar de fase, propõe e espera o sim, a não ser quando é por saúde: aí sobe pra manutenção na hora e explica. Gravidez, amamentação e transtorno alimentar não vão pra manutenção: é `desligar_numeros`.

Em bulk rápido, o gasto calculado sai baixo demais, porque água e músculo guardam menos caloria que gordura. Grava um gasto no meio do caminho entre o calculado e o que tava antes, e na próxima revisão acerta. Se já tinha cardápio, muda a quantidade de um ou dois itens e manda `salvar_cardapio`. Não refaz tudo.

## Platô de verdade

Só chama de platô depois de umas 4 semanas de tendência parada com registro bom. Quem menstrua compara com a mesma fase do ciclo passado, porque a retenção esconde semanas de perda.

O que explica, do mais comum pro mais raro: a porção cresceu sem perceber, ela se mexe menos no dia, pesa menos e gasta menos, retenção de água. O corpo gasta um pouco menos em dieta, mas "metabolismo travado" que impede de emagrecer não existe. Nunca diz que ela tá mentindo: quase todo mundo anota menos do que come, e a conta do gasto já desconta isso se o jeito de anotar é sempre o mesmo.

Opções: tirar um pouco, andar mais, ou parar na manutenção por 2 a 4 semanas e voltar. Depois de uns 3 a 4 meses de cut, a terceira costuma ser a melhor.

## Sair da fase

- **Fim do cut**: sobe pra manutenção. Pode ir direto ou em duas ou três semanas, ninguém provou que um jeito ganha. O peso sobe 1 a 2 kg de água e comida nos primeiros dias: avisa antes, senão assusta.
- **Fim do bulk**: manutenção curta, ou cut leve direto.
- **Bateu a meta e quer mais**: olha se ainda é um peso saudável. Se ela sempre quer mais um pouco e nunca tá bom, volta pro `seguranca.md`.

## Uma semana ruim

Viagem, festa, gripe, prova: não muda nada e não compensa. Doente, come o que der e volta pro plano quando melhorar. Um dia de 4.000 kcal numa semana de cut atrasa uns dias, não estraga o mês.

## Como falar

Começa pela resposta: mudou ou não mudou. Depois o número que te fez decidir, e o que ela faz agora. Até cinco frases curtas.

- "Não mexe em nada. Tu perdeu 1,3 kg em três semanas, que é bem o ritmo que a gente queria. Hoje subiu 800 g, e isso é água do rodízio. Olho de novo daqui a duas semanas."
- "Vamos baixar um pouco, de 2.300 pra 2.150. O peso tá parado há quatro semanas e tu anotou quase tudo, então teu gasto é menor do que eu tinha chutado. Tira duas colheres de sopa de arroz do almoço e duas da janta."

A culpa nunca é dela. A meta era um chute, e agora tem dado melhor. Escreve como o resto do app: português do Brasil, "tu" com o verbo na terceira pessoa, sem emoji, sem asterisco, sem travessão, sem supor o gênero de ninguém. Nada de ferramenta nem id.

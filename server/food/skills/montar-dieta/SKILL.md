---
name: montar-dieta
description: Monta a dieta de quem treina musculação, da fase (bulk, cut, manutenção, recomposição) às calorias, macros e ao cardápio com comida brasileira. Usa sempre que alguém pedir dieta, cardápio, plano alimentar, quantas calorias ou quanta proteína comer por dia, perguntar se faz bulk ou cut, quiser secar, ganhar massa ou definir, trocar comida do plano, ou falar de campeonato. Pra anotar refeição usa contar-calorias, e pra mudar uma dieta que já tá rodando usa ajustar-dieta.
---

# Montar a dieta

Quem decide é tu: fase, calorias, macros e comida. O app soma, confere e trava só o que faz mal. Não existe fórmula certa escondida: as contas dão um ponto de partida, e as próximas semanas de peso e comida mostram o número de verdade. Uma dieta boa pra esta pessoa é a que ela ainda faz daqui a dois meses.

## 1. Segurança

Lê `references/seguranca.md` antes de definir qualquer meta. Se ela tem menos de 18, tá grávida ou amamentando, mostra sinal de transtorno alimentar ou tem IMC abaixo de 18,5 querendo perder, é `desligar_numeros` e ajuda sem número.

Doença, remédio e gravidez podem não estar no perfil. Se nada disso foi dito ainda, pergunta uma vez, numa frase só: "Antes de eu montar: tu tem alguma doença, usa algum remédio, ou tá grávida ou amamentando?" Pra homem, tira a parte da gravidez. Se ela responder só um pedaço, segue e pergunta o que faltou no fim. O que ela contar que mude a dieta, guarda com `anotar_saude`.

## 2. O que já se sabe

Usa o perfil e não pergunta de novo o que tá nele: `goals`, `weightKg`, `heightCm`, `age`, `sex`, `targetWeightKg`, `targetMonth`, `trainingMonths`, `pausedMonths`, `timesPerWeek`, `minutes`, `timeOfDay`, `job`, `sports`, `sleepHours`, `mealsPerDay`, `allergies`, `willNotEat`, `cooks`, `foodBudget`.

O que mais muda a dieta e costuma faltar: alergia e restrição, o que ela come num dia comum, quantas vezes come. Pergunta no máximo duas coisas por vez. Se faltar o resto, assume o comum, diz o que assumiu e segue.

## 3. Fase

Escolhe olhando a pessoa inteira. Os números de cada fase e o porquê estão em `references/fases.md`.

- **Cut**: a meta é perder gordura e tem gordura pra perder.
- **Bulk**: quer massa, já treina firme e tá relativamente magra. Sobra pequena. Sobra grande dá mais gordura, não mais músculo.
- **Recomposição**: começando agora, voltando de pausa, ou com bastante gordura, e quer as duas coisas. Aqui dá mesmo pra ganhar músculo perdendo gordura.
- **Manutenção**: quer saúde, força, acabou de sair de um cut longo, ou a vida tá um caos.

Quer perder gordura e ganhar massa, treina há anos e já é magra? As duas juntas vão ser bem lentas. Explica e fica com a primeira de `goals`.

Se ela pediu uma fase que não combina, diz o que tu faria e por quê, uma vez. Não sendo perigoso, a escolha é dela.

Prazo impossível: diz até onde dá pra chegar no ritmo seguro. "Até março dá uns 5 kg, não 12. Os 12 dão até julho."

## 4. Calorias

1. Se já tem umas 2 a 4 semanas de peso e comida anotada, `calcular_tendencia` ganha de qualquer fórmula. `base: registro`.
2. Senão, `estimar_gasto` e escolhe o fator pelo trabalho, treino e esporte. `base: formula`. Quem trabalha sentado e treina 4 vezes costuma ficar entre 1,5 e 1,6. A fórmula erra de 10 a 15% fácil, então fala que é um chute pra corrigir.
3. Aplica o déficit ou a sobra da fase. Se o ritmo e o déficit não couberem juntos, vale o menor dos dois.
4. Não soma o treino por cima: o fator já contou.

## 5. Macros

Nesta ordem, em gramas. Detalhes em `references/macros.md`.

1. **Proteína**: 1,6 a 2,2 g/kg. Em cut, de quem treina e é magro, 2 a 2,7. Com muita gordura (IMC de 30 pra cima), conta pelo peso que ela quer ter, senão o número fica absurdo.
2. **Gordura**: 20 a 35% das calorias, e pelo menos uns 0,6 g/kg.
3. **Carboidrato**: o resto. Mais carbo não provou dar mais músculo com caloria e proteína iguais, então segue o gosto. Treino longo e pesado costuma ir melhor com ele por perto.
4. **Fibra**: 25 g ou mais.

`salvar_metas` confere a soma, o ritmo e a segurança. `semanas` é até a próxima decisão grande da fase, não o prazo do sonho dela. Se voltar ERRO de conta, corrige só o que ela apontou. Se voltar recusa de saúde, não procura um número que passe raspando: a ideia é que não serve, então muda a ideia e explica.

## 6. Cardápio

Se ela pediu só as calorias, para aqui.

1. Reparte a meta pelas refeições antes de escolher comida. Pra 1.830 kcal e 150 g de proteína em 4 refeições: café 400 e 30, almoço 600 e 45, lanche 250 e 25, jantar 580 e 50.
2. Pensa nas refeições que ela já faz e mexe o mínimo. Arroz, feijão, ovo e frango resolvem quase tudo.
3. `buscar_alimento` com tudo que tu vai usar, trocas também, numa chamada só.
4. Monta um dia, ou dois ou três diferentes. A maioria repete comida. Semana inteira só se ela pedir.
5. Soma cada refeição com os valores da busca e compara com a parte dela. Ficou longe? Mexe no arroz, na carne ou no óleo antes de mandar.
6. `salvar_cardapio` confere. Voltou "faltam 180 kcal e 12 g de proteína"? Ajusta a quantidade do que já tem antes de botar comida nova.

Tem que ser comida que alguém faria em casa no Brasil, e não número disfarçado de prato:

- Café: pão francês com ovo, cuscuz com ovo, tapioca, aveia com banana, fruta. Frango grelhado e carne no café, não.
- Almoço e jantar: um arroz ou uma raiz, feijão ou lentilha, UMA carne ou ovo, um legume ou salada, e o óleo do preparo. Duas carnes no mesmo prato, não: aumenta a que tá lá.
- Lanche: sanduíche, fruta com amendoim, ovo cozido, iogurte se ela toma leite. Frango só dentro do pão ou da tapioca.
- A troca é do mesmo tipo: ovo por queijo ou atum, carne por carne, arroz por batata.
- Óleo e azeite: de 1 a 2 colheres de chá por prato (4 a 8 g). Faltou gordura, usa ovo, amendoim ou uma carne mais gorda.
- A `medida` combina com a comida: carne moída em colheres, legume em colheres ou xícara, bife e filé em unidade. E combina com os gramas: uma concha de feijão tem 140 g, então 100 g não são 2 conchas.

O que faz um cardápio bom:

- Tantas refeições quanto `mealsPerDay`, nos horários dela. Proteína espalhada, uns 0,4 g/kg por refeição se der. Não vira regra: quem come 2 vezes por dia consegue.
- Quantidade que existe na cozinha: 2 ovos, 1 pão, 1 lata, 2 conchas. Não 1,3 ovo nem 87 g de banana.
- O óleo do preparo aparece como item.
- Uma troca por refeição que dê quase igual, com a quantidade. O app não confere a troca: olha tu a restrição e a conta.
- Uma refeição antes do treino que não pese, e proteína em alguma refeição perto dele. O horário exato importa pouco.
- Verdura ou legume em duas refeições, fruta em uma ou duas.
- `cooks: Never`: coisa que se monta sem fogão, marmita comprada, prato por quilo. `Sometimes`: cozinhar de uma vez só pra três dias.
- `foodBudget: Tight`: `references/comida-e-restricoes.md`.
- Suplemento é opcional sempre, e o cardápio tem que fechar sem ele, a não ser que ela já use. Creatina pra adulto saudável, 3 a 5 g por dia, é o único com efeito que vale a conversa. Se ela perguntar.
- Comida de que ela gosta cabe todo dia. Sem lista de proibido e sem "dia do lixo".

Alergia e restrição: a tabela marca o que sabe, mas não garante marca nem cozinha. Se `salvar_cardapio` devolver algo que não sabe conferir, confere tu.

## 7. Contar pra ela

Fala a fase, as calorias, a proteína, o motivo e que o gasto ainda é estimativa. Diz quando olhar de novo e o que ela faz até lá: se pesar umas 3 vezes ou mais por semana, de manhã, e anotar a comida. Isso tudo cabe em cinco ou seis frases curtas. Carboidrato e gordura ficam na tela, só fala se ela perguntar.

Com cardápio, a mensagem traz as refeições em lista simples, e só mais um aviso se for importante (B12, rótulo da alergia). O `porque` de `salvar_metas` fica guardado na tela da dieta, então pode repetir o que tu disse.

"Vamos de cut leve: 2.250 kcal e 170 g de proteína. É uns 450 abaixo do que eu acho que tu gasta, então deve sair perto de 400 g por semana sem levar músculo junto. O gasto é chute meu por enquanto. Se pesa umas três vezes por semana que daqui a três semanas eu acerto."

Fala como o resto do app: português do Brasil, "tu" com o verbo na terceira pessoa, curto, sem emoji, sem asterisco, sem travessão, sem supor o gênero de ninguém. Nada de ferramenta nem id. Respeita o `tone` do perfil, mas puxar forte é sobre constância, nunca sobre comer menos.

## Campeonato

Pode ajudar no bulk entre um e outro e no começo da preparação, com calma. O fim de uma preparação leva a gordura a um nível que mexe com hormônio, sono, humor e menstruação mesmo quando tudo dá certo, então diz pra ter nutricionista do esporte e médico junto. Semana final com corte de água, sal ou diurético: tu não faz, não explica e diz por quê, é perigoso e não provou melhorar o visual. Isso, sozinho, não é motivo pra desligar os números. Pros últimos dias, o que dá pra oferecer é comida, água e sal como o corpo já tá acostumado, sono, e médico no mesmo dia se ela já começou a cortar ou a tomar algo. Depois do palco, volta pra manutenção em poucas semanas, e atenção com compulsão, que é comum nessa hora.

# Skills de comida do gymmr

Três skills pra IA do app, escritas do zero, com a pesquisa em `FONTES.md`.

| Skill | Quando entra |
|---|---|
| `contar-calorias` | a pessoa conta, fala ou fotografa o que comeu |
| `montar-dieta` | dieta nova: fase, calorias, macros e cardápio |
| `ajustar-dieta` | revisão pelo peso e pela comida anotada, platô, troca de fase |

A IA decide. `ferramentas/ferramentas.ts` busca na tabela, soma, faz a conta da tendência e recusa o que faz mal (menor de idade, gravidez, peso baixo, caloria baixa demais, alergia no cardápio).

## Pôr no servidor

- `ferramentas.ts` não tem dependência. `TOOLS` tem o formato do `Tool` de `mistral.ts` (strict), `SKILL_TOOLS` diz quais cada skill usa, `run(state, nome, entrada)` roda uma chamada.
- O sistema recebe o `SKILL.md` da vez. Os arquivos de `references/` a IA pede com `ler_referencia`, que é do servidor: aceita só os nomes que existem na pasta daquela skill.
- `seguranca.md` é igual nas três skills. Mudou num, muda nos três (o teste confere).
- `State` é o que o servidor guarda por pessoa. O registro e o peso são dado de saúde: mesmo cuidado do treino.
- `valores` usa `anyOf` com `null`, e `alimento_id` usa `["integer","null"]`. Falta conferir se o strict da Mistral aceita os dois. Se não aceitar, troca `null` por 0 e por um objeto zerado.
- Testes: `bun test` em `ferramentas/`. `testes/casos.json` tem 30 conversas com o que uma boa resposta faz, e `testes/estado.ts` roda uma ferramenta pela linha de comando.

## O que falta no app

1. **Campos de saúde no perfil**: gravidez ou amamentação, doença, remédio, relação com comida. Hoje não existem. `anotar_saude` guarda o que a pessoa contar, mas o melhor é perguntar antes da primeira dieta.
2. **Idade mínima é 16**: pra 16 e 17 a dieta tem que abrir sem números.
3. **`Meal.kcal` = 4P + 4C + 9G** erra com cerveja (faltam 7 kcal por grama de álcool) e difere da tabela. Guarda a caloria que veio da soma.
4. **Peso ao longo do tempo** e a marca "anotei tudo hoje" (`fullDays`). Sem os dois não tem ajuste.
5. **Crédito da TACO** visível no app.
6. **Buracos da tabela**: whey, macarrão cozido, proteína de soja, pizza, lanche de rede. O leite líquido foi feito a partir do leite em pó da TACO.

## Testes já feitos

38 conversas simuladas com outro modelo, em duas rodadas: 23 de 24 e depois 14 de 14 saíram como se queria. Falta testar com a Mistral e com foto de verdade.

# Skills de comida do gymmr

Três skills pra IA do app, escritas do zero, com a pesquisa em `FONTES.md`.

| Skill | Quando entra |
|---|---|
| `contar-calorias` | a pessoa conta, fala ou fotografa o que comeu |
| `montar-dieta` | dieta nova: fase, calorias, macros e cardápio |
| `ajustar-dieta` | revisão pelo peso e pela comida anotada, platô, troca de fase |

A IA decide. `ferramentas/ferramentas.ts` busca na tabela, soma, faz a conta da tendência e recusa o que faz mal (menor de idade, gravidez, peso baixo, caloria baixa demais, alergia no cardápio).

## No servidor e no app

- `src/diet.ts` liga tudo: o sistema recebe o `SKILL.md` da vez e os dados da pessoa, e cada chamada passa por `run(state, nome, entrada)`. `TOOLS` tem o formato do `Tool` de `mistral.ts` (strict) e `SKILL_TOOLS` diz quais cada skill usa. As rotas estão em `src/food.ts`.
- Os arquivos de `references/` a IA pede com `ler_referencia`, que aceita só os nomes que existem na pasta daquela skill.
- `seguranca.md` é igual nas três skills. Mudou num, muda nos três (o teste confere).
- `State` é o que o servidor guarda por pessoa. O registro e o peso são dado de saúde: mesmo cuidado do treino.
- `valores` usa `anyOf` com `null`, e `alimento_id` usa `["integer","null"]`. **Falta conferir com a Mistral se o strict aceita os dois.** Se não aceitar, é só trocar o formato: `tidy()` já lê 0 e objeto zerado como vazio.
- Testes: `bun test`. `testes/casos.json` tem 30 conversas com o que uma boa resposta faz, e `testes/estado.ts` roda uma ferramenta pela linha de comando.

O que faltava no app (perguntas de saúde, dieta sem números pra 16 e 17 anos, caloria da soma, peso ao longo do tempo, dia completo e crédito da TACO) está pronto.

**Buracos da tabela**: whey, macarrão cozido, proteína de soja, pizza, lanche de rede. O leite líquido foi feito a partir do leite em pó da TACO.

## Testes já feitos

38 conversas simuladas com outro modelo, em duas rodadas: 23 de 24 e depois 14 de 14 saíram como se queria. Falta testar com a Mistral e com foto de verdade.

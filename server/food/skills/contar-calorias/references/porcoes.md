# Porções e contas de cozinha

Lê quando a pessoa falar em concha, colher, prato, unidade, ou misturar cru e pronto.

## Medidas do IBGE

Lidas na tabela de medidas referidas da POF 2008-2009. Comida pronta, medida cheia.

| Comida | Medida | Gramas |
|---|---|---|
| Arroz | colher de sopa | 25 |
| Arroz | colher de servir | 45 |
| Arroz | escumadeira média | 85 |
| Arroz | concha média | 100 |
| Arroz | prato fundo cheio | 200 |
| Feijão com caldo | concha média | 140 |
| Feijão | colher de sopa | 17 |
| Feijão | colher de servir | 35 |
| Batata inglesa cozida | unidade média | 140 |
| Batata inglesa cozida | colher de servir | 60 |
| Batata frita | colher de servir | 50 |
| Batata frita | porção de palito | 110 |
| Angu | concha média | 150 |

As outras medidas vêm junto com o alimento em `buscar_alimento`, marcadas como "aproximadas". São valores nossos, de referência, que ainda não vieram de fonte publicada. Usa, com `certeza: medida`, e troca pelo peso que a pessoa der.

Concha, colher e prato de cada casa são diferentes. Quando ela pesar uma vez a concha dela, usa o número dela dali pra frente.

## Cru pra pronto

Tirado da própria TACO, comparando a mesma comida crua e pronta. Multiplica o peso cru pra achar o pronto.

| Comida | Vezes |
|---|---|
| Arroz branco ou integral | 2,8 |
| Feijão | 4,2 |
| Lentilha | 3,7 |
| Peito de frango cozido ou grelhado | 0,7 |
| Patinho grelhado | 0,6 |
| Carne moída cozida | 0,7 |
| Contrafilé grelhado | 0,7 a 0,8 |
| Batata inglesa cozida | 1 (quase não muda) |

O feijão varia muito com o caldo. Macarrão cozido não tem na TACO: ele pega água e fica com mais ou menos o dobro ou um pouco mais do peso seco, então o seguro é pedir o peso seco. São 371 kcal por 100 g secos.

Se ela só sabe o peso cru, usa o alimento cru com o peso cru. Não precisa converter.

## Pratos comuns, pra ter noção

- PF com arroz, feijão, bife, fritas e salada: quase sempre de 800 a 1.200 kcal.
- Prato de casa com arroz, feijão, carne e salada: de 500 a 800.
- Pão francês com manteiga: uns 185.
- Fatia grande de pizza: de 250 a 400.

São estimativas nossas, pra desconfiar de um total estranho. Não pra anotar no lugar da conta.

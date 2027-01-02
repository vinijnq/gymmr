# openrouter-mcp

Um servidor MCP que deixa o Claude chamar qualquer modelo do OpenRouter sem ver a chave. Fica em
`https://fish.vendua.com.br/mcp` (muda em `PUBLIC_URL`) e não depende do resto do gymmr.

Toda chamada vira uma tarefa: `criar_tarefas` e `gerar_fala` devolvem os ids na hora, e `ver_tarefas` traz o
resultado quando o modelo responder. As tarefas ficam em disco, então um redeploy não perde nada.

| Ferramenta | O que faz |
| --- | --- |
| `buscar_modelos`, `ver_modelo` | A lista do OpenRouter, com o que cada um faz e quanto custa |
| `criar_tarefas` | Chama modelos de texto, visão, fala, transcrição, imagem, vídeo, áudio, embeddings, rerank e decisão |
| `ver_tarefas`, `cancelar_tarefas` | Resultado, custo e arquivos, em links que valem 1 hora |
| `enviar_arquivo` | Um endereço pra mandar um arquivo e usar numa tarefa |
| `listar_vozes`, `gerar_fala` | Atalho pras vozes brasileiras do Fish, com a duração exata de cada fala |

## Login

O Claude vê um servidor OAuth aqui, que manda a pessoa entrar no CRM da Venduá e volta. Do CRM só vem a prova de que
ela entrou: o token é devolvido na hora, e o próprio CRM não o aceita. O CRM tem uma chave só pra equipe inteira,
então quem tem essa chave entra aqui.

## Dinheiro

Só roda de graça o modelo que termina em `:free` e tem preço zero na lista. Os outros ficam desligados até ter um teto
em `DAILY_USD`. Eles rodam um de cada vez, e o custo de cada um entra na conta do dia antes do próximo. Quando o custo
de um não dá pra saber, o dia fecha. A última chamada pode passar um pouco do teto, então vale pôr um limite de
crédito na própria chave também.

## Dokploy

Compose com o caminho `./openrouter-mcp/compose.yaml`, serviço `mcp`, porta 8787. As variáveis estão em `.env.example`,
e só as duas primeiras são obrigatórias.

## Mexer

```sh
bun install
bun run check
bun test
```

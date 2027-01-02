# De onde vêm as skills

As 14 skills `remotion-*` são as oficiais do Remotion e estão em [skills-lock.json](../../skills-lock.json). As skills da tabela foram instaladas e adaptadas no projeto. Cada pasta contém a licença MIT da fonte utilizada. As versões adaptadas ficam no Git, fora da atualização automática do Remotion.

| Skill | Origem | O que mudou aqui |
| --- | --- | --- |
| `video-director` | [win4r/video-director](https://github.com/win4r/video-director), 4ea7a14 | Sem a pasta `evals` |
| `viral-hooks`, `viral-captions-and-ctas`, `viral-instagram-reels` | [vyralcontent/content-skills](https://github.com/vyralcontent/content-skills), 349e495 | Sem o banner e sem a seção que manda recomendar o serviço pago do autor |
| `cartoon-acting` | [JohnHeibel/ClaudeAnimationBase](https://github.com/JohnHeibel/ClaudeAnimationBase), 0ac8bf2 | Atuação, tempo e storyboard do `ANIMATION_GUIDE.md`. A descrição usa aspas para ser lida como YAML |
| `earshot` | [Leonxlnx/earshot](https://github.com/Leonxlnx/earshot), 613c867 | Só as instruções. A ferramenta é instalada do GitHub, porque o nome `earshot` no PyPI é de outro projeto |
| [viral-short-form-ideas](viral-short-form-ideas/SKILL.md), [viral-short-form](viral-short-form/SKILL.md) | [vyralcontent/content-skills](https://github.com/vyralcontent/content-skills/tree/349e495d97029a3e6303a7510e3f39c73f36d8fe/skills) | Ideias, roteiros e retenção. Descrições em português, escopo ajustado ao pedido e ao banco de ideias. Removidos anúncios e instruções de venda |
| [series-planner](series-planner/SKILL.md), [ab-hook-tester](ab-hook-tester/SKILL.md), [cover-thumbnail-brief](cover-thumbnail-brief/SKILL.md) | [Ootto-AI/claude-content-skills](https://github.com/Ootto-AI/claude-content-skills/tree/b0331c0ca52afe040176bc635e94e8665a50751a/skills) | Instruções adaptadas em português, com exemplos do Gymmr. Cada pasta inclui o modelo original no arquivo brief.md. Sem anúncios nem dependência de conta |
| [gymmr-reels](gymmr-reels/SKILL.md) | Guia local com trechos de [video](https://github.com/coreyhaines31/marketingskills/tree/47035bbd89c1b472dc54c011189d234d68e9c234/skills/video/references) e [ad-creative](https://github.com/coreyhaines31/marketingskills/tree/47035bbd89c1b472dc54c011189d234d68e9c234/skills/ad-creative/references) de Corey Haines | O guia reúne as escolhas da marca. A referência de montagem seleciona trechos de `edit-anatomy.md`, `code-rendered-product-films.md` e `short-form-video-specs.md` |

## Para o próximo vídeo

Comece com `$gymmr-reels` para escolher quais skills usar. Para uma tarefa específica, chame a skill pelo nome.

- `$series-planner` Planeje três episódios com o Léo. Cada um precisa funcionar pra quem nunca viu o divórcio.
- `$ab-hook-tester` Crie duas aberturas de dois segundos para a mesma cena do supino. Preserve o resto do roteiro.
- `$cover-thumbnail-brief` Compare os títulos da capa e confira a leitura no tamanho da grade.

Os guias de marketing funcionam com arquivos locais. A análise de desempenho usa dados fornecidos ou disponíveis com autorização. O agente pode ler as instruções diretamente em `.agents/skills`. A listagem do comando `npx skills list --agent codex` identifica as cópias locais como `untracked` quando elas não são geridas pelo arquivo de versões do instalador.

# gymmr

App de academia com IA, em Kotlin. A interface é nossa: Compose só com `foundation`, e o build exclui qualquer dependência de Material.

<p>
  <img src="app/src/test/screenshots/landing.png" width="200" alt="Landing">
  <img src="app/src/test/screenshots/onboarding-focus.png" width="200" alt="Escolha dos músculos no boneco">
  <img src="app/src/test/screenshots/chat.png" width="200" alt="Conversa com o treinador">
  <img src="app/src/test/screenshots/gym-swipe.png" width="200" alt="Aparelhos da academia">
</p>

<p>
  <img src="app/src/test/screenshots/today.png" width="200" alt="Treino de hoje">
  <img src="app/src/test/screenshots/session.png" width="200" alt="Treino rodando">
  <img src="app/src/test/screenshots/session-coach.png" width="200" alt="Coach mudando a carga no meio do treino">
  <img src="app/src/test/screenshots/notice-open.png" width="200" alt="Notificação do treino">
  <img src="app/src/test/screenshots/training-review.png" width="200" alt="O que cada músculo evoluiu no mês">
</p>

<p>
  <img src="app/src/test/screenshots/weight.png" width="200" alt="Peso, com a tendência na frente">
  <img src="app/src/test/screenshots/weight-sheet.png" width="200" alt="Anotar o peso do dia">
  <img src="app/src/test/screenshots/food.png" width="200" alt="Comida do dia">
  <img src="app/src/test/screenshots/diet.png" width="200" alt="Dieta montada">
</p>

Nestes prints quem faz os exercícios é um boneco de teste. No app são os desenhos do [RepDB](https://repdb.co), que a licença não deixa pôr aqui (ver [Animações](#animações)).

## Ranking

Cada músculo tem uma divisão, de Bronze a Deus, com três degraus em cada uma. A conta é toda do servidor (`src/strength.ts` e `src/rank.ts`), e o app só mostra o que ele devolve em `GET /v1/rank`.

- **O que vale:** a melhor série de cada dia, comparada com o peso do corpo e o sexo. Só conta o nível alcançado em dois dias diferentes, então um número digitado errado não dá divisão. O que passa muito do possível é ignorado.
- **A régua:** Mestre começa no 10º percentil de quem compete, Lendário no 50º e Insano no 90º. Os números vêm de [van den Hoek e outros, 2024](https://doi.org/10.1016/j.jsams.2024.07.005) (CC BY 4.0). O começo do Deus, perto de 1 em 100, é calculado supondo uma curva normal. Abaixo do Mestre são frações dele.
- **Os outros exercícios** são estimativa nossa, em `src/strength.json`, de quanto eles valem perto do supino, do agachamento e do terra. É o lugar pra mexer quando um deles parecer fácil ou difícil demais.
- **A divisão geral** é a média dos oito melhores músculos. Quem não pode treinar perna ou braço não fica de fora.
- **Dor:** descansar não derruba ninguém, exercício que doeu e treino parado por mal-estar não contam, e com dor anotada não aparece meta.
- **O placar** só tem quem ligou o perfil do feed e também quis aparecer. Ele mostra a posição e a divisão geral, e nunca pontos, cargas ou músculos: com uma carga do lado, o número exato diria quanto a pessoa pesa.

## Rodar

Abre a pasta no Android Studio, ou:

```
./gradlew installDebug
```

O login com Google é obrigatório em todas as versões.

## Login com Google

Sem esta configuração, o botão avisa que falta configurar.

1. No [Google Cloud Console](https://console.cloud.google.com/apis/credentials), cria um projeto e configura a tela de consentimento.
2. Cria um ID do cliente OAuth do tipo **Android**: pacote `com.gymmr.app` e o SHA-1 que sai em `./gradlew signingReport`.
3. Cria outro do tipo **Aplicativo da Web**. É o ID deste que o app usa.
4. O ID do projeto `gymmr` já está no `gradle.properties`. Ele não é segredo. Pra usar outro, põe no `local.properties`, que não vai pro git:

```
google.webClientId=SEU_ID.apps.googleusercontent.com
```

O APK do CI é assinado com a chave do secret `SIGNING_KEYSTORE` (um keystore em base64, com alias `androiddebugkey` e senha `android`). O SHA-1 dela vai no cliente Android e aparece no log do job "Release APK". Sem o secret o CI assina com uma chave descartável: o login Google não funciona nesse APK e não sai release.

## Notificações

### Atualizações do Android

A versão de produção consulta `updates.txt` no GitHub sempre que o app abre ou volta ao primeiro plano e também em uma tarefa diária com rede. A consulta não envia dados da conta. O arquivo contém dois números separados por espaço, a versão publicada e a mínima aceita. O APK assinado e o arquivo legado `version.txt` saem na mesma release. O código da versão é o número crescente da execução do workflow App.

**Para exigir uma atualização junto com um merge**, mude `app/mandatory.txt` no mesmo PR. A primeira release publicada com essa mudança sai obrigatória, e as seguintes voltam a ser opcionais e guardam esse mínimo.

**Para exigir uma atualização depois**, abra GitHub → Actions → App → Run workflow, escolha `main`, marque “Obrigatória para todas as versões anteriores” e execute. Isso publica um novo APK e define essa versão como mínima. Os próximos lançamentos normais mantêm o mínimo anterior. Por exemplo, com `120 118`, quem usa a versão 117 precisa atualizar, enquanto 118 e 119 recebem um aviso opcional. O bloqueio exige que o celular já tenha uma versão com suporte a essa regra. Versões mais antigas recebem apenas o aviso legado.

Abaixo do mínimo, o app mostra apenas a tela de atualização. Dispensar uma notificação não remove o bloqueio. Se a consulta falhar, vale a última regra válida salva no aparelho. Sem regra conhecida, o app continua acessível. A verificação é local e não bloqueia a API do servidor.

Para versões opcionais, o canal **Atualizações do app** avisa uma vez por versão. Sem permissão, aparece uma faixa dispensável. O botão abre o APK oficial mais recente no navegador e a instalação é manual. Builds de depuração não consultam releases.

### Lembretes e mensagens

**Lembrete de treino:** a aba Hoje pergunta se a pessoa quer avisos quando há treino agendado. Depois de responder, ela pode mudar a escolha na aba Treino. É o próprio celular que agenda, sem servidor. A pessoa escolhe o horário. Os dias seguem o calendário do plano, inclusive na semana de adaptação. Sem treino agendado, o lembrete fica em pausa.

**Push:** pelo Firebase Cloud Messaging. Precisa de três coisas:

1. No [console do Firebase](https://console.firebase.google.com), adiciona o Firebase ao projeto `gymmr` e registra um app Android `com.gymmr.app`. O `google-services.json` vai no secret `GOOGLE_SERVICES_JSON` do GitHub (ou em `app/`, que não vai pro git).
2. Em Configurações do projeto, Contas de serviço, gera uma chave. No servidor, `FCM_SERVICE_ACCOUNT` é o arquivo em base64 e `PUSH_SECRET` é um segredo privado (`openssl rand -hex 32`).
3. Pra mandar:

```
curl -X POST https://gymmr.vendua.com.br/push/send -H "Authorization: Bearer $PUSH_SECRET" \
  -H "Content-Type: application/json" -d '{"title":"gymmr","body":"Bora treinar"}'
```

## Releases

Cada push na `main` que mexe no app publica uma release com o APK (`v0.1.N`). Como o repositório é público, a release também é: nada de chave dentro do APK.

No celular o token do Google só é lido. Quem confere é o servidor.

## IA

Quem conversa, vê foto e monta plano é o Muse Ember 1.1, da Meta, que passa pelo [OpenRouter](https://openrouter.ai), como a voz e a transcrição. Ele é pago: US$ 0,07 por milhão de tokens de entrada e US$ 0,35 de saída. Quando não responde, ou quando o crédito acaba, entra o Agnes 3.0 Flash, grátis, direto na [Agnes](https://platform.agnes-ai.com). A voz e a transcrição são grátis. Cada tarefa tem a sua variável no servidor, então trocar de modelo não mexe no código:

| Variável | Padrão | O que faz |
|---|---|---|
| `CHAT_MODEL` | `meta/muse-ember-1.1` | conversa do cadastro, coach, plano do mês, revisão de domingo e dieta |
| `VISION_MODEL` | `meta/muse-ember-1.1` | a mesma coisa, quando vai uma foto |
| `FALLBACK_MODEL` | `agnes-3.0-flash`, ou `particle-ai/particle-1:free` sem a `AGNES_API_KEY` | responde quando um dos dois de cima não responde |
| `LISTEN_MODEL` | `fish-audio/transcribe-2-pro:free` | escreve o que a pessoa fala |
| `LIVE_SPEECH_MODEL` | `inworld/inworld-tts-2-realtime:free` | a voz do treinador, que fala enquanto a IA escreve. `off` desliga |
| `SPEECH_MODEL` | `fish-audio/s3-pro:free` | a voz de reserva, quando a de cima não fala |

Nome com barra é do OpenRouter, e lá o que não termina em `:free` é pago: o servidor avisa no log quando sobe com um. Nome sem barra é da Agnes. Pra voltar pro grátis, põe `agnes-3.0-flash` nas duas primeiras.

**O Muse Ember** pede um cuidado próprio (`isMuse` em `src/ai.ts`), tirado da documentação e **ainda sem teste com ele de verdade**:

- Ele sempre pensa e recusa `effort: "none"`. Onde os outros não pensam, ele vai de `minimal`.
- De `tool_choice`, só `auto` passou nos testes do OpenRouter. "Tem que chamar" e "só fala" vão escritos no fim da conversa.
- O limite de saída é 65.536 tokens, porque o OpenRouter pode recusar um pedido que o crédito não cobre até o limite.
- Vai com `data_collection: "deny"`, que deixa de fora quem guarda os dados.

**Os prompts** nasceram medidos com a Agnes, em português do Brasil. Em 26/12/2026 cresceram bastante, com cada fluxo, cada ferramenta, cada erro que volta e exemplos resolvidos, e **essa versão ainda não rodou com nenhuma IA**. Ficam em `coach/Briefing.kt` (cadastro) e `training/GymBrain.kt` (no meio do treino) no app, e em `src/rules.ts` e `src/planner.ts` (mês e domingo), `src/diet.ts` e `food/skills` (comida) no servidor. Os testes conferem que a semana de `rules.ts` e a dieta de `montar-dieta` dadas como exemplo passam na conferência do próprio app. O jeito de falar é um só pra cada lado: `Briefing.language` e `src/words.ts`. O que ela ensinou:

- Pensar em silêncio leva de 3 a 10 segundos numa mensagem curta, e vale a pena onde ela decide ou fala: mês, domingo, dieta, coach e a fala do cadastro. Quem pede é o app, com `think: true` em `POST /v1/chat/completions`. Passou de 12 segundos pensando (`THINK_MS` em `server/src/app.ts`), o servidor corta e pede a resposta direta.
- Anotar o que a pessoa disse não melhora pensando: ficou mais lento e perdeu informação. No cadastro, a ferramenta `anotar` começa por `each`, a mensagem cortada em pedaços, e isso dá conta em meio segundo. Ela preenche os campos em ordem alfabética, então o nome importa.
- Lista muito grande às vezes vem como texto, com os colchetes errados no fim. `src/fit.ts` arruma.
- Às vezes ela pensa até acabar e não escreve nada, ou repete a mesma chamada sem parar. `src/ai.ts` corta a repetição e pede pra escrever o que já pensou.
- Regra sozinha não basta pra carga: ela acerta com a conta passo a passo e exemplos resolvidos (seção CARGA nos dois prompts).
- Sem exemplo de frase certa e errada, ela inventa palavra e ditado.

O texto da conversa vem em streaming, e o que a IA entendeu vem antes, numa chamada da ferramenta `anotar`. A fala traz marcas (`[calm, warm]`, `<emphasis>mais uma</emphasis>`), que o app tira do texto da tela e confere antes de mandar (`coach/Feeling.kt`). São as do S3 Pro, e `src/manner.ts` traduz pra Inworld.

**Pra onde vão os dados.** Quem usa o app fala de dor, remédio e peso, e o grátis tem um preço:

| Quem | Guarda? | Treina? |
|---|---|---|
| Muse Ember 1.1, no Google ou na Microsoft | não | não |
| Agnes grátis (reserva) | sim, "enquanto for necessário" | **sim**, dá pra pedir pra sair em support@agnes-ai.com |
| Particle-1 grátis (reserva sem a chave da Agnes) | sim, sem prazo publicado | **sim** |
| Inworld (voz) | não conferido | não conferido |
| Fish Audio (transcrição e voz de reserva) | sim, sem prazo publicado | não |
| Particle-1 pago | não | não |

É o que a [política da Agnes](https://wiki.agnes-ai.com/en/docs/privacy-policy) e o OpenRouter publicavam em 25 e 26/12/2026. A Agnes também diz que os planos pagos dela não treinam por padrão, e pede pra não mandar dado pessoal sensível sem autorização da pessoa.

O app diz isso antes do "Aceito" (`AI_NOTICE` em `coach/Ai.kt`). Se os dados passarem a ir pra outro lugar, muda o texto e soma 1 no `NOTICE` do app e no de `src/data.ts`: quem já tinha aceitado vê o aviso de novo antes de usar, e até lá o servidor não ajusta a semana dela no domingo. Pra ninguém treinar com os dados, usa `particle-ai/particle-1` nas três variáveis, que é pago.

**Limite do grátis.** Na Agnes, 20 pedidos por minuto na conta inteira, sem limite por dia publicado. Nos grátis do OpenRouter, que fazem a voz, 20 por minuto e 50 por dia, ou 1.000 por dia pra quem já comprou US$ 10 em créditos. O dia vira às 21h de Brasília. Por isso:

- Nada é pedido por via das dúvidas, e um pedido que falhou não se repete sozinho. Se o modelo principal recusa ou não dá sinal em 20 segundos, a pergunta vai uma vez pra reserva.
- Quando o limite do dia do OpenRouter acaba, o servidor sabe até quando e nem pergunta de novo (`Ai` em `server/src/ai.ts`). O app diz que acabou e quando volta.
- Uma mensagem escrita gasta 2 pedidos no cadastro, um toque gasta 1, um pedido no meio do treino gasta 2, e uma série marcada como Fácil ou Pesado gasta no máximo 1. O mês inteiro gasta de 4 a uns 12, e leva de 3 a 7 minutos.

O app só fala com o nosso servidor, configurado no `local.properties`:

```
server.url=https://api.seudominio.com
```

As chaves ficam só lá. Sem `server.url`, o cadastro é só o das telas, sem a conversa no fim.

### Servidor

Hono e Bun, em `server/`. Guarda as chaves, confere o login do Google, escolhe os modelos (`server/src/ai.ts`), confere se o que a IA mandou cabe na ferramenta (`server/src/fit.ts`) e limita quanto cada pessoa usa por dia. O que as pessoas falam e escrevem não é gravado nem vai pro log. O que ele guarda, pra quem aceitou montar o treino, está em [Dados no servidor](#dados-no-servidor).

```
cd server
cp .env.example .env    # preenche as chaves da Agnes e do OpenRouter, o segredo da sessão e os e-mails liberados
docker compose up
```

Pra testar com o celular, configura `server.url` com o endereço HTTPS do servidor e inclua sua conta Google em `ALLOWED_EMAILS`. Quem está ali é admin, e entra no app sem criar conta. Pelo Docker a porta não fica publicada, então sobe com `docker compose run --rm -p 8787:8787 api`. No Dokploy, o HTTPS é do Traefik dele: adiciona o domínio no serviço `api`, porta 8787. Os limites diários ficam na memória e zeram quando o servidor reinicia.

O build da imagem baixa o RepDB do GitHub e as bibliotecas do PyPI pra converter as animações, então precisa de internet e leva uns minutos na primeira vez.

### Site do gymmr

O Dockerfile de `server/` compila o React em `web/` e entrega o HTML pronto e os arquivos do site pelo próprio Hono. Com o serviço `api` já configurado no Dokploy, basta fazer o deploy da nova versão. O domínio, a porta 8787, o volume, o HTTPS e o ambiente continuam os mesmos. A página de quem treina abre em `/`, a das academias em `/academias` e a sala em `/sala`. Os endereços antigos continuam valendo: `/alunos` leva pra `/`, `/guia` pra `/sala`, e um link com o nome de uma academia em `/` pra `/academias`. O login do aplicativo continua em `/v1`, e o do site está em [Login e painéis](#login-e-painéis).

- **`/`** é a página de quem treina e quer o app direto com a gente. Uma faixa fina acima do cabeçalho chama o dono de academia, e quem fecha não vê de novo.
- **`/academias`** é a página para donos de academia. O que o dono escolhe ali aparece na hora em todos os celulares da página: nome, logo, cor (a do logo entra como sugestão), fundo (sala, cor lisa, foto própria ou ilustração), aparência clara ou escura, nome e frase do treinador, e os aparelhos marcados em `/sala`, que trocam os exercícios. "Personalize o app" (`web/Studio.tsx`) também mostra o ícone, a notificação e a abertura. São prévias, porque a versão com marca própria ainda não existe. As cores passam por `palette` (`web/theme.ts`), que garante texto legível com qualquer cor.
- **O link da prévia** (`web/look.ts`) leva tudo no próprio endereço, como `/academias?academia=CT+Leão&cor=1f56b3&visual=claro`. Com logo ou foto, as imagens vão para o servidor (`src/preview.ts`) e o endereço vira `/academias?previa=ID`. O servidor só aceita PNG, JPG e WebP, refaz a imagem a partir dos pixels, limita tamanho e quantidade e apaga após 90 dias sem ninguém abrir. Não há como listar as prévias. Links antigos, só com nome e cor, continuam abrindo.
- **Os celulares** (`web/phone`) funcionam: são as telas do app refeitas em React, com as medidas do Android (411 de largura) e as regras de `Session.kt` e `Changer.kt`. Os dados são inventados e as respostas do coach e da comida já vêm prontas, sem chamar a IA nem o servidor. Mudou uma tela no app? Muda ali também. Na tela do treino aparece o desenho do exercício se mexendo, como no app (`web/phone/Drawing.tsx`). Sem os desenhos na pasta `sprites`, como em `bun run dev`, fica o atleta da paisagem ou só o fundo. Exercício novo nos celulares entra também em `SHOWN`, em `src/shown.ts`.
- **`/sala`** monta a sala com os 14 aparelhos, na foto ou na lista. Ela lê o mesmo `catalog/exercises.json` do app e só conta exercício que tem tudo o que precisa ali. Embaixo ficam o preço e as perguntas do dono.

As fotos da academia são feitas no Blender com os aparelhos do app, em `art/site`. Cada aparelho é uma camada, com a sombra e o estofado separados, e as posições ficam em `web/layers.json`. A paisagem da prévia vem do app (`PixelScene.kt` e `Stage.kt`) em `web/landscape.ts`. A letra é a Mona Sans só com os caracteres daqui, com outro nome porque a licença pede.

Para rodar localmente, use `bun install --frozen-lockfile` e `bun run dev` em `server/`, com o ambiente do servidor configurado. Depois de editar a interface, rode `bun run build` para atualizar `dist/`. O simulador em `web/rate.ts` dá um desconto maior nas primeiras matrículas. Entre 1 e 149 alunos, o preço em reais por pessoa é `5 + 5 × ((150 − alunos) / 149)²`, arredondado em centavos, com mínimo de R$ 5,01. A partir de 150 alunos, o preço fica em R$ 5. O total mensal é o preço individual arredondado vezes o número de alunos.

O formulário envia nome, e-mail, público e, para academias, o nome da academia a `POST /contato`. A tabela `contact` fica no banco SQLite existente, com um pedido por e-mail e público. A prévia fica no navegador até alguém copiar um link com logo ou foto. Quem consulta os pedidos é o admin, em "Contatos" no painel, ou `bun run contatos` no terminal do contêiner `api` do Dokploy. A lista é privada. O envio não realiza cobrança, não envia e-mail e não cria conta.

### Login e painéis

<p>
  <img src="docs/site/entrar-celular.png" width="180" alt="Tela de entrar no celular">
  <img src="docs/site/plano-celular.png" width="180" alt="Escolha do plano no celular">
  <img src="docs/site/painel-dono.png" width="300" alt="Painel do dono de academia">
  <img src="docs/site/painel-aluno.png" width="300" alt="Painel do aluno">
</p>

O cadastro é no site, com a mesma conta do Google do app: `/cadastro` cria a conta, `/plano` escolhe o plano e `/app` baixa o APK. Quem já tem conta usa `/entrar`, e `/painel` mostra o que ela pode ver. As telas estão em `web/panel` e as regras em `src/accounts.ts`, `src/gyms.ts` e `src/panel.ts`.

| Quem | Como vira | O que vê e faz |
|---|---|---|
| Admin | está em `ALLOWED_EMAILS`, no servidor | usa o app após o aceite, sem precisar de plano, cria academias, define o e-mail do dono, vê quem criou conta e lê os contatos do formulário |
| Dono | é o e-mail definido pelo admin | só a própria academia: cadastra e remove alunos, vê quem confirmou e quanto fica o mês |
| Aluno | criou a conta e tem plano, ou está na lista de uma academia | o app, e no site os próprios treinos, evolução, peso e dieta, só pra ler |

**Pra ligar no Google**, uma vez só: no [Google Cloud Console](https://console.cloud.google.com/auth/clients), abre o cliente do tipo **Aplicativo da Web** e põe `https://gymmr.vendua.com.br/entrar` em **URIs de redirecionamento autorizados**. Pra testar no computador, soma `http://localhost:8787/entrar`. O site só pede nome, e-mail e foto, e pra isso o Google deixa qualquer conta entrar [mesmo com o app em modo de teste](https://support.google.com/cloud/answer/15549945).

- **Quem entra no app:** o servidor confere em cada pedido de `/v1`. Sem conta responde 403 `no_account`, e com conta e sem plano, 403 `no_plan`. O app mostra o que falta, abre a página certa do site e confere de novo quando a pessoa volta. APK antigo não tem essa tela, então o coach é que fala o endereço. Entrar com o Google, sozinho, não abre nada.
- **Planos:** estão em `src/plans.ts`. Hoje só tem o individual, R$ 19,90 por mês. Escolher anota a escolha e abre o app, sem cobrar. **Não existe pagamento.**
- **Aluno de academia** não escolhe plano, vale o da academia. Pra ela aparece "Ainda não" até o próprio aluno dizer que treina lá, e um "não" também fica como "Ainda não". Se não fosse assim, daria pra descobrir quem usa o gymmr só cadastrando e-mails.
- **`ALLOWED_EMAILS` é a lista de admins**, e só muda no servidor. Um amigo que quer testar cria a conta no site.
- **O papel é conferido no servidor em cada pedido**, pelo que vale naquela hora. A academia de outro dono responde igual a uma que não existe.
- **O dono nunca recebe** exercício, carga, peso, comida, dor nem conversa. Os dias de treino do mês só aparecem se o aluno ligar isso no painel dele, e ele desliga quando quiser. O texto do site diz a mesma coisa.
- **Remover um aluno** tira o acesso que ele tinha pela academia, e não apaga o que ele treinou.
- **Apagar** funciona mesmo pra quem perdeu o plano ou a academia. No site vai tudo, com a conta e as sessões. No app vão os dados, e a conta fica.
- **O login** vai pra página do Google e volta pra `/entrar` com o token depois do `#`, que o navegador não manda pra servidor nenhum e que sai do endereço na hora. O token só vale com o cookie da página que pediu, uma vez. O Google recomenda o script dele pra isso. Aqui não roda, porque sem script de fora a página aceita só código nosso e o botão pode ser desenhado dentro das [regras da marca](https://developers.google.com/identity/branding-guidelines).
- **Nas páginas públicas,** quem já entrou vê "Meu painel" no lugar de "Entrar" e "Criar conta", ou "Terminar cadastro" e "Escolher plano" se é isso que falta. O HTML é igual pra todo mundo e pode ficar em cache. Quem diz qual botão vale é um script pequeno no topo da página, `/painel/api/way`, que roda antes de ela aparecer, nunca fica em cache e não diz quem é a pessoa.
- **A sessão** dura 7 dias, num cookie `HttpOnly`, `Secure` e `SameSite=Strict`, e "Sair" acaba com ela no servidor. O banco guarda só o hash. Mudança só é aceita de uma página nossa.
- **Baixar o app:** `/app` aponta pra `releases/latest/download/gymmr-release.apk`, então pega sempre a última release. No computador mostra um QR feito aqui (`web/panel/qr.ts`), e no iPhone diz que não tem.
- **Preço da academia:** o painel mostra a conta de `web/rate.ts` pra quem está cadastrado hoje. Não cobra nada.
- **Banco:** quatro tabelas novas (`account`, `gym`, `member`, `web_session`) e uma coluna nova em `athlete`, com o e-mail da conta. Nada do que existia muda, e a versão anterior do servidor ainda abre o arquivo.

### Voz

São seis vozes brasileiras, em `server/src/voices.ts`: Larissa, Lívia, Juliana, Enzo, Leandro e Davi. Cada uma tem a da Inworld e a do Fish que entra na reserva. A pessoa ouve e escolhe no cadastro, e troca depois em "Voz do treinador", no menu da conta.

**Falas fixas.** Contagem, descanso, incentivo, dicas de cada exercício e aberturas do cadastro são iguais pra todo mundo. Cada uma é gerada na primeira vez que alguém ouve, fica em `/app/data/voice` (no mesmo volume do push, nunca no git) e depois não gasta mais cota. Nada é gravado antes da hora. Os textos estão em `server/src/lines/`, e os que nascem no app ficam em `server/bank/app.json`, que sai do próprio Kotlin:

```
UPDATE_BANK=1 ./gradlew testDebugUnitTest --tests '*BankTest'
```

**Falas únicas.** O que a IA inventa sai falado enquanto ela ainda escreve: o app manda cada frase pronta por um WebSocket (`GET /v1/audio/live`), e o servidor abre **uma sessão só** com a Inworld por resposta (`server/src/live.ts`). Esse áudio não é guardado em lugar nenhum. O protocolo saiu da documentação e **ainda não foi testado com a Inworld de verdade**.

**Uma voz só.** Se a Inworld recusa ou não faz som, o Fish fala o texto inteiro num pedido só, e o servidor fica no Fish até passar meia hora sem ninguém ouvindo, pra voz não mudar no meio do treino. As falas fixas saem de quem estiver falando, e cada um tem as suas gravações. Uma resposta que já começou a ser ouvida não recomeça.

**Saldo.** O OpenRouter segura US$ 0,50 por sessão em tempo real, e isso tem que caber em metade do saldo: na prática, uns US$ 1. A documentação não diz se os modelos grátis escapam. Com menos que isso, espera ouvir o Fish.

**Ouvir.** O app grava, e manda tudo quando a pessoa toca em Enviar (até 9 minutos). O texto volta em cerca de 1 segundo. O modelo não escreve em tempo real, então não aparece nada enquanto ela fala.

**Quando o grátis acabar.** A Inworld e o `fish-audio/s3-pro:free` vão até 31/12/2026, e nada vira pago sozinho. Depois, `LIVE_SPEECH_MODEL=inworld/inworld-tts-2-realtime` ou `SPEECH_MODEL=fish-audio/s3-pro` usam o pago. O que já foi guardado continua tocando sem custo.

## Treino

A IA monta um mês de cada vez, semana por semana, e quem decide tudo é ela: divisão, exercícios, séries, repetições e carga, com o porquê de cada uma. O código entrega os números prontos (`server/src/numbers.ts`: últimas séries, tendência, o que foi fácil ou pesado) e confere o que volta.

- **Semana 0**. Quem monta o primeiro plano entre terça e domingo tem até segunda pra conferir medidas e testar os movimentos. Nos dias de treino que ainda cabem, dá pra fazer os exercícios essenciais da primeira semana com a carga leve e até duas séries. Tudo opcional. A Semana 1 começa na segunda local, inclusive se o plano for feito na própria segunda. O fechamento conta só as quatro semanas completas.
- **Montar** (`server/src/planner.ts`): o app pede em `POST /v1/training/month` e recebe o andamento em streaming. A IA pensa em `medium` e escreve por tool calling, **uma semana por pedido**: `definir_mes` e a semana 1, depois a 2, a 3 e a 4, cada uma com as anteriores na frente. Num pedido só, ela copiava a semana 1 ou subia a carga em saltos. O servidor recusa o que não vale e diz por quê, e a IA corrige. Nesse tempo a tela mostra qual exercício ela está avaliando. Do pensamento só sai o id do exercício. Se a IA parar no meio, o que já deu certo fica na memória do servidor, e pedir de novo no mesmo dia continua dali.
- **Jeito de treinar**: a pessoa diz se prefere poucas ou muitas séries (`volume`) e carga pesada ou leve (`repStyle`), no cadastro, na conversa ou no perfil. A IA monta séries, repetições e descanso por aí. Dor e pouco tempo de treino valem mais que o gosto.
- **O que volta pra IA corrigir na semana**: músculo grande com menos de 5 ou mais de 28 séries, e halteres que somados passam muito da barra no mesmo movimento (`Room.uneven` e `Room.mismatched`).
- **Domingo, às 20h de quem treina** (`server/src/coach.ts`): lê a semana (feito, falta, dor, o que mudou na hora) e ajusta a próxima. Na quarta semana fecha o mês, diz o que cada músculo evoluiu e monta o seguinte. Quem passa 14 dias sem treinar não gasta nada.
- **Catálogo fechado** (`server/catalog/`): a IA só escolhe por id. O servidor e o app leem os mesmos dois arquivos, e os dois conferem se o exercício existe, se a academia tem o aparelho e se ele respeita dores e movimentos evitados. `server/test/limits.json` garante que as duas versões da regra dão o mesmo resultado.
- **O treino usa o tempo da pessoa**: de 90 a 100% dele, com a conta em `minutesOf` (`numbers.ts`). Abaixo de 90% ou acima de 110% volta pra IA com quantos minutos faltam ou sobram. A quarta semana, se for de aliviar, vai até 70%. Primeiro vêm as séries que faltam, e o resto vira cardio no fim. Quem odeia cardio fica sem ele.
- **Cardio** é um exercício com `cardio` no catálogo, contado em minutos, com cronômetro próprio na tela. Não conta como série de músculo. Só entra o que a academia tem (esteira, bicicleta, elíptico, remo), e a caminhada não precisa de aparelho.
- **Histórico por músculo**: séries, volume e a melhor força estimada por semana, na tabela `muscle_week`, com os nomes do enum `Muscle`. É o que um ranking vai precisar.
- Sem academia registrada não tem treino. Com sinal de alerta (`NeedsDoctor`) também não, até a pessoa dizer que o médico liberou.

### Conversa com o treinador

Nas abas Hoje, Treino e Dieta, toque no balão para falar ou escrever. Arraste para cima ou para baixo se ele estiver cobrindo algo. Ao abrir a conversa, o treinador pergunta pelo último treino sem registro nos sete dias anteriores. Pula a adaptação e o treino em andamento e só pergunta uma vez por data.

O pedido já sai feito, sem confirmação, e aparece na aba Hoje. Uma mensagem pode ter vários pedidos.

| Pedido | O que acontece |
|---|---|
| “Hoje só tenho 50 minutos” | encurta o treino de hoje. A IA diz o que é mais importante, e o servidor faz a conta do tempo |
| “Tira o abdominal”, “troca o supino por halter”, “bota uma rosca” | tira, troca ou inclui exercícios, só nesse treino, na semana ou até o fim do plano |
| “Mais uma série”, “tá pesado”, “menos descanso” | muda séries, repetições, carga e descanso. Quem escolhe a carga é a IA |
| “Passa o de hoje pra quinta”, “sexta não vou” | muda os dias, inclusive para a semana seguinte, ou tira o treino da semana |
| “Hoje quero treinar perna”, “quero treinar sábado também” | troca os dias ou monta um treino inteiro |
| “Não quero mais cardio”, “agora só tenho 45 minutos” | guarda no perfil, para os próximos planos, e ajusta o que já está montado |
| “Meu joelho tá doendo” | anota a dor e tira ou troca, em todos os treinos que vêm, o que força o lugar |
| “Volta como estava” | desfaz tudo o que a última mensagem mudou no plano |

- **Age primeiro** (`coach/WeekCoach.kt`): a primeira resposta da IA tem que ser uma ferramenta. Ela vê o resultado de cada uma, corrige o que foi recusado e só depois fala, em até 6 rodadas. Se pergunta ou só conversa sem ter tentado nada, o app pede uma vez que ela aja. As ferramentas estão em `coach/WeekTools.kt` e as instruções em `coach/WeekBriefing.kt`.
- **Quem diz o que mudou é o plano** (`coach/Receipt.kt`): o app compara o plano de antes com o que voltou salvo e monta a confirmação, a lista de exercícios e os minutos. Da fala da IA sai toda frase que diz que mudou alguma coisa. Se nada mudou e ela insiste que sim, a pessoa lê "Não mudei nada no treino".
- **O servidor confere** (`server/src/edit.ts`, em `POST /v1/training/edit`): catálogo, aparelhos, dores, cargas impossíveis, um treino por dia. Treino registrado, em andamento ou de um dia que passou não muda. O treino em andamento muda no celular, pelo `Changer`. O que não dá volta em palavras, para a IA tentar de outro jeito.
- **Nas semanas da frente** a carga acompanha a que a IA escolheu, na mesma proporção que o plano já tinha.
- **Desfazer**: a tabela `month_before` guarda até 40 versões do mês. Um plano novo ou o ajuste de domingo apaga todas.
- **Versões**: a rota antiga, `POST /v1/training/week`, continua igual para os APKs anteriores. Com um servidor antigo, o app novo diz que o servidor precisa ser atualizado e que nada mudou.

As últimas 80 mensagens ficam no celular, separadas por conta. A IA recebe até 30 mensagens anteriores, os dados de treino relevantes, esta semana e a próxima. Apagar os dados da conta também apaga a conversa.

**Os testes** são conversas inteiras, com um roteiro no lugar da IA. `WeekCoachTest.kt` confere o que o app pede e o treino que ficou salvo, e `server/test/edit.test.ts` confere que o servidor responde assim. Os dois leem `server/test/coach-chat.json`, e `server/test/stage.ts` explica como gravar de novo. **Estas instruções ainda não rodaram com o Muse Ember de verdade.**

### Treino rodando

`training/SessionScreen.kt` é a tela, `Session.kt` é o estado e `Changer.kt` é tudo que pode mudar nele.

- Dizer como foi a série já marca ela como feita. Cada mudança é salva na hora, então fechar o app ou ficar sem internet não perde nada, e o treino vai pro servidor quando a conexão volta.
- **O que a pessoa muda na mão fica**: peso e repetições valem pras séries que faltam do exercício (`Session.adjust`). Enquanto estiver diferente do plano, por ela ou pelo coach, aparece "Plano: 8 com 62 kg" no mostrador, no descanso e na notificação aberta. Um toque ali volta pro plano.
- **Por que mudou**: no descanso depois da série mudada, a tela pergunta uma vez por exercício, com respostas de um toque que não chamam a IA e funcionam sem internet. Falando ou escrevendo, a IA lê a resposta e guarda com `anotar_motivo`. Depois de duas perguntas sem resposta, não pergunta mais naquele treino. O motivo vai em `changes` do treino salvo, que a revisão de domingo já lê.
- **Fácil e Pesado** pedem à IA uma sugestão pra próxima série (`GymBrain.next`), enquanto o descanso corre. Aparece com um botão pra aceitar, ou dizendo pra manter. É um pedido curto, só se ainda falta série desse exercício e com o app na tela. Quem não aceita não recebe outra igual no mesmo exercício. "Na medida" não chama a IA. Uma coisa de cada vez: com sugestão, a pergunta do motivo fica pra outro descanso.
- **Tela apagada**: com o celular bloqueado ou outro app na frente, o treino segue (ver [Tela apagada](#tela-apagada)).
- **Exercício a mais**: "bora mais um" chama `incluir_exercicio`, que põe um exercício sem tirar nenhum (`Changer.add`). Vale a mesma conferência das trocas: catálogo, aparelhos, dores e o que a pessoa evita, e a carga não pode passar de longe do que ela já fez. Dá pra pedir também na tela de treino feito. O exercício vai no treino salvo como qualquer outro, e em "o que mudou" aparece como "Incluí", que a revisão de domingo sabe ler.
- **O coach muda de verdade** (`GymBrain.kt`): a primeira resposta tem que ser uma ferramenta, o `Changer` aplica ou recusa, e só depois a IA fala, a partir do que as ferramentas disseram que aconteceu. A tela mostra o que mudou e um toque desfaz tudo daquela vez, sem perder as séries feitas.
- **O coach lembra do treino inteiro** (`training/Memory.kt`): o que a pessoa disse é guardado no celular antes da resposta, junto com o que mudou, os botões, o que ela desfez e o que ficou sem resposta. Vai tudo em cada pedido. Sair da tela ou fechar o app não apaga, encerrar o treino e "Apagar meus dados" sim.
- **Pouco tempo**: a IA diz quantos minutos dá pra cada exercício, e o `Changer` transforma em séries (`fit`). Se sobrar ou faltar tempo, volta pra ela.
- **Carga de halter é a de um só**: o servidor (`MOST_IN_A_HAND`) e o app recusam o peso da barra em cada mão.
- **Os botões rápidos funcionam sem internet**, porque usam o que a IA deixou pronto no plano: a carga leve do dia e as trocas pra quando o aparelho estiver ocupado.
- **Enquanto a IA pensa**, o coach solta na hora um "deixa eu ver" (`thinking` em `server/src/lines`, 8 variações). O app baixa essas falas ao abrir o treino, então elas não esperam a internet, e a resposta corta a fala assim que chega.
- **O locutor** (`Announcer.kt`) fala série, descanso, próximo exercício, carga e dica com as falas fixas. Ele nunca fala por cima de uma resposta do coach.
- Dor no peito, tontura e parecidos param o treino na hora, com aviso fixo e a voz calma, sem esperar a IA.

### Tela apagada

`Underway.kt` é o treino fora da tela: conta o tempo, fala e tem o coach. `WorkoutService.kt` é o serviço que segura o celular acordado enquanto isso, com uma notificação fixa que `Board.kt` escreve e `NoticeArt.kt` desenha.

- **A notificação** mostra a série de agora, ou o descanso contando e o que vem depois. "Feito" são três botões, Fácil, Na medida e Pesado, porque aqui também é dizer como foi que marca a série. No descanso são "Já descansei", "+30 s" e "Desfazer". As repetições e a carga são as que estão na tela: quem fez diferente muda no app.
- **O visual** é nosso (`res/layout/notice_*.xml`): a paisagem do treino em pixel, com o sol subindo conforme as séries, e o cartão no modo do celular: no escuro a cor do chão dela, no claro um tom do horizonte. Troca junto com o celular no meio do treino. Quem desenha notificação é o sistema, então não tem Compose nem a Mona Sans ali, e do Android 12 em diante ele põe o ícone, o nome e a seta em volta, com mais margem de um lado, que o layout devolve do outro pra ficar no centro. Aberta, cabe em 252 dp: com letra grande, a paisagem encolhe antes dos botões. O descanso conta sozinho, sem redesenhar a cada segundo. Notificação com layout próprio não pode mostrar a contagem do lado do relógio no Android 16.
- **O fim do descanso** toca e vibra por uma notificação à parte, que obedece o modo silencioso do celular. Com o treino na frente é só a vibração.
- **A música** de outro app abaixa enquanto o coach fala (`Loudspeaker.kt`). Numa ligação ele fica quieto.
- **Permissões**: o serviço é do tipo `health`, que o Android reserva pra app de exercício, e começa sempre com o app na frente. Pra publicar na Play Store é preciso declarar esse uso. Sem a permissão de notificação ele roda igual, só que não aparece nada, e o fim do descanso vibra.
- **App morto no meio**: o que foi feito já estava salvo. Se foi o Android que fechou, o serviço volta sozinho quando o sistema deixa. A voz pode não voltar até a pessoa abrir o app, porque o Android 17 cala quem recomeçou no fundo. Se foi "Forçar parada", nada volta até abrir.
- **Fim**: sai quando o treino é salvo, na parada de emergência e ao sair da conta. Um treino esquecido some da notificação depois de 90 minutos e continua salvo.

### Evolução

"Evolução", na aba Treino, mostra cada exercício ao longo do tempo (`Progress.kt` faz as contas, `ProgressScreen.kt` mostra). Conta a série mais pesada de cada treino. Peso do corpo conta repetições, prancha conta segundos e cardio conta minutos. "Agora" é o melhor dos últimos três treinos, pra um dia leve não parecer que a pessoa piorou. O servidor devolve pro celular os últimos 400 dias de treino.

### Dados no servidor

Só depois do "Aceito" na tela de montar o treino. Ficam num SQLite em `/app/data/gymmr.db`, por conta: perfil, academia, planos, treinos feitos e histórico por músculo. **São dados de saúde.** Toda consulta passa pela conta da sessão, nenhum caminho recebe o id de outra pessoa, e o dono de academia só chega nos dias de treino de quem aceitou (ver [Login e painéis](#login-e-painéis)). O log só tem caminho, status e tempo. "Apagar meus dados" apaga no celular e no servidor. Sem internet, o celular termina de apagar lá assim que ela volta, antes de mandar qualquer outra coisa.

Peso e comida pedem um "Aceito" separado (ver [Peso](#peso) e [Dieta](#dieta)). O "Apagar meus dados" vale pra tudo.

Num celular novo, entrar com a mesma conta traz tudo de volta.

O app funciona com um servidor mais antigo: o que já existe continua, e montar o treino avisa que o servidor ainda vai ser atualizado.

### Feed

A aba Feed mostra os treinos que as pessoas postaram (`social/` no app; `profile.ts`, `social.ts` e `feed.ts` no servidor, em `/v1/social`).

- **Ninguém aparece sem ligar.** O perfil nasce quando a pessoa cria um e aceita as regras. Sem perfil não dá pra ver nem ser visto. "Esconder meu perfil" tira tudo de vista e guarda; "Apagar tudo do feed" apaga e deixa os treinos.
- **Um post é um treino feito**, e só vai quando a pessoa manda. Quem monta é o servidor, a partir do treino guardado (`shown` em `social.ts`): título, dia, duração, cargas, repetições e recordes. Dor, peso do corpo, como a série foi e o que o treinador falou nunca entram. Se o título do treino tiver qualquer palavra que não seja de músculo ou treino, ele é trocado pelos músculos, porque pode falar de saúde. Corrigir o treino corrige o post.
- **Quem vê:** `FEED_AUDIENCE=everyone` (padrão) mostra pra todo mundo que tem perfil, e `mutual` só pra duas pessoas que se seguem. Trocar não mexe em dado nenhum.
- **O que não pode ser visto responde igual ao que não existe** (`gone`). O código da conta nunca sai do servidor: o app só conhece o `id` do perfil.
- **Fotos** são refeitas pixel a pixel no celular e de novo no servidor, então não levam local nem data, ficam no mesmo SQLite e só abrem com login pra quem pode ver o post.
- **Denúncia e bloqueio** valem pra post, comentário e perfil. Com 3 denúncias o post ou comentário some até o admin decidir, em Novidades > Denúncias, no app. O admin também apaga qualquer post pelo menu dele.
- **As regras** ficam em `server/src/legal/comunidade.md` e abrem em `/comunidade`. Elas têm versão própria: mudar o texto pede um novo aceite só de quem está no feed, sem fechar o app de ninguém.

Outra parte do servidor que mostre pessoas umas pras outras usa `profiles.cards(quemOlha, pessoas)`, que já tira quem não ligou, se escondeu, foi bloqueado ou tirado do feed.

### Animações

Os desenhos são do [RepDB](https://repdb.co): **Exercise data by RepDB (repdb.co)**. Esse crédito, com o link, também aparece no app e no rodapé do site.

A licença deixa usar no app e no site, redimensionar e recolorir, mas não republicar. Por isso **nenhuma imagem do RepDB, nem convertida, pode entrar no git, numa release, num print do repositório ou num artefato do CI**. O que fica aqui é só o script. Os detalhes estão em `licenses/REPDB.md`.

- O build do servidor baixa o RepDB num commit fixo e roda `server/art/animate.py`, que classifica cada pixel pela cor, reduz pra 128x128 por voto de maioria e troca pela paleta do app.
- 40 exercícios se movem pelas juntas, em 9 quadros. As juntas de cada um estão em `server/art/rigs.json`. O resto alterna as duas poses.
- O app busca em `/v1/exercises`, só com login, guarda no celular e já deixa baixado tudo que o plano usa. Sem o desenho, mostra a foto do aparelho.
- O site busca em `/desenhos/ID.png`, sem login, e o servidor só entrega ali os da lista `SHOWN`, que são os dos celulares da página.

Pra ver o resultado aqui: `python server/art/animate.py PASTA_DO_REPDB /tmp/sprites` (precisa de `numpy`, `pillow` e `scipy`). Deixa a saída fora do repositório.

## Peso

`app/.../food/Weight.kt` faz as contas e `WeightScreen.kt` mostra. Um dia sozinho balança sem ter mudado nada, então o que aparece em destaque é a **tendência**, e depois a média da semana e o dia.

- Um peso por dia, em qualquer dia, com correção e apagar. A régua começa no último peso.
- **Tendência:** reta das últimas 4 semanas, a partir de 4 pesagens em 10 dias, com a folga do lado. Se a folga é maior que a mudança, o app diz "Peso parado". O servidor faz a mesma conta (`server/food/ferramentas`), e um teste confere que os dois dão o mesmo número.
- O peso fica no celular e funciona sem internet. Só vai pro servidor depois do "Aceito", e o que ainda não foi enviado sempre ganha do que o servidor tem (`food/Pantry.kt`).
- **O que ele muda:** o `weightKg` do perfil acompanha a média da semana. A dieta, o plano do mês, a revisão de domingo e o coach recebem a média e a tendência (`server/src/weight.ts`).
- O lembrete é do celular, com dias e hora à escolha. No dia em que a pessoa já se pesou ele não toca.

## Dieta

A aba Dieta soma o dia, guarda as metas e o cardápio. Quem decide é a IA, com as skills de `server/food/`. O código busca na tabela, soma e trava o que é perigoso.

- **Primeira vez**. Anotar o peso ou aceitar guardar os dados deixa a escolha em aberto. Dá pra montar a dieta, conversar ou ir pro diário. O Plano continua disponível pra montar ou revisar depois.
- **Diário, Conversa e Plano** usam a mesma data. O Diário mostra as calorias consumidas, quanto resta da meta e o progresso de cada macro. Sem meta, mostra só o que já foi consumido.
- **Conversa**. Com **Registrar refeições no diário** ligado, dá pra pedir uma receita e depois contar o que comeu na mesma conversa. Com a opção desligada, a IA pode dar ideias e estimativas, e o servidor impede que ela mude o diário. Nesse caso, enviar uma refeição pelo Diário abre uma conversa separada.
- **Histórico**. Cada dia pode ter várias conversas. As mensagens ficam no celular, separadas por conta e por modo com ou sem números. O histórico mostra os últimos 120 dias. Dá pra reabrir ou apagar uma conversa sem perder as refeições. O app manda o contexto da conversa atual pra IA e só envia a foto junto da mensagem que a acompanha.
- **Anotar:** escrevendo, falando ou com foto. Sem IA também dá, em "Buscar alimento". Tocar numa refeição corrige as gramas.
- **Montar e revisar:** uns toques, e a IA trabalha em streaming com tool calling. Dá pra sair do app no meio. `low` em tudo, menos em montar, que é `medium`.
- **Registrei todas as refeições** indica que o dia está completo. A revisão usa apenas os dias marcados.
- **Saúde:** antes da primeira dieta o app pergunta de gravidez ou amamentação, doença, remédio e relação com comida (`Fields.Health`). O que a pessoa contar na conversa vai pro mesmo lugar.
- **Sem números:** menor de 18, gravidez, amamentação, transtorno alimentar ou quem pedir não vê caloria, meta nem peso, e o lembrete de se pesar desliga. A aba vira ideia de comida. O celular decide isso sozinho pelo perfil, sem esperar o servidor.
- **Foto:** vai reduzida e sem os dados da câmera, segue pro `VISION_MODEL` e o nosso servidor não guarda. Quem recebe pode guardar (ver [IA](#ia)).
- **Dados:** perfil, academia, peso, refeições e dieta ficam no mesmo SQLite do treino, com os mesmos cuidados, só depois do "Aceito".
- Limite por pessoa por dia no `.env`: `DAILY_MEALS` e `DAILY_DIETS`.

Os valores são da **TACO, Tabela Brasileira de Composição de Alimentos, 4ª edição, NEPA/UNICAMP, 2011**. O crédito também aparece no app. As fontes estão em `server/food/FONTES.md`.

## Perfil e academia

- `athlete/Field.kt` é a lista de tudo que o app quer saber. Cada campo tem um tipo, e dele saem a validação, o que a IA pode preencher, o controle na tela e o texto do resumo. **Pra perguntar algo novo, basta somar um campo.**
- `athlete/Profile.kt` guarda as respostas, o que é palpite e o que a pessoa pulou. Um palpite da IA nunca troca o que a pessoa disse.
- `gym/Gym.kt` é a academia, separada do perfil. "Não sei" conta como não ter.
- O cadastro são telas curtas (`onboarding/`), e quais aparecem depende das respostas (`Stage.fits`): quem nunca treinou não vê cargas, exercícios nem o jeito de treinar, e peso alvo só aparece pra quem quer mudar o seu e tem pra onde ir com saúde.
- `coach/Hunch.kt` acha no perfil o que um bom treinador puxaria: uma dor sem explicação, foco num músculo e ódio do exercício dele, muitos treinos pra quem está começando. **É o código que escolhe o próximo assunto, e a IA que conversa.** Coisas próximas viram uma pergunta só.
- Tudo fica no celular, separado por conta. Quem monta o treino aceita guardar uma parte no servidor (ver [Dados no servidor](#dados-no-servidor)). "Apagar meus dados" está no menu da conta e vale pros dois.
- Dor no peito, tontura e parecidos mostram um aviso fixo pra procurar um médico (`Alarm`, em `coach/Conversation.kt`), com ou sem IA. No boneco da dor tem um botão pra isso também, e tocar no peito já liga ele.

Pra somar um aparelho: modelo e imagem saem de `art/equipment.py`, a sombra do 3D sai de `art/shadows.mjs`, e a entrada vai em `gym/Gym.kt`. As origens estão em `licenses/EQUIPMENT.md`.

## Conversa

Cada resposta da pessoa passa por um laço (`coach/Brain.kt` e `coach/Coach.kt`):

1. A IA chama `anotar` com tudo que a mensagem contou.
2. O app confere cada valor (`Profile.take`) e devolve o que guardou, o que recusou e por quê, e o que perguntar agora. Se algo foi recusado, a IA tem uma chance de corrigir.
3. Só então ela fala, sabendo o que entrou.

- **Demora e cota:** são dois pedidos, um depois do outro. A anotação não pensa e leva um ou dois segundos. A fala pensa antes, e tudo leva uns 10. Botões, "Pular" e um "não" solto não precisam de anotação, então gastam um só.
- **Se a fala falhar,** a anotação já está guardada, e o app faz a pergunta com as palavras dele em vez de gastar outro pedido.
- **Fim:** quem decide é o app. A conversa acaba quando `plan` (em `coach/Hunch.kt`) não tem mais nada, ou quando a pessoa pede pra parar. O que faltou aparece no topo do resumo e dá pra completar ali.
- **Pergunta sem resposta:** volta uma vez, sozinha e com outras palavras. Depois fica pro resumo.
- **"Não" solto:** vale pra tudo que foi perguntado e pra mais nada.
- **Listas só crescem:** contar mais uma dor não apaga as outras. Pra trocar, a IA precisa dizer que a pessoa voltou atrás.
- O que a IA lê está todo em `coach/Briefing.kt`, em português: um prompt pra anotar e outro pra falar. Juntos, um atrapalhava o outro, e a fala saía com pedaço de JSON.
- **Cache:** tudo que é igual pra todo mundo vem primeiro, então o provedor reaproveita as regras de um pedido pro outro. Nada identifica a pessoa.

### Avaliação

`EvalTest` roda conversas inteiras com a IA de verdade. Quem responde são as pessoas de `People.kt` (fala muito, só diz "não", muda de assunto, se corrige, sente dor, nunca treinou), feitas por outro modelo, e um terceiro confere campo por campo. Gasta uns 40 pedidos por pessoa e leva alguns minutos, então só roda se pedir, com um servidor de pé. Exporta `GYMMR_SESSION_TOKEN` com o token de sessão que `POST /v1/session` devolve ao receber o `googleIdToken` da conta de teste.

```
GYMMR_SERVER=http://127.0.0.1:8787 OPENROUTER_API_KEY=... EVAL=nome EVAL_ONLY=giria ./gradlew testDebugUnitTest --tests '*EvalTest*'
```

As conversas e o `report.md` ficam em `app/build/eval/nome`. `EVAL_ONLY=giria,audio` escolhe as pessoas. O que já deu errado virou teste sem rede em `CoachTest`.

## Boneco

`body/BodyMap.kt` desenha o corpo de frente e de costas, de homem ou de mulher, com cada músculo separado. A tela só diz a cor de cada parte:

```kotlin
BodyMap(sex, tall = 380.dp, paint = { part, side -> cores[part.muscle] }, onTap = { part, side -> ... })
```

Hoje ele serve pro foco, pra dor, pro resumo e pra evolução do mês. Pra um ranking por músculo, é a mesma chamada com a cor da divisão: os 15 músculos estão em `Muscle`, e o histórico de cada um vem do servidor. Os desenhos saem de `art/body.mjs` e a licença está em `licenses/BODY-MIT.txt`.

## Identidade

- Cada tela tem uma paisagem, e o chão dela continua atrás do conteúdo. **Cor só vem das cenas.**
- Pixel só na arte: texto, logo, botões e barras são lisos.
- O atleta (`ui/Stage.kt`) é parte da paisagem, não demonstração de exercício. No treino rodando ele sai, e quem demonstra é o desenho do exercício, na mesma grade de pixels da cena.
- O logo são degraus subindo até o sol.
- Cada treino tem uma cena em pixel art (`ui/PixelScene.kt`), desenhada por código. O sol sobe conforme as séries são feitas. A dieta tem o vale, e o peso e o descanso têm a praia.
- Fonte: Mona Sans, licença OFL em `licenses/`.

## Testes

```
./gradlew recordRoborazziDebug   # roda os testes e regrava os prints em app/src/test/screenshots
cd server && bun test
```

Com `GYMMR_SERVER` e `GYMMR_SESSION_TOKEN` no ambiente, `LiveTest` no app chama a IA de verdade por esse servidor. No servidor, `live.test.ts` faz o mesmo com `AGNES_API_KEY` ou `OPENROUTER_API_KEY`. Os dois gastam da cota da conta.

Os prints usam um boneco desenhado no próprio teste (`training/Sample.kt`), nunca a arte do RepDB.

### Aceite no cadastro

O Google abre uma sessão. A conta de treino só é criada após confirmar os três campos em `/cadastro`. O painel de gestão das academias continua independente do consentimento pessoal para treinar. Quem já tem conta e precisa renovar o aceite mantém o plano e o histórico. O app recebe o código compatível `no_account` para abrir o cadastro no site.

Os documentos públicos em `/termos` e `/privacidade` vêm de `server/src/legal/*.md`. Antes da publicação, finalize as minutas e confira os dados dos fornecedores e as condições de tratamento. O servidor calcula a versão a partir dos documentos, das três declarações em `server/src/legal.ts` e do número do aviso de IA. Até uma alteração de formatação pede novo aceite após reiniciar o servidor.

A tabela `legal_version` guarda o conteúdo de cada versão. Cada registro em `consent` representa a confirmação das três declarações, com horário UTC do servidor. A retirada pelo painel suspende o acesso online ao treino e a divulgação de frequência. A exclusão da conta elimina o histórico pessoal de aceites. Dados locais e pedidos já transmitidos a fornecedores não são apagados pela retirada.

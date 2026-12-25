# gymmr

App de academia com IA, em Kotlin. A interface é nossa: Compose só com `foundation`, e o build exclui qualquer dependência de Material.

<p>
  <img src="app/src/test/screenshots/landing.png" width="200" alt="Landing">
  <img src="app/src/test/screenshots/onboarding-focus.png" width="200" alt="Escolha dos músculos no boneco">
  <img src="app/src/test/screenshots/chat.png" width="200" alt="Conversa com o treinador">
  <img src="app/src/test/screenshots/gym-swipe.png" width="200" alt="Aparelhos da academia">
</p>

## Rodar

Abre a pasta no Android Studio, ou:

```
./gradlew installDebug
```

No debug, a tela de login tem um "Pular login" pra entrar sem conta Google.

## Login com Google

Sem esta configuração, o botão avisa que falta configurar.

1. No [Google Cloud Console](https://console.cloud.google.com/apis/credentials), cria um projeto e configura a tela de consentimento.
2. Cria um ID do cliente OAuth do tipo **Android**: pacote `com.gymmr.app` e o SHA-1 que sai em `./gradlew signingReport`.
3. Cria outro do tipo **Aplicativo da Web**. É o ID deste que o app usa.
4. O ID do projeto `gymmr` já está no `gradle.properties`. Ele não é segredo. Pra usar outro, põe no `local.properties`, que não vai pro git:

```
google.webClientId=SEU_ID.apps.googleusercontent.com
```

O APK do CI é assinado com a chave do secret `SIGNING_KEYSTORE` (um keystore em base64, com alias `androiddebugkey` e senha `android`). O SHA-1 dela vai no cliente Android e aparece no log do job "Debug APK". Sem o secret o CI assina com uma chave descartável: o login Google não funciona nesse APK e não sai release.

## Notificações

**Lembrete de treino:** fica na aba Treino. É o próprio celular que agenda, sem servidor. Começa com os dias e o horário do cadastro.

**Push:** pelo Firebase Cloud Messaging. Precisa de três coisas:

1. No [console do Firebase](https://console.firebase.google.com), adiciona o Firebase ao projeto `gymmr` e registra um app Android `com.gymmr.app`. O `google-services.json` vai no secret `GOOGLE_SERVICES_JSON` do GitHub (ou em `app/`, que não vai pro git).
2. Em Configurações do projeto, Contas de serviço, gera uma chave. No servidor, `FCM_SERVICE_ACCOUNT` é o arquivo em base64 e `PUSH_SECRET` é um segredo teu (`openssl rand -hex 32`).
3. Pra mandar:

```
curl -X POST https://gymmr.vendua.com.br/push/send -H "Authorization: Bearer $PUSH_SECRET" \
  -H "Content-Type: application/json" -d '{"title":"gymmr","body":"Bora treinar"}'
```

## Releases

Cada push na `main` que mexe no app publica uma release com o APK (`v0.1.N`). Como o repositório é público, a release também é: nada de chave dentro do APK.

No celular o token do Google só é lido. Quem confere é o servidor.

## IA

O treinador do onboarding usa o Mistral 5 Flash pra conversar, o Voxtral TTS 3.1 pra falar e o Voxtral Mini Transcribe Realtime 3.1 pra ouvir. Os nomes na API estão em `coach/Mistral.kt` e em `server/src/app.ts`, que é quem manda quando tem servidor. A fala vem em streaming como texto comum, e o que a IA entendeu vem antes, numa chamada da ferramenta `anotar`. A fala traz marcas de emoção e ritmo pro Voxtral (`[emotion=curious]`), que o app tira do texto da tela e filtra por uma lista (`coach/Feeling.kt`). O raciocínio fica em `low`, o mínimo que o modelo aceita. O app chega neles de dois jeitos, configurados no `local.properties`:

```
server.url=https://api.seudominio.com
mistral.testKey=SUA_CHAVE
```

- **`server.url`** é o jeito certo. A chave da Mistral fica só no servidor.
- **`mistral.testKey`** vai direto na Mistral, e só existe no debug. Dá pra extrair a chave do APK, então ele não pode circular.
- **Sem nenhum dos dois**, o cadastro é só o das telas, sem a conversa no fim.

### Servidor

Hono e Bun, em `server/`. Guarda a chave, confere o login do Google, escolhe os modelos e limita quanto cada pessoa usa por dia. Não grava nem registra o que passa por ele.

```
cd server
cp .env.example .env    # preenche a chave da Mistral, o segredo da sessão e os e-mails liberados
docker compose up
```

Pra testar com o celular na mesma rede, usa `DEV_LOGIN=true` no `.env` (com `ALLOWED_EMAILS` vazio) e `server.url=http://IP_DO_COMPUTADOR:8787`. Pelo Docker a porta não fica publicada, então sobe com `docker compose run --rm -p 8787:8787 api`. No Dokploy, o HTTPS é do Traefik dele: adiciona o domínio no serviço `api`, porta 8787, e o `DEV_LOGIN` fica desligado. Os limites diários ficam na memória e zeram quando o servidor reinicia.

## Perfil e academia

- `athlete/Field.kt` é a lista de tudo que o app quer saber. Cada campo tem um tipo, e dele saem a validação, o que a IA pode preencher, o controle na tela e o texto do resumo. **Pra perguntar algo novo, basta somar um campo.**
- `athlete/Profile.kt` guarda as respostas, o que é palpite e o que a pessoa pulou. Um palpite da IA nunca troca o que a pessoa disse.
- `gym/Gym.kt` é a academia, separada do perfil. "Não sei" conta como não ter.
- O cadastro são telas curtas (`onboarding/`), e quais aparecem depende das respostas (`Stage.fits`): quem nunca treinou não vê cargas nem exercícios, e peso alvo só aparece pra quem quer mudar o seu e tem pra onde ir com saúde.
- `coach/Hunch.kt` acha no perfil o que um bom treinador puxaria: uma dor sem explicação, foco num músculo e ódio do exercício dele, muitos treinos pra quem está começando. **É o código que escolhe o próximo assunto, e a IA que conversa.** Coisas próximas viram uma pergunta só.
- Tudo fica no celular, separado por conta. "Apagar meus dados" está no menu da conta.
- Dor no peito, tontura e parecidos mostram um aviso fixo pra procurar um médico (`Alarm`, em `coach/Conversation.kt`), com ou sem IA. No boneco da dor tem um botão pra isso também, e tocar no peito já liga ele.

Pra somar um aparelho: modelo e imagem saem de `art/equipment.py`, a sombra do 3D sai de `art/shadows.mjs`, e a entrada vai em `gym/Gym.kt`. As origens estão em `licenses/EQUIPMENT.md`.

## Conversa

Cada resposta da pessoa passa por um laço (`coach/Brain.kt` e `coach/Coach.kt`):

1. A IA chama `anotar` com tudo que a mensagem contou.
2. O app confere cada valor (`Profile.take`) e devolve o que guardou, o que recusou e por quê, e o que perguntar agora. Se algo foi recusado, a IA tem uma chance de corrigir.
3. Só então ela fala, sabendo o que entrou.

- **Demora:** uma chamada depois da outra levaria uns 5 s até a primeira palavra. Por isso a fala começa a ser escrita junto com a anotação, contando que a pessoa respondeu o que foi perguntado e nada além. O app segura essa fala até conferir. Se a próxima pergunta é mesmo aquela, ela aparece. Se não é, vai fora sem ninguém ver, e a IA escreve outra. Botões, "Pular" e um "não" solto não precisam de anotação, então saem direto.
- **Fim:** quem decide é o app. A conversa acaba quando `plan` (em `coach/Hunch.kt`) não tem mais nada, ou quando a pessoa pede pra parar. O que faltou aparece no topo do resumo e dá pra completar ali.
- **Pergunta sem resposta:** volta uma vez, sozinha e com outras palavras. Depois fica pro resumo.
- **"Não" solto:** vale pra tudo que foi perguntado e pra mais nada.
- **Listas só crescem:** contar mais uma dor não apaga as outras. Pra trocar, a IA precisa dizer que a pessoa voltou atrás.
- O que a IA lê está todo em `coach/Briefing.kt`, em português: um prompt pra anotar e outro pra falar. Juntos, um atrapalhava o outro, e a fala saía com pedaço de JSON.
- **Cache:** os pedidos vão com `prompt_cache_key` (`gymmr-notes` e `gymmr-speech`), e tudo que é igual pra todo mundo vem primeiro. Assim a Mistral só lê as regras uma vez. A chave nunca leva nada da pessoa, e o servidor só deixa passar essas duas. Isso barateia, mas quase não muda a demora, que é o raciocínio do modelo.

### Avaliação

`EvalTest` roda conversas inteiras com a Mistral de verdade. Quem responde são as pessoas de `People.kt` (fala muito, só diz "não", muda de assunto, se corrige, sente dor, nunca treinou), feitas por outro modelo, e um terceiro confere campo por campo. Custa dinheiro e leva alguns minutos, então só roda se pedir:

```
MISTRAL_API_KEY=... EVAL=nome EVAL_TIMES=2 ./gradlew testDebugUnitTest --tests '*EvalTest*'
```

As conversas e o `report.md` ficam em `app/build/eval/nome`. `EVAL_ONLY=giria,audio` escolhe as pessoas. O que já deu errado virou teste sem rede em `CoachTest`.

## Boneco

`body/BodyMap.kt` desenha o corpo de frente e de costas, de homem ou de mulher, com cada músculo separado. A tela só diz a cor de cada parte:

```kotlin
BodyMap(sex, tall = 380.dp, paint = { part, side -> cores[part.muscle] }, onTap = { part, side -> ... })
```

Hoje ele serve pro foco, pra dor e pro resumo. Pra um ranking por músculo, é a mesma chamada com a cor da divisão: os 15 músculos estão em `Muscle`, e as cargas do cadastro em `Fields.CurrentLifts`. Os desenhos saem de `art/body.mjs` e a licença está em `licenses/BODY-MIT.txt`.

## Identidade

- Cada tela tem uma paisagem, e o chão dela continua atrás do conteúdo. **Cor só vem das cenas.**
- Pixel só na arte: texto, logo, botões e barras são lisos.
- O atleta (`ui/Stage.kt`) é parte da paisagem, não demonstração de exercício. No treino rodando fica só o cachorro.
- O logo são degraus subindo até o sol.
- Cada treino tem uma cena em pixel art (`ui/PixelScene.kt`), desenhada por código. O sol sobe conforme as séries são feitas. A dieta tem o vale e o descanso tem a praia.
- Fonte: Mona Sans, licença OFL em `licenses/`.

Treinos, cargas e refeições ainda são de exemplo e ficam em `home/Plan.kt`. Os treinos só aparecem nos testes, até existir a IA que monta o treino. A dieta ainda mostra os exemplos.

## Testes

```
./gradlew recordRoborazziDebug   # roda os testes e regrava os prints em app/src/test/screenshots
cd server && bun test
```

Com `MISTRAL_API_KEY` no ambiente, `LiveTest` também roda e chama a Mistral de verdade.

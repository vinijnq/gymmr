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

O treinador usa o Mistral 5 Flash pra conversar, o Voxtral Mini Transcribe Realtime 3.1 pra ouvir e o Fish Audio S3 Pro, pelo OpenRouter, pra falar. O texto da conversa vem em streaming, e o que a IA entendeu vem junto numa chamada da ferramenta `anotar`. A fala traz marcas entre colchetes pro S3 Pro (`[calm, warm]`, `[emphasis]mais uma[/emphasis]`), que o app tira do texto da tela e confere antes de mandar (`coach/Feeling.kt`). O raciocínio fica em `low`, o mínimo que o modelo aceita. O app chega na IA de dois jeitos, configurados no `local.properties`:

```
server.url=https://api.seudominio.com
mistral.testKey=SUA_CHAVE
```

- **`server.url`** é o jeito certo. As chaves ficam só no servidor.
- **`mistral.testKey`** vai direto na Mistral, e só existe no debug. O treinador conversa e ouve, mas não fala: a voz só existe pelo servidor. Dá pra extrair a chave do APK, então ele não pode circular.
- **Sem nenhum dos dois**, o cadastro é só o das telas, sem a conversa no fim.

### Servidor

Hono e Bun, em `server/`. Guarda as chaves, confere o login do Google, escolhe os modelos e limita quanto cada pessoa usa por dia. Não grava nem registra o que as pessoas falam ou escrevem.

```
cd server
cp .env.example .env    # preenche as chaves da Mistral e do OpenRouter, o segredo da sessão e os e-mails liberados
docker compose up
```

Pra testar com o celular na mesma rede, usa `DEV_LOGIN=true` no `.env` (com `ALLOWED_EMAILS` vazio) e `server.url=http://IP_DO_COMPUTADOR:8787`. Pelo Docker a porta não fica publicada, então sobe com `docker compose run --rm -p 8787:8787 api`. No Dokploy, o HTTPS é do Traefik dele: adiciona o domínio no serviço `api`, porta 8787, e o `DEV_LOGIN` fica desligado. Os limites diários ficam na memória e zeram quando o servidor reinicia.

### Voz

São três vozes, em `server/src/voices.ts`. A pessoa ouve e escolhe no cadastro, e troca depois em "Voz do treinador", no menu da conta.

**Banco de falas.** Tudo que dá pra saber antes (contagem, descanso, incentivo, dicas de cada exercício, as aberturas do cadastro) o servidor grava antes, nas três vozes. Os textos estão em `server/src/lines/`, e os que nascem no app ficam em `server/bank/app.json`, que sai do próprio Kotlin:

```
UPDATE_BANK=1 ./gradlew testDebugUnitTest --tests '*BankTest'
```

- Com `OPENROUTER_API_KEY` preenchida, a gravação começa sozinha quando o servidor sobe. Ela pula o que já existe, continua de onde parou, espera quando o OpenRouter pede e deixa 100 pedidos grátis por dia pra conversa.
- O andamento fica em `/voice-bank` no endereço do servidor, e no log com `voice bank:`.
- Os áudios ficam em `/app/data/voice`, no mesmo volume do push, e nunca no git.
- Mudar uma frase grava só ela de novo. `BANK_RECORD=false` para a gravação, e o que já existe continua tocando.

**Na hora.** O que a IA inventa é gerado em streaming. O áudio pronto fica guardado só no celular (até 80 MB), porque pode falar da saúde de alguém. "Apagar meus dados" apaga ele também.

**Quando o grátis acabar.** O `fish-audio/s3-pro:free` vai até 31/12/2026. Depois, `SPEECH_MODEL=fish-audio/s3-pro` faz a conversa voltar a ter voz. O que já foi gravado continua tocando sem custo. Se faltar gravar alguma coisa, `BANK_MODEL=fish-audio/s3-pro` termina o banco pagando.

## Perfil e academia

- `athlete/Field.kt` é a lista de tudo que o app quer saber. Cada campo tem um tipo, e dele saem a validação, o que a IA pode preencher, o controle na tela e o texto do resumo. **Pra perguntar algo novo, basta somar um campo.**
- `athlete/Profile.kt` guarda as respostas, o que é palpite e o que a pessoa pulou. Um palpite da IA nunca troca o que a pessoa disse.
- `gym/Gym.kt` é a academia, separada do perfil. "Não sei" conta como não ter.
- O cadastro são telas curtas (`onboarding/`), e quais aparecem depende das respostas (`Stage.fits`): quem nunca treinou não vê cargas nem exercícios, e peso alvo só aparece pra quem quer mudar o seu e tem pra onde ir com saúde.
- `coach/Hunch.kt` acha no perfil o que um bom treinador puxaria: uma dor sem explicação, foco num músculo e ódio do exercício dele, muitos treinos pra quem está começando. **É o código que escolhe o próximo assunto, e a IA que conversa.** Cada assunto aparece uma vez só, e a conversa tem até 6 respostas.
- Tudo fica no celular, separado por conta. "Apagar meus dados" está no menu da conta.
- Dor no peito, tontura e parecidos mostram um aviso fixo pra procurar um médico (`Alarm`, em `coach/Conversation.kt`), com ou sem IA. No boneco da dor tem um botão pra isso também, e tocar no peito já liga ele.

Pra somar um aparelho: modelo e imagem saem de `art/equipment.py`, a sombra do 3D sai de `art/shadows.mjs`, e a entrada vai em `gym/Gym.kt`. As origens estão em `licenses/EQUIPMENT.md`.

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

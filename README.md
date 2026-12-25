# gymmr

App de academia com IA, em Kotlin. A interface é nossa: Compose só com `foundation`, e o build exclui qualquer dependência de Material.

<p>
  <img src="app/src/test/screenshots/landing.png" width="200" alt="Landing">
  <img src="app/src/test/screenshots/today.png" width="200" alt="Hoje">
  <img src="app/src/test/screenshots/session.png" width="200" alt="Treino rodando">
  <img src="app/src/test/screenshots/food.png" width="200" alt="Dieta">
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
4. Põe no `local.properties`, que não vai pro git:

```
google.webClientId=SEU_ID.apps.googleusercontent.com
```

Ainda não existe servidor: o token do Google só é lido no celular. Quando existir, ele precisa ser verificado lá.

## Identidade

- Cada tela tem uma paisagem, e o chão dela continua atrás do conteúdo. **Cor só vem das cenas.**
- Pixel só na arte: texto, logo, botões e barras são lisos.
- O atleta (`ui/Stage.kt`) é parte da paisagem, não demonstração de exercício. No treino rodando fica só o cachorro.
- O logo são degraus subindo até o sol.
- Cada treino tem uma cena em pixel art (`ui/PixelScene.kt`), desenhada por código. O sol sobe conforme as séries são feitas. A dieta tem o vale e o descanso tem a praia.
- Fonte: Mona Sans, licença OFL em `licenses/`.

Treinos, cargas e refeições ainda são de exemplo e ficam em `home/Plan.kt`.

## Testes

```
./gradlew recordRoborazziDebug   # roda os testes e regrava os prints em app/src/test/screenshots
```

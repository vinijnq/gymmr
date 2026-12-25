package com.gymmr.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.samplePlan
import com.gymmr.app.onboarding.Stage
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks through the app on the JVM. Record the pictures with `./gradlew recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snap(name: String) =
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")

    private fun openApp(): SessionStore {
        val session = SessionStore(compose.activity)
        compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), Ai()) }
        return session
    }

    private fun openHome(day: DayOfWeek = DayOfWeek.FRIDAY) = compose.setContent {
        HomeScreen(samplePlan(day), Account("Rafa", "rafa@example.com"), onSignOut = {})
    }

    @Test
    fun landingTrainsInEveryScene() {
        compose.mainClock.autoAdvance = false
        openApp()
        compose.mainClock.advanceTimeBy(3300)
        compose.onNodeWithContentDescription("Supino reto sobe de", substring = true).assertExists()
        snap("landing")
        compose.mainClock.advanceTimeBy(14_000)
        compose.onNodeWithContentDescription("Barra fixa com peso sobe de", substring = true).assertExists()
        snap("landing-night")
        compose.mainClock.advanceTimeBy(15_800)
        compose.onNodeWithContentDescription("Agachamento livre sobe de", substring = true).assertExists()
        snap("landing-dusk")
        compose.onNodeWithText("Começar").performClick()
        compose.mainClock.advanceTimeBy(500)
        snap("landing-to-login")
        compose.mainClock.advanceTimeBy(3000)
        snap("login-dusk")
    }

    @Test
    fun startLeadsToLoginAndIsRemembered() {
        val session = openApp()
        compose.onNodeWithText("Começar").performClick()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
        assertEquals(true, session.seenLanding)
        snap("login")
    }

    @Test
    fun loginWithoutClientIdSaysWhatIsMissing() {
        val session = openApp()
        compose.onNodeWithText("Começar").performClick()
        compose.onNodeWithText("Continuar com o Google").performClick()
        compose.onNodeWithText("Falta configurar o login com Google. O passo a passo está no README.").assertIsDisplayed()
        assertNull(session.account)
    }

    @Test
    fun skipOpensHomeAndSignOutReturnsToLogin() {
        AthleteStore(compose.activity, "teste@gymmr.app").stage = Stage.Done
        openApp()
        compose.onNodeWithText("Começar").performClick()
        compose.onNodeWithText("Pular login (só no debug)").performClick()
        compose.onNodeWithText("Registrar academia").assertExists()
        compose.onNodeWithContentDescription("Conta de Teste").performClick()
        compose.onNodeWithText("Sair da conta").performClick()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
    }

    @Test
    fun todayShowsTheWholeDay() {
        openHome()
        snap("today")
        compose.onNodeWithText("Lanche às 16:00").performScrollTo()
        snap("today-end")
    }

    @Test
    fun eachWorkoutHasItsScene() {
        openHome(DayOfWeek.WEDNESDAY)
        snap("today-dusk")
    }

    @Test
    fun nightScene() {
        openHome(DayOfWeek.TUESDAY)
        snap("today-night")
    }

    @Test
    fun trainingListsTheWeek() {
        openHome()
        compose.onNodeWithText("Treino").performClick()
        compose.onNodeWithText("Tua semana").assertIsDisplayed()
        snap("training")
        compose.onNodeWithText("Perna completa").performScrollTo().performClick()
        compose.onNodeWithText("Agachamento livre").assertExists()
    }

    @Test
    fun eatingAMealLowersTheCaloriesLeft() {
        openHome()
        compose.onNodeWithText("Dieta").performClick()
        compose.onNodeWithText("1.360 kcal").assertIsDisplayed()
        snap("food")
        compose.onNodeWithText("Lanche, 16:00").performScrollTo().performClick()
        compose.onNodeWithText("940 kcal").assertExists()
    }

    @Test
    fun workoutCountsSetsUntilTheEnd() {
        openHome()
        compose.onNodeWithText("Começar treino").performScrollTo().performClick()
        snap("session")
        repeat(5) {
            compose.onNodeWithText("Concluir série").performClick()
            compose.onNodeWithText("Pular descanso").performClick()
        }
        compose.onNodeWithText("Série 2 de 4, 10 repetições").assertIsDisplayed()
        compose.onNodeWithText("Desfazer série").performClick()
        compose.onNodeWithText("Série 1 de 4, 10 repetições").assertIsDisplayed()
        compose.onNodeWithText("Concluir série").performClick()
        snap("session-rest")
        compose.onNodeWithText("Fechar").performClick()
        compose.onNodeWithText("5 de 18 séries feitas").assertExists()
        compose.onNodeWithText("Continuar treino").performScrollTo().performClick()
        repeat(13) {
            compose.onNodeWithText("Concluir série").performClick()
            if (it < 12) compose.onNodeWithText("Pular descanso").performClick()
        }
        compose.onNodeWithText("Treino feito.").assertIsDisplayed()
        snap("session-done")
        compose.onNodeWithText("Voltar pro início").performClick()
        compose.onNodeWithText("Treino feito, 18 séries.").assertExists()
    }

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi")
    fun smallPhone() {
        openApp()
        snap("small-landing")
        compose.onNodeWithText("Começar").performClick()
        snap("small-login")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi")
    fun workoutOnASmallPhone() {
        openHome()
        snap("small-today")
        compose.onNodeWithText("Começar treino").performScrollTo().performClick()
        snap("small-session")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun tinyPhoneWithLargeText() {
        openApp()
        snap("large-text-landing")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun workoutWithLargeText() {
        openHome()
        snap("large-text-today")
    }
}

package com.gymmr.app

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.DietCare
import com.gymmr.app.athlete.Eating
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.CoachHistory
import com.gymmr.app.coach.Line as Spoken
import com.gymmr.app.coach.Speaker
import com.gymmr.app.coach.WeekChat
import com.gymmr.app.food.DietScreen
import com.gymmr.app.food.FoodActions
import com.gymmr.app.food.FoodChat
import com.gymmr.app.food.FoodHistory
import com.gymmr.app.food.FoodCard
import com.gymmr.app.food.FoodServer
import com.gymmr.app.food.FoodStart
import com.gymmr.app.food.FoodTab
import com.gymmr.app.food.HealthScreen
import com.gymmr.app.food.Hitch
import com.gymmr.app.food.KeptFood
import com.gymmr.app.food.Kitchen
import com.gymmr.app.food.Line
import com.gymmr.app.food.Pantry
import com.gymmr.app.food.Question
import com.gymmr.app.food.WeighIn
import com.gymmr.app.food.WeightCard
import com.gymmr.app.food.WeightScreen
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.ReadyActions
import com.gymmr.app.home.Tab
import com.gymmr.app.home.TodayTab
import com.gymmr.app.home.TrainingTab
import com.gymmr.app.notify.TrainingInvitation
import com.gymmr.app.notify.Reminders
import com.gymmr.app.notify.Release
import com.gymmr.app.notify.UpdateNotice
import com.gymmr.app.notify.Updates
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.training.Backend
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.DoneSet
import com.gymmr.app.training.End
import com.gymmr.app.training.Advice
import com.gymmr.app.training.Dose
import com.gymmr.app.training.Exchange
import com.gymmr.app.training.Feel
import com.gymmr.app.training.Floor
import com.gymmr.app.training.Going
import com.gymmr.app.training.GymBrain
import com.gymmr.app.training.LocalSprites
import com.gymmr.app.training.MakeScreen
import com.gymmr.app.training.Memory
import com.gymmr.app.training.ProgressScreen
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Session
import com.gymmr.app.training.SessionScreen
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Today
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.training.Trouble
import com.gymmr.app.training.Turn
import com.gymmr.app.training.Week
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.painting
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks through the app on the JVM. Record the pictures with `./gradlew recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class ScreensTest {
    init {
        // Painted in turn, so that a picture taken is of what is there by then.
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snap(name: String) =
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")

    private fun openApp(signedIn: Boolean = false): SessionStore {
        val session = SessionStore(compose.activity)
        if (signedIn) {
            session.markLandingSeen()
            session.signIn(account)
        }
        compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), Ai()) }
        return session
    }

    private val account = Account("Rafa", "rafa@example.com")
    private val store by lazy { AthleteStore(compose.activity, account.email) }

    private val kitchen by lazy { Kitchen(store, null, Mutex(), CoroutineScope(Dispatchers.Unconfined)) }

    @Test
    fun trainingInvitationCanBeDeclined() {
        compose.setContent { TrainingInvitation(Sample.Athlete, Sample.book(Sample.Day), Sample.Day) }
        compose.onNodeWithText("Agora não").performClick()
        compose.onNodeWithText("Ligar lembrete").assertDoesNotExist()
        check(Reminders.Training.saved(compose.activity)?.on == false)
    }

    @Test
    fun trainingInvitationOffersOnlyTime() {
        compose.setContent { TrainingInvitation(Sample.Athlete, Sample.book(Sample.Day), Sample.Day) }
        compose.onNodeWithText("Ligar lembrete").performClick()
        compose.onNodeWithText("Horário", substring = true).assertExists()
        compose.onNodeWithText("seg").assertDoesNotExist()
        check(Reminders.Training.saved(compose.activity)?.on == true)
    }

    private fun openHome(day: LocalDate = Sample.Day, book: Book = Sample.book(day), going: Session? = null) {
        Sample.drawStandIns(compose.activity)
        val catalog = Catalog.of(compose.activity)
        val today = Today.of(book, day)!!
        store.profile = Sample.Athlete
        store.pantry = Sample.pantry(day)
        compose.setContent {
            CompositionLocalProvider(LocalSprites provides Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)) {
                val nowhere = FoodActions({}, {}, {}, {}, {})
                HomeScreen(today.workout?.scene(catalog) ?: Scene.Beach, food = { FoodTab(store, kitchen, null, day, nowhere, it) }, onCoach = {}) { tab, onFood ->
                    if (tab == Tab.Today) TodayTab(today, going, catalog, account, {}, {}, {}, {}) {
                        WeightCard(store.pantry.scale, day, {}, {})
                        FoodCard(store, day, onFood)
                    }
                    else TrainingTab(today, catalog, Sample.Athlete, Sample.Gym, ReadyActions({}, {}, {}, {}, {}, {}, {}), {})
                }
            }
        }
    }

    /** The workout of the day, with everything it takes: storage, the coach and drawings to stand in for the real ones. */
    private fun openSession(session: Session = Sample.session(workout = 0), scene: Scene = Scene.Sunset, brain: GymBrain? = null, online: Boolean = true, open: () -> Boolean = { true }) {
        Sample.drawStandIns(compose.activity)
        store.profile = Sample.Athlete
        store.gym = Sample.Gym
        store.book = Sample.book()
        store.going = Going(session)
        val sprites = Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)
        val trainer = Trainer(store, null, sprites, CoroutineScope(Dispatchers.Unconfined))
        val ai = Ai(trainer = brain)
        compose.setContent {
            CompositionLocalProvider(LocalSprites provides sprites) {
                if (store.going.session != null && open()) SessionScreen(store, trainer, ai, scene, online, onClose = {}) else Text("Fechou")
            }
        }
        compose.waitForIdle()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private val now get() = store.going.session!!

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
        compose.onNodeWithText("O login com o Google não está configurado nesta versão.").assertIsDisplayed()
        assertNull(session.account)
    }

    @Test
    fun oldTestSessionIsClearedOnStartup() {
        SessionStore(compose.activity).apply {
            signIn(Account("Teste", "teste@gymmr.app"))
            serverToken = "old-token"
        }
        val session = openApp()
        assertNull(session.account)
        assertNull(session.serverToken)
    }

    @Test
    fun updateWithoutNotificationPermissionCanBeDismissedBeforeSigningIn() {
        val app = compose.activity.application
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val next = BuildConfig.VERSION_CODE + 1
        runBlocking { assertEquals(next, Updates.check(app) { Release(next) }) }
        val session = SessionStore(compose.activity).apply { markLandingSeen() }
        compose.setContent {
            UpdateNotice(fetch = { Release(next) }) { GymmrApp(session, GoogleAuth(webClientId = ""), Ai()) }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Nova versão disponível").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Baixar").assertIsDisplayed()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
        snap("update-notice")
        compose.onNodeWithContentDescription("Dispensar atualização").performClick()
        compose.onNodeWithText("Nova versão disponível").assertDoesNotExist()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
        runBlocking { assertNull(Updates.check(app) { Release(next) }) }
    }

    @Test
    fun updateCheckedAgainOnResumeEvenAfterAnOptionalNoticeWasDismissed() {
        val app = compose.activity.application
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val next = BuildConfig.VERSION_CODE + 1
        val calls = java.util.concurrent.atomic.AtomicInteger()
        compose.setContent {
            UpdateNotice(fetch = {
                if (calls.incrementAndGet() == 1) Release(next) else Release(next + 1, next + 1)
            }) { com.gymmr.app.ui.Text("Conteúdo do app") }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Nova versão disponível").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Dispensar atualização").performClick()
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Atualização obrigatória").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Conteúdo do app").assertDoesNotExist()
        assertEquals(2, calls.get())
    }

    @Test
    fun updateRequiredSurvivesOfflineAndHidesSignIn() {
        val app = compose.activity.application
        val next = BuildConfig.VERSION_CODE + 1
        runBlocking { Updates.check(app) { Release(next, next) } }
        compose.setContent {
            UpdateNotice(fetch = { null }) { error("Blocked content must not be composed") }
        }
        compose.onNodeWithText("Atualização obrigatória").assertIsDisplayed()
        compose.onNodeWithText("Baixar atualização").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dispensar atualização").assertDoesNotExist()
    }

    @Test
    fun signOutReturnsToLogin() {
        AthleteStore(compose.activity, account.email).stage = Stage.Done
        openApp(signedIn = true)
        compose.onNodeWithText("Registrar academia").assertExists()
        compose.onNodeWithContentDescription("Conta de Rafa").performClick()
        compose.onNodeWithText("Sair da conta").performClick()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
    }

    @Test
    fun coachBubbleReturnsToTheSameTabAndAsksBeforeSendingAnything() {
        val door = object : Door {
            override val url = "http://127.0.0.1"
            override suspend fun token(): String = error("No network before consent or for emergency advice")
        }
        store.stage = Stage.Done
        store.profile = Sample.Athlete
        val session = SessionStore(compose.activity).apply { signIn(this@ScreensTest.account) }
        compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), Ai(door = door)) }
        val bubble = compose.onNodeWithContentDescription("Conversar com o treinador")
        bubble.assertIsDisplayed()
        tap("Treino")
        bubble.assertIsDisplayed()
        tap("Dieta")
        bubble.assertIsDisplayed().performClick()
        tap("Aceitar e conversar")
        compose.onNodeWithText("Treinador").assertIsDisplayed()
        snap("week-chat")
        compose.onNodeWithContentDescription("Escreva uma mensagem").performTextInput("Tô com dor no peito")
        compose.onNodeWithContentDescription("Enviar").performClick()
        compose.onNodeWithText("Fala com um médico primeiro").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Diário alimentar").assertExists()
        bubble.performClick()
        compose.onNodeWithText("Fala com um médico primeiro").assertExists()
    }

    @Test
    fun coachShowsTheCurrentWeekAndChecksInOnAMissedWorkout() {
        val door = object : Door {
            override val url = "http://127.0.0.1"
            override suspend fun token(): String = error("The check-in stays local")
        }
        store.book = Sample.book(Sample.Day.minusDays(1))
        val catalog = Catalog.of(compose.activity)
        val trainer = Trainer(store, null, Sprites(compose.activity.cacheDir, null), CoroutineScope(Dispatchers.Unconfined))
        compose.setContent { WeekChat(store, trainer, door, null, catalog, Sample.Day) {} }
        compose.onNodeWithText("Costas e bíceps de ontem", substring = true).assertIsDisplayed()
        snap("week-check-in")
    }

    /** What the coach changed is told by the plan, with the whole workout under it. */
    @Test
    fun coachShowsTheWorkoutAsItIsAfterAChange() {
        val door = object : Door {
            override val url = "http://127.0.0.1"
            override suspend fun token(): String = error("It is all here already")
        }
        store.book = Sample.book()
        val catalog = Catalog.of(compose.activity)
        store.coachHistory = CoachHistory(
            listOf(
                Spoken(Speaker.Athlete, "Mano hoje eu só tenho 50 minutos"),
                Spoken(
                    Speaker.Coach, "Tirei Panturrilha com halteres. Hoje ficou com uns 49\u00A0minutos:",
                    workout = listOf("Agachamento livre, 4 × 8 com 80\u00A0kg", "Leg press, 4 × 12 com 160\u00A0kg", "Mesa flexora, 3 × 12 com 40\u00A0kg"),
                ),
                Spoken(Speaker.Coach, "O principal de perna ficou inteiro. Se atrasar, para no leg press."),
            ),
            asked = Sample.Day.toString(),
        )
        val trainer = Trainer(store, null, Sprites(compose.activity.cacheDir, null), CoroutineScope(Dispatchers.Unconfined))
        compose.setContent { WeekChat(store, trainer, door, null, catalog, Sample.Day) {} }
        compose.onNodeWithText("Leg press, 4 × 12", substring = true).assertIsDisplayed()
        snap("week-changed")
    }

    @Test
    fun todayShowsTheWholeDay() {
        openHome(Sample.Day.minusDays(2))
        compose.onNodeWithText("Peito e tríceps").assertExists()
        compose.onNodeWithText("Supino reto com barra vai pra 62\u00A0kg").assertExists()
        compose.onNodeWithText("Começar treino").assertIsDisplayed()
        snap("today")
        compose.onNodeWithText("acima da meta de", substring = true).assertDoesNotExist()
        compose.onNodeWithText("restantes da meta de 2.100 kcal").performScrollTo()
        snap("today-end")
    }

    @Test
    fun eachWorkoutHasItsScene() {
        openHome()
        snap("today-dusk")
    }

    @Test
    fun nightScene() {
        openHome(Sample.Day.minusDays(1))
        snap("today-night")
    }

    @Test
    fun aRestDayLooksAhead() {
        openHome(Sample.Day.plusDays(1))
        compose.onNodeWithText("Hoje é descanso. Amanhã, uns 50\u00A0minutos").assertExists()
        compose.onNodeWithText("Fazer hoje mesmo").assertExists()
    }

    @Test
    fun aDayThatIsDoneSaysSo() {
        openHome(book = Sample.book(doneToday = true))
        compose.onNodeWithText("Treino feito, 15 séries em 58\u00A0minutos.").assertExists()
        compose.onNodeWithText("Começar treino").assertDoesNotExist()
        snap("today-done")
    }

    @Test
    fun trainingShowsTheMonth() {
        openHome()
        tap("Treino")
        compose.onNodeWithText("Base forte").assertIsDisplayed()
        compose.onNodeWithContentDescription("Semana 4").assertIsDisplayed()
        assertWorkoutDurationsFit()
        compose.onNodeWithText("Evolução").assertExists()
        snap("training")
        compose.onNodeWithText("Costas e bíceps").performScrollTo().performClick()
        compose.onNodeWithText("Sobe 2\u00A0kg.").assertExists()
        compose.onNodeWithText("O que evoluiu no mês 1").performScrollTo()
        compose.onNodeWithText("O percentual mostra", substring = true).performScrollTo()
        compose.onNodeWithText("+8%").assertExists()
        snap("training-review")
        compose.onNodeWithText("Exercise data by RepDB (repdb.co)").performScrollTo().assertIsDisplayed()
    }

    private fun assertWorkoutDurationsFit() {
        val summaries = compose.onAllNodesWithText("séries, uns", substring = true, useUnmergedTree = true)
        summaries.assertCountEquals(4)
        repeat(4) { index ->
            val results = mutableListOf<TextLayoutResult>()
            summaries[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
            val layout = results.single()
            assertTrue(layout.layoutInput.text.text, !layout.hasVisualOverflow)
        }
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun trainingCardsWithLargeText() {
        openHome()
        tap("Treino")
        assertWorkoutDurationsFit()
        compose.onNodeWithText("Peito e tríceps").performScrollTo()
        snap("large-text-training")
    }

    @Test
    fun theDietShowsWhatIsLeft() {
        openHome()
        tap("Dieta")
        compose.onNodeWithText("1.338 kcal").assertIsDisplayed()
        compose.onNodeWithText("73 de 160\u00A0g").assertExists()
        snap("food")
        compose.onNodeWithText("Registrei todas as refeições").performScrollTo().performClick()
        assertTrue(store.pantry.isFull(Sample.Day))
        compose.onNodeWithText("Fonte dos dados: TACO").performScrollTo().performClick()
        compose.onNodeWithText("Valores da TACO", substring = true).performScrollTo().assertIsDisplayed()
        snap("food-end")
        tap("Plano")
        compose.onNodeWithContentDescription("Foto da comida").assertDoesNotExist()
        compose.onNodeWithText("Perder gordura").assertExists()
        compose.onNodeWithText("Cardápio").performScrollTo()
        snap("food-menu")
    }

    @Test
    fun emptyDiaryAndDailyTargets() {
        openHome()
        val pantry = Sample.pantry()
        store.pantry = pantry.copy(meals = emptyList(), weights = emptyList())
        tap("Dieta")
        compose.onNodeWithText("Calorias restantes").assertIsDisplayed()
        compose.onNodeWithText("0 kcal consumidas").assertIsDisplayed()
        compose.onNodeWithText("Anotar peso").assertIsDisplayed()
        compose.onNodeWithContentDescription("Dia seguinte").assertIsNotEnabled()
        snap("food-empty")
        store.pantry = pantry.copy(goals = pantry.goals!!.copy(kcal = 762))
        compose.onNodeWithText("Meta atingida").assertExists()
        store.pantry = pantry.copy(goals = pantry.goals.copy(kcal = 700))
        compose.onNodeWithText("Acima da meta").assertExists()
        compose.onNodeWithText("62 kcal").assertExists()
        compose.onNodeWithContentDescription("Dia anterior").performClick()
        compose.onNodeWithText("Nenhuma refeição ainda").assertExists()
        compose.onNodeWithText("700 kcal").assertExists()
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun diaryWithLargeText() {
        openHome()
        tap("Dieta")
        compose.onNodeWithText("Buscar alimento").assertIsDisplayed()
        compose.onNodeWithText("Calorias restantes").assertIsDisplayed()
        snap("small-diary")
        compose.onNodeWithText("73 de 160\u00A0g").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Almoço").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aMealIsPutRightByTheGram() {
        openHome()
        tap("Dieta")
        compose.onNodeWithText("Almoço").performScrollTo().performClick()
        compose.onNodeWithText("Pode ser de 370 a 590", substring = true).assertExists()
        snap("food-meal")
        compose.onNodeWithContentDescription("Menos Frango, peito, grelhado").performClick()
        compose.onNodeWithText("450 kcal").assertExists()
        tap("Salvar")
        compose.onNodeWithText(Hitch.NoServer.text).assertExists()
        tap("Apagar refeição")
        assertEquals(listOf("r1"), store.pantry.meals.map { it.id })
        assertEquals("The server hears about it later", setOf("r2"), store.pantry.gone)
    }

    @Test
    fun nothingAboutFoodStartsWithoutAYes() {
        openHome()
        store.pantry = Pantry()
        tap("Dieta")
        compose.onNodeWithText("armazenar e usar os dados para treinar modelos", substring = true).assertExists()
        snap("food-start")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun foodConversationOnASmallPhone() {
        openHome()
        tap("Dieta")
        tap("Conversa")
        compose.onNodeWithText("Nova conversa").assertIsDisplayed()
        compose.onNodeWithContentDescription("Foto da comida").assertIsDisplayed()
        compose.onNodeWithText("Registrar refeições no diário").assertIsDisplayed().performClick()
        snap("small-food-chat")
    }

    @Test
    fun aNewConversationKeepsTheOtherDaysAndTheDiary() {
        val day = LocalDate.now()
        val yesterday = day.minusDays(1)
        val first = FoodChat("one", day.toString(), false, lines = listOf(Line("Tenho ovos", true, true), Line("Faz uma omelete.", false)))
        val second = FoodChat("two", yesterday.toString(), false, lines = listOf(Line("Comi arroz", true), Line("Anotei o arroz.", false)))
        store.foodHistory = FoodHistory(listOf(first, second))
        openHome(day)
        tap("Dieta")
        tap("Conversa")
        compose.onNodeWithText("Foto. Tenho ovos").assertExists()
        tap("Registrar refeições no diário")
        compose.onNodeWithContentDescription("Pedir uma ideia").performTextInput("E com queijo?")
        tap("Plano")
        tap("Diário")
        compose.onNodeWithText("1.338 kcal").assertExists()
        compose.onNodeWithText("E com queijo?").assertDoesNotExist()
        compose.onNodeWithContentDescription("O que você comeu?").assertIsDisplayed().performTextInput("Uma banana")
        tap("Conversa")
        compose.onNodeWithText("E com queijo?").assertExists()
        snap("food-chat")
        tap("Diário")
        compose.onNodeWithText("Uma banana").assertExists()
        tap("Conversa")
        tap("Nova conversa")
        compose.onNodeWithText("Faz uma omelete.").assertDoesNotExist()
        compose.onNodeWithText("E com queijo?").assertDoesNotExist()
        compose.onNodeWithContentDescription("Dia anterior").performClick()
        compose.onNodeWithText("Anotei o arroz.").assertExists()
        tap("Histórico")
        snap("food-history")
        tap("Tenho ovos")
        compose.onNodeWithText("E com queijo?").assertExists()
        tap("Registrar refeições no diário")
        compose.onNodeWithContentDescription("Foto da comida").performClick()
        compose.onNodeWithText("Tirar foto").assertExists()
        compose.onNodeWithText("Da galeria").assertExists()
        tap("Deixa")
        tap("Histórico")
        compose.onAllNodes(hasContentDescription("Apagar conversa"))[0].performClick()
        tap("Apagar?")
        assertEquals(listOf(second), store.foodHistory.chats)
        assertEquals(2, store.pantry.meals.size)
    }

    @Test
    fun diaryLogsForTheSelectedDayAfterAnIdeasOnlyChat() {
        val yesterday = Sample.Day.minusDays(1)
        val ideas = FoodChat("ideas", yesterday.toString(), hidden = false, ideasOnly = true, lines = listOf(Line("Uma receita?", true)))
        store.foodHistory = FoodHistory(listOf(ideas))
        openHome()
        tap("Dieta")
        compose.onNodeWithContentDescription("Dia anterior").performClick()
        tap("Conversa")
        compose.onNodeWithText("Uma receita?").assertExists()
        compose.onNodeWithContentDescription("Pedir uma ideia").performTextInput("Com queijo?")
        tap("Diário")
        compose.onNodeWithContentDescription("O que você comeu?").performTextInput("Dois ovos")
        compose.onNodeWithContentDescription("Enviar").performClick()

        // With no server connected, the exact request is available for retry.
        compose.onNodeWithText(Hitch.NoServer.text).assertExists()
        val request = kitchen.chats.current(yesterday, false).failed!!.first
        assertEquals(yesterday.toString(), request.day)
        assertEquals(false, request.ideasOnly)
        assertEquals("Dois ovos", request.messages.single().text)
        assertEquals(listOf(ideas), store.foodHistory.chats)
    }

    @Test
    fun weighingBeforeConsentStillLeadsThroughHealthAndDietChoices() {
        val day = LocalDate.now()
        val weight = WeighIn(day.toString(), 78.0)
        val web = MockWebServer()
        var question: Question? = null
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder().body(
                when (request.url.encodedPath) {
                    "/v1/food" -> Json.encodeToString(KeptFood.serializer(), KeptFood(weights = listOf(weight), goals = Sample.pantry(day).goals.takeIf { question != null }))
                    "/v1/food/talk" -> {
                        question = Json.decodeFromString(Question.serializer(), request.body!!.utf8())
                        "data: {\"step\":\"goals\"}\n\ndata: {\"step\":\"done\"}\n\n"
                    }
                    else -> "{}"
                },
            ).build()
        }
        web.start()
        try {
            val ai = Ai(server = TrainingServer(object : Door {
                override val url = web.url("").toString().trimEnd('/')
                override suspend fun token() = "token"
            }))
            store.profile = Sample.Athlete
            store.stage = Stage.Done
            val session = SessionStore(compose.activity).apply { signIn(this@ScreensTest.account) }
            compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), ai) }
            fun choose(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
            tap("Dieta")
            choose("Anotar peso de hoje")
            tap("Salvar")
            assertEquals(0, web.requestCount)
            choose("Aceitar e continuar")
            compose.onNodeWithText("Buscar alimento").assertDoesNotExist()
            snap("food-setup")
            choose("Montar dieta")
            compose.onNodeWithText("Antes da dieta").assertExists()
            listOf("Nenhuma", "Nenhum", "Tranquila").forEach { choose(it) }
            tap("Pronto")
            listOf("Perder gordura", "Só as metas", "Tenho balança").forEach { choose(it) }
            tap("Montar")
            fun saved() = AthleteStore(compose.activity, account.email).pantry
            compose.waitUntil(8_000) { saved().goals != null }
            assertEquals("build", question!!.skill)
            assertEquals("Qual é o objetivo: Perder gordura. Quer cardápio: Só as metas. Tem balança de cozinha: Tenho balança.", question.messages.single().text)
            assertEquals(listOf(weight), saved().weights)
            tap("Pronto")
            compose.onNodeWithText("Buscar alimento").assertExists()
        } finally {
            web.close()
        }
    }

    /** Not a calorie nor a kilo, on any screen. */
    @Test
    fun whoeverIsBetterOffWithoutNumbersSeesNone() {
        openHome()
        store.profile = store.profile.with(Fields.EatingField, Eating.Disorder)
        compose.onNodeWithText("Ideias de refeições").assertExists()
        tap("Dieta")
        compose.onNodeWithText("Ideias de refeições").assertIsDisplayed()
        listOf("kcal", "Peso", "kg", "Proteína").forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(0) }
        snap("food-without-numbers")
    }

    /** The way that needs no AI. */
    @Test
    fun foodIsFoundInTheTableAndWrittenDown() {
        val web = MockWebServer()
        var written = ""
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder().body(
                when (request.url.encodedPath) {
                    "/v1/food/search" -> """{"note":"","foods":[{"id":3,"name":"Arroz, tipo 1, cozido","kcal":128.3,"protein":2.5,"carbs":28.1,"fat":0.2,"sizes":[{"name":"colher de sopa cheia","grams":25},{"name":"escumadeira","grams":85}]}]}"""
                    "/v1/food/meals" -> "{}".also { written = request.body!!.utf8() }
                    "/v1/food" -> "{}"
                    else -> "{}"
                },
            ).build()
        }
        web.start()
        val server = FoodServer(Backend(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }))
        store.pantry = Pantry(agreed = true)
        val kitchen = Kitchen(store, server, Mutex(), CoroutineScope(Dispatchers.Unconfined))
        compose.setContent { HomeScreen(Scene.Sunset, food = { FoodTab(store, kitchen, null, Sample.Day, FoodActions({}, {}, {}, {}, {})) }) { _, _ -> } }
        tap("Dieta")
        compose.onNodeWithText("Registrar refeições").performScrollTo().performClick()
        assertEquals(FoodStart.Diary, AthleteStore(compose.activity, account.email).pantry.start)
        compose.onNodeWithText("Calorias consumidas").assertExists()
        compose.onNodeWithText("Definir metas").assertExists()
        snap("food-no-goals")
        compose.onNodeWithText("Buscar alimento").performClick()
        compose.onNodeWithContentDescription("Arroz, feijão, banana").performTextInput("arroz")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Arroz, tipo 1, cozido").fetchSemanticsNodes().isNotEmpty() }
        tap("Arroz, tipo 1, cozido")
        tap("escumadeira")
        tap("Almoço")
        snap("food-search")
        compose.onNodeWithText("Anotar 109 kcal").performScrollTo().performClick()
        compose.waitUntil(5_000) { written.isNotEmpty() && compose.onAllNodesWithText("Anotar 109 kcal").fetchSemanticsNodes().isEmpty() }
        assertTrue(written, """"day":"2026-03-11","name":"Almoço","items":[{"id":3,"grams":85.0""" in written)
        web.close()
    }

    @Test
    fun numbersGoAndComeBackWithATap() {
        openHome()
        store.pantry = Sample.pantry().copy(agreed = false).turn(false)
        tap("Dieta")
        compose.onAllNodesWithText("kg", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Quero ver os números de novo").performScrollTo().performClick()
        compose.onNodeWithText("−0,5\u00A0kg por semana").assertExists()
    }

    private fun openWeight(pantry: Pantry = Sample.pantry()) {
        store.profile = Sample.Athlete
        store.pantry = pantry
        compose.setContent { WeightScreen(store, kitchen, Sample.Day) {} }
    }

    @Test
    fun theTrendComesFirst() {
        openWeight()
        compose.onNodeWithText("−0,5\u00A0kg por semana").assertIsDisplayed()
        compose.onNodeWithText("78,2\u00A0kg").assertExists()
        snap("weight")
        compose.onNodeWithText("Lembrete de se pesar").performScrollTo()
        snap("weight-end")
    }

    @Test
    fun aWeighInIsANudgeAndATap() {
        openWeight(Sample.pantry().let { it.copy(weights = it.weights.dropLast(1)) })
        tap("Anotar peso de hoje")
        snap("weight-sheet")
        compose.onNodeWithContentDescription("Aumentar Peso").performClick()
        compose.waitForIdle()
        tap("Salvar")
        assertEquals("From the last one, which was 78.1", 78.2, store.pantry.scale.on(Sample.Day)!!, 0.0)
        assertEquals(78.0, store.profile[Fields.Weight]!!, 0.0)
        tap("Editar peso de hoje")
        tap("Apagar")
        assertNull(store.pantry.scale.on(Sample.Day))
        assertEquals(mapOf("2026-03-11" to null), store.pantry.unsent)
    }

    @Test
    fun theFirstWeighInExplainsItself() {
        openWeight(Pantry())
        compose.onNodeWithText("Registre as pesagens para acompanhar a média semanal", substring = true).assertIsDisplayed()
        snap("weight-start")
    }

    @Test
    fun healthIsAskedBeforeTheFirstDiet() {
        store.profile = Sample.Athlete
        var done = false
        compose.setContent { HealthScreen(store, {}) { done = true } }
        compose.onNodeWithText("Está grávida ou amamentando?").assertDoesNotExist()
        compose.onNodeWithText("Pronto").assertIsNotEnabled()
        compose.onNodeWithText("Diabetes").performScrollTo().performClick()
        compose.onNodeWithText("Nenhum").performScrollTo().performClick()
        compose.onNodeWithText("Tranquila").performScrollTo().performClick()
        compose.onNodeWithText("Pronto").assertIsNotEnabled()
        compose.onNodeWithText("Sim, liberou").performScrollTo().performClick()
        snap("food-health")
        tap("Pronto")
        assertTrue(done && store.profile.healthTold && store.pantry.answered)
        assertEquals(DietCare.Cleared, store.profile[Fields.DietCleared])
    }

    @Test
    fun theDietIsMadeOutOfAFewTaps() {
        val web = MockWebServer()
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder().body(
                when (request.url.encodedPath) {
                    "/v1/food" -> Json.encodeToString(KeptFood.serializer(), Sample.pantry().let { KeptFood(goals = it.goals, menu = it.menu) })
                    "/v1/food/talk" -> listOf(
                        """{"step":"doing","text":"estimar_gasto"}""", """{"step":"goals"}""", """{"step":"menu"}""",
                        """{"step":"text","text":"Fechei em 2.100 kcal, com proteína alta pra segurar a força. Daqui a três semanas a gente olha de novo."}""", """{"step":"done"}""",
                    ).joinToString("") { "data: $it\n\n" }
                    else -> "{}"
                },
            ).build()
        }
        web.start()
        val server = FoodServer(Backend(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }))
        store.profile = Sample.Athlete
        store.pantry = Pantry(agreed = true)
        val kitchen = Kitchen(store, server, Mutex(), CoroutineScope(Dispatchers.Unconfined))
        compose.setContent { DietScreen(store, kitchen, null, building = true, Sample.Day) {} }
        tap("Perder gordura")
        snap("diet-ask")
        tap("Montar")
        compose.waitUntil(8_000) { compose.onAllNodesWithText("Plano alimentar").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Fechei em 2.100 kcal", substring = true).assertExists()
        compose.onNodeWithText("Qual é o objetivo: Perder gordura.", substring = true).assertDoesNotExist()
        snap("diet")
        web.close()
    }

    @Test
    fun aWorkoutFromTheFirstSetToTheLast() {
        openSession()
        compose.onNodeWithText("Série 1 de 4").assertIsDisplayed()
        snap("session")
        compose.onNodeWithContentDescription("Mais carga").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Menos repetições").performSemanticsAction(SemanticsActions.OnClick)
        tap("Pesado")
        assertEquals(DoneSet(64.0, 7, Feel.Hard), now.blocks[0].done.single())
        compose.onNodeWithText("Descansa").assertIsDisplayed()
        snap("session-rest")
        tap("+30 s")
        tap("Continuar treino")
        compose.onNodeWithText("Série 2 de 4").assertIsDisplayed()
        tap("Desfazer série")
        compose.onNodeWithText("Série 1 de 4").assertIsDisplayed()
        repeat(now.totalSets) {
            tap("Na medida")
            if (!now.finished) tap("Continuar treino")
        }
        compose.onNodeWithText("Treino feito.").assertIsDisplayed()
        snap("session-done")
        tap("Salvar treino")
        compose.onNodeWithText("Fechou").assertExists()
        assertEquals(End.Done, store.book.logs.last().end)
        assertEquals(1, store.book.unsent.size)
    }

    @Test
    fun aWorkoutThatIsOverTakesOneMore() {
        val over = Sample.session().let { all -> (1..all.totalSets).fold(all) { now, _ -> now.complete(now.current!!.kg, now.current!!.reps, Feel.Good, 0) } }
        openSession(over, Scene.Dusk, object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit): String {
                floor.apply(floor.changer.add(floor.session, "leg-extension", Turn.Last, 3, 12, 35.0))
                return "Botei a extensora, três séries de 12 com 35 quilos."
            }
        })
        compose.onNodeWithText("Treino feito.").assertIsDisplayed()
        snap("session-one-more")
        tap("Adicionar exercício")
        compose.onNodeWithText("Série 1 de 3").assertIsDisplayed()
        snap("session-extra")
        tap("Desfazer")
        compose.onNodeWithText("Treino feito.").assertIsDisplayed()
    }

    private fun openProgress(book: Book) {
        Sample.drawStandIns(compose.activity)
        compose.setContent {
            CompositionLocalProvider(LocalSprites provides Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)) {
                ProgressScreen(book, Catalog.of(compose.activity), Sample.Day) {}
            }
        }
    }

    @Test
    fun everyExerciseShowsHowItWentUpMonthByMonth() {
        openProgress(Sample.history())
        compose.onNodeWithText("Supino reto com barra foi o que mais subiu: +14\u00A0kg desde 17 de nov.").assertIsDisplayed()
        snap("progress")
        tap("Supino reto com barra")
        compose.onNodeWithText("+14\u00A0kg desde 17 de nov.").assertIsDisplayed()
        snap("progress-exercise")
        compose.onNodeWithText("Mês a mês").performScrollTo()
        compose.onNodeWithText("Novembro de 2025").assertExists()
        compose.onNodeWithText("Cada treino").performScrollTo()
        compose.onNodeWithText("Ver mais").performScrollTo()
        snap("progress-months")
        compose.onNodeWithContentDescription("Voltar").performScrollTo().performClick()
        compose.onNodeWithText("Evolução").assertExists()
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun progressOnASmallPhoneWithLargeText() {
        openProgress(Sample.history())
        compose.onNodeWithText("Flexão", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Mês a mês").performScrollTo().assertIsDisplayed()
        snap("large-text-progress")
    }

    @Test
    fun withLittleTrainingItSaysWhatIsMissing() {
        openProgress(Book())
        compose.onNodeWithText("Depois do primeiro treino", substring = true).assertIsDisplayed()
        snap("progress-empty")
    }

    @Test
    fun oneTimeIsNothingToCompareWith() {
        openProgress(Sample.history().let { it.copy(logs = it.logs.takeLast(1)) })
        compose.onNodeWithText("Cargas iniciais salvas", substring = true).assertIsDisplayed()
        tap("Agachamento livre")
        compose.onNodeWithText("Feito uma vez, 9 de mar.", substring = true).assertIsDisplayed()
        snap("progress-once")
    }

    @Test
    fun quickButtonsChangeTheWorkoutWithoutAnInternet() {
        openSession(online = false)
        compose.onNodeWithText("Sem internet. O treino continua salvo neste celular.").assertIsDisplayed()
        tap("Carga leve: 55\u00A0kg")
        assertEquals(55.0, now.current!!.kg, 0.0)
        snap("session-changed")
        compose.onNodeWithText("Supino reto com barra: 62\u00A0kg → 55\u00A0kg").assertIsDisplayed()
        tap("Desfazer")
        assertEquals(62.0, now.current!!.kg, 0.0)
        compose.onNodeWithContentDescription("Fechar").performClick()
        tap("Aparelho ocupado")
        assertEquals("db-bench-press", now.current!!.id)
    }

    private fun press(button: String, times: Int = 1) = repeat(times) { compose.onNodeWithContentDescription(button).performClick() }

    @Test
    fun whatIsSetByHandShowsThePlanStaysAndIsAskedAbout() {
        openSession(brain = object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit) = "Boa."
        })
        compose.onNodeWithText("Plano", substring = true).assertDoesNotExist()
        press("Mais carga")
        press("Mais repetições", 2)
        compose.onNodeWithText("Plano: 62\u00A0kg").assertIsDisplayed()
        compose.onNodeWithText("Plano: 8").assertIsDisplayed()
        snap("session-off-plan")
        tap("Plano: 8")
        assertEquals(Dose(64.0, 8), now.current!!.dose)
        compose.onNodeWithText("Plano: 8").assertDoesNotExist()
        press("Mais repetições", 2)
        tap("Na medida")

        compose.onNodeWithText("10 repetições").assertIsDisplayed()
        compose.onNodeWithText("Plano: 8 com 62\u00A0kg").assertIsDisplayed()
        compose.onNodeWithText("Por que mudou pra 10 com 64\u00A0kg?").assertIsDisplayed()
        compose.onNodeWithText("Continuar treino").assertIsDisplayed()
        compose.onNodeWithContentDescription("Outro motivo").assertIsDisplayed()
        snap("session-why")
        tap("Tava leve")
        compose.onNodeWithText("Anotado", substring = true).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Aparelho ocupado").assertIsDisplayed()
        tap("Continuar treino")
        compose.onNodeWithText("Série 2 de 4").assertIsDisplayed()
        assertEquals("Both stay", Dose(64.0, 10), now.current!!.dose)
        tap("Na medida")
        compose.onNodeWithText("Por que", substring = true).assertDoesNotExist()
        tap("Plano: 8 com 62\u00A0kg")
        assertEquals("All of it at once", Dose(62.0, 8), now.current!!.dose)
    }

    @Test
    fun anEasySetGetsASuggestionForTheNextOne() {
        val answers = ArrayDeque(listOf(Advice(Dose(66.0, 8), "Você fez as oito sobrando, dá pra subir um passo."), Advice(Dose(66.0, 8), "Você fechou todas. Pesar no fim é o certo.")))
        openSession(brain = object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit) = "Boa."
            override suspend fun next(floor: Floor, feel: Feel) = answers.removeFirst()
        })
        tap("Fácil")
        compose.onNodeWithText("Você fez as oito sobrando", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Continuar treino").assertIsDisplayed()
        snap("session-next")
        tap("Usar 66\u00A0kg")
        assertEquals(66.0, now.current!!.kg, 0.0)
        compose.onNodeWithText("Plano: 62\u00A0kg").assertIsDisplayed()
        tap("Desfazer")
        assertEquals(62.0, now.current!!.kg, 0.0)
        compose.onNodeWithContentDescription("Fechar").performClick()
        compose.onNodeWithText("Aparelho ocupado").assertIsDisplayed()
        tap("Continuar treino")
        press("Mais carga", 2)
        tap("Pesado")
        compose.onNodeWithText("Mantém 8 com 66\u00A0kg").assertIsDisplayed()
        compose.onNodeWithText("Por que mudou", substring = true).assertDoesNotExist()
        snap("session-next-keep")
    }

    @Test
    fun theReasonIsThereAtTheEnd() {
        val changed = Sample.session().adjust(84.0, 10).complete(84.0, 10, Feel.Good, 0).let { it.answered(it.question!!.key, "tava leve") }
        openSession((1..<changed.totalSets).fold(changed) { now, _ -> now.complete(now.current!!.kg, now.current!!.reps, Feel.Good, 0) }, Scene.Dusk)
        compose.onNodeWithText("Agachamento livre: 8 com 80\u00A0kg → 10 com 84\u00A0kg (ajuste manual. Motivo: tava leve)").performScrollTo().assertIsDisplayed()
        tap("Salvar treino")
        assertTrue(store.book.logs.last().changes.single().endsWith("Motivo: tava leve)"))
    }

    @Test
    fun aQuestionCanBeLeftAlone() {
        openSession()
        press("Menos carga")
        tap("Na medida")
        compose.onNodeWithText("Senti dor").performScrollTo().performClick()
        compose.onNodeWithText("Onde sente dor?").assertIsDisplayed()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        press("Não responder")
        compose.onNodeWithText("Por que", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Aparelho ocupado").assertIsDisplayed()
        compose.onNodeWithText("Descansa").assertIsDisplayed()
    }

    @Test
    fun painAsksWhereAndTakesOutWhatForcesIt() {
        openSession()
        tap("Tá doendo")
        snap("session-pain")
        tap("Ombro")
        assertEquals("Ombro", now.pains.single().place)
        assertTrue(now.changes.size > 1)
    }

    @Test
    fun chestPainStopsEverything() {
        val calls = mutableListOf<String>()
        openSession(brain = object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit): String? = null.also { calls += said }
        })
        compose.onNodeWithContentDescription("Fala com o coach").performTextInput("tô com dor no peito")
        compose.onNodeWithContentDescription("Enviar").performClick()
        compose.onNodeWithText("Pare e sente-se").assertIsDisplayed()
        assertEquals("Nobody waits for the AI with this", emptyList<String>(), calls)
        assertEquals(Clearance.NeedsDoctor, store.profile[Fields.Clear])
        snap("session-stopped")
        tap("Toquei sem querer, tô bem")
        assertNull(store.profile[Fields.Clear])
        compose.onNodeWithText("Série 1 de 4").assertIsDisplayed()
    }

    @Test
    fun theCoachChangesTheWorkoutAndSaysWhat() {
        openSession(Sample.session(), Scene.Dusk, object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit): String {
                floor.apply(floor.changer.load(floor.session, "squat", 72.0))
                floor.apply(floor.changer.rest(floor.session, 180))
                return "[confident] Baixei pra 72 quilos e te dei mais descanso. Faz a descida devagar."
            }
        })
        compose.onNodeWithContentDescription("Fala com o coach").performTextInput("tem como diminuir a carga?")
        compose.onNodeWithContentDescription("Enviar").performClick()
        snap("session-coach")
        compose.onNodeWithText("Agachamento livre: 80\u00A0kg → 72\u00A0kg").assertIsDisplayed()
        assertEquals(72.0, now.current!!.kg, 0.0)
        tap("Desfazer")
        assertEquals("Everything it did at once is undone at once", listOf(80.0, 150.0), now.current!!.let { listOf(it.kg, it.rest.toDouble()) })
    }

    @Test
    fun theCoachRemembersAfterTheScreenIsClosed() {
        val known = mutableListOf<List<Exchange>>()
        val brain = object : GymBrain {
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit) = "Hora de voltar.".also { known += before }
        }
        store.memory = Memory("another workout", listOf(Exchange("oi", "oi")))
        var open by mutableStateOf(true)
        openSession(brain = brain) { open }
        fun write(text: String) {
            compose.onNodeWithContentDescription("Fala com o coach").performTextInput(text)
            compose.onNodeWithContentDescription("Enviar").performClick()
            compose.waitForIdle()
        }
        write("meu ombro é meio chato")
        open = false
        compose.onNodeWithText("Fechou").assertExists()
        open = true
        write("e agora?")
        assertEquals(listOf(emptyList(), listOf(Exchange("meu ombro é meio chato", "Hora de voltar."))), known)
    }

    @Test
    fun theWholeWorkoutIsOneTapAway() {
        openSession(Sample.session(), Scene.Dusk)
        compose.onNodeWithText("1 de 4").performClick()
        snap("session-list")
        compose.onNodeWithText("Exercise data by RepDB (repdb.co)").assertExists()
        compose.onNodeWithText("Mesa flexora").performClick()
        assertEquals("leg-curl", now.current!!.id)
    }

    @Test
    fun cardioHasAClockOfItsOwn() {
        openSession(Sample.session(workout = 1).let { it.first(it.find("stationary-bike")!!) }, Scene.Night)
        compose.onNodeWithText("Bicicleta ergométrica").assertIsDisplayed()
        snap("session-cardio")
        compose.onNodeWithContentDescription("Mais minutos").performClick()
        tap("Começar")
        compose.onNodeWithText("Faltam").assertIsDisplayed()
        // Off the bike right away: what counts is the time on it, and not the ten minutes there were.
        tap(Feel.Good.label)
        assertEquals(listOf(1), now.blocks.first { it.id == "stationary-bike" }.done.map { it.reps })
    }

    @Test
    fun withoutADrawingThereIsThePictureOfTheEquipment() {
        openSession()
        File(compose.activity.noBackupFilesDir, "exercises").deleteRecursively()
        compose.onNodeWithText("Série 1 de 4").assertIsDisplayed()
    }

    private fun openMaking(server: TrainingServer?) = Trainer(store, server, Sprites(File("none"), null), CoroutineScope(Dispatchers.Unconfined)).also { trainer ->
        store.profile = Sample.Athlete.with(Fields.Injuries, listOf("Ombro direito, dói no treino")).with(Fields.Priority, listOf(Muscle.Back))
        store.gym = Sample.Gym
        val sprites = Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)
        compose.setContent { CompositionLocalProvider(LocalSprites provides sprites) { MakeScreen(store, trainer, {}, {}) } }
    }

    @Test
    fun aPlanIsOnlyMadeAfterAYes() {
        openMaking(null)
        compose.onNodeWithText("Para gerar e ajustar o plano", substring = true).assertExists()
        assertEquals(false, store.book.agreed)
        snap("make")
        tap("Aceitar e montar treino")
        compose.onNodeWithText(Trouble.NoServer.text).assertIsDisplayed()
    }

    /** A server that gets this far and then keeps the line open. */
    private fun making(name: String, last: String, vararg steps: String) {
        val web = MockWebServer()
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder().apply {
                if (request.url.encodedPath.endsWith("month")) {
                    body(steps.joinToString("") { "data: $it\n\n" } + ": wait\n\n".repeat(900)).throttleBody(1_200, 1, TimeUnit.SECONDS)
                } else body("{}")
            }.build()
        }
        web.start()
        Sample.drawStandIns(compose.activity)
        openMaking(TrainingServer(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }))
        tap("Aceitar e montar treino")
        compose.waitUntil(8_000) { compose.onAllNodesWithText(last, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_500)
        snap(name)
        web.close()
    }

    @Test
    fun whileTheAiThinksTheScreenSaysAboutWhat() {
        making("making-thinking", "Avaliando: Puxada na frente", """{"step":"thinking"}""", """{"step":"considering","text":"squat"}""", """{"step":"considering","text":"lat-pulldown"}""")
        compose.onNodeWithText("4 treinos por semana, 60\u00A0minutos cada").assertExists()
        compose.onNodeWithText("Excluídos por dor ou preferência", substring = true).assertExists()
    }

    @Test
    fun theMonthShowsUpWeekByWeek() = making(
        "making", "Subir onde sobrou",
        """{"step":"month","text":"Base forte: peito e perna duas vezes"}""",
        """{"step":"week","week":1,"text":"Achar as cargas","exercises":["bench-press","incline-db-press","lat-pulldown","barbell-row","squat","leg-press","leg-curl"]}""",
        """{"step":"week","week":2,"text":"Subir onde sobrou","exercises":["bench-press","incline-db-press","lat-pulldown","barbell-row","squat","leg-press","leg-curl"]}""",
    )

    @Test
    fun aDoctorComesFirst() {
        openMaking(null)
        store.profile = store.profile.with(Fields.Clear, Clearance.NeedsDoctor)
        compose.onNodeWithText("Antes de treinar").assertIsDisplayed()
        tap("Tenho liberação médica")
        compose.onNodeWithText("Aceitar e montar treino").assertIsDisplayed()
    }

    @Test
    fun weekZeroHasMeasurementsEvenWhenThereAreNoWorkoutsLeft() {
        val month = Sample.month()
        val sunday = LocalDate.parse(month.start).minusDays(1)
        val zero = Week(0, sunday.minusDays(6).toString(), "Adaptação e medidas", workouts = emptyList())
        openHome(sunday, Book(months = listOf(month.copy(number = 1, adaptation = zero))))
        store.pantry = Pantry()
        compose.onNodeWithText("Semana 0").assertIsDisplayed()
        snap("week-zero")
        compose.onNodeWithText("A Semana 1 começa na segunda, 2 de mar", substring = true).assertExists()
        compose.onNodeWithText("Anotar peso de hoje").assertExists()
        compose.onNodeWithText("Fazer hoje mesmo").assertDoesNotExist()
        tap("Treino")
        compose.onNodeWithText("Conferir minhas medidas").assertExists()
        compose.onNodeWithContentDescription("Semana 1").performClick()
        compose.onNodeWithText("Achar as cargas").assertExists()
        compose.onNodeWithText("Fazer esse agora").assertDoesNotExist()
    }

    /** From the home to a saved workout, through the real app and its own storage. */
    @Test
    fun theAppOpensOnTheWorkoutOfToday() {
        val today = LocalDate.now()
        // The plan ends on Friday, so on a weekend that one is left to do.
        val book = Sample.book(minOf(today, today.with(DayOfWeek.FRIDAY)))
        AthleteStore(compose.activity, account.email).let {
            it.stage = Stage.Done
            it.profile = Sample.Athlete
            it.gym = Sample.Gym
            it.book = book
            it.noticed = NOTICE
        }
        openApp(signedIn = true)
        compose.onNodeWithText(Today.of(book, today)!!.workout!!.title).assertExists()
        compose.onNode(hasText("Começar treino") or hasText("Fazer hoje mesmo")).performScrollTo().performClick()
        compose.onNodeWithText("Série 1 de 4").assertExists()
        tap("Fácil")
        compose.onNodeWithContentDescription("Voltar pro início, o treino fica salvo").performClick()
        compose.onNodeWithText("Continuar treino").assertExists()
        assertEquals(1, AthleteStore(compose.activity, account.email).going.session!!.doneSets)
    }

    /** Whoever said yes when the data went somewhere else is told before anything else, and loses nothing by saying no. */
    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi")
    fun whoSaidYesToTheOldNoticeSeesTheNewOne() {
        fun kept() = AthleteStore(compose.activity, account.email)
        val book = Sample.book(LocalDate.now().with(DayOfWeek.MONDAY)).copy(told = "{}")
        kept().let {
            it.stage = Stage.Done
            it.profile = Sample.Athlete
            it.gym = Sample.Gym
            it.book = book
            it.conversation = it.conversation.copy(accepted = true)
        }
        openApp(signedIn = true)
        compose.onNodeWithText("Muse Ember", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Aceitar mudanças").assertIsDisplayed()
        snap("small-changed-notice")
        tap("Agora não")
        compose.onNodeWithText("Mudanças no uso da IA").assertDoesNotExist()
        kept().let {
            assertEquals(book.copy(agreed = false), it.book)
            assertEquals(false, it.conversation.accepted)
            assertEquals(0, it.noticed)
            it.eraseEverything()
            assertTrue("The server still has it", it.erasing)
        }
    }

    @Test
    fun aYesToTheNewNoticeIsAskedOnlyOnce() {
        AthleteStore(compose.activity, account.email).let {
            it.stage = Stage.Done
            it.profile = Sample.Athlete
            it.book = Sample.book()
        }
        openApp(signedIn = true)
        tap("Aceitar mudanças")
        compose.onNodeWithText("Mudanças no uso da IA").assertDoesNotExist()
        AthleteStore(compose.activity, account.email).let {
            assertTrue(it.book.agreed)
            assertEquals(false, it.outdated)
            assertEquals(NOTICE, it.athlete().notice)
        }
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
        compose.onNodeWithText("Começar treino").assertIsDisplayed()
        snap("small-today")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi")
    fun trainingOnASmallPhone() {
        openSession()
        compose.onNodeWithText("Na medida").assertIsDisplayed()
        compose.onNodeWithContentDescription("Falar com o coach").assertDoesNotExist()
        snap("small-session")
        press("Menos carga", 2)
        press("Mais repetições", 3)
        tap("Na medida")
        compose.onNodeWithText("Continuar treino").assertIsDisplayed()
        compose.onNodeWithText("Prefiro mais repetições").assertIsDisplayed()
        snap("small-session-why")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun trainingWithLargeText() {
        openSession()
        compose.onNodeWithText("Na medida").performScrollTo().assertIsDisplayed()
        snap("large-text-session")
        compose.onNodeWithContentDescription("Mais carga").performScrollTo()
        press("Mais carga", 3)
        press("Mais repetições", 4)
        snap("large-text-session-off-plan")
        compose.onNodeWithText("Na medida").performScrollTo().performClick()
        compose.onNodeWithText("Plano: 8 com 62\u00A0kg").performScrollTo().assertIsDisplayed()
        snap("large-text-session-rest")
        compose.onNodeWithText("Por que mudou", substring = true).performScrollTo()
        compose.onNode(isRoot()).performTouchInput { swipeUp() }
        compose.onNodeWithText("Tava leve").assertIsDisplayed()
        snap("large-text-session-why")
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

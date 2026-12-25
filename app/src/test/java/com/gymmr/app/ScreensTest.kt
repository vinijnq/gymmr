package com.gymmr.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.Door
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.ReadyActions
import com.gymmr.app.home.Tab
import com.gymmr.app.home.TodayTab
import com.gymmr.app.home.TrainingTab
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.DoneSet
import com.gymmr.app.training.End
import com.gymmr.app.training.Exchange
import com.gymmr.app.training.Feel
import com.gymmr.app.training.Floor
import com.gymmr.app.training.Going
import com.gymmr.app.training.GymBrain
import com.gymmr.app.training.LocalSprites
import com.gymmr.app.training.MakeScreen
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Session
import com.gymmr.app.training.SessionScreen
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Today
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.training.Trouble
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

    private val account = Account("Rafa", "rafa@example.com")
    private val store by lazy { AthleteStore(compose.activity, account.email) }

    private fun openHome(day: LocalDate = Sample.Day, book: Book = Sample.book(day), going: Session? = null) {
        Sample.drawStandIns(compose.activity)
        val catalog = Catalog.of(compose.activity)
        val today = Today.of(book, day)!!
        compose.setContent {
            CompositionLocalProvider(LocalSprites provides Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)) {
                HomeScreen(today.workout.scene(catalog)) { tab, eaten, onFood ->
                    if (tab == Tab.Today) TodayTab(today, going, catalog, eaten, account, {}, {}, onFood, {}, {})
                    else TrainingTab(today, catalog, Sample.Athlete, Sample.Gym, ReadyActions({}, {}, {}, {}, {}, {}, {}), {})
                }
            }
        }
    }

    /** The workout of the day, with everything it takes: storage, the coach and drawings to stand in for the real ones. */
    private fun openSession(session: Session = Sample.session(workout = 0), scene: Scene = Scene.Sunset, brain: GymBrain? = null, online: Boolean = true) {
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
                if (store.going.session != null) SessionScreen(store, trainer, ai, scene, online, onClose = {}) else Text("Fechou")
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
        openHome(Sample.Day.minusDays(2))
        compose.onNodeWithText("Peito e tríceps").assertExists()
        compose.onNodeWithText("Supino reto com barra vai pra 62\u00A0kg").assertExists()
        snap("today")
        compose.onNodeWithText("Lanche às 16:00").performScrollTo()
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
        snap("training")
        compose.onNodeWithText("Costas e bíceps").performScrollTo().performClick()
        compose.onNodeWithText("Sobe 2\u00A0kg.").assertExists()
        compose.onNodeWithText("O que evoluiu no mês 1").performScrollTo()
        compose.onNodeWithText("A porcentagem é quanto", substring = true).performScrollTo()
        compose.onNodeWithText("+8%").assertExists()
        snap("training-review")
        compose.onNodeWithText("Exercise data by RepDB (repdb.co)").performScrollTo().assertIsDisplayed()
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
        tap("Bora, já descansei")
        compose.onNodeWithText("Série 2 de 4").assertIsDisplayed()
        tap("Desfazer série")
        compose.onNodeWithText("Série 1 de 4").assertIsDisplayed()
        repeat(now.totalSets) {
            tap("Na medida")
            if (!now.finished) tap("Bora, já descansei")
        }
        compose.onNodeWithText("Treino feito.").assertIsDisplayed()
        snap("session-done")
        tap("Salvar treino")
        compose.onNodeWithText("Fechou").assertExists()
        assertEquals(End.Done, store.book.logs.last().end)
        assertEquals(1, store.book.unsent.size)
    }

    @Test
    fun quickButtonsChangeTheWorkoutWithoutAnInternet() {
        openSession(online = false)
        compose.onNodeWithText("Sem internet. Segue o treino, tá tudo salvo aqui.").assertIsDisplayed()
        tap("Tá pesado")
        assertEquals(55.0, now.current!!.kg, 0.0)
        snap("session-changed")
        compose.onNodeWithText("Supino reto com barra: 62\u00A0kg → 55\u00A0kg").assertIsDisplayed()
        tap("Desfazer")
        assertEquals(62.0, now.current!!.kg, 0.0)
        compose.onNodeWithContentDescription("Fechar").performClick()
        tap("Aparelho ocupado")
        assertEquals("db-bench-press", now.current!!.id)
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
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSay: (String) -> Unit): String? = null.also { calls += said }
        })
        compose.onNodeWithContentDescription("Fala com o coach").performTextInput("tô com dor no peito")
        compose.onNodeWithContentDescription("Enviar").performClick()
        compose.onNodeWithText("Para e senta um pouco").assertIsDisplayed()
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
            override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSay: (String) -> Unit): String {
                floor.apply(floor.changer.load(floor.session, "squat", 72.0))
                floor.apply(floor.changer.rest(floor.session, 180))
                return "[emotion=confident]Baixei pra 72 quilos e te dei mais descanso. Faz a descida devagar."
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
    fun theWholeWorkoutIsOneTapAway() {
        openSession(Sample.session(), Scene.Dusk)
        compose.onNodeWithText("1 de 4").performClick()
        snap("session-list")
        compose.onNodeWithText("Exercise data by RepDB (repdb.co)").assertExists()
        compose.onNodeWithText("Mesa flexora").performClick()
        assertEquals("leg-curl", now.current!!.id)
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
        compose.onNodeWithText("Pra isso rodar sozinho", substring = true).assertExists()
        assertEquals(false, store.book.agreed)
        snap("make")
        tap("Aceito, monta meu treino")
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
        tap("Aceito, monta meu treino")
        compose.waitUntil(8_000) { compose.onAllNodesWithText(last, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_500)
        snap(name)
        web.close()
    }

    @Test
    fun whileTheAiThinksTheScreenSaysAboutWhat() {
        making("making-thinking", "Avaliando: Puxada na frente", """{"step":"thinking"}""", """{"step":"considering","text":"squat"}""", """{"step":"considering","text":"lat-pulldown"}""")
        compose.onNodeWithText("4 treinos por semana, 60\u00A0minutos cada").assertExists()
        compose.onNodeWithText("Tirei", substring = true).assertExists()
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
        compose.onNodeWithText("Primeiro o médico").assertIsDisplayed()
        tap("Já passei e tô liberado")
        compose.onNodeWithText("Aceito, monta meu treino").assertIsDisplayed()
    }

    /** From the home to a saved workout, through the real app and its own storage. */
    @Test
    fun theAppOpensOnTheWorkoutOfToday() {
        val today = LocalDate.now()
        val book = Sample.book(today)
        AthleteStore(compose.activity, "teste@gymmr.app").let {
            it.stage = Stage.Done
            it.profile = Sample.Athlete
            it.gym = Sample.Gym
            it.book = book
        }
        openApp()
        tap("Começar")
        tap("Pular login (só no debug)")
        compose.onNodeWithText(Today.of(book, today)!!.workout.title).assertExists()
        compose.onNode(hasText("Começar treino") or hasText("Fazer hoje mesmo")).performScrollTo().performClick()
        compose.onNodeWithText("Série 1 de 4").assertExists()
        tap("Fácil")
        compose.onNodeWithContentDescription("Voltar pro início, o treino fica salvo").performClick()
        compose.onNodeWithText("Continuar treino").assertExists()
        assertEquals(1, AthleteStore(compose.activity, "teste@gymmr.app").going.session!!.doneSets)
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
    }

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-320dpi")
    fun trainingOnASmallPhone() {
        openSession()
        compose.onNodeWithText("Na medida").assertIsDisplayed()
        compose.onNodeWithContentDescription("Falar com o coach").assertDoesNotExist()
        snap("small-session")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun trainingWithLargeText() {
        openSession()
        compose.onNodeWithText("Na medida").performScrollTo().assertIsDisplayed()
        snap("large-text-session")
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

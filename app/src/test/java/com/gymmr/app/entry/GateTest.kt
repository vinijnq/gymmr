package com.gymmr.app.entry

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.GymmrApp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.Gate
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.AiRefused
import com.gymmr.app.coach.ServerDoor
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.training.Going
import com.gymmr.app.training.Sample
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.ui.painting
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Whoever has no account or no plan is told so and taken to the site, and gets in once that is done. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class GateTest {
    init {
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val web = MockWebServer()
    private val asked = mutableListOf<RecordedRequest>()

    /** What the server says of the account, and null while it is out of reach. */
    @Volatile private var says: Pair<Int, String>? = 403 to "no_account"
    private val account = Account("Rafa", "rafa@example.com")
    private lateinit var session: SessionStore
    private lateinit var door: ServerDoor

    @Before
    fun start() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(asked) { asked += request }
                val (code, error) = says ?: (503 to "down")
                fun answer(text: String, code: Int = 200) = MockResponse.Builder().code(code).body(text).build()
                return when {
                    says == null -> answer("", 503)
                    request.url.encodedPath == "/v1/session" -> answer("""{"token":"ours"}""")
                    request.method == "DELETE" -> answer("""{"ok":true}""")
                    code != 200 -> answer("""{"error":"$error"}""", code)
                    else -> answer("{}")
                }
            }
        }
        web.start()
        session = SessionStore(compose.activity)
        door = ServerDoor(web.url("").toString().trimEnd('/'), session, AiApi.Http)
    }

    @After
    fun stop() = web.close()

    private fun signedIn() {
        session.markLandingSeen()
        session.signIn(account)
        session.serverToken = "ours"
    }

    private fun open() = compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), Ai(server = TrainingServer(door), door = door)) }
    private fun wait(text: String) = compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    private fun snap(name: String) = compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    private fun paths() = synchronized(asked) { asked.map { "${it.method} ${it.url.encodedPath}" } }

    @Test
    fun withoutAnAccountItOpensTheSignUpAndComingBackGoesOn() {
        signedIn()
        open()
        wait("Crie uma conta para começar")
        compose.onNodeWithText("Use rafa@example.com no site e depois volte ao app.").assertIsDisplayed()
        snap("gate-account")
        compose.onNodeWithText("Criar conta no site").performClick()
        val sent = shadowOf(compose.activity.application as Application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, sent.action)
        assertEquals("${door.url}/cadastro?de=app", sent.dataString)

        // Signed up, and left before choosing.
        says = 403 to "no_plan"
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        wait("Escolha um plano para continuar")
        snap("gate-plan")
        compose.onNodeWithText("Escolher plano no site").performClick()
        assertEquals("${door.url}/plano?de=app", shadowOf(compose.activity.application as Application).nextStartedActivity.dataString)

        says = 200 to ""
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(10_000) { session.gate == null }
        compose.onNodeWithText("Escolha um plano para continuar").assertDoesNotExist()
        assertEquals(account, session.account)
    }

    @Test
    fun askingAgainByHandSaysWhenNothingChanged() {
        signedIn()
        open()
        wait("Crie uma conta para começar")
        compose.onNodeWithText("Já criei").performClick()
        wait("Confira a conexão e se o e-mail do cadastro é rafa@example.com.")
        says = 200 to ""
        compose.onNodeWithText("Já criei").performClick()
        compose.waitUntil(10_000) { session.gate == null }
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun itFitsOnASmallPhoneWithLargeText() {
        signedIn()
        open()
        wait("Crie uma conta para começar")
        snap("large-text-gate")
        compose.onNodeWithContentDescription("Conta de Rafa").assertIsDisplayed()
    }

    @Test
    fun whoeverIsBarredCanStillEraseAndLeave() {
        signedIn()
        val store = AthleteStore.shared(compose.activity, account.email)
        store.stage = Stage.Done
        store.profile = Sample.Athlete
        store.book = Sample.book()
        open()
        wait("Crie uma conta para começar")
        compose.onNodeWithContentDescription("Conta de Rafa").performClick()
        compose.onNodeWithText("Apagar meus dados").performClick()
        compose.onNodeWithText("Apagar tudo, aqui e no servidor?").performClick()
        compose.waitUntil(10_000) { "DELETE /v1/training" in paths() }
        assertTrue(store.book.months.isEmpty())
        compose.onNodeWithText("Sair da conta").performClick()
        compose.onNodeWithText("Continuar com o Google").assertIsDisplayed()
        // The next account starts from nothing.
        assertNull(session.gate)
        assertNull(session.serverToken)
    }

    @Test
    fun aWorkoutThatIsGoingIsNotInterrupted() {
        signedIn()
        val store = AthleteStore.shared(compose.activity, account.email)
        store.stage = Stage.Done
        store.noticed = com.gymmr.app.coach.NOTICE
        store.profile = Sample.Athlete
        store.gym = Sample.Gym
        store.book = Sample.book()
        store.going = Going(Sample.session())
        says = 403 to "no_plan"
        open()
        compose.waitUntil(10_000) { session.gate == Gate.NoPlan }
        compose.onNodeWithText("Escolha um plano para continuar").assertDoesNotExist()
        store.going = Going()
        wait("Escolha um plano para continuar")
    }

    @Test
    fun beingOfflineNeverClosesNorOpensAnything() = runBlocking {
        signedIn()
        says = null
        door.check()
        assertNull(session.gate)
        says = 403 to "no_plan"
        door.check()
        assertEquals(Gate.NoPlan, session.gate)
        // It is still there when the app starts again, and only an answer changes it.
        assertEquals(Gate.NoPlan, SessionStore(compose.activity).gate)
        says = null
        door.check()
        assertEquals(Gate.NoPlan, session.gate)
        // A reason from the future is not one of ours.
        says = 403 to "something_new"
        door.check()
        assertEquals(Gate.NoPlan, session.gate)
        // From before it knew the question, or knowing it: either way it let us through.
        says = 404 to ""
        door.check()
        assertNull(session.gate)
    }

    @Test
    fun anyAnswerOfTheServerCanCloseIt() {
        signedIn()
        assertThrows(IOException::class.java) { runBlocking { TrainingServer(door).read() } }
        assertEquals(Gate.NoAccount, session.gate)
        says = 403 to "no_plan"
        val refused = assertThrows(AiRefused::class.java) { runBlocking { AiApi(door).chat(JsonArray(emptyList())) } }
        assertEquals("no_plan", refused.why)
        assertEquals(Gate.NoPlan, session.gate)
        // How the server knows that this app has a screen for it.
        assertNotNull(synchronized(asked) { asked.last() }.headers["X-App"])
    }

    @Test
    fun somebodyArrivingNeverUsesWhatAnotherAccountLeft() = runBlocking {
        session.serverToken = "of somebody else"
        session.gated("no_plan")
        session.arriving("google")
        assertNull(session.serverToken)
        assertNull(session.gate)
        says = 200 to ""
        door.check()
        assertEquals("ours", session.serverToken)
        assertNull(session.account)
    }
}

package com.gymmr.app.rank

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.training.Backend
import com.gymmr.app.coach.Door
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.social.Person
import com.gymmr.app.social.Social
import com.gymmr.app.social.SocialScreens
import com.gymmr.app.social.SocialServer
import com.gymmr.app.social.Standing as Profile
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.ui.painting
import java.io.File
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The way onto the board, which goes through the profile of the feed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class RankPagesTest {
    init {
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val asked = mutableListOf<String>()
    private var profile = Profile(rules = "v1")
    private var shown = false
    private val me = Person("rafa00000002", "Rafa", "rafa.treina", me = true)
    private val web = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val what = "${request.method} ${request.url.encodedPath}"
                synchronized(asked) { asked += "$what ${request.body?.utf8().orEmpty()}".trim() }
                fun answer(text: String, code: Int = 200) = MockResponse(code, body = text)
                return when (what) {
                    "PUT /v1/social/me" -> { profile = Profile(rules = "v1", me = me); answer(Json.encodeToString(profile)) }
                    "PUT /v1/social/me/shown" -> { profile = Profile(rules = "v1", me = me); answer(Json.encodeToString(profile)) }
                    "GET /v1/social/", "GET /v1/social" -> answer(Json.encodeToString(profile))
                    "PUT /v1/rank/shown" -> { shown = true; answer("""{"ok":true}""") }
                    "GET /v1/rank" -> answer(Json.encodeToString(SampleRank.Middle.copy(shown = shown)))
                    "GET /v1/rank/board" -> if (profile.me?.shown != true) answer("""{"error":"off"}""", 409) else answer(
                        """{"count":2,"gym":false,"people":[{"place":1,"id":"bia000000003","name":"Bia Rocha","handle":"bia.rocha","photo":null,"division":"Legend","step":3,"me":false}""" +
                            (if (shown) """,{"place":2,"id":"rafa00000002","name":"Rafa","handle":"rafa.treina","photo":null,"division":"Platinum","step":2,"me":true}""" else "") + "]}",
                    )
                    else -> answer("""{"ok":true}""")
                }
            }
        }
        start()
    }

    @After
    fun close() = web.close()

    private fun open(): Social {
        val door = object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
            override fun expired() = Unit
        }
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val store = AthleteStore(compose.activity, "rafa@example.com").apply {
            profile = Sample.Athlete
            gym = Sample.Gym
            stage = Stage.Done
            climb = Climb(SampleRank.Middle.copy(shown = false))
        }
        val server = TrainingServer(door)
        val trainer = Trainer(store, server, Sprites(File(compose.activity.noBackupFilesDir, "t"), server), scope)
        val social = Social(SocialServer(Backend(door)), scope)
        val catalog = Catalog.of(compose.activity)
        compose.setContent {
            // The same way the pages take turns in MainActivity.
            val pages = rememberSaveableStateHolder()
            if (social.trail.isNotEmpty()) SocialScreens(social, store.book, catalog, "Rafael Souza", Instant.parse("2026-03-11T21:00:00Z"))
            else pages.SaveableStateProvider("rank") { RankPages(store, trainer, social, catalog) {} }
        }
        return social
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: () -> Boolean) = try {
        compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); what() }
    } catch (e: Throwable) {
        throw AssertionError("Never happened. It asked for:\n${synchronized(asked) { asked.joinToString("\n") }}", e)
    }
    private fun heard(what: String) = synchronized(asked) { asked.any { it.startsWith(what) } }

    private fun toTheBoard() {
        until { shows("Placar") }
        compose.onAllNodesWithText("Placar").onFirst().performScrollTo().performClick()
    }

    @Test
    fun makingTheProfileLeadsBackToTheBoard() {
        open()
        toTheBoard()
        until { shows("Criar perfil e entrar") }
        compose.onNodeWithText("Criar perfil e entrar").performClick()
        until { shows("Aceitar as regras e ligar perfil") }
        compose.onNodeWithText("Aceitar as regras e ligar perfil").performClick()
        until { shows("Rafa (você)") }
        assertTrue(heard("PUT /v1/rank/shown {\"shown\":true}"))
        compose.onNodeWithText("Bia Rocha").performClick()
        until { heard("GET /v1/social/people/bia000000003") }
    }

    @Test
    fun leavingWithoutAProfileIsNotAskingToBeSeen() {
        val social = open()
        toTheBoard()
        until { shows("Criar perfil e entrar") }
        compose.onNodeWithText("Criar perfil e entrar").performClick()
        until { shows("Aceitar as regras e ligar perfil") }
        compose.runOnIdle { social.back() }
        until { shows("Criar perfil e entrar") }
        // Made some other day, for the feed alone.
        profile = Profile(rules = "v1", me = me)
        compose.runOnIdle { social.check() }
        until { shows("Aparecer no placar") }
        assertFalse(heard("PUT /v1/rank/shown"))
    }

    @Test
    fun aHiddenProfileIsShownAgainRightHere() {
        profile = Profile(rules = "v1", me = me.copy(shown = false))
        open()
        toTheBoard()
        until { shows("Mostrar meu perfil e entrar") }
        assertFalse(heard("PUT /v1/social/me/shown"))
        compose.onNodeWithText("Mostrar meu perfil e entrar").performClick()
        until { shows("Rafa (você)") }
    }
}

package com.gymmr.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.coach.Door
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.social.Card
import com.gymmr.app.social.Cheer
import com.gymmr.app.social.Comment
import com.gymmr.app.social.Effort
import com.gymmr.app.social.FeedTab
import com.gymmr.app.social.News
import com.gymmr.app.social.Person
import com.gymmr.app.social.Place
import com.gymmr.app.social.Post
import com.gymmr.app.social.Report
import com.gymmr.app.social.Shown
import com.gymmr.app.social.Social
import com.gymmr.app.social.SocialScreens
import com.gymmr.app.social.SocialServer
import com.gymmr.app.social.Standing
import com.gymmr.app.social.Weighed
import com.gymmr.app.social.ago
import com.gymmr.app.social.handleOf
import com.gymmr.app.training.Backend
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Sample
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.paintScene
import com.gymmr.app.ui.painting
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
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

/** What people show each other, against a server that plays its part. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class SocialTest {
    init {
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val catalog by lazy { Catalog.of(compose.activity) }
    private val now = Instant.parse("2026-03-11T21:00:00Z")
    private val asked = mutableListOf<String>()
    private val answers = mutableMapOf<String, () -> MockResponse>()
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val what = "${request.method} ${request.target.removePrefix("/v1/social")}"
                synchronized(asked) { asked += "$what ${request.body?.utf8().orEmpty()}".trim() }
                return (answers[what] ?: answers[what.substringBefore('?')])?.invoke() ?: MockResponse(200, body = """{"ok":true}""")
            }
        }
        start()
    }

    @After
    fun close() = server.close()

    private val bia = Card("bia000000003", "Bia Rocha", "bia.rocha", followsMe = true)
    private val caio = Card("caio00000001", "Caio Lima", "caiolima", follows = true)
    private val duda = Card("duda00000004", "Duda Alves", "dudalves")
    private val me = Person("rafa00000002", "Rafa", "rafa.treina", bio = "Treino antes do trabalho. Atrás dos 100 no supino.", gym = "Academia do bairro", followers = 24, following = 31, posts = 7, me = true)
    private val standing = Standing(rules = "v1", me = me, news = 3)

    private fun effort(id: String, sets: Int, reps: Int, kg: Double, best: Boolean = false) = Effort(id, List(sets) { Weighed(kg, reps) }, best)
    private val posts = listOf(
        Post(
            "p1", 9, "2026-03-11T19:10:00Z", bia, workout = Shown("Costas e bíceps", "2026-03-11", 52, 6840, listOf(
                effort("lat-pulldown", 4, 10, 47.5), effort("barbell-row", 4, 10, 60.0, best = true), effort("barbell-curl", 3, 10, 26.0), effort("single-arm-db-row", 3, 12, 24.0), effort("stationary-bike", 1, 9, 0.0),
            )), caption = "60 na remada, finalmente. Semana que vem tem mais.", cheers = mapOf("beast" to 8, "strong" to 5, "respect" to 1), cheered = "beast", comments = 3,
        ),
        Post(
            "p2", 8, "2026-03-11T10:30:00Z", caio, workout = Shown("Perna completa", "2026-03-11", 65, 14320, listOf(
                effort("squat", 4, 8, 80.0), effort("leg-press", 4, 12, 160.0), effort("leg-curl", 3, 12, 40.0),
            )), photo = "photo1", caption = "Hoje não desço escada", cheers = mapOf("laugh" to 4), comments = 1,
        ),
        Post("p3", 7, "2026-03-10T21:00:00Z", duda, workout = Shown("Peito e tríceps", "2026-03-10", 48, 5210, listOf(effort("bench-press", 4, 8, 42.0), effort("cable-fly", 3, 12, 10.0)))),
    )

    private inline fun <reified T> json(value: T) = MockResponse(200, body = Json.encodeToString(value))
    private fun body(text: String) = MockResponse(200, body = text)

    private fun social(standing: Standing = this.standing): Social {
        val door = object : Door {
            override val url = server.url("/").toString().trimEnd('/')
            override suspend fun token() = "token"
            override fun expired() = Unit
        }
        answers["GET "] = { json(standing) }
        answers["GET /feed"] = { if ("before" in asked.last()) body("""{"posts":[]}""") else body("""{"posts":${Json.encodeToString(posts)}}""") }
        return Social(SocialServer(Backend(door)), CoroutineScope(Dispatchers.Main.immediate))
            .also { it.pictures.put("photo1", stand()) }
    }

    /** Stands in for a photo from the gym: nobody's real picture is in the repository. */
    private fun stand() = paintScene(Scene.Valley, 108, 120, Actor.Athlete)

    private fun open(social: Social, tab: String? = "Feed") {
        compose.setContent {
            val home = rememberSaveableStateHolder()
            if (social.trail.isEmpty()) home.SaveableStateProvider("home") { HomeScreen(Scene.Sunset, food = {}, feed = { FeedTab(social, catalog, now, it) }) { _, _ -> } }
            else SocialScreens(social, Sample.book(doneToday = true), catalog, "Rafael Souza", now)
        }
        if (tab != null) compose.onNodeWithText(tab).performClick()
    }

    private fun snap(name: String) = compose.onAllNodes(isRoot()).onFirst().captureRoboImage("src/test/screenshots/$name.png")
    private fun until(what: () -> Boolean) = try {
        compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); what() }
    } catch (e: Throwable) {
        throw AssertionError("Never happened. It asked for:\n${synchronized(asked) { asked.joinToString("\n") }}", e)
    }
    private fun sent(what: String) = until { synchronized(asked) { what in asked } }
    private fun scrollTo(text: String) = compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theFeedIsAWalkThroughLandscapes() {
        val social = social()
        open(social)
        until { shows("Bia Rocha") }
        snap("feed")
        scrollTo("Hoje não desço escada")
        snap("feed-photo")
        compose.onNodeWithText("Seguindo").performClick()
        until { asked.any { it.startsWith("GET /feed?of=following") } }
    }

    @Test
    fun aTapSaysStrengthAndHoldingShowsTheRest() {
        val social = social()
        open(social)
        until { shows("Bia Rocha") }
        // Hers is taken back, and another one takes its place.
        compose.onNodeWithContentDescription("14 reações").performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText("Respeito").performClick()
        until { asked.any { it == """PUT /posts/p1/cheer {"kind":"respect"}""" } }
        assertEquals(mapOf("beast" to 7, "strong" to 5, "respect" to 2), social.posts["p1"]!!.cheers)
        compose.onNodeWithContentDescription("14 reações").performClick()
        until { asked.any { it == """PUT /posts/p1/cheer {"kind":null}""" } }
        assertNull(social.posts["p1"]!!.cheered)
        // Without a connection it goes back to how it was.
        answers["PUT /posts/p1/cheer"] = { MockResponse(500) }
        compose.runOnIdle { social.cheer("p1", Cheer.Laugh) }
        until { social.hitch != null }
        assertEquals(mapOf("beast" to 7, "strong" to 5, "respect" to 1), social.posts["p1"]!!.cheers)
    }

    @Test
    fun thePickerHasEveryCheer() {
        compose.setContent { com.gymmr.app.social.CheerPicker(Cheer.Beast) {} }
        compose.onNodeWithText("KKKK").assertExists()
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/feed-cheers.png")
    }

    @Test
    fun aPostOpensWithWhatWasSaid() {
        val social = social()
        val said = listOf(
            Comment("c1", "2026-03-11T19:40:00Z", caio, "Monstra. Tava pegando 50 mês passado"),
            Comment("c2", "2026-03-11T20:10:00Z", duda, "Me ensina essa remada"),
            Comment("c3", "2026-03-11T20:55:00Z", me.card, "Sexta a gente faz junto", mine = true),
        )
        answers["GET /posts/p1"] = { body("""{"post":${Json.encodeToString(posts[0])},"comments":${Json.encodeToString(said)}}""") }
        answers["POST /posts/p1/comments"] = { body("""{"comments":${Json.encodeToString(said + Comment("c4", "2026-03-11T21:00:00Z", me.card, "Bora", mine = true))}}""") }
        open(social, null)
        compose.runOnIdle { social.open(Place.Opened("p1")) }
        until { shows("Bia Rocha") }
        scrollTo("Sexta a gente faz junto")
        snap("feed-post")
        compose.onNode(hasSetTextAction()).performTextInput("Bora")
        compose.onNodeWithContentDescription("Enviar").performClick()
        sent("""POST /posts/p1/comments {"text":"Bora"}""")
        until { social.comments["p1"]?.size == 4 }
        assertEquals(4, social.posts["p1"]!!.comments)
    }

    @Test
    fun somebodyIsFollowedReportedAndBlocked() {
        val social = social()
        val her = Person("bia000000003", "Bia Rocha", "bia.rocha", bio = "Costas é vida.", gym = "Academia do bairro", followers = 58, following = 40, posts = 12, followsMe = true)
        answers["GET /people/bia000000003"] = { body(if ("before" in asked.last()) """{"profile":${Json.encodeToString(her)},"posts":[]}""" else """{"profile":${Json.encodeToString(her)},"posts":${Json.encodeToString(posts.take(1))}}""") }
        open(social)
        until { shows("Bia Rocha") }
        compose.runOnIdle { social.open(Place.Somebody(bia.id)) }
        until { shows("Seguir de volta") }
        snap("feed-person")
        compose.onNodeWithText("Seguir de volta").performClick()
        until { asked.any { it.startsWith("PUT /people/bia000000003/follow") } }
        compose.onAllNodesWithContentDescription("Mais opções").onLast().performClick()
        compose.onNodeWithText("Denunciar").performClick()
        compose.onNode(isDialog()).captureRoboImage("src/test/screenshots/feed-report.png")
        compose.onNodeWithText("Propaganda ou golpe").performClick()
        until { shows("Denúncia enviada") }
        sent("""POST /reports {"kind":"profile","id":"bia000000003","reason":"spam"}""")
        compose.onNodeWithText("Bloquear Bia também").performClick()
        until { asked.any { it.startsWith("PUT /people/bia000000003/block") } && social.trail.isEmpty() }
        assertTrue("Nothing of hers is left on the screen", social.posts.values.none { it.by.id == bia.id })
    }

    @Test
    fun nobodyIsInItBeforeSayingYes() {
        val social = social(Standing(rules = "v1", gyms = listOf(com.gymmr.app.social.OwnGym("g1", "Academia do bairro"))))
        answers["PUT /me"] = { json(standing) }
        open(social)
        until { shows("Criar meu perfil") }
        snap("feed-invitation")
        assertTrue("It asks for no posts either", asked.none { "feed" in it })
        compose.onNodeWithText("Criar meu perfil").performClick()
        compose.onNodeWithText("rafael.souza").assertExists()
        snap("feed-create")
        compose.onNodeWithText("Aceitar as regras e ligar perfil").performClick()
        until { social.standing?.on == true }
        sent("""PUT /me {"name":"Rafael","handle":"rafael.souza","bio":"","gym":null,"rules":"v1"}""")
        assertEquals("On to finding somebody", Place.Search, social.trail.last())
    }

    @Test
    fun aPostIsSeenBeforeItGoesUp() {
        val social = social()
        val shown = Shown("Perna completa", "2026-03-11", 58, 14320, listOf(effort("squat", 4, 8, 80.0, best = true), effort("leg-press", 4, 12, 160.0), effort("leg-curl", 3, 12, 40.0), effort("dumbbell-calf-raise", 4, 15, 22.0)))
        answers["GET /drafts/b2"] = { body("""{"workout":${Json.encodeToString(shown)}}""") }
        answers["POST /posts"] = { body("""{"post":${Json.encodeToString(Post("new", 10, now.toString(), me.card, mine = true, workout = shown, scene = "Dusk", caption = "80 no agacho"))}}""") }
        open(social)
        until { shows("Bia Rocha") }
        compose.onNodeWithContentDescription("Postar um treino").performClick()
        snap("feed-pick")
        compose.onAllNodesWithText("Perna completa").onFirst().performClick()
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("80 no agacho")
        snap("feed-write")
        compose.onNodeWithText("Postar").performClick()
        until { social.trail.toList() == listOf(Place.Opened("new")) && social.streams[Social.ALL]?.ids?.first() == "new" }
        sent("""POST /posts {"workout":"b2","caption":"80 no agacho","photo":null,"scene":"Dusk"}""")
        assertEquals("new", social.standing!!.posted["b2"])
    }

    @Test
    fun whatIsNewAndWhoToFollow() {
        val social = social()
        answers["GET /news"] = {
            body("""{"news":${Json.encodeToString(listOf(
                News("cheer", bia, "2026-03-11T20:40:00Z", fresh = true, post = "p9", title = "Peito e tríceps", cheer = "beast"),
                News("comment", caio, "2026-03-11T20:10:00Z", fresh = true, post = "p9", title = "Peito e tríceps", text = "Esse supino tá subindo rápido demais"),
                News("follow", duda, "2026-03-11T18:00:00Z", fresh = true),
                News("cheer", caio, "2026-03-09T18:00:00Z", post = "p8", title = "Perna completa", cheer = "laugh", follows = true),
            ))}}""")
        }
        answers["GET /people"] = { body("""{"people":${Json.encodeToString(listOf(bia, caio, duda))}}""") }
        open(social)
        until { shows("Bia Rocha") }
        compose.onNodeWithContentDescription("Novidades, 3 novas").performClick()
        until { social.news != null }
        snap("feed-news")
        assertEquals(0, social.standing!!.news)
        compose.runOnIdle { social.back(); social.open(Place.Search) }
        until { shows("Pra você seguir") }
        snap("feed-search")
    }

    @Test
    fun theAdminDecides() {
        val social = social(standing.copy(reports = 1))
        val report = Report("comment", "c9", mapOf("abuse" to 2, "spam" to 1), caio, "Texto que incomodou alguém", hidden = true)
        answers["GET /reports/open"] = { body("""{"reports":${Json.encodeToString(listOf(report))}}""") }
        open(social)
        compose.runOnIdle { social.open(Place.Reports) }
        until { shows("Texto que incomodou alguém") }
        snap("feed-reports")
        compose.onNodeWithText("Apagar").performClick()
        assertTrue("Once is not enough", asked.none { it.startsWith("PUT /reports") })
        compose.onNodeWithText("Apagar?").performClick()
        until { shows("Nada para ver agora.") }
        sent("""PUT /reports/open {"kind":"comment","id":"c9","how":"remove"}""")
    }

    @Test
    fun anOldServerIsSaidInWords() {
        val social = social()
        answers["GET "] = { MockResponse(404) }
        open(social)
        until { shows("Tentar de novo") }
        compose.onNodeWithText("O servidor ainda não tem o feed. Ele vai ser atualizado, tente mais tarde.").assertExists()
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun aSmallPhoneWithLargeText() {
        val social = social()
        answers["GET /people"] = { body("""{"people":${Json.encodeToString(listOf(bia, caio, duda))}}""") }
        open(social)
        until { shows("Bia Rocha") }
        snap("large-text-feed")
        compose.runOnIdle { social.open(Place.Search) }
        until { shows("Pra você seguir") }
        snap("large-text-feed-search")
    }

    @Test
    fun amongFriendsThereIsOnlyOneList() {
        val social = social(standing.copy(audience = "mutual"))
        open(social)
        until { shows("Bia Rocha") }
        compose.onNodeWithText("Todos").assertDoesNotExist()
    }

    @Test
    fun wordsForTimeAndHandles() {
        assertEquals(listOf("agora", "há 5\u00A0min", "há 3\u00A0h", "ontem", "1 de mar"), listOf("2026-03-11T20:59:50Z", "2026-03-11T20:55:00Z", "2026-03-11T17:30:00Z", "2026-03-10T12:00:00Z", "2026-03-01T12:00:00Z").map { ago(it, now) })
        assertEquals(listOf("vinicius.duarte", "ana", ""), listOf("Vinícius  Duarte", " Ana! ", "李").map(::handleOf))
    }
}

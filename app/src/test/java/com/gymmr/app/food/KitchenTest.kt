package com.gymmr.app.food

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Eating
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.Door
import com.gymmr.app.gym.Gym
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.training.Athlete
import com.gymmr.app.training.Backend
import com.gymmr.app.training.Kept
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Weight and food against a server that is there, is not, or is from before them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KitchenTest {
    private val web = MockWebServer()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String>>())
    private var food = KeptFood()
    private var training = Kept()
    private var status = 200
    private var foodStatus = 200

    /** One for each time the AI is asked. */
    private val answers = ArrayDeque<String>()
    private val context = RuntimeEnvironment.getApplication()
    private val store = AthleteStore(context, "rafa@example.com")
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private lateinit var trainer: Trainer
    private lateinit var kitchen: Kitchen
    private val today: LocalDate = LocalDate.now()

    @Before
    fun start() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                asked += "${request.method} $path" to request.body?.utf8().orEmpty()
                fun answer(text: String, code: Int = 200) = MockResponse.Builder().code(code).body(text).build()
                return when {
                    status != 200 -> answer("{}", status)
                    path.startsWith("/v1/food") && foodStatus != 200 -> answer("""{"error":"quota"}""", foodStatus)
                    path == "/v1/food" -> answer(Json.encodeToString(KeptFood.serializer(), food))
                    path == "/v1/food/talk" -> answer(answers.removeFirst())
                    path == "/v1/training" && request.method == "GET" -> answer(Json.encodeToString(Kept.serializer(), training))
                    else -> answer("""{"ok":true}""")
                }
            }
        }
        web.start()
        val backend = Backend(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        })
        val server = TrainingServer(backend)
        trainer = Trainer(store, server, Sprites(File(context.noBackupFilesDir, "k"), server), scope, FoodServer(backend))
        kitchen = Kitchen(store, FoodServer(backend), trainer.line, scope)
        store.profile = Sample.Athlete
        store.gym = Sample.Gym
        store.stage = Stage.Done
    }

    @After
    fun stop() {
        scope.cancel()
        web.close()
    }

    private fun paths() = asked.map { it.first }
    private fun steps(vararg steps: String) = steps.joinToString("") { "data: $it\n\n" }

    @Test
    fun nothingLeavesThePhoneBeforeTheYes() = runBlocking {
        store.weigh(today, 77.4)
        kitchen.sync()
        assertEquals(emptyList<String>(), paths())
        assertEquals("The rest of the app knows at once", 77.5, store.profile[Fields.Weight]!!, 0.0)
        kitchen.agree()
        wait { !store.pantry.waiting && !kitchen.busy }
        assertEquals(listOf("PUT /v1/training/athlete", "PUT /v1/food/weights", "GET /v1/food"), paths())
        assertFalse("No name or e-mail goes along", asked.any { "rafa" in it.second.lowercase() })
    }

    @Test
    fun whatWasWeighedOfflineGoesOnceThereIsALine() = runBlocking {
        store.pantry = Pantry(agreed = true)
        status = 503
        store.weigh(today.minusDays(1), 80.2)
        store.weigh(today, 79.0)
        store.weigh(today.minusDays(1), null)
        kitchen.sync()
        assertEquals(2, store.pantry.unsent.size)
        assertEquals("It survives closing the app", store.pantry, AthleteStore(context, "rafa@example.com").pantry)
        status = 200
        food = KeptFood(weights = listOf(WeighIn(today.toString(), 79.0)))
        asked.clear()
        kitchen.sync()
        val sent = Json.parseToJsonElement(asked.first { it.first == "PUT /v1/food/weights" }.second).jsonObject["weights"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("null", "79.0"), sent.sortedBy { it["day"]!!.jsonPrimitive.content }.map { it["kg"]!!.jsonPrimitive.content })
        assertFalse(store.pantry.waiting)
        asked.clear()
        kitchen.sync()
        assertEquals("Nothing is sent twice", listOf("GET /v1/food"), paths())
    }

    @Test
    fun anAnswerComesInPiecesAndIsKept() = runBlocking {
        store.pantry = Pantry(agreed = true)
        answers += steps("""{"step":"doing","text":"registrar_comida"}""", """{"step":"meal","text":"r1"}""", """{"step":"text","text":"Anotei. ","fresh":true}""", """{"step":"text","text":"Deu 296 kcal."}""", """{"step":"done"}""")
        food = KeptFood(meals = Sample.pantry(today).meals)
        kitchen.say(kitchen.log, "pão com ovo", photo = "/9j/AA==")
        wait { !kitchen.log.thinking }
        assertEquals(listOf("pão com ovo", "Anotei. Deu 296 kcal."), kitchen.log.lines.map { it.text })
        assertEquals(2, store.pantry.meals.size)
        val question = Json.decodeFromString(Question.serializer(), asked.first { it.first == "POST /v1/food/talk" }.second)
        assertEquals("log", question.skill)
        assertEquals("/9j/AA==", question.photo)
        assertFalse("The photo is not stored", "/9j/" in File(context.applicationInfo.dataDir).walk().filter { it.isFile && it.extension == "xml" }.joinToString { it.readText() })
    }

    @Test
    fun dailyChatsResumeIndependentlyWithoutSavingPictures() = runBlocking {
        store.pantry = Pantry(agreed = true)
        val yesterday = today.minusDays(1)
        val first = kitchen.chats.current(yesterday, false)
        first.ideasOnly = true
        suspend fun send(table: Table, text: String, reply: String, photo: String? = null): Question {
            answers += steps("""{"step":"text","text":"$reply"}""", """{"step":"done"}""")
            kitchen.say(table, text, photo)
            wait { !table.thinking }
            return Json.decodeFromString(Question.serializer(), asked.last { it.first == "POST /v1/food/talk" }.second)
        }
        val recipe = send(first, "O que dá pra fazer?", "Faz uma omelete.", "/9j/AA==")
        assertTrue(recipe.ideasOnly)
        assertEquals(yesterday.toString(), recipe.day)
        assertEquals("/9j/AA==", recipe.photo)
        val other = kitchen.chats.new(yesterday, false)
        assertEquals("Sem misturar assuntos", 1, send(other, "Café", "Anotei.").messages.size)
        assertEquals("Sem misturar dias", 1, send(kitchen.log, "Arroz", "Almoço.").messages.size)
        val phone = AthleteStore(context, "rafa@example.com")
        val restored = FoodChats(phone)
        assertEquals("Café", restored.current(yesterday, false).lines.first().text)
        assertTrue(restored.history(true).isEmpty())
        assertTrue(restored.current(yesterday, true).lines.isEmpty())
        assertTrue(AthleteStore(context, "bia@example.com").foodHistory.chats.isEmpty())
        val original = restored.history(false).last()
        assertTrue(original.lines.first().photo)
        assertFalse(Json.encodeToString(FoodHistory.serializer(), phone.foodHistory).contains("/9j/"))
        val resumed = kitchen.chats.select(original)
        resumed.ideasOnly = false
        val ate = send(resumed, "Comi a omelete", "Anotei.")
        assertFalse(ate.ideasOnly)
        assertEquals(null, ate.photo)
        assertEquals(listOf("O que dá pra fazer?", "Faz uma omelete.", "Comi a omelete"), ate.messages.map { it.text })
        kitchen.chats.remove(original)
        assertEquals("Café", kitchen.chats.current(yesterday, false).lines.first().text)
        assertEquals(2, store.foodHistory.chats.size)
        kitchen.forget()
        assertTrue(AthleteStore(context, "rafa@example.com").foodHistory.chats.isEmpty())
    }

    @Test
    fun aDroppedLineAsksTheSameQuestionAgain() = runBlocking {
        store.pantry = Pantry(agreed = true)
        answers += steps("""{"step":"text","text":"Ano"}""")
        answers += steps("""{"step":"text","text":"Anotei."}""", """{"step":"done"}""")
        kitchen.say(kitchen.log, "uma banana")
        wait(8_000) { !kitchen.log.thinking }
        val ids = asked.filter { it.first == "POST /v1/food/talk" }.map { Json.decodeFromString(Question.serializer(), it.second).id }
        assertEquals(2, ids.size)
        assertEquals("Or the banana would be there twice", 1, ids.toSet().size)
        assertEquals("Anotei.", kitchen.log.lines.last().text)
    }

    @Test
    fun withoutQuotaThePersonHearsItAndLosesNothing() = runBlocking {
        store.pantry = Pantry(agreed = true)
        answers += steps("""{"step":"error","error":"ai_quota"}""")
        kitchen.say(kitchen.log, "uma banana")
        wait { kitchen.log.hitch != null }
        assertEquals(Hitch.AiQuota, kitchen.log.hitch)
        assertTrue(kitchen.log.canRetry)
        answers += steps("""{"step":"text","text":"Anotei."}""", """{"step":"done"}""")
        kitchen.retry(kitchen.log)
        wait { !kitchen.log.thinking }
        assertEquals(listOf("uma banana", "Anotei."), kitchen.log.lines.map { it.text })
        val ids = asked.filter { it.first == "POST /v1/food/talk" }.map { Json.decodeFromString(Question.serializer(), it.second).id }
        assertEquals("The first one is over at the server", 2, ids.toSet().size)
    }

    @Test
    fun anOlderServerDoesNotStopTheScale() = runBlocking {
        store.pantry = Pantry(agreed = true)
        foodStatus = 404
        store.weigh(today, 79.0)
        kitchen.refresh()
        wait { !kitchen.busy }
        assertEquals(Hitch.OldServer, kitchen.hitch)
        assertEquals(79.0, store.pantry.scale.on(today)!!, 0.0)
        assertEquals(1, store.pantry.unsent.size)
    }

    @Test
    fun whatTheAiHeardAboutHealthGoesToTheProfile() = runBlocking {
        store.pantry = Pantry(agreed = true)
        food = KeptFood(noted = Noted(eatingDisorder = true), off = Off("transtorno_alimentar", "Bora sem número."))
        kitchen.sync()
        assertEquals(Eating.Disorder, store.profile[Fields.EatingField])
        assertEquals("Bora sem número.", store.off?.note)
    }

    @Test
    fun erasingTakesTheFoodToo() = runBlocking {
        store.pantry = Sample.pantry(today).weigh(today, 78.0)
        kitchen.forget()
        trainer.erase()
        wait { !store.erasing }
        assertEquals(Pantry(), store.pantry)
        assertEquals("DELETE /v1/training", paths().first())
        // With that done it looks for an account to pick up from, which would otherwise count as something going up.
        wait { "GET /v1/training" in paths() }
        asked.clear()
        kitchen.sync()
        assertEquals("Nothing goes back up", emptyList<String>(), paths())
    }

    @Test
    fun aNewPhoneGetsTheHistoryBack() = runBlocking {
        store.eraseEverything()
        store.erasing = false
        training = Kept(Athlete(Sample.Athlete, Gym(), "UTC"))
        food = Sample.pantry(today).let { KeptFood(it.weights, it.meals, goals = it.goals, menu = it.menu) }
        trainer.sync()
        assertEquals(Stage.Done, store.stage)
        assertTrue(store.pantry.agreed)
        assertEquals(9, store.pantry.weights.size)
        assertEquals(2_100, store.pantry.goals?.kcal)
        assertFalse("Only the food was agreed to", store.book.agreed)
    }

    @Test
    fun aNewPhoneWithAnOlderServerStillGetsTheWorkouts() = runBlocking {
        store.eraseEverything()
        store.erasing = false
        foodStatus = 404
        training = Kept(Athlete(Sample.Athlete, Sample.Gym, "UTC"), Sample.book().months)
        trainer.sync()
        assertTrue(store.book.agreed)
        assertEquals(Pantry(), store.pantry)
    }

    private suspend fun wait(most: Long = 4_000, until: () -> Boolean) {
        val end = System.currentTimeMillis() + most
        while (!until()) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue("Took too long", System.currentTimeMillis() < end)
            delay(20)
        }
    }
}

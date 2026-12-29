package com.gymmr.app.training

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.Feeling
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.rank.Among
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The phone against a server that is there, is not, or is from before workouts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrainerTest {
    private val web = MockWebServer()
    private val asked = mutableListOf<Pair<String, String>>()
    private var kept = Kept()
    private var status = 200
    private var steps = ""
    private var rank = "{}"
    private var board = """{"error":"off"}"""
    private var boardStatus = 409
    private val context = RuntimeEnvironment.getApplication()
    private val store = AthleteStore(context, "rafa@example.com")
    private val scope = CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined + Job())
    private lateinit var server: TrainingServer
    private lateinit var trainer: Trainer
    private var expired = 0

    @Before
    fun start() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                asked += "${request.method} $path" to request.body?.utf8().orEmpty()
                fun answer(text: String, code: Int = status) = MockResponse.Builder().code(code).body(text).build()
                return when {
                    status != 200 -> answer("""{"error":"no_gym"}""")
                    path == "/v1/training" && request.method == "GET" -> answer(Json.encodeToString(kept))
                    path == "/v1/training/month" -> answer(steps).also { kept = Kept(months = Sample.book().months.take(1)) }
                    path == "/v1/rank" -> answer(rank)
                    path == "/v1/rank/board" -> answer(board, boardStatus)
                    path == "/v1/exercises" -> answer("""{"sprites":{"squat":9}}""")
                    else -> answer("""{"ok":true}""")
                }
            }
        }
        web.start()
        server = TrainingServer(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
            override fun expired() { expired++ }
        })
        trainer = Trainer(store, server, Sprites(File(context.noBackupFilesDir, "t"), server), scope)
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
    private fun trained() = Sample.session().let { it.complete(80.0, 8, Feel.Good, 0) }

    @Test
    fun nothingLeavesThePhoneBeforeTheYes() = runBlocking {
        trainer.sync()
        assertEquals(emptyList<String>(), paths())
    }

    @Test
    fun whatWasTrainedOfflineGoesOnceThereIsALine() = runBlocking {
        store.book = Sample.book()
        status = 503
        store.book = store.book.with(trained().log(0, Catalog.of(context)))
        trainer.sync()
        assertEquals(1, store.book.unsent.size)
        status = 200
        kept = Kept(months = store.book.months)
        asked.clear()
        trainer.sync()
        assertEquals(emptyList<Log>(), store.book.unsent)
        assertEquals("PUT /v1/training/athlete", paths().first())
        val sent = Json.parseToJsonElement(asked.first { it.first == "POST /v1/training/logs" }.second).jsonObject["logs"]!!.jsonArray
        assertEquals("80.0", sent.single().jsonObject["entries"]!!.jsonArray[0].jsonObject["sets"]!!.jsonArray[0].jsonObject["kg"]!!.jsonPrimitive.content)
        assertFalse("No name or e-mail goes along", asked.any { "rafa" in it.second.lowercase() })
        asked.clear()
        trainer.sync()
        assertEquals("What did not change is not sent again", listOf("GET /v1/training"), paths().take(1))
    }

    @Test
    fun theDivisionComesWithEverythingElse() = runBlocking {
        store.book = Sample.book()
        rank = """{"overall":{"division":"Platinum","step":2,"progress":0.5},"missing":0,"marks":[{"division":"Silver","bench":30,"squat":42,"deadlift":50}],"shown":false,"muscles":[
            {"muscle":"Chest","standing":{"division":"Platinum","step":1,"progress":0.49},"by":{"exercise":"bench-press","kg":60,"reps":8,"day":"2027-01-05"},"next":{"exercise":"bench-press","kg":64,"reps":8},"once":false,"hurts":false},
            {"muscle":"Abs","standing":null,"by":null,"next":null,"once":true,"hurts":false}]}"""
        trainer.sync()
        val climb = store.climb
        assertEquals("Platina II", climb.rank!!.overall!!.label)
        assertEquals(64.0, climb.rank.muscles.first().next!!.kg, 0.0)
        assertNull(climb.rank.muscles.last().standing)
        assertEquals("The first one is worth telling", listOf(null), climb.rises.map { it.muscle })
        assertEquals("Without a profile there is no board", "off", (trainer.board(Among.Everyone).exceptionOrNull() as Refused).why)
        boardStatus = 200
        board = """{"count":1,"gym":false,"people":[{"place":1,"id":"x","name":"Rafa","handle":"rafa","photo":null,"division":"Platinum","step":2,"me":true}]}"""
        assertEquals("Platina II", trainer.board(Among.Gym).getOrThrow().people.single().label)
        assertTrue(trainer.showOnBoard(true))
        assertEquals("""{"shown":true}""", asked.last().second)
        assertTrue(store.climb.rank!!.shown)
        trainer.erase()
        assertNull("Nothing of it stays here", store.climb.rank)
    }

    @Test
    fun anOlderServerIsNotTheEndOfTheWorld() = runBlocking {
        store.book = Sample.book()
        val before = store.book.months
        status = 404
        trainer.sync()
        assertEquals(before, store.book.months)
        assertThrows(OldServer::class.java) { runBlocking { server.read() } }
        trainer.make()
        wait { trainer.making == null }
        assertEquals(Trouble.OldServer, trainer.trouble)
    }

    @Test
    fun aMonthComesWeekByWeek() = runBlocking {
        steps = listOf("""{"step":"thinking"}""", """{"step":"month","text":"Base"}""", """{"step":"week","week":1,"text":"Leve"}""", """{"step":"done"}""").joinToString("") { "data: $it\n\n" }
        trainer.agreeAndMake()
        wait { store.book.months.isNotEmpty() && trainer.making == null }
        assertNull(trainer.trouble)
        assertEquals("Base forte", store.book.months.single().title)
    }

    @Test
    fun aDroppedLineDoesNotMakeASecondMonth() = runBlocking {
        steps = "data: {\"step\":\"month\",\"text\":\"Base\"}\n\n"
        trainer.agreeAndMake()
        wait(8_000) { store.book.months.isNotEmpty() && trainer.making == null }
        assertEquals(1, paths().count { it == "POST /v1/training/month" })
        assertNull(trainer.trouble)
    }

    @Test
    fun whatIsMissingIsSaidInWords() = runBlocking {
        steps = "data: {\"step\":\"error\",\"error\":\"upstream\"}\n\n"
        trainer.agreeAndMake()
        wait { trainer.trouble != null }
        assertEquals(Trouble.Failed, trainer.trouble)
        status = 409
        trainer.make()
        wait { trainer.making == null && trainer.trouble != null }
        assertEquals(Trouble.Gym, trainer.trouble)
    }

    @Test
    fun erasingOfflineIsFinishedLaterAndNothingGoesBackUp() = runBlocking {
        store.book = Sample.book()
        store.going = Going(trained())
        store.memory = Memory("a", listOf(Exchange("meu joelho dói", "Tirei o agachamento.")))
        status = 503
        trainer.erase()
        assertTrue(store.erasing)
        assertEquals(Book(), store.book)
        assertNull(store.going.session)
        assertEquals("What was said may be about their health", Memory(), AthleteStore(context, "rafa@example.com").memory)
        assertTrue(AthleteStore(context, "rafa@example.com").erasing)
        wait { asked.isNotEmpty() }
        kept = Kept(Athlete(Sample.Athlete, Sample.Gym, "UTC"), Sample.book().months)
        asked.clear()
        status = 200
        // The mock does not forget by itself, so it is told what a real server would have left.
        kept = Kept()
        trainer.sync()
        assertEquals("DELETE /v1/training", paths().first())
        assertFalse(store.erasing)
        assertFalse(store.profile.has(Fields.Weight))
    }

    @Test
    fun aNewPhonePicksUpWhereTheOldOneWas() = runBlocking {
        store.eraseEverything()
        kept = Kept(Athlete(Sample.Athlete, Sample.Gym, "UTC", notice = 1), Sample.book().months, Sample.book().logs)
        trainer.sync()
        assertEquals(Stage.Done, store.stage)
        assertEquals(78.0, store.profile[Fields.Weight])
        assertEquals(Sample.book().logs.size, store.book.logs.size)
        assertTrue("That yes was to another notice", store.outdated)
    }

    @Test
    fun aTokenThatRanOutIsTradedOnce() = runBlocking {
        status = 401
        assertThrows(IOException::class.java) { runBlocking { server.read() } }
        assertEquals(1, expired)
        assertEquals(2, asked.size)
    }

    private suspend fun wait(most: Long = 3_000, until: () -> Boolean) {
        val end = System.currentTimeMillis() + most
        while (!until()) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue("Took too long", System.currentTimeMillis() < end)
            kotlinx.coroutines.delay(20)
        }
    }
}

/** The coach changes the workout for real, through the tools, and only then says so. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GymBrainTest {
    private val web = MockWebServer()
    private val brain by lazy {
        ChatGymBrain(AiApi(object : Door {
            override val url = web.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }))
    }

    private class TestFloor(override var session: Session) : Floor {
        override val catalog = Catalog.of(RuntimeEnvironment.getApplication())
        override val profile = Sample.Athlete.with(Fields.Injuries, listOf("Punho, incomoda de leve"))
        override val book = Sample.book()
        override val changer = Changer(catalog, Sample.Gym, profile, emptyList())
        override val now = System.currentTimeMillis()
        var stopped = false
        override fun apply(outcome: Outcome) { session = outcome.session }
        override fun stop() { stopped = true }
    }

    @Before fun start() = web.start()
    @After fun stop() = web.close()

    private fun events(vararg data: String) = web.enqueue(MockResponse.Builder().body((data.toList() + "[DONE]").joinToString("") { "data: $it\n\n" }).build())
    private fun words(text: String) = events("""{"choices":[{"delta":{"content":${JsonPrimitive(text)}}}]}""")
    private fun calls(vararg calls: Pair<String, String>) = events(
        buildJsonObject {
            putJsonArray("choices") {
                addJsonObject {
                    putJsonObject("delta") {
                        put("tool_calls", buildJsonArray {
                            calls.forEachIndexed { index, (name, arguments) ->
                                addJsonObject {
                                    put("index", index)
                                    put("id", "call$index")
                                    putJsonObject("function") { put("name", name); put("arguments", arguments) }
                                }
                            }
                        })
                    }
                }
            }
        }.toString(),
    )

    private fun sent(): JsonObject = Json.parseToJsonElement(web.takeRequest().body!!.utf8()).jsonObject
    private fun JsonObject.said() = getValue("messages").jsonArray.map { it.jsonObject }

    @Test
    fun askingForLessTakesLessOff() = runBlocking {
        val floor = TestFloor(Sample.session())
        calls("mudar_carga" to """{"exercicio":"squat","carga_kg":72}""")
        words("[confident] Baixei pra 72 quilos.")
        val answer = brain.turn(floor, "tem como diminuir a carga?", emptyList()) {}
        assertEquals("[confident] Baixei pra 72 quilos.", answer)
        assertEquals(72.0, floor.session.current!!.kg, 0.0)
        val first = sent()
        assertEquals("required", first["tool_choice"]!!.jsonPrimitive.content)
        assertTrue("diminuir a carga" in first.said().last()["content"]!!.jsonPrimitive.content)
        val second = sent()
        assertEquals("none", second["tool_choice"]!!.jsonPrimitive.content)
        assertTrue(second.said().single { it["role"]!!.jsonPrimitive.content == "tool" }["content"]!!.jsonPrimitive.content.startsWith("FEITO"))
    }

    @Test
    fun aChangeThatCannotBeGoesBackToTheAiAndNotIntoTheWorkout() = runBlocking {
        val floor = TestFloor(Sample.session())
        calls("trocar_exercicio" to """{"sai":"squat","entra":"levitation","series":3,"repeticoes":10,"carga_kg":10}""")
        calls("trocar_exercicio" to """{"sai":"squat","entra":"leg-extension","series":4,"repeticoes":12,"carga_kg":40}""", "mudar_descanso" to """{"segundos":60}""")
        words("Troquei pela extensora.")
        assertNotNull(brain.turn(floor, "o rack tá ocupado", emptyList()) {})
        assertEquals("leg-extension", floor.session.current!!.id)
        assertEquals(60, floor.session.current!!.rest)
        sent()
        assertTrue(sent().said().last()["content"]!!.jsonPrimitive.content.startsWith("NÃO MUDOU"))
    }

    @Test
    fun aWorkoutCutToTheTimeThereIsHasToFillIt() = runBlocking {
        val floor = TestFloor(Sample.session())
        fun cut(squat: Int, press: Int, curl: Int, rest: Int) = """{"cabe_em_minutos":20,"descanso_s":$rest,"exercicios":[{"id":"squat","minutos":$squat},""" +
            """{"id":"leg-press","minutos":$press},{"id":"leg-curl","minutos":$curl},{"id":"dumbbell-calf-raise","minutos":0}]}"""
        calls("encurtar_treino" to cut(6, 0, 0, 60))
        calls("encurtar_treino" to cut(7, 8, 5, 75))
        words("Cortei a panturrilha.")
        brain.turn(floor, "só tenho 20 minutos", emptyList()) {}
        assertEquals(listOf(3, 4, 2), floor.session.blocks.map { it.sets })
        assertTrue(floor.changer.minutesLeft(floor.session) in 17..23)
        assertTrue("TEMPO QUE AINDA FALTA" in sent().said().last()["content"]!!.jsonPrimitive.content)
        assertTrue("Cortou demais" in sent().said().last()["content"]!!.jsonPrimitive.content)
    }

    @Test
    fun cutShortArgumentsDoNotBreakTheWorkout() = runBlocking {
        val floor = TestFloor(Sample.session())
        val before = floor.session
        repeat(3) { calls("mudar_carga" to """{"exercicio":"squ""") }
        words("Não deu agora.")
        brain.turn(floor, "baixa", emptyList()) {}
        assertEquals(before, floor.session)
    }

    @Test
    fun oneMoreExerciseGoesInEvenWhenTheWorkoutIsOver() = runBlocking {
        val over = Sample.session().let { all -> (1..all.totalSets).fold(all) { now, _ -> now.complete(now.current!!.kg, now.current!!.reps, Feel.Good, 0) } }
        val floor = TestFloor(over)
        calls("incluir_exercicio" to """{"entra":"leg-extension","quando":"fim","series":3,"repeticoes":12,"carga_kg":35}""")
        words("[energetic] Botei a extensora.")
        assertNotNull(brain.turn(floor, "bora mais um", emptyList()) {})
        assertEquals("leg-extension", floor.session.current!!.id)
        val asked = sent()
        assertTrue("Já fez tudo" in asked.said().last()["content"]!!.jsonPrimitive.content)
        val tools = asked["tools"]!!.jsonArray.map { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue("incluir_exercicio" in tools && "mudar_carga" !in tools)
        val rules = asked.said().first()["content"]!!.jsonPrimitive.content
        assertTrue("incluir_exercicio(" in rules && "Não tem ferramenta" !in rules)
    }

    @Test
    fun theReasonForAChangeByHandIsKeptAndTheNumbersStay() = runBlocking {
        val asked = Sample.session().adjust(84.0, 9).let { it.complete(84.0, 9, Feel.Good, System.currentTimeMillis()) }
        val floor = TestFloor(asked)
        calls("anotar_motivo" to """{"exercicio":"squat","motivo":"estava leve"}""")
        words("[friendly] Boa, então 80 ficou leve pra você.")
        assertNotNull(brain.turn(floor, "tava leve demais", emptyList()) {})
        assertEquals("estava leve", floor.session.current!!.hands.single().why)
        assertEquals(Dose(84.0, 9), floor.session.current!!.dose)
        assertEquals("It is no change to undo", asked.changes, floor.session.changes)
        val first = sent().said().last()["content"]!!.jsonPrimitive.content
        assertTrue(first, "PERGUNTA DO APP" in first && "No plano era 8 com 80" in first && "de 8 com 80\u00A0kg pra 9 com 84\u00A0kg" in first)
        val second = sent().said().last()["content"]!!.jsonPrimitive.content
        assertTrue(second, "motivo: estava leve" in second && "só anotou o motivo" in second && "PERGUNTA" !in second)
    }

    @Test
    fun theNextSetIsOneShortRequestThatChangesNothing() = runBlocking {
        val floor = TestFloor(Sample.session().complete(80.0, 8, Feel.Easy, System.currentTimeMillis()))
        val before = floor.session
        calls("sugerir_proxima" to """{"carga_kg":84,"repeticoes":8,"motivo":"Você fez as oito sobrando."}""")
        val advice = brain.next(floor, Feel.Easy)!!
        assertEquals(Dose(84.0, 8), advice.dose)
        assertEquals("Você fez as oito sobrando.", advice.why)
        assertEquals(before, floor.session)
        assertEquals(1, web.requestCount)
        val body = sent()
        assertEquals(1, body["tools"]!!.jsonArray.size)
        val told = body.said().last()["content"]!!.jsonPrimitive.content
        assertTrue(told, "8x80 fácil" in told && "COMO: Fácil" in told && "Faltam 3" in told && "Punho" in told && "leg-press" !in told)
        assertTrue("A fraction of a conversation", body.toString().length < 7_000)
        calls("sugerir_proxima" to """{"carga_kg":84}""")
        assertNull(brain.next(floor, Feel.Easy))
    }

    @Test
    fun withoutAChangeByHandThereIsNoReasonToKeep() = runBlocking {
        val floor = TestFloor(Sample.session())
        calls("so_conversar" to "{}")
        words("Vai firme.")
        brain.turn(floor, "tava leve", emptyList()) {}
        val body = sent()
        assertTrue(body["tools"]!!.jsonArray.none { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content == "anotar_motivo" })
        assertTrue("No plano era" !in body.said().last()["content"]!!.jsonPrimitive.content)
        assertFalse(floor.changer.reason(floor.session, "squat", "leve").changed)
    }

    @Test
    fun anEmergencyStopsWithoutAWordFromTheAi() = runBlocking {
        val floor = TestFloor(Sample.session())
        calls("parar_treino" to "{}")
        assertNull(brain.turn(floor, "tô vendo tudo preto", emptyList()) {})
        assertTrue(floor.stopped)
        assertEquals(1, web.requestCount)
    }

    @Test
    fun everythingSaidInTheWorkoutGoesAlong() = runBlocking {
        calls("so_conversar" to "{}")
        words("Falei.")
        val before = listOf(
            Exchange("tá pesado", "Baixei.", listOf("Agachamento livre: 80 kg → 72 kg")),
            Exchange(event = "Ela desfez, e não vale mais: Agachamento livre: 80 kg → 72 kg"),
            Exchange("quero descansar mais"),
            Exchange("e a flexora?", "Vem depois."),
        )
        brain.turn(TestFloor(Sample.session()), "o que eu te disse antes?", before) {}
        val told = sent().said().drop(1).map { it["role"]!!.jsonPrimitive.content to it["content"]!!.jsonPrimitive.content }
        assertEquals(listOf("user", "assistant", "user", "assistant", "user"), told.map { it.first })
        assertTrue("tá pesado" in told[0].second && told[1].second == "Baixei.")
        assertTrue("What changed, what was taken back and what got no answer", listOf("72 kg", "Ela desfez", "quero descansar mais", "não chegou", "e a flexora?").all { it in told[2].second })
        assertTrue("o que eu te disse antes?" in told[4].second && "TREINO:" in told[4].second && "ANOTOU" !in told[4].second)
    }

    @Test
    fun theAiOnlyGetsToPickFromWhatCanBeDone() = runBlocking {
        val floor = TestFloor(Sample.session())
        calls("so_conversar" to "{}")
        words(Feeling.calm("Hora de voltar."))
        brain.turn(floor, "quanto falta?", listOf(Exchange("oi", "oi"))) {}
        val body = sent()
        val swap = body["tools"]!!.jsonArray.map { it.jsonObject["function"]!!.jsonObject }.first { it["name"]!!.jsonPrimitive.content == "trocar_exercicio" }
        val options = swap["parameters"]!!.jsonObject["properties"]!!.jsonObject["entra"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue(options.isNotEmpty() && "leg-press" !in options)
        assertTrue(options.all { floor.catalog[it] != null })
        assertTrue("Punho" in body.said().last()["content"]!!.jsonPrimitive.content)
    }
}

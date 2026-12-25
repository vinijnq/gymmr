package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real client against a server that answers the way Mistral does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MistralTest {
    private val server = MockWebServer()
    private lateinit var brain: MistralBrain
    private lateinit var mistral: Mistral

    @Before
    fun start() {
        server.start()
        mistral = Mistral(object : Door {
            override val url = "http://127.0.0.1:${server.port}"
            override suspend fun token() = "token"
        })
        brain = MistralBrain(mistral)
    }

    @After
    fun stop() = server.close()

    private fun events(vararg data: String) = MockResponse.Builder().body(data.joinToString("") { "data: $it\n\n" }).build()
    private fun piece(text: String) = """{"choices":[{"delta":{"content":${JsonPrimitive(text)}}}]}"""

    /** The way Mistral sends it: the arguments whole, in a string. */
    private fun call(arguments: String) = buildJsonObject {
        putJsonArray("choices") {
            addJsonObject {
                putJsonObject("delta") {
                    putJsonArray("tool_calls") {
                        addJsonObject {
                            put("id", "call1")
                            put("index", 0)
                            putJsonObject("function") { put("name", "anotar"); put("arguments", arguments) }
                        }
                    }
                }
            }
        }
    }.toString()

    private fun notes(learned: String = "") = """{"learned":[$learned],"replaces":[],"unknown":[],"urgent":false,"stop":false}"""
    private val months = """{"field":"trainingMonths","value":24,"sure":true}"""
    private fun sent() = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
    private val JsonObject.choice get() = getValue("tool_choice").jsonPrimitive.content
    private val JsonObject.last get() = getValue("messages").jsonArray.last().jsonObject

    private val ask = plan(Profile()).first()
    private val fine = Checked(Profile(), listOf("Tempo de treino: 2 anos"), emptyList(), false, ask, emptyList())
    private val refusing = Checked(Profile(), emptyList(), listOf("Tempo por treino (minutes): não serve 5"), false, ask, emptyList())
    private val talk = Conversation(listOf(Line(Speaker.Coach, "Há quanto tempo?"), Line(Speaker.Athlete, "Treino há 2 anos")), asking = listOf("trainingMonths"))

    private fun turn(
        profile: Profile = Profile(), conversation: Conversation = talk, checked: Checked? = null, guess: Checked? = null, keep: (Notes) -> Checked = { fine },
        onSay: (String) -> Unit = {}, onSaid: (String) -> Unit = {},
    ) = runBlocking { brain.turn(profile, conversation, checked, guess, keep, onSay, onSaid) }

    @Test
    fun notesAreCheckedBeforeAnythingIsSaid() {
        server.enqueue(events("""{"choices":[{"delta":{"content":[{"type":"thinking","thinking":[{"type":"text","text":"hmm"}]}]}}]}""", call(notes(months)), "[DONE]"))
        server.enqueue(events(piece("[emotion=calm]Entendi, o om"), piece("bro te parou. [emotion=cur"), piece("ious]Dói quando?"), "[DONE]"))
        val order = mutableListOf<String>()
        val said = turn(keep = { order += "kept ${it.learned.single().field}"; fine }, onSay = { order += it }, onSaid = { order += it })

        assertEquals("[emotion=calm]Entendi, o ombro te parou. [emotion=curious]Dói quando?", said)
        assertEquals(listOf("kept trainingMonths", "Entendi, o om", "Entendi, o ombro te parou.", "Entendi, o ombro te parou. Dói quando?", said), order)

        val first = sent()
        assertEquals("mistral-5-flash", first["model"]!!.jsonPrimitive.content)
        assertEquals("any", first.choice)
        assertEquals("gymmr-notes", first["prompt_cache_key"]!!.jsonPrimitive.content)
        assertTrue("Treino há 2 anos" in first.last["content"].toString())
        val second = sent()
        assertEquals("none", second.choice)
        assertTrue("O APP ANOTOU: Tempo de treino: 2 anos" in second.last["content"]!!.jsonPrimitive.content)
        // Whoever speaks was never told how to take notes, or it would do it out loud.
        assertFalse("learned" in second["messages"].toString())
        assertEquals("gymmr-speech", second["prompt_cache_key"]!!.jsonPrimitive.content)
    }

    /** Mistral only reuses what is the same from the very start, so nothing about anybody may come before the rules end. */
    @Test
    fun everybodyStartsWithTheSameWords() {
        val starts = People.take(2).map { person ->
            server.enqueue(events(call(notes()), "[DONE]"))
            server.enqueue(events(piece("Fechou. Dói quando?"), "[DONE]"))
            turn(profile = person.screens, conversation = talk.copy(lines = talk.lines + Line(Speaker.Athlete, person.way)))
            List(2) { sent().let { it["tools"] to it["messages"]!!.jsonArray.first() } }
        }
        assertEquals(starts[0], starts[1])
    }

    /** What was said stays where it was, so the next message reuses it too. */
    @Test
    fun theConversationOnlyGrowsAtTheEnd() {
        fun spoken(lines: List<Line>): List<Any> {
            server.enqueue(events(piece("Fechou. Dói quando?"), "[DONE]"))
            turn(conversation = Conversation(lines), checked = fine)
            return sent()["messages"]!!.jsonArray.toList()
        }
        val lines = listOf(Line(Speaker.Coach, "Oi"), Line(Speaker.Athlete, "Oi"), Line(Speaker.Coach, "Dói?"), Line(Speaker.Athlete, "Dói"))
        val before = spoken(lines.take(2)).dropLast(1)
        assertEquals(before, spoken(lines).take(before.size))
    }

    @Test
    fun whatIsRefusedGoesBackToBeFixed() {
        server.enqueue(events(call(notes()), "[DONE]"))
        server.enqueue(events(call(notes(months)), "[DONE]"))
        server.enqueue(events(piece("Fechou. Dói quando?"), "[DONE]"))
        var times = 0
        assertEquals("Fechou. Dói quando?", turn(keep = { if (times++ == 0) refusing else fine }))
        assertEquals(2, times)
        sent()
        val fix = sent()
        assertEquals("any", fix.choice)
        assertEquals("tool", fix.last["role"]!!.jsonPrimitive.content)
        assertTrue("RECUSADO: Tempo por treino (minutes): não serve 5" in fix.last["content"]!!.jsonPrimitive.content)
        assertEquals("none", sent().choice)
    }

    @Test
    fun whatCannotBeFixedDoesNotHoldUpTheConversation() {
        repeat(2) { server.enqueue(events(call(notes()), "[DONE]")) }
        server.enqueue(events(piece("Fechou. Dói quando?"), "[DONE]"))
        assertEquals("Fechou. Dói quando?", turn(keep = { refusing }))
        repeat(2) { sent() }
        assertTrue("NÃO DEU PRA GUARDAR" in sent().last["content"]!!.jsonPrimitive.content)
    }

    @Test
    fun codeIsNeverSaid() {
        server.enqueue(events(piece("""{"learned":{"avoids": }} Fechou."""), "[DONE]"))
        val said = mutableListOf<String>()
        assertThrows(GarbledAnswer::class.java) { turn(checked = fine, onSay = { said += it }, onSaid = { said += it }) }
        assertEquals(emptyList<String>(), said)
    }

    /** Answers by what is asked for, since the two calls may come in any order. */
    private fun answerBoth() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                return when {
                    body.choice == "any" -> events(call(notes(months)), "[DONE]").newBuilder().headersDelay(300, TimeUnit.MILLISECONDS).build()
                    "O APP ANOTOU: Tempo de treino" in body["messages"].toString() -> events(piece("Sabendo?"), "[DONE]")
                    else -> events(piece("Apostando. "), piece("Dói "), piece("quando?"), "[DONE]")
                }
            }
        }
    }

    @Test
    fun wordsWrittenAheadAreHeldUntilTheNotesAgree() {
        answerBoth()
        val order = mutableListOf<String>()
        val guess = Checked(Profile(), listOf("o que ela disse"), emptyList(), false, ask, emptyList())
        turn(guess = guess, keep = { order += "kept"; fine }, onSay = { order += it }, onSaid = { order += "said $it" })
        assertEquals(listOf("kept", "said Apostando. Dói quando?"), order)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun wordsForAWrongGuessAreNeverHeard() {
        answerBoth()
        val other = Checked(Profile(), emptyList(), emptyList(), false, plan(Profile()).last(), emptyList())
        val said = mutableListOf<String>()
        assertEquals("Sabendo?", turn(guess = other, onSay = { said += it }, onSaid = { said += it }))
        assertTrue(said.none { "Apostando" in it })
    }

    /** A tap says it all, so the words come in half the time. */
    @Test
    fun aTapNeedsNoNotes() {
        server.enqueue(events(piece("Fechou. Dói quando?"), "[DONE]"))
        assertEquals("Fechou. Dói quando?", turn(checked = fine))
        val only = sent()
        assertEquals("none", only.choice)
        assertTrue("O APP ANOTOU" in only.last["content"]!!.jsonPrimitive.content)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun theContextSaysWhatIsKnownFromWhereAndWhatIsLeft() {
        val profile = Profile().with(Fields.Sleep, 7.0).with(Fields.Sports, listOf("Futebol")).with(Fields.Experience, 24.0).skip(Fields.WhyNow)
        val lines = listOf(Line(Speaker.Coach, "Faz esporte?"), Line(Speaker.Athlete, "Futebol", learned = listOf("sports")), Line(Speaker.Coach, "E cirurgia?"), Line(Speaker.Athlete, "não"))
        val conversation = Conversation(lines, asking = listOf("surgeries"), tries = mapOf("sports" to 1, "surgeries" to 1))
        val text = Briefing.toSay(conversation, Checked(profile, listOf("Outros esportes: Futebol"), emptyList(), false, ask, emptyList()))
        fun after(title: String) = text.substringAfter(title)
        assertTrue("Sono (sleepHours): 7 horas" in after("JÁ SABE, DAS TELAS").substringBefore("JÁ SABE, DA CONVERSA"))
        assertTrue("Outros esportes (sports): Futebol" in after("JÁ SABE, DA CONVERSA"))
        assertTrue("Por que agora" in after("PULOU").lines().first())
        assertTrue("Outros esportes" in after("JÁ PERGUNTADO").lines().first())
        val open = after("AINDA FALTA").lines().first()
        assertTrue("Cirurgias" in open && listOf("Outros esportes", "Por que agora", "Sono").none { it in open })
        assertTrue(ask.note in text)

        val notes = Briefing.toNote(profile, conversation, LocalDate.of(2027, 1, 4))
        assertTrue(notes.startsWith("HOJE: 2027-01-04, segunda-feira"))
        assertTrue(notes.endsWith("PERGUNTA: E cirurgia? [surgeries]\nMENSAGEM DA PESSOA: não"))
    }

    @Test
    fun everythingThatGoesWrongIsAnIOException() {
        val broken = listOf(
            listOf(MockResponse.Builder().code(500).build()),
            listOf(events(piece("Oi"))),
            listOf(events("[DONE]")),
            listOf(events(call("""{"learned": ["""), "[DONE]")),
            listOf(events(call("""{"other": []}"""), "[DONE]")),
            listOf(events("not json")),
            listOf(events(call(notes()), "[DONE]"), events("[DONE]")),
        )
        broken.forEach { responses ->
            responses.forEach(server::enqueue)
            assertThrows(IOException::class.java) { turn() }
        }
    }

    @Test
    fun speechComesInChunks() = runBlocking {
        fun audio(data: String) = buildJsonObject { put("type", "speech.audio.delta"); put("audio_data", data) }.toString()
        server.enqueue(events(audio("AAAA"), audio("BBBB"), """{"type":"speech.audio.done"}"""))
        val chunks = mutableListOf<String>()
        mistral.speech("Bora") { chunks += it }
        assertEquals(listOf("AAAA", "BBBB"), chunks)
    }
}

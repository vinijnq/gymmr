package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.IOException
import java.time.LocalDate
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
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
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

/** The real client against a server that answers the way ours does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiApiTest {
    private val server = MockWebServer()
    private lateinit var brain: ChatBrain
    private lateinit var ai: AiApi

    @Before
    fun start() {
        server.start()
        ai = AiApi(object : Door {
            override val url = "http://127.0.0.1:${server.port}"
            override suspend fun token() = "token"
        })
        brain = ChatBrain(ai)
    }

    @After
    fun stop() = server.close()

    private fun events(vararg data: String) = MockResponse.Builder().body(data.joinToString("") { "data: $it\n\n" }).build()
    private fun piece(text: String) = """{"choices":[{"delta":{"content":${JsonPrimitive(text)}}}]}"""

    /** The arguments whole, in a string. */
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

    private fun notes(learned: String = "") = """{"each":["treino há 2 anos > trainingMonths 24"],"learned":[$learned],"replaces":[],"unknown":[],"urgent":false,"stop":false}"""
    private val months = """{"field":"trainingMonths","value":24,"sure":true}"""
    private fun sent() = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
    private val JsonObject.choice get() = getValue("tool_choice").jsonPrimitive.content
    private val JsonObject.last get() = getValue("messages").jsonArray.last().jsonObject

    private val ask = plan(Profile()).first()
    private val fine = Checked(Profile(), listOf("Tempo de treino: 2 anos"), emptyList(), false, ask, emptyList())
    private val refusing = Checked(Profile(), emptyList(), listOf("Tempo por treino (minutes): não serve 5"), false, ask, emptyList())
    private val talk = Conversation(listOf(Line(Speaker.Coach, "Há quanto tempo?"), Line(Speaker.Athlete, "Treino há 2 anos")), asking = listOf("trainingMonths"))

    private fun turn(
        profile: Profile = Profile(), conversation: Conversation = talk, checked: Checked? = null, keep: (Notes) -> Checked = { fine },
        onSay: (String) -> Unit = {}, onSaid: (String) -> Unit = {},
    ) = runBlocking { brain.turn(profile, conversation, checked, keep, onSay, onSaid) }

    @Test
    fun notesAreCheckedBeforeAnythingIsSaid() {
        server.enqueue(events(call(notes(months)), "[DONE]"))
        server.enqueue(events(piece("[calm, caring] Entendi, o om"), piece("bro te parou. [cur"), piece("ious] Dói <emph"), piece("asis>quando</emphasis>?"), "[DONE]"))
        val order = mutableListOf<String>()
        val said = turn(keep = { order += "kept ${it.learned.single().field}"; fine }, onSay = { order += it }, onSaid = { order += it })

        assertEquals("[calm, caring] Entendi, o ombro te parou. [curious] Dói <emphasis>quando</emphasis>?", said)
        assertEquals(listOf("kept trainingMonths", "Entendi, o om", "Entendi, o ombro te parou.", "[calm, caring] Entendi, o ombro te parou.", "Entendi, o ombro te parou. Dói", "Entendi, o ombro te parou. Dói quando?", "[curious] Dói <emphasis>quando</emphasis>?"), order)

        val first = sent()
        // Which model answers is up to the server.
        assertEquals(setOf("messages", "tools", "tool_choice", "parallel_tool_calls"), first.keys)
        assertEquals("required", first.choice)
        assertTrue("Treino há 2 anos" in first.last["content"].toString())
        val second = sent()
        assertEquals("none", second.choice)
        assertTrue("O APP ANOTOU: Tempo de treino: 2 anos" in second.last["content"]!!.jsonPrimitive.content)
        // Whoever speaks was never told how to take notes, or it would do it out loud.
        assertFalse("learned" in second["messages"].toString())
        assertEquals(2, server.requestCount)
    }

    /** The provider only reuses what is the same from the very start, so nothing about anybody may come before the rules end. */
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
        assertEquals("required", fix.choice)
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

    private fun refuse(why: String, code: Int = 429) = MockResponse.Builder().code(code).body("""{"error":"$why"}""").build()

    /** What the person said is kept by then, so the question goes on in the app's own words instead of starting over. */
    @Test
    fun whenTheWordsGoWrongTheAppAsksForItself() {
        val gone = listOf(
            events(piece("""{"learned":{"avoids": }} Fechou."""), "[DONE]"), events(piece("Boa"), """{"error":"upstream"}"""), refuse("ai_busy"), refuse("upstream", 502),
        )
        gone.forEach { answer ->
            server.enqueue(events(call(notes(months)), "[DONE]"))
            server.enqueue(answer)
            val said = mutableListOf<String>()
            assertEquals(Feeling.curious(ask.opener), turn(onSaid = { said += it }))
            assertEquals(listOf(Feeling.curious(ask.opener)), said)
        }
        assertEquals("Nothing is asked twice", gone.size * 2, server.requestCount)
    }

    /** What was heard cannot be taken back, so it stays, and the app only asks what was left to ask. */
    @Test
    fun aSentenceThatWasHeardStaysWhenTheRestIsLost() {
        server.enqueue(events(call(notes(months)), "[DONE]"))
        server.enqueue(events(piece("[calm] Entendi. [curious] Dói"), """{"error":"upstream"}"""))
        val said = mutableListOf<String>()
        assertEquals("[calm] Entendi. ${Feeling.curious(ask.opener)}", turn(onSaid = { said += it }))
        assertEquals(listOf("[calm] Entendi.", Feeling.curious(ask.opener)), said)
    }

    @Test
    fun runningOutForTheDayIsNotHidden() {
        server.enqueue(events(call(notes(months)), "[DONE]"))
        server.enqueue(refuse("ai_quota"))
        val e = assertThrows(AiRefused::class.java) { turn() }
        assertEquals(Silence.Day, e.silence)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun aRecordingGoesOutWholeAndComesBackInWords() = runBlocking {
        server.enqueue(MockResponse.Builder().body("""{"text":" Durmo umas 6 horas "}""").build())
        assertEquals("Durmo umas 6 horas", ai.transcribe(CoachSenses.wav(ByteArray(32_000) { 1 })))
        val sent = server.takeRequest()
        assertEquals("/v1/audio/transcriptions", sent.url.encodedPath)
        val wav = sent.body!!
        assertEquals(32_044, wav.size)
        assertEquals("RIFF", wav.substring(0, 4).utf8())
        assertEquals("WAVEfmt ", wav.substring(8, 16).utf8())
        // 16,000 a second, in the order that the header of a WAV has it.
        assertEquals("803e0000", wav.substring(24, 28).hex())

        server.enqueue(refuse("ai_quota"))
        assertEquals(Silence.Day, assertThrows(AiRefused::class.java) { runBlocking { ai.transcribe(ByteArray(1)) } }.silence)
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
        val profile = Profile().with(Fields.Sleep, 7.0).with(Fields.Sports, listOf("Futebol")).with(Fields.Experience, 24.0)
        val lines = listOf(Line(Speaker.Coach, "Faz esporte?"), Line(Speaker.Athlete, "Futebol", learned = listOf("sports")), Line(Speaker.Coach, "E cirurgia?"), Line(Speaker.Athlete, "não"))
        val conversation = Conversation(lines, asking = listOf("surgeries"), tries = mapOf("sports" to 1, "surgeries" to 1), aside = setOf("whyNow"))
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
            listOf(events(call(notes()), "[DONE]"), events(piece("Oi"))),
            listOf(events("""{"error":"upstream"}""")),
        )
        broken.forEach { responses ->
            responses.forEach(server::enqueue)
            assertThrows(IOException::class.java) { turn() }
        }
    }
}

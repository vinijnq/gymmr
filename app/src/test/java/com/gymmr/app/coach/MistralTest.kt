package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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

    @Test
    fun readsAnAnswerWrittenInPieces() = runBlocking {
        server.enqueue(
            events(
                """{"choices":[{"delta":{"content":[{"type":"thinking","thinking":[{"type":"text","text":"hmm"}]}]}}]}""",
                piece("""{"say": "Entendi, o \"om"""),
                piece("""bro\" te parou. D\u00f3i quando?", "learned": [{"field": "trainingMonths", "value": 24, "sure": true}], """),
                piece(""""unknown": [], "asking": "injuries", "replies": ["Quando levanto o braço"], "urgent": false, "finished": false}"""),
                "[DONE]",
            ),
        )
        val seen = mutableListOf<String>()
        val said = mutableListOf<String>()
        val turn = brain.turn(Profile(), Conversation(listOf(Line(Speaker.Athlete, "Treino há 2 anos"))), { seen += it }, { said += it })

        assertEquals("""Entendi, o "ombro" te parou. Dói quando?""", turn.say)
        assertEquals(listOf(turn.say), said)
        assertEquals("""Entendi, o "om""", seen.first())
        assertEquals("trainingMonths", turn.learned.single().field)
        assertEquals("injuries", turn.asking)

        val request = server.takeRequest()
        assertEquals("Bearer token", request.headers["Authorization"])
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("mistral-5-nano", body["model"]!!.jsonPrimitive.content)
        assertTrue("Treino há 2 anos" in body["messages"].toString())
    }

    @Test
    fun knownAnswersGoAlongAndNamesDoNot() = runBlocking {
        server.enqueue(events(piece("""{"say":"Oi","learned":[],"unknown":[],"asking":null,"replies":[],"urgent":false,"finished":false}"""), "[DONE]"))
        brain.turn(Profile().with(Fields.Sleep, 7.0), Conversation(), {}, {})
        val sent = server.takeRequest().body!!.utf8()
        assertTrue("""\"sleepHours\":7.0""" in sent)
    }

    @Test
    fun everythingThatGoesWrongIsAnIOException() {
        val broken = listOf(
            MockResponse.Builder().code(500).build(),
            events(piece("""{"say": "Oi""")),
            events(piece("""{"say": "Oi"""), "[DONE]"),
            events(piece("""{"learned": []}"""), "[DONE]"),
            events("not json"),
        )
        broken.forEach { response ->
            server.enqueue(response)
            assertThrows(IOException::class.java) { runBlocking { brain.turn(Profile(), Conversation(), {}, {}) } }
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

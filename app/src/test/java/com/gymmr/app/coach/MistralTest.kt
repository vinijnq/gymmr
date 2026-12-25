package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

    private val nothing = """{"learned":[],"unknown":[],"asking":null,"replies":[],"urgent":false,"finished":false}"""
    private fun sent() = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject

    @Test
    fun wordsComeInPiecesAndNotesWithThem() = runBlocking {
        server.enqueue(
            events(
                """{"choices":[{"delta":{"content":[{"type":"thinking","thinking":[{"type":"text","text":"hmm"}]}]}}]}""",
                piece("[emotion=calm]Entendi, o om"),
                piece("bro te parou. [emotion=cur"),
                piece("ious]Dói quando?"),
                call(
                    """{"learned":[{"field":"trainingMonths","value":24,"sure":true}],"unknown":[],"asking":"injuries",""" +
                        """"replies":["Quando levanto o braço"],"urgent":false,"finished":false}""",
                ),
                "[DONE]",
            ),
        )
        val seen = mutableListOf<String>()
        val said = mutableListOf<String>()
        val turn = brain.turn(Profile(), Conversation(listOf(Line(Speaker.Athlete, "Treino há 2 anos"))), { seen += it }, { said += it })

        assertEquals("Entendi, o ombro te parou. Dói quando?", turn.say)
        assertEquals(listOf("Entendi, o om", "Entendi, o ombro te parou.", turn.say), seen)
        assertEquals(listOf("[emotion=calm]Entendi, o ombro te parou. [emotion=curious]Dói quando?"), said)
        assertEquals("trainingMonths", turn.learned.single().field)
        assertEquals("injuries", turn.asking)

        val request = server.takeRequest()
        assertEquals("Bearer token", request.headers["Authorization"])
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("mistral-5-flash", body["model"]!!.jsonPrimitive.content)
        assertTrue("Treino há 2 anos" in body["messages"].toString())
    }

    @Test
    fun notesWithoutWordsAskForTheWords() = runBlocking {
        server.enqueue(events(call(nothing.replace("null", "\"minutes\"")), "[DONE]"))
        server.enqueue(events(piece("Quanto tempo tu tem?"), "[DONE]"))
        val turn = brain.turn(Profile(), Conversation(), {}, {})
        assertEquals("Quanto tempo tu tem?", turn.say)
        assertEquals("minutes", turn.asking)
        sent()
        val second = sent()
        assertEquals("none", second["tool_choice"]!!.jsonPrimitive.content)
        assertEquals("tool", second["messages"]!!.jsonArray.last().jsonObject["role"]!!.jsonPrimitive.content)
    }

    @Test
    fun wordsWithoutNotesAskForTheNotes() = runBlocking {
        server.enqueue(events(piece("Quanto tempo tu tem?"), "[DONE]"))
        server.enqueue(events(call(nothing.replace("null", "\"minutes\"")), "[DONE]"))
        val said = mutableListOf<String>()
        val turn = brain.turn(Profile(), Conversation(), {}, { said += it })
        assertEquals("minutes", turn.asking)
        // What was already said is not said twice.
        assertEquals(listOf("Quanto tempo tu tem?"), said)
        sent()
        assertEquals("any", sent()["tool_choice"]!!.jsonPrimitive.content)
    }

    @Test
    fun knownAnswersGoAlongAndNamesDoNot() = runBlocking {
        server.enqueue(events(piece("Oi"), call(nothing), "[DONE]"))
        brain.turn(Profile().with(Fields.Sleep, 7.0), Conversation(), {}, {})
        assertTrue("""\"sleepHours\":7.0""" in server.takeRequest().body!!.utf8())
    }

    @Test
    fun everythingThatGoesWrongIsAnIOException() {
        val broken = listOf(
            MockResponse.Builder().code(500).build(),
            events(piece("Oi")),
            events("[DONE]"),
            events(piece("Oi"), call("""{"learned": ["""), "[DONE]"),
            events(piece("Oi"), call("""{"learned": []}""").replace("learned", "other"), "[DONE]"),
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

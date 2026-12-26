package com.gymmr.app.coach

import java.io.File
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Buffer
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The real client against a server that answers the way ours does. */
class SpeechTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val shelf by lazy { Shelf(File(folder.root, "voice")) }
    private val player = FakePlayer()
    private val speech by lazy {
        Speech(
            object : Door {
                override val url = "http://127.0.0.1:${server.port}"
                override suspend fun token() = "token"
            },
            shelf, player,
        )
    }

    private class FakePlayer : Player {
        val recordings = mutableListOf<ByteArray>()
        val rates = mutableListOf<Int>()
        val chunks = mutableListOf<ByteArray>()
        val started = CompletableDeferred<Unit>()
        var broken = false
        override suspend fun recording(file: File) {
            if (broken) throw IOException("Broken").also { broken = false }
            recordings += file.readBytes()
        }
        override suspend fun samples(rate: Int, samples: ReceiveChannel<ByteArray>) {
            rates += rate
            for (chunk in samples) {
                chunks += chunk
                started.complete(Unit)
            }
        }
    }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun answer(type: String, bytes: ByteArray) = MockResponse.Builder().addHeader("Content-Type", type)
    private fun recorded(bytes: ByteArray) = answer("audio/mpeg", bytes).body(Buffer().write(bytes)).build()

    @Test
    fun aRecordingPlaysAndTheNextTimeItIsAlreadyHere() = runBlocking {
        val mp3 = byteArrayOf(1, 2, 3)
        server.enqueue(recorded(mp3))
        repeat(2) { speech.say("[calm] Descansa.", CoachVoice.MaleOne) }
        assertEquals(2, player.recordings.size)
        player.recordings.forEach { assertArrayEquals(mp3, it) }
        assertEquals(1, server.requestCount)
        val request = server.takeRequest()
        assertEquals("Bearer token", request.headers["Authorization"])
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("[calm] Descansa.", body["input"]!!.jsonPrimitive.content)
        assertEquals("masculina1", body["voice"]!!.jsonPrimitive.content)

        // Another voice is another recording.
        server.enqueue(recorded(byteArrayOf(4)))
        speech.say("[calm] Descansa.", CoachVoice.Female)
        assertEquals(2, server.requestCount)
    }

    /** Answers like the server does, and keeps what the phone sent. */
    private class Line(private val answers: (WebSocket) -> Unit) : WebSocketListener() {
        val heard = Collections.synchronizedList(mutableListOf<String>())
        override fun onMessage(webSocket: WebSocket, text: String) {
            heard += text
            if ("end" in text) answers(webSocket)
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
    }

    private suspend fun tell(vararg pieces: String): Int {
        var starts = 0
        val text = Channel<String>(Channel.UNLIMITED)
        pieces.forEach { text.send(it) }
        text.close()
        speech.tell(text, CoachVoice.Female) { starts++ }
        return starts
    }

    @Test
    fun anAnswerIsSaidInOneGoAsItIsWritten() = runBlocking {
        val line = Line {
            it.send("""{"by":"inworld","rate":24000}""")
            it.send(byteArrayOf(1, 2).toByteString())
            it.send(byteArrayOf(3, 4).toByteString())
            it.close(1000, null)
        }
        server.enqueue(MockResponse.Builder().webSocketUpgrade(line).build())
        assertEquals(1, tell("[calm] Baixei.", "Vai com calma."))
        assertEquals(listOf("""{"voice":"feminina"}""", """{"text":"[calm] Baixei."}""", """{"text":"Vai com calma."}""", """{"end":true}"""), line.heard)
        assertEquals("/v1/audio/live", server.takeRequest().url.encodedPath)
        assertEquals(listOf(24_000), player.rates)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), player.chunks.reduce(ByteArray::plus))
        assertEquals("inworld", shelf.by)
        assertNull("An answer is about one person, and is not kept", shelf.find("[calm] Baixei. Vai com calma.", CoachVoice.Female))
    }

    @Test
    fun withNobodyOnTheLineItIsSaidTheUsualWay() = runBlocking {
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(recorded(byteArrayOf(7)))
        assertEquals(1, tell("Baixei.", "Vai com calma."))
        server.takeRequest()
        assertEquals("Baixei. Vai com calma.", Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject["input"]!!.jsonPrimitive.content)
        assertArrayEquals(byteArrayOf(7), player.recordings.single())
    }

    /** Two companies sound like two people, so a recording by one never plays between the words of the other. */
    @Test
    fun aRecordingByAnotherCompanyIsNotUsed() = runBlocking {
        server.enqueue(recorded(byteArrayOf(1)))
        speech.say("Boa.", CoachVoice.Female)
        shelf.by = "inworld"
        assertNull(shelf.find("Boa.", CoachVoice.Female))
        server.enqueue(answer("audio/pcm;rate=24000", ByteArray(2)).addHeader("x-voice", "inworld").body(Buffer().write(byteArrayOf(5, 6))).build())
        repeat(2) { speech.say("Boa.", CoachVoice.Female) }
        assertEquals(2, server.requestCount)
        assertEquals("What was heard last says who it is after a restart", "inworld", Shelf(File(folder.root, "voice")).by)
    }

    @Test
    fun samplesPlayAsTheyComeAtTheirOwnRateAndAreKept() = runBlocking {
        val pcm = ByteArray(20_001) { it.toByte() }
        // Odd pieces, so samples arrive cut in half.
        server.enqueue(answer("audio/pcm;rate=44100;channels=1", pcm).chunkedBody(Buffer().write(pcm), 777).build())
        speech.say("Entendi.", CoachVoice.Female)
        assertTrue(player.chunks.size > 1)
        assertTrue(player.chunks.all { it.size % 2 == 0 })
        assertArrayEquals(pcm.copyOf(20_000), player.chunks.reduce(ByteArray::plus))

        player.chunks.clear()
        speech.say("Entendi.", CoachVoice.Female)
        assertEquals(1, server.requestCount)
        assertEquals(listOf(44_100, 44_100), player.rates)
        assertArrayEquals(pcm.copyOf(20_000), player.chunks.reduce(ByteArray::plus))
    }

    @Test
    fun halfASentenceIsNotKept() {
        val pcm = ByteArray(40_000)
        server.enqueue(answer("audio/pcm;rate=44100", pcm).body(Buffer().write(pcm)).onResponseBody(SocketEffect.ShutdownConnection).build())
        assertThrows(IOException::class.java) { runBlocking { speech.say("Entendi.", CoachVoice.Female) } }
        assertNull(shelf.find("Entendi.", CoachVoice.Female))
        assertEquals(0, File(folder.root, "voice").list()!!.size)
    }

    @Test
    fun cuttingItShortLeavesNothingBehind() = runBlocking {
        val pcm = ByteArray(400_000)
        server.enqueue(answer("audio/pcm;rate=44100", pcm).body(Buffer().write(pcm)).throttleBody(20_000, 100, java.util.concurrent.TimeUnit.MILLISECONDS).build())
        val saying = async { speech.say("Entendi.", CoachVoice.Female) }
        player.started.await()
        saying.cancelAndJoin()
        assertNull(shelf.find("Entendi.", CoachVoice.Female))
    }

    @Test
    fun aDamagedRecordingIsFetchedAgain() = runBlocking {
        server.enqueue(recorded(byteArrayOf(1)))
        server.enqueue(recorded(byteArrayOf(2)))
        speech.say("Boa.", CoachVoice.Female)
        player.broken = true
        speech.say("Boa.", CoachVoice.Female)
        assertArrayEquals(byteArrayOf(2), player.recordings.last())
    }

    @Test
    fun everythingThatGoesWrongIsAnIOException() {
        listOf(MockResponse.Builder().code(503).build(), answer("text/html", ByteArray(0)).body("oi").build(), answer("audio/pcm", ByteArray(0)).body("oi").build()).forEach {
            server.enqueue(it)
            assertThrows(IOException::class.java) { runBlocking { speech.say("Oi.", CoachVoice.Female) } }
        }
        server.enqueue(MockResponse.Builder().body("nope").build())
        assertThrows(IOException::class.java) { runBlocking { speech.pick("done.calm") } }
    }

    @Test
    fun linesVaryAndAreAskedForOnce() = runBlocking {
        server.enqueue(MockResponse.Builder().body("""{"done.calm":["Boa.","Isso."],"set:1":["Primeira."]}""").build())
        val picks = List(10) { speech.pick("done.calm") }
        picks.zipWithNext { a, b -> assertTrue(a != b) }
        assertEquals("Primeira.", speech.pick("set:1"))
        assertEquals("Primeira.", speech.pick("set:1"))
        assertNull(speech.pick("nothing"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun whatHasToStartAtOnceIsFetchedBeforehandAndOnlyPickedOnceItIsHere() = runBlocking {
        server.enqueue(MockResponse.Builder().body("""{"thinking":["Deixa eu ver.","Hum."]}""").build())
        assertNull(speech.pick("thinking", ready = CoachVoice.Female))
        repeat(2) { server.enqueue(recorded(byteArrayOf(1))) }
        speech.prepare("thinking", CoachVoice.Female)
        assertEquals("Without a sound", 0, player.recordings.size)
        val picks = List(6) { speech.pick("thinking", ready = CoachVoice.Female) }
        picks.zipWithNext { a, b -> assertTrue(a != null && a != b) }
        speech.say(picks.last()!!, CoachVoice.Female)
        speech.prepare("thinking", CoachVoice.Female)
        assertEquals("The lines, and each of the two once", 3, server.requestCount)
        assertNull(speech.pick("thinking", ready = CoachVoice.MaleOne))
    }

    @Test
    fun theShelfMakesRoomAndForgets() {
        val small = Shelf(File(folder.root, "small"), room = 25)
        fun keep(text: String, age: Long) = small.keep(small.draft().apply { writeBytes(ByteArray(10)) }, text, CoachVoice.Female, "mp3")
            .also { it.setLastModified(System.currentTimeMillis() - age) }
        keep("a", 3_000)
        keep("b", 2_000)
        // Hearing it again makes it the newest.
        assertNotNull(small.find("a", CoachVoice.Female))
        keep("c", 0)
        assertNull(small.find("b", CoachVoice.Female))
        assertNotNull(small.find("a", CoachVoice.Female))
        small.clear()
        assertNull(small.find("a", CoachVoice.Female))
    }
}

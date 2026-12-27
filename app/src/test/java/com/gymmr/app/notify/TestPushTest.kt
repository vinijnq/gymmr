package com.gymmr.app.notify

import com.gymmr.app.coach.Door
import com.gymmr.app.coach.NoSession
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Somebody looks for a fault with this, so each answer has to say the right thing. */
class TestPushTest {
    private val server = MockWebServer()
    private var tokens = ArrayDeque(listOf("old", "new"))
    private val door = object : Door {
        override val url get() = "http://127.0.0.1:${server.port}"
        override suspend fun token() = tokens.firstOrNull() ?: throw NoSession()
        override fun expired() { tokens.removeFirst() }
    }

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun ask(code: Int, body: String): TestPush {
        server.enqueue(MockResponse.Builder().code(code).body(body).build())
        return runBlocking { askForPush(door, "phone") }
    }

    private fun says(words: String, seconds: Int, test: TestPush) {
        assertTrue(test.words, words in test.words)
        assertEquals(seconds, test.seconds)
    }

    @Test
    fun theServerCountsTheTime() {
        says("Pedido aceito", 30, ask(200, """{"seconds":30}"""))
        val request = server.takeRequest()
        assertEquals("/v1/push/test", request.url.encodedPath)
        assertEquals("Bearer old", request.headers["Authorization"])
        assertEquals("""{"token":"phone"}""", request.body?.utf8())
        says("Já tem um a caminho", 12, ask(429, """{"error":"waiting","seconds":12}"""))
    }

    @Test
    fun whatIsInTheWayIsSaid() {
        says("desligado no servidor", 0, ask(503, """{"error":"push_off"}"""))
        says("não conhece este celular", 0, ask(409, """{"error":"unknown_phone"}"""))
        says("Firebase recusou", 0, ask(502, """{"error":"firebase"}"""))
        says("Falta o redeploy", 0, ask(404, "404 Not Found"))
        // The proxy, when the server behind it is not there.
        says("erro 404", 0, ask(404, "404 page not found\n"))
        says("erro 502", 0, ask(502, "Bad Gateway"))
        server.close()
        says("Não consegui falar", 0, runBlocking { askForPush(door, "phone") })
    }

    @Test
    fun anOldSessionIsTradedOnce() {
        server.enqueue(MockResponse.Builder().code(401).body("""{"error":"unauthorized"}""").build())
        says("Pedido aceito", 30, ask(200, """{"seconds":30}"""))
        server.takeRequest()
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
        // And with nothing to trade it for, it takes signing in again.
        says("entra de novo", 0, ask(401, """{"error":"unauthorized"}"""))
    }
}

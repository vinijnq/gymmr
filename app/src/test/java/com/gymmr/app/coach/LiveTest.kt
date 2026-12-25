package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Against Mistral itself, which costs money. Only runs with `MISTRAL_API_KEY` set. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveTest {
    private val key = System.getenv("MISTRAL_API_KEY").orEmpty()
    private val mistral = Mistral(object : Door {
        override val url = "https://api.mistral.ai"
        override suspend fun token() = key
    })

    @Before
    fun needsAKey() = assumeTrue(key.isNotEmpty())

    @Test
    fun oneAnswerFillsInSeveralFields() = runBlocking {
        val lines = listOf(Line(Speaker.Coach, "Há quanto tempo tu treina?"), Line(Speaker.Athlete, "Treino há 2 anos mas parei por causa do ombro"))
        var profile = Profile()
        val said = MistralBrain(mistral).turn(
            profile, Conversation(lines, asking = listOf("trainingMonths")), checked = null, guess = null,
            keep = { notes ->
                notes.learned.forEach { fact -> Fields[fact.field]?.let { field -> profile.learn(field, fact.value, fact.sure)?.let { profile = it } } }
                Checked(profile, notes.learned.map { it.field }, emptyList(), notes.urgent, plan(profile).first(), emptyList())
            },
            onSay = {}, onSaid = {},
        )
        assertEquals(24.0, profile[Fields.Experience])
        assertTrue((profile[Fields.Injuries].orEmpty() + profile[Fields.QuitBefore].orEmpty()).any { it.contains("ombro", ignoreCase = true) })
        assertTrue(said, said.asks())
    }

    @Test
    fun speaks() = runBlocking {
        var size = 0
        mistral.speech("Bora treinar.") { size += it.length }
        assertTrue(size > 10_000)
    }
}

package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Changer
import com.gymmr.app.training.Floor
import com.gymmr.app.training.MistralGymBrain
import com.gymmr.app.training.Outcome
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Session
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    /** The five things people say the most in the middle of a workout. */
    @Test
    fun theCoachReallyChangesTheWorkout() = runBlocking {
        class Gym(override var session: Session) : Floor {
            override val catalog = Catalog.of(RuntimeEnvironment.getApplication())
            override val profile = Sample.Athlete
            override val book = Sample.book()
            override val changer = Changer(catalog, Sample.Gym, profile, emptyList())
            override val now = System.currentTimeMillis()
            var stopped = false
            override fun apply(outcome: Outcome) { session = outcome.session }
            override fun stop() { stopped = true }
        }
        suspend fun say(text: String) = Gym(Sample.session()).also { gym ->
            val start = System.currentTimeMillis()
            val answer = MistralGymBrain(mistral).turn(gym, text, emptyList()) {}
            println("$text\n  ${gym.session.changes}\n  $answer (${System.currentTimeMillis() - start} ms)")
        }
        val before = Sample.session().blocks
        assertTrue(say("tem como diminuir a carga?").session.current!!.kg < 80)
        assertTrue(say("tem como fazer menos repetições?").session.current!!.reps < 8)
        assertNotEquals("squat", say("o aparelho tá ocupado").session.current!!.id)
        assertTrue(say("tá doendo o joelho").session.pains.isNotEmpty())
        assertTrue(say("tô com pouco tempo, só mais 20 minutos").session.blocks.sumOf { it.sets } < before.sumOf { it.sets })
        assertEquals("A question changes nothing", emptyList<String>(), say("quantas séries faltam?").session.changes)
        assertTrue(say("minha vista escureceu e quase caí").stopped)
    }
}

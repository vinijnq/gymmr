package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Changer
import com.gymmr.app.training.ChatGymBrain
import com.gymmr.app.training.Floor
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

internal class LiveDoor(override val url: String) : Door {
    override suspend fun token() = requireNotNull(System.getenv("GYMMR_SESSION_TOKEN"))
}

/** Uses the configured account's daily quota. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveTest {
    private val url = System.getenv("GYMMR_SERVER").orEmpty()
    private val ai by lazy { AiApi(LiveDoor(url)) }

    @Before
    fun needsAServer() = assumeTrue(url.isNotEmpty() && !System.getenv("GYMMR_SESSION_TOKEN").isNullOrBlank())

    @Test
    fun oneAnswerFillsInSeveralFields() = runBlocking {
        val lines = listOf(Line(Speaker.Coach, "Há quanto tempo você treina?"), Line(Speaker.Athlete, "Treino há 2 anos mas parei por causa do ombro"))
        var profile = Profile()
        val said = ChatBrain(ai).turn(
            profile, Conversation(lines, asking = listOf("trainingMonths")), checked = null,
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
            val answer = ChatGymBrain(ai).turn(gym, text, emptyList()) {}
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

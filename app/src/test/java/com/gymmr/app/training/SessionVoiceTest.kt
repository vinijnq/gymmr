package com.gymmr.app.training

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Tone
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What is heard during a workout, and what gives way to what. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionVoiceTest {
    /** Everything it starts to say goes on until somebody cuts it short. */
    private class SlowVoice : Voice {
        val heard = mutableListOf<String>()
        val cut = mutableListOf<String>()
        val prepared = mutableListOf<String>()
        var ending = CompletableDeferred<Unit>()
        private suspend fun play(what: String) {
            heard += what
            try {
                ending.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                cut += what
                throw e
            }
        }
        override suspend fun say(text: String, voice: CoachVoice) = play(text)
        override suspend fun cue(moment: String, voice: CoachVoice, ready: Boolean) = play(if (ready) "$moment, at once" else moment)
        override suspend fun prepare(moment: String, voice: CoachVoice) { prepared += "$moment ${voice.id}" }
        override suspend fun listen(onOver: () -> Unit): String = awaitCancellation()
        override fun stop() = Unit
        override fun forget() = Unit
    }

    private class SlowBrain : GymBrain {
        var answer = CompletableDeferred<String?>()
        var before = emptyList<Exchange>()
        var first: (Floor) -> Unit = {}
        override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit) =
            answer.also { this.before = before; first(floor) }.await().also { if (it == null) floor.stop() else onSaid(it) }
    }

    private val voice = SlowVoice()
    private val brain = SlowBrain()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = AthleteStore(RuntimeEnvironment.getApplication(), "rafa@example.com").apply {
        profile = Sample.Athlete
        gym = Sample.Gym
        going = Going(Sample.session())
    }
    private val coach = SessionCoach(store, Catalog.of(RuntimeEnvironment.getApplication()), brain, voice, scope)

    @After
    fun end() = scope.cancel()

    @Test
    fun itSaysSomethingAtOnceAndTheAnswerDoesNotWaitForIt() {
        coach.hear("tem como diminuir a carga?")
        assertEquals(listOf("thinking, at once"), voice.heard)
        assertTrue("The screen shows it too", coach.thinking && coach.note != null)
        brain.answer.complete("[confident] Baixei pra 72 quilos.")
        assertEquals("[confident] Baixei pra 72 quilos.", voice.heard.last())
        assertEquals(listOf("thinking, at once"), voice.cut)
        // Nothing fixed talks over an answer.
        coach.announce(resting = false, ending = false)
        coach.complete(Feel.Good)
        coach.announce(resting = true, ending = false)
        assertEquals(2, voice.heard.size)
        assertEquals(1, voice.cut.size)
    }

    @Test
    fun itStaysOutOfAnEmergencyAndOfTheMute() {
        coach.hear("minha vista escureceu")
        assertTrue(coach.session.stopped)
        assertTrue(voice.heard.single().startsWith("[calm, slow, reassuring] Para tudo"))
        coach.resume()

        coach.mute(true)
        coach.hear("tá pesado")
        coach.prepare()
        assertEquals(1, voice.heard.size)
        assertEquals(emptyList<String>(), voice.prepared)
    }

    @Test
    fun whenTheAiIsTheOneToStopTheWorkoutTheCalmWordsCutIn() {
        coach.hear("tem algo muito estranho")
        brain.answer.complete(null)
        assertTrue(voice.heard.last().startsWith("[calm, slow, reassuring] Para tudo"))
        assertEquals(listOf("thinking, at once"), voice.cut)
    }

    private val kept get() = AthleteStore(RuntimeEnvironment.getApplication(), "rafa@example.com").memory.exchanges

    @Test
    fun whatWasSaidIsKeptEvenWithoutAnAnswer() {
        brain.first = { it.apply(it.changer.load(it.session, "squat", 72.0)) }
        coach.hear("baixa aí")
        assertEquals("Saved before the answer, with what already changed", listOf("baixa aí" to 1), kept.map { it.said to it.changes.size })
        assertEquals(null, kept.single().answer)
        // A button takes over from the answer.
        coach.quick(Changer::fewer)
        assertEquals(listOf("baixa aí", null), kept.map { it.said })

        brain.first = { throw java.io.IOException("No signal") }
        coach.hear("me ouve?")
        assertEquals(listOf(null, null, null), kept.map { it.answer })

        brain.first = {}
        brain.answer.complete("Ouvi.")
        coach.hear("e agora?")
        assertEquals(3, brain.before.size)
        assertEquals("Ouvi.", kept.last().answer)
        coach.undo()
        assertTrue(kept.last().event!!.startsWith("Ela desfez"))
    }

    @Test
    fun theCoachKnowsOfAnEmergencyThatWasNotOne() {
        coach.hear("tô com tontura")
        coach.resume()
        assertEquals("tô com tontura", kept.first().said)
        assertEquals(3, kept.size)
    }

    @Test
    fun anotherWorkoutStartsWithNothing() {
        brain.answer.complete("Hora de voltar.")
        coach.hear("oi")
        store.going = Going(Sample.session())
        coach.hear("oi de novo")
        assertEquals(emptyList<Exchange>(), brain.before)
        assertEquals(listOf("oi de novo"), kept.map { it.said })
    }

    @Test
    fun itGetsReadyInTheChosenVoiceAndOnlyIfThereIsAnAiToWaitFor() {
        store.voice = CoachVoice.MaleTwo
        coach.prepare()
        assertEquals(listOf("thinking masculina2"), voice.prepared)
        SessionCoach(store, coach.catalog, null, voice, scope).prepare()
        assertEquals(1, voice.prepared.size)
    }

    @Test
    fun theWorkoutIsAnnouncedAsItGoes() {
        fun at(session: Session, before: Point?, resting: Boolean = false, ending: Boolean = false) =
            announcements(session, before, Point(session, resting, ending), store.profile[Fields.CoachTone])
        val start = Sample.session()
        val lifting = Point(start, resting = false, ending = false)
        assertEquals(listOf("start.calm", "exercise:squat", "load:80", "tip:squat"), at(start, null))
        val one = start.complete(80.0, 8, Feel.Good, 0)
        assertEquals("Coming back to the screen repeats nothing", emptyList<String>(), at(one, null, resting = true))
        assertEquals(listOf("done.calm", "rest:150"), at(one, lifting, resting = true))
        val rest = Point(one, resting = true, ending = false)
        assertEquals(listOf("rest.ten"), at(one, rest, resting = true, ending = true))
        assertEquals(emptyList<String>(), at(one, rest.copy(ending = true), resting = true, ending = true))
        assertEquals(listOf("rest.over.calm", "set:2"), at(one, rest.copy(ending = true)))
        assertEquals(emptyList<String>(), at(one.undoSet(), rest))
        val three = (1..2).fold(one) { now, _ -> now.complete(80.0, 8, Feel.Good, 0) }
        assertEquals(listOf("set.last"), at(three, Point(three, resting = true, ending = true)))
        val four = three.complete(80.0, 8, Feel.Good, 0)
        assertEquals(listOf("next:leg-press", "load:160", "tip:leg-press"), at(four, Point(four, resting = true, ending = true)))
        assertEquals(listOf("next:leg-curl", "load:40", "tip:leg-curl"), at(start.first(start.blocks[2]), lifting))
        store.profile = store.profile.with(Fields.CoachTone, Tone.Hard)
        assertEquals(listOf("done.hard", "rest:150"), at(one, lifting, resting = true))
    }

    @Test
    fun theEndIsSaidOnce() {
        voice.ending.complete(Unit)
        repeat(coach.session.totalSets) { coach.complete(Feel.Good) }
        assertTrue(coach.session.finished)
        assertEquals(listOf("end.calm"), voice.heard)
        assertFalse(coach.thinking)
    }
}

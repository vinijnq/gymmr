package com.gymmr.app.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Tone
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Voice
import com.gymmr.app.home.samplePlan
import java.io.File
import java.time.DayOfWeek
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnnouncerTest {
    private val said = mutableListOf<Pair<String, CoachVoice>>()
    private val voice = object : Voice {
        override suspend fun say(text: String, voice: CoachVoice) = Unit
        override suspend fun cue(moment: String, voice: CoachVoice) {
            said += moment to voice
        }
        override suspend fun listen(onText: (String) -> Unit) = ""
        override fun stop() = Unit
        override fun forget() = Unit
    }
    private val store = AthleteStore(ApplicationProvider.getApplicationContext<Context>(), "rafa@example.com")
    private val announcer = Announcer(voice, store)
    private val workout = samplePlan(DayOfWeek.FRIDAY).workout

    @Test
    fun eachMomentHasItsWords() {
        fun at(sets: Int, rest: Long? = null, ending: Boolean = false) = announcer.moments(workout, sets, rest, ending)
        assertEquals(listOf("start.calm", "exercise:supino reto", "load:62.5", "tip:supino reto"), at(0))
        assertEquals(listOf("done.calm", "rest:90"), at(1, rest = 90))
        assertEquals(listOf("rest.ten"), at(1, rest = 90, ending = true))
        assertEquals(listOf("rest.over.calm", "set:2"), at(1))
        assertEquals(listOf("set.last"), at(3))
        assertEquals(listOf("next:supino inclinado", "load:22", "tip:supino inclinado"), at(4))
        store.profile = store.profile.with(Fields.CoachTone, Tone.Hard)
        assertEquals(listOf("end.hard"), at(workout.totalSets))
    }

    @Test
    fun itSpeaksInTheChosenVoiceAndRespectsTheMute() = runBlocking {
        store.voice = CoachVoice.MaleTwo
        announcer.announce(workout, 1, 90, ending = true)
        assertEquals(listOf("rest.ten" to CoachVoice.MaleTwo), said)
        store.muted = true
        announcer.announce(workout, 1, 90, ending = true)
        assertEquals(1, said.size)
    }

    /** The server finds them by name, so an exercise it has never heard of would go unannounced. */
    @Test
    fun theServerKnowsEveryExerciseOfThePlan() {
        val known = File("../server/src/lines/exercises.ts").readText()
        DayOfWeek.entries.flatMap { samplePlan(it).workout.exercises }.forEach { assertTrue(it.name, "\"${it.name}\": [" in known) }
    }
}

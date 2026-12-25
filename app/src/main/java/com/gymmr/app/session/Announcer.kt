package com.gymmr.app.session

import android.util.Log
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Tone
import com.gymmr.app.coach.Voice
import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.Workout
import java.io.IOException

/**
 * What the coach says during a workout. All of it is recorded ahead on the server, where each moment has its
 * lines (`server/src/lines`), so nothing here waits for an AI.
 */
class Announcer(private val voice: Voice, private val store: AthleteStore) {
    /**
     * Says what fits this point of the [workout]. Cancelling it, because something else happened, cuts it short.
     *
     * @param rest how many seconds the rest under way takes in all, or null when it is time to lift.
     * @param ending whether the rest is about to be over.
     */
    suspend fun announce(workout: Workout, setsDone: Int, rest: Long?, ending: Boolean) = say(moments(workout, setsDone, rest, ending))

    internal fun moments(workout: Workout, setsDone: Int, rest: Long?, ending: Boolean): List<String> {
        val tone = if (store.profile[Fields.CoachTone] == Tone.Hard) "hard" else "calm"
        val index = workout.currentExercise(setsDone) ?: return listOf("end.$tone")
        if (rest != null) return if (ending) listOf("rest.ten") else listOf("done.$tone", "rest:$rest")
        val exercise = workout.exercises[index]
        val name = exercise.name.lowercase(Portuguese)
        val set = workout.setsDoneIn(index, setsDone) + 1
        return when {
            setsDone == 0 -> listOf("start.$tone", "exercise:$name", "load:${plain(exercise.loadKg)}", "tip:$name")
            set == 1 -> listOf("next:$name", "load:${plain(exercise.loadKg)}", "tip:$name")
            set == exercise.sets -> listOf("set.last")
            else -> listOf("rest.over.$tone", "set:$set")
        }
    }

    private suspend fun say(moments: List<String>) {
        if (store.muted) return
        try {
            moments.forEach { voice.cue(it, store.voice) }
        } catch (e: IOException) {
            // It is all on the screen as well.
            Log.w("Announcer", "Could not speak", e)
        }
    }

    /** The way the server writes it: 62.5, and 80 instead of 80.0. */
    private fun plain(kg: Double) = if (kg % 1.0 == 0.0) "${kg.toInt()}" else "$kg"
}

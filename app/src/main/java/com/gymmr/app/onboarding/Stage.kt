package com.gymmr.app.onboarding

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Profile
import com.gymmr.app.ui.Scene
import kotlinx.serialization.Serializable

/**
 * How far somebody got, in order. The names are stored.
 *
 * @param asks whether it is one of the quick screens, which the progress bar counts.
 */
@Serializable
enum class Stage(val scene: Scene, val asks: Boolean = true) {
    Goal(Scene.Sunset),
    You(Scene.Sunset),
    Target(Scene.Valley),
    Focus(Scene.Dusk),
    Experience(Scene.Sunset),
    Strength(Scene.Sunset),
    Exercises(Scene.Sunset),
    Style(Scene.Sunset),
    Pain(Scene.Dusk),
    Week(Scene.Dusk),
    Routine(Scene.Night),
    Food(Scene.Valley),
    Tone(Scene.Night),
    Voice(Scene.Night, asks = false),
    Notice(Scene.Night, asks = false),
    Chat(Scene.Night, asks = false),
    Summary(Scene.Valley, asks = false),
    Gym(Scene.Sunset, asks = false),
    Done(Scene.Sunset, asks = false);

    /**
     * Whether it makes sense for this person. What was already said decides what is worth asking.
     *
     * @param speaks whether the coach has a voice in this build, to pick one.
     */
    fun fits(profile: Profile, hasAi: Boolean, speaks: Boolean = false) = when (this) {
        Target -> profile.canAimForWeight
        // Loads, favorites and a way to train mean nothing to somebody who has never been to a gym.
        Strength -> (profile[Fields.Experience] ?: 0.0) >= 3
        Exercises, Style -> (profile[Fields.Experience] ?: 0.0) > 0
        Voice -> speaks
        Notice, Chat -> hasAi
        else -> true
    }

    companion object {
        fun quick(profile: Profile) = entries.filter { it.asks && it.fits(profile, hasAi = false) }
    }
}

/** A target weight only helps whoever wants to change theirs, is grown up and has a healthy way to go. */
internal val Profile.canAimForWeight: Boolean
    get() {
        val goals = get(Fields.Goals).orEmpty()
        if (Goal.LoseFat !in goals && Goal.GainMuscle !in goals) return false
        if ((get(Fields.Age) ?: 0.0) < 18) return false
        return Aim.of(this) != null
    }

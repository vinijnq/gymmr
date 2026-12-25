package com.gymmr.app.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.TimeOfDay
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Track

/** The sky at each time of day, and how high its sun stands. */
private fun sky(time: TimeOfDay) = when (time) {
    TimeOfDay.EarlyMorning -> Scene.Dusk to 0.25f
    TimeOfDay.Morning -> Scene.Valley to 0.65f
    TimeOfDay.Midday -> Scene.Beach to 1f
    TimeOfDay.Afternoon -> Scene.Sunset to 0.6f
    TimeOfDay.Night -> Scene.Night to 0.75f
    TimeOfDay.Varies -> Scene.Sunset to 0.3f
}

private val Lengths = listOf(30.0, 45.0, 60.0, 75.0, 90.0, 105.0, 120.0)
private val Nights = listOf(4.0, 5.0, 5.5, 6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 10.0)

@Composable
internal fun RoutineStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var time by remember { mutableStateOf(store.profile[Fields.Time] ?: TimeOfDay.Night) }
    var minutes by remember { mutableStateOf(store.profile[Fields.Minutes] ?: 60.0) }
    var sleep by remember { mutableStateOf(store.profile[Fields.Sleep] ?: 7.0) }
    val lengths = remember { stops(Lengths, store.profile[Fields.Minutes]) }
    val nights = remember { stops(Nights, store.profile[Fields.Sleep]) }
    val (scene, sun) = sky(time)
    Step(
        Stage.Routine, store.profile, "Teu dia de treino", if (sleep < 6.5) "Dormir pouco segura o resultado. Vou levar em conta." else "Arrasta. O céu muda com o horário.", onBack,
        ready = true,
        onNext = {
            store.profile = store.profile.with(Fields.Time, time).with(Fields.Minutes, minutes).with(Fields.Sleep, sleep)
            onNext()
        },
        scene = scene,
        sun = sun,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Track("Horário", TimeOfDay.entries, time, { it.label }, scene.accent, { time = it })
            Track("Cada treino", lengths, minutes, { Fields.Minutes.kind.say(it) }, scene.accent, { minutes = it })
            Track("Sono por noite", nights, sleep, { Fields.Sleep.kind.say(it) }, scene.accent, { sleep = it })
        }
    }
}

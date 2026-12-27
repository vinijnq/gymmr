package com.gymmr.app.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.ui.Track

private val Months = listOf(0.0, 3.0, 6.0, 12.0, 24.0, 36.0, 60.0, 120.0)
private val Stopped = listOf(0.0, 1.0, 3.0, 6.0, 12.0, 24.0)

/** The stops to drag across, with what is already known among them even if it falls between two. */
internal fun stops(usual: List<Double>, known: Double?) = (usual + listOfNotNull(known)).distinct().sorted()

/** What the answer means to the training, so that dragging tells something back. */
private fun level(months: Double, paused: Double) = when {
    months == 0.0 -> "Do zero, então. É quando se cresce mais rápido."
    paused >= 3 -> "O músculo tem memória. A volta é mais rápida que o começo."
    months < 6 -> "Vamos começar com uma carga confortável e progredir aos poucos."
    months < 24 -> "Já tem base. Agora é plano e constância."
    else -> "Tem estrada. Aqui o detalhe faz diferença."
}

@Composable
internal fun ExperienceStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var months by remember { mutableStateOf(store.profile[Fields.Experience] ?: 12.0) }
    var paused by remember { mutableStateOf(store.profile[Fields.Paused] ?: 0.0) }
    val monthStops = remember { stops(Months, store.profile[Fields.Experience]) }
    val pausedStops = remember { stops(Stopped, store.profile[Fields.Paused]) }
    Step(
        Stage.Experience, store.profile, "Há quanto tempo treina?", level(months, paused), onBack,
        ready = true,
        onNext = {
            var profile = store.profile.with(Fields.Experience, months)
            if (months > 0) profile = profile.with(Fields.Paused, paused)
            store.profile = profile
            onNext()
        },
    ) {
        Column {
            Track("Tempo de treino", monthStops, months, { Fields.Experience.kind.say(it) }, Stage.Experience.scene.accent, { months = it })
            if (months > 0) {
                Spacer(Modifier.height(28.dp))
                Track("Hoje", pausedStops, paused, { Fields.Paused.kind.say(it) }, Stage.Experience.scene.accent, { paused = it })
            }
        }
    }
}

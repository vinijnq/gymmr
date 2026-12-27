package com.gymmr.app.onboarding

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Tone
import com.gymmr.app.coach.Voice
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Fixed lines, so that trying a voice sends nothing about anybody. */
internal val Tone.sample get() = when (this) {
    Tone.Hard -> "Mais duas! Mantenha a postura e controle a descida."
    Tone.Calm -> "Respire, ajuste a postura e faça mais duas no seu ritmo."
}

internal val Tone.manner get() = when (this) {
    Tone.Hard -> "[energetic, determined, pushing hard] "
    Tone.Calm -> "[calm, warm, unhurried] "
}

@Composable
internal fun ToneStep(store: AthleteStore, voice: Voice?, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var tone by remember { mutableStateOf(store.profile[Fields.CoachTone]) }
    val scope = rememberCoroutineScope()
    var speech by remember { mutableStateOf<Job?>(null) }
    val accent = Stage.Tone.scene.accent

    fun play(option: Tone) {
        tone = option
        speech?.cancel()
        if (voice == null || store.muted) return
        speech = scope.launch {
            try {
                voice.say(option.manner + option.sample, store.voice)
            } catch (e: IOException) {
                // The words are on the card anyway.
                Log.w("ToneStep", "Could not speak", e)
            }
        }
    }

    Step(
        Stage.Tone, store.profile, "Como prefere receber orientação?", if (voice != null) "Toque para ouvir cada estilo." else "Escolha um estilo.", onBack,
        ready = tone != null,
        onNext = {
            speech?.cancel()
            tone?.let { store.profile = store.profile.with(Fields.CoachTone, it) }
            onNext()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tone.entries.forEach { option ->
                val on = option == tone
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pressable(shape = CardShape, role = Role.RadioButton) { play(option) }
                        .semantics(mergeDescendants = true) { selected = on }
                        .background(if (on) accent else Colors.Card)
                        .border(1.dp, Colors.Border, CardShape)
                        .padding(20.dp, 18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(option.label, Modifier.weight(1f), Type.Title.copy(color = if (on) Colors.Black else Colors.White))
                        if (voice != null) Icon(Icons.Sound, color = if (on) Colors.Black else Colors.White)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("“${option.sample}”", style = Type.Body.copy(color = if (on) Colors.Black else Colors.Gray))
                }
            }
        }
    }
}

package com.gymmr.app.onboarding

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Voice
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Who the coach sounds like, each with a sample to hear. The pick is kept as soon as it is made. */
@Composable
internal fun VoiceStep(store: AthleteStore, voice: Voice?, onBack: () -> Unit, doneText: String, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var speech by remember { mutableStateOf<Job?>(null) }
    var failed by remember { mutableStateOf(false) }
    val accent = Stage.Voice.scene.accent

    // Asked for, so it plays even with the coach on mute.
    fun hear(option: CoachVoice) {
        speech?.cancel()
        failed = false
        speech = scope.launch {
            try {
                voice?.say(CoachVoice.SPOKEN_SAMPLE, option)
            } catch (e: IOException) {
                Log.w("VoiceStep", "Could not speak", e)
                failed = true
            }
        }
    }

    SceneScreen(
        scene = Stage.Voice.scene,
        actor = Actor.Dog,
        sun = 0.5f,
        title = "Escolha a voz",
        subtitle = if (failed) "Áudio indisponível. Ainda é possível escolher uma voz." else "${store.voice.label}: ${store.voice.about.lowercase()}. Toque no ícone de som para ouvir.",
        id = Stage.Voice,
        bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = { Button(doneText, onDone, Modifier.fillMaxWidth()) },
    ) {
        // Side by side, women and men, so that all of them fit on a small phone.
        val half = CoachVoice.entries.size / 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CoachVoice.entries.take(half).zip(CoachVoice.entries.drop(half)).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.toList().forEach { option ->
                        val on = option == store.voice
                        Row(
                            Modifier
                                .weight(1f)
                                .pressable(shape = CardShape, role = Role.RadioButton) { store.voice = option }
                                .semantics { selected = on }
                                .background(if (on) accent else Colors.Card)
                                .border(1.dp, Colors.Border, CardShape)
                                .padding(12.dp, 8.dp, 4.dp, 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FitText(option.label, Type.Strong.copy(color = if (on) Colors.Black else Colors.White), Modifier.weight(1f))
                            IconButton(Icons.Sound, "Ouvir a voz ${option.label}", { hear(option) }, color = Colors.Black)
                        }
                    }
                }
            }
        }
    }
}

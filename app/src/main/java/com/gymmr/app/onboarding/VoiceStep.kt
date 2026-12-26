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
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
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
        title = "Qual voz tu prefere?",
        subtitle = if (failed) "Não consegui tocar agora. Dá pra escolher mesmo assim." else "Toca no som pra ouvir cada uma.",
        id = Stage.Voice,
        bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = { Button(doneText, onDone, Modifier.fillMaxWidth()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CoachVoice.entries.forEach { option ->
                val on = option == store.voice
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressable(shape = CardShape, role = Role.RadioButton) { store.voice = option }
                        .semantics { selected = on }
                        .background(if (on) accent else Colors.Card)
                        .border(1.dp, Colors.Border, CardShape)
                        .padding(20.dp, 12.dp, 12.dp, 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(option.label, style = Type.Title.copy(color = if (on) Colors.Black else Colors.White))
                        Text(option.about, style = Type.Small.copy(color = if (on) Colors.Black else Colors.Gray))
                    }
                    IconButton(Icons.Sound, "Ouvir a voz ${option.label}", { hear(option) }, color = Colors.Black)
                }
            }
        }
    }
}

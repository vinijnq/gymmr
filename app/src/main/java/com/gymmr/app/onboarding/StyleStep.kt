package com.gymmr.app.onboarding

import androidx.compose.foundation.layout.Arrangement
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
import com.gymmr.app.athlete.RepStyle
import com.gymmr.app.athlete.Volume
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Track
import com.gymmr.app.ui.Type

/** How somebody likes to train, which is not the same as what they want from it. The middle leaves it to the coach. */
@Composable
internal fun StyleStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var volume by remember { mutableStateOf(store.profile[Fields.HowMuch] ?: Volume.Medium) }
    var reps by remember { mutableStateOf(store.profile[Fields.HowHeavy] ?: RepStyle.Mixed) }
    val accent = Stage.Style.scene.accent
    Step(
        Stage.Style, store.profile, "Como tu gosta de treinar?", "Tanto faz? Deixa no meio que eu escolho.", onBack,
        ready = true,
        onNext = {
            store.profile = store.profile.with(Fields.HowMuch, volume).with(Fields.HowHeavy, reps)
            onNext()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Column {
                Track("Séries", Volume.entries, volume, { it.label }, accent, { volume = it })
                Spacer(Modifier.height(10.dp))
                Text(volume.means, style = Type.Muted)
            }
            Column {
                Track("Carga", RepStyle.entries, reps, { it.label }, accent, { reps = it })
                Spacer(Modifier.height(10.dp))
                Text(reps.means, style = Type.Muted)
            }
        }
    }
}

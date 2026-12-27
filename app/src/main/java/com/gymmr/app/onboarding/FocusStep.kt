package com.gymmr.app.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.body.BodyMap
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** What the [rest] of the page leaves for the figure, so that everything fits without scrolling. */
@Composable
internal fun figureHeight(rest: Dp): Dp =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() - rest * fontScale }.coerceIn(200.dp, 420.dp)

/** The first pick is the strongest color, and the others fade towards white, with the fifth still short of it. */
internal fun focusColor(place: Int, accent: Color) = lerp(accent, Color.White, place * 0.18f)

/** Up to five muscles, picked on the figure itself. */
@Composable
internal fun FocusStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var picked by remember { mutableStateOf(store.profile[Fields.Priority].orEmpty()) }
    val accent = Stage.Focus.scene.accent
    Step(
        Stage.Focus, store.profile,
        "Foco do treino",
        if (picked.isEmpty()) "Escolha até cinco músculos." else "O primeiro tem prioridade.", onBack,
        ready = true,
        onNext = {
            store.profile = if (picked.isEmpty()) store.profile.without(Fields.Priority).skip(Fields.Priority) else store.profile.with(Fields.Priority, picked)
            onNext()
        },
        nextText = if (picked.isEmpty()) "Treinar tudo igual" else "Continuar",
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MusclePicker(store.profile[Fields.SexField], picked, figureHeight(rest = 414.dp), accent) { picked = it }
        }
    }
}

/** The figure and what is picked on it, the first one mattering the most. */
@Composable
internal fun MusclePicker(sex: Sex?, picked: List<Muscle>, tall: Dp, accent: Color, onChange: (List<Muscle>) -> Unit) {
    val most = (Fields.Priority.kind as Choices<*>).max
    BodyMap(
        sex, tall,
        paint = { part, _ -> picked.indexOf(part.muscle).takeIf { it >= 0 }?.let { focusColor(it, accent) } },
        name = { part, _ -> part.muscle?.label },
        captions = false,
        onTap = { part, _ -> part.muscle?.let { onChange(picked.toggle(it, most)) } },
    )
    Spacer(Modifier.height(10.dp))
    Picked(picked, accent) { onChange(picked - it) }
}

@Composable
private fun Picked(muscles: List<Muscle>, accent: Color, onRemove: (Muscle) -> Unit) {
    // Room for two rows from the start, so that the figure stays put under the finger.
    FlowRow(Modifier.defaultMinSize(minHeight = 86.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
        muscles.forEachIndexed { place, muscle ->
            Row(
                Modifier.pressable(shape = CircleShape, label = "Tirar") { onRemove(muscle) }
                    .background(focusColor(place, accent)).defaultMinSize(minHeight = 40.dp).padding(horizontal = 10.dp),
                Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
            ) {
                Text("${place + 1}", style = Type.Small.copy(color = Colors.Black))
                Text(muscle.label, style = Type.Small.copy(color = Colors.Black, fontWeight = Type.Strong.fontWeight))
            }
        }
    }
}

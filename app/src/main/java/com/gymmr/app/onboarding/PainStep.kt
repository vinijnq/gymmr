package com.gymmr.app.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** A place that can hurt. [x] is from the middle of the figure and [y] from its top, both in heights of it. */
private class Spot(val label: String, val x: Float, val y: Float)

/** Seen from behind, so left is on the left. */
private val Spots = listOf(
    Spot("Pescoço", 0f, 0.155f),
    Spot("Ombro esquerdo", -0.15f, 0.215f), Spot("Ombro direito", 0.15f, 0.215f),
    Spot("Costas", 0f, 0.29f),
    Spot("Cotovelo esquerdo", -0.22f, 0.38f), Spot("Cotovelo direito", 0.22f, 0.38f),
    Spot("Lombar", 0f, 0.41f),
    Spot("Quadril", 0f, 0.54f),
    Spot("Punho esquerdo", -0.27f, 0.53f), Spot("Punho direito", 0.27f, 0.53f),
    Spot("Joelho esquerdo", -0.085f, 0.73f), Spot("Joelho direito", 0.085f, 0.73f),
    Spot("Tornozelo esquerdo", -0.095f, 0.92f), Spot("Tornozelo direito", 0.095f, 0.92f),
)

private fun String.isAbout(spot: Spot) = startsWith(spot.label, ignoreCase = true)

@Composable
internal fun PainStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val known = remember { store.profile[Fields.Injuries].orEmpty() }
    var picked by remember { mutableStateOf(Spots.filter { spot -> known.any { it.isAbout(spot) } }.map { it.label }.toSet()) }
    var urgent by remember { mutableStateOf(store.profile[Fields.Clear] == Clearance.NeedsDoctor) }
    val accent = Stage.Pain.scene.accent
    Step(
        Stage.Pain, "Onde dói?", "Toca no lugar. Se nada dói, é só continuar.", onBack,
        ready = true,
        onNext = {
            // What was already written about a place is worth more than its bare name.
            val here = Spots.filter { it.label in picked }.flatMap { spot -> known.filter { it.isAbout(spot) }.ifEmpty { listOf(spot.label) } }
            val elsewhere = known.filter { item -> Spots.none { item.isAbout(it) } }
            var profile = store.profile.with(Fields.Injuries, here + elsewhere)
            if (urgent) {
                profile = profile.with(Fields.Clear, Clearance.NeedsDoctor)
            } else if (profile[Fields.Clear] == Clearance.NeedsDoctor) {
                profile = profile.without(Fields.Clear)
            }
            store.profile = profile
            onNext()
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Body(picked) { picked = if (it in picked) picked - it else picked + it }
            Spacer(Modifier.height(8.dp))
            Text(
                Spots.map { it.label }.filter { it in picked }.joinToString(", ").ifEmpty { "Nada marcado" },
                style = if (picked.isEmpty()) Type.Muted else Type.Strong.copy(color = accent, textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(8.dp))
            Chip("Dor no peito, tontura ou desmaio", { urgent = !urgent }, selected = urgent)
            if (urgent) {
                Spacer(Modifier.height(8.dp))
                CareCard(Alarm.ADVICE)
            }
        }
    }
}

/** A plain figure with something to tap wherever it can hurt. */
@Composable
private fun Body(picked: Set<String>, onTap: (String) -> Unit) {
    // Sized by the screen, so that the whole page fits without scrolling.
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val tall = (screen * 0.38f).coerceIn(220.dp, 420.dp)
    val skin = Colors.Empty.compositeOver(LocalGround.current)
    val accent = Stage.Pain.scene.accent
    BoxWithConstraints(Modifier.fillMaxWidth().height(tall)) {
        val middle = maxWidth / 2
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height
            fun at(x: Float, y: Float) = Offset(size.width / 2 + x * h, y * h)
            fun bone(x0: Float, y0: Float, x1: Float, y1: Float, thick: Float) =
                drawLine(skin, at(x0, y0), at(x1, y1), strokeWidth = thick * h, cap = StrokeCap.Round)
            drawCircle(skin, 0.062f * h, at(0f, 0.072f))
            bone(0f, 0.12f, 0f, 0.18f, 0.05f)
            val trunk = Path().apply {
                moveTo(at(-0.14f, 0.21f).x, at(-0.14f, 0.21f).y)
                lineTo(at(0.14f, 0.21f).x, at(0.14f, 0.21f).y)
                lineTo(at(0.085f, 0.42f).x, at(0.085f, 0.42f).y)
                lineTo(at(0.10f, 0.53f).x, at(0.10f, 0.53f).y)
                lineTo(at(-0.10f, 0.53f).x, at(-0.10f, 0.53f).y)
                lineTo(at(-0.085f, 0.42f).x, at(-0.085f, 0.42f).y)
                close()
            }
            drawPath(trunk, skin)
            drawPath(trunk, skin, style = Stroke(0.05f * h, join = StrokeJoin.Round))
            for (side in floatArrayOf(-1f, 1f)) {
                bone(side * 0.155f, 0.22f, side * 0.22f, 0.38f, 0.065f)
                bone(side * 0.22f, 0.38f, side * 0.27f, 0.54f, 0.048f)
                bone(side * 0.065f, 0.54f, side * 0.085f, 0.73f, 0.09f)
                bone(side * 0.085f, 0.73f, side * 0.095f, 0.93f, 0.06f)
                bone(side * 0.095f, 0.96f, side * 0.135f, 0.97f, 0.035f)
            }
        }
        Spots.forEach { spot ->
            val on = spot.label in picked
            Box(
                Modifier
                    .offset(x = middle + tall * spot.x - 20.dp, y = tall * spot.y - 20.dp)
                    .size(40.dp)
                    .pressable(shape = CircleShape, role = Role.Checkbox) { onTap(spot.label) }
                    .semantics {
                        contentDescription = spot.label
                        selected = on
                    },
                Alignment.Center,
            ) {
                if (on) {
                    Box(Modifier.size(36.dp).background(accent.copy(alpha = 0.30f), CircleShape).padding(8.dp).background(accent, CircleShape))
                } else {
                    Box(Modifier.size(14.dp).background(Colors.White.copy(alpha = 0.18f), CircleShape).border(2.dp, Colors.Gray, CircleShape))
                }
            }
        }
        Text("Esquerda", Modifier.align(Alignment.BottomStart), Type.Small)
        Text("Direita", Modifier.align(Alignment.BottomEnd), Type.Small)
    }
}

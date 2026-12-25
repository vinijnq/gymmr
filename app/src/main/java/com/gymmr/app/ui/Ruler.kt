package com.gymmr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Number
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * A ruler that slides under a needle. The buttons are for the last bit.
 *
 * @param compact smaller and with its [label] on it, for screens with several.
 */
@Composable
fun Ruler(label: String, kind: Number, value: Double, accent: Color, onChange: (Double) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val spacing = 11.dp
    val pixels = with(LocalDensity.current) { spacing.toPx() }
    val last = ((kind.range.endInclusive - kind.range.start) / kind.step).toFloat()
    fun valueAt(position: Float) = kind.snap(kind.range.start + position.roundToInt() * kind.step)
    fun positionOf(value: Double) = ((value - kind.range.start) / kind.step).toFloat()

    val position = remember(kind) { Animatable(positionOf(value)).apply { updateBounds(0f, last) } }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(position) {
        snapshotFlow { valueAt(position.value) }.distinctUntilChanged().drop(1).collect {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            change(it)
        }
    }
    fun step(by: Int) {
        scope.launch { position.animateTo((position.targetValue.roundToInt() + by).toFloat().coerceIn(0f, last), spring()) }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton(Icons.Minus, "Diminuir $label", { step(-1) })
            Column(
                Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = label
                    stateDescription = kind.say(valueAt(position.value))
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), kind.range.start.toFloat()..kind.range.endInclusive.toFloat())
                    setProgress { target ->
                        scope.launch { position.snapTo(positionOf(kind.snap(target.toDouble()))) }
                        true
                    }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (compact) Text(label, style = Type.Small)
                Text(kind.say(valueAt(position.value)), style = (if (compact) Type.Title else Type.Display).copy(textAlign = TextAlign.Center))
            }
            IconButton(Icons.Plus, "Aumentar $label", { step(1) })
        }
        Canvas(
            Modifier.fillMaxWidth().height(if (compact) 34.dp else 56.dp).draggable(
                rememberDraggableState { delta -> scope.launch { position.snapTo((position.value - delta / pixels).coerceIn(0f, last)) } },
                Orientation.Horizontal,
                onDragStopped = { velocity ->
                    var at = position.value
                    AnimationState(at, -velocity / pixels).animateDecay(exponentialDecay(frictionMultiplier = 1.6f)) {
                        at = this.value.coerceIn(0f, last)
                        scope.launch { position.snapTo(at) }
                        if (at != this.value) cancelAnimation()
                    }
                    scope.launch { position.animateTo(at.roundToInt().toFloat(), spring()) }
                },
            ),
        ) {
            val center = size.width / 2
            val reach = (center / pixels).toInt() + 1
            val here = position.value
            for (tick in (here.roundToInt() - reach)..(here.roundToInt() + reach)) {
                if (tick < 0 || tick > last) continue
                val x = center + (tick - here) * pixels
                val height = if (tick % 10 == 0) 0.62f else if (tick % 5 == 0) 0.44f else 0.26f
                val fade = (1f - abs(x - center) / center).coerceIn(0f, 1f)
                drawLine(
                    Color.White.copy(alpha = 0.55f * fade), Offset(x, size.height), Offset(x, size.height * (1 - height)),
                    strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
                )
            }
            drawLine(accent, Offset(center, size.height), Offset(center, size.height * 0.16f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

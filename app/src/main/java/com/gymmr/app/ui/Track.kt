package com.gymmr.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A few stops in a row, picked by dragging across them or tapping one.
 *
 * @param label what is being chosen.
 * @param say how a stop reads.
 */
@Composable
fun <T> Track(label: String, stops: List<T>, value: T, say: (T) -> String, accent: Color, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    val at = stops.indexOf(value).coerceAtLeast(0)
    val current by rememberUpdatedState(at)
    val change by rememberUpdatedState(onChange)
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(1) }

    fun pick(x: Float) {
        val next = (x / width * stops.size).toInt().coerceIn(0, stops.lastIndex)
        if (next != current) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            change(stops[next])
        }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(label, Modifier.weight(1f), Type.Muted)
            Text(say(value), style = Type.Title)
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { width = it.width.coerceAtLeast(1) }
                .semantics {
                    contentDescription = label
                    stateDescription = say(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..stops.lastIndex.toFloat())
                    setProgress { target ->
                        change(stops[target.roundToInt().coerceIn(0, stops.lastIndex)])
                        true
                    }
                }
                .pointerInput(stops) { detectTapGestures { pick(it.x) } }
                .pointerInput(stops) {
                    detectHorizontalDragGestures(onDragStart = { pick(it.x) }) { moved, _ ->
                        moved.consume()
                        pick(moved.position.x)
                    }
                },
        ) {
            val round = CornerRadius(size.height / 2)
            val part = size.width / stops.size
            val here = part * (at + 0.5f)
            drawRoundRect(Colors.Card, size = size, cornerRadius = round)
            drawRoundRect(accent.copy(alpha = 0.30f), size = Size((here + part / 2).coerceAtLeast(size.height), size.height), cornerRadius = round)
            stops.indices.forEach { drawCircle(Colors.Empty, 2.dp.toPx(), Offset(part * (it + 0.5f), size.height / 2)) }
            val knob = Size(8.dp.toPx(), size.height * 0.64f)
            drawRoundRect(accent, Offset(here - knob.width / 2, (size.height - knob.height) / 2), knob, CornerRadius(knob.width / 2))
        }
    }
}

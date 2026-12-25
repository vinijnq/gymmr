package com.gymmr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Which way a card leaves the deck. */
enum class Swipe { Right, Left, Up }

/** What one way means, on its button and on the stamp over the card. */
class Side(val label: String, val icon: ImageVector)

/**
 * A pile of cards answered by dragging them away: right, left or up, with a button for each.
 *
 * @param at which of [items] is on top. It moves when the caller handles [onSwipe] or [onUndo].
 * @param sides what each way means.
 * @param card draws one. Only the one on top is `live`, gets the drag and calls `stamps` over its picture.
 */
@Composable
fun <T : Any> Deck(
    items: List<T>,
    at: Int,
    sides: Map<Swipe, Side>,
    accent: Color,
    onSwipe: (Swipe) -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    card: @Composable (item: T, live: Boolean, modifier: Modifier, nudge: () -> Float, stamps: @Composable BoxScope.() -> Unit) -> Unit,
) {
    var size by remember { mutableStateOf(Size(1f, 1f)) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val item = items.getOrNull(at) ?: return
    val swipe by rememberUpdatedState(onSwipe)

    fun leave(way: Swipe) {
        if (offset.isRunning && offset.targetValue != Offset.Zero) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch {
            val away = when (way) {
                Swipe.Right -> Offset(size.width * 1.5f, offset.value.y)
                Swipe.Left -> Offset(-size.width * 1.5f, offset.value.y)
                Swipe.Up -> Offset(offset.value.x, -size.height * 1.5f)
            }
            offset.animateTo(away, tween(240))
            swipe(way)
            offset.snapTo(Offset.Zero)
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).column().padding(vertical = 18.dp)) {
            items.getOrNull(at + 1)?.let { next ->
                key(next) {
                    val progress = (abs(offset.value.x) / size.width + abs(offset.value.y) / size.height).coerceIn(0f, 1f)
                    card(
                        next, false,
                        Modifier.graphicsLayer { scaleX = 0.94f + 0.06f * progress; scaleY = scaleX; alpha = 0.55f + 0.45f * progress },
                        { 0f }, {},
                    )
                }
            }
            card(
                item, true,
                Modifier
                    .onSizeChanged { size = Size(it.width.toFloat(), it.height.toFloat()) }
                    .graphicsLayer {
                        translationX = offset.value.x
                        translationY = offset.value.y
                        rotationZ = offset.value.x / size.width * 14f
                    }
                    .pointerInput(item) {
                        val tracker = VelocityTracker()
                        fun home() = scope.launch { offset.animateTo(Offset.Zero, spring(0.7f, 380f)) }
                        detectDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onDragCancel = { home() },
                            onDragEnd = {
                                val velocity = tracker.calculateVelocity()
                                val way = swiped(offset.value + Offset(velocity.x, velocity.y) * 0.12f, size)
                                if (way == null) home() else leave(way)
                            },
                        ) { change, drag ->
                            change.consume()
                            tracker.addPointerInputChange(change)
                            scope.launch { offset.snapTo(offset.value + drag) }
                        }
                    },
                { offset.value.x / size.width * 70f },
                {
                    Swipe.entries.forEach { way ->
                        Stamp(way, sides.getValue(way).label, accent, strength = { pull(offset.value, size, way) })
                    }
                },
            )
        }
        Row(Modifier.column().padding(bottom = 16.dp), Arrangement.SpaceEvenly) {
            RoundButton(Icons.Undo, "Desfazer", 48.dp, Colors.Card, if (at > 0) Colors.White else Colors.Empty, enabled = at > 0) {
                if (!offset.isRunning) onUndo()
            }
            val left = sides.getValue(Swipe.Left)
            val up = sides.getValue(Swipe.Up)
            val right = sides.getValue(Swipe.Right)
            RoundButton(left.icon, left.label, 68.dp, Colors.Card, Colors.White) { leave(Swipe.Left) }
            RoundButton(up.icon, up.label, 54.dp, Colors.Card, Colors.White) { leave(Swipe.Up) }
            RoundButton(right.icon, right.label, 68.dp, accent, Colors.Black) { leave(Swipe.Right) }
        }
    }
}

/** How far a drag has gone towards one side, from 0 to 1. */
internal fun pull(drag: Offset, size: Size, towards: Swipe): Float {
    val up = -drag.y / size.height / 0.22f
    val side = drag.x / size.width / 0.30f
    val vertical = up > abs(side)
    return when (towards) {
        Swipe.Up -> if (vertical) up else 0f
        Swipe.Right -> if (vertical) 0f else side
        Swipe.Left -> if (vertical) 0f else -side
    }.coerceIn(0f, 1f)
}

internal fun swiped(drag: Offset, size: Size): Swipe? = Swipe.entries.find { pull(drag, size, it) >= 1f }

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, color: Color, iconColor: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(68.dp), Alignment.Center) {
            IconButton(icon, label, onClick, size = size, color = color, iconColor = iconColor, enabled = enabled)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, Modifier.clearAndSetSemantics {}, Type.Small)
    }
}

@Composable
private fun BoxScope.Stamp(way: Swipe, label: String, accent: Color, strength: () -> Float) {
    val place = when (way) {
        Swipe.Right -> Alignment.TopStart
        Swipe.Left -> Alignment.TopEnd
        Swipe.Up -> Alignment.BottomCenter
    }
    Box(
        Modifier.align(place).padding(20.dp).graphicsLayer { alpha = strength() }
            .background(if (way == Swipe.Right) accent else Colors.White, CircleShape).padding(20.dp, 9.dp),
    ) {
        Text(label, style = Type.Title.copy(color = Colors.Black))
    }
}

package com.gymmr.app.gym

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Right for has it, left for does not, up for no idea. The buttons do the same. */
@Composable
internal fun SwipeDeck(store: AthleteStore, onBack: () -> Unit, onDone: () -> Unit) {
    // Fixed when it opens: answering must not take cards out of the deck.
    val deck = remember { store.gym.toCheck.ifEmpty { Equipment.entries } }
    val before = remember { mutableListOf<Has?>() }
    var at by remember { mutableIntStateOf(0) }
    var size by remember { mutableStateOf(Size(1f, 1f)) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val item = deck.getOrNull(at) ?: return

    fun answer(has: Has) {
        if (offset.isRunning && offset.targetValue != Offset.Zero) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch {
            val away = when (has) {
                Has.Yes -> Offset(size.width * 1.5f, offset.value.y)
                Has.No -> Offset(-size.width * 1.5f, offset.value.y)
                Has.Unsure -> Offset(offset.value.x, -size.height * 1.5f)
            }
            offset.animateTo(away, tween(240))
            before += store.gym[item]
            store.gym = store.gym.with(item, has)
            offset.snapTo(Offset.Zero)
            if (at == deck.lastIndex) onDone() else at++
        }
    }

    fun undo() {
        if (at == 0 || offset.isRunning) return
        at--
        store.gym = store.gym.with(deck[at], before.removeAt(before.lastIndex))
    }

    Column(
        Modifier.fillMaxSize().background(Color(GymScene.front)).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.column().padding(top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            IconButton(Icons.Back, "Voltar", onBack)
            Bar(at / deck.size.toFloat(), GymScene.accent, Modifier.weight(1f))
            Text("${at + 1} de ${deck.size}", style = Type.Strong)
        }
        Box(Modifier.weight(1f).column().padding(vertical = 18.dp)) {
            deck.getOrNull(at + 1)?.let { next ->
                key(next) {
                    val progress = (abs(offset.value.x) / size.width + abs(offset.value.y) / size.height).coerceIn(0f, 1f)
                    EquipmentCard(next, Modifier.graphicsLayer { scaleX = 0.94f + 0.06f * progress; scaleY = scaleX; alpha = 0.55f + 0.45f * progress })
                }
            }
            EquipmentCard(
                item,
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
                                swiped(offset.value + Offset(velocity.x, velocity.y) * 0.12f, size)?.let(::answer) ?: home()
                            },
                        ) { change, drag ->
                            change.consume()
                            tracker.addPointerInputChange(change)
                            scope.launch { offset.snapTo(offset.value + drag) }
                        }
                    },
                live = true,
                nudge = { offset.value.x / size.width * 70f },
            ) {
                Has.entries.forEach { has -> Stamp(has, strength = { pull(offset.value, size, has) }) }
            }
        }
        Row(Modifier.column().padding(bottom = 16.dp), Arrangement.SpaceEvenly) {
            RoundButton(Icons.Undo, "Desfazer", 48.dp, Colors.Card, if (at > 0) Colors.White else Colors.Empty, enabled = at > 0, onClick = ::undo)
            RoundButton(Has.No.icon, Has.No.label, 68.dp, Colors.Card, Colors.White) { answer(Has.No) }
            RoundButton(Has.Unsure.icon, Has.Unsure.label, 54.dp, Colors.Card, Colors.White) { answer(Has.Unsure) }
            RoundButton(Has.Yes.icon, Has.Yes.label, 68.dp, GymScene.accent, Colors.Black) { answer(Has.Yes) }
        }
    }
}

/** How far a drag has gone towards an answer, from 0 to 1. */
internal fun pull(drag: Offset, size: Size, towards: Has): Float {
    val up = -drag.y / size.height / 0.22f
    val side = drag.x / size.width / 0.30f
    val vertical = up > abs(side)
    return when (towards) {
        Has.Unsure -> if (vertical) up else 0f
        Has.Yes -> if (vertical) 0f else side
        Has.No -> if (vertical) 0f else -side
    }.coerceIn(0f, 1f)
}

internal fun swiped(drag: Offset, size: Size): Has? = Has.entries.find { pull(drag, size, it) >= 1f }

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
private fun BoxScope.Stamp(has: Has, strength: () -> Float) {
    val place = when (has) {
        Has.Yes -> Alignment.TopStart
        Has.No -> Alignment.TopEnd
        Has.Unsure -> Alignment.BottomCenter
    }
    Box(
        Modifier.align(place).padding(20.dp).graphicsLayer { alpha = strength() }
            .background(if (has == Has.Yes) GymScene.accent else Colors.White, CircleShape).padding(20.dp, 9.dp),
    ) {
        Text(has.label, style = Type.Title.copy(color = Colors.Black))
    }
}

/** @param live whether the model turns. Only one card at a time can afford it, the others show the picture. */
@Composable
private fun EquipmentCard(
    item: Equipment,
    modifier: Modifier,
    live: Boolean = false,
    nudge: () -> Float = { 0f },
    stamps: @Composable BoxScope.() -> Unit = {},
) {
    var turning by remember { mutableStateOf(false) }
    val model by animateFloatAsState(if (turning) 1f else 0f, tween(if (turning) 260 else 0), label = "model")
    Column(modifier.fillMaxSize().clip(DeckShape).background(Backdrop).border(1.dp, Colors.Border, DeckShape)) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Image(
                painterResource(item.picture), null, Modifier.fillMaxSize().padding(18.dp).graphicsLayer { alpha = 1f - model },
                contentScale = ContentScale.Fit,
            )
            if (live) {
                ModelView(
                    item, nudge, onShown = { turning = it },
                    Modifier.fillMaxSize().graphicsLayer { alpha = model }.drawBehind {
                        // The floor under the model. The pictures come with their own.
                        val wide = Size(size.width * 0.8f, size.height * 0.16f)
                        val center = Offset(size.width / 2, size.height * 0.84f)
                        drawOval(
                            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent), center, wide.width / 2),
                            Offset(center.x - wide.width / 2, center.y - wide.height / 2), wide,
                        )
                    },
                )
            }
            stamps()
        }
        Column(Modifier.padding(22.dp, 0.dp, 22.dp, 20.dp).semantics(mergeDescendants = true) { if (live) liveRegion = LiveRegionMode.Polite }) {
            Text(item.label, Modifier.semantics { heading() }, Type.Title.copy(fontSize = Type.Title.fontSize * 1.1f))
            Spacer(Modifier.height(2.dp))
            Text(item.use, style = Type.Muted)
        }
    }
}

private val DeckShape = RoundedCornerShape(26.dp)

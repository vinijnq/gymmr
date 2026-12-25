package com.gymmr.app.body

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Sex
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type

/**
 * Somebody seen from the front and from behind, muscle by muscle.
 *
 * What it means is up to the screen: [paint] gives the color of each part, be it a pick, a pain or one day
 * the division each muscle is in. Null leaves it as plain skin.
 *
 * @param tall how tall each figure is, at most. It shrinks to fit the width.
 * @param joints whether elbows, wrists and hips are there too.
 * @param name what screen readers call a part, or null for one that cannot be tapped.
 * @param bySide whether left and right answer on their own.
 */
@Composable
fun BodyMap(
    sex: Sex?,
    tall: Dp,
    paint: (BodyPart, Side?) -> Color?,
    modifier: Modifier = Modifier,
    joints: Boolean = false,
    bySide: Boolean = false,
    name: (BodyPart, Side?) -> String? = { _, _ -> null },
    captions: Boolean = true,
    onTap: ((BodyPart, Side?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val body = remember(sex) { Body.of(context, sex) }
    BoxWithConstraints(modifier.fillMaxWidth(), Alignment.TopCenter) {
        val widest = body.front.reach + body.back.reach
        val height = minOf(tall, (maxWidth - Gap) * (Body.TALL / (2 * widest)))
        Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
            listOf(body.front to "De frente", body.back to "De costas").forEach { (figure, caption) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Figure(figure, height, paint, joints, bySide, name, onTap)
                    if (captions) Text(caption, style = Type.Small)
                }
            }
        }
    }
}

private val Gap = 10.dp

/** Taps this close to a part still count, because fingers are wider than a biceps. */
private val Reach = 20.dp

@Composable
private fun Figure(
    figure: Figure,
    height: Dp,
    paint: (BodyPart, Side?) -> Color?,
    joints: Boolean,
    bySide: Boolean,
    name: (BodyPart, Side?) -> String?,
    onTap: ((BodyPart, Side?) -> Unit)?,
) {
    val haptics = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val named by rememberUpdatedState(name)
    val shownJoints = if (joints) figure.joints else emptyList()
    val places = remember(figure) { figure.pieces.map { it.part to it.side }.distinct() + figure.joints.map { it.part to it.side } }
    val colors: Map<Pair<BodyPart, Side?>, State<Color>> = places.associateWith { (part, side) ->
        key(part, side) { animateColorAsState(paint(part, side) ?: Color.Transparent, tween(260), label = "paint") }
    }
    fun answer(part: BodyPart, side: Side?) {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        tap?.invoke(part, side)
    }

    Box(Modifier.size(height * (figure.reach * 2 / Body.TALL), height)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(figure, joints, onTap != null) {
                if (tap == null) return@pointerInput
                detectTapGestures { at ->
                    val scale = size.height / Body.TALL
                    val point = Offset(at.x / scale - figure.reach, at.y / scale)
                    figure.at(point, Reach.toPx() / scale, joints) { part, side -> named(part, side) != null }?.let { (part, side) -> answer(part, side) }
                }
            },
        ) {
            val scale = size.height / Body.TALL
            withTransform({ scale(scale, scale, Offset.Zero); translate(figure.reach, 0f) }) { draw(figure, shownJoints, colors) }
        }
        if (onTap != null) {
            // The drawing is one canvas, so screen readers get a box over each part.
            val spots = shownJoints.map { Spot(it.part, it.side, it.at.x - 30, it.at.y - 30, 60f, 60f) } +
                figure.pieces.filter { bySide || it.side != Side.Left }.groupBy { it.part to it.side.takeIf { bySide } }.map { (place, pieces) ->
                    val biggest = pieces.maxBy { it.bounds.width * it.bounds.height }.bounds
                    Spot(place.first, place.second, biggest.left, biggest.top, biggest.width, biggest.height)
                }
            spots.distinctBy { name(it.part, it.side) }.forEach { spot ->
                val label = name(spot.part, spot.side) ?: return@forEach
                val unit = height / Body.TALL
                Box(
                    Modifier.offset(unit * (spot.left + figure.reach), unit * spot.top).width(unit * spot.width).height(unit * spot.height).semantics(mergeDescendants = true) {
                        contentDescription = label
                        role = Role.Checkbox
                        selected = paint(spot.part, spot.side) != null
                        onClick { answer(spot.part, spot.side); true }
                    },
                )
            }
        }
    }
}

private class Spot(val part: BodyPart, val side: Side?, val left: Float, val top: Float, val width: Float, val height: Float)

/** What lies under [point], or the nearest thing to it within [reach]. A joint wins over the muscles around it. */
internal fun Figure.at(point: Offset, reach: Float, joints: Boolean, tappable: (BodyPart, Side?) -> Boolean): Pair<BodyPart, Side?>? {
    if (joints) {
        this.joints.filter { tappable(it.part, it.side) }.minByOrNull { (it.at - point).getDistance() }
            ?.takeIf { (it.at - point).getDistance() <= JOINT * 1.6f }?.let { return it.part to it.side }
    }
    return pieces.filter { tappable(it.part, it.side) }.map { it to it.distance(point) }.minByOrNull { it.second }
        ?.takeIf { it.second <= reach }?.let { (piece, _) -> piece.part to piece.side }
}

private const val JOINT = 17f

private fun DrawScope.draw(figure: Figure, joints: List<Joint>, colors: Map<Pair<BodyPart, Side?>, State<Color>>) {
    // Light comes from above, like in the scenes, and everything quiet is see-through white.
    drawPath(figure.outline, Color.White.copy(alpha = 0.07f))
    val skin = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.34f), 1f to Color.White.copy(alpha = 0.15f), startY = 0f, endY = Body.TALL)
    val still = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 1f to Color.White.copy(alpha = 0.10f), startY = 0f, endY = Body.TALL)
    figure.pieces.forEach { piece ->
        val color = colors.getValue(piece.part to piece.side).value
        if (color.alpha < 1f) drawPath(piece.path, if (piece.part.muscle != null) skin else still)
        if (color.alpha > 0f) {
            // A glow around it, and the piece itself lit from its top to its bottom.
            drawPath(piece.path, color.copy(alpha = color.alpha * 0.28f), style = Stroke(15f, join = StrokeJoin.Round))
            drawPath(
                piece.path,
                Brush.verticalGradient(
                    listOf(lerp(color, Color.White, 0.28f).copy(alpha = color.alpha), color, lerp(color, Color.Black, 0.16f).copy(alpha = color.alpha)),
                    startY = piece.bounds.top, endY = piece.bounds.bottom,
                ),
            )
        }
    }
    joints.forEach { joint ->
        val color = colors.getValue(joint.part to joint.side).value
        drawCircle(Color.White.copy(alpha = 0.5f), JOINT * 0.62f, joint.at, style = Stroke(4f))
        if (color.alpha > 0f) {
            drawCircle(color.copy(alpha = color.alpha * 0.35f), JOINT * 1.7f, joint.at)
            drawCircle(color, JOINT, joint.at)
        }
    }
}

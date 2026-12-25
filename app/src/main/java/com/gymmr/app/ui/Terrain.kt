package com.gymmr.app.ui

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A mountain range made of points of light, seen while gliding over it.
 *
 * Rows are painted front to back and every column remembers the highest point so far, so whatever is
 * behind a ridge stays hidden.
 */
class Terrain {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var points = Array(SHADES) { FloatArray(0) }
    private val counts = IntArray(SHADES)
    private var skyline = FloatArray(0)

    /** @param horizon the height of the far edge, in pixels from the top. [travel] is in rows. */
    fun draw(scope: DrawScope, travel: Float, horizon: Float, alpha: Float = 1f) = with(scope) {
        val gap = 2.1.dp.toPx()
        val columns = (size.width / gap).toInt() + 1
        if (skyline.size != columns) {
            skyline = FloatArray(columns)
            points = Array(SHADES) { FloatArray(columns * ROWS * 2) }
        }
        skyline.fill(size.height)
        counts.fill(0)
        val unit = size.width.coerceAtMost(520.dp.toPx())
        val first = floor(travel)
        for (row in 0 until ROWS) {
            val z = 1f + (row - (travel - first)).coerceAtLeast(0f) * 0.034f
            val worldZ = (row + first) * 0.034f
            val ground = horizon + (size.height * 1.06f - horizon) / (z * z * 0.55f + 0.45f)
            val haze = exp(-(z - 1f) * 0.42f)
            for (column in 0 until columns) {
                val x = column * gap
                val worldX = (x - size.width / 2) / unit * z
                val height = height(worldX, worldZ)
                val y = ground - height * unit * 0.40f / z
                if (y >= skyline[column]) continue
                skyline[column] = y
                val slope = (height(worldX + 0.02f, worldZ) - height) * 50f
                val light = (0.10f + 0.62f * abs(slope).coerceAtMost(1.2f) + 0.42f * height) * haze
                val shade = (light * SHADES).toInt().coerceIn(0, SHADES - 1)
                val at = counts[shade]
                points[shade][at] = x
                points[shade][at + 1] = y
                counts[shade] = at + 2
            }
        }
        drawIntoCanvas { canvas -> flush(canvas, 1.15.dp.toPx(), alpha) }
    }

    private fun flush(canvas: Canvas, dot: Float, alpha: Float) {
        for (shade in 0 until SHADES) {
            val brightness = (shade + 1f) / SHADES
            paint.strokeWidth = dot * (0.75f + 0.45f * brightness)
            paint.color = android.graphics.Color.WHITE
            paint.alpha = (255 * brightness * alpha).toInt()
            canvas.nativeCanvas.drawPoints(points[shade], 0, counts[shade], paint)
        }
    }

    private fun height(x: Float, z: Float): Float {
        val broad = wave(x * 2.3f + 0.6f) * wave(z * 1.7f + 1.1f)
        val folds = wave(x * 4.9f + z * 2.6f + wave(z * 1.9f) * 1.2f)
        val ripple = wave(x * 9.7f - z * 5.3f)
        // Low in the middle, so the range opens up like a valley.
        val valley = 0.45f + (x * x * 1.3f).coerceAtMost(0.75f)
        return ((0.5f + 0.5f * broad) * 0.7f + folds * 0.20f + ripple * 0.05f + 0.1f) * valley
    }

    private companion object {
        const val ROWS = 110
        const val SHADES = 10
    }
}

private const val WAVE_STEPS = 4096
private val Wave = FloatArray(WAVE_STEPS) { sin(it * 2 * PI / WAVE_STEPS).toFloat() }

/** A sine from a table: the terrain asks for a couple hundred thousand of them per frame. */
private fun wave(angle: Float): Float =
    Wave[floor(angle * (WAVE_STEPS / (2 * PI.toFloat()))).toInt() and (WAVE_STEPS - 1)]

/** The moon of the landing and the gymmr logo are the same thing: a plate cut by lines of light. */
fun DrawScope.drawPlateMoon(center: Offset, radius: Float, glow: Float, lines: Int, hole: Float = 0.20f) {
    if (glow > 0f) {
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.17f * glow), Color.Transparent), center, radius * 2.7f,
            ),
            radius * 2.7f, center,
        )
    }
    drawCircle(Colors.Black, radius, center)
    val step = radius * 2 / lines
    for (line in 0 until lines) {
        // Slices get thinner on the way down.
        val thickness = step * (1f - 0.68f * line / (lines - 1f))
        val top = center.y - radius + line * step
        slice(center, radius, radius * hole, top, top + thickness, 1f - 0.45f * line / lines)
    }
}

private fun DrawScope.slice(center: Offset, radius: Float, hole: Float, top: Float, bottom: Float, alpha: Float) {
    fun disc(r: Float) = Path().apply { addOval(Rect(center, r)) }
    val band = Path().apply { addRect(Rect(center.x - radius, top, center.x + radius, bottom)) }
    val ring = Path.combine(PathOperation.Difference, disc(radius), disc(hole))
    drawPath(
        Path.combine(PathOperation.Intersect, ring, band),
        Colors.White, alpha,
    )
}

private const val STARS = 46

fun DrawScope.drawStars(top: Float, bottom: Float, alpha: Float) {
    repeat(STARS) { i ->
        fun random(salt: Int) = (sin((i * 127.1f + salt * 311.7f)) * 43758.547f).let { it - floor(it) }
        val at = Offset(random(1) * size.width, top + random(2) * (bottom - top))
        val bright = alpha * (0.15f + 0.5f * random(3))
        if (i % 6 == 0) {
            val arm = 2.6.dp.toPx()
            drawLine(Color.White, at - Offset(arm, 0f), at + Offset(arm, 0f), 1.dp.toPx(), alpha = bright)
            drawLine(Color.White, at - Offset(0f, arm), at + Offset(0f, arm), 1.dp.toPx(), alpha = bright)
        } else {
            drawCircle(Color.White, sqrt(random(4)) * 1.1.dp.toPx(), at, bright)
        }
    }
}

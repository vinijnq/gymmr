package com.gymmr.app.rank

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.bayer
import com.gymmr.app.ui.mix
import com.gymmr.app.ui.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WHITE = 0xFFFFFFFF.toInt()
private const val DARK = 0xFF07060C.toInt()
private const val TURN = (2 * PI).toFloat()

/**
 * The badge of a division: a window in a frame, with the mountain in it and the sun a bit higher in each one. The
 * first three are round like coins, the next three are cut like stones, and the last three shine.
 *
 * @param n how many pixels it is across. @return colors, zero where there is nothing.
 */
internal fun paintEmblem(division: Division, n: Int): IntArray {
    val light = division.light.toArgb()
    val deep = division.deep.toArgb()
    val at = division.ordinal
    val shines = at >= Division.Legend.ordinal
    // The small ones need more of the window than of the rays.
    val size = if (shines) (if (n < 40) 0.72f else 0.66f) else 0.94f
    val frame = maxOf(size * 0.17f, 3.2f / n)
    val sides = when (division) { Division.Platinum -> 6; Division.Diamond -> 4; Division.Master -> 8; else -> 0 }

    /** How far inside the edge a point is. */
    fun depth(u: Float, v: Float): Float {
        val r = hypot(u, v)
        if (sides == 0) return size - r
        val part = TURN / sides
        // Turned so that there is always a corner on top, but for the eight sides, which stand flat.
        val angle = atan2(v, u) + TURN / 4 + if (sides == 8) part / 2 else 0f
        val off = angle - floor(angle / part) * part - part / 2
        val reach = if (sides == 4) 0.72f else if (sides == 6) 0.86f else 0.9f
        return reach - r * cos(off)
    }

    /** Whether there is a ray here, outside of the frame. */
    fun ray(u: Float, v: Float): Boolean {
        val r = hypot(u, v)
        val rays = when (division) { Division.Legend -> 8; Division.Insane -> 16; Division.God -> 12; else -> return false }
        val turn = (atan2(v, u) / TURN + 0.25f + 1f) * rays
        val index = floor(turn + 0.5f).toInt()
        val off = abs(turn - index) * TURN / rays * r
        val long = index % 2 == 0
        val from = size + if (division == Division.God) 0.10f else 0.02f
        val to = if (long) 0.99f else 0.84f
        if (r < from || r > to) return false
        val wide = (if (division == Division.Insane) 0.10f else 0.085f) * if (long) 1f else 0.85f
        return off < maxOf(wide * (1 - (r - from) / (to - from) * 0.85f), 1.1f / n)
    }

    val sunX = -0.20f + 0.05f * at
    val sunY = 0.26f - 0.075f * at
    val sunSize = 0.17f + 0.012f * at
    val peak = 0.10f - 0.055f * at
    val scale = if (shines) 0.70f else if (division == Division.Diamond) 0.82f else 0.94f
    fun tone(value: Float, x: Int, y: Int, steps: Int) = (floor(value * steps + bayer(x, y)) / steps).coerceIn(0f, 1f)

    return IntArray(n * n) { i ->
        val x = i % n
        val y = i / n
        val u = (x + 0.5f) / n * 2 - 1
        val v = (y + 0.5f) / n * 2 - 1
        val inside = depth(u, v)
        if (inside <= 0) {
            if (ray(u, v)) mix(light, WHITE, tone((1f - hypot(u, v)) * 1.1f, x, y, 4)) else 0
        } else if (inside < frame) {
            // Metal, with the light coming from the upper left and an edge on each side.
            val lit = (-u - v) / 1.9f * 0.5f + 0.5f
            val step = 2f / n
            when {
                inside < step -> mix(light, DARK, 0.52f - 0.38f * lit)
                inside > frame - step -> mix(light, DARK, 0.30f + 0.42f * lit)
                else -> {
                    // Two bright bands across it, like anything that was polished.
                    val gleam = smooth(1 - abs((u - v) * 0.7f + 0.42f) / 0.20f) * 0.55f
                    val t = tone(0.16f + 0.72f * lit, x, y, 5)
                    mix(if (t < 0.5f) mix(mix(light, DARK, 0.55f), light, t * 2) else mix(light, WHITE, (t - 0.5f) * 0.9f), WHITE, tone(gleam, x, y, 4))
                }
            }
        } else {
            val a = u / scale
            val b = v / scale
            val sun = hypot(a - sunX, b - sunY) / sunSize
            val big = peak + abs(a - 0.16f) * 1.02f + 0.05f * sin(a * 21f + at)
            val small = 0.30f - 0.012f * at + abs(a + 0.44f) * 0.62f + 0.04f * sin(a * 17f + 2 * at)
            when {
                b > 0.52f + 0.05f * sin(a * 6f) -> deep
                b > small -> mix(deep, light, tone(0.30f - (b - small) * 0.6f, x, y, 4))
                b > big -> {
                    val facing = a < 0.16f + 0.10f * sin(b * 16f)
                    val snow = at >= Division.Platinum.ordinal && b < peak + 0.16f + 0.05f * sin(a * 40f)
                    if (snow) mix(light, WHITE, if (facing) 0.85f else 0.35f) else mix(deep, light, if (facing) 0.62f else 0.36f)
                }
                sun <= 1f -> mix(WHITE, light, tone(sun * 0.35f, x, y, 4))
                else -> {
                    val glow = (1 - (sun - 1) / 2.6f).coerceIn(0f, 1f)
                    val sky = mix(mix(deep, light, 0.10f), mix(deep, light, 0.62f), tone((b + 0.8f) / 1.35f, x, y, 7))
                    mix(sky, WHITE, tone(glow * glow * 0.45f, x, y, 6))
                }
            }
        }
    }
}

private val emblems = mutableMapOf<Pair<Division, Int>, ImageBitmap>()

/** The badge as a picture. There are few of them, and each is painted once. */
internal fun emblem(division: Division, n: Int): ImageBitmap = synchronized(emblems) {
    emblems.getOrPut(division to n) { Bitmap.createBitmap(paintEmblem(division, n), n, n, Bitmap.Config.ARGB_8888).asImageBitmap() }
}

/** The badge on a screen. It says nothing by itself: the name of the division always goes next to it. */
@Composable
fun Emblem(division: Division, size: Dp, modifier: Modifier = Modifier) {
    val pixels = with(LocalDensity.current) { size.toPx() }.roundToInt()
    // Whole squares only, and enough of them for the small ones to still be told apart.
    val side = with(LocalDensity.current) { (if (size < 72.dp) 1.dp else 2.dp).toPx() }.roundToInt().coerceAtLeast(1)
    val n = (pixels / side).coerceIn(20, 96)
    val picture = remember(division, n) { emblem(division, n) }
    Canvas(modifier.size(size)) {
        val shown = this.size.width.toInt() / n * n
        drawImage(picture, dstOffset = IntOffset((pixels - shown) / 2, (pixels - shown) / 2), dstSize = IntSize(shown, shown), filterQuality = FilterQuality.None)
    }
}

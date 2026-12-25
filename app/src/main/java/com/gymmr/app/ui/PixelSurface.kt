package com.gymmr.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Fills a grid of colors for a given frame. Zero is transparent. */
typealias PaintPixels = (out: IntArray, frame: Int) -> Unit

/**
 * A picture made of squares of [pixel], redrawn every [frameMillis], or never if that is zero.
 * [painter] is called again only when the grid changes size.
 */
@Composable
fun PixelSurface(modifier: Modifier, pixel: Dp, frameMillis: Long, painter: (w: Int, h: Int) -> PaintPixels) {
    var frame by remember { mutableIntStateOf(0) }
    if (frameMillis > 0) {
        LaunchedEffect(Unit) {
            // Animations turned off in the system settings: hold still.
            if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
            while (true) {
                delay(frameMillis)
                frame++
            }
        }
    }
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val side = pixel.toPx().roundToInt().coerceAtLeast(1)
            val w = ceil(size.width / side).toInt().coerceAtLeast(1)
            val h = ceil(size.height / side).toInt().coerceAtLeast(1)
            val paint = painter(w, h)
            val pixels = IntArray(w * h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            onDrawBehind {
                paint(pixels, frame)
                bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
                drawImage(
                    bitmap.asImageBitmap(),
                    dstSize = IntSize(w * side, h * side),
                    filterQuality = FilterQuality.None,
                )
            }
        },
    )
}

/** Simple shapes on a grid of pixels. Coordinates round to the nearest one. */
class PixelPen(val w: Int, val h: Int, private val out: IntArray) {
    fun dot(x: Int, y: Int, color: Long) {
        if (x in 0 until w && y in 0 until h) out[y * w + x] = color.toInt()
    }

    fun box(x: Number, y: Number, width: Number, height: Number, color: Long) {
        val left = x.toFloat().roundToInt()
        val top = y.toFloat().roundToInt()
        for (py in top until top + height.toInt()) for (px in left until left + width.toInt()) dot(px, py, color)
    }

    fun disc(cx: Float, cy: Float, radius: Float, color: Long) {
        for (y in (cy - radius).toInt()..(cy + radius).toInt() + 1) for (x in (cx - radius).toInt()..(cx + radius).toInt() + 1) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) dot(x, y, color)
        }
    }

    /** A limb through all [points], as x and y pairs. */
    fun limb(thickness: Int, color: Long, vararg points: Pair<Float, Float>) {
        points.toList().zipWithNext { (x0, y0), (x1, y1) ->
            val steps = max(1, ceil(max(abs(x1 - x0), abs(y1 - y0))).toInt())
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val offset = (thickness - 1) / 2f
                box(x0 + (x1 - x0) * t - offset, y0 + (y1 - y0) * t - offset, thickness, thickness, color)
            }
        }
    }
}

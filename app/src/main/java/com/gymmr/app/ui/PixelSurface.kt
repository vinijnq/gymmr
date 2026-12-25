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
import kotlin.math.ceil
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

package com.gymmr.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Milliseconds of animation so far, in steps of [stepMillis]. It stops while the app is not on screen,
 * and never starts if animations are turned off in the system settings.
 */
@Composable
fun rememberClock(stepMillis: Long, start: Long = 0): LongState {
    val elapsed = remember { mutableLongStateOf(start) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (true) {
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
            delay(stepMillis)
            elapsed.longValue += stepMillis
        }
    }
    return elapsed
}

/** Fills a grid of colors for a given frame. Zero is transparent. */
typealias PaintPixels = (out: IntArray, frame: Int) -> Unit

/**
 * A picture made of squares of [pixel], redrawn every [frameMillis], or never if that is zero.
 * [painter] is called again only when the grid changes size.
 */
@Composable
fun PixelSurface(modifier: Modifier, pixel: Dp, frameMillis: Long, painter: (w: Int, h: Int) -> PaintPixels) {
    val clock = if (frameMillis > 0) rememberClock(frameMillis) else null
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val side = pixel.toPx().roundToInt().coerceAtLeast(1)
            val w = ceil(size.width / side).toInt().coerceAtLeast(1)
            val h = ceil(size.height / side).toInt().coerceAtLeast(1)
            val paint = painter(w, h)
            val pixels = IntArray(w * h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            onDrawBehind {
                paint(pixels, clock?.let { (it.value / frameMillis).toInt() } ?: 0)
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

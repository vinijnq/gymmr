package com.gymmr.app.rank

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.painting
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

/** How big a square of the mountain is, and how many of them each division is tall. */
internal val SQUARE = 3.dp
internal const val FLOOR = 72

/** The mountain with somebody on it. It is the same picture on every screen, painted once for each width and place. */
internal class View(val mountain: Mountain, val picture: ImageBitmap, val side: Int)

private data class Asked(val w: Int, val side: Int, val at: Float?)

/** The card, the screens and the board each have their own, and going back to one is not to paint it again. */
private val views = object : LinkedHashMap<Asked, View>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<Asked, View>) = size > 3
}

/** @param at how high somebody is, or null for a mountain with nobody on it. */
@Composable
internal fun rememberView(width: Int, at: Float?): View? {
    val side = with(LocalDensity.current) { SQUARE.toPx() }.roundToInt().coerceAtLeast(1)
    val w = ceil(width / side.toFloat()).toInt().coerceAtLeast(1)
    val asked = Asked(w, side, at)
    val view by produceState(views[asked], asked) {
        value = views[asked] ?: withContext(painting) {
            val mountain = Mountain(w, FLOOR)
            val pixels = mountain.paint(at ?: 0f)
            if (at != null) drawDog(pixels, w, mountain.path(at).roundToInt(), mountain.rowOf(at) - 1)
            View(mountain, Bitmap.createBitmap(pixels, w, mountain.h, Bitmap.Config.ARGB_8888).asImageBitmap(), side)
        }.also { views[asked] = it }
    }
    return view
}

/**
 * A stretch of the mountain, as tall as there is room for.
 *
 * @param at how high somebody is. @param around the height to look at. @param level where in the picture that goes, 0 being its top.
 */
@Composable
internal fun Stretch(at: Float?, around: Float, modifier: Modifier = Modifier, level: Float = 0.62f) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val view = rememberView(constraints.maxWidth, at)
        Canvas(Modifier.fillMaxSize()) {
            val (mountain, picture, side) = view?.let { Triple(it.mountain, it.picture, it.side) } ?: return@Canvas
            val rows = ceil(size.height / side).toInt().coerceAtMost(mountain.h)
            val top = (mountain.rowOf(around) - rows * level).roundToInt().coerceIn(0, mountain.h - rows)
            drawImage(picture, IntOffset(0, top), IntSize(mountain.w, rows), IntOffset.Zero, IntSize(mountain.w * side, rows * side), filterQuality = FilterQuality.None)
        }
    }
}

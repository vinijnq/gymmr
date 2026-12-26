package com.gymmr.app.ui

import android.graphics.Bitmap
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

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

/** Where pictures are painted. Never where the typing is handled, or every picture holds up a key. Tests paint in turn. */
@VisibleForTesting
var painting: CoroutineContext = Dispatchers.Default

/**
 * A picture made of squares of [pixel], redrawn every [frameMillis], or never if that is zero.
 * [painter] is called again only when the grid changes size.
 *
 * Only the very first picture is painted on the spot, so that no screen opens empty. After that the last one
 * stays up until the next is ready, which is what happens while the keyboard slides in and changes the size.
 */
@Composable
fun PixelSurface(modifier: Modifier, pixel: Dp, frameMillis: Long, painter: (w: Int, h: Int) -> PaintPixels) {
    val clock = if (frameMillis > 0) rememberClock(frameMillis) else null
    val easel = remember { Easel() }
    val side by rememberUpdatedState(with(LocalDensity.current) { pixel.toPx().roundToInt().coerceAtLeast(1) })
    val newest by rememberUpdatedState(painter)
    fun paint() = easel.paint(newest, side, clock?.let { (it.longValue / frameMillis).toInt() } ?: 0)

    LaunchedEffect(easel, clock, frameMillis) {
        // Whatever the painting looks at has it painted again when it changes. With nothing in between, a sheet
        // is only painted over once the one after it is up.
        snapshotFlow { if (easel.open) paint() else null }.buffer(Channel.RENDEZVOUS).flowOn(painting).collect { if (it != null) easel.show(it) }
    }
    Spacer(
        modifier.clipToBounds().onSizeChanged { easel.size = it }.drawBehind {
            if (easel.empty) {
                easel.size = IntSize(size.width.roundToInt(), size.height.roundToInt())
                Snapshot.withoutReadObservation { easel.show(paint()) }
                easel.open = true
            }
            with(easel) { draw() }
        },
    )
}

private class Sheet(val w: Int, val h: Int, val side: Int, val pixels: IntArray)

/** Everything it takes to paint one size of picture. Two sheets, so that one can be up while the other is painted. */
private class Desk(val painter: (w: Int, h: Int) -> PaintPixels, val w: Int, val h: Int, val side: Int) {
    private val paint = painter(w, h)
    private val sheets = List(2) { Sheet(w, h, side, IntArray(w * h)) }
    private var turn = 0

    fun next(frame: Int): Sheet {
        turn = 1 - turn
        return sheets[turn].also { paint(it.pixels, frame) }
    }
}

/** What is up, and what is being painted. Only one thread at a time paints: the first one opens it for the other. */
private class Easel {
    var size by mutableStateOf(IntSize.Zero)
    var open by mutableStateOf(false)
    private var desk: Desk? = null

    private var side = 1
    private var bitmap: Bitmap? = null
    private var shown by mutableIntStateOf(0)
    val empty get() = bitmap == null

    fun paint(painter: (w: Int, h: Int) -> PaintPixels, side: Int, frame: Int): Sheet {
        val w = squares(size.width, side)
        val h = squares(size.height, side)
        val desk = desk?.takeIf { it.painter === painter && it.w == w && it.h == h && it.side == side } ?: Desk(painter, w, h, side).also { desk = it }
        return desk.next(frame)
    }

    fun show(sheet: Sheet) {
        val bitmap = bitmap?.takeIf { it.width == sheet.w && it.height == sheet.h } ?: Bitmap.createBitmap(sheet.w, sheet.h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(sheet.pixels, 0, sheet.w, 0, 0, sheet.w, sheet.h)
        this.bitmap = bitmap
        side = sheet.side
        shown++
    }

    fun DrawScope.draw() {
        shown // Read here, so that a new sheet is drawn.
        val image = bitmap?.asImageBitmap() ?: return
        // One made for another size keeps its feet on the ground, and its top row goes on up if there is room.
        val top = (squares(size.height.roundToInt(), side) - image.height) * side
        val left = (squares(size.width.roundToInt(), side) - image.width) * side / 2
        if (top > 0) drawImage(image, srcSize = IntSize(image.width, 1), dstOffset = IntOffset(left, 0), dstSize = IntSize(image.width * side, top), filterQuality = FilterQuality.None)
        drawImage(image, dstOffset = IntOffset(left, top), dstSize = IntSize(image.width * side, image.height * side), filterQuality = FilterQuality.None)
    }

    private fun squares(length: Int, side: Int) = ceil(length / side.toFloat()).toInt().coerceAtLeast(1)
}

package com.gymmr.app.training

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.R
import com.gymmr.app.gym.Picture
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Guest
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.rememberClock

/** Where the drawings of the exercises come from. */
val LocalSprites = compositionLocalOf<Sprites?> { null }

/** The drawing of an exercise, or null while there is none here. */
@Composable
fun rememberStrip(id: String?): Strip? {
    val sprites = LocalSprites.current
    val strip by produceState(id?.let { sprites?.ready(it) }, id, sprites) { value = id?.let { sprites?.get(it) } }
    return strip
}

/** A landscape with somebody doing the exercise in it, both on the same grid of pixels. */
@Composable
fun ExerciseScene(scene: Scene, exercise: Exercise?, modifier: Modifier, sun: () -> Float, ceiling: Dp, pixel: Dp, below: Dp = 0.dp) {
    val strip = rememberStrip(exercise?.id)
    val clock = rememberClock(Strip.STEP)
    Box(modifier) {
        if (strip == null && exercise == null) {
            PixelScene(scene, Modifier.fillMaxSize(), sun, Actor.Nobody, ceiling = ceiling, pixel = pixel)
            return@Box
        }
        val guest: Guest = remember(strip) {
            val pixels = strip?.let { IntArray(it.bitmap.width * FRAME).also { all -> it.bitmap.getPixels(all, 0, it.bitmap.width, 0, 0, it.bitmap.width, FRAME) } }
            val draw: Guest = { out, w, h, floor ->
                if (strip != null && pixels != null) {
                    val from = strip.frame(clock.longValue) * FRAME
                    val left = (w - FRAME) / 2
                    // The shadow lies on the ground, so the drawing ends a little below where it starts.
                    val top = floor + SUNK - strip.floor
                    for (y in 0 until FRAME) for (x in 0 until FRAME) {
                        val color = pixels[y * strip.bitmap.width + from + x]
                        if (color ushr 24 == 0 || left + x !in 0 until w || top + y !in 0 until h) continue
                        out[(top + y) * w + left + x] = color
                    }
                }
            }
            draw
        }
        PixelScene(scene, Modifier.fillMaxSize(), sun, ceiling = ceiling, pixel = pixel, guest = guest)
        // Until the drawing gets here, at least what it is done on.
        if (strip == null) exercise?.picture?.let { Picture(it, Modifier.align(Alignment.BottomCenter).padding(bottom = below + 28.dp).size(132.dp)) }
    }
}

private const val SUNK = 4

private val Exercise.picture: Int?
    get() = if (id == "bench-press") R.drawable.gym_bench_press else needs.firstOrNull()?.picture

/**
 * A small drawing of an exercise. As big as fits in whole pixels, because half a pixel would blur it.
 *
 * @param moving whether it does the exercise, or just holds its peak. A long list of them moving would be a lot.
 */
@Composable
fun Thumb(exercise: Exercise, size: Dp, modifier: Modifier = Modifier, moving: Boolean = false) {
    val strip = rememberStrip(exercise.id)
    val clock = if (moving) rememberClock(Strip.STEP) else null
    Box(modifier.size(size).clip(ThumbShape).background(Colors.Card).border(1.dp, Colors.Border, ThumbShape), Alignment.Center) {
        if (strip == null) {
            exercise.picture?.let { Picture(it, Modifier.fillMaxSize()) }
        } else {
            val image = remember(strip) { strip.bitmap.asImageBitmap() }
            Canvas(Modifier.fillMaxSize()) {
                val side = (this.size.width.toInt() / FRAME).coerceAtLeast(1) * FRAME
                val at = IntOffset((this.size.width.toInt() - side) / 2, (this.size.height.toInt() - side) / 2)
                val frame = clock?.let { strip.frame(it.longValue) } ?: (strip.frames - 1)
                drawImage(image, IntOffset(frame * FRAME, 0), IntSize(FRAME, FRAME), at, IntSize(side, side), filterQuality = FilterQuality.None)
            }
        }
    }
}

private val ThumbShape = RoundedCornerShape(12.dp)

/** RepDB's licence asks for these very words, with the link, wherever its drawings are shown. */
@Composable
fun Credit(modifier: Modifier = Modifier) {
    val links = LocalUriHandler.current
    Text(
        "Exercise data by RepDB (repdb.co)",
        modifier.fillMaxWidth().pressable(label = "Abrir o site do RepDB", role = Role.Button) { links.openUri("https://repdb.co") }.padding(vertical = 14.dp),
        Type.Small.copy(textAlign = TextAlign.Center),
    )
}

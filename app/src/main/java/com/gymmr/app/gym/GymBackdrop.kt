package com.gymmr.app.gym

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.R
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.PixelPainter
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.mix
import com.gymmr.app.ui.smooth
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** The same room follows each machine from its thumbnail to the top of the deck. */
private fun lightFor(@DrawableRes picture: Int) = when (picture) {
    R.drawable.gym_rack, R.drawable.gym_leg_curl, R.drawable.gym_leg_extension,
    R.drawable.gym_leg_press, R.drawable.gym_exercise_bike -> Scene.Dusk
    R.drawable.gym_pull_up_bar, R.drawable.gym_lat_pulldown, R.drawable.gym_rower,
    R.drawable.gym_barbell, R.drawable.gym_elliptical -> Scene.Night
    else -> Scene.Sunset
}

/** Cache the whole room independently of the model, so turning it costs no extra scenery frames. */
internal fun Modifier.gymBackdrop(@DrawableRes picture: Int) = drawWithCache {
    val side = 2.dp.roundToPx().coerceAtLeast(1)
    val w = ceil(size.width / side).toInt().coerceAtLeast(1)
    val h = ceil(size.height / side).toInt().coerceAtLeast(1)
    val pixels = gymRoom(lightFor(picture), w, h)
    val room = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    onDrawBehind {
        drawImage(room, dstSize = IntSize(w * side, h * side), filterQuality = FilterQuality.None)
    }
}

/** The view through the windows is the workout landscape, without its outdoor stage. */
internal fun gymRoom(scene: Scene, w: Int, h: Int): IntArray {
    val dark = scene.front.toInt()
    val base = GymScene.front.toInt()
    val light = scene.sky.last().toInt()
    val pixels = IntArray(w * h) { base }
    if (minOf(w, h) < 12) return pixels
    val small = minOf(w, h) < 72
    val sill = (h * if (small) 0.40f else 0.415f).roundToInt()
    val outside = (sill * 1.18f).roundToInt()
    PixelPainter(scene, w, outside, Actor.Nobody, ceiling = 0, open = true)
        .paint(pixels, frame = 0, sunHeight = 0.88f)

    // Apartment blocks at the water's edge. Keep a gap in the middle for the mountains and their reflection.
    if (!small) {
        val random = Random(scene.seed)
        var left = 0
        while (left < w) {
            val width = random.nextInt(4, 10)
            val edge = abs(left.toFloat() / w - 0.5f) * 2
            val roof = sill - (sill * edge * random.nextFloat() * 0.27f).roundToInt()
            val wall = mix(dark, scene.hills.last().toInt(), random.nextFloat() * 0.45f)
            for (x in left until minOf(left + width, w)) for (y in roof until sill) {
                val lit = (x - left) % 3 == 1 && (y - roof) % 3 == 2 && random.nextInt(5) == 0
                pixels[y * w + x] = if (lit) mix(wall, light, 0.65f) else wall
            }
            left += width
        }
    }

    val post = (w * 0.16f).roundToInt()
    val rim = mix(dark, light, 0.32f)
    val floor = sill + if (small) 1 else 5
    for (y in 0 until floor) for (x in 0 until w) {
        val at = y * w + x
        val edge = minOf(x, w - 1 - x)
        pixels[at] = when {
            small -> mix(pixels[at], dark, 0.54f)
            y == sill || y == 3 || edge == 3 || edge == post + 1 -> rim
            y < 3 || y > sill || edge < 3 || edge in post - 1..post -> dark
            else -> mix(pixels[at], dark, 0.08f + 0.30f * y / sill)
        }
    }

    // Rubber tiles open out towards the viewer. The panes cast angled strips of light across them.
    val tile = mix(dark, scene.sky[2].toInt(), 0.50f)
    var lastRow = -1
    for (y in floor until h) {
        val depth = (y - floor).toFloat() / (h - floor)
        val spread = 1f + depth * 2.5f
        val row = (12f * depth / spread).toInt()
        val fade = smooth((depth - 0.43f) / 0.53f)
        for (x in 0 until w) {
            val u = x.toFloat() / w
            val pane = u + (scene.sunX - 0.5f) * depth * 1.8f
            val reflected = (1f - abs(pane - scene.sunX) * 2.4f).coerceAtLeast(0f)
            val shadow = pane !in 0.02f..0.98f || abs(abs(pane - 0.5f) - 0.34f) < 0.015f
            val shine = if (small || shadow) 0f else (0.09f + 0.30f * reflected) * (1f - depth)
            val column = (u - 0.5f) * 8 / spread + 4.5f
            val joint = row != lastRow || column % 1f < 8f / (w * spread)
            val color = mix(tile, light, shine)
            pixels[y * w + x] = mix(if (joint && !small) mix(color, dark, 0.29f) else color, base, fade)
        }
        lastRow = row
    }
    return pixels
}

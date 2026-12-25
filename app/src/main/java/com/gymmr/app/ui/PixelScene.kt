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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

enum class Prop { Bench, PullUpBars, SquatRack, Palms, Hammock }

/**
 * A place, painted in pixels. Each kind of workout has its own, food has the valley and rest has the beach.
 *
 * @param sky from the top of the picture down to the horizon.
 * @param hills back to front.
 * @param accent the one color the interface may borrow from the scene.
 */
enum class Scene(
    val sky: List<Long>,
    val sun: Long,
    val hills: List<Long>,
    val water: Long?,
    val front: Long,
    val cloud: Long,
    val accent: Color,
    val stars: Boolean,
    val sunX: Float,
    val prop: Prop,
    val seed: Int,
) {
    Sunset(
        sky = listOf(0xFF2B1B33, 0xFF5B2A3F, 0xFFA3423F, 0xFFE0703F, 0xFFFFB25E),
        sun = 0xFFFFF0B8, hills = listOf(0xFFB9563F, 0xFF7E3440), water = 0xFF6E2F3D, front = 0xFF1D0F1B,
        cloud = 0xFF8C4650, accent = Color(0xFFFF9D5C), stars = false, sunX = 0.30f, prop = Prop.Bench, seed = 11,
    ),
    Night(
        sky = listOf(0xFF0B0F2B, 0xFF1A2152, 0xFF343A80, 0xFF6A5FA8, 0xFFB68AC0),
        sun = 0xFFF4F1FF, hills = listOf(0xFF565294, 0xFF343769), water = 0xFF2A2F66, front = 0xFF090B1F,
        cloud = 0xFF2D3268, accent = Color(0xFF9DA6FF), stars = true, sunX = 0.70f, prop = Prop.PullUpBars, seed = 29,
    ),
    Dusk(
        sky = listOf(0xFF1C1238, 0xFF41205F, 0xFF7C357F, 0xFFC45590, 0xFFF59AA0),
        sun = 0xFFFFE9A6, hills = listOf(0xFFA34B8A, 0xFF6E3479, 0xFF43235C), water = null, front = 0xFF160C26,
        cloud = 0xFF5F2F6E, accent = Color(0xFFEE8FC0), stars = true, sunX = 0.34f, prop = Prop.SquatRack, seed = 47,
    ),
    Valley(
        sky = listOf(0xFF0D2430, 0xFF17454D, 0xFF2F7568, 0xFF7DB48A, 0xFFEBDD9C),
        sun = 0xFFFFF3BE, hills = listOf(0xFF5F9E82, 0xFF36705F, 0xFF1E4A45), water = null, front = 0xFF081A1B,
        cloud = 0xFF3B7068, accent = Color(0xFF8FD6A6), stars = false, sunX = 0.66f, prop = Prop.Palms, seed = 83,
    ),
    Beach(
        sky = listOf(0xFF1B4A73, 0xFF2F7596, 0xFF62A9B5, 0xFFAEDACB, 0xFFFBE6C4),
        sun = 0xFFFFFBE6, hills = listOf(0xFF6FA9B0, 0xFF43808F), water = 0xFF2C7690, front = 0xFF0A2333,
        cloud = 0xFFB9DDD8, accent = Color(0xFF9ADBE0), stars = false, sunX = 0.30f, prop = Prop.Hammock, seed = 101,
    ),
}

/** Paints a [scene] on a grid of [w] by [h] pixels. */
class PixelPainter(
    private val scene: Scene,
    private val w: Int,
    private val rows: Int,
    private val fade: Boolean,
) {
    /** A fading picture gets extra ground to dissolve, so the scene itself stays whole. */
    private val h = if (fade) (rows * 0.84f).roundToInt() else rows

    private val sky = scene.sky.map { it.toInt() }
    private val sun = scene.sun.toInt()
    private val front = scene.front.toInt()
    private val horizon = (h * if (scene.water != null) 0.66f else 0.74f).roundToInt()
    private val sunRadius = max(4f, min(w * 0.13f, h * 0.17f))
    private val hills = scene.hills.mapIndexed { i, color -> color.toInt() to ridge(i) }
    private val foreground = Foreground(w, rows, h, scene).mask

    /** How high the sun is, from 0 (half behind the mountains) to 1. [frame] moves water, clouds and stars. */
    fun paint(out: IntArray, frame: Int, sunHeight: Float) {
        val sunX = scene.sunX * w
        val sunY = lerp(hills[0].second[sunX.toInt()].toFloat(), max(sunRadius * 1.6f, h * 0.24f), sunHeight)
        for (y in 0 until rows) for (x in 0 until w) {
            out[y * w + x] = when {
                fade && fadedAway(x, y) -> 0
                foreground[y * w + x] -> front
                else -> land(x, y, frame) ?: sky(x, y, frame, sunX, sunY)
            }
        }
    }

    private fun fadedAway(x: Int, y: Int): Boolean {
        val amount = (y - rows * 0.80f) / (rows * 0.20f)
        return amount > 0f && bayer(x, y) < amount * 1.05f
    }

    private fun ridge(layer: Int): IntArray {
        val layers = scene.hills.size
        val base = horizon - h * (0.17f - 0.13f * layer / layers)
        val size = min(h, w) * (0.34f - 0.06f * layer)
        return IntArray(w) { x ->
            val u = x / w.toFloat()
            val rough = fbm(u * (3.2f + layer) + layer * 7.3f, scene.seed + layer)
            (base - (rough - 0.35f) * size).roundToInt()
        }
    }

    private fun land(x: Int, y: Int, frame: Int): Int? {
        if (scene.water != null && y >= horizon) return water(x, y, frame, scene.water.toInt())
        for (i in hills.indices.reversed()) {
            val (color, top) = hills[i]
            if (y >= top[x]) {
                // Haze gathers at the foot of each range.
                val depth = (y - top[x]) / (h * 0.22f)
                return mix(color, sky[sky.lastIndex - 1], stepped(depth * 0.4f, 6, x, y).coerceAtMost(0.32f))
            }
        }
        return null
    }

    private fun water(x: Int, y: Int, frame: Int, color: Int): Int {
        val depth = (y - horizon) / max(1f, (h - horizon).toFloat())
        val base = mix(color, front, stepped(depth * 0.7f, 6, x, y))
        val run = 2 + (hash(y, 3) * 4).toInt()
        val cell = (x + (hash(y, 5) * 9).toInt()) / run
        val spark = hash(cell * 31 + y * 57, (frame + (hash(cell, y) * 4).toInt()) / 4)
        val away = abs(x - scene.sunX * w) / (sunRadius * (0.9f + depth * 1.8f))
        return when {
            spark < 0.62f * (1f - away) -> mix(sun, color, 0.15f + depth * 0.35f)
            spark > 0.86f -> mix(base, sky.last(), 0.28f)
            else -> base
        }
    }

    private fun sky(x: Int, y: Int, frame: Int, sunX: Float, sunY: Float): Int {
        val d = hypot(x + 0.5f - sunX, y + 0.5f - sunY) / sunRadius
        if (d <= 1f) return disc((x + 0.5f - sunX) / sunRadius, (y + 0.5f - sunY) / sunRadius, x, y)
        val at = stepped(y / horizon.toFloat(), 22, x, y).coerceIn(0f, 1f) * (sky.size - 1)
        val band = at.toInt().coerceAtMost(sky.size - 2)
        var color = mix(sky[band], sky[band + 1], at - band)
        if (scene.stars && y < h * 0.5f) star(x, y, frame)?.let { color = mix(color, sun, it) }
        cloud(x, y, frame)?.let { color = mix(color, scene.cloud.toInt(), it) }
        val glow = (1f - (d - 1f) / 3.4f).coerceIn(0f, 1f)
        return mix(color, sun, stepped(glow * glow * 0.5f, 12, x, y).coerceIn(0f, 1f))
    }

    /** The sun warms up towards its lower edge. At night it is a moon, with craters. */
    private fun disc(u: Float, v: Float, x: Int, y: Int): Int {
        val crater = scene == Scene.Night && Craters.any { (cu, cv, r) -> hypot(u - cu, v - cv) < r }
        val shade = stepped(smooth((v + 0.3f) / 1.3f) * 0.5f, 5, x, y).coerceIn(0f, 1f)
        return mix(sun, sky.last(), if (crater) shade.coerceAtLeast(0.4f) else shade)
    }

    private fun star(x: Int, y: Int, frame: Int): Float? {
        fun lit(px: Int, py: Int) = hash(px * 13 + 7, py * 29 + scene.seed)
        val here = lit(x, y)
        if (here > 0.993f) return if (hash(x + y * 3, frame / 5) > 0.25f) 0.9f else 0.35f
        // A few of them are big enough to sparkle.
        val beside = maxOf(lit(x - 1, y), lit(x + 1, y), lit(x, y - 1), lit(x, y + 1))
        return if (beside > 0.9988f) 0.45f else null
    }

    private fun cloud(x: Int, y: Int, frame: Int): Float? {
        val v = y / h.toFloat()
        if (v > 0.46f) return null
        val drift = frame * 0.004f
        val n = fbm(x / w.toFloat() * 3.4f + drift + (y / 2) * 0.013f, scene.seed + (y / 3) * 3 / max(1, h / 34) * 5)
        return if (n > 0.66f) 0.75f else if (n > 0.62f) 0.4f else null
    }
}

/** Everything in silhouette: the ground, the pines at the edge and the equipment. */
private class Foreground(private val w: Int, private val rows: Int, h: Int, scene: Scene) {
    val mask = BooleanArray(w * rows)
    private val seed = scene.seed

    init {
        val mirrored = scene.sunX > 0.5f
        val ground = IntArray(w) { x ->
            val u = if (mirrored) 1f - x / w.toFloat() else x / w.toFloat()
            val rise = smooth((u - 0.30f) / 0.40f)
            (h * (0.985f - 0.115f * rise) - fbm(u * 6f, seed + 40) * h * 0.035f).roundToInt()
        }
        for (x in 0 until w) for (y in ground[x] until rows) set(x, y)

        // Too small to read below this size, so thumbnails stay a plain landscape.
        if (w >= 60) {
            val x = ((if (mirrored) 0.27f else 0.73f) * w).roundToInt()
            val unit = (min(w, h) / 110f).coerceIn(0.6f, 1.6f)
            val floor = (x - (16 * unit).toInt()..x + (16 * unit).toInt()).mapNotNull { ground.getOrNull(it) }.max()
            draw(scene.prop, x, floor, unit)
        }
        if (scene.prop != Prop.Palms && scene.prop != Prop.Hammock) {
            val edge = if (mirrored) 0.86f else 0.02f
            repeat(9) { i ->
                val x = ((edge + i * 0.018f) * w).roundToInt()
                val size = h * (0.09f + 0.13f * hash(i, seed))
                pine(x, h, size.roundToInt() + (h * 0.03f).toInt())
            }
        }
    }

    private fun set(x: Int, y: Int) {
        if (x in 0 until w && y in 0 until rows) mask[y * w + x] = true
    }

    private fun draw(prop: Prop, cx: Int, floor: Int, unit: Float) {
        fun box(x0: Number, y0: Number, x1: Number, y1: Number) {
            val left = (cx + x0.toFloat() * unit).roundToInt()
            val right = left + ((x1.toFloat() - x0.toFloat()) * unit).roundToInt().coerceAtLeast(1)
            val bottom = (floor - y0.toFloat() * unit).roundToInt()
            val top = bottom - ((y1.toFloat() - y0.toFloat()) * unit).roundToInt().coerceAtLeast(1)
            for (x in left until right) for (y in top until bottom) set(x, y)
        }
        fun barbell(y: Float) {
            box(-23, y, 23, y + 1.4f)
            for (side in listOf(-1f, 1f)) {
                fun plate(at: Float, radius: Float) =
                    box(min(side * at, side * (at + 2.4f)), y + 0.7f - radius, max(side * at, side * (at + 2.4f)), y + 0.7f + radius)
                plate(14f, 7.5f)
                plate(17.2f, 6.2f)
                plate(20.2f, 3.6f)
            }
        }
        when (prop) {
            Prop.Bench -> {
                box(-10, 0, -8.4f, 18); box(8.4f, 0, 10, 18)
                box(-12, 0, -6, 1.4f); box(6, 0, 12, 1.4f)
                box(-4, 8, 4, 10.4f); box(-3, 0, -1.6f, 8); box(1.6f, 0, 3, 8)
                barbell(17f)
            }
            Prop.SquatRack -> {
                box(-11, 0, -9, 40); box(9, 0, 11, 40)
                box(-11, 38, 11, 40); box(-14, 0, -6, 1.6f); box(6, 0, 14, 1.6f)
                barbell(27f)
            }
            Prop.PullUpBars -> {
                box(-25, 0, -23, 32); box(-6, 0, -4, 42); box(13, 0, 15, 42); box(26, 0, 28, 24)
                box(-25, 30.4f, -5, 32); box(-6, 40.4f, 15, 42); box(14, 22.4f, 28, 24)
            }
            Prop.Palms -> {
                palm(cx, floor, 46 * unit, 0.16f)
                palm(cx + (15 * unit).toInt(), floor, 32 * unit, -0.12f)
            }
            Prop.Hammock -> {
                val half = 17 * unit
                palm((cx - half).toInt(), floor, 44 * unit, -0.10f)
                palm((cx + half).toInt(), floor, 40 * unit, 0.12f)
                // It hangs from both trunks and is thickest where somebody should be lying.
                for (x in (cx - half).toInt()..(cx + half).toInt()) {
                    val t = (x - cx) / half
                    val rope = floor - (8 + 9 * t * t) * unit
                    val cloth = if (abs(t) < 0.72f) 3.5f * unit * (1 - t * t) else 0f
                    for (y in rope.roundToInt()..(rope + cloth).roundToInt()) set(x, y)
                }
            }
        }
    }

    private fun palm(x: Int, floor: Int, height: Float, lean: Float) {
        val steps = height.roundToInt()
        fun trunkX(t: Float) = x + lean * height * t * t
        for (i in 0..steps) {
            val px = trunkX(i / height).roundToInt()
            set(px, floor - i)
            set(px + 1, floor - i)
        }
        val topX = trunkX(1f)
        val topY = floor - height
        val reach = height * 0.40f
        for ((out, up) in Fronds) {
            for (i in 0..(reach * 2).toInt()) {
                val t = i / (reach * 2)
                val px = (topX + out * reach * t).roundToInt()
                val py = (topY + reach * (0.95f * t * t - up * 0.9f * t)).roundToInt()
                // Leaflets hang from the rib, longest halfway along.
                val hang = (height * 0.075f * sin(t * PI.toFloat())).roundToInt()
                for (dy in 0..hang) set(px, py + dy)
            }
        }
    }

    private fun pine(x: Int, floor: Int, height: Int) {
        for (i in 0 until height) {
            val spread = (height - 1 - i) * 0.24f
            val half = (spread * (0.55f + 0.45f * ((height - i) % 4) / 3f)).roundToInt()
            for (dx in -half..half) set(x + dx, floor - i)
        }
    }
}

/** Where each palm leaf points: sideways and up. */
private val Fronds = listOf(
    -1f to 0.2f, -0.95f to 0.75f, -0.5f to 1.15f, 0.12f to 1.2f, 0.6f to 1.1f, 1f to 0.7f, 0.95f to 0.15f,
)

private val Craters = listOf(Triple(-0.35f, -0.25f, 0.24f), Triple(0.38f, 0.12f, 0.17f), Triple(-0.12f, 0.48f, 0.15f), Triple(0.18f, -0.6f, 0.11f))

private val Bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private fun bayer(x: Int, y: Int) = (Bayer[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f

/** Cuts a smooth value into [steps] and blends the edges with the classic pixel art checker. */
private fun stepped(value: Float, steps: Int, x: Int, y: Int) = floor(value * steps + bayer(x, y)) / steps

private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun hash(a: Int, b: Int): Float {
    var n = a * 374761393 + b * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
}

private fun fbm(x: Float, seed: Int): Float {
    var sum = 0f
    var size = 0.5f
    var at = x
    repeat(4) { octave ->
        val cell = floor(at).toInt()
        sum += size * lerp(hash(cell, seed + octave), hash(cell + 1, seed + octave), smooth(at - cell))
        size /= 2
        at *= 2.1f
    }
    return sum / 0.9375f
}

private fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val from = (a shr shift) and 0xFF
        return (from + (((b shr shift) and 0xFF) - from) * t).toInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

private const val FRAME_MILLIS = 180L

/**
 * @param sun how high the sun stands, from 0 to 1.
 * @param pixel the size of one square of the picture.
 * @param fade lets the bottom crumble into whatever is behind.
 */
@Composable
fun PixelScene(
    scene: Scene,
    modifier: Modifier = Modifier,
    sun: () -> Float = { 0.6f },
    pixel: Dp = 2.5.dp,
    fade: Boolean = false,
    animated: Boolean = true,
) {
    var frame by remember { mutableIntStateOf(0) }
    if (animated) {
        LaunchedEffect(Unit) {
            // Animations turned off in the system settings: hold still.
            if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
            while (true) {
                delay(FRAME_MILLIS)
                frame++
            }
        }
    }
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val side = pixel.toPx().roundToInt().coerceAtLeast(1)
            val w = ceil(size.width / side).toInt().coerceAtLeast(1)
            val h = ceil(size.height / side).toInt().coerceAtLeast(1)
            val painter = PixelPainter(scene, w, h, fade)
            val pixels = IntArray(w * h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            onDrawBehind {
                painter.paint(pixels, frame, sun())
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

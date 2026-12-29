package com.gymmr.app.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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

/** Draws on top of a scene, on the same grid. [floor] is the row where the ground starts in the middle. */
typealias Guest = (out: IntArray, w: Int, h: Int, floor: Int) -> Unit

/**
 * Paints a [scene] on a grid of [w] by [h] pixels.
 *
 * @param open whether to leave out the equipment and level the ground in the middle, for a [Guest].
 */
class PixelPainter(
    private val scene: Scene,
    private val w: Int,
    private val h: Int,
    private val actor: Actor,
    private val ceiling: Int,
    open: Boolean = false,
) {
    private val sky = scene.sky.map { it.toInt() }
    private val sun = scene.sun.toInt()
    private val front = scene.front.toInt()
    private val horizon = (h * if (scene.water != null) 0.66f else 0.74f).roundToInt()
    private val sunRadius = max(4f, min(w * 0.105f, h * 0.17f))
    private val hills = scene.hills.mapIndexed { i, color -> color.toInt() to ridge(i) }
    private val ground = Foreground(w, h, scene, actor, open)
    private val foreground = ground.mask
    private val clouds = cloudStrip()
    private val still = stillPicture()
    private val stage = if (w >= SMALLEST_STAGE && !open) Stage(w, h, ground, scene) else null
    val floor get() = ground.propFloor

    /** How high the sun is, from 0 (half behind the mountains) to 1. [frame] moves water, clouds and stars. */
    fun paint(out: IntArray, frame: Int, sunHeight: Float, pose: Float = 0f) {
        val sunX = scene.sunX * w
        val ridge = hills[0].second[sunX.toInt()].toFloat()
        val top = max(max(sunRadius * 1.6f, h * 0.24f), ceiling + sunRadius).coerceAtMost(ridge - sunRadius * 0.4f)
        val sunY = lerp(ridge, top, sunHeight)
        for (y in 0 until h) for (x in 0 until w) {
            val at = y * w + x
            out[at] = when {
                still[at] != 0 -> still[at]
                y >= horizon && scene.water != null -> water(x, y, frame, scene.water.toInt())
                else -> sky(x, y, frame, sunX, sunY)
            }
        }
        stage?.perform(out, actor, pose)
    }

    /** Everything that never moves, worked out once: the hills and what stands in front of them. */
    private fun stillPicture() = IntArray(w * h) { at ->
        val x = at % w
        val y = at / w
        when {
            foreground[at] -> if (ground.lit(x, y)) mix(front, sun, rim(x)) else front
            scene.water != null && y >= horizon -> 0
            else -> land(x, y) ?: 0
        }
    }

    /** Edges that face the sun catch its light, less so the further away they are. */
    private fun rim(x: Int) = (0.62f - 0.5f * abs(x / w.toFloat() - scene.sunX)).coerceAtLeast(0.12f) * 0.85f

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

    private fun land(x: Int, y: Int): Int? {
        for (i in hills.indices.reversed()) {
            val (color, top) = hills[i]
            if (y >= top[x]) {
                // The crest in front of the sun glows.
                if (y == top[x]) {
                    val near = (1f - abs(x - scene.sunX * w) / (w * 0.45f)).coerceAtLeast(0f)
                    return mix(color, sun, near * 0.5f)
                }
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
        val at = stepped(y / horizon.toFloat(), 44, x, y).coerceIn(0f, 1f) * (sky.size - 1)
        val band = at.toInt().coerceAtMost(sky.size - 2)
        var color = mix(sky[band], sky[band + 1], at - band)
        if (scene.stars && y < h * 0.5f) star(x, y, frame)?.let { color = mix(color, sun, it) }
        cloud(x, y, frame)?.let { color = mix(color, scene.cloud.toInt(), it) }
        val glow = (1f - (d - 1f) / 3.4f).coerceIn(0f, 1f)
        return mix(color, sun, stepped(glow * glow * 0.5f * settled(y), 24, x, y).coerceIn(0f, 1f))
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
        // The strip is twice as wide as the picture and reads back and forth, so it never ends.
        val wide = w * 2
        val at = (x + (frame * 0.0012f * w).toInt()) % (wide * 2)
        val n = clouds.getOrNull(y * wide + if (at < wide) at else wide * 2 - 1 - at) ?: return null
        return if (n > 0) n / 100f * settled(y) else null
    }

    /** Everything thins out at the top, where plain sky may go on above the picture. */
    private fun settled(y: Int) = smooth(y / (h * 0.16f))

    private fun cloudStrip(): ByteArray {
        val wide = w * 2
        return ByteArray(wide * (h * 0.46f + 1).toInt()) { i ->
            val y = i / wide
            val n = fbm(i % wide / w.toFloat() * 3.4f + (y / 2) * 0.013f, scene.seed + (y / 3) * 3 / max(1, h / 34) * 5)
            if (n > 0.66f) 48 else if (n > 0.62f) 24 else 0
        }
    }
}

/** Below this many pixels across there is no telling what anything is, so it stays a plain landscape. */
private const val SMALLEST_STAGE = 56

/** Everything in silhouette: the ground, the pines at the edge and the equipment. */
internal class Foreground(private val w: Int, private val h: Int, scene: Scene, actor: Actor, open: Boolean = false) {
    val mask = BooleanArray(w * h)
    private val seed = scene.seed

    /** Where the equipment stands, and how many pixels one unit of it takes. */
    var propX = 0
        private set
    var propFloor = 0
        private set
    var unit = 1f
        private set

    /** Which way the sun is from the equipment: -1 for left, 1 for right. */
    val sunSide = if (scene.sunX > 0.5f) 1 else -1
    val dogX get() = propX + (sunSide * 31 * unit).roundToInt()

    init {
        val mirrored = scene.sunX > 0.5f
        val ground = IntArray(w) { x ->
            val u = if (mirrored) 1f - x / w.toFloat() else x / w.toFloat()
            val rise = smooth((u - 0.30f) / 0.40f)
            (h * (0.955f - 0.085f * rise) - fbm(u * 6f, seed + 40) * h * 0.035f).roundToInt()
        }
        for (x in 0 until w) for (y in ground[x] until h) set(x, y)

        if (open) {
            propFloor = (h * 0.9f).roundToInt()
            for (gx in 0 until w) {
                val level = 1f - smooth((abs(gx - w / 2) - 58f) / 24f)
                val top = lerp(ground[gx].toFloat(), propFloor.toFloat(), level).roundToInt()
                for (y in 0 until h) mask[y * w + gx] = y >= top
            }
        } else if (w >= SMALLEST_STAGE) {
            val x = ((if (mirrored) 0.27f else 0.73f) * w).roundToInt()
            unit = (min(w, h) / 110f).coerceIn(0.6f, 2.4f)
            propX = x
            // Level the ground where somebody trains, and where the dog sits.
            propFloor = (h * 0.885f).roundToInt()
            for (gx in 0 until w) {
                val away = (abs(gx - x) - 27 * unit).coerceAtLeast(0f).coerceAtMost((abs(gx - dogX) - 9 * unit).coerceAtLeast(0f))
                val level = 1f - smooth(away / (16 * unit))
                val top = lerp(ground[gx].toFloat(), propFloor.toFloat(), level).roundToInt()
                for (y in 0 until h) mask[y * w + gx] = y >= top
            }
            draw(scene.prop, x, propFloor, unit, manned = actor == Actor.Athlete)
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

    /** True on the edges that face the sky or the sun. */
    fun lit(x: Int, y: Int): Boolean {
        fun open(px: Int, py: Int) = px in 0 until w && py in 0 until h && !mask[py * w + px]
        return open(x, y - 1) || open(x + sunSide, y)
    }

    private fun set(x: Int, y: Int) {
        if (x in 0 until w && y in 0 until h) mask[y * w + x] = true
    }

    /** With somebody training, the barbell is in their hands and not part of the scenery. */
    private fun draw(prop: Prop, cx: Int, floor: Int, unit: Float, manned: Boolean) {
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
            // From the side, like whoever trains on it. See Stage.
            Prop.Bench -> {
                box(-14, 8, 15.4f, 10); box(-10, 0, -8.6f, 8); box(10, 0, 11.4f, 8)
                box(-12, 0, -6.6f, 1); box(8, 0, 13.4f, 1); box(17, 0, 18.4f, 25); box(14.6f, 0, 20.8f, 1); box(15.6f, 21, 18.4f, 22)
            }
            Prop.SquatRack -> {
                box(-11, 0, -9, 40); box(9, 0, 11, 40)
                box(-11, 38, 11, 40); box(-14, 0, -6, 1.6f); box(6, 0, 14, 1.6f)
                if (!manned) barbell(27f)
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
internal fun bayer(x: Int, y: Int) = (Bayer[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f

/** Cuts a smooth value into [steps] and blends the edges with the classic pixel art checker. */
private fun stepped(value: Float, steps: Int, x: Int, y: Int) = floor(value * steps + bayer(x, y)) / steps

internal fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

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

internal fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val from = (a shr shift) and 0xFF
        return (from + (((b shr shift) and 0xFF) - from) * t).toInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** One that never moves, for a picture that is drawn many times over. */
fun paintScene(scene: Scene, w: Int, h: Int, actor: Actor, sun: Float = 0.6f, ceiling: Int = 0, pose: Float = 0f): ImageBitmap {
    val pixels = IntArray(w * h)
    PixelPainter(scene, w, h, actor, ceiling).paint(pixels, 0, sun, pose)
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * @param sun how high the sun stands, from 0 to 1.
 * @param actor somebody in the picture, moving with [pose].
 * @param ceiling how far from the top the sun has to stay.
 * @param pixel the size of one square of the picture.
 * @param guest somebody else to draw in the middle, with nothing around.
 */
@Composable
fun PixelScene(
    scene: Scene,
    modifier: Modifier = Modifier,
    sun: () -> Float = { 0.6f },
    actor: Actor = Actor.Nobody,
    pose: () -> Float = { 0f },
    ceiling: Dp = 0.dp,
    pixel: Dp = 2.dp,
    animated: Boolean = true,
    guest: Guest? = null,
) {
    PixelSurface(modifier, pixel, frameMillis = if (animated) 180 else 0) { w, h ->
        val painter = PixelPainter(scene, w, h, actor, ceiling = (ceiling / pixel).toInt(), open = guest != null)
        return@PixelSurface { out, frame ->
            painter.paint(out, frame, sun(), pose())
            guest?.invoke(out, w, h, painter.floor)
        }
    }
}

/** A scene with company in it, moving on its own clock. */
@Composable
fun LivingScene(scene: Scene, actor: Actor, modifier: Modifier = Modifier, sun: () -> Float, ceiling: Dp = 0.dp) {
    val clock = rememberClock(TICK_MILLIS)
    PixelScene(
        scene, modifier, sun, actor,
        pose = { if (actor == Actor.Dog) wag(clock.value) else rep(clock.value) },
        ceiling = ceiling,
    )
}

/** How often anybody in a scene moves. */
const val TICK_MILLIS = 66L
const val REP_MILLIS = 3600L

/** Up with intent, a short hold, down slowly. Zero is the bottom of the movement. */
fun rep(millis: Long): Float {
    val t = (millis % REP_MILLIS) / REP_MILLIS.toFloat()
    return when {
        t < 0.10f -> 0f
        t < 0.42f -> smooth((t - 0.10f) / 0.32f)
        t < 0.50f -> 1f
        else -> 1f - smooth((t - 0.50f) / 0.50f)
    }
}

fun wag(millis: Long) = sin(millis / 420f) * 0.8f

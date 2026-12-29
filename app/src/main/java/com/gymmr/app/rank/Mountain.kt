package com.gymmr.app.rank

import androidx.compose.ui.graphics.toArgb
import com.gymmr.app.ui.bayer
import com.gymmr.app.ui.lerp
import com.gymmr.app.ui.mix
import com.gymmr.app.ui.smooth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** How many divisions there are to climb, which is how tall the mountain is. */
internal const val TOP = 9f

/** How many pixels of woods there are below where everybody starts, for the first steps not to be at the very edge. */
private const val WOODS = 84

/** Where the rock ends. Whoever is past it is in the sky. */
private const val SUMMIT = 8.02f

private const val WHITE = 0xFFFFFFFF.toInt()

/** The sky from the foot of the mountain up, a color for each division. */
private val Sky = longArrayOf(0xFFFFD39A, 0xFFF6A06A, 0xFFD96F6C, 0xFF9E5287, 0xFF634692, 0xFF37367F, 0xFF1E2159, 0xFF10123A, 0xFF1B1433, 0xFF4A2F3F).map { it.toInt() }
private val Forest = 0xFF1F5148.toInt() to 0xFF0E2B30.toInt()
private val Rock = 0xFF8A6488.toInt() to 0xFF38294F.toInt()
private val Snow = 0xFFF4F1FF.toInt() to 0xFF8E90C9.toInt()

private fun hash(a: Int, b: Int): Float {
    var n = a * 374761393 + b * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
}

private fun noise(x: Float, y: Float, seed: Int): Float {
    val cx = floor(x).toInt()
    val cy = floor(y).toInt()
    val tx = smooth(x - cx)
    val ty = smooth(y - cy)
    fun at(dx: Int, dy: Int) = hash((cx + dx) * 7919 + seed, cy + dy)
    return lerp(lerp(at(0, 0), at(1, 0), tx), lerp(at(0, 1), at(1, 1), tx), ty)
}

/**
 * One mountain from its woods to above the clouds, with a path up and a flag where each division starts.
 *
 * @param w how many pixels it is across. @param floor how many pixels tall each division is.
 */
internal class Mountain(val w: Int, val floor: Int) {
    private val start = (TOP * floor).roundToInt()
    val h = start + WOODS

    fun rowOf(altitude: Float) = (start - altitude * floor).roundToInt()
    private fun middle(altitude: Float) = w * (0.60f + 0.045f * (noise(altitude * 1.1f, 0f, 5) - 0.5f) * 2)

    /** Half of how wide the rock is. */
    private fun half(altitude: Float, side: Int): Float {
        if (altitude >= SUMMIT) return 0f
        val slope = (SUMMIT - altitude) / SUMMIT
        val rough = (noise(altitude * 3.1f, side * 9f, 21) - 0.5f) * 0.16f + (noise(altitude * 11f, side * 5f, 22) - 0.5f) * 0.05f
        // It ends in a point, and spreads out towards the woods.
        val tip = smooth((SUMMIT - altitude) / 0.9f)
        return (w * (0.055f * tip + 0.90f * slope * (0.35f + 0.65f * slope)) * (1 + rough * 1.6f)).coerceAtLeast(0.6f)
    }

    /** Where the path is at some height. It goes from one side to the other, and less so the narrower it gets. */
    fun path(altitude: Float): Float {
        val a = altitude.coerceIn(0f, SUMMIT)
        val turn = a * 1.35f + 0.3f
        // Round where it turns, and never twice as wide.
        val across = smooth(abs((turn - floor(turn)) * 2 - 1)) * 2 - 1
        val wide = 0.60f + 0.35f * (noise(turn + 0.5f, 0f, 91) - 0.5f)
        return (middle(a) + across * minOf(half(a, -1), w * 0.36f) * wide).coerceIn(w * 0.08f, w * 0.94f)
    }

    /** @param reached how high the path is lit. */
    fun paint(reached: Float): IntArray {
        val out = IntArray(w * h)
        val sunX = w * 0.60f
        val sunY = rowOf(8.52f)
        val sunSize = w * 0.135f
        for (y in 0 until h) {
            val altitude = (start - y - 0.5f) / floor
            val left = middle(altitude) - half(altitude, -1)
            val right = middle(altitude) + half(altitude, 1)
            // The edge between the side in the sun and the one in the shade wanders down from the summit.
            val spine = middle(altitude) + half(altitude, 1) * (0.10f + 0.5f * (noise(altitude * 2.3f, 0f, 31) - 0.5f)) + (hash(y / 2, 3) - 0.5f) * 3
            for (x in 0 until w) {
                val color = if (altitude < SUMMIT && x + 0.5f in left..right) rock(x, y, altitude, left, right, spine) else sky(x, y, altitude, sunX, sunY.toFloat(), sunSize)
                out[y * w + x] = clouds(x, y, altitude, color)
            }
        }
        woods(out)
        walk(out, reached)
        for (division in Division.entries.drop(1).dropLast(1)) flag(out, division)
        return out
    }

    private fun stepped(value: Float, steps: Int, x: Int, y: Int) = (floor(value * steps + bayer(x, y)) / steps).coerceIn(0f, 1f)

    private fun sky(x: Int, y: Int, altitude: Float, sunX: Float, sunY: Float, sunSize: Float): Int {
        val d = hypot(x + 0.5f - sunX, y + 0.5f - sunY) / sunSize
        if (d <= 1f) return mix(WHITE, 0xFFFFD77A.toInt(), stepped(d * d * 0.8f, 5, x, y))
        val at = (floor(altitude * 5 + bayer(x, y)) / 5).coerceIn(0f, Sky.lastIndex - 0.001f)
        var color = mix(Sky[at.toInt()], Sky[at.toInt() + 1], at - at.toInt())
        // Other ranges, far below.
        for (range in 2 downTo 0) {
            val crest = 0.55f + range * 0.62f + (noise(x / (w * 0.13f), range * 3f, 41 + range) - 0.5f) * 0.75f + (noise(x / (w * 0.035f), range.toFloat(), 47) - 0.5f) * 0.16f
            if (altitude < crest) {
                val tint = mix(0xFF7E4A6E.toInt(), 0xFFE58F75.toInt(), range / 2.6f)
                color = mix(tint, Sky[0], stepped((crest - altitude) * 0.5f, 5, x, y).coerceAtMost(0.45f))
            }
        }
        if (altitude > 5.2f && hash(x * 13 + 7, y * 29) > 0.9965f - 0.0012f * (altitude - 5.2f)) color = mix(color, WHITE, if (hash(x, y) > 0.5f) 0.9f else 0.5f)
        val glow = (1 - (d - 1) / 3.6f).coerceIn(0f, 1f)
        return mix(color, 0xFFFFE2A0.toInt(), stepped(glow * glow * 0.75f, 9, x, y))
    }

    private fun rock(x: Int, y: Int, altitude: Float, left: Float, right: Float, spine: Float): Int {
        val lit = x < spine
        val rough = noise(x / 6f, y / 5f, 61)
        // Ribs that run down and away from the spine.
        val rib = noise((x - spine) / 9f + (if (lit) 1 else -1) * altitude * 5f, altitude * 1.4f, 67)
        val line = altitude + (rough - 0.5f) * 1.1f + (rib - 0.5f) * 1.3f
        val (bright, dark) = if (line > 5.0f) Snow else if (line > 1.9f) Rock else Forest
        var t = if (lit) 0.80f else 0.22f
        t += (rib - 0.5f) * 0.75f + (rough - 0.5f) * 0.25f
        var color = mix(dark, bright, stepped(t, 5, x, y))
        // Everything takes on some of the air it stands in.
        color = mix(color, Sky[altitude.toInt().coerceIn(0, 8)], 0.20f)
        if (x + 0.5f < left + 1.2f) color = mix(color, 0xFFFFE9C0.toInt(), 0.55f)
        if (x + 0.5f > right - 1.2f) color = mix(color, 0xFF0B0A1E.toInt(), 0.35f)
        return color
    }

    /** A sea of them halfway, and some more on the way there. */
    private fun clouds(x: Int, y: Int, altitude: Float, color: Int): Int {
        var result = color
        for ((level, thick, strength) in Banks) {
            val away = abs(altitude - level) / thick
            if (away >= 1f) continue
            val n = noise(x / (w * 0.16f) + level * 7, altitude * 3.4f, 71) * 0.65f + noise(x / (w * 0.05f), altitude * 9f, 73) * 0.35f
            val body = n - 0.30f - away * 0.42f
            if (body <= 0f) continue
            val tone = mix(Sky[level.toInt() + 1], 0xFFFFF4EC.toInt(), if (body > 0.16f) 0.85f else 0.55f)
            result = mix(result, tone, stepped((body * 5f).coerceAtMost(1f) * strength, 4, x, y))
        }
        return result
    }

    private fun put(out: IntArray, x: Int, y: Int, color: Int) {
        if (x in 0 until w && y in 0 until h) out[y * w + x] = color
    }

    private fun woods(out: IntArray) {
        repeat(230) { i ->
            val altitude = -1.2f + 3.6f * hash(i, 81) * (0.35f + 0.65f * hash(i, 82))
            val x = (hash(i, 83) * w).toInt()
            val reach = if (x < middle(altitude)) half(altitude, -1) else half(altitude, 1)
            if (abs(x - middle(altitude)) > reach * 0.93f || abs(x - path(altitude)) < 5) return@repeat
            val foot = rowOf(altitude)
            val tall = (floor * (0.16f - 0.03f * altitude.coerceAtLeast(0f)) * (0.7f + 0.6f * hash(i, 84))).roundToInt().coerceAtLeast(4)
            for (up in 0 until tall) {
                val wide = ((tall - up) * 0.26f * (0.6f + 0.4f * ((tall - up) % 3) / 2f)).roundToInt()
                for (dx in -wide..wide) put(out, x + dx, foot - up, if (dx < 0) 0xFF2F6B5A.toInt() else 0xFF12363A.toInt())
            }
        }
    }

    /** The way up. What is done is lit, and what is left is only marked. */
    private fun walk(out: IntArray, reached: Float) {
        var row = start
        while (row > rowOf(SUMMIT - 0.02f)) {
            val altitude = (start - row).toFloat() / floor
            val x = path(altitude).roundToInt()
            val next = path(altitude + 1f / floor).roundToInt()
            val done = altitude <= reached
            for (px in minOf(x, next)..maxOf(x, next)) {
                if (done) {
                    put(out, px, row, 0xFFFFE08A.toInt()); put(out, px, row + 1, 0xFFC97A3A.toInt())
                } else if ((px + row) % 5 < 2) put(out, px, row, mix(out[row * w + px.coerceIn(0, w - 1)], WHITE, 0.55f))
            }
            row--
        }
    }

    private fun flag(out: IntArray, division: Division) {
        val altitude = division.ordinal.toFloat()
        val x = path(altitude).roundToInt()
        val foot = rowOf(altitude)
        val color = division.light.toArgb()
        for (up in 0..13) put(out, x, foot - up, 0xFFF7F1E6.toInt())
        for (dy in 0..5) for (dx in 1..(8 - dy / 2)) put(out, x + dx, foot - 13 + dy, if (dy > 3) mix(color, 0xFF000000.toInt(), 0.3f) else color)
    }

    private companion object {
        val Banks = listOf(Triple(4.45f, 0.75f, 0.95f), Triple(2.7f, 0.34f, 0.6f), Triple(6.6f, 0.30f, 0.55f))
    }
}

/** A caramelo, sitting. He waits at the height somebody got to. */
private val Dog = listOf(
    "...oo.........",
    "..oooo........",
    ".doooeo.......",
    "oooooeo.......",
    "..wooeoo......",
    "...wooooo.....",
    "...wwooooo....",
    "...wwoooooo...",
    "...wwooooooo.o",
    "...wo.oooooooo",
    "...oo.ooooooo.",
    "..ooo.ooooooo.",
)

/** @param x his middle. @param foot the row he sits on. */
internal fun drawDog(out: IntArray, w: Int, x: Int, foot: Int) = Dog.forEachIndexed { row, line ->
    line.forEachIndexed { column, kind ->
        val color = when (kind) { 'o' -> 0xFFD9924E.toInt(); 'w' -> 0xFFF6D3A0.toInt(); 'e' -> 0xFF8A5228.toInt(); 'd' -> 0xFF2A1712.toInt(); else -> return@forEachIndexed }
        val px = x - line.length / 2 + column
        val at = (foot - Dog.size + 1 + row) * w + px
        if (px in 0 until w && at in out.indices) out[at] = color
    }
}

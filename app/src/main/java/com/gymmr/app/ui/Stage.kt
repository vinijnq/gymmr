package com.gymmr.app.ui

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt

/** Who is in the picture. */
enum class Actor { Nobody, Athlete, Dog }

private const val NOBODY: Byte = 0
private const val BODY: Byte = 1
private const val CLOTHES: Byte = 2
private const val GEAR: Byte = 3
private const val FUR: Byte = 4
private const val EAR: Byte = 5
private const val GROOVE: Byte = 6
private const val BAR_END: Byte = 7

private class Point(val x: Float, val y: Float)

/**
 * Draws whoever is in a scene, as a dark figure with the sun on one side.
 *
 * Coordinates are in units of the equipment, from its middle and up from the floor, so a person is about
 * 36 tall. Shapes land on a layer first: only the outline of the whole figure catches light, not every limb.
 */
internal class Stage(private val w: Int, private val rows: Int, private val ground: Foreground, private val scene: Scene) {
    private val layer = ByteArray(w * rows)
    private val unit = ground.unit
    private var originX = ground.propX
    private var facing = 1f

    // The part of the layer in use, so a small figure costs little in a big picture.
    private var left = w
    private var right = 0
    private var top = rows
    private var bottom = 0

    private val sun = scene.sun.toInt()
    private val front = scene.front.toInt()
    private val accent = scene.accent.let {
        android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
    }
    private val colors = IntArray(8).also {
        it[BODY.toInt()] = mix(front, scene.hills.last().toInt(), 0.20f)
        it[CLOTHES.toInt()] = mix(accent, front, 0.30f)
        it[GEAR.toInt()] = front
        it[FUR.toInt()] = mix(0xFFD08A45.toInt(), front, 0.22f)
        it[GROOVE.toInt()] = mix(front, sun, 0.26f)
        it[BAR_END.toInt()] = mix(front, sun, 0.80f)
        it[EAR.toInt()] = mix(0xFF8A5228.toInt(), front, 0.30f)
    }

    fun perform(out: IntArray, actor: Actor, pose: Float) {
        for (y in top..bottom) layer.fill(NOBODY, y * w + left, y * w + right + 1)
        left = w; right = 0; top = rows; bottom = 0
        originX = ground.propX
        facing = 1f
        // With nobody pressing it, the bar waits on the rack.
        if (actor != Actor.Athlete && scene.prop == Prop.Bench) barEnd(15.8f, 23.4f)
        if (actor == Actor.Dog) {
            originX = ground.dogX
            facing = -ground.sunSide.toFloat()
            dog(pose)
        } else if (actor == Actor.Athlete) {
            when (scene.prop) {
                Prop.Bench -> benchPress(pose)
                Prop.PullUpBars -> pullUp(pose)
                Prop.SquatRack -> squat(pose)
                Prop.Palms, Prop.Hammock -> Unit
            }
        }
        for (y in top..bottom) for (x in left..right) {
            val kind = layer[y * w + x]
            if (kind == NOBODY) continue
            val color = colors[kind.toInt()]
            out[y * w + x] = when {
                empty(x + ground.sunSide, y) || empty(x, y - 1) -> mix(color, sun, 0.62f)
                empty(x + 2 * ground.sunSide, y) -> mix(color, sun, 0.16f)
                else -> color
            }
        }
    }

    private fun empty(x: Int, y: Int) = x in 0 until w && y in 0 until rows && layer[y * w + x] == NOBODY

    /**
     * Lying down with the head at the rack, seen from the side. The bar goes across the body, so from
     * here it points straight at us and what shows is the round face of the plate at its end.
     */
    private fun benchPress(up: Float) {
        val shoulder = Point(7.4f, 13.2f)
        val hand = Point(7f, lerp(18.4f, 26.4f, up))
        limb(BODY, -4.5f, 12.3f, 2.3f, -12f, 13.4f, 1.6f)
        limb(BODY, -12f, 13.2f, 1.6f, -11.4f, 1.6f, 0.95f)
        limb(GEAR, -13.8f, 0.9f, 0.9f, -10.8f, 1f, 1f)
        limb(BODY, -1.5f, 12.5f, 2.4f, 7f, 13f, 3f)
        limb(CLOTHES, -8.4f, 13f, 1.75f, -3.6f, 12.2f, 2.2f)
        limb(BODY, 8f, 13f, 1.4f, 11f, 13.2f, 1.4f)
        ball(BODY, 12.8f, 13.5f, 2.5f)
        arm(shoulder, hand, bend = -1f)
        barEnd(hand.x, hand.y)
    }

    private fun pullUp(up: Float) {
        val bar = 41.2f
        val middle = 4.5f
        val shoulders = lerp(bar - 14.4f, bar - 4.6f, up)
        for (side in Sides) {
            limb(BODY, middle + side * 1.9f, shoulders - 11.5f, 2f, middle + side * 2.3f, shoulders - 18.5f, 1.5f)
            limb(BODY, middle + side * 2.3f, shoulders - 18.5f, 1.4f, middle + side * 0.8f, shoulders - 24f, 0.9f)
        }
        trunk(middle, shoulders)
        for (side in Sides) arm(Point(middle + side * 4.4f, shoulders), Point(middle + side * 6.6f, bar), bend = side)
        head(middle, shoulders)
    }

    private fun squat(up: Float) {
        val down = 1f - up
        val hips = lerp(17.6f, 9.4f, down)
        val shoulders = hips + 11f
        for (side in Sides) {
            val knee = Point(side * lerp(3.4f, 8f, down), lerp(9.4f, 9f, down))
            limb(BODY, side * 1.9f, hips, 2.2f, knee.x, knee.y, 1.6f)
            limb(BODY, knee.x, knee.y, 1.6f, side * 5f, 1.6f, 0.95f)
            limb(GEAR, side * 4.6f, 0.9f, 0.9f, side * 6.6f, 0.8f, 0.8f)
        }
        trunk(0f, shoulders)
        head(0f, shoulders)
        barbell(shoulders + 0.9f)
        for (side in Sides) {
            limb(BODY, side * 4.4f, shoulders, 1.6f, side * 7.8f, shoulders - 4.6f, 1.15f)
            limb(BODY, side * 7.8f, shoulders - 4.6f, 1.15f, side * 7.6f, shoulders + 0.9f, 0.85f)
        }
    }

    private fun trunk(middle: Float, shoulders: Float) {
        for (side in Sides) limb(BODY, middle + side * 3.4f, shoulders - 1f, 2.1f, middle + side * 1.2f, shoulders - 8.5f, 1.8f)
        limb(BODY, middle, shoulders - 1f, 3f, middle, shoulders - 8.5f, 2.6f)
        limb(CLOTHES, middle - 1.6f, shoulders - 11.2f, 2f, middle + 1.6f, shoulders - 11.2f, 2f)
        for (side in Sides) limb(CLOTHES, middle + side * 1.7f, shoulders - 11.2f, 2.1f, middle + side * 2f, shoulders - 13.4f, 1.9f)
    }

    private fun head(middle: Float, shoulders: Float) {
        limb(BODY, middle, shoulders, 1.4f, middle, shoulders + 3f, 1.3f)
        ball(BODY, middle, shoulders + 5f, 2.35f)
        ball(BODY, middle, shoulders + 5.8f, 2.2f)
    }

    /** A loaded bar pointing at us: a small plate over a big one, and the tip of the bar in the middle. */
    private fun barEnd(x: Float, y: Float) {
        ball(GEAR, x, y, 4.6f)
        ball(GROOVE, x, y, 3.2f)
        ball(GEAR, x, y, 2.5f)
        ball(BAR_END, x, y, 0.9f)
    }

    private fun barbell(y: Float) {
        limb(GEAR, -23f, y, 0.55f, 23f, y, 0.55f)
        for (side in Sides) {
            limb(GEAR, side * 15.4f, y - 6.4f, 1f, side * 15.4f, y + 6.4f, 1f)
            limb(GEAR, side * 18.2f, y - 4.8f, 1f, side * 18.2f, y + 4.8f, 1f)
        }
    }

    /** Two bones of equal length that meet at an elbow, on the side given by [bend]. */
    private fun arm(shoulder: Point, hand: Point, bend: Float) {
        val bone = 6.9f
        val dx = hand.x - shoulder.x
        val dy = hand.y - shoulder.y
        val reach = hypot(dx, dy).coerceIn(0.1f, bone * 2)
        val out = sqrt(bone * bone - reach * reach / 4) * bend
        val elbow = Point(shoulder.x + dx / 2 + dy / reach * out, shoulder.y + dy / 2 - dx / reach * out)
        limb(BODY, shoulder.x, shoulder.y, 1.7f, elbow.x, elbow.y, 1.25f)
        limb(BODY, elbow.x, elbow.y, 1.2f, hand.x, hand.y, 0.85f)
    }

    /** A caramelo, sitting and looking at the sun. */
    private fun dog(wag: Float) {
        limb(FUR, 4f, 1.6f, 0.95f, 7.4f, 2.2f + wag, 0.8f)
        limb(FUR, 7.4f, 2.2f + wag, 0.8f, 9f, 5f + wag * 1.8f, 0.5f)
        limb(FUR, 2.4f, 3.2f, 3.1f, 1.4f, 5f, 2.9f)
        limb(FUR, 1.4f, 5.4f, 2.8f, -1.4f, 9.6f, 2.1f)
        limb(FUR, -1.8f, 8f, 1.3f, -2.4f, 0.9f, 0.75f)
        limb(FUR, -2.4f, 0.7f, 0.7f, -3.5f, 0.7f, 0.6f)
        limb(FUR, 0.4f, 0.8f, 0.8f, 2.6f, 0.8f, 0.8f)
        limb(FUR, -1.4f, 9.6f, 1.8f, -2.4f, 12.6f, 1.7f)
        ball(FUR, -2.7f, 13.2f, 2.2f)
        limb(FUR, -3.8f, 12.7f, 1.3f, -5.9f, 12.3f, 0.8f)
        limb(EAR, -1.6f, 14.4f, 0.8f, -0.5f, 12f, 0.75f)
    }

    private fun ball(kind: Byte, x: Float, y: Float, radius: Float) = limb(kind, x, y, radius, x, y, radius)

    /** A limb that narrows from one radius to the other. */
    private fun limb(kind: Byte, x0: Float, y0: Float, r0: Float, x1: Float, y1: Float, r1: Float) {
        val ax = originX + x0 * facing * unit
        val ay = ground.propFloor - y0 * unit
        val bx = originX + x1 * facing * unit
        val by = ground.propFloor - y1 * unit
        val widest = maxOf(r0, r1) * unit
        val length = (bx - ax) * (bx - ax) + (by - ay) * (by - ay)
        for (y in (minOf(ay, by) - widest).toInt() - 1..ceil(maxOf(ay, by) + widest).toInt()) {
            for (x in (minOf(ax, bx) - widest).toInt() - 1..ceil(maxOf(ax, bx) + widest).toInt()) {
                if (x !in 0 until w || y !in 0 until rows) continue
                val px = x + 0.5f - ax
                val py = y + 0.5f - ay
                val t = if (length == 0f) 0f else ((px * (bx - ax) + py * (by - ay)) / length).coerceIn(0f, 1f)
                val radius = maxOf(lerp(r0, r1, t) * unit, 0.72f)
                if (hypot(px - (bx - ax) * t, py - (by - ay) * t) > radius) continue
                layer[y * w + x] = kind
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }

    private companion object {
        val Sides = floatArrayOf(-1f, 1f)
    }
}

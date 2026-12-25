package com.gymmr.app.entry

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.PixelPen
import com.gymmr.app.ui.PixelSurface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The outside of the gym. The opening is the only place in the app with these colors. */
object Facade {
    val Wall = Color(0xFFFFC145)
    val Ink = Color(0xFF24143D)
    val Brick = Color(0xFFD63F3A)
    val Street = Color(0xFF55438A)
}

private const val INK = 0xFF24143D
private const val FRAME_MILLIS = 80L
private const val REP_FRAMES = 32

enum class Room { Press, PullUp, Kitchen, Squat, Run, Sleep }

private class Look(val skin: Long, val hair: Long, val shirt: Long, val shorts: Long)

private val Ana = Look(skin = 0xFF9A5B3C, hair = 0xFF2A1420, shirt = 0xFFFFE27A, shorts = 0xFF3A2150)
private val Leo = Look(skin = 0xFFF0B48A, hair = 0xFF6B3420, shirt = 0xFFFF6F61, shorts = 0xFF16204E)
private val Bia = Look(skin = 0xFF6B3D2C, hair = 0xFF1A0E16, shirt = 0xFF5FE0C0, shorts = 0xFF2A1540)
private val Caio = Look(skin = 0xFFD9956A, hair = 0xFF20141C, shirt = 0xFFFFFFFF, shorts = 0xFF20304A)

/** One window of the building, with somebody inside living their part of the app. */
@Composable
fun RoomWindow(room: Room, modifier: Modifier = Modifier) {
    PixelSurface(modifier, pixel = 2.5.dp, FRAME_MILLIS) { w, h ->
        return@PixelSurface { out, frame ->
            // Neighbors don't move in step.
            val at = frame + room.ordinal * 7
            with(PixelPen(w, h, out)) {
                when (room) {
                    Room.Press -> press(at)
                    Room.PullUp -> pullUp(at)
                    Room.Kitchen -> kitchen(at)
                    Room.Squat -> squat(at)
                    Room.Run -> run(at)
                    Room.Sleep -> sleep(at)
                }
            }
        }
    }
}

/** Up quickly, a short hold, down slowly: the way a good rep goes. */
private fun rep(frame: Int): Float {
    val t = (frame % REP_FRAMES) / REP_FRAMES.toFloat()
    fun ease(x: Float) = x * x * (3 - 2 * x)
    return when {
        t < 0.28f -> ease(t / 0.28f)
        t < 0.42f -> 1f
        t < 0.88f -> 1f - ease((t - 0.42f) / 0.46f)
        else -> 0f
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private val PixelPen.floor get() = h - 7f
private val PixelPen.middle get() = (w / 2).toFloat()

private fun PixelPen.walls(wall: Long, low: Long, ground: Long) {
    box(0, 0, w, h, wall)
    box(0, h * 0.62f, w, h, low)
    box(0, floor, w, 8, ground)
    // Shadow the window frame throws on the wall.
    box(0, 0, w, 2, low)
}

private fun PixelPen.face(x: Float, y: Float, look: Look) {
    disc(x, y, 3.3f, look.skin)
    box(x - 3, y - 4, 7, 3, look.hair)
}

private fun PixelPen.torso(x: Float, shoulder: Float, hip: Float, look: Look) {
    box(x - 4, shoulder, 9, hip - shoulder, look.shirt)
    box(x - 4, hip, 9, 3, look.shorts)
}

private fun PixelPen.barbell(y: Float) {
    box(middle - 23, y, 47, 1, 0xFFE8E4F0)
    for (side in listOf(-1, 1)) {
        box(middle + side * 17 - 1, y - 5, 3, 11, INK)
        box(middle + side * 20 - 1, y - 3, 2, 7, INK)
    }
}

private fun PixelPen.press(frame: Int) {
    walls(0xFFFF8A5C, 0xFFE96A4C, 0xFF8E2F3F)
    box(5, 8, 12, 15, 0xFFFFD9A0); box(7, 10, 8, 5, 0xFFE96A4C); box(7, 17, 8, 1, 0xFFE96A4C)
    val up = rep(frame)
    val shoulder = floor - 20
    val hand = mix(shoulder - 1, shoulder - 11, up)
    for (side in listOf(-1f, 1f)) {
        limb(3, Leo.skin, middle + side * 3 to floor - 9, middle + side * 4 to floor - 2)
        box(middle + side * 4 - 2, floor - 2, 5, 2, 0xFFFFFFFF)
    }
    torso(middle, shoulder, floor - 11, Leo)
    face(middle, shoulder - 4, Leo)
    barbell(hand)
    for (side in listOf(-1f, 1f)) {
        val elbow = mix(shoulder + 6, shoulder - 5, up)
        limb(2, Leo.skin, middle + side * 5 to shoulder + 1, middle + side * 9 to elbow, middle + side * 9 to hand)
    }
}

private fun PixelPen.pullUp(frame: Int) {
    walls(0xFF5B68D8, 0xFF424CB4, 0xFF232A6E)
    box(w - 18, 9, 13, 12, 0xFF1C2360); disc(w - 11f, 14f, 3f, 0xFFF4F1FF)
    val bar = 8f
    val shoulder = mix(bar + 13, bar + 3, rep(frame))
    box(middle - 19, bar, 2, floor - bar, INK); box(middle + 18, bar, 2, floor - bar, INK)
    for (side in listOf(-1f, 1f)) {
        limb(3, Bia.skin, middle + side * 3 to shoulder + 11, middle + side * 3 to shoulder + 16, middle + side * 2 to shoulder + 19)
    }
    torso(middle, shoulder, shoulder + 9, Bia)
    face(middle, shoulder - 4, Bia)
    box(middle + 3, shoulder - 6, 3, 5, Bia.hair)
    box(middle - 19, bar, 39, 2, INK)
    for (side in listOf(-1f, 1f)) {
        val elbow = (shoulder + bar) / 2 + 3
        limb(2, Bia.skin, middle + side * 5 to shoulder + 1, middle + side * 10 to elbow, middle + side * 9 to bar)
    }
}

private fun PixelPen.squat(frame: Int) {
    walls(0xFFC25AA8, 0xFF9F4192, 0xFF4F1D5C)
    // Dumbbell shelf.
    for (row in 0..1) {
        box(4, 14 + row * 9, 14, 1, 0xFF4F1D5C)
        for (i in 0..2) box(5 + i * 4, 11 + row * 9, 3, 3, INK)
    }
    val down = rep(frame)
    val hip = floor - 11 + down * 6
    val shoulder = hip - 9
    barbell(shoulder - 1)
    for (side in listOf(-1f, 1f)) {
        val foot = middle + side * 6
        limb(3, Ana.skin, middle + side * 3 to hip + 2, middle + side * (5 + down * 4) to floor - 6 + down, foot to floor - 2)
        box(foot - 2, floor - 2, 5, 2, 0xFFFFE27A)
    }
    torso(middle, shoulder, hip, Ana)
    face(middle, shoulder - 4, Ana)
    disc(middle, shoulder - 9, 1.6f, Ana.hair)
    for (side in listOf(-1f, 1f)) {
        limb(2, Ana.skin, middle + side * 5 to shoulder + 1, middle + side * 9 to shoulder + 5, middle + side * 9 to shoulder - 1)
    }
}

private fun PixelPen.run(frame: Int) {
    walls(0xFFFF6B6B, 0xFFE04E58, 0xFF7A1F3D)
    box(5, 9, 17, 10, 0xFF7A1F3D)
    for (i in 0..5) box(7 + i * 2, 16 - (sin(i * 1.4f + frame * 0.12f) + 1) * 2.5f, 1, 2, 0xFFFFE27A)
    // Treadmill, with a belt that runs backwards.
    box(middle - 16, floor - 3, 32, 3, INK)
    for (i in 0..5) box(middle - 15 + ((i * 6 - frame * 2) % 30 + 30) % 30, floor - 3, 2, 1, 0xFFB9A6D6)
    limb(2, INK, middle + 14 to floor - 3, middle + 17 to floor - 18, middle + 12 to floor - 18)
    val swing = frame * 0.62f
    val bounce = abs(sin(swing)) * 1.6f
    val hip = floor - 14 - bounce
    fun leg(phase: Float) {
        val forward = sin(phase)
        val lift = (sin(phase + PI.toFloat() / 2)).coerceAtLeast(0f)
        val knee = middle + forward * 5 to hip + 6 - lift
        val foot = middle + forward * 7 - lift * 3 to floor - 5 - lift * 4
        limb(3, Caio.skin, middle to hip + 1, knee, foot)
        box(foot.first - 1, foot.second, 5, 2, 0xFFFFE27A)
    }
    fun arm(phase: Float) {
        val forward = sin(phase)
        limb(2, Caio.skin, middle + 2 to hip - 8, middle + forward * 4 to hip - 4, middle + 4 + forward * 5 to hip - 6 - forward)
    }
    leg(swing + PI.toFloat()); arm(swing)
    limb(6, Caio.shirt, middle + 2 to hip - 7, middle to hip - 1)
    box(middle - 3, hip, 7, 3, Caio.shorts)
    face(middle + 4, hip - 13, Caio)
    leg(swing); arm(swing + PI.toFloat())
}

private fun PixelPen.kitchen(frame: Int) {
    walls(0xFF57C28C, 0xFF3FA477, 0xFF1C5A4A)
    // Shelf with jars, and the fridge.
    box(middle + 6, 13, 22, 1, 0xFF1C5A4A)
    listOf(0xFFFF6F61, 0xFFFFE27A, 0xFFFFFFFF, 0xFFFF9D5C).forEachIndexed { i, color -> box(middle + 8 + i * 5, 9, 3, 4, color) }
    box(3, 10, 13, floor - 10, 0xFFE9F5EE); box(3, 20, 13, 1, 0xFF9CC9B2); box(13, 14, 1, 4, 0xFF9CC9B2)
    val counter = floor - 11
    val shoulder = counter - 9
    torso(middle - 3, shoulder, counter, Leo)
    box(middle - 5, shoulder + 3, 5, 8, 0xFFFFFFFF)
    face(middle - 3, shoulder - 4, Leo)
    val toss = sin((frame % 22) / 22f * PI.toFloat())
    val pan = counter - 3 - (if (frame % 22 < 4) 1 else 0)
    limb(2, Leo.skin, middle + 1 to shoulder + 2, middle + 4 to shoulder + 6, middle + 9 to pan)
    box(middle + 9, pan, 4, 1, INK); box(middle + 12, pan - 1, 10, 3, INK)
    box(middle + 15, pan - 2 - toss * 11, 5, 2, 0xFFFFE27A)
    box(middle - 14, counter, w, 2, 0xFFFFF3D6); box(middle - 13, counter + 2, w, 9, 0xFF2A7A60)
    for (i in 0..2) box(middle + 14 + i * 3, counter - 1, 2, if ((frame / 2 + i) % 2 == 0) 1 else 2, 0xFFFF8A3C)
    disc(middle - 9f, counter - 2f, 2f, 0xFFFF5A4F); disc(middle - 12f, counter - 2f, 2f, 0xFFB6E35A)
}

private fun PixelPen.sleep(frame: Int) {
    walls(0xFF3FA9BE, 0xFF2E8BA3, 0xFF14506B)
    box(6, 8, 16, 14, 0xFF123A5A); box(13, 8, 1, 14, 0xFF7ED0DC); box(6, 14, 16, 1, 0xFF7ED0DC)
    disc(18f, 11f, 1.8f, 0xFFFFF3BE)
    val bed = floor - 8
    val breath = if (sin(frame * 0.10f) > 0) 1 else 0
    box(middle - 22, bed - 9, 2, 17, INK); box(middle + 22, bed - 4, 2, 12, INK)
    box(middle - 20, bed, 42, 5, 0xFFF4F1FF); box(middle - 20, bed + 5, 42, 1, INK)
    box(middle - 19, bed - 4, 10, 4, 0xFFFFFFFF)
    disc(middle - 12, bed - 5f, 3.3f, Bia.skin); box(middle - 16, bed - 9, 6, 3, Bia.hair); box(middle - 17, bed - 8, 3, 5, Bia.hair)
    box(middle - 12, bed - 5, 2, 1, INK)
    box(middle - 8, bed - 5 - breath, 28, 5 + breath, 0xFFFF9D5C); box(middle - 8, bed - 5 - breath, 28, 1, 0xFFFFC98A)
    box(middle - 8, bed, 30, 3, 0xFFE9793F)
    // One Z after the other, drifting up.
    repeat(2) { i ->
        val age = (frame * 0.35f + i * 11) % 22
        val x = middle - 6 + age * 0.45f
        val y = bed - 10 - age * 0.8f
        val size = if (age > 11) 4 else 3
        box(x, y, size, 1, 0xFFFFFFFF); box(x, y + size - 1, size, 1, 0xFFFFFFFF)
        for (d in 1 until size - 1) box(x + size - 1 - d, y + d, 1, 1, 0xFFFFFFFF)
    }
}

private val Letters = mapOf(
    'G' to listOf(".###", "#...", "#.##", "#..#", ".###"),
    'Y' to listOf("#..#", "#..#", ".###", "...#", ".##."),
    'M' to listOf("#...#", "##.##", "#.#.#", "#...#", "#...#"),
    'R' to listOf("###.", "#..#", "###.", "#.#.", "#..#"),
)

/** The front door, the promenade and the dog who lives there. The door opens while [open]. */
@Composable
fun StreetScene(open: Boolean, modifier: Modifier = Modifier) {
    val opened by rememberUpdatedState(open)
    BoxWithConstraints(modifier) {
        // As large as it can be with the sign still on the wall and the window still on the right.
        val pixel = minOf(maxHeight / 134, maxWidth / 128).coerceIn(1.5.dp, 5.dp)
        PixelSurface(Modifier.fillMaxSize(), pixel, FRAME_MILLIS) { w, h ->
            return@PixelSurface { out, frame ->
                out.fill(0)
                PixelPen(w, h, out).street(frame, opened)
            }
        }
    }
}

private fun PixelPen.street(frame: Int, open: Boolean) {
    val ground = h - 34
    val door = w * 0.36f
    promenade(ground)

    // Window with the dumbbell rack.
    val shop = w * 0.62f
    val shopWidth = (w * 0.31f).toInt()
    box(shop - 2, ground - 52, shopWidth + 4, 36, INK)
    box(shop, ground - 50, shopWidth, 32, 0xFF5B68D8)
    box(shop, ground - 28, shopWidth, 10, 0xFF424CB4)
    for (row in 0..1) {
        box(shop + 5, ground - 33 + row * 11, shopWidth - 10, 1, INK)
        for (i in 0 until (shopWidth - 12) / 9) {
            val x = shop + 7 + i * 9
            val color = listOf(0xFFFF6F61, 0xFFFFE27A, 0xFF5FE0C0)[(i + row) % 3]
            box(x, ground - 38 + row * 11, 2, 5, color); box(x + 5, ground - 38 + row * 11, 2, 5, color)
            box(x + 2, ground - 36 + row * 11, 3, 1, 0xFFF4F1FF)
        }
    }
    box(shop - 4, ground - 16, shopWidth + 8, 3, 0xFFE09A2A)

    // Door.
    box(door - 21, ground - 60, 42, 60, INK)
    box(door - 18, ground - 57, 36, 57, if (open) 0xFFFFE9A8 else 0xFF2E8BA3)
    if (open) {
        box(door - 18, ground - 8, 36, 8, 0xFFFF9D5C)
        box(door - 18, ground - 57, 5, 57, 0xFF7ED0DC); box(door + 13, ground - 57, 5, 57, 0xFF7ED0DC)
    } else {
        box(door - 1, ground - 57, 2, 57, INK)
        for (i in 0..15) {
            box(door - 15 + i / 2, ground - 32 - i, 3, 1, 0xFF7ED0DC); box(door + 4 + i / 2, ground - 32 - i, 3, 1, 0xFF7ED0DC)
        }
        box(door - 5, ground - 30, 2, 9, 0xFFFFE27A); box(door + 3, ground - 30, 2, 9, 0xFFFFE27A)
    }
    box(door - 24, ground - 2, 48, 3, 0xFFE09A2A)
    awning(door, ground - 62)
    if (ground > 96) sign(door, ground - 91)

    plant(door - 34, ground.toFloat(), frame)
    dog(w * 0.76f, ground + 14f, frame)
}

private fun PixelPen.promenade(ground: Int) {
    for (y in ground until h) for (x in 0 until w) {
        val wave = sin(x * 2 * PI.toFloat() / 26) * 3.2f
        val dark = (((y - ground) + wave + 40) / 5.5f).toInt() % 2 == 0
        dot(x, y, if (y == ground) 0xFFB9A6D6 else if (dark) 0xFF3B2A63 else 0xFFF6EEDC)
    }
    box(0, h - 3, w, 3, 0xFFB9A6D6)
}

private fun PixelPen.awning(x: Float, y: Int) {
    for (stripe in 0 until 9) {
        val color = if (stripe % 2 == 0) 0xFFD63F3A else 0xFFFFF3E0
        box(x - 27 + stripe * 6, y - 4, 6, 12, color)
        box(x - 26 + stripe * 6, y + 8, 4, 1, color)
    }
    box(x - 27, y - 5, 54, 2, 0xFFA02A2E)
}

private fun PixelPen.sign(x: Float, y: Int) {
    val word = "GYMMR".map { Letters.getValue(it) }
    val width = word.sumOf { it[0].length + 1 } * 2 - 2
    box(x - width / 2 - 6, y - 5, width + 12, 20, INK)
    var left = x - width / 2
    for (letter in word) {
        letter.forEachIndexed { row, line ->
            line.forEachIndexed { column, mark -> if (mark == '#') box(left + column * 2, y + row * 2, 2, 2, 0xFFFFE27A) }
        }
        left += (letter[0].length + 1) * 2
    }
}

private fun PixelPen.plant(x: Float, ground: Float, frame: Int) {
    val sway = sin(frame * 0.06f) * 1.5f
    for ((dx, height) in listOf(-8f to 18f, -4f to 25f, 0f to 29f, 5f to 24f, 9f to 16f)) {
        limb(3, 0xFF1F8A5B, x to ground - 9, x + dx * 0.5f to ground - 9 - height * 0.6f, x + dx + sway to ground - 9 - height)
        limb(1, 0xFF57C28C, x to ground - 9, x + dx * 0.5f to ground - 9 - height * 0.6f, x + dx + sway to ground - 9 - height)
    }
    box(x - 6, ground - 10, 13, 10, 0xFFD6603A); box(x - 7, ground - 11, 15, 3, 0xFFEE7F50)
}

/** A caramelo, sitting by the door because of course there is one. */
private fun PixelPen.dog(x: Float, ground: Float, frame: Int) {
    val fur = 0xFFE09A4A
    val shade = 0xFFB9702F
    box(x - 12, ground, 27, 2, 0xFF2A1C4C)
    val wag = sin(frame * 0.7f) * 3.5f
    limb(3, shade, x + 8 to ground - 4, x + 13 to ground - 7, x + 14 + wag to ground - 13)
    disc(x + 4, ground - 6f, 6.3f, fur)
    limb(8, fur, x + 3 to ground - 9, x - 3 to ground - 16)
    box(x - 6, ground - 13, 4, 7, 0xFFF9D9A6)
    limb(3, fur, x - 5 to ground - 9, x - 5 to ground - 1); limb(3, shade, x to ground - 8, x to ground - 1)
    box(x - 8, ground - 2, 5, 2, 0xFFF9D9A6); box(x + 2, ground - 2, 8, 2, fur)
    disc(x - 4, ground - 21f, 5.4f, fur)
    box(x - 13, ground - 22, 6, 5, 0xFFF9D9A6); box(x - 14, ground - 22, 2, 2, INK)
    box(x - 1, ground - 25, 4, 8, shade)
    if (frame % 40 > 2) box(x - 7, ground - 24, 2, 2, INK) else box(x - 7, ground - 23, 2, 1, INK)
    if (frame / 6 % 3 != 0) box(x - 11, ground - 17, 2, 3, 0xFFFF6F8A)
    box(x - 7, ground - 16, 8, 2, 0xFFD63F3A)
}

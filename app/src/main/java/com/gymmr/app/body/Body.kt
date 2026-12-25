package com.gymmr.app.body

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import kotlin.math.hypot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class Side(val his: String, val her: String) { Right("direito", "direita"), Left("esquerdo", "esquerda") }

/**
 * Everything the figure is made of. A muscle keeps its own color and answers to its own taps, whichever and
 * however many pieces it is drawn with.
 *
 * @param muscle what it is to training, or null for what only hurts, like a knee.
 * @param one how a single side of it is called. Null for what cannot be tapped.
 * @param sided whether left and right are worth telling apart when it hurts.
 */
enum class BodyPart(val muscle: Muscle?, val one: String?, private val feminine: Boolean = false, val sided: Boolean = true) {
    Chest(Muscle.Chest, "Peito", sided = false),
    Shoulders(Muscle.Shoulders, "Ombro"),
    Traps(Muscle.Traps, "Trapézio"),
    Back(Muscle.Back, "Costas", sided = false),
    LowerBack(Muscle.LowerBack, "Lombar", sided = false),
    Biceps(Muscle.Biceps, "Bíceps"),
    Triceps(Muscle.Triceps, "Tríceps"),
    Forearms(Muscle.Forearms, "Antebraço"),
    Abs(Muscle.Abs, "Abdômen", sided = false),
    Obliques(Muscle.Obliques, "Oblíquo"),
    Glutes(Muscle.Glutes, "Glúteo"),
    Quads(Muscle.Quads, "Quadríceps"),
    Hamstrings(Muscle.Hamstrings, "Posterior"),
    Adductors(Muscle.Adductors, "Adutor"),
    Calves(Muscle.Calves, "Panturrilha", feminine = true),
    Neck(null, "Pescoço", sided = false),
    Elbow(null, "Cotovelo"),
    Wrist(null, "Punho"),
    Hip(null, "Quadril"),
    Knee(null, "Joelho"),
    Shin(null, "Canela", feminine = true),
    Ankle(null, "Tornozelo"),
    Hand(null, "Mão", feminine = true),
    Foot(null, "Pé"),
    Head(null, null, sided = false),
    Hair(null, null, sided = false);

    /** "Ombro direito". It is what goes into the profile, so the AI reads it too. */
    fun name(side: Side?) = if (!sided || side == null) one.orEmpty() else "$one ${if (feminine) side.her else side.his}"
}

/** One shape of the drawing, on a figure 1000 tall with x = 0 down its middle. */
class Piece(val part: BodyPart, val side: Side?, val path: Path, private val edge: List<Offset>) {
    val bounds = Rect(edge.minOf { it.x }, edge.minOf { it.y }, edge.maxOf { it.x }, edge.maxOf { it.y })

    /** How far [point] is from it, 0 being inside. */
    fun distance(point: Offset): Float {
        var inside = false
        var nearest = Float.MAX_VALUE
        var a = edge.last()
        for (b in edge) {
            if ((a.y > point.y) != (b.y > point.y) && point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            val along = b - a
            val length = along.getDistanceSquared()
            val t = if (length == 0f) 0f else (((point.x - a.x) * along.x + (point.y - a.y) * along.y) / length).coerceIn(0f, 1f)
            nearest = minOf(nearest, hypot(point.x - a.x - t * along.x, point.y - a.y - t * along.y))
            a = b
        }
        return if (inside) 0f else nearest
    }
}

/** Where two bones meet, which is not a shape of its own. */
class Joint(val part: BodyPart, val side: Side, val at: Offset)

/** The figure from the front or from behind. [reach] is how far it goes to each side. */
class Figure(val reach: Float, val outline: Path, val pieces: List<Piece>, val joints: List<Joint>)

class Body(val front: Figure, val back: Figure) {
    companion object {
        const val TALL = 1000f
        private var all: Map<String, Body>? = null

        /** Somebody who would rather not say gets the plainer of the two. */
        fun of(context: Context, sex: Sex?): Body {
            val bodies = all ?: context.assets.open("body.json").use { it.readBytes().decodeToString() }
                .let { Json.decodeFromString<Map<String, StoredBody>>(it) }
                .mapValues { (_, body) -> Body(body.front.read(), body.back.read()) }.also { all = it }
            return bodies.getValue(if (sex == Sex.Female) "Female" else "Male")
        }
    }
}

@Serializable
private class StoredBody(val front: StoredFigure, val back: StoredFigure)

@Serializable
private class StoredFigure(val reach: Float, val outline: String, val pieces: List<StoredPiece>, val joints: List<StoredJoint>) {
    fun read() = Figure(
        reach,
        trace(outline).first,
        pieces.map { piece -> trace(piece.path).let { (path, edge) -> Piece(piece.part, piece.side, path, edge) } },
        joints.map { Joint(it.part, it.side, Offset(it.x, it.y)) },
    )
}

@Serializable
private class StoredPiece(val part: BodyPart, val side: Side?, val path: String)

@Serializable
private class StoredJoint(val part: BodyPart, val side: Side, val x: Float, val y: Float)

private const val CURVE_STEPS = 5
private val Commands = Regex("([MLCZ])([^MLCZ]*)")

/** Reads the only four commands art/body.mjs writes, as a path to draw and as a polygon to tell taps with. */
private fun trace(text: String): Pair<Path, List<Offset>> {
    val path = Path()
    val edge = mutableListOf<Offset>()
    Commands.findAll(text).forEach { command ->
        val n = command.groupValues[2].split(' ').filter(String::isNotEmpty).map(String::toFloat)
        when (command.groupValues[1]) {
            "M" -> path.moveTo(n[0], n[1]).also { edge += Offset(n[0], n[1]) }
            "L" -> path.lineTo(n[0], n[1]).also { edge += Offset(n[0], n[1]) }
            "C" -> {
                val from = edge.last()
                path.cubicTo(n[0], n[1], n[2], n[3], n[4], n[5])
                for (step in 1..CURVE_STEPS) {
                    val t = step / CURVE_STEPS.toFloat()
                    val u = 1 - t
                    fun at(a: Float, b: Float, c: Float, d: Float) = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d
                    edge += Offset(at(from.x, n[0], n[2], n[4]), at(from.y, n[1], n[3], n[5]))
                }
            }
            else -> path.close()
        }
    }
    return path to edge
}

package com.gymmr.app.training

import android.content.Context
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Gym
import com.gymmr.app.home.kilos
import java.text.Normalizer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a number of kilos means for an exercise, and the least it goes up or down by. */
@Serializable
enum class Load(val each: String, val step: Double) {
    /** On the bar, counting the bar. */
    @SerialName("total") Total("contando a barra", 2.0),
    @SerialName("each") Each("em cada mão", 1.0),
    @SerialName("one") One("um halter", 1.0),
    @SerialName("stack") Stack("no aparelho", 2.5),
    @SerialName("added") Added("além do peso corporal", 1.0),
    @SerialName("body") Body("", 0.0),
}

/**
 * One of the exercises in `server/catalog/exercises.json`. The server reads the same file, and the AI can only
 * pick from it.
 *
 * @param needs all the equipment it takes.
 * @param stress how hard it is on each joint, from 1 to 3.
 * @param timed counted in seconds instead of repetitions.
 * @param cardio counted in minutes, at the end of a workout, and no set of any muscle.
 */
@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val needs: List<Equipment>,
    val main: List<Muscle>,
    val helps: List<Muscle>,
    val load: Load,
    val moves: List<String>,
    val stress: Map<String, Int>,
    val cue: String,
    val timed: Boolean = false,
    val cardio: Boolean = false,
) {
    fun say(kg: Double) = if (cardio) "Cardio" else if (load == Load.Body || (load == Load.Added && kg == 0.0)) "Peso do corpo" else kilos(kg)
    fun count(reps: Int) = if (cardio) "$reps\u00A0min" else if (timed) "$reps\u00A0s" else reps.toString()

    /** The same, for where there is room to say what it counts. */
    fun spelled(reps: Int) = if (cardio || timed) count(reps) else "$reps repetições"

    /** "8 com 62 kg", for where there is little room. */
    fun say(dose: Dose) = if (load == Load.Body || dose.kg == 0.0) spelled(dose.reps) else "${count(dose.reps)} com ${kilos(dose.kg)}"

    /** Only what [dose] has that [other] has not. Null if they are the same. */
    fun apart(dose: Dose, other: Dose): String? {
        val load = load != Load.Body && dose.kg != other.kg
        return if (load && dose.reps != other.reps) say(dose) else if (load) say(dose.kg) else if (dose.reps != other.reps) spelled(dose.reps) else null
    }

    /** What the plan had for [block], as far as that is not what it is now, whoever changed it. Null if it still is. */
    fun planned(block: Block) = apart(block.planned.let { Dose(it.kg, it.reps) }, block.dose)

    /** Roughly how long that takes. The same as `pace` in `server/src/numbers.ts`. */
    fun seconds(reps: Int) = reps * if (cardio) 60 else if (timed) 1 else 4

    /** "3 × 10 com 12 kg", or "10 min" of cardio */
    fun say(sets: Int, reps: Int, kg: Double) = (if (cardio && sets == 1) count(reps) else "$sets × ${count(reps)}") + if (load == Load.Body || kg == 0.0) "" else " com ${kilos(kg)}"
}

/** What somebody cannot do. See `limitsOf` in `server/src/catalog.ts`, which has to agree with this. */
class Limits(
    private val joints: Map<String, Int>,
    private val muscles: Map<Muscle, Boolean>,
    private val moves: Set<String>,
    private val ids: Set<String>,
) {
    /** Why this one is out, or null if it is fine. */
    fun refusal(exercise: Exercise): String? = when {
        joints.any { (joint, from) -> (exercise.stress[joint] ?: 0) >= from } -> "força o lugar que dói"
        muscles.any { (muscle, evenHelping) -> muscle in exercise.main || (evenHelping && muscle in exercise.helps) } -> "trabalha o músculo que dói"
        exercise.id in ids || exercise.moves.any { it in moves } -> "movimento marcado para evitar"
        else -> null
    }
}

class Catalog private constructor(val exercises: List<Exercise>, private val rules: Rules) {
    private val byId = exercises.associateBy { it.id }

    operator fun get(id: String): Exercise? = byId[id]

    /** @param pains places that started to hurt in a workout, which count as an injury. */
    fun limits(profile: Profile, pains: List<String> = emptyList()): Limits {
        val joints = mutableMapOf<String, Int>()
        val muscles = mutableMapOf<Muscle, Boolean>()
        val moves = mutableSetOf<String>()
        val ids = mutableSetOf<String>()
        fun movements(text: String): Boolean {
            val found = rules.movements.filter { rule -> rule.words.any { says(text, it) } }
            found.forEach { moves += it.moves; ids += it.ids }
            val named = exercises.filter { plain(it.name) in text }
            named.forEach { ids += it.id }
            return found.isNotEmpty() || named.isNotEmpty()
        }
        fun place(text: String, most: Int? = null) {
            // From this much stress on, it is out.
            val from = most ?: if (rules.always.any { says(text, it) }) 1 else if (rules.light.any { says(text, it) }) 3 else 2
            rules.places.filter { rule -> rule.words.any { says(text, it) } }.forEach { rule ->
                rule.joint?.let { joints[it] = minOf(joints[it] ?: 9, from) }
                if (from < 3) rule.muscle?.let { muscles[it] = from == 1 || muscles[it] == true }
            }
        }
        (profile[Fields.Injuries].orEmpty() + pains.map { "$it, dói no treino" }).map(::plain).forEach {
            place(it)
            movements(it.substringAfter(',', ""))
        }
        profile[Fields.Avoids].orEmpty().map(::plain).forEach { if (!movements(it)) place(it) }
        profile[Fields.Surgeries].orEmpty().map(::plain).forEach { place(it, most = 3) }
        return Limits(joints, muscles, moves, ids)
    }

    /** Whether this can be done at this gym by somebody with these limits. The reason why not, or null. */
    fun refusal(exercise: Exercise, gym: Gym, limits: Limits): String? =
        if (exercise.needs.any { it !in gym.available }) "aparelho indisponível na academia" else limits.refusal(exercise)

    @Serializable
    private class Place(val words: List<String>, val joint: String? = null, val muscle: Muscle? = null)

    @Serializable
    private class Movement(val words: List<String>, val moves: List<String> = emptyList(), val ids: List<String> = emptyList())

    @Serializable
    private class Rules(val places: List<Place>, val light: List<String>, val always: List<String>, val movements: List<Movement>)

    companion object {
        private var loaded: Catalog? = null

        fun of(context: Context): Catalog = loaded ?: run {
            fun text(file: String) = context.assets.open(file).use { it.readBytes().decodeToString() }
            Catalog(Json.decodeFromString(text("exercises.json")), Json.decodeFromString(text("limits.json"))).also { loaded = it }
        }

        private fun plain(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{M}"""), "")

        /** Very short words have to match whole, or "pé" would be in "peso". */
        private fun says(text: String, word: String) = Regex("""\b${Regex.escape(word)}${if (word.length <= 3) """\b""" else ""}""").containsMatchIn(text)
    }
}

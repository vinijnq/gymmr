package com.gymmr.app.rank

import androidx.compose.ui.graphics.Color
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.social.Card
import kotlinx.serialization.Serializable

/**
 * How strong somebody is, from the bottom up. The names go between the phone and `server/src/rank.ts`, so they never change.
 *
 * @param light what is written and drawn with it. @param deep the same color at night, for grounds.
 */
enum class Division(val label: String, val light: Color, val deep: Color) {
    Bronze("Bronze", Color(0xFFDB8A57), Color(0xFF24130E)),
    Silver("Prata", Color(0xFFC9D2DE), Color(0xFF141A24)),
    Gold("Ouro", Color(0xFFF6C244), Color(0xFF231805)),
    Platinum("Platina", Color(0xFF7FE3CF), Color(0xFF06201F)),
    Diamond("Diamante", Color(0xFF79BEFF), Color(0xFF071A30)),
    Master("Mestre", Color(0xFFB39BFF), Color(0xFF160F33)),
    Legend("Lendário", Color(0xFFF47CCB), Color(0xFF2A0B26)),
    Insane("Insano", Color(0xFFFF6A57), Color(0xFF2B0A0C)),
    God("Deus", Color(0xFFFFF0C2), Color(0xFF1F1A2E)),
}

/**
 * A place on the way up. Every division has three steps, from III to I, and the last one has none.
 *
 * @param progress how much of the step is done, from 0 to 1.
 */
@Serializable
data class Standing(val division: Division, val step: Int = 1, val progress: Float = 0f) {
    val label get() = if (division == Division.God) division.label else "${division.label} ${Roman[step - 1]}"

    /** From 0 at the foot of the mountain to 9 at its top. */
    val altitude: Float get() = division.ordinal + if (division == Division.God) progress else (3 - step + progress) / 3

    /** The step after this one, or null at the top. */
    val next: Standing? get() = when {
        division == Division.God -> null
        step > 1 -> Standing(division, step - 1)
        else -> Standing(Division.entries[division.ordinal + 1], if (division == Division.Insane) 1 else 3)
    }

    /** Whether it is worth telling somebody about: a step up, and not just closer to it. */
    fun above(other: Standing) = division > other.division || (division == other.division && step < other.step)

    private companion object {
        val Roman = listOf("I", "II", "III")
    }
}

/** A set in the shapes of the server. @param day when it was done, if it was. */
@Serializable
data class Feat(val exercise: String, val kg: Double, val reps: Int, val day: String? = null)

/**
 * How one muscle stands.
 *
 * @param standing null until something was done in two workouts, or if nothing that counts was done.
 * @param by the set it comes from.
 * @param next what takes it one step up, or null when the server has no goal to give, like while it hurts.
 * @param once whether there is one good workout already, and it takes another one to confirm it.
 * @param hurts whether it is out because of a pain.
 */
@Serializable
data class MuscleRank(
    val muscle: Muscle, val standing: Standing? = null, val by: Feat? = null, val next: Feat? = null, val once: Boolean = false, val hurts: Boolean = false,
)

/**
 * All of it, as the server worked it out.
 *
 * @param overall null while there are not enough muscles.
 * @param missing how many muscles it still takes.
 * @param shown whether others see them on the board.
 * @param marks what each division takes at the weight they have.
 */
@Serializable
data class Rank(
    val overall: Standing? = null, val missing: Int = 0, val muscles: List<MuscleRank> = emptyList(), val shown: Boolean = false, val marks: List<Mark> = emptyList(),
)

/** What a division takes in the three big lifts for whoever is asking, in kilos for sets of eight. It is only ever sent to that person. */
@Serializable
data class Mark(val division: Division, val bench: Double, val squat: Double, val deadlift: Double)

/** Somebody on the board. There is nothing about loads, muscles or weight in here on purpose. */
@Serializable
data class Climber(val place: Int, val id: String, val name: String, val handle: String, val division: Division, val step: Int, val me: Boolean = false, val photo: String? = null) {
    val label get() = Standing(division, step).label
    val card get() = Card(id, name, handle, photo, me)
}

/** Whether others can see somebody's profile, which the board takes. @param enter the way in from here, or null if there is none. */
enum class Seen(val enter: String?) {
    On("Aparecer no placar"), Missing("Criar perfil e entrar"), Hidden("Mostrar meu perfil e entrar"),
    /** Taken out of the feed for breaking its rules. */
    Barred(null),
    /** Nobody knows yet, or the server has no profiles. */
    Unknown(null),
}

/** @param count how many there are, since only the first ones come. @param gym whether there is a gym to look at. */
@Serializable
data class Board(val count: Int = 0, val gym: Boolean = false, val people: List<Climber> = emptyList())

/** Who to look at. The names go to the server in small letters. */
enum class Among(val label: String) { Everyone("Todos"), Following("Quem sigo"), Gym("Academia") }

/** Something to be glad about. @param muscle null when it is the whole of them. */
@Serializable
data class Rise(val standing: Standing, val muscle: Muscle? = null)

/**
 * The last the server said about it, which is what shows without a connection.
 *
 * @param rises what went up since the person last looked.
 */
@Serializable
data class Climb(val rank: Rank? = null, val rises: List<Rise> = emptyList()) {
    /** Going down, which only happens when a workout is put right, is nothing to announce. */
    fun with(now: Rank): Climb {
        val before = rank
        val whole = now.overall?.takeIf { it.above(before?.overall ?: return@takeIf true) }?.let { Rise(it) }
        // The first time everything is new, and the division says it all.
        val muscles = if (before == null) emptyList() else now.muscles.filter { one ->
            val was = before.muscles.find { it.muscle == one.muscle }?.standing
            one.standing != null && (was == null || one.standing.division > was.division)
        }.map { Rise(it.standing!!, it.muscle) }
        val fresh = listOfNotNull(whole) + muscles
        return Climb(now, fresh + rises.filter { old -> fresh.none { it.muscle == old.muscle } })
    }
}

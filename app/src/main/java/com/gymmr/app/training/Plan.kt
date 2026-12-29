package com.gymmr.app.training

import com.gymmr.app.athlete.Muscle
import com.gymmr.app.ui.Scene
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** The shapes in `server/src/data.ts`. The AI makes them and the server checks and keeps them. */

/** Another exercise for the same muscle, with a load of its own, for when the equipment is taken. */
@Serializable
data class Swap(val id: String, val kg: Double)

/**
 * @param lightKg for a day when [kg] feels too heavy. The AI leaves it ready, so that it is there offline.
 * @param rest in seconds.
 * @param essential whether it stays when there is little time.
 * @param why the reason for this exercise and this load, in the AI's words.
 */
@Serializable
data class Item(
    val id: String,
    val sets: Int,
    val reps: Int,
    val kg: Double,
    val lightKg: Double,
    val rest: Int,
    val essential: Boolean,
    val why: String,
    val swaps: List<Swap> = emptyList(),
)

/** @param day 0 is Monday. */
@Serializable
data class Workout(val id: String, val day: Int, val title: String, val why: String, val minutes: Int, val items: List<Item>) {
    val totalSets get() = items.sumOf { it.sets }
}

/** @param note what the coach had to say after reading the week before, or null if it has not. */
@Serializable
data class Week(val number: Int, val start: String, val focus: String, val note: String? = null, val workouts: List<Workout>)

/**
 * How one muscle did in a month.
 *
 * @param sets how many it got, and [before] in the month before. Helping another muscle counts half.
 * @param strength how much more it lifts, in percent, or null if nothing was done twice.
 */
@Serializable
data class Evolution(val muscle: Muscle, val sets: Double, val before: Double, val volume: Double, val strength: Double? = null)

@Serializable
data class Review(val text: String, val done: Int, val planned: Int, val muscles: List<Evolution>)

@Serializable
data class Month(
    val id: String, val number: Int, val start: String, val title: String, val why: String, val weeks: List<Week>,
    val review: Review? = null, val adaptation: Week? = null,
) {
    /** Week 0 can be empty. It precedes the four training weeks and doesn't move the end of the month. */
    val calendar get() = listOfNotNull(adaptation) + weeks
    fun weekOf(day: LocalDate): Week? {
        val index = Math.floorDiv(ChronoUnit.DAYS.between(LocalDate.parse(start), day), 7L).toInt()
        return if (index == -1) adaptation else weeks.getOrNull(index)
    }
    fun over(day: LocalDate) = day >= LocalDate.parse(start).plusWeeks(weeks.size.toLong())
}

@Serializable
enum class Feel(val label: String) { Easy("Fácil"), Good("Na medida"), Hard("Pesado") }

@Serializable
data class DoneSet(val kg: Double, val reps: Int, val feel: Feel)

@Serializable
data class Planned(val sets: Int, val reps: Int, val kg: Double)

@Serializable
enum class End { Done, Partial, /** Something felt wrong and it was better to stop. */ Stopped }

@Serializable
data class Entry(val id: String, val planned: Planned, val sets: List<DoneSet>, val insteadOf: String? = null)

@Serializable
data class Pain(val place: String, val exercise: String? = null)

/** A workout that is over, the way the server keeps it. */
@Serializable
data class Log(
    val id: String,
    val workout: String?,
    val week: String,
    val day: String,
    val title: String,
    val minutes: Int,
    val end: End,
    val entries: List<Entry>,
    val pains: List<Pain> = emptyList(),
    val changes: List<String> = emptyList(),
)

/** What one muscle got in one week. The server counts it, and one day a ranking may be made of it. */
@Serializable
data class MuscleWeek(val week: String, val muscle: Muscle, val sets: Double, val volume: Double, val exercise: String? = null, val best: Double? = null)

private val Pushing = setOf(Muscle.Chest, Muscle.Shoulders, Muscle.Triceps)
private val Pulling = setOf(Muscle.Back, Muscle.Biceps, Muscle.Traps, Muscle.Forearms)

/** Pushing has the sunset, pulling the night and legs the dusk, going by what most of the sets are for. */
fun Workout.scene(catalog: Catalog): Scene = sceneOf(items.map { it.id to it.sets }, catalog)

/** The same for one that is over, going by what was really done. */
fun Log.scene(catalog: Catalog): Scene = sceneOf(entries.map { it.id to it.sets.size }, catalog)

/** @param work every exercise with how many sets of it there are. */
internal fun sceneOf(work: List<Pair<String, Int>>, catalog: Catalog): Scene {
    val sets = work.flatMap { (id, count) -> catalog[id]?.takeUnless { it.cardio }?.main.orEmpty().map { it to count } }
    val push = sets.sumOf { (muscle, count) -> if (muscle in Pushing) count else 0 }
    val pull = sets.sumOf { (muscle, count) -> if (muscle in Pulling) count else 0 }
    return listOf(Scene.Sunset to push, Scene.Night to pull, Scene.Dusk to sets.sumOf { it.second } - push - pull).maxBy { it.second }.first
}

/** The one of the workout it came from, or null if that is no longer in any plan. */
fun Session.scene(book: Book, catalog: Catalog): Scene? = workout?.let { id ->
    book.months.firstNotNullOfOrNull { month -> month.calendar.flatMap { it.workouts }.find { it.id == id } }?.scene(catalog)
}

fun monday(day: LocalDate): LocalDate = day.minusDays(day.dayOfWeek.value - 1L)

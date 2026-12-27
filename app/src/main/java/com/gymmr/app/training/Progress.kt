package com.gymmr.app.training

import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import java.time.LocalDate
import java.time.YearMonth

/** What gets better about an exercise. Not everything has kilos. */
enum class Measure(val best: String) {
    Kilos("a série mais pesada"), Reps("a série com mais repetições"), Seconds("a série mais longa"), Minutes("os minutos do dia");

    fun of(set: DoneSet) = if (this == Kilos) set.kg else set.reps.toDouble()

    fun say(value: Double) = when (this) {
        Kilos -> kilos(value)
        Reps -> "${value.formatted()} ${if (value == 1.0) "repetição" else "repetições"}"
        Seconds -> "${value.formatted()}\u00A0s"
        Minutes -> "${value.formatted()}\u00A0min"
    }

    /** Where there is little room. */
    fun short(value: Double) = if (this == Reps) "${value.formatted()}×" else say(value)
    fun change(by: Double) = if (by > 0) "+${short(by)}" else if (by < 0) "−${short(-by)}" else "igual"
}

/** A day an exercise was done. @param best what counts of it, see [Measure]. */
data class Mark(val day: LocalDate, val sets: List<DoneSet>, val best: Double)

/** A month of an exercise. @param change next to the one before it, or null if there is none. */
data class MonthMark(val month: YearMonth, val best: Double, val change: Double?)

/** Everything done of one exercise, the oldest first. There is always at least one day. */
class Progress(val exercise: Exercise, val measure: Measure, val marks: List<Mark>) {
    val last get() = marks.last()
    val top = marks.maxOf { it.best }

    /** Where it is now. A light day in between is not a step back, so it is the best of the last three. */
    val now get() = marks.drop(1).takeLast(3).maxOfOrNull { it.best } ?: marks.first().best

    /** How much it went up since the first day, or null while there is only that one. */
    val change: Double? get() = if (marks.size < 2) null else now - marks.first().best

    val months: List<MonthMark> by lazy {
        val best = marks.groupBy { YearMonth.from(it.day) }.map { (month, all) -> month to all.maxOf { it.best } }
        best.mapIndexed { index, (month, most) -> MonthMark(month, most, if (index == 0) null else most - best[index - 1].second) }
    }

    fun say(set: DoneSet) = if (set.kg > 0) "${exercise.count(set.reps)}×${set.kg.formatted()}" else exercise.count(set.reps)
}

/** Every exercise that was ever done, the ones done the most first. */
fun Book.progress(catalog: Catalog): List<Progress> = logs
    .flatMap { log -> log.entries.filter { it.sets.isNotEmpty() }.map { Triple(it.id, LocalDate.parse(log.day), it.sets) } }
    .groupBy { it.first }
    .mapNotNull { (id, all) ->
        val exercise = catalog[id] ?: return@mapNotNull null
        val sets = all.flatMap { it.third }
        val measure = when {
            exercise.cardio -> Measure.Minutes
            exercise.load != Load.Body && sets.any { it.kg > 0 } -> Measure.Kilos
            exercise.timed -> Measure.Seconds
            else -> Measure.Reps
        }
        val marks = all.groupBy({ it.second }, { it.third }).toSortedMap().map { (day, times) ->
            val done = times.flatten()
            Mark(day, done, if (measure == Measure.Minutes) done.sumOf(measure::of) else done.maxOf(measure::of))
        }
        Progress(exercise, measure, marks)
    }
    .sortedWith(compareByDescending<Progress> { it.marks.size }.thenByDescending { it.last.day }.thenBy { it.exercise.name })

/** The one that went up the most for its size, of those with kilos, or null if none did. */
fun List<Progress>.star(): Progress? = filter { it.measure == Measure.Kilos && (it.change ?: 0.0) > 0 && it.marks.first().best > 0 }.maxByOrNull { it.change!! / it.marks.first().best }

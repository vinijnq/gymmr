package com.gymmr.app.training

import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * The plans and everything trained so far, as this phone knows them.
 *
 * @param agreed whether the person said yes to the server keeping their profile and workouts.
 * @param months the newest first.
 * @param unsent workouts the server has not got yet.
 * @param told the profile and gym the way the server last got them, to tell when they changed.
 */
@Serializable
data class Book(
    val agreed: Boolean = false,
    val months: List<Month> = emptyList(),
    val logs: List<Log> = emptyList(),
    val muscles: List<MuscleWeek> = emptyList(),
    val unsent: List<Log> = emptyList(),
    val told: String = "",
) {
    /** The month to train by on [day]: the one it is in, or the closest there is. */
    fun month(day: LocalDate): Month? = months.firstOrNull { it.weekOf(day) != null } ?: months.firstOrNull()

    /** The last month that was looked back on, for its first week after, or for good while there is no other. */
    val lastReview: Month? get() = months.firstOrNull { it.review != null }

    fun logOf(workout: Workout, week: Week): Log? = logs.lastOrNull { it.workout == workout.id && it.week == week.start }

    /** The sets of an exercise the last time it was done. */
    fun last(exercise: String): List<DoneSet>? = logs.lastOrNull { log -> log.entries.any { it.id == exercise && it.sets.isNotEmpty() } }
        ?.entries?.first { it.id == exercise && it.sets.isNotEmpty() }?.sets

    /** The most lifted in an exercise the last few times. A light day in between is not a step back. */
    fun best(exercise: String): Double? = logs.filter { log -> log.entries.any { it.id == exercise && it.sets.isNotEmpty() } }.takeLast(3)
        .flatMap { it.entries }.filter { it.id == exercise }.flatMap { it.sets }.maxOfOrNull { it.kg }

    /** One that was here already keeps its place, or putting an old one right would make it the last one done that day. */
    fun with(log: Log) = copy(
        logs = (if (logs.any { it.id == log.id }) logs.map { if (it.id == log.id) log else it } else logs + log).sortedBy { it.day },
        unsent = unsent.filter { it.id != log.id } + log,
    )

    /** Takes what the server has. What it has not got yet stays, and so does what is too old for it to send back. */
    fun with(kept: Kept): Book {
        val waiting = unsent.associateBy { it.id }
        val there = kept.logs.map { it.id }.toSet()
        val oldest = kept.logs.minOfOrNull { it.day }
        val older = logs.filter { oldest != null && it.day < oldest && it.id !in there && it.id !in waiting }
        return copy(
            months = kept.months,
            logs = (older + kept.logs.map { waiting[it.id] ?: it } + unsent.filter { it.id !in there }).sortedBy { it.day },
            muscles = kept.muscles,
        )
    }
}

/** The workout going on. Null is not something that can be stored by itself. */
@Serializable
data class Going(val session: Session? = null)

/** Where somebody is in their plan on a given day. */
class Today(val book: Book, val month: Month, val day: LocalDate) {
    /** The week it is, or the first one if the month has not started, or the last one if it is over. */
    val week: Week = month.weekOf(day) ?: if (month.over(day)) month.weeks.last() else month.weeks.first()
    val weekday = day.dayOfWeek.value - 1
    val started = day >= LocalDate.parse(month.start)
    val over = month.over(day)
    val adapting = week.number == 0
    private val now = adapting || (started && !over)

    fun done(workout: Workout) = book.logOf(workout, week)
    fun missed(workout: Workout) = !adapting && now && workout.day < weekday && done(workout) == null
    fun isToday(index: Int) = now && index == weekday

    /** What to show first: today's workout, or else the next one that is left, or else one that was missed. */
    val workout: Workout? = week.workouts.sortedBy { it.day }.let { all ->
        val upcoming = all.find { isToday(it.day) } ?: all.firstOrNull { done(it) == null && (!now || it.day > weekday) }
        if (adapting) upcoming else upcoming ?: all.firstOrNull { done(it) == null } ?: all.lastOrNull()
    }

    companion object {
        fun of(book: Book, day: LocalDate): Today? = book.month(day)?.takeIf { month -> month.weeks.any { it.workouts.isNotEmpty() } }?.let { Today(book, it, day) }
            ?.takeIf { it.adapting || it.workout != null }
    }
}

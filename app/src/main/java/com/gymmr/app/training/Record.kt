package com.gymmr.app.training

import java.time.LocalDate

/** What can be told and put right about a workout that is over. */

val Log.date: LocalDate get() = LocalDate.parse(day)
val Log.doneSets get() = entries.sumOf { it.sets.size }

/**
 * The kilos moved in all of it, both hands together. Exercises with the body's own weight count only what was added:
 * this number is made to be shown around, and nobody should be able to work out from it how much somebody weighs.
 */
fun Log.lifted(catalog: Catalog): Double = entries.sumOf { entry ->
    val exercise = catalog[entry.id]?.takeUnless { it.cardio || it.timed || it.load == Load.Body } ?: return@sumOf 0.0
    entry.sets.sumOf { it.kg * it.reps } * if (exercise.load == Load.Each) 2 else 1
}

/** For every workout by its id, the exercises that went heavier than ever before, with how much. The first time is no record. */
fun Book.records(catalog: Catalog): Map<String, Map<String, Double>> {
    val most = mutableMapOf<String, Double>()
    return logs.associate { log ->
        val today = log.entries.filter { entry -> entry.sets.isNotEmpty() && catalog[entry.id]?.let { it.load != Load.Body && !it.cardio } == true }
            .groupBy({ it.id }, { entry -> entry.sets.maxOf { it.kg } }).mapValues { (_, kilos) -> kilos.max() }
        val better = today.filter { (id, kg) -> most[id]?.let { kg > it } == true }
        today.forEach { (id, kg) -> most[id] = maxOf(kg, most[id] ?: 0.0) }
        log.id to better
    }
}

/** "4 × 8 com 62 kg" when every set was the same, or else how many there were and the best of them. */
fun Exercise.sum(sets: List<DoneSet>): String {
    val first = sets.first()
    if (cardio) return count(sets.sumOf { it.reps })
    if (sets.all { it.kg == first.kg && it.reps == first.reps }) return say(sets.size, first.reps, first.kg)
    val top = sets.maxOf { it.kg }
    return "${sets.size} séries, até ${if (load == Load.Body || top == 0.0) count(sets.maxOf { it.reps }) else say(top)}"
}

// --- Putting it right ---

/** What the server takes. See `Log` in `server/src/data.ts`. */
const val MOST_SETS = 20
const val MOST_ENTRIES = 40
const val MOST_KILOS = 1_000.0
const val MOST_REPS = 1_000
const val MOST_MINUTES = 600

/**
 * The days it can be moved to: those of the week it counts for that have come, and the one it is on. In another
 * week it would be a workout of another plan.
 */
fun Log.days(today: LocalDate): List<LocalDate> =
    (List(7) { LocalDate.parse(week).plusDays(it.toLong()) }.filter { it <= today } + date).distinct().sorted()

private fun Log.entry(at: Int, change: (Entry) -> Entry) = copy(entries = entries.mapIndexed { index, entry -> if (index == at) change(entry) else entry })

fun Log.withSet(entry: Int, at: Int, set: DoneSet) = entry(entry) { one ->
    val safe = set.copy(kg = set.kg.coerceIn(0.0, MOST_KILOS), reps = set.reps.coerceIn(1, MOST_REPS))
    one.copy(sets = one.sets.mapIndexed { index, old -> if (index == at) safe else old })
}

fun Log.withoutSet(entry: Int, at: Int) = entry(entry) { one -> one.copy(sets = one.sets.filterIndexed { index, _ -> index != at }) }

/** One more like the last one, or like it was planned when there is none. */
fun Log.withAnother(entry: Int) = entry(entry) { one ->
    if (one.sets.size >= MOST_SETS) one
    else one.copy(sets = one.sets + (one.sets.lastOrNull() ?: DoneSet(one.planned.kg, one.planned.reps.coerceAtLeast(1), Feel.Good)))
}

/** The sets after [at] become like it. */
fun Log.withTheRestLike(entry: Int, at: Int) = entry(entry) { one -> one.copy(sets = one.sets.mapIndexed { index, old -> if (index > at) one.sets[at] else old }) }

/** An exercise that was done and is missing. No sets planned is how [corrected] knows that it was put in afterwards. */
fun Log.withExercise(id: String, set: DoneSet) =
    if (entries.size >= MOST_ENTRIES) this else copy(entries = entries + Entry(id, Planned(0, set.reps, set.kg), listOf(set)))

/** How it is kept once the person is happy with it, coming from [before]. */
fun Log.corrected(before: Log): Log {
    val kept = entries.filter { it.planned.sets > 0 || it.sets.isNotEmpty() }.map { entry ->
        if (entry.planned.sets > 0) entry else entry.copy(planned = entry.sets.first().let { Planned(entry.sets.size, it.reps, it.kg) })
    }
    val whole = end == End.Partial && kept.all { it.sets.size >= it.planned.sets }
    // The words about the changes on the way may not fit the sets any more, and the coach reads both on Sunday.
    val note = if (kept.map { it.sets } == before.entries.map { it.sets } || CORRECTED in changes) changes else changes.takeLast(499) + CORRECTED
    return copy(entries = kept, end = if (whole) End.Done else end, changes = note)
}

internal const val CORRECTED = "Séries corrigidas pela pessoa depois do treino. Valem as séries, não os ajustes anotados antes."

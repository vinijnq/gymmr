package com.gymmr.app.training

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * One exercise of the workout going on.
 *
 * @param key stays the same whatever changes about it, so that undoing finds it again.
 * @param planned what the AI had in mind before the workout.
 * @param insteadOf the exercise this one took the place of.
 */
@Serializable
data class Block(
    val key: String,
    val id: String,
    val sets: Int,
    val reps: Int,
    val kg: Double,
    val lightKg: Double,
    val rest: Int,
    val essential: Boolean,
    val why: String,
    val swaps: List<Swap>,
    val planned: Planned,
    val done: List<DoneSet> = emptyList(),
    val insteadOf: String? = null,
) {
    val finished get() = done.size >= sets
}

/** Something counted in minutes that is being done right now. [key] is the [Block.key] it belongs to. */
@Serializable
data class Running(val key: String, val since: Long)

/**
 * The workout going on: what is left, what was done and what changed on the way. It only knows how to change
 * in ways that make sense, and never touches a set that is already done.
 *
 * Every change is a new value, saved as it happens, so closing the app or losing the connection costs nothing.
 *
 * @param repsNow how many repetitions the person set by hand for the set to come, which is not the aim for the others.
 * @param order the [Block.key] of every set done, in the order they were.
 * @param restUntil when the rest is over, in milliseconds, or 0.
 * @param changes what changed, in words, for the coach to read on Sunday.
 * @param past how it was before each change, the last one at the end.
 */
@Serializable
data class Session(
    val id: String,
    val workout: String?,
    val week: String,
    val day: String,
    val title: String,
    val startedAt: Long,
    val minutes: Int,
    val blocks: List<Block>,
    val repsNow: Int? = null,
    private val order: List<String> = emptyList(),
    val restUntil: Long = 0,
    val restFor: Int = 0,
    val pains: List<Pain> = emptyList(),
    val changes: List<String> = emptyList(),
    val stopped: Boolean = false,
    private val running: Running? = null,
    private val past: List<Session> = emptyList(),
) {
    val current: Block? get() = blocks.firstOrNull { !it.finished }
    val next: Block? get() = blocks.filterNot { it.finished }.getOrNull(1)
    val totalSets get() = blocks.sumOf { it.sets }
    val doneSets get() = blocks.sumOf { it.done.size }
    val finished get() = current == null
    val canUndo get() = past.isNotEmpty()

    fun find(exercise: String): Block? = blocks.find { it.id == exercise && !it.finished }

    /** When the cardio going on started, or null while it has not. */
    val since: Long? get() = running?.takeIf { it.key == current?.key }?.since

    // --- Doing it ---

    fun start(now: Long) = current?.let { copy(running = Running(it.key, now)) } ?: this
    fun cancel() = copy(running = null)

    fun complete(kg: Double, reps: Int, feel: Feel, now: Long): Session {
        val block = current ?: return this
        // The bar stays loaded the way it was, but one bad set does not lower the aim.
        val after = with(block.copy(kg = kg, done = block.done + DoneSet(kg, reps, feel))).copy(order = order + block.key, repsNow = null, running = null)
        return if (after.finished) after.copy(restUntil = 0) else after.copy(restUntil = now + block.rest * 1000L, restFor = block.rest)
    }

    /** Takes back the last set, wherever it was. */
    fun undoSet(): Session {
        val block = blocks.find { it.key == order.lastOrNull() } ?: return this
        // It comes first again, or the next set would go to another exercise.
        return first(block.copy(done = block.done.dropLast(1))).copy(order = order.dropLast(1))
    }

    fun skipRest() = copy(restUntil = 0)
    fun moreRest(seconds: Int) = copy(restUntil = restUntil + seconds * 1000L, restFor = restFor + seconds)

    /** The person's own hand on the numbers. Not something to undo. */
    fun adjust(kg: Double, reps: Int): Session = current?.let { with(it.copy(kg = kg)).copy(repsNow = reps) } ?: this

    // --- Changing it ---

    private fun with(block: Block) = copy(blocks = blocks.map { if (it.key == block.key) block else it })

    /** Keeps how it was, and says in [words] what is different now. */
    private fun changed(words: String, blocks: List<Block> = this.blocks) =
        copy(blocks = blocks, repsNow = null, changes = changes + words, past = (past + copy(past = emptyList())).takeLast(MEMORY))

    private fun changed(words: String, block: Block) = changed(words, blocks.map { if (it.key == block.key) block else it })

    fun load(block: Block, kg: Double, words: String) = changed(words, block.copy(kg = kg))
    fun reps(block: Block, reps: Int, words: String) = changed(words, block.copy(reps = reps))
    fun sets(block: Block, sets: Int, words: String) = changed(words, block.copy(sets = sets.coerceAtLeast(block.done.size))).trimmed()
    fun rest(seconds: Int, words: String) = changed(words, blocks.map { if (it.finished || it.rest == 0) it else it.copy(rest = seconds) })

    /** Puts something else in its place for the sets that are left. The ones done stay with what they were. */
    fun swap(block: Block, id: String, sets: Int, reps: Int, kg: Double, words: String): Session {
        val other = Block(
            UUID.randomUUID().toString(), id, sets, reps, kg, lightKg = kg, block.rest, block.essential, why = "", swaps = emptyList(),
            planned = Planned(sets, reps, kg), insteadOf = block.insteadOf ?: block.id,
        )
        return changed(words, blocks.flatMap { if (it.key != block.key) listOf(it) else listOfNotNull(it.closed(), other) }).copy(restUntil = 0)
    }

    /** One more, that the plan did not have, so that it comes at [at] in the list. The rest and the set going on stay as they are. */
    fun add(id: String, at: Int, sets: Int, reps: Int, kg: Double, rest: Int, words: String): Session {
        val extra = Block(UUID.randomUUID().toString(), id, sets, reps, kg, lightKg = kg, rest, essential = false, why = "", swaps = emptyList(), planned = Planned(sets, reps, kg))
        val after = changed(words, blocks.take(at) + extra + blocks.drop(at))
        return if (after.current?.key == current?.key) after.copy(repsNow = repsNow) else after
    }

    fun drop(gone: List<Block>, words: String) =
        changed(words, blocks.flatMap { one -> if (gone.none { it.key == one.key }) listOf(one) else listOfNotNull(one.closed()) })

    /** Leaves it for later, after the next one. */
    fun postpone(block: Block, words: String): Session {
        val others = blocks.filter { it.key != block.key }
        val at = others.indexOfFirst { !it.finished } + 1
        return changed(words, others.take(at) + block + others.drop(at)).copy(restUntil = 0)
    }

    /** Brings it to now. */
    fun first(block: Block): Session {
        val others = blocks.filter { it.key != block.key }
        val at = others.indexOfFirst { !it.finished }.let { if (it < 0) others.size else it }
        return copy(blocks = others.take(at) + block + others.drop(at), repsNow = null, restUntil = 0)
    }

    fun hurts(place: String) = if (pains.any { it.place == place }) this else changed("Dor: ${place.lowercase()}").copy(pains = pains + Pain(place, current?.id))

    /** Not a change like the others: there is no going on as if nothing happened. */
    fun stop() = copy(stopped = true, restUntil = 0)
    fun resume() = copy(stopped = false)

    /** Takes back the last change, but none of the sets done since. */
    fun undo(): Session {
        val before = past.lastOrNull() ?: return this
        val now = blocks.associateBy { it.key }
        val back = before.blocks.map { block -> now[block.key]?.let { block.copy(done = it.done) } ?: block }
        val since = blocks.filter { block -> block.done.isNotEmpty() && back.none { it.key == block.key } }.mapNotNull { it.closed() }
        return copy(
            blocks = since + back.map { if (it.done.size > it.sets) it.copy(sets = it.done.size) else it }, repsNow = null,
            changes = before.changes, pains = before.pains, past = past.dropLast(1),
        )
    }

    /** Makes everything that changed since [before] a single change, to be undone at once. */
    fun asOneSince(before: Session) =
        if (changes.size <= before.changes.size) this else copy(past = (before.past + before.copy(past = emptyList())).takeLast(MEMORY))

    /** Only what was done of it, or nothing. */
    private fun Block.closed() = if (done.isEmpty()) null else copy(sets = done.size)
    private fun trimmed() = if (current == null) copy(restUntil = 0) else this

    fun log(now: Long) = Log(
        id, workout, week, day, title, ((now - startedAt) / 60_000).toInt().coerceIn(0, 600),
        end = if (stopped) End.Stopped else if (finished) End.Done else End.Partial,
        entries = blocks.map { Entry(it.id, it.planned, it.done, it.insteadOf) },
        pains, changes.takeLast(500).map { it.take(2_000) },
    )

    companion object {
        private const val MEMORY = 12

        fun of(workout: Workout, week: Week, today: LocalDate, now: Long) = Session(
            UUID.randomUUID().toString(), workout.id, week.start, today.toString(), workout.title, now, workout.minutes,
            workout.items.map {
                Block(
                    UUID.randomUUID().toString(), it.id, it.sets, it.reps, it.kg, it.lightKg, it.rest, it.essential, it.why, it.swaps,
                    Planned(it.sets, it.reps, it.kg),
                )
            },
        )
    }
}

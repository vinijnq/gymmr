package com.gymmr.app.training

import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable

/** How much to lift, and how many times. */
@Serializable
data class Dose(val kg: Double, val reps: Int)

/**
 * Sets that the person did their own way.
 *
 * @param from what they would have been.
 * @param why the reason they gave, or null while there is none.
 */
@Serializable
data class ByHand(val from: Dose, val to: Dose, val why: String? = null)

/**
 * One exercise of the workout going on.
 *
 * @param key stays the same whatever changes about it, so that undoing finds it again.
 * @param planned what the AI had in mind before the workout.
 * @param insteadOf the exercise this one took the place of.
 * @param from what it would be without the person's own hand on the numbers, or null if that is what it is.
 * @param hands what they did their own way, the last one at the end.
 * @param asked whether they were asked why, which happens once.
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
    val from: Dose? = null,
    val hands: List<ByHand> = emptyList(),
    val asked: Boolean = false,
) {
    val finished get() = done.size >= sets
    val dose get() = Dose(kg, reps)

    /** The person's numbers, which stay for the sets to come. */
    internal fun byHand(to: Dose) = copy(kg = to.kg, reps = to.reps, from = (from ?: dose).takeIf { it != to })

    /** Somebody else's. What the person did to the other number is still their doing. */
    internal fun given(kg: Double = this.kg, reps: Int = this.reps) = copy(
        kg = kg, reps = reps,
        from = from?.let { Dose(if (kg == this.kg) it.kg else kg, if (reps == this.reps) it.reps else reps) }.takeIf { it != Dose(kg, reps) },
    )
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
 * @param repsNow only in a workout started by an older version, which kept it apart from the exercise. See [settled].
 * @param order the [Block.key] of every set done, in the order they were.
 * @param restUntil when the rest is over, in milliseconds, or 0.
 * @param changes what changed, in words, for the coach to read on Sunday.
 * @param past how it was before each change, the last one at the end.
 * @param asking the [Block.key] of the exercise that the person changed by hand and is being asked about.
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
    private val repsNow: Int? = null,
    private val order: List<String> = emptyList(),
    val restUntil: Long = 0,
    val restFor: Int = 0,
    val pains: List<Pain> = emptyList(),
    val changes: List<String> = emptyList(),
    val stopped: Boolean = false,
    private val running: Running? = null,
    private val past: List<Session> = emptyList(),
    private val asking: String? = null,
) {
    val current: Block? get() = blocks.firstOrNull { !it.finished }
    val next: Block? get() = blocks.filterNot { it.finished }.getOrNull(1)
    val totalSets get() = blocks.sumOf { it.sets }
    val doneSets get() = blocks.sumOf { it.done.size }
    val finished get() = current == null
    val canUndo get() = past.isNotEmpty()

    /** What the person changed by hand and the app would like to know the reason for. */
    val question: Block? get() = blocks.find { it.key == asking && it.hands.isNotEmpty() }

    /** Repetitions set by hand used to be apart from the exercise. */
    fun settled() = if (repsNow == null) this else (current?.let { adjust(it.kg, repsNow) } ?: this).copy(repsNow = null)

    fun find(exercise: String): Block? = blocks.find { it.id == exercise && !it.finished }

    /** When the cardio going on started, or null while it has not. */
    val since: Long? get() = running?.takeIf { it.key == current?.key }?.since

    // --- Doing it ---

    fun start(now: Long) = current?.let { copy(running = Running(it.key, now)) } ?: this
    fun cancel() = copy(running = null)

    /** @param ask whether the app may ask about it right away, if there is something to ask. See [wonder]. */
    fun complete(kg: Double, reps: Int, feel: Feel, now: Long, ask: Boolean = true): Session {
        val block = current ?: return this
        val hand = block.from?.let { ByHand(it, block.dose) }
        val news = hand != null && block.hands.none { it.from == hand.from && it.to == hand.to }
        val set = block.copy(done = block.done + DoneSet(kg, reps, feel), hands = if (news) block.hands + hand else block.hands)
        val after = with(set).copy(order = order + block.key, running = null, asking = null)
        if (after.finished) return after.copy(restUntil = 0)
        val resting = after.copy(restUntil = now + block.rest * 1000L, restFor = block.rest)
        return if (ask) resting.wonder() else resting
    }

    /** Asks why the last set was done by the person's own numbers, if it was and that was never asked. */
    fun wonder(): Session {
        val block = blocks.find { it.key == order.lastOrNull() } ?: return this
        // Whoever keeps leaving it without an answer would rather not be asked.
        val ask = block.from != null && !block.asked && block.rest > 0 && !finished && blocks.count { it.asked && it.hands.none { one -> one.why != null } } < PATIENCE
        return if (ask) with(block.copy(asked = true)).copy(asking = block.key) else this
    }

    /** Takes back the last set, wherever it was. */
    fun undoSet(): Session {
        val block = blocks.find { it.key == order.lastOrNull() } ?: return this
        // It comes first again, or the next set would go to another exercise. A question about that set was for nothing.
        return first(block.copy(done = block.done.dropLast(1), asked = block.asked && asking != block.key)).copy(order = order.dropLast(1))
    }

    fun skipRest() = copy(restUntil = 0, asking = null)
    fun moreRest(seconds: Int) = copy(restUntil = restUntil + seconds * 1000L, restFor = restFor + seconds)

    /**
     * The person's own hand on the numbers, for this set and the ones after it. Not something to undo, and undoing
     * what the coach did before leaves it alone too, unless it is the same number.
     */
    fun adjust(kg: Double, reps: Int): Session {
        val block = current ?: return this
        var load = true
        var count = true
        val before = past.reversed().map { old ->
            val was = old.blocks.find { it.key == block.key } ?: return@map old
            load = load && was.kg == block.kg
            count = count && was.reps == block.reps
            old.with(was.byHand(Dose(if (load) kg else was.kg, if (count) reps else was.reps)))
        }
        return with(block.byHand(Dose(kg, reps))).copy(past = before.reversed())
    }

    /** The reason for what the person last did by hand to the exercise with this [key]. */
    fun answered(key: String, why: String) = copy(
        blocks = blocks.map { if (it.key != key || it.hands.isEmpty()) it else it.copy(hands = it.hands.dropLast(1) + it.hands.last().copy(why = why), asked = true) },
        asking = asking.takeIf { it != key },
    )

    /** Asks nothing any more about the exercise with this [key]. */
    fun hushed(key: String? = asking) = if (asking == null || asking != key) this else copy(asking = null)

    // --- Changing it ---

    private fun with(block: Block) = copy(blocks = blocks.map { if (it.key == block.key) block else it })

    /** Keeps how it was, and says in [words] what is different now. */
    private fun changed(words: String, blocks: List<Block> = this.blocks) =
        copy(blocks = blocks, changes = changes + words, past = (past + copy(past = emptyList())).takeLast(MEMORY))

    private fun changed(words: String, block: Block) = changed(words, blocks.map { if (it.key == block.key) block else it })

    fun load(block: Block, kg: Double, words: String) = changed(words, block.given(kg = kg))
    fun reps(block: Block, reps: Int, words: String) = changed(words, block.given(reps = reps))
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
        return changed(words, blocks.take(at) + extra + blocks.drop(at))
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
        return copy(blocks = others.take(at) + block + others.drop(at), restUntil = 0, asking = null)
    }

    /** @param exercise which one made it hurt. */
    fun hurts(place: String, exercise: String? = current?.id) = if (pains.any { it.place == place }) this else changed("Dor: ${place.lowercase()}").copy(pains = pains + Pain(place, exercise))

    /** Not a change like the others: there is no going on as if nothing happened. */
    fun stop() = copy(stopped = true, restUntil = 0)
    fun resume() = copy(stopped = false)

    /** Takes back the last change, but none of the sets done since. */
    fun undo(): Session {
        val before = past.lastOrNull() ?: return this
        val now = blocks.associateBy { it.key }
        val back = before.blocks.map { block -> now[block.key]?.let { block.copy(done = it.done, hands = it.hands, asked = it.asked) } ?: block }
        val since = blocks.filter { block -> block.done.isNotEmpty() && back.none { it.key == block.key } }.mapNotNull { it.closed() }
        return copy(
            blocks = since + back.map { if (it.done.size > it.sets) it.copy(sets = it.done.size) else it },
            changes = before.changes, pains = before.pains, past = past.dropLast(1),
        )
    }

    /** Makes everything that changed since [before] a single change, to be undone at once. */
    fun asOneSince(before: Session) =
        if (changes.size <= before.changes.size) this else copy(past = (before.past + before.copy(past = emptyList())).takeLast(MEMORY))

    /** Only what was done of it, or nothing. */
    private fun Block.closed() = if (done.isEmpty()) null else copy(sets = done.size)
    private fun trimmed() = if (current == null) copy(restUntil = 0) else this

    /** What the person did their own way, in words for Sunday, as long as there is a set to show for it. */
    fun byHand(catalog: Catalog): List<String> = blocks.flatMap { block ->
        val exercise = catalog[block.id] ?: return@flatMap emptyList()
        block.hands.filter { hand -> block.done.any { it.kg == hand.to.kg && it.reps == hand.to.reps } }
            .map { "${exercise.name}: ${exercise.say(it.from)} → ${exercise.say(it.to)} (ajuste manual${it.why?.let { why -> ". Motivo: $why" }.orEmpty()})" }
    }

    fun log(now: Long, catalog: Catalog) = Log(
        id, workout, week, day, title, ((now - startedAt) / 60_000).toInt().coerceIn(0, 600),
        end = if (stopped) End.Stopped else if (finished) End.Done else End.Partial,
        entries = blocks.map { Entry(it.id, it.planned, it.done, it.insteadOf) },
        pains, (changes + byHand(catalog)).takeLast(500).map { it.take(2_000) },
    )

    companion object {
        private const val MEMORY = 12

        /** How many questions may go without an answer before there are no more of them in this workout. */
        private const val PATIENCE = 2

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

package com.gymmr.app.training

import android.util.Log as Console
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Tone
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.Ear
import com.gymmr.app.coach.Feeling
import com.gymmr.app.coach.Talk
import com.gymmr.app.coach.Voice
import com.gymmr.app.coach.silence
import com.gymmr.app.food.off
import com.gymmr.app.food.words
import java.io.IOException
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the coach has to show for itself.
 *
 * @param say its words, or null while there are none yet.
 * @param changes what is different in the workout, line by line.
 * @param undo whether that can still be taken back.
 * @param passing whether it goes away by itself, because there is nothing to do about it.
 */
class Note(val say: String?, val changes: List<String> = emptyList(), val undo: Boolean = changes.isNotEmpty(), val passing: Boolean = false)

/**
 * A reason that is one tap away.
 *
 * @param why the same for the AI to read, which does not see the question.
 */
class Reason(val label: String, val why: String = label.replaceFirstChar(Char::lowercase))

/** What people usually say when they do it like this. More than this takes words of their own. */
val ByHand.reasons: List<Reason> get() {
    val load = to.kg.compareTo(from.kg)
    val reps = to.reps.compareTo(from.reps)
    return listOfNotNull(
        if (load >= 0 && reps >= 0) Reason("Tava leve") else if (load <= 0 && reps <= 0) Reason("Tava pesado") else if (load > 0) Reason("Prefiro mais peso") else Reason("Prefiro mais repetições"),
        if (load > 0 || (load == 0 && reps > 0)) Reason("Quis testar") else Reason("Cansei hoje"),
        Reason("Não tinha esse peso", "não tinha o peso do plano").takeIf { load != 0 },
    )
}

/** Whether it got easier, which is what pain does. */
val ByHand.eased get() = to.kg < from.kg || to.reps < from.reps

/**
 * What the coach would do in the next set, after one that was easy or heavy.
 *
 * @param key the [Block.key] it is about, [sets] how many were done in the workout by then and [from] what it had.
 * @param to the same as [from] when it is fine as it is.
 */
class Hint(val key: String, val sets: Int, val from: Dose, val to: Dose, val why: String)

/** Runs the workout that is going on: what the person does, what the buttons change and what the AI changes. */
class SessionCoach(
    private val store: AthleteStore,
    override val catalog: Catalog,
    private val brain: GymBrain?,
    voice: Voice?,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : Floor {
    override val session: Session get() = checkNotNull(store.going.session)
    override val changer get() = Changer(catalog, store.gym, store.profile, store.book.logs)
    override val profile get() = store.profile
    override val book get() = store.book
    override val now get() = clock()
    override val weight get() = if (store.off == null) store.pantry.scale.words(LocalDate.now()) else null

    val talk = Talk(voice, scope, store)
    var note by mutableStateOf<Note?>(null)
        private set
    var thinking by mutableStateOf(false)
        private set
    val canTalk get() = brain != null

    private var turn: Job? = null

    // About the next set.
    private var look: Job? = null
    private var advice by mutableStateOf<Hint?>(null)
    private var lookingAt by mutableStateOf<Int?>(null)

    /** The exercises that the AI was asked about, and after which feeling. Whoever does not take what it says is left alone. */
    private val looked = mutableSetOf<Pair<String, Feel>>()

    /** What it has to say about the next set, for as long as that is still the one to come. */
    val hint: Hint? get() = advice?.takeIf { it.sets == session.doneSets && it.key == session.current?.key && it.from == session.current?.dose }

    /** Whether it is working out something for the next set. Nothing waits for it. */
    val looking get() = lookingAt == session.doneSets

    /** Everything that happened with the coach in this workout, saved as it happens, like the workout itself. */
    private var memory: List<Exchange>
        get() = store.memory.takeIf { it.session == session.id }?.exchanges.orEmpty()
        set(value) {
            store.memory = Memory(session.id, value.takeLast(KEPT))
        }

    /** The one waiting for an answer. */
    private var open: Exchange? = null

    /** Where the workout was when the coach last had something to say about it. */
    private var point: Point? = null

    /** How many changes there were when the person last asked for something. */
    private var asked = 0

    /** What the doctor's answer was before the workout was stopped, for when that was a slip of the finger. */
    private var clearance: Clearance? = null

    private fun change(session: Session) {
        store.going = Going(session)
    }

    private fun remember(event: String) {
        memory += Exchange(event = event)
    }

    /** Fills in the one waiting for an answer, wherever it is by now. */
    private fun amend(with: Exchange.() -> Exchange) {
        val old = open ?: return
        val new = old.with().takeIf { it != old } ?: return
        open = new
        memory = memory.map { if (it === old) new else it }
    }

    // --- Doing it ---

    /** @param seen whether the person has the screen in front of them. What nobody would see is not worth asking the AI for. */
    fun complete(feel: Feel, seen: Boolean = true) {
        val block = session.current ?: return
        // An easy or heavy set says something about the next one of the same. A good one says to go on like this.
        val look = seen && canTalk && !thinking && feel != Feel.Good && block.rest > 0 && block.done.size + 1 < block.sets && block.key to feel !in looked
        // One thing at a time: why it was changed can be asked after another set.
        change(session.complete(block.kg, reached(block.reps), feel, now, ask = !look))
        forget()
        if (thinking) return
        note = null
        if (look) look(block, feel)
        if (session.finished) talk.announce(listOf(if (profile[Fields.CoachTone] == Tone.Hard) "end.hard" else "end.calm"))
    }

    /** Gets something ready for the next set while the person rests. Too late, without a connection or out of place it says nothing. */
    private fun look(block: Block, feel: Feel) {
        val brain = brain ?: return
        val sets = session.doneSets
        val asked = block.key to feel
        looked += asked
        lookingAt = sets
        look = scope.launch {
            val said = try {
                withTimeoutOrNull((session.restUntil - now).coerceAtMost(LONGEST_LOOK)) { brain.next(this@SessionCoach, feel) }
            } catch (e: IOException) {
                Console.w(TAG, "Nothing about the next set: ${e.message}")
                looked -= asked
                null
            }
            if (lookingAt == sets) lookingAt = null
            // Meanwhile the workout went on, or there is something else on the screen.
            if (session.doneSets != sets || session.restUntil <= now || session.current?.dose != block.dose || thinking || note != null) return@launch
            val fits = said != null && (said.dose == block.dose || changer.dose(session, block.id, said.dose).changed)
            if (said != null && fits) advice = Hint(block.key, sets, block.dose, said.dose, said.why) else change(session.wonder())
        }
    }

    /** Does the next set the way the coach said. */
    fun take() {
        val hint = hint ?: return
        val before = session
        val outcome = changer.dose(before, before.current?.id ?: return, hint.to)
        forget()
        if (!outcome.changed) return
        change(outcome.session)
        // It was worth it, so it may come again.
        Feel.entries.forEach { looked -= hint.key to it }
        val changes = outcome.session.changes.drop(before.changes.size)
        remember("Você sugeriu pra próxima série, e ela aceitou: ${changes.joinToString("; ")}")
        note = Note(null, changes)
    }

    /** Puts away what there was to say about the next set. */
    fun forget() {
        look?.cancel()
        look = null
        lookingAt = null
        advice = null
    }

    /** Whoever leaves the treadmill early did the minutes on the clock, and not the ones that were planned. */
    private fun reached(aim: Int) = session.since?.let { ((now - it) / 60_000.0).roundToInt().coerceIn(1, aim.coerceAtLeast(1)) } ?: aim

    fun start() = change(session.start(now))
    fun cancel() = change(session.cancel())

    /** Says out loud what is new since the last time. An answer matters more, so it waits for none and talks over none. */
    fun announce(resting: Boolean, ending: Boolean) {
        val now = Point(session, resting, ending)
        val moments = announcements(session, point, now, profile[Fields.CoachTone])
        point = now
        if (!thinking) talk.announce(moments)
    }

    /** Has something at hand to say while it thinks. */
    fun prepare() {
        if (canTalk) talk.prepare(THINKING)
    }

    fun undoSet() = change(session.undoSet())
    fun skipRest() = change(session.skipRest())
    fun moreRest() = change(session.moreRest(30))
    fun adjust(kg: Double, reps: Int) = change(session.adjust(kg, reps))

    /** The exercise done another way that the app asks about, for as long as the rest lasts. */
    val question: Block? get() = session.question?.takeIf { session.restUntil > now }

    /** One tap is an answer, with or without a connection. The coach reads it the next time it has something to do. */
    fun answer(reason: Reason) {
        val block = question ?: return
        change(session.answered(block.key, reason.why))
        note = Note("Anotado. Levo em conta no resto do treino e na próxima semana.", passing = true)
    }

    fun ignore() = change(session.hushed())

    /** Something hurts. If that is the answer to the question, it is about the exercise in it. */
    fun hurts(place: Place) {
        val block = question
        if (block != null) change(session.answered(block.key, "dor: ${place.label.lowercase()}"))
        quick { hurts(it, place.label, block?.id ?: it.current?.id) }
    }

    fun first(block: Block) {
        change(session.first(block))
        note = null
    }

    /** Leaves out whatever cannot be done. */
    fun check() = change(changer.checked(session))

    // --- Changing it ---

    /** A quick button: at once, and with or without a connection. */
    fun quick(change: Changer.(Session) -> Outcome) {
        turn?.cancel()
        forget()
        val before = session.hushed()
        val outcome = changer.change(before)
        change(outcome.session)
        remember(if (outcome.changed) "Ela tocou num botão do app, e mudou no treino: ${outcome.session.changes.drop(before.changes.size).joinToString("; ")}" else "Ela tocou num botão do app, e nada mudou: ${outcome.text}")
        note = if (outcome.changed) Note(null, outcome.session.changes.drop(before.changes.size)) else Note(outcome.text)
        talk.say((if (outcome.changed) "[confident] " else "[calm] ") + aloud(outcome.text))
    }

    fun undo() {
        turn?.cancel()
        talk.quiet()
        val before = session.changes
        change(session.undo())
        before.drop(session.changes.size).takeIf { it.isNotEmpty() }?.let { remember("Ela desfez, e não vale mais: ${it.joinToString("; ")}") }
        note = Note("Voltei como tava.")
    }

    fun dismiss() {
        note = null
    }

    /** Shown the moment it happens, before there is a word about it. */
    override fun apply(outcome: Outcome) {
        change(outcome.session)
        val changes = session.changes.drop(asked)
        note = Note(null, changes)
        amend { copy(changes = changes) }
    }

    /** What the person said or wrote. */
    fun hear(text: String) {
        val words = text.trim().take(MAX_LENGTH)
        if (words.isEmpty() || thinking) return
        // Not something to wait for the AI with, or to leave to its judgement.
        if (Alarm.hears(words)) {
            memory += Exchange(words)
            return stop()
        }
        val brain = brain ?: return
        val before = session
        val asking = session.question?.key
        val question = question?.key
        val known = memory
        // Kept before there is an answer, so that it is not lost if there never is one.
        open = Exchange(words).also { memory = known + it }
        thinking = true
        forget()
        note = Note(null)
        asked = before.changes.size
        talk.fill(THINKING)
        val aloud = talk.tell()
        fun changes() = session.changes.drop(before.changes.size)
        turn = scope.launch {
            try {
                val answer = brain.turn(this@SessionCoach, words, known, aloud::say) { note = Note(it, changes()) } ?: return@launch
                note = Note(Feeling.written(answer), changes())
                amend { copy(answer = answer) }
            } catch (e: IOException) {
                Console.w(TAG, "The AI is out of reach: ${e.message}")
                // Whether it was an answer is for whoever reads it on Sunday to tell.
                session.question?.takeIf { it.key == question }?.let { change(session.answered(it.key, words.take(LONGEST_ANSWER))) }
                note = if (changes().isEmpty()) Note("${e.silence.text} Os botões aqui embaixo funcionam mesmo assim.") else Note(null, changes())
            } finally {
                aloud.end()
                thinking = false
                open = null
                store.going.session?.let { change(it.asOneSince(before).hushed(asking)) }
            }
        }
    }

    fun listen() {
        if (!thinking) talk.listen(::hear)
    }

    fun mute(muted: Boolean) {
        store.muted = muted
        if (muted) talk.quiet()
    }

    // --- Stopping ---

    /** Fixed words, because this is not the place for the AI to improvise. */
    override fun stop() {
        note = null
        if (session.stopped) return
        clearance = store.profile[Fields.Clear]
        store.profile = store.profile.with(Fields.Clear, Clearance.NeedsDoctor)
        change(session.stop())
        remember("O app parou o treino, por sinal de emergência.")
        talk.say(Feeling.calm("Para tudo e senta um pouco. ${Alarm.ADVICE}"))
    }

    /** It was a slip of the finger. */
    fun resume() {
        talk.quiet()
        store.profile = clearance?.let { store.profile.with(Fields.Clear, it) } ?: store.profile.without(Fields.Clear)
        change(session.resume())
        remember("Ela disse que tocou sem querer e tá bem, e o treino continuou.")
    }

    fun hush() = talk.hush()

    /** Android takes the microphone away from an app nobody sees. What was already said still gets its answer. */
    fun unseen() {
        if (talk.ear == Ear.Open) talk.cancel()
    }

    /** Arrows and units are for reading. */
    private fun aloud(text: String) = text.replace(Regex("""(\d\S*) → """), "de $1 pra ").replace(" → ", " vira ").replace("\u00A0kg", " quilos").replace("×", "de")

    private companion object {
        const val TAG = "SessionCoach"
        const val THINKING = "thinking"
        const val MAX_LENGTH = 200_000

        const val LONGEST_ANSWER = 300

        /** After this the next set is too close for a new load to be any help. */
        const val LONGEST_LOOK = 25_000L

        /** How much of the conversation is kept. No workout gets there. */
        const val KEPT = 200
    }
}

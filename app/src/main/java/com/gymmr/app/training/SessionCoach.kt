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

/**
 * What the coach has to show for itself.
 *
 * @param say its words, or null while there are none yet.
 * @param changes what is different in the workout, line by line.
 * @param undo whether that can still be taken back.
 */
class Note(val say: String?, val changes: List<String> = emptyList(), val undo: Boolean = changes.isNotEmpty())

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

    fun complete(feel: Feel) {
        val block = session.current ?: return
        change(session.complete(block.kg, reached(session.repsNow ?: block.reps), feel, now))
        if (thinking) return
        note = null
        if (session.finished) talk.announce(listOf(if (profile[Fields.CoachTone] == Tone.Hard) "end.hard" else "end.calm"))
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
        val before = session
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
        val known = memory
        // Kept before there is an answer, so that it is not lost if there never is one.
        open = Exchange(words).also { memory = known + it }
        thinking = true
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
                note = if (changes().isEmpty()) Note("${e.silence.text} Os botões aqui embaixo funcionam mesmo assim.") else Note(null, changes())
            } finally {
                aloud.end()
                thinking = false
                open = null
                store.going.session?.let { change(it.asOneSince(before)) }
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

        /** How much of the conversation is kept. No workout gets there. */
        const val KEPT = 200
    }
}

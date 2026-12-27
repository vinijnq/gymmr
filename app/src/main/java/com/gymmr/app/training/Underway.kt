package com.gymmr.app.training

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.notify.Notices
import com.gymmr.app.ui.Scene
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The workout going on, for as long as it goes on and not only while its screen is there. It keeps the time, says
 * when a rest is over and has the coach, so a locked phone or another app in front changes nothing.
 * [WorkoutService] is what keeps Android from putting it to sleep.
 */
class Underway private constructor(context: Context, private val store: AthleteStore, private val ai: Ai) {
    private val app = context.applicationContext
    private val id = store.going.session?.id
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val coach = SessionCoach(store, Catalog.of(app), ai.trainer?.takeIf { store.book.agreed }, ai.voice, scope) { clock() }

    /** Null once it was put away. */
    val session: Session? get() = store.going.session?.takeIf { it.id == id }

    /** What the workout is painted with, on the lock screen as in the app. */
    val scene: Scene get() = session?.scene(store.book, coach.catalog) ?: Scene.Sunset

    /** Whether the person has the workout in front of them. Then a buzz is enough, and otherwise it takes a notification. */
    var seen = false
        set(value) {
            field = value
            if (value) Notices.hush(app)
        }

    private var open = true
    private var touched = 0L

    // Without any screen nobody passes on what is written, and whoever watches the workout would never hear of it.
    private val passing = AtomicBoolean(false)
    private val writes = Snapshot.registerGlobalWriteObserver {
        if (passing.compareAndSet(false, true)) {
            scope.launch(Dispatchers.Main) {
                passing.set(false)
                Snapshot.sendApplyNotifications()
            }
        }
    }

    init {
        // Not right away, since this may be in the middle of drawing a screen.
        scope.launch(Dispatchers.Main) { snapshotFlow { session?.let(::Beat) }.collectLatest { if (it == null) close() else follow(it) } }
    }

    /** What makes a difference to the time and to the ear. A change of load is neither. */
    private data class Beat(val sets: Int, val block: String?, val rest: Long, val cardio: Long, val stopped: Boolean) {
        constructor(session: Session) : this(session.doneSets, session.current?.key, session.restUntil, session.cardioUntil, session.stopped)
    }

    private suspend fun follow(beat: Beat) {
        Notices.hush(app)
        if (beat.stopped) return
        val left = beat.rest - clock()
        if (left > 0) {
            coach.announce(resting = true, ending = left <= NEARLY_MILLIS)
            if (left > NEARLY_MILLIS) {
                delay(left - NEARLY_MILLIS)
                coach.announce(resting = true, ending = true)
            }
            delay(beat.rest - clock())
            ring()
        }
        coach.announce(resting = false, ending = false)
        if (beat.cardio > clock()) {
            delay(beat.cardio - clock())
            ring()
        }
    }

    private suspend fun ring() {
        val session = session ?: return
        if (seen || !Notices.allowed(app)) {
            // The phone is on the floor by now, so a tick would go unnoticed.
            app.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(Notices.Buzz, -1))
            return
        }
        val (title, body) = session.call(coach.catalog)
        val board = session.board(coach.catalog, clock()).copy(brief = body, kicker = title, moves = emptyList())
        val art = NoticeArt(app, scene, session.sun)
        Notices.ring(app, title, body, art.small(board.copy(title = title)), art.big(board))
        // The voice comes after the sound, and not on top of it.
        delay(RING_MILLIS)
    }

    /**
     * Does what a button of the notification says.
     *
     * @param sets how many were done when that button was drawn. A second tap on it is not about the next set.
     */
    fun move(move: Move, sets: Int) {
        val session = session ?: return
        val now = clock()
        val hasty = now - touched in 0..<HASTY_MILLIS && move != Move.More
        if (hasty || session.stopped || session.doneSets != sets || move !in session.board(coach.catalog, now).moves) return
        touched = now
        when (move) {
            Move.Easy, Move.Good, Move.Hard -> move.feel?.let(coach::complete)
            Move.Start -> coach.start()
            Move.Ready -> coach.skipRest()
            Move.More -> coach.moreRest()
            Move.Undo -> coach.undoSet()
        }
    }

    private fun close() {
        if (!open) return
        open = false
        if (current === this) current = null
        coach.hush()
        Notices.hush(app)
        writes.dispose()
        scope.cancel()
    }

    companion object {
        private const val NEARLY_MILLIS = 10_000L
        private const val RING_MILLIS = 900L

        /** The buttons change places as the workout goes on, and the finger may still be on its way. */
        private const val HASTY_MILLIS = 700L

        private var current: Underway? = null

        /** Tests have a clock that they can move. */
        internal var clock: () -> Long = System::currentTimeMillis

        /** The one for the workout in [store], which has to have one. */
        fun of(context: Context, store: AthleteStore, ai: Ai): Underway {
            current?.takeIf { it.store === store && it.ai === ai && it.id == store.going.session?.id }?.let { return it }
            current?.close()
            return Underway(context, store, ai).also { current = it }
        }

        /** The one going on, also right after Android closed the app and started it again. Null if there is none. */
        fun resume(context: Context): Underway? {
            current?.takeIf { it.app === context.applicationContext && it.session != null }?.let { return it }
            val account = SessionStore(context)
            val store = AthleteStore.shared(context, account.account?.email ?: return null)
            if (store.going.session == null) return null
            return of(context, store, Ai.connect(context.applicationContext, account))
        }

        /** Nobody is signed in any more. The workout stays saved. */
        fun leave() {
            current?.close()
        }
    }
}

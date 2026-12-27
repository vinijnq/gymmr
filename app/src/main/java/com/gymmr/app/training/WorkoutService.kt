package com.gymmr.app.training

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.PowerManager
import android.util.Log as Console
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.ServiceCompat
import androidx.core.net.toUri
import com.gymmr.app.R
import com.gymmr.app.notify.Notices
import com.gymmr.app.ui.Scene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps the phone awake enough for the workout to go on when nobody looks at it, and shows it on the lock screen.
 * There is one for as long as [Underway] has a workout, or until it was forgotten about.
 */
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val awake by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gymmr:workout").apply { setReferenceCounted(false) }
    }
    private var up = false
    private var following: Underway? = null
    private var follower: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val underway = Underway.resume(this)
        intent?.data?.let { button ->
            val move = Move.entries.find { it.name == button.host }
            val sets = button.lastPathSegment?.toIntOrNull()
            if (move != null && sets != null) underway?.move(move, sets)
        }
        val session = underway?.session?.takeUnless { it.stopped }
        // Whoever starts a service like this one is owed a notification, even if there is nothing left to show.
        val shown = show(session?.board(underway.coach.catalog, Underway.clock()) ?: Board(getString(R.string.app_name), ""), session, underway?.scene)
        if (!shown || session == null) {
            leave()
            return START_NOT_STICKY
        }
        if (following !== underway || follower?.isActive != true) {
            following = underway
            follower?.cancel()
            follower = scope.launch { follow(underway) }
        }
        // Killed for memory in the middle of a workout, it comes back by itself.
        return START_STICKY
    }

    private suspend fun follow(underway: Underway) =
        snapshotFlow { underway.session to underway.coach.thinking }.collectLatest { (session, _) ->
            if (session == null || session.stopped) return@collectLatest leave()
            val catalog = underway.coach.catalog
            val board = session.board(catalog, Underway.clock())
            val left = (board.until - Underway.clock()).coerceAtLeast(0)
            // The clock stands still in a phone that sleeps. Some more, for the coach to finish its sentence.
            awake.acquire(left + SENTENCE_MILLIS)
            show(board, session, underway.scene)
            if (left > 0) {
                delay(left)
                show(session.board(catalog, Underway.clock()), session, underway.scene)
            }
            delay(FORGOTTEN_MILLIS)
            leave()
        }

    /** @return whether Android lets it be. */
    private fun show(board: Board, session: Session?, scene: Scene?): Boolean {
        Notices.createChannels(this)
        val notification = draw(board, session, scene ?: Scene.Sunset)
        if (up) {
            getSystemService(NotificationManager::class.java).notify(ID, notification)
            return true
        }
        return try {
            ServiceCompat.startForeground(this, ID, notification, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0)
            up = true
            true
        } catch (e: IllegalStateException) {
            // It came back while the app was out of sight. The workout is saved, and opening it starts this again.
            Console.w(TAG, "Not now", e)
            false
        } catch (e: SecurityException) {
            Console.w(TAG, "Not allowed", e)
            false
        }
    }

    /**
     * The words go in twice: in our own layout, and the plain way for a watch, which does not show layouts.
     *
     * Android 16 can put the countdown of a notification next to the clock, but only of one without a layout of its own.
     */
    private fun draw(board: Board, session: Session?, scene: Scene): Notification {
        val timed = board.until > 0
        val presses = board.moves.associateWith { press(it, session?.doneSets ?: 0) }
        val art = NoticeArt(this, scene, session?.sun ?: 0f)
        return Notification.Builder(this, Notices.WORKOUT)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(board.title)
            .setContentText(board.text)
            .setCustomContentView(art.small(board))
            .setCustomBigContentView(art.big(board, presses))
            // Android paints its own frame in this color too, which it only does for a service like this one.
            .setColorized(true)
            .setColor(art.ground)
            .setContentIntent(Notices.open(this))
            .setCategory(Notification.CATEGORY_WORKOUT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .apply {
                if (timed) setWhen(board.until)
                if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .extend(Notification.WearableExtender().addActions(presses.map { (move, press) -> Notification.Action.Builder(null as Icon?, move.label, press).build() }))
            .build()
    }

    /** The number of sets makes it another button after every set, see [Underway.move]. */
    private fun press(move: Move, sets: Int): PendingIntent = PendingIntent.getForegroundService(
        this, 0, Intent(this, WorkoutService::class.java).setData("gymmr://${move.name}/$sets".toUri()), PendingIntent.FLAG_IMMUTABLE,
    )

    /** From light to dark in the middle of a workout, or to bigger letters. */
    override fun onConfigurationChanged(config: Configuration) {
        val underway = following ?: return
        val session = underway.session?.takeUnless { it.stopped } ?: return
        if (up) show(session.board(underway.coach.catalog, Underway.clock()), session, underway.scene)
    }

    private fun leave() {
        up = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WorkoutService"
        internal const val ID = 7

        /** For the coach to say what there is to say after the last thing that happened. */
        private const val SENTENCE_MILLIS = 30_000L

        /** Nobody rests this long. The workout stays saved, and only stops asking for attention. */
        private const val FORGOTTEN_MILLIS = 90 * 60_000L

        /** Only while the app is in sight. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, WorkoutService::class.java))
            } catch (e: IllegalStateException) {
                Console.w(TAG, "Out of sight already", e)
            }
        }

        /** Whoever signs out takes their workout off this phone's lock screen. */
        fun stop(context: Context) {
            Underway.leave()
            context.stopService(Intent(context, WorkoutService::class.java))
        }
    }
}

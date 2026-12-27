package com.gymmr.app.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import com.gymmr.app.MainActivity
import com.gymmr.app.R

object Notices {
    const val TRAINING = "training"
    const val WEIGHT = "weight"

    /** Stays for as long as a workout goes on, see [com.gymmr.app.training.WorkoutService]. */
    const val WORKOUT = "workout"

    /** The end of a rest, which is worth a sound over whatever else is playing. */
    const val REST = "rest"

    /** The server names this channel in what it pushes, see `server/src/push.ts`. */
    const val PUSH = "push"

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Whether a push would show, which also depends on what somebody turned off in Android's settings. */
    fun showsPush(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return allowed(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(PUSH)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Android drops notifications for a channel that does not exist, and creating one again does nothing. */
    fun createChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(TRAINING, "Lembrete de treino", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(WEIGHT, "Lembrete de se pesar", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(PUSH, "Avisos", NotificationManager.IMPORTANCE_DEFAULT),
                // Changes with every set, so it makes no sound, but it still belongs among what matters on a locked phone.
                NotificationChannel(WORKOUT, "Treino rodando", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                },
                NotificationChannel(REST, "Fim do descanso", NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = Buzz
                },
            ),
        )
    }

    fun show(context: Context, channel: String, title: String, body: String) {
        if (!allowed(context)) return
        createChannels(context)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(channel.hashCode(), notification)
    }

    /** The app the way it was left, instead of another one on top of it. */
    fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Says that the rest is over to somebody who is not looking at the workout. [small] and [big] are how it looks. */
    fun ring(context: Context, title: String, body: String, small: RemoteViews, big: RemoteViews) {
        createChannels(context)
        val notification = Notification.Builder(context, REST)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open(context))
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(RING_MILLIS)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(REST.hashCode(), notification)
    }

    fun hush(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(REST.hashCode())

    /** Two short ones, to be felt through a pocket. */
    val Buzz = longArrayOf(0, 220, 140, 220)
    private const val RING_MILLIS = 60_000L
}

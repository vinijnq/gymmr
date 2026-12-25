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
import com.gymmr.app.MainActivity
import com.gymmr.app.R

object Notices {
    const val TRAINING = "training"
    const val WEIGHT = "weight"

    /** The server names this channel in what it pushes, see `server/src/push.ts`. */
    const val PUSH = "push"

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Android drops notifications for a channel that does not exist, and creating one again does nothing. */
    fun createChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(TRAINING, "Lembrete de treino", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(WEIGHT, "Lembrete de se pesar", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(PUSH, "Avisos", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun show(context: Context, channel: String, title: String, body: String) {
        if (!allowed(context)) return
        createChannels(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_mark)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(channel.hashCode(), notification)
    }
}

package com.gymmr.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Shows the reminder when its alarm goes off, and sets alarms again after anything that drops them. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == REMIND) {
            Notices.show(context, Notices.TRAINING, "Hora do treino", "Hoje é dia. Bora?")
        }
        // Also covers a restart, an update of the app and a change of clock or time zone.
        Reminders.schedule(context)
    }

    companion object {
        const val REMIND = "com.gymmr.app.REMIND"
    }
}

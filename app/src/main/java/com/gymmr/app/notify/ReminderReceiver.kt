package com.gymmr.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** Shows the reminder when its alarm goes off, and sets alarms again after anything that drops them. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.entries.find { it.action == intent.action }?.let {
            if (it.dueToday(context, LocalDate.now())) Notices.show(context, it.channel, it.title, it.body)
        }
        // Also covers a restart, an update of the app and a change of clock or time zone.
        Reminders.scheduleAll(context)
    }

    companion object {
        const val REMIND = "com.gymmr.app.REMIND"
    }
}

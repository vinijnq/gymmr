package com.gymmr.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.TimeOfDay
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * When the phone says it is time to train. It lives on the phone alone, so it works without a server.
 *
 * @param minutes the time of day, in minutes after midnight.
 */
data class Reminder(val on: Boolean, val days: Set<DayOfWeek>, val minutes: Int) {
    val time: LocalTime get() = LocalTime.of(minutes / 60, minutes % 60)

    /** The first time after [now] that it goes off, or null if it never does. */
    fun next(now: ZonedDateTime): ZonedDateTime? = if (!on) null else (0L..7L)
        .map { now.toLocalDate().plusDays(it).atTime(time).atZone(now.zone) }
        .firstOrNull { it.dayOfWeek in days && it.isAfter(now) }

    companion object {
        /** What the onboarding already knows: the days that work, at the usual time of day. */
        fun suggested(profile: Profile) = Reminder(
            on = false,
            days = profile[Fields.Days].orEmpty().withIndex()
                .filter { it.value == Availability.Yes }.map { DayOfWeek.of(it.index + 1) }.toSet(),
            minutes = 60 * when (profile[Fields.Time]) {
                TimeOfDay.EarlyMorning -> 6
                TimeOfDay.Morning -> 9
                TimeOfDay.Midday -> 12
                TimeOfDay.Afternoon -> 16
                TimeOfDay.Night -> 19
                TimeOfDay.Varies, null -> 18
            },
        )
    }
}

/** Keeps the reminder and the one alarm that stands for its next time. */
object Reminders {
    private fun prefs(context: Context) = context.getSharedPreferences("reminder", Context.MODE_PRIVATE)

    fun saved(context: Context): Reminder? = prefs(context).takeIf { it.contains("minutes") }?.let { prefs ->
        Reminder(
            on = prefs.getBoolean("on", false),
            days = prefs.getStringSet("days", null).orEmpty().map(DayOfWeek::valueOf).toSet(),
            minutes = prefs.getInt("minutes", 0),
        )
    }

    fun save(context: Context, reminder: Reminder) {
        prefs(context).edit {
            putBoolean("on", reminder.on)
            putStringSet("days", reminder.days.map { it.name }.toSet())
            putInt("minutes", reminder.minutes)
        }
        schedule(context)
    }

    fun clear(context: Context) {
        prefs(context).edit { clear() }
        schedule(context)
    }

    /**
     * Sets the alarm for the next time, replacing the one before. It may run a few minutes late, which
     * spares asking for permission to set exact alarms.
     */
    fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = saved(context)?.next(now)
        if (next == null) alarms.cancel(pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }
}

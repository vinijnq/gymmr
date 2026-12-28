package com.gymmr.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.training.Book
import java.time.LocalDate
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.TimeOfDay
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * When the phone says it is time for something. It lives on the phone alone, so it works without a server.
 *
 * @param minutes the time of day, in minutes after midnight.
 */
data class Reminder(val on: Boolean, val days: Set<DayOfWeek>, val minutes: Int) {
    val time: LocalTime get() = LocalTime.of(minutes / 60, minutes % 60)

    /** The first time after [now] that it goes off, or null if it never does. */
    fun next(now: ZonedDateTime): ZonedDateTime? = if (!on) null else (0L..7L)
        .map { now.toLocalDate().plusDays(it).atTime(time).atZone(now.zone) }
        .firstOrNull { it.dayOfWeek in days && it.isAfter(now) }

    fun nextTraining(now: ZonedDateTime, book: Book): ZonedDateTime? {
        if (!on) return null
        return book.trainingDates(now.toLocalDate())
            .map { it.atTime(time).atZone(now.zone) }
            .filter { it.isAfter(now) }
            .minOrNull()
    }

    companion object {
        /** Three times a week shows a trend in two weeks, and mornings are when a scale is most alike. */
        val WeighIn = Reminder(on = false, days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), minutes = 7 * 60)

        fun suggested(profile: Profile) = Reminder(
            on = false,
            days = emptySet(),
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

// The newest plan wins when a replacement overlaps an older one.
internal fun Book.trainingDates(from: LocalDate): Sequence<LocalDate> =
    months.asSequence().flatMap { it.calendar }
        .distinctBy { it.start }
        .flatMap { week ->
            val start = LocalDate.parse(week.start)
            week.workouts.map { start.plusDays(it.day.toLong()) }
        }
        .filter { it >= from }

private fun trainingBook(context: Context): Book =
    SessionStore(context).account?.let { AthleteStore.shared(context, it.email).book } ?: Book()

/** Keeps each reminder and the one alarm that stands for its next time. */
enum class Reminders(private val file: String, val channel: String, val title: String, val body: String) {
    Training("reminder", Notices.TRAINING, "Hora do treino", "Confira os exercícios de hoje."),
    Weight("reminder-weight", Notices.WEIGHT, "Hora de se pesar", "Para comparar as pesagens, tente manter o mesmo horário e as mesmas condições.");

    /** The first one had the action to itself before there were others. */
    val action = if (ordinal == 0) ReminderReceiver.REMIND else "${ReminderReceiver.REMIND}.$name"

    private fun prefs(context: Context) = context.getSharedPreferences(file, Context.MODE_PRIVATE)

    fun saved(context: Context): Reminder? = prefs(context).takeIf { it.contains("minutes") }?.let { prefs ->
        Reminder(
            on = prefs.getBoolean("on", false),
            days = if (this == Training) emptySet() else prefs.getStringSet("days", null).orEmpty().map(DayOfWeek::valueOf).toSet(),
            minutes = prefs.getInt("minutes", 0),
        )
    }

    fun save(context: Context, reminder: Reminder) {
        prefs(context).edit {
            putBoolean("on", reminder.on)
            if (this@Reminders == Training) remove("days") else putStringSet("days", reminder.days.map { it.name }.toSet())
            putInt("minutes", reminder.minutes)
        }
        schedule(context)
    }

    fun dueToday(context: Context, day: LocalDate): Boolean =
        saved(context)?.on == true && (this != Training || day in trainingBook(context).trainingDates(day))

    fun clear(context: Context) {
        prefs(context).edit { clear() }
        schedule(context)
    }

    /**
     * Sets the alarm for the next time after [now], replacing the one before. It may run a few minutes late,
     * which spares asking for permission to set exact alarms.
     */
    fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, ordinal,
            Intent(context, ReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = saved(context)?.takeIf { it.on }?.let {
            if (this == Training) it.nextTraining(now, trainingBook(context)) else it.next(now)
        }
        if (next == null) alarms.cancel(pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }

    companion object {
        fun scheduleAll(context: Context) = entries.forEach { it.schedule(context) }
        fun clearAll(context: Context) = entries.forEach { it.clear(context) }
    }
}

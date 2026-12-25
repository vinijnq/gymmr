package com.gymmr.app

import com.gymmr.app.notify.Reminder
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTest {
    // A Friday.
    private val now = ZonedDateTime.of(2026, 12, 25, 19, 0, 0, 0, ZoneId.of("America/Sao_Paulo"))
    private val reminder = Reminder(on = true, days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), minutes = 19 * 60 + 30)

    @Test
    fun laterTheSameDay() = assertEquals(now.plusMinutes(30), reminder.next(now))

    @Test
    fun theNextDayOnTheList() = assertEquals(now.plusDays(3).withHour(19).withMinute(30), reminder.next(now.plusHours(1)))

    @Test
    fun aWeekLaterWhenItIsTheOnlyDay() = assertEquals(
        now.plusDays(7).withMinute(30),
        reminder.copy(days = setOf(DayOfWeek.FRIDAY)).next(now.withMinute(30)),
    )

    @Test
    fun neverWhenOffOrWithoutDays() {
        assertNull(reminder.copy(on = false).next(now))
        assertNull(reminder.copy(days = emptySet()).next(now))
    }
}

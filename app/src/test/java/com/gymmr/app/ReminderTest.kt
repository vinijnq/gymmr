package com.gymmr.app

import com.gymmr.app.notify.Reminder
import com.gymmr.app.training.Book
import com.gymmr.app.training.Month
import com.gymmr.app.training.Week
import com.gymmr.app.training.Workout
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

    private fun week(number: Int, start: String, day: Int) =
        Week(number, start, "", workouts = listOf(Workout("a", day, "", "", 30, emptyList())))

    private val plan = Month(
        "a", 1, "2026-12-28", "", "",
        weeks = listOf(week(1, "2026-12-28", 1), week(2, "2027-01-04", 6)),
        adaptation = week(0, "2026-12-21", 4),
    )
    private val book = Book(months = listOf(plan))

    @Test
    fun followsAdaptationThenTuesdayThenSundayAcrossAnElevenDayGap() {
        assertEquals(now.withMinute(30), reminder.nextTraining(now, book))
        val tuesday = now.plusDays(4).withMinute(30)
        assertEquals(tuesday, reminder.nextTraining(now.withMinute(30), book))
        val sunday = tuesday.plusDays(12)
        assertEquals(sunday, reminder.nextTraining(tuesday, book))
        assertNull(reminder.nextTraining(sunday, book))
    }

    @Test
    fun noTrainingAlarmWithoutPlanOrWhenDisabled() {
        assertNull(reminder.nextTraining(now, Book()))
        assertNull(reminder.copy(on = false).nextTraining(now, book))
    }

    @Test
    fun replacementOverridesOldDays() {
        val replacement = plan.copy(adaptation = week(0, "2026-12-21", 5))
        assertEquals(now.plusDays(1).withMinute(30), reminder.nextTraining(now, Book(months = listOf(replacement, plan))))
    }
}

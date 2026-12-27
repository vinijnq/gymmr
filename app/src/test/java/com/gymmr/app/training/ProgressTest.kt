package com.gymmr.app.training

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the history of an exercise says about it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProgressTest {
    private val catalog = Catalog.of(RuntimeEnvironment.getApplication())
    private val all = Sample.history().progress(catalog)
    private fun of(id: String) = all.first { it.exercise.id == id }

    @Test
    fun theLoadGoesUpMonthByMonth() {
        val bench = of("bench-press")
        assertEquals(17, bench.marks.size)
        assertEquals(listOf(64.0, 64.0, 14.0), listOf(bench.now, bench.top, bench.change))
        assertEquals(YearMonth.of(2025, 11), bench.months.first().month)
        assertNull(bench.months.first().change)
        assertEquals("Each next to the one before", 12.0, bench.months.sumOf { it.change ?: 0.0 }, 0.0)
        assertEquals("bench-press", all.star()!!.exercise.id)
    }

    @Test
    fun aLightDayIsNotAStepBack() {
        val light = Sample.history().let { it.copy(logs = it.logs.dropLast(2)) }.progress(catalog).first { it.exercise.id == "bench-press" }
        assertEquals(54.0, light.last.best, 0.0)
        assertEquals(62.0, light.now, 0.0)
    }

    @Test
    fun notEverythingHasKilos() {
        assertEquals(Measure.Reps to 18.0, of("push-up").let { it.measure to it.top })
        assertEquals("+8×", of("push-up").let { it.measure.change(it.change!!) })
        assertEquals(Measure.Minutes to "igual", of("stationary-bike").let { it.measure to it.measure.change(it.change!!) })
        assertNull("Once is nothing to compare with", of("squat").change)
        assertEquals(1, of("squat").marks.size)
    }

    @Test
    fun nothingDoneIsNothingToShow() = assertTrue(Book().progress(catalog).isEmpty())
}

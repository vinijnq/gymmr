package com.gymmr.app.food

import com.gymmr.app.athlete.Eating
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Pregnancy
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Reason
import com.gymmr.app.athlete.Sex
import com.gymmr.app.training.Sample
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightsTest {
    private val today = Sample.Day
    private val weights = Weights(Sample.weighIns())

    /** The numbers are what `weightNow` in `server/src/weight.ts` says about the same days. */
    @Test
    fun thePhoneAndTheServerDoTheSameSums() {
        val trend = weights.trend(today)!!
        assertEquals(TREND, trend.perWeek, 1e-9)
        assertEquals(MARGIN, trend.margin, 1e-9)
        assertEquals(78.2, weights.now(today)!!, 0.05)
        assertTrue(trend.moving)
        assertEquals("−0,5\u00A0kg por semana", trend.say())
    }

    @Test
    fun aFewDaysSayNothingYet() {
        assertNull(Weights(Sample.weighIns().takeLast(3)).trend(today))
        assertNull("Four, but all in the same week", Weights((0L..3L).map { WeighIn(today.minusDays(it).toString(), 80.0 - it) }).trend(today))
        assertNull(Weights(emptyList()).now(today))
        assertNull(Weights(emptyList()).words(today))
    }

    @Test
    fun waterIsNotATrend() {
        val steady = Weights((0L..9L).map { WeighIn(today.minusDays(it * 3).toString(), if (it % 2 == 0L) 80.5 else 79.7) })
        assertFalse(steady.trend(today)!!.moving)
        assertEquals("Peso parado", steady.trend(today)!!.say())
    }

    @Test
    fun theCoachGetsTheWeekAndTheTrend() = assertEquals("Peso (média da semana): 78,2\u00A0kg, ${"%.2f".format(java.util.Locale.US, TREND)} kg por semana, margem 0,2", weights.words(today))

    private companion object {
        const val TREND = -0.518630668257757
        const val MARGIN = 0.20316009030277674
    }
}

class PantryTest {
    private val monday: LocalDate = LocalDate.of(2026, 3, 9)
    private val tuesday = monday.plusDays(1)

    @Test
    fun oneADayAndTheLastOneCounts() {
        val pantry = Pantry().weigh(monday, 80.0).weigh(tuesday, 79.5).weigh(monday, 80.4)
        assertEquals(listOf(80.4, 79.5), pantry.weights.map { it.kg })
        assertEquals(mapOf("2026-03-09" to 80.4, "2026-03-10" to 79.5), pantry.unsent)
        assertEquals(listOf(79.5), pantry.weigh(monday, null).weights.map { it.kg })
    }

    @Test
    fun whatChangedHereWinsOverWhatTheServerStillHas() {
        val kept = KeptFood(weights = listOf(WeighIn("2026-03-09", 81.0), WeighIn("2026-03-01", 82.0)), meals = Sample.pantry().meals, full = setOf("2026-03-08"))
        val pantry = Sample.pantry().copy(weights = emptyList()).weigh(monday, null).weigh(tuesday, 79.0).drop(Sample.pantry().meals[0]).close(monday, true).close(monday.minusDays(1), false)
        val both = pantry.with(kept)
        assertEquals(listOf("2026-03-01" to 82.0, "2026-03-10" to 79.0), both.weights.map { it.day to it.kg })
        assertEquals(listOf("r2"), both.meals.map { it.id })
        assertEquals(setOf("2026-03-09"), both.full)
    }

    @Test
    fun whatChangedWhileItWasBeingSentStillWaits() {
        val sending = Pantry().weigh(monday, 80.0).weigh(tuesday, 79.0).close(monday, true)
        val now = sending.weigh(tuesday, 79.2).close(monday, false)
        val left = now.without(sending)
        assertEquals(mapOf("2026-03-10" to 79.2), left.unsent)
        assertEquals(mapOf("2026-03-09" to false), left.closing)
        assertFalse(sending.without(sending).waiting)
    }

    @Test
    fun numbersTurnedOffHereStayOffUntilTheServerKnows() {
        val off = Pantry(agreed = true).turn(false)
        assertEquals(Reason.Asked.id, off.with(KeptFood()).off?.reason)
        val on = Pantry(agreed = true, off = Off(Reason.Asked.id)).turn(true)
        assertNull(on.with(KeptFood(off = Off(Reason.Asked.id))).off)
        assertNull("New answers about health take the place of the old reason", Pantry(off = Off(Reason.Illness.id)).answered().with(KeptFood(off = Off(Reason.Illness.id))).off)
        assertEquals("But not of a wish", Reason.Asked.id, Pantry(off = Off(Reason.Asked.id)).answered().with(KeptFood(off = Off(Reason.Asked.id))).off?.reason)
    }

    @Test
    fun theProfileKnowsWhoIsBetterOffWithoutNumbers() {
        val grown = Profile().with(Fields.Age, 30.0)
        assertNull(grown.withoutNumbers)
        assertEquals(Reason.Minor, grown.with(Fields.Age, 17.0).withoutNumbers)
        assertEquals(Reason.Pregnancy, grown.with(Fields.Pregnant, Pregnancy.Breastfeeding).withoutNumbers)
        assertEquals(Reason.Eating, grown.with(Fields.EatingField, Eating.Disorder).withoutNumbers)
        assertNull(grown.with(Fields.EatingField, Eating.Guilt).withoutNumbers)
        assertFalse(grown.with(Fields.SexField, Sex.Male).healthTold)
    }
}

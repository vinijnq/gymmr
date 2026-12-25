package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HunchTest {
    @Test
    fun anUnexplainedPainComesFirst() {
        val hurt = Profile().with(Fields.Injuries, listOf("Joelho direito, dói no treino")).with(Fields.Paused, 6.0)
        assertEquals("Tu marcou joelho direito. Em que movimento dói mais?", plan(hurt).first().opener)

        val explained = hurt.with(Fields.Injuries, listOf("Joelho direito, dói no treino", "Joelho direito, dói descendo escada"))
        assertEquals(listOf(Fields.QuitBefore, Fields.WhyNow), plan(explained).first().fields)
    }

    @Test
    fun answersThatPullApartAreNoticed() {
        val torn = Profile().with(Fields.Priority, listOf(Muscle.Quads)).with(Fields.Hates, listOf("Agachamento livre"))
        assertTrue("agachamento livre" in plan(torn).first().opener)
        assertFalse("rosca" in plan(torn.with(Fields.Hates, listOf("Rosca com halter"))).first().opener)
    }

    /** Whatever the screens left behind, everything open is in the plan, once. */
    @Test
    fun thePlanHasEverythingThatIsOpenAndNothingTwice() {
        val people = People.map { it.screens } + Profile() + Profile().with(Fields.Goals, listOf(Goal.GainMuscle))
        for (profile in people) for (later in listOf(false, true)) {
            val fields = plan(profile, later = later).flatMap { it.fields }
            assertEquals(fields.distinct(), fields)
            assertEquals(profile.missing(later).toSet(), fields.toSet())
        }
    }

    /** Ten open fields used to be ten questions. */
    @Test
    fun whatGoesTogetherIsAskedTogether() {
        People.forEach { assertTrue(it.id, plan(it.screens).size <= 7) }
        assertTrue(plan(Person.screens(months = 0.0)).size <= 4)
    }

    @Test
    fun whatWasNotUnderstoodIsAskedOnceMoreByItself() {
        val profile = Person.screens()
        val first = plan(profile).first { it.fields.size == 2 }
        val again = plan(profile, asked = first.fields.map { it.id }.toSet())
        assertEquals(first.fields.toSet(), again.filter { it.again }.flatMap { it.fields }.toSet())
        assertTrue(again.take(2).all { it.again && it.fields.size == 1 && it.opener != first.opener })
    }

    @Test
    fun questionsThatMakeNoSenseAreNotAsked() {
        val beginner = plan(Person.screens(months = 0.0)).flatMap { it.fields }
        listOf(Fields.Worked, Fields.PastSplit, Fields.Loves, Fields.CurrentLifts, Fields.Paused, Fields.Clear).forEach { assertFalse(it.id, it in beginner) }
        val healthy = Person.screens(goals = listOf(Goal.FeelGood)).without(Fields.TargetWeight).askAgain()
        assertFalse(Fields.TargetWeight in healthy.missing())
    }
}

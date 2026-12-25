package com.gymmr.app.onboarding

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AimTest {
    private fun person(goal: Goal, kg: Double, cm: Double, age: Double = 30.0) =
        Profile().with(Fields.Goals, listOf(goal)).with(Fields.Weight, kg).with(Fields.Height, cm).with(Fields.Age, age)

    @Test
    fun theWayDownStopsAtAHealthyWeight() {
        val profile = person(Goal.LoseFat, 70.0, 170.0)
        val aim = Aim.of(profile)!!
        assertTrue(profile.healthyWeight(aim.range.start))
        assertTrue(aim.start in aim.range)
        // 70 to 64 kg at about half a kilo a week.
        assertEquals(3, aim.months(64.0))
        assertNull(Aim.of(person(Goal.LoseFat, 54.0, 170.0)))
    }

    @Test
    fun onlyWhoItHelpsIsAsked() {
        assertTrue(Stage.Target.fits(person(Goal.GainMuscle, 70.0, 170.0), hasAi = true))
        assertFalse(Stage.Target.fits(person(Goal.FeelGood, 70.0, 170.0), hasAi = true))
        assertFalse(Stage.Target.fits(person(Goal.LoseFat, 90.0, 170.0, age = 16.0), hasAi = true))
        assertFalse(Stage.Strength.fits(Profile().with(Fields.Experience, 0.0), hasAi = true))
        assertFalse(Stage.Chat.fits(Profile(), hasAi = false))
    }
}

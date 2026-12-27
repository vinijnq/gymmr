package com.gymmr.app.athlete

import com.gymmr.app.onboarding.eats
import java.time.YearMonth
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private fun json(text: String) = Json.parseToJsonElement(text)
    private fun <T : Any> Field<T>.read(text: String) = kind.read(json(text))

    @Test
    fun answersOutOfRangeOrOfAnotherTypeAreRefused() {
        assertEquals(28.0, Fields.Age.read("28"))
        assertNull(Fields.Age.read("7"))
        assertNull(Fields.Age.read("\"28\""))
        assertEquals(82.5, Fields.Weight.read("82.4"))
        assertNull(Fields.Goals.read("""["LoseFat", "Fly"]"""))
        assertNull(Fields.Goals.read("""["LoseFat", "GainMuscle", "GetStronger"]"""))
        assertNull(Fields.Days.read("""["Yes", "No"]"""))
        assertNull(Fields.CurrentLifts.read("""[{"exercise": "Squat", "kg": 9000, "reps": 5}]"""))
        assertNull(Fields.CurrentLifts.read("""[{"exercise": "Squat"}]"""))
    }

    @Test
    fun anEmptyListMeansThereIsNone() {
        val profile = Profile().with(Fields.Injuries, emptyList())
        assertTrue(profile.has(Fields.Injuries))
        assertEquals("Nenhuma", profile.say(Fields.Injuries))
    }

    @Test
    fun fiveMusclesCanComeFirstAndNotSix() {
        val five = """["Chest", "Back", "Quads", "Abs", "Glutes"]"""
        assertEquals(5, Fields.Priority.read(five)?.size)
        assertNull(Fields.Priority.read(five.replace("]", """, "Biceps"]""")))
    }

    @Test
    fun whoeverEatsEverythingIsNotAskedWhatTheyDoNotEat() {
        val everything = Profile().eats(emptyList(), null)
        assertEquals("Come de tudo", everything.say(Fields.WillNotEat))
        // Tapped before the screen kept both, and then said in the chat about allergies alone.
        assertFalse(Fields.WillNotEat in Profile().with(Fields.Allergies, emptyList()).missing())
        assertTrue(Fields.WillNotEat in Profile().learn(Fields.Allergies, json("[]"), sure = true)!!.missing())

        // Changing their mind opens it again, and nothing the chat wrote down is lost on the way.
        assertTrue(Fields.WillNotEat in everything.eats(listOf("Lactose"), null).missing())
        assertEquals(listOf("Jiló"), Profile().eats(emptyList(), listOf("Jiló"))[Fields.WillNotEat])
        assertEquals(listOf("Jiló"), Profile().eats(listOf("Lactose"), listOf("Jiló"))[Fields.WillNotEat])
    }

    @Test
    fun deadlinesAreInTheFuture() {
        val deadline = Deadline { YearMonth.of(2027, 1) }
        assertEquals(YearMonth.of(2027, 6), deadline.read(json("\"2027-06\"")))
        assertNull(deadline.read(json("\"2026-12\"")))
        assertNull(deadline.read(json("\"junho\"")))
        assertEquals("Até junho de 2027", deadline.say(YearMonth.of(2027, 6)))
    }

    @Test
    fun aGuessNeverReplacesWhatThePersonSaid() {
        val profile = Profile().with(Fields.Sleep, 7.0)
        assertNull(profile.learn(Fields.Sleep, json("5"), sure = false))
        assertEquals(5.0, profile.learn(Fields.Sleep, json("5"), sure = true)?.get(Fields.Sleep))
    }

    /** "It worked to train at lunch" is not "I train at lunch now". */
    @Test
    fun whatIsSettledOnlyChangesWhenItIsTakenBack() {
        val profile = Profile().with(Fields.Time, TimeOfDay.Night).with(Fields.Goals, listOf(Goal.GetStronger)).with(Fields.Loves, listOf("Supino"))
        assertTrue("replaces" in (profile.take(Fields.Time, json("\"Midday\""), sure = true) as Learning.Refused).why)
        assertEquals(TimeOfDay.Midday, (profile.take(Fields.Time, json("\"Midday\""), sure = true, replace = true) as Learning.Kept).profile[Fields.Time])
        val both = (profile.take(Fields.Goals, json("""["GainMuscle"]"""), sure = true) as Learning.Kept).profile
        assertEquals(listOf(Goal.GetStronger, Goal.GainMuscle), both[Fields.Goals])
        assertTrue(both.take(Fields.Goals, json("""["FeelGood"]"""), sure = true) is Learning.Refused)
        assertTrue(profile.take(Fields.Loves, json("[]"), sure = true) is Learning.Refused)
        assertEquals(Learning.Known, profile.take(Fields.Loves, json("""["supino"]"""), sure = true))
    }

    @Test
    fun aGuessStaysAGuessUntilConfirmed() {
        val guessed = Profile().learn(Fields.Minutes, json("70"), sure = false)!!
        assertFalse(guessed.sure(Fields.Minutes))
        assertTrue(guessed.confirm(Fields.Minutes).sure(Fields.Minutes))
    }

    @Test
    fun anUnhealthyTargetIsNotTakenDown() {
        val profile = Profile().with(Fields.Height, 168.0)
        assertNull(profile.learn(Fields.TargetWeight, json("45"), sure = true))
        assertTrue(profile.take(Fields.TargetWeight, json("45"), sure = true) is Learning.Unhealthy)
        assertNotNull(profile.learn(Fields.TargetWeight, json("60"), sure = true))
    }

    @Test
    fun onlyQuestionsThatMakeSenseAreMissing() {
        val beginner = Profile().with(Fields.Experience, 0.0)
        assertFalse(Fields.CurrentLifts in beginner.missing())
        assertFalse(Fields.Clear in beginner.missing())
        assertTrue(Fields.Clear in beginner.with(Fields.Injuries, listOf("Joelho")).missing())
    }

    /** Not knowing is only an answer where there is nothing else to say. */
    @Test
    fun aSkippedQuestionIsStillOpen() {
        assertTrue(Fields.Sleep in Profile().skip(Fields.Sleep).missing())
        listOf(Fields.Priority, Fields.CurrentLifts, Fields.TargetDate).forEach { assertFalse(it.id, it in Profile().skip(it).missing()) }
        assertTrue(Fields.Work in Profile().missing() && Fields.FoodBudget in Profile().missing())
        assertFalse(Profile().complete)
    }

    @Test
    fun whatIsStoredComesBackTheSame() {
        val profile = Profile()
            .with(Fields.CurrentLifts, listOf(Lift(BigLift.BenchPress, 62.5, 8)))
            .with(Fields.Days, List(7) { if (it == 6) Availability.No else Availability.Yes })
            .skip(Fields.Sports)
        assertEquals(profile, Json.decodeFromString(Profile.serializer(), Json.encodeToString(Profile.serializer(), profile)))
        assertEquals("Supino reto 62,5\u00A0kg × 8", profile.say(Fields.CurrentLifts))
    }

    @Test
    fun durationsReadLikeSpeech() {
        assertEquals(listOf("1 mês", "8 meses", "1 ano", "2 anos e 3 meses"), listOf(1, 8, 12, 27).map(::months))
    }

    @Test
    fun everyFieldHasItsOwnId() = assertEquals(Fields.All.size, Fields.All.map { it.id }.toSet().size)
}

package com.gymmr.app.training

import com.gymmr.app.athlete.Fields
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Has
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What may change in a workout, how it is taken back, and what never may. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SessionTest {
    private val catalog = Catalog.of(RuntimeEnvironment.getApplication())
    private val changer = Changer(catalog, Sample.Gym, Sample.Athlete, emptyList())
    private val legs = Sample.session()
    private val push = Sample.session(workout = 0)

    private fun Session.did(times: Int = 1, feel: Feel = Feel.Good) = (1..times).fold(this) { now, _ -> now.complete(now.current!!.kg, now.current!!.reps, feel, 1_000) }

    @Serializable
    private class Case(val injuries: List<String>, val avoids: List<String>, val surgeries: List<String>, val refused: List<String>)

    @Test
    fun whatHurtsRulesOutTheSameExercisesAsOnTheServer() {
        val cases = Json.decodeFromString<List<Case>>(File("../server/test/limits.json").readText())
        assertTrue(cases.size > 5)
        cases.forEach { case ->
            val profile = Sample.Athlete.with(Fields.Injuries, case.injuries).with(Fields.Avoids, case.avoids).with(Fields.Surgeries, case.surgeries)
            val limits = catalog.limits(profile)
            assertEquals(case.injuries.toString(), case.refused, catalog.exercises.filter { catalog.refusal(it, Sample.Gym, limits) != null }.map { it.id })
        }
    }

    @Test
    fun aSetIsMarkedAndTheNextExerciseFollows() {
        val one = legs.did()
        assertEquals(1, one.current!!.done.size)
        assertEquals(1_000 + 150_000, one.restUntil)
        val two = legs.did(4)
        assertEquals("leg-press", two.current!!.id)
        assertTrue("There is a rest between exercises too", two.restUntil > 0)
        assertEquals("squat", two.undoSet().current!!.id)
        assertEquals(3, two.undoSet().current!!.done.size)
        val all = legs.did(legs.totalSets)
        assertTrue(all.finished)
        assertEquals(0, all.restUntil)
        assertEquals(End.Done, all.log(5_000, catalog).end)
        assertEquals(legs.totalSets, all.log(5_000, catalog).entries.sumOf { it.sets.size })
    }

    @Test
    fun whatIsSetByHandStaysForTheSetsToCome() {
        val after = legs.adjust(82.0, 6).did()
        assertEquals(Dose(82.0, 6), after.current!!.dose)
        assertEquals(Dose(82.0, 6), after.did().current!!.dose)
        assertEquals("Undoing the set leaves what it was going to be", Dose(82.0, 6), after.undoSet().current!!.dose)
        assertEquals("Coming back to it later too", Dose(82.0, 6), after.first(after.find("leg-curl")!!).find("squat")!!.dose)
        val log = after.log(0, catalog)
        assertEquals(Planned(4, 8, 80.0), log.entries.first().planned)
        assertEquals(listOf("Agachamento livre: 8 com 80\u00A0kg → 6 com 82\u00A0kg (ajuste manual)"), log.changes)
        assertEquals("The other exercises are as they were", legs.blocks.drop(1), after.blocks.drop(1))
    }

    @Test
    fun theScreenSaysWhatThePlanWasForAsLongAsItIsSomethingElse() {
        fun Session.plan() = catalog[current!!.id]!!.planned(current!!)
        assertNull(legs.plan())
        assertEquals("80\u00A0kg", legs.adjust(82.0, 8).plan())
        assertEquals("8 repetições", legs.adjust(80.0, 9).plan())
        assertEquals("8 com 80\u00A0kg", legs.adjust(82.0, 9).plan())
        assertNull("Back on it", legs.adjust(82.0, 9).adjust(80.0, 8).plan())
        assertEquals("Whoever changed it", "80\u00A0kg", changer.easier(legs).session.plan())
        assertNull("Another exercise has a plan of its own", changer.busy(push).session.plan())
    }

    @Test
    fun theCoachAndTheHandDoNotUndoEachOther() {
        val lighter = changer.easier(legs.adjust(80.0, 10)).session
        assertEquals("A lighter load keeps the repetitions", Dose(70.0, 10), lighter.current!!.dose)
        assertEquals(Dose(80.0, 10), lighter.undo().current!!.dose)
        assertEquals("And so does undoing it after them", Dose(80.0, 12), changer.easier(legs).session.adjust(70.0, 12).undo().current!!.dose)
        assertEquals("What it changed itself does go back", Dose(80.0, 8), changer.easier(legs).session.adjust(72.0, 8).undo().current!!.dose)
        assertEquals(6, changer.fewer(legs).session.current!!.reps)
        assertEquals("Fewer than there are now", 9, changer.fewer(legs.adjust(80.0, 11)).session.current!!.reps)
        // Where the numbers come from is what the hand found there, and not what it once was.
        assertEquals(listOf(ByHand(Dose(70.0, 8), Dose(70.0, 10))), lighter.did().current!!.hands)
        assertNull("The coach put it where the hand had it", changer.load(legs.adjust(82.0, 8), "squat", 80.0).session.current!!.from)
        assertEquals("The load of the other one was made for what the plan asked", 8, changer.busy(push.adjust(62.0, 15)).session.current!!.reps)
    }

    @Test
    fun whyIsAskedOnceForEachExerciseAndOnlyOfAHand() {
        fun Session.change() = adjust(current!!.kg, current!!.reps + 1).did()
        assertNull("Nothing was changed", legs.did().question)
        assertNull("The coach knows why", changer.easier(legs).session.did().question)
        assertNull("Nothing came of it", legs.adjust(82.0, 8).adjust(80.0, 8).did().question)
        assertNull("Not before the set is done", legs.adjust(82.0, 8).question)

        val asked = legs.change()
        assertEquals("squat", asked.question!!.id)
        assertNull("Not again for the next set", asked.did().question)
        assertNull("Nor for another change", asked.change().question)
        assertEquals(2, asked.change().find("squat")!!.hands.size)
        assertNull(asked.skipRest().question)
        assertNull(asked.hushed().question)
        assertEquals("A set taken back takes the question with it, and not for good", "squat", asked.undoSet().also { assertNull(it.question) }.did().question!!.id)

        val answered = asked.answered(asked.question!!.key, "tava leve")
        assertNull(answered.question)
        assertEquals("tava leve", answered.did(4).blocks.first { it.id == "squat" }.hands.single().why)
        assertEquals("Agachamento livre: 8 com 80\u00A0kg → 9 com 80\u00A0kg (ajuste manual. Motivo: tava leve)", answered.log(0, catalog).changes.single())
        assertEquals("tava leve", changer.easier(asked).session.answered(asked.question!!.key, "tava leve").undo().current!!.hands.single().why)

        fun Session.other(id: String) = first(find(id)!!).change()
        val twice = asked.other("leg-press")
        assertEquals("leg-press", twice.question!!.id)
        assertNull("Two without an answer are enough", twice.other("leg-curl").question)
        assertEquals("leg-curl", twice.answered(twice.question!!.key, "quis testar").other("leg-curl").question!!.id)
        assertNull("There is no rest after the last one", (1..legs.totalSets).fold(legs) { now, _ -> now.change() }.question)
    }

    @Test
    fun whatWasTakenBackIsNotForSunday() {
        val slip = legs.adjust(82.0, 8).did().undoSet().adjust(80.0, 8).did()
        assertEquals(emptyList<String>(), slip.log(0, catalog).changes)
    }

    @Test
    fun aWorkoutLeftByAnOlderVersionOpensWithItsNumbers() {
        val old = Json.encodeToString(legs.did()).replace("\"day\":", "\"repsNow\":11,\"day\":")
        val opened = Json.decodeFromString<Session>(old).settled()
        assertEquals(Dose(80.0, 11), opened.current!!.dose)
        assertEquals(legs.did().adjust(80.0, 11), opened)
        assertTrue("Only once", opened.settled() === opened)
    }

    @Test
    fun undoingAChangeKeepsTheSetsDoneSince() {
        val lighter = changer.easier(legs.did()).session
        assertEquals(70.0, lighter.current!!.kg, 0.0)
        assertEquals(80.0, lighter.current!!.done.single().kg, 0.0)
        val back = lighter.did().undo()
        assertEquals(80.0, back.current!!.kg, 0.0)
        assertEquals(listOf(80.0, 70.0), back.current!!.done.map { it.kg })
        assertEquals(emptyList<String>(), back.changes)
        assertFalse(back.canUndo)
    }

    @Test
    fun aSwapKeepsWhatWasDoneAndCanBeTakenBack() {
        val swapped = changer.busy(legs.did(2)).session
        // The plan's other option for squats is the leg press, which is already in the workout: so it waits.
        assertEquals("leg-press", swapped.current!!.id)
        assertEquals(listOf("leg-press", "squat"), swapped.blocks.take(2).map { it.id })
        assertEquals(2, swapped.blocks[1].done.size)

        val other = changer.busy(push.did(1)).session
        assertEquals("db-bench-press", other.current!!.id)
        assertEquals(24.0, other.current!!.kg, 0.0)
        assertEquals(3, other.current!!.sets)
        assertEquals("bench-press", other.current!!.insteadOf)
        assertEquals(push.totalSets, other.totalSets)
        val back = other.did().undo()
        assertEquals("bench-press", back.current!!.id)
        assertEquals("What was lifted stays on the record", 2, back.doneSets)
    }

    @Test
    fun littleTimeTakesOutWhatMattersLeast() {
        val short = changer.hurry(push).session
        assertEquals(listOf("bench-press", "incline-db-press", "tricep-pushdown"), short.blocks.map { it.id })
        val shorter = changer.hurry(short)
        assertTrue(shorter.changed)
        assertEquals(short.totalSets - 3, shorter.session.totalSets)
        assertEquals("One button, one undo", short.blocks, shorter.session.undo().blocks)
    }

    @Test
    fun cardioCountsMinutesFromStartToEnd() {
        val pull = Sample.session(workout = 1)
        val ride = pull.first(pull.find("stationary-bike")!!)
        val bike = catalog["stationary-bike"]!!
        assertEquals(listOf("9\u00A0min", "9\u00A0min", "Cardio"), listOf(bike.count(9), bike.say(1, 9, 0.0), bike.say(0.0)))
        assertEquals(60 + 9 * 60, changer.secondsLeft(ride.current!!))
        assertNull(ride.since)
        assertEquals(5_000L, ride.start(5_000).since)
        assertNull("Another exercise has not started", ride.start(5_000).first(ride.find("barbell-row")!!).since)
        assertNull(ride.start(5_000).cancel().since)
        val done = ride.start(5_000).complete(0.0, 9, Feel.Good, 600_000)
        assertNull(done.since)
        assertEquals(listOf(9), done.blocks.first { it.id == "stationary-bike" }.done.map { it.reps })

        assertEquals("elliptical-trainer", changer.busy(ride).session.current!!.id)
        assertEquals(9, changer.busy(ride).session.current!!.reps)
        assertTrue("What could take its place is other cardio first", changer.allowed(ride).take(3).all { it.cardio })
        assertEquals(4, changer.fewer(ride).session.current!!.reps)
        assertFalse(changer.easier(ride).changed)
        assertFalse(changer.reps(ride, "stationary-bike", 90).changed)
        assertEquals(5, changer.shorten(ride, mapOf("stationary-bike" to 5), 90).session.current!!.reps)
        assertEquals("One is the set it has", 9, changer.shorten(ride, mapOf("stationary-bike" to 1, "barbell-curl" to 0), 90).session.current!!.reps)
        assertNull(changer.shorten(ride, mapOf("stationary-bike" to 0), 90).session.find("stationary-bike"))
        val cut = changer.fit(pull, mapOf("lat-pulldown" to 10, "barbell-row" to 6, "stationary-bike" to 4, "barbell-curl" to 0), 60).session
        assertEquals(listOf(4, 4, 1), cut.blocks.map { it.sets })
        assertEquals("Minutes of cardio come with the one it takes to get on", 3, cut.blocks.last().reps)
        assertTrue(changer.minutesLeft(cut) in 18..21)
        assertEquals("What one cannot use goes to the others", listOf(4, 4), changer.fit(pull, mapOf("barbell-row" to 2, "lat-pulldown" to 18, "barbell-curl" to 0, "stationary-bike" to 0), 90).session.blocks.map { it.sets })
        assertEquals("It is the first thing to go", listOf("lat-pulldown", "barbell-row"), changer.hurry(pull).session.blocks.map { it.id })
    }

    @Test
    fun whoHasToLeaveEarlyGetsAShorterWorkoutAndNeverALongerOne() {
        assertEquals(4 * (8 * 4 + 150) + 60, changer.secondsLeft(legs.current!!))
        val started = legs.did()
        val cut = changer.shorten(started, mapOf("squat" to 2, "leg-press" to 8, "leg-curl" to 0), 75).session
        assertEquals(2, cut.find("squat")!!.sets)
        assertEquals("More was not what was asked for", legs.find("leg-press")!!.sets, cut.find("leg-press")!!.sets)
        assertNull(cut.find("leg-curl"))
        assertTrue(cut.blocks.filterNot { it.finished }.all { it.rest == 75 })
        assertTrue(changer.minutesLeft(cut) < changer.minutesLeft(started))
        assertEquals("What is done stays", 1, changer.shorten(started, mapOf("squat" to 0), 150).session.blocks.first { it.id == "squat" }.done.size)
        assertFalse(changer.shorten(legs, mapOf("squat" to 6, "nope" to 1), 300).changed)
        assertFalse(changer.shorten(legs, legs.blocks.associate { it.id to 0 }, 60).changed)
    }

    @Test
    fun painTakesOutEverythingThatForcesThePlace() {
        val after = changer.hurts(legs, "Joelho")
        assertTrue(after.session.pains.single().place == "Joelho")
        assertTrue(after.session.blocks.none { (catalog[it.id]!!.stress["Knee"] ?: 0) >= 2 })
        assertTrue(after.session.changes.isNotEmpty())
        assertEquals("Nothing is up for a swap that hurts too", emptyList<String>(), changer.allowed(after.session).filter { (it.stress["Knee"] ?: 0) >= 2 }.map { it.id })
        assertEquals(legs.blocks, after.session.undo().blocks)
        assertEquals(emptyList<Pain>(), after.session.undo().pains)
    }

    @Test
    fun onlyWhatExistsAndCanBeDoneGetsIn() {
        fun no(outcome: Outcome) = assertFalse(outcome.text, outcome.changed).also { assertEquals(legs, outcome.session) }
        no(changer.swap(legs, "squat", "moon-walk", 3, 10, 20.0))
        no(changer.swap(legs, "squat", "leg-press", 3, 10, 20.0))
        no(changer.swap(legs, "bench-press", "leg-extension", 3, 10, 20.0))
        no(changer.load(legs, "squat", 300.0))
        no(changer.load(legs, "squat", -1.0))
        no(changer.reps(legs, "squat", 0))
        no(changer.sets(legs, "squat", 40))
        no(changer.rest(legs, 5))
        val poor = Changer(catalog, Sample.Gym.with(Equipment.LegExtension, Has.No), Sample.Athlete, emptyList())
        assertFalse("The weight of a bar does not go to each hand", changer.swap(push, "bench-press", "db-bench-press", 3, 10, 62.0).changed)
        assertTrue(changer.swap(push, "bench-press", "db-bench-press", 3, 10, 24.0).changed)
        no(poor.swap(legs, "squat", "leg-extension", 3, 10, 20.0))
        assertTrue(changer.swap(legs, "squat", "leg-extension", 3, 10, 20.0).changed)
    }

    @Test
    fun oneMoreExerciseJoinsWithoutTakingAnyOut() {
        fun Session.ids() = blocks.map { it.id }
        val pull = Sample.session(workout = 1).did()
        val last = changer.add(pull, "hammer-curl", Turn.Last, 3, 12, 10.0)
        assertTrue(last.text, last.changed)
        assertEquals("Cardio still closes it", listOf("lat-pulldown", "barbell-row", "barbell-curl", "hammer-curl", "stationary-bike"), last.session.ids())
        assertEquals("Incluí Rosca martelo, 3 × 12 com 10\u00A0kg", last.text)
        assertEquals("The rest going on is left alone", pull.restUntil, last.session.restUntil)
        assertEquals(90, last.session.find("hammer-curl")!!.rest)
        assertEquals(pull, last.session.undo())
        assertEquals("hammer-curl", changer.add(pull, "hammer-curl", Turn.Now, 3, 12, 10.0).session.current!!.id)
        assertEquals("hammer-curl", changer.add(pull, "hammer-curl", Turn.Next, 3, 12, 10.0).session.next!!.id)
        val walk = changer.add(pull, "walking", Turn.Last, 4, 10, 0.0).session.blocks.last()
        assertEquals(listOf("walking", 1, 0), listOf(walk.id, walk.sets, walk.rest))

        val over = pull.did(pull.totalSets - 1)
        assertTrue(over.finished)
        val again = changer.add(over, "hammer-curl", Turn.Last, 2, 12, 10.0).session
        assertEquals("A workout that was over goes on", "hammer-curl", again.current!!.id)
        val log = again.did().log(0, catalog)
        assertEquals("One of two sets", End.Partial, log.end)
        assertEquals(Entry("hammer-curl", Planned(2, 12, 10.0), listOf(DoneSet(10.0, 12, Feel.Good))), log.entries.last())
        assertTrue("For Sunday", log.changes.single().startsWith("Incluí"))
        assertEquals("What was lifted stays", over.doneSets + 1, again.did().undo().doneSets)
    }

    @Test
    fun oneMoreHasTheSameLimitsAsEverythingElse() {
        fun no(outcome: Outcome) = assertFalse(outcome.text, outcome.changed)
        no(changer.add(push, "moon-walk", Turn.Last, 3, 10, 20.0))
        no(changer.add(push, "bench-press", Turn.Last, 3, 10, 20.0))
        no(changer.add(push, "lateral-raise", null, 3, 10, 8.0))
        no(changer.add(push, "lateral-raise", Turn.Last, 30, 10, 8.0))
        no(changer.add(push, "lateral-raise", Turn.Last, 3, 10, 0.0))
        no(changer.add(push, "lateral-raise", Turn.Last, 3, 10, 60.0))
        no(Changer(catalog, Sample.Gym.with(Equipment.Dumbbells, Has.No), Sample.Athlete, emptyList()).add(push, "lateral-raise", Turn.Last, 3, 10, 8.0))
        no(changer.add(push.hurts("Ombro"), "lateral-raise", Turn.Last, 3, 10, 8.0))
        no(Changer(catalog, Sample.Gym, Sample.Athlete, Sample.history().logs).add(legs.copy(blocks = legs.blocks.drop(1)), "bench-press", Turn.Last, 3, 8, 90.0))
        assertTrue(changer.add(push, "lateral-raise", Turn.Last, 3, 10, 8.0).changed)
    }

    @Test
    fun aGymThatChangedIsNoticedAtTheStart() {
        val gym = Sample.Gym.with(Equipment.SquatRack, Has.No)
        val checked = Changer(catalog, gym, Sample.Athlete, emptyList()).checked(push)
        assertEquals("db-bench-press", checked.current!!.id)
        assertEquals(push.blocks.drop(1), checked.blocks.drop(1))
    }

    @Test
    fun anExerciseThatIsNoLongerThereIsLeftOut() {
        assertTrue(Sample.month().weeks.flatMap { it.workouts }.flatMap { it.items }.all { item -> catalog[item.id] != null && item.swaps.all { catalog[it.id] != null } })
        val strange = legs.copy(blocks = legs.blocks.mapIndexed { index, block -> if (index == 0) block.copy(id = "gone", swaps = emptyList()) else block })
        assertEquals("leg-press", changer.checked(strange).current!!.id)
    }

    @Test
    fun anOldPainFadesAndARecentOneCounts() {
        fun log(day: String) = push.log(0, catalog).copy(day = day, pains = listOf(Pain("Joelho")))
        fun allowed(day: String) = Changer(catalog, Sample.Gym, Sample.Athlete, listOf(log(day))).allowed(push).any { it.id == "squat" }
        assertFalse(allowed(Sample.Day.minusDays(3).toString()))
        assertTrue(allowed(Sample.Day.minusDays(30).toString()))
    }

    @Test
    fun itIsAllThereAfterTheAppIsKilled() {
        val busy = changer.fewer(changer.busy(push.did(2)).session).session.did()
        val back = Json.decodeFromString<Session>(Json.encodeToString(busy))
        assertEquals(busy, back)
        assertEquals(busy.undo(), back.undo())
        assertNotEquals(busy, back.undo())
    }

    @Test
    fun practiceBelongsToWeekZeroAndNeverCountsAsMissedOrAsWeekOne() {
        val plan = Sample.month()
        val start = LocalDate.parse(plan.start)
        val first = plan.weeks.first()
        val practice = first.workouts.last().copy(id = "practice", day = 5)
        val zero = Week(0, start.minusWeeks(1).toString(), "Adaptação e medidas", workouts = listOf(practice))
        val month = plan.copy(number = 1, adaptation = zero)
        val book = Book(months = listOf(month))
        val saturday = Today.of(book, start.minusDays(2))!!
        assertTrue(saturday.isToday(5))
        assertEquals(practice, saturday.workout)
        val sunday = Today.of(book, start.minusDays(1))!!
        assertFalse(sunday.missed(practice))
        assertNull(sunday.workout)
        val log = Session.of(practice, saturday.week, saturday.day, 0).did().log(1000, catalog)
        assertEquals(zero.start, log.week)
        val monday = Today.of(book.with(log), start)!!
        assertEquals(first, monday.week)
        assertEquals(first.workouts.first(), monday.workout)
        assertNull(monday.done(first.workouts.last()))
        assertEquals(4, month.weekOf(start.plusDays(27))!!.number)
        assertTrue(month.over(start.plusDays(28)))
    }

    @Test
    fun theDayPicksTheWorkout() {
        val book = Sample.book()
        fun on(day: Long) = Today.of(book, monday(Sample.Day).plusDays(day))!!
        assertEquals("Perna completa", on(2).workout!!.title)
        assertEquals("Rest days look ahead", 4, on(3).workout!!.day)
        val sunday = monday(Sample.Day).plusDays(6)
        assertEquals("And back once nothing is ahead", "w2-0", Today.of(book.copy(logs = emptyList()), sunday)!!.workout!!.id)
        assertTrue(Today.of(book, Sample.Day.plusWeeks(8))!!.over)
        assertFalse(Today.of(book.copy(months = book.months.take(1)), Sample.Day.minusWeeks(3))!!.started)
        assertNull(Today.of(Book(), Sample.Day))
    }
}

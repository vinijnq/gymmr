package com.gymmr.app.coach

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Change
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.training.WorkoutMove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeekCoachTest {
    private val context = RuntimeEnvironment.getApplication()
    private val store = AthleteStore(context, "ana")
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val server = MockWebServer()
    private val day = Sample.Day.minusDays(1)
    private lateinit var coach: WeekCoach

    @Before
    fun start() {
        server.start()
        val door = object : Door {
            override val url = server.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }
        val trainer = Trainer(store, TrainingServer(door), Sprites(context.cacheDir, null), scope)
        coach = WeekCoach(store, trainer, AiApi(door), Catalog.of(context))
        store.noticed = NOTICE
        store.conversation = Conversation(accepted = true, finished = true)
        store.book = Sample.book(day)
        store.gym = Sample.Gym
        store.profile = Sample.Athlete.with(Fields.Loves, listOf("Cardio", "Supino"))
    }

    @After
    fun stop() {
        scope.cancel()
        server.close()
    }

    private fun decision(scope: String, moves: String = "[]", urgent: Boolean = false, cardio: String = "abs") {
        val args = """{"urgent":$urgent,"moves":$moves,"cardio":"$cardio","scope":"$scope","day":1,"likes":[],"dislikes":[],"answer":"Promessa sem conferir"}"""
        val event = """{"choices":[{"delta":{"tool_calls":[{"id":"1","function":{"name":"orientar","arguments":${JsonPrimitive(args)}}}]}}]}"""
        server.enqueue(MockResponse.Builder().body("data: $event\n\ndata: [DONE]\n\n").build())
    }

    @Test
    fun missedWorkoutsAreAskedAboutOnceAndNotDuringAWorkout() {
        val history = CoachHistory()
        val book = Sample.book().copy(logs = emptyList())
        assertEquals(history, history.checkIn(Sample.book(), Sample.Day, null))
        assertEquals(history, history.checkIn(store.book, Sample.Day, "w2-1"))
        val asked = history.checkIn(book, Sample.Day, null)
        assertTrue(asked.lines.single().text.contains("Costas e bíceps"))
        assertEquals(asked, asked.checkIn(book, Sample.Day, null))
        assertTrue(history.checkIn(book, day.minusDays(1), null).lines.single().text.contains("Peito e tríceps leve"))
        store.coachHistory = asked
        assertEquals(asked, AthleteStore(context, "ana").coachHistory)
        assertEquals(history, AthleteStore(context, "bia").coachHistory)
        store.eraseEverything()
        assertEquals(history, AthleteStore(context, "ana").coachHistory)
    }

    @Test
    fun lastingChoiceUpdatesTheSharedProfileAndInstallsTheServerMonth() = runBlocking {
        val month = store.book.months.first()
        val week = month.weeks[1]
        val workouts = week.workouts.map { one ->
            if (one.day != 1) one else one.copy(day = 3, items = one.items.dropLast(1) + one.items.last().copy(id = "crunches"))
        }
        val changed = month.copy(weeks = month.weeks.map { if (it == week) week.copy(workouts = workouts) else it })
        decision("always", """[{"from":1,"to":3}]""")
        server.enqueue(MockResponse.Builder().body("{}").build())
        server.enqueue(MockResponse.Builder().body(Json.encodeToString(changed)).build())
        val result = coach.answer("Prefiro abdômen a cardio. Passa o treino de hoje pra quinta.", day)
        assertFalse(result.text.contains("Promessa"))
        assertTrue(result.text.contains("quinta"))
        assertTrue(result.text.contains("Guardei"))
        assertEquals("/v1/chat/completions", server.takeRequest().url.encodedPath)
        val profile = server.takeRequest()
        assertEquals("/v1/training/athlete", profile.url.encodedPath)
        assertTrue(profile.body!!.utf8().contains("Abdômen"))
        val request = server.takeRequest()
        assertEquals("/v1/training/week", request.url.encodedPath)
        assertEquals(Change(month.id, week.start, listOf(WorkoutMove("w2-1", 1, 3)), "abs", "month"), Json.decodeFromString<Change>(request.body!!.utf8()))
        val reopened = AthleteStore(context, "ana")
        assertEquals(changed, reopened.book.months.first())
        assertEquals(listOf("Cardio"), reopened.profile[Fields.Hates])
        assertEquals(listOf("Abdômen", "Supino"), reopened.profile[Fields.Loves])
        assertTrue(reopened.conversation.finished)
    }

    @Test
    fun aOneOffRequestCannotOverwritePreferencesOrAnnounceARejectedChange() = runBlocking {
        val before = store.profile
        val month = store.book.months.first()
        decision("day")
        server.enqueue(MockResponse.Builder().body("{}").build())
        server.enqueue(MockResponse.Builder().code(409).body("""{"error":"abs_restricted"}""").build())
        val result = coach.answer("Só hoje, troca o cardio por abdômen", day)
        assertEquals(before, store.profile)
        assertEquals(month, store.book.months.first())
        assertTrue(result.text.contains("seguro"))
        assertFalse(result.text.contains("Promessa"))
        repeat(2) { server.takeRequest() }
        assertEquals("w2-1", Json.decodeFromString<Change>(server.takeRequest().body!!.utf8()).workout)
    }

    @Test
    fun followUpIncludesTheCheckInAndPreferencesWithoutAPlanWrite() = runBlocking {
        val text = "Precisei trabalhar até tarde"
        store.book = Sample.book(day)
        store.coachHistory = CoachHistory().checkIn(store.book, Sample.Day, null).add(Line(Speaker.Athlete, text))
        decision("week", cardio = "keep")
        coach.answer(text, Sample.Day)
        val request = server.takeRequest().body!!.utf8()
        assertTrue(request.contains("Costas e bíceps de ontem"))
        assertTrue(request.contains("Supino"))
        assertTrue(request.contains(text))
        assertFalse(request.contains(store.profile.id))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun urgentSignsStopAllChanges() = runBlocking {
        assertEquals(Speaker.Care, coach.answer("dor no peito", day).speaker)
        assertEquals(0, server.requestCount)
        decision("always", urgent = true)
        assertEquals(Speaker.Care, coach.answer("passei mal", day).speaker)
        assertFalse(store.profile.has(Fields.Hates))
        assertEquals(1, server.requestCount)
    }
}

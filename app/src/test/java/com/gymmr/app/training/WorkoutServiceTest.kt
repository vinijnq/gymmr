package com.gymmr.app.training

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import com.gymmr.app.R
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Voice
import com.gymmr.app.notify.Notices
import com.gymmr.app.ui.Scene
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A workout with the phone locked: what is shown, what is heard and what a button does. There is no screen anywhere here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutServiceTest {
    private class Ears : Voice {
        val heard = mutableListOf<String>()
        override suspend fun say(text: String, voice: CoachVoice) { heard += text }
        override suspend fun cue(moment: String, voice: CoachVoice, ready: Boolean) { heard += moment }
        override suspend fun prepare(moment: String, voice: CoachVoice) = Unit
        override suspend fun listen(onOver: () -> Unit): String = awaitCancellation()
        override fun stop() = Unit
        override fun forget() = Unit
    }

    private val app = RuntimeEnvironment.getApplication()
    private val notices = app.getSystemService(NotificationManager::class.java)
    private val voice = Ears()
    private val store by lazy { AthleteStore.shared(app, "rafa@example.com") }
    private val controller = Robolectric.buildService(WorkoutService::class.java)
    private val service: Service get() = controller.get()
    private val start = System.currentTimeMillis() - SystemClock.uptimeMillis()

    @Before
    fun setUp() {
        Underway.clock = { start + SystemClock.uptimeMillis() }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        SessionStore(app).signIn(Account("Rafa", "rafa@example.com"))
        store.profile = Sample.Athlete
        store.gym = Sample.Gym
        store.going = Going(Sample.session(now = Underway.clock()))
    }

    @After
    fun tearDown() {
        Underway.leave()
        Underway.clock = System::currentTimeMillis
    }

    private fun pass(seconds: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)

    /** The coach's part, which a screen would have made. */
    private fun withVoice() = Underway.of(app, store, Ai(voice = voice))

    private fun begin() {
        controller.create()
        service.onStartCommand(Intent(app, WorkoutService::class.java), 0, 1)
        pass()
    }

    private val shown: Notification? get() = shadowOf(notices).getNotification(WorkoutService.ID)
    private val rung: Notification? get() = shadowOf(notices).getNotification(Notices.REST.hashCode())
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    
    /** The notification the way somebody finds it on the lock screen, opened. */
    private val Notification.open: View get() = bigContentView.apply(app, FrameLayout(app))
    private fun presses(view: View): List<TextOrPicture> = when {
        view.id == R.id.notice_press -> listOf(TextOrPicture(view, (view as? TextView)?.text?.toString() ?: view.contentDescription.toString()))
        view is ViewGroup -> (0 until view.childCount).flatMap { presses(view.getChildAt(it)) }
        else -> emptyList()
    }
    private class TextOrPicture(val view: View, val label: String)
    private val Notification.buttons get() = presses(open).map { it.label }
    
    /** What a tap on it sends, which can be sent again. */
    private fun button(label: String): Intent {
        assertTrue(presses(shown!!.open).first { it.label == label }.view.performClick())
        return shadowOf(app).nextStartedService
    }
    private fun press(intent: Intent) {
        service.onStartCommand(intent, 0, 2)
        pass()
    }
    private val now get() = store.going.session!!

    @Test
    fun aSetIsDoneAndTheRestIsOverWithoutAScreen() {
        withVoice()
        begin()
        assertEquals("Agachamento livre", shown!!.title)
        assertEquals("Série 1 de 4, 8 repetições com 80\u00A0kg. Fez? Toca como foi.", shown!!.text)
        assertEquals(listOf("Fácil", "Na medida", "Pesado"), shown!!.buttons)
        pass(1)
        press(button("Pesado"))
        assertEquals(DoneSet(80.0, 8, Feel.Hard), now.blocks.first().done.single())
        assertEquals("Descanso", shown!!.title)
        assertEquals("Depois: Agachamento livre, série 2 de 4, 8 repetições com 80\u00A0kg.", shown!!.text)
        assertEquals(now.restUntil, shown!!.`when`)
        val clock = shown!!.open.findViewById<Chronometer>(R.id.notice_clock)
        assertTrue(clock.isCountDown)
        assertEquals(150_000L, clock.base - SystemClock.elapsedRealtime())
        assertEquals(listOf("Já descansei", "+30 s", "Desfazer"), shown!!.buttons)
        assertNull(rung)

        voice.heard.clear()
        pass(149)
        assertEquals(listOf("rest.ten"), voice.heard)
        assertNull("Not a second early", rung)
        pass(2)
        assertEquals("Bora, série 2 de 4", rung!!.title)
        assertEquals("Agachamento livre", shown!!.title)
        assertEquals(listOf("rest.ten", "rest.over.calm", "set:2"), voice.heard)
        press(button("Na medida"))
        assertNull("It is over once the set is done", rung)
        assertEquals(2, now.doneSets)
    }

    /** A watch does not show layouts of others, so it gets the same buttons its own way. */
    @Test
    fun aWatchGetsTheWordsAndTheButtonsToo() {
        withVoice()
        begin()
        val actions = Notification.WearableExtender(shown!!).actions
        assertEquals(shown!!.buttons, actions.map { it.title.toString() })
        assertEquals("gymmr://Easy/0", shadowOf(actions.first().actionIntent).savedIntent.dataString)
        assertNull("The phone would show them twice", shown!!.actions)
    }

    @Test
    fun aTapTooManyDoesNotMarkTheNextSet() {
        withVoice()
        begin()
        pass(1)
        val good = button("Na medida")
        press(good)
        press(good)
        assertEquals(1, now.doneSets)
        pass(1)
        press(button("Já descansei"))
        press(button("Fácil"))
        assertEquals("The finger was still on the button before", 1, now.doneSets)
        pass(1)
        press(good)
        assertEquals("From a set ago", 1, now.doneSets)
        press(button("Fácil"))
        assertEquals(2, now.doneSets)
        pass(1)
        press(button("Desfazer"))
        assertEquals(1, now.doneSets)
    }

    @Test
    fun inFrontOfTheWorkoutThereIsNoSecondNotice() {
        withVoice().seen = true
        begin()
        pass(1)
        press(button("Fácil"))
        pass(151)
        assertNull(rung)
        assertEquals("Agachamento livre", shown!!.title)
    }

    @Test
    fun moreRestIsMoreRest() {
        withVoice()
        begin()
        pass(1)
        press(button("Fácil"))
        press(button("+30 s"))
        pass(170)
        assertNull(rung)
        pass(12)
        assertNotNull(rung)
    }

    @Test
    fun cardioHasItsOwnClock() {
        val pull = Sample.session(workout = 1, now = Underway.clock())
        store.going = Going(pull.first(pull.find("stationary-bike")!!))
        withVoice()
        begin()
        assertEquals(listOf("Começar"), shown!!.buttons)
        pass(1)
        press(button("Começar"))
        assertEquals(now.cardioUntil, shown!!.`when`)
        assertEquals(listOf("Fácil", "Na medida", "Pesado"), shown!!.buttons)
        pass(9 * 60 + 1)
        assertEquals("Deu o tempo", rung!!.title)
        assertEquals("Deu o tempo. Toca como foi.", shown!!.text)
        press(button("Na medida"))
        assertEquals(9, now.blocks.first { it.id == "stationary-bike" }.done.single().reps)
    }

    @Test
    fun itGoesDarkWithThePhone() {
        withVoice()
        begin()
        val light = shown!!.color
        RuntimeEnvironment.setQualifiers("+night")
        service.onConfigurationChanged(service.resources.configuration)
        assertEquals(Scene.Sunset.front.toInt(), shown!!.color)
        assertFalse(light == shown!!.color)
    }

    /** Android closed the app and started the service again by itself, with nothing but what was saved. */
    @Test
    fun itComesBackFromWhatWasSaved() {
        controller.create()
        assertEquals(Service.START_STICKY, service.onStartCommand(null, 0, 1))
        pass()
        assertEquals("Agachamento livre", shown!!.title)
        pass(1)
        press(button("Fácil"))
        assertEquals(1, AthleteStore(app, "rafa@example.com").going.session!!.doneSets)
    }

    @Test
    fun itLeavesWithTheWorkout() {
        withVoice()
        begin()
        store.going = Going()
        pass()
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(shadowOf(service).isForegroundStopped)
        assertNull(Underway.resume(app))
    }

    @Test
    fun anEmergencyTakesItDownToo() {
        val coach = withVoice().coach
        begin()
        coach.stop()
        pass()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun aForgottenWorkoutStopsAskingForAttentionAndIsNotLost() {
        withVoice()
        begin()
        pass(89 * 60)
        assertFalse(shadowOf(service).isStoppedBySelf)
        pass(2 * 60)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNotNull(store.going.session)
    }

    @Test
    fun withNobodySignedInThereIsNothingToKeep() {
        SessionStore(app).signOut()
        controller.create()
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        assertTrue(shadowOf(service).isStoppedBySelf)
    }
}

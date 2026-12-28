package com.gymmr.app.training

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.View.MeasureSpec
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.core.graphics.ColorUtils
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.R
import com.gymmr.app.notify.Notices
import com.gymmr.app.ui.Scene
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the notification of a workout looks like, inside the frame that Android itself puts around it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class NoticeTest {
    private val activity by lazy { Robolectric.buildActivity(ComponentActivity::class.java).setup().get() }
    private val catalog by lazy { Catalog.of(activity) }
    private val now = 1_773_230_400_000L

    @Before
    fun setUp() { Underway.clock = { now } }

    @After
    fun tearDown() { Underway.clock = System::currentTimeMillis }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()

    /** A workout with some of its sets done, resting or not. */
    private fun at(workout: Int, sets: Int, resting: Boolean = false): Session {
        var session = Sample.session(workout = workout, now = now)
        repeat(sets) { session = session.complete(session.current!!.kg, session.current!!.reps, Feel.Good, now - 32_000) }
        return if (resting) session else session.skipRest()
    }

    private fun scene(session: Session) = session.scene(Sample.book(), catalog) ?: Scene.Sunset

    private fun notice(session: Session, ring: Boolean = false): Notification {
        val art = NoticeArt(activity, scene(session), session.sun)
        val board = if (ring) session.ringing(catalog, now) else session.board(catalog, now)
        val press = PendingIntent.getActivity(activity, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(activity, Notices.WORKOUT).setSmallIcon(R.drawable.ic_notice).setShowWhen(false)
            .setCustomContentView(art.small(board))
            .setCustomBigContentView(art.big(board, board.moves.associateWith { press }))
            .apply { if (!ring) setColorized(true).setColor(art.ground) }
            .build().apply { if (!ring) flags = flags or Notification.FLAG_FOREGROUND_SERVICE }
    }

    @Suppress("DEPRECATION")
    private fun framed(notice: Notification, open: Boolean): View {
        val system = Notification.Builder.recoverBuilder(activity, notice)
        val card = FrameLayout(activity).apply {
            val dark = resources.configuration.isNightModeActive
            background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(if (dark) 0xFF26252B.toInt() else 0xFFF4F1F8.toInt()) }
            clipToOutline = true
        }
        card.addView((if (open) system.createBigContentView() else system.createContentView()).apply(activity, card))
        return card
    }

    private fun snap(name: String, vararg notices: View) {
        val wall = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF7B93A8.toInt(), 0xFFB9B4A6.toInt()))
            setPadding(dp(12), dp(14), dp(12), dp(4))
        }
        notices.forEach { wall.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }) }
        activity.setContentView(wall, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        wall.captureRoboImage("src/test/screenshots/$name.png")
    }

    /** In the middle of an exercise with other numbers than the plan had. */
    private fun changed(resting: Boolean) = at(0, 1).adjust(67.5, 10).complete(67.5, 10, Feel.Good, now - 32_000).let { if (resting) it else it.skipRest() }

    private val everyState by lazy {
        val pull = at(1, 3)
        val ride = pull.first(pull.find("stationary-bike")!!)
        listOf(at(0, 1), at(0, 1, resting = true), at(2, 5, resting = true), at(1, 6), ride, ride.start(now - 60_000), ride.start(now - 3_600_000), at(2, 15), changed(resting = false), changed(resting = true))
    }

    private fun height(view: View, width: Int): Float {
        view.measure(MeasureSpec.makeMeasureSpec(dp(width), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        return view.measuredHeight / activity.resources.displayMetrics.density
    }

    /** More than this and some phones cut the buttons off. */
    private fun fits(width: Int) = everyState.forEach { session ->
        val notice = notice(session)
        val state = session.board(catalog, now).text
        val closed = height(notice.contentView.apply(activity, FrameLayout(activity)), width)
        val open = height(notice.bigContentView.apply(activity, FrameLayout(activity)), width)
        assertTrue("$closed dp closed: $state", closed <= 49f)
        assertTrue("$open dp open: $state", open <= 253f)
    }

    private fun closed(name: String) = snap(name, *listOf(at(0, 1), at(0, 1, resting = true), at(1, 6, resting = true), at(2, 9)).map { framed(notice(it), open = false) }.toTypedArray())
    private fun open(name: String) = snap(name, framed(notice(at(0, 1)), open = true), framed(notice(at(0, 1, resting = true)), open = true))
    private fun places(name: String) = snap(name, framed(notice(at(1, 6, resting = true)), open = true), framed(notice(at(2, 9)), open = true))
    private fun ending(name: String) = snap(name, *listOf(4, 5, 7).map { framed(notice(everyState[it]), open = true) }.toTypedArray())

    private fun offThePlan(name: String) = snap(name, framed(notice(changed(resting = false)), open = true), framed(notice(changed(resting = true)), open = true))

    /** The end of a rest is no service, so Android keeps its own color around it. */
    private fun ringing(name: String) = notice(at(0, 1), ring = true).let { snap(name, framed(it, open = false), framed(it, open = true)) }

    @Test
    fun inTheLight() {
        fits(width = 319)
        open("notice-open"); closed("notice-closed"); places("notice-places"); ringing("notice-rest-over"); offThePlan("notice-changed")
    }

    @Test
    @Config(qualifiers = "+night")
    fun inTheDark() {
        open("notice-open-dark"); closed("notice-closed-dark"); places("notice-places-dark"); ringing("notice-rest-over-dark"); offThePlan("notice-changed-dark"); ending("notice-cardio-dark")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h960dp-320dpi", fontScale = 1.5f)
    fun smallScreenAndLargeText() {
        fits(width = 220)
        snap("large-text-notice", framed(notice(at(0, 1, resting = true)), open = false), framed(notice(at(0, 1)), open = true), framed(notice(at(0, 1, resting = true)), open = true))
    }

    @Test
    fun itSaysWhatThePlanWas() {
        assertEquals("10 com 67,5\u00A0kg (plano: 8 com 62\u00A0kg). Como foi a série?", changed(resting = false).board(catalog, now).aim)
        assertEquals("10 com 67,5\u00A0kg (plano: 8 com 62\u00A0kg)", changed(resting = true).board(catalog, now).aim)
        assertEquals("8 com 62\u00A0kg", at(0, 1, resting = true).board(catalog, now).aim)
    }

    /** Android's own margins are not the same on both sides. */
    @Test
    fun itIsInTheMiddle() {
        val card = framed(notice(at(0, 1, resting = true)), open = true) as FrameLayout
        height(card, 387)
        card.layout(0, 0, card.measuredWidth, card.measuredHeight)
        listOf(R.id.notice_scene, R.id.notice_buttons).forEach { id ->
            val view = card.findViewById<View>(id)
            val at = Rect(0, 0, view.width, view.height).also { card.offsetDescendantRectToMyCoords(view, it) }
            assertEquals(at.left.toFloat(), (card.width - at.right).toFloat(), 1f)
        }
    }

    private fun readable() = Scene.entries.forEach { scene ->
        val art = NoticeArt(activity, scene, 0f)
        assertTrue("$scene accent", NoticeArt.contrast(art.accent, art.ground) >= 4.5f)
        assertTrue("$scene text", NoticeArt.contrast(activity.getColor(R.color.notice_text), art.ground) >= 7f)
        val soft = ColorUtils.compositeColors(activity.getColor(R.color.notice_soft), art.ground)
        assertTrue("$scene soft text", NoticeArt.contrast(soft, art.ground) >= 4.5f)
    }

    @Test
    fun everyColorCanBeReadInTheLight() = readable()

    @Test
    @Config(qualifiers = "+night")
    fun everyColorCanBeReadInTheDark() = readable()

    /** Whoever does not see the arrow hears what it is for, and every button is big enough for a thumb. */
    @Test
    fun buttonsAreButtons() {
        val row = notice(at(0, 1, resting = true)).bigContentView.apply(activity, FrameLayout(activity))
            .also { height(it, 311) }.findViewById<LinearLayout>(R.id.notice_buttons)
        val all = (0 until row.childCount).map(row::getChildAt)
        assertEquals(listOf("Já descansei", "+30 s", "Desfazer"), all.map { (it as? Button)?.text ?: it.contentDescription })
        all.forEach { assertTrue(it.isClickable && it.measuredHeight >= dp(48) && it.measuredWidth >= dp(48)) }
    }
}

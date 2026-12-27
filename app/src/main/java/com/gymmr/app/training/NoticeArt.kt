package com.gymmr.app.training

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.gymmr.app.R
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.PixelPainter
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.bayer
import com.gymmr.app.ui.mix
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How high the sun stands in this workout: it comes up as the sets get done, like on the screen. */
val Session.sun: Float get() = doneSets / totalSets.coerceAtLeast(1).toFloat()

/**
 * How a workout looks in a notification: the landscape of the day with words under it, dark on light or light
 * on dark, whichever the phone is in.
 *
 * What shows it is the system and not the app, so there is no Compose, no font of ours and nothing that moves
 * except the clock, which counts by itself.
 */
class NoticeArt(private val context: Context, private val scene: Scene, private val sun: Float) {
    private val metrics = context.resources.displayMetrics
    private val config = context.resources.configuration
    private val framed = Build.VERSION.SDK_INT >= 31
    private val dark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** What the card is painted with: the ground of the scene, or a breath of its horizon. */
    val ground = if (dark) scene.front.toInt() else mix(scene.sky.last().toInt(), WHITE, 0.80f)

    /** The accent is made to glow in the dark. On light it takes some of the ground's darkness, until it can be read. */
    val accent = scene.accent.toArgb().let { bright ->
        generateSequence(0f) { it + 0.04f }.map { mix(bright, scene.front.toInt(), it) }.first { dark || contrast(it, ground) >= READABLE }
    }

    /** Android leaves more room at the start than at the end. As much goes back at the end, so that it is all in the middle. */
    private val start = if (framed) margin("notification_content_margin_start", 52f) else 0
    private val lopsided = if (framed) (start - margin("notification_content_margin_end", 16f)).coerceAtLeast(0) else 0
    private val inset = if (framed) 0 else dp(16f)

    /** Closed, or on top of another app. */
    fun small(board: Board) = views(R.layout.notice_small).apply {
        words(R.id.notice_title, board.title, 15f, 18f)
        words(R.id.notice_text, board.brief, 13f, 16f)
        clock(board.until, 24f, 28f)
        val timed = board.until > 0
        val scene = if (timed) 52f else 68f
        val words = dp(config.smallestScreenWidthDp - (if (framed) 132f else 32f) - scene - 16) - if (timed) width("00:00", 24f, 28f) else 0
        // The words come first where there is only room for them.
        if (words < width("Descanso", 15f, 18f)) setViewVisibility(R.id.notice_scene, View.GONE)
        else setImageViewBitmap(R.id.notice_scene, picture(dp(scene), dp(if (framed) 48f else 64f), melting = true))
        setViewPadding(R.id.notice_body, 0, 0, inset, 0)
    }

    /** Open, with a button for each of [presses]. */
    fun big(board: Board, presses: Map<Move, PendingIntent> = emptyMap()) = views(R.layout.notice_big).apply {
        val timed = board.until > 0
        val whole = dp(config.smallestScreenWidthDp.coerceIn(280, 600) - if (framed) 32f else 16f) - 2 * start
        val wide = whole - 2 * inset
        setViewPadding(R.id.notice_card, 0, 0, lopsided, 0)
        setViewPadding(R.id.notice_body, inset, 0, inset, if (framed) 0 else dp(12f))
        val title = if (timed) 16f else 20f
        val column = wide - if (timed) width("00:00", CLOCK, CLOCK_MOST) + dp(14f) else 0
        fun lines(words: String, sp: Float) = if (width(words, sp, sp * MOST) > column * 0.97f) 2 else 1

        // Without room for all of it, the dots already say which set it is.
        val beside = if (board.sets > 0) dp(11f * board.sets + 17) else 0
        val fits = width(board.kicker, 13f, 13f * MOST) + beside < wide
        words(R.id.notice_kicker, if (fits) board.kicker else board.kicker.substringBefore(','), 13f, 13f * MOST, accent)
        words(R.id.notice_title, board.name, title, title * MOST)
        words(R.id.notice_text, board.aim, 14f, 14f * MOST)
        clock(board.until, CLOCK, CLOCK_MOST)
        if (board.sets > 0) {
            setViewVisibility(R.id.notice_dots, View.VISIBLE)
            setImageViewBitmap(R.id.notice_dots, dots(board.done, board.sets))
        }
        val labels = presses.keys.filter { it != Move.Undo }
        val room = wide - dp(8f * (presses.size - 1) + 12 * labels.size + if (Move.Undo in presses) 48 else 0)
        val squeeze = (room / labels.sumOf { width(it.label, 14f, 16f) }.coerceAtLeast(1).toFloat()).coerceAtMost(1f)
        presses.forEach { (move, press) -> addView(R.id.notice_buttons, button(move, press, squeeze)) }
        setViewVisibility(R.id.notice_buttons, if (presses.isEmpty()) View.GONE else View.VISIBLE)

        // The scene gets what the words leave of the little there is.
        val text = maxOf(size(title, title * MOST) * LINE * lines(board.name, title) + size(14f, 14f * MOST) * LINE * lines(board.aim, 14f) + dp(2f), if (timed) size(CLOCK, CLOCK_MOST) * LINE else 0f)
        val left = dp(TALLEST) - dp(8f + 3 + if (framed) 0 else 12) - size(13f, 13f * MOST) * LINE - text - if (presses.isEmpty()) 0 else dp(58f)
        val tall = left.coerceAtMost(dp(84f).toFloat()).toInt()
        if (tall < dp(28f)) setViewVisibility(R.id.notice_scene, View.GONE) else setImageViewBitmap(R.id.notice_scene, picture(whole + dp(40f), tall, melting = false))
    }

    /** With a frame around it the frame has the color, and before Android 12 there is none. */
    private fun views(layout: Int) = RemoteViews(context.packageName, layout).apply {
        if (!framed) setInt(R.id.notice_card, "setBackgroundColor", ground)
    }

    /** The system's own number, which is not public and changes with the version, or [usual] dp. */
    @SuppressLint("DiscouragedApi")
    private fun margin(name: String, usual: Float): Int {
        val system = Resources.getSystem()
        val id = system.getIdentifier(name, "dimen", "android")
        return if (id == 0) dp(usual) else (system.getDimension(id) / system.displayMetrics.density * metrics.density).roundToInt()
    }

    private fun button(move: Move, press: PendingIntent, squeeze: Float) = when (move) {
        Move.Undo -> RemoteViews(context.packageName, R.layout.notice_undo).apply { setContentDescription(R.id.notice_press, move.label) }
        else -> RemoteViews(context.packageName, if (move == Move.Ready || move == Move.Start) R.layout.notice_button_main else R.layout.notice_button)
            .apply {
                words(R.id.notice_press, move.label, 14f, 16f)
                setTextViewTextSize(R.id.notice_press, TypedValue.COMPLEX_UNIT_PX, size(14f, 16f) * squeeze)
            }
    }.apply { setOnClickPendingIntent(R.id.notice_press, press) }

    private fun RemoteViews.words(id: Int, words: String, sp: Float, most: Float, color: Int? = null) {
        setTextViewText(id, words)
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_PX, size(sp, most))
        color?.let { setTextColor(id, it) }
    }

    /** It counts on the clock that no change of time zone or hour touches. */
    private fun RemoteViews.clock(until: Long, sp: Float, most: Float) {
        if (until <= 0) return
        setViewVisibility(R.id.notice_clock, View.VISIBLE)
        setTextViewTextSize(R.id.notice_clock, TypedValue.COMPLEX_UNIT_PX, size(sp, most))
        setChronometerCountDown(R.id.notice_clock, true)
        setChronometer(R.id.notice_clock, SystemClock.elapsedRealtime() + until - Underway.clock(), null, true)
    }

    private fun dp(value: Float) = (value * metrics.density).roundToInt()

    /** In pixels, as big as the person likes their letters but no more than [most] dp, because the room does not grow. */
    private fun size(sp: Float, most: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics).coerceAtMost(most * metrics.density)

    private fun width(words: String, sp: Float, most: Float) = Paint().apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = size(sp, most)
    }.measureText(words).roundToInt()

    /** Every square is a whole number of pixels and nothing gets stretched, or it would blur. */
    private fun picture(width: Int, height: Int, melting: Boolean): Bitmap {
        val side = dp(1.5f).coerceAtLeast(1)
        val w = ceil(width / side.toFloat()).toInt()
        val h = ceil(height / side.toFloat()).toInt()
        val pixels = IntArray(w * h)
        PixelPainter(scene, w, h, Actor.Dog, ceiling = 0).paint(pixels, 0, sun)
        // Its side falls apart into whatever the words are on.
        if (melting) for (y in 0 until h) for (x in 0 until w) if ((x / w.toFloat() - 0.6f) / 0.4f > bayer(x, y)) pixels[y * w + x] = 0
        val small = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(small, w * side, h * side, false).apply { density = metrics.densityDpi }
    }

    /** One for each set, like on the screen: done, the one to do and the ones to come. */
    private fun dots(done: Int, sets: Int): Bitmap {
        val dot = dp(7f).toFloat()
        val long = dp(16f).toFloat()
        val gap = dp(4f).toFloat()
        val bitmap = Bitmap.createBitmap((sets * (dot + gap) + long - dot - gap).toInt(), dot.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var x = 0f
        repeat(sets) {
            val wide = if (it == done) long else dot
            paint.color = if (it < done) accent else context.getColor(if (it == done) R.color.notice_text else R.color.notice_empty)
            canvas.drawRoundRect(x, 0f, x + wide, dot, dot / 2, dot / 2, paint)
            x += wide + gap
        }
        return bitmap.apply { density = metrics.densityDpi }
    }

    companion object {
        fun contrast(one: Int, other: Int): Float {
            val (dim, bright) = listOf(Color.luminance(one), Color.luminance(other)).sorted()
            return (bright + 0.05f) / (dim + 0.05f)
        }

        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val READABLE = 4.6f

        /** What Android promises an open notification, in dp. */
        private const val TALLEST = 252f
        private const val CLOCK = 40f
        private const val CLOCK_MOST = 48f

        /** How much bigger than usual letters may get. */
        private const val MOST = 1.35f

        /** A line of text without the padding, next to the size of its letters. */
        private const val LINE = 1.2f
    }
}

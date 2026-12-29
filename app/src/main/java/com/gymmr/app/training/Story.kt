package com.gymmr.app.training

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.gymmr.app.food.short
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.PixelPainter
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.logo
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What a story is about: one big number, or everything that was done. */
enum class Look(val label: String) { Number("Resumo"), Exercises("Exercícios") }

/** An exercise in a story. @param best whether it went heavier than ever. */
data class StoryLine(val name: String, val work: String, val best: Boolean)

/**
 * What a workout tells the world. Made out of what may be seen by anybody and nothing else: no pain, no weight of the
 * body and nothing that the coach or the person said.
 *
 * @param number the one that goes big, with its [unit] and what it is ([about]).
 * @param record the best news there is, or null.
 */
data class Story(
    val title: String, val day: String, val number: String, val unit: String, val about: String,
    val facts: String, val record: String?, val lines: List<StoryLine>,
) {
    companion object {
        fun of(log: Log, records: Map<String, Double>, catalog: Catalog): Story {
            val done = log.entries.filter { it.sets.isNotEmpty() && catalog[it.id] != null }
            val lifted = log.lifted(catalog).roundToInt()
            val sets = "${log.doneSets} ${if (log.doneSets == 1) "série" else "séries"}"
            val time = if (log.minutes > 0) "${log.minutes} min" else null
            val top = records.maxByOrNull { it.value }?.let { (id, kg) -> catalog[id]?.let { "Recorde: ${it.name}, ${kilos(kg)}" } }
            val big = if (lifted > 0) Triple(lifted.formatted(), "kg", "levantados no total") else if (time != null) Triple(log.minutes.toString(), "min", "de treino") else Triple(log.doneSets.toString(), "", if (log.doneSets == 1) "série feita" else "séries feitas")
            return Story(
                log.title.ifBlank { "Treino" }, log.date.short(), big.first, big.second, big.third,
                listOfNotNull("${done.size} ${if (done.size == 1) "exercício" else "exercícios"}", sets, time.takeIf { lifted > 0 }).joinToString("  ·  "),
                top,
                // The same exercise twice, with something else in between, is still one.
                done.groupBy { it.id }.map { (id, entries) -> catalog[id]!!.let { StoryLine(it.name, it.sum(entries.flatMap(Entry::sets)), id in records) } },
            )
        }
    }
}

/**
 * Paints a story, in the 9 by 16 of a phone held upright. Nothing that has to be read goes near the top nor the
 * bottom, where Instagram puts its own buttons.
 */
class StoryPainter(context: Context) {
    // Its own, and in plain pixels: the picture is the same whatever the phone and however big its letters.
    private val density = Density(1f)
    private val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, cacheSize = 0)

    fun paint(story: Story, look: Look, scene: Scene): Bitmap {
        val image = ImageBitmap(WIDTH, HEIGHT)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            if (look == Look.Number) number(story, scene) else exercises(story, scene)
        }
        return image.asAndroidBitmap()
    }

    private fun DrawScope.number(story: Story, scene: Scene) {
        val floor = 1316
        landscape(scene, rows = 140, floor, clear = 690)
        header(story)
        val number = fit(story.number, Huge, WIDE - if (story.unit.isEmpty()) 0 else 150)
        val base = 350f + number.firstBaseline.coerceAtMost(250f)
        drawText(number, topLeft = Offset(LEFT - 8f, base - number.firstBaseline))
        if (story.unit.isNotEmpty()) line(story.unit, Unit).let { drawText(it, topLeft = Offset(LEFT + number.size.width + 14f, base - it.firstBaseline)) }
        drawText(line(story.about, Soft.copy(color = Colors.White)), topLeft = Offset(LEFT, base + 34f))

        var y = floor + 62f
        val title = fit(story.title, Title, WIDE)
        drawText(title, topLeft = Offset(LEFT, y))
        y += title.size.height + 10f
        drawText(fit(story.facts, Soft, WIDE), topLeft = Offset(LEFT, y))
        if (story.record != null) pill(story.record, scene.accent, y + 96f)
    }

    private fun DrawScope.exercises(story: Story, scene: Scene) {
        val floor = 772
        landscape(scene, rows = 92, floor, clear = 330)
        header(story)
        var y = floor + 56f
        val title = fit(story.title, Title, WIDE)
        drawText(title, topLeft = Offset(LEFT, y))
        y += title.size.height + 6f
        val total = if (story.unit == "kg") "  ·  ${story.number} kg" else ""
        drawText(fit(story.facts + total, Soft, WIDE), topLeft = Offset(LEFT, y))
        y += 84f

        val shown = if (story.lines.size > ROWS) story.lines.take(ROWS - 1) else story.lines
        val more = story.lines.size - shown.size
        val row = ((BOTTOM - y) / (shown.size + if (more > 0) 1 else 0)).coerceAtMost(112f)
        for (one in shown) {
            drawLine(Colors.Border, Offset(LEFT, y), Offset(LEFT + WIDE, y), 2f)
            val work = line(one.work, Row.copy(color = if (one.best) scene.accent else Colors.Gray))
            val name = line(one.name, Row, WIDE - work.size.width - 36)
            drawText(name, topLeft = Offset(LEFT, y + (row - name.size.height) / 2))
            drawText(work, topLeft = Offset(LEFT + WIDE - work.size.width, y + (row - work.size.height) / 2))
            y += row
        }
        if (more > 0) {
            drawLine(Colors.Border, Offset(LEFT, y), Offset(LEFT + WIDE, y), 2f)
            val rest = line("e mais $more exercícios", Row.copy(color = Colors.Gray))
            drawText(rest, topLeft = Offset(LEFT, y + (row - rest.size.height) / 2))
        }
    }

    /** The logo and the day. */
    private fun DrawScope.header(story: Story) {
        val name = line("gymmr", Title.copy(fontSize = 52.sp))
        translate(LEFT, TOP) { logo(60f) }
        drawText(name, topLeft = Offset(LEFT + 82f, TOP + 30f - name.size.height / 2f))
        val day = line(story.day, Soft.copy(color = Colors.White))
        drawText(day, topLeft = Offset(LEFT + WIDE - day.size.width, TOP + 30f - day.size.height / 2f))
    }

    private fun DrawScope.pill(words: String, color: Color, top: Float) {
        val text = fit(words, Row.copy(color = Colors.Black), WIDE - 64)
        val height = text.size.height + 32f
        drawRoundRect(color, Offset(LEFT, top), Size(text.size.width + 64f, height), CornerRadius(height / 2))
        drawText(text, topLeft = Offset(LEFT + 32f, top + 16f))
    }

    /**
     * The scene with the dog in it, the way the app shows a workout that is over.
     *
     * @param rows how tall it is, in its own big pixels.
     * @param floor where the dog sits, in pixels of the picture. The sky goes on above and the ground below.
     * @param clear how far down the words go, which the sun stays under.
     */
    private fun DrawScope.landscape(scene: Scene, rows: Int, floor: Int, clear: Int) {
        val w = WIDTH / SQUARE
        val h = HEIGHT / SQUARE
        val top = floor / SQUARE - (rows * FLOOR).roundToInt()
        val pixels = IntArray(w * rows)
        PixelPainter(scene, w, rows, Actor.Dog, ceiling = ceil(clear / SQUARE.toFloat()).toInt() - top).paint(pixels, 0, sunHeight = 1f)
        val all = IntArray(w * h) { at ->
            val y = at / w - top
            if (y < 0) pixels[at % w] else if (y < rows) pixels[y * w + at % w] else scene.front.toInt()
        }
        val small = Bitmap.createBitmap(all, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
        drawImage(small, dstOffset = IntOffset.Zero, dstSize = IntSize(WIDTH, HEIGHT), filterQuality = FilterQuality.None)
    }

    private fun line(text: String, style: TextStyle, widest: Int = WIDE): TextLayoutResult =
        measurer.measure(text, style, overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = widest.coerceAtLeast(1)))

    /** On one line, as big as [style] says or as fits. */
    private fun fit(text: String, style: TextStyle, widest: Int): TextLayoutResult {
        val wide = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
        val scale = (widest / wide.coerceAtLeast(1).toFloat()).coerceIn(SMALLEST, 1f)
        return line(text, if (scale < 1f) style.copy(fontSize = style.fontSize * scale * 0.99f, lineHeight = style.lineHeight * scale) else style, widest)
    }

    companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920

        /** How big a pixel of the landscape is. Both sides are a whole number of them. */
        private const val SQUARE = 8

        /** Where the ground is levelled in a scene. See `Foreground`. */
        private const val FLOOR = 0.885f
        private const val LEFT = 84f
        private const val WIDE = 912
        private const val TOP = 250f
        private const val BOTTOM = 1670f
        private const val ROWS = 7
        private const val SMALLEST = 0.5f

        private val Huge = Type.Display.copy(fontSize = 268.sp, lineHeight = 270.sp)
        private val Unit = Type.Display.copy(fontSize = 96.sp, lineHeight = 100.sp)
        private val Title = Type.Display.copy(fontSize = 104.sp, lineHeight = 116.sp)
        private val Soft = Type.Body.copy(fontSize = 44.sp, lineHeight = 56.sp, color = Colors.Gray)
        private val Row = Type.Strong.copy(fontSize = 42.sp, lineHeight = 52.sp)
    }
}

/** Leaves the picture where other apps may read it, and only the ones the person picks. */
@Throws(IOException::class)
fun saveStory(context: Context, picture: Bitmap, name: String): File {
    val folder = File(context.cacheDir, "stories").apply { mkdirs() }
    // Whoever got an older one may still be reading it, but not since yesterday.
    folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000 }?.forEach { it.delete() }
    return File(folder, "$name.png").also { file ->
        file.outputStream().use { if (!picture.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Could not write the picture") }
    }
}

/**
 * Asks where to: Instagram's stories, WhatsApp, TikTok or whatever takes a picture. Opening the stories straight away
 * takes an app registered with Meta, whose number Instagram asks for.
 */
fun sendStory(context: Context, file: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The list of apps shows the picture itself only if it comes this way too.
    send.clipData = ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

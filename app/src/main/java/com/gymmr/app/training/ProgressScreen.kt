package com.gymmr.app.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.gymmr.app.food.Figure
import com.gymmr.app.food.named
import com.gymmr.app.food.short
import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.formatted
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Things grow here. The look back on a month has the same place. */
private val ProgressScene = Scene.Valley

/** What there is to say about all of it at once. */
private fun List<Progress>.words(): String {
    val star = star()
    return when {
        isEmpty() -> "Depois do primeiro treino, cada exercício ganha a linha dele aqui, com a carga mês a mês."
        star != null -> "${star.exercise.name} foi o que mais subiu: ${star.measure.change(star.change!!)} desde ${star.marks.first().day.short()}."
        all { it.marks.size < 2 } -> "Já guardei tuas primeiras cargas. Na próxima vez de cada exercício eu começo a comparar."
        else -> "Tá tudo anotado. Quando uma carga subir, aparece aqui."
    }
}

/** The way in, from the plan. */
@Composable
fun ProgressCard(book: Book, catalog: Catalog, onOpen: () -> Unit) {
    val all = remember(book.logs, catalog) { book.progress(catalog) }
    Card(Modifier.pressable(label = "Abrir tua evolução", shape = CardShape, onClick = onOpen), Color(ProgressScene.front)) {
        Column(Modifier.padding(20.dp, 16.dp)) {
            Text("Tua evolução", style = Type.Title)
            Text(all.words(), style = Type.Muted)
        }
    }
}

/** How every exercise is going, and one of them up close. */
@Composable
fun ProgressScreen(book: Book, catalog: Catalog, today: LocalDate, onBack: () -> Unit) {
    val all = remember(book.logs, catalog) { book.progress(catalog) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val one = all.find { it.exercise.id == picked }
    val back = { if (one != null) picked = null else onBack() }
    BackHandler(onBack = back)
    SceneScreen(
        ProgressScene, Actor.Dog, sun = if (one != null) 0.8f else 0.5f,
        title = one?.exercise?.name ?: "Tua evolução", subtitle = one?.headline() ?: all.words(), id = one?.exercise?.id ?: "all",
        bar = { IconButton(Icons.Back, "Voltar", back, color = veil()) },
    ) {
        if (one != null) Closer(one, today) else if (all.isNotEmpty()) Everything(all) { picked = it }
        Spacer(Modifier.height(24.dp))
    }
}

private fun Progress.headline(): String {
    val by = change ?: return "Feito uma vez, ${last.day.short()}. Com mais um treino dele eu já comparo."
    val since = "desde ${marks.first().day.short()}"
    return if (by > 0) "${measure.change(by)} $since." else if (by < 0) "${measure.change(by)} $since, pelo melhor dos últimos treinos." else "No mesmo lugar $since."
}

@Composable
private fun Everything(all: List<Progress>, onPick: (String) -> Unit) {
    Text("Toca num exercício pra ver mês a mês.", style = Type.Small)
    Spacer(Modifier.height(12.dp))
    Card {
        all.forEachIndexed { index, one ->
            if (index > 0) Divider()
            Row(
                Modifier.fillMaxWidth().pressable(label = "Ver mês a mês") { onPick(one.exercise.id) }.semantics(mergeDescendants = true) {}.padding(14.dp, 10.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Thumb(one.exercise, 54.dp)
                Column(Modifier.weight(1f)) {
                    Text(one.exercise.name, style = Type.Strong)
                    Text("${one.marks.size} ${if (one.marks.size == 1) "treino" else "treinos"}", style = Type.Small)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(one.measure.short(one.now), style = Type.Strong)
                    Change(one.measure, one.change)
                }
            }
        }
    }
    Credit()
}

/** Only what went up gets the color. Going down is part of it, and no reason for an alarm. */
@Composable
private fun Change(measure: Measure, by: Double?) =
    Text(by?.let(measure::change) ?: "primeira vez", style = Type.Small.copy(color = if (by != null && by > 0) ProgressScene.accent else Colors.Gray))

@Composable
private fun Closer(one: Progress, today: LocalDate) {
    var shown by rememberSaveable(one.exercise.id) { mutableIntStateOf(ROWS) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Figure("Agora", one.measure.short(one.now), Modifier.weight(1f))
        Figure("Recorde", one.measure.short(one.top), Modifier.weight(1f))
    }
    if (one.marks.size > 1) {
        Spacer(Modifier.height(24.dp))
        ProgressChart(one, today)
        Text("Cada ponto é um treino: ${one.measure.best}.", Modifier.padding(top = 8.dp), Type.Small)
    }
    Spacer(Modifier.height(28.dp))
    Text("Mês a mês", Modifier.semantics { heading() }, Type.Title)
    Spacer(Modifier.height(12.dp))
    Card {
        one.months.asReversed().forEachIndexed { index, month ->
            if (index > 0) Divider()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(18.dp, 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(month.month.named(today), Modifier.weight(1f))
                Change(one.measure, month.change)
                Text(one.measure.short(month.best), style = Type.Strong)
            }
        }
    }
    Spacer(Modifier.height(28.dp))
    Text("Cada treino", Modifier.semantics { heading() }, Type.Title)
    Spacer(Modifier.height(12.dp))
    Card {
        one.marks.asReversed().take(shown).forEachIndexed { index, mark ->
            if (index > 0) Divider()
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(18.dp, 11.dp)) {
                Text(mark.day.named(today).replaceFirstChar(Char::uppercase), style = Type.Small)
                Text(mark.sets.joinToString("   ", transform = one::say), style = Type.Strong)
            }
        }
    }
    if (one.marks.size > shown) TextButton("Ver mais", { shown += ROWS * 4 })
}

private fun YearMonth.named(today: LocalDate) =
    month.getDisplayName(TextStyle.FULL_STANDALONE, Portuguese).replaceFirstChar(Char::uppercase) + if (year == today.year) "" else " de $year"

/** A dot for every workout, from the first one until today. Any of them can be read by touching it. */
@Composable
private fun ProgressChart(one: Progress, today: LocalDate) {
    val marks = one.marks
    val accent = ProgressScene.accent
    var picked by remember(marks) { mutableStateOf<Mark?>(null) }
    val shown = picked ?: marks.last()
    val first = marks.first().day
    val days = ChronoUnit.DAYS.between(first, maxOf(today, marks.last().day)).coerceAtLeast(1)
    val (low, high) = remember(marks) {
        val lowest = marks.minOf { it.best }
        val highest = marks.maxOf { it.best }
        // Never zoomed in so far that one more kilo looks like a mountain, and even, for the line in the middle to be a round one.
        val room = maxOf(highest * LEAST_ROOM - (highest - lowest), (highest - lowest) * 0.2, 2.0) / 2
        val bottom = (floor((lowest - room) / 2) * 2).coerceAtLeast(0.0)
        bottom to (ceil((highest + room) / 2) * 2).coerceAtLeast(bottom + 4)
    }
    val measurer = rememberTextMeasurer()
    val small = Type.Small.copy(fontSize = Type.Small.fontSize * 0.86f)
    val ground = LocalGround.current
    val spoken = "Gráfico de ${one.exercise.name}, de ${one.measure.say(marks.first().best)} em ${first.short()} a ${one.measure.say(marks.last().best)} em ${marks.last().day.short()}. Cada treino está na lista mais embaixo."

    fun pick(across: Float) {
        val day = across * days
        picked = marks.minBy { abs(ChronoUnit.DAYS.between(first, it.day) - day) }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp)) {
            Text(shown.day.named(today).replaceFirstChar(Char::uppercase), Modifier.weight(1f), Type.Small)
            Text(one.measure.say(shown.best), style = Type.Small.copy(color = Colors.White))
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).clearAndSetSemantics { contentDescription = spoken }
                .pointerInput(marks) { detectTapGestures { pick(it.x / (size.width - AXIS.toPx())) } }
                .pointerInput(marks) {
                    detectHorizontalDragGestures { moved, _ ->
                        moved.consume()
                        pick(moved.position.x / (size.width - AXIS.toPx()))
                    }
                },
        ) {
            val pad = 6.dp.toPx()
            val plot = Size(size.width - AXIS.toPx(), size.height - 22.dp.toPx())
            fun at(mark: Mark) = Offset(
                pad + ChronoUnit.DAYS.between(first, mark.day) / days.toFloat() * (plot.width - 2 * pad),
                pad + ((high - mark.best) / (high - low)).toFloat() * (plot.height - 2 * pad),
            )
            listOf(low, (low + high) / 2, high).forEachIndexed { index, value ->
                val y = plot.height - pad - index / 2f * (plot.height - 2 * pad)
                drawLine(Colors.Border, Offset(0f, y), Offset(plot.width, y), 1.dp.toPx())
                val label = measurer.measure(value.formatted(), small)
                drawText(label, topLeft = Offset(size.width - label.size.width, y - label.size.height / 2))
            }
            val start = measurer.measure(first.short(), small)
            drawText(start, topLeft = Offset(0f, size.height - start.size.height))
            val end = measurer.measure("hoje", small)
            drawText(end, topLeft = Offset(plot.width - end.size.width, size.height - end.size.height))

            val line = Path()
            marks.map(::at).forEachIndexed { index, spot -> if (index == 0) line.moveTo(spot.x, spot.y) else line.lineTo(spot.x, spot.y) }
            drawPath(line, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (marks.size <= DOTS) marks.forEach { drawCircle(accent, 3.dp.toPx(), at(it)) }
            val now = at(shown)
            if (picked != null) drawLine(Colors.Empty, Offset(now.x, 0f), Offset(now.x, plot.height), 1.dp.toPx())
            drawCircle(ground, 7.dp.toPx(), now)
            drawCircle(accent, 5.dp.toPx(), now)
        }
    }
}

private val AXIS = 34.dp
private const val ROWS = 6

/** More of them than this would run into each other. */
private const val DOTS = 40

/** How much of the heaviest load the chart shows at the very least, from its bottom to its top. */
private const val LEAST_ROOM = 0.25

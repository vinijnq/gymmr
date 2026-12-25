package com.gymmr.app.food

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.gymmr.app.home.DayNames
import com.gymmr.app.home.formatted
import com.gymmr.app.training.Month
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/** How far back the chart goes. */
enum class Span(val label: String, val days: Long) { Month("30 dias", 30), Quarter("3 meses", 91), Year("1 ano", 365) }

/** A day of the chart, with what the scale said and the week it closes. */
private class Point(val day: LocalDate, val kg: Double, val week: Double)

/**
 * The average of the week as a line, because that is what changes, and the days as faint dots around it. Any
 * day can be read by touching it.
 *
 * @param target a dashed line for the weight somebody wants to get to, when it is close enough to be seen.
 */
@Composable
fun WeightChart(weights: Weights, today: LocalDate, span: Span, accent: Color, target: Double?, modifier: Modifier = Modifier) {
    val first = today.minusDays(span.days - 1)
    val points = remember(weights, first) { weights.all.filter { it.date in first..today }.map { Point(it.date, it.kg, weights.week(it.date)!!) } }
    if (points.isEmpty()) {
        Text("Nada anotado nesse tempo.", modifier.padding(vertical = 24.dp), Type.Small)
        return
    }
    var picked by remember(points) { mutableStateOf<Point?>(null) }
    val lowest = points.minOf { minOf(it.kg, it.week) }
    val highest = points.maxOf { maxOf(it.kg, it.week) }
    val goal = target?.takeIf { it > lowest - 6 && it < highest + 6 }
    // Never zoomed in so far that a glass of water looks like a mountain.
    val (low, high) = remember(lowest, highest, goal) {
        val bottom = floor(minOf(lowest, goal ?: lowest) - 0.3)
        val top = ceil(maxOf(highest, goal ?: highest) + 0.3)
        val more = ((3 - (top - bottom)) / 2).coerceAtLeast(0.0)
        floor(bottom - more) to ceil(top + more)
    }
    val measurer = rememberTextMeasurer()
    val small = Type.Small.copy(fontSize = Type.Small.fontSize * 0.86f)
    val shown = picked ?: points.last()
    val ground = LocalGround.current
    val spoken = "Gráfico da média da semana, de ${weighed(points.first().week)} em ${points.first().day.short()} a ${weighed(points.last().week)} em ${points.last().day.short()}. Os dias estão na lista mais embaixo."

    fun pick(across: Float) {
        val day = first.plusDays((across * (span.days - 1)).roundToLong())
        picked = points.minBy { abs(ChronoUnit.DAYS.between(it.day, day)) }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp)) {
            Text(shown.day.named(today).replaceFirstChar(Char::uppercase), Modifier.weight(1f), Type.Small)
            Key(accent, line = false, "No dia ${weighed(shown.kg)}")
            Key(accent, line = true, "Média ${weighed(shown.week)}")
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            Modifier.fillMaxWidth().height(190.dp).clearAndSetSemantics { contentDescription = spoken }
                .pointerInput(points) { detectTapGestures { pick(it.x / (size.width - AXIS.toPx())) } }
                .pointerInput(points) {
                    detectHorizontalDragGestures { moved, _ ->
                        moved.consume()
                        pick(moved.position.x / (size.width - AXIS.toPx()))
                    }
                },
        ) {
            val pad = 6.dp.toPx()
            val foot = 22.dp.toPx()
            val plot = Size(size.width - AXIS.toPx(), size.height - foot)
            fun x(day: LocalDate) = pad + ChronoUnit.DAYS.between(first, day) / (span.days - 1f) * (plot.width - 2 * pad)
            fun y(kg: Double) = pad + ((high - kg) / (high - low)).toFloat() * (plot.height - 2 * pad)

            // Three quiet lines are enough to read a height by.
            listOf(low, (low + high) / 2, high).forEach { kg ->
                drawLine(Colors.Border, Offset(0f, y(kg)), Offset(plot.width, y(kg)), 1.dp.toPx())
                val label = measurer.measure(kg.formatted(), small)
                drawText(label, topLeft = Offset(size.width - label.size.width, y(kg) - label.size.height / 2))
            }
            listOf(first, first.plusDays(span.days / 2), today).forEachIndexed { index, day ->
                val label = measurer.measure(if (index == 2) "hoje" else day.short(), small)
                val left = listOf(0f, plot.width / 2 - label.size.width / 2, plot.width - label.size.width)[index]
                drawText(label, topLeft = Offset(left, size.height - label.size.height))
            }
            if (goal != null) {
                drawLine(Colors.Gray, Offset(0f, y(goal)), Offset(plot.width, y(goal)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
                val label = measurer.measure("alvo", small)
                drawText(label, topLeft = Offset(0f, y(goal) - label.size.height - 2.dp.toPx()))
            }
            points.forEach { drawCircle(accent.copy(alpha = 0.38f), 2.5.dp.toPx(), Offset(x(it.day), y(it.kg))) }
            val line = Path()
            points.forEachIndexed { index, point ->
                // Weeks without the scale leave a hole, instead of a line that nobody measured.
                val apart = index == 0 || ChronoUnit.DAYS.between(points[index - 1].day, point.day) > HOLE
                if (apart) line.moveTo(x(point.day), y(point.week)) else line.lineTo(x(point.day), y(point.week))
            }
            drawPath(line, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val at = Offset(x(shown.day), y(shown.week))
            if (picked != null) drawLine(Colors.Empty, Offset(at.x, 0f), Offset(at.x, plot.height), 1.dp.toPx())
            drawCircle(ground, 6.dp.toPx(), at)
            drawCircle(accent, 4.dp.toPx(), at)
        }
    }
}

/** What a mark means, next to the mark itself. */
@Composable
private fun Key(accent: Color, line: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (line) Box(Modifier.size(12.dp, 2.dp).background(accent)) else Box(Modifier.size(6.dp).background(accent.copy(alpha = 0.5f), CircleShape))
        Text(text, style = Type.Small.copy(color = Colors.White))
    }
}

/** The average of the last weeks and nothing else, for cards. */
@Composable
fun WeightLine(weights: Weights, today: LocalDate, accent: Color, modifier: Modifier = Modifier) {
    val first = today.minusDays(Weights.TREND_DAYS - 1)
    val points = remember(weights, first) { weights.all.filter { it.date in first..today }.map { it.date to weights.week(it.date)!! } }
    if (points.size < 2) return
    Canvas(modifier.clearAndSetSemantics {}) {
        val low = points.minOf { it.second }
        val range = (points.maxOf { it.second } - low).coerceAtLeast(1.0)
        val pad = 4.dp.toPx()
        fun at(point: Pair<LocalDate, Double>) = Offset(
            pad + ChronoUnit.DAYS.between(first, point.first) / (Weights.TREND_DAYS - 1f) * (size.width - 2 * pad),
            pad + (1 - ((point.second - low) / range).toFloat()) * (size.height - 2 * pad),
        )
        val line = Path().apply { points.map(::at).forEachIndexed { index, spot -> if (index == 0) moveTo(spot.x, spot.y) else lineTo(spot.x, spot.y) } }
        drawPath(line, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(accent, 4.dp.toPx(), at(points.last()))
    }
}

private val AXIS = 34.dp
private const val HOLE = 21L
private val Months = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")

/** "3 de mar" */
fun LocalDate.short() = "$dayOfMonth de ${Months[monthValue - 1]}"

/** "hoje", "ontem" or "ter, 3 de mar", with the year once it is another one. */
fun LocalDate.named(today: LocalDate) = when (this) {
    today -> "hoje"
    today.minusDays(1) -> "ontem"
    else -> "${DayNames[dayOfWeek.value - 1].take(3).lowercase()}, ${short()}${if (year != today.year) " de $year" else ""}"
}

package com.gymmr.app.food

import com.gymmr.app.athlete.Number
import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** One day on the scale. There is one a day at most: weighing again puts the first one right. */
@Serializable
data class WeighIn(val day: String, val kg: Double) {
    val date: LocalDate get() = LocalDate.parse(day)
}

/**
 * Where the weight is going, in kilos a week.
 *
 * @param margin how far off [perWeek] may be, to each side.
 */
data class Trend(val perWeek: Double, val margin: Double) {
    /** Whether it says anything yet. Otherwise it is only water coming and going. */
    val moving get() = abs(perWeek) > margin
}

/**
 * What the times on the scale say. A single day swings by a kilo without anything having changed, so what
 * counts is the average of a week and the trend. The server does the same sums, see `trend` in
 * `server/food/ferramentas`.
 */
class Weights(all: List<WeighIn>) {
    val all = all.sortedBy { it.day }
    private val points = this.all.map { it.date to it.kg }
    val last get() = all.lastOrNull()

    fun on(day: LocalDate): Double? = points.find { it.first == day }?.second

    /** The average of the seven days that end on [day], or null without a time on the scale in them. */
    fun week(day: LocalDate): Double? =
        points.filter { (date) -> date <= day && date > day.minusDays(7) }.takeIf { it.isNotEmpty() }?.map { it.second }?.average()

    /** What somebody weighs now: the week that ended the last time they stepped on the scale. */
    fun now(today: LocalDate): Double? = points.lastOrNull { it.first <= today }?.let { week(it.first) }

    /** How many times on the scale the trend can count on. */
    fun recent(today: LocalDate) = points.count { (date) -> date <= today && date > today.minusDays(TREND_DAYS) }

    fun trend(today: LocalDate): Trend? {
        val from = today.minusDays(TREND_DAYS - 1)
        val inside = points.filter { (date) -> date in from..today }.map { (date, kg) -> ChronoUnit.DAYS.between(from, date).toDouble() to kg }
        if (inside.size < ENOUGH || inside.last().first - inside.first().first < 10) return null
        val (days, kilos) = inside.unzip()
        val middle = days.average()
        val mean = kilos.average()
        val spread = days.sumOf { (it - middle) * (it - middle) }
        val perDay = inside.sumOf { (x, y) -> (x - middle) * (y - mean) } / spread
        val left = inside.sumOf { (x, y) -> (y - mean - perDay * (x - middle)).let { it * it } }
        // Nobody's scale is steadier than half a percent.
        val noise = max(sqrt(left / (inside.size - 2)), mean * 0.005)
        return Trend(perDay * 7, 2 * noise / sqrt(spread) * 7)
    }

    companion object {
        const val TREND_DAYS = 28L
        const val ENOUGH = 4

        /** What a scale shows. */
        val Scale = Number(35.0..250.0, 0.1, start = 75.0, say = ::weighed)
    }
}

/** Always with the tenth, as scales do, so that numbers under each other line up. */
fun weighed(kg: Double) = "${"%.1f".format(Portuguese, kg)}\u00A0kg"

/** "-0,4 kg por semana", rounded to what the trend can tell. */
fun Trend.say(): String = if (!moving) "Peso parado" else "${if (perWeek > 0) "+" else "−"}${kilos(Math.round(abs(perWeek) * 10) / 10.0)} por semana"

/** The weight in words for the coach, who gets the trend and not the number of the day. */
fun Weights.words(today: LocalDate): String? {
    val now = now(today) ?: return null
    val trend = trend(today)
    val going = if (trend == null) "ainda sem tendência" else "${"%+.2f".format(Locale.US, trend.perWeek)} kg por semana, margem ${trend.margin.let { Math.round(it * 100) / 100.0 }.formatted()}"
    return "Peso (média da semana): ${kilos(Math.round(now * 10) / 10.0)}, $going"
}

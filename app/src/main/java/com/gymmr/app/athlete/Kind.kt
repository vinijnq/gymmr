package com.gymmr.app.athlete

import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * A kind of answer: what is allowed, how it is stored, how it reads and how to ask the AI for it.
 * [read] is the only way in, whether from the phone's storage or from the AI, and refuses anything off.
 */
sealed class Kind<T : Any> {
    abstract val schema: JsonObject

    /** What [read] takes, in words, for the AI to fix what was refused. */
    abstract val expects: String
    abstract fun read(json: JsonElement): T?
    abstract fun write(value: T): JsonElement
    abstract fun say(value: T): String
}

class Number(
    val range: ClosedFloatingPointRange<Double>,
    val step: Double,
    /** Common answers. With none, the control is a ruler. */
    val presets: List<Double> = emptyList(),
    /** Where the ruler starts. */
    val start: Double = range.start,
    private val say: (Double) -> String,
) : Kind<Double>() {
    override val schema = buildJsonObject {
        put("type", if (step % 1.0 == 0.0) "integer" else "number")
        put("minimum", range.start)
        put("maximum", range.endInclusive)
    }

    override val expects = "um número de ${range.start.formatted()} a ${range.endInclusive.formatted()}, sem aspas"

    fun snap(value: Double) = ((value / step).roundToInt() * step).coerceIn(range)

    override fun read(json: JsonElement) =
        (json as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it in range }?.let(::snap)

    override fun write(value: Double) = JsonPrimitive(value)
    override fun say(value: Double) = say.invoke(value)
}

/** One of a list, in the words people see. The name of the entry is what gets stored. */
interface Option {
    val name: String
    val label: String
}

private fun JsonObjectBuilder.oneOf(options: List<Option>) {
    put("type", "string")
    putJsonArray("enum") { options.forEach { add(it.name) } }
}

private val JsonElement.text get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

class Choice<T : Option>(val options: List<T>) : Kind<T>() {
    override val schema = buildJsonObject { oneOf(options) }
    override val expects = "uma destas: ${options.joinToString { it.name }}"
    override fun read(json: JsonElement) = options.find { it.name == json.text }
    override fun write(value: T) = JsonPrimitive(value.name)
    override fun say(value: T) = value.label
}

/** Up to [max] of a list, the first one being the most important. */
class Choices<T : Option>(val options: List<T>, val max: Int) : Kind<List<T>>() {
    override val schema = buildJsonObject {
        put("type", "array")
        putJsonObject("items") { oneOf(options) }
    }

    override val expects = "uma lista de 1 a $max destas, a principal primeiro: ${options.joinToString { it.name }}"

    override fun read(json: JsonElement): List<T>? = (json as? JsonArray)
        ?.map { item -> options.find { it.name == item.text } ?: return null }
        ?.distinct()?.takeIf { it.size in 1..max }

    override fun write(value: List<T>) = JsonArray(value.map { JsonPrimitive(it.name) })
    override fun say(value: List<T>) = value.joinToString(", ") { it.label }
}

/** Short free answers. An empty list is an answer too: there is [none]. */
class Words(val none: String) : Kind<List<String>>() {
    override val schema = buildJsonObject {
        put("type", "array")
        putJsonObject("items") { put("type", "string") }
    }

    override val expects = "uma lista de textos curtos, ou [] se a pessoa disse que não tem"

    /**
     * Adds to what is there. More about the same thing takes its place: "Joelho" gives way to "Joelho, dói
     * correndo".
     */
    fun merge(old: List<String>, new: List<String>) = new.fold(old) { all, item ->
        val same = all.indexOfFirst { it.contains(item, ignoreCase = true) || item.contains(it, ignoreCase = true) }
        when {
            same < 0 -> all + item
            item.length > all[same].length -> all.toMutableList().also { it[same] = item }
            else -> all
        }
    }.take(MAX_WORDS)

    override fun read(json: JsonElement): List<String>? = (json as? JsonArray)
        ?.map { it.text?.trim()?.take(MAX_LENGTH) ?: return null }
        ?.filter { it.isNotEmpty() }?.distinctBy { it.lowercase(Portuguese) }?.take(MAX_WORDS)

    override fun write(value: List<String>) = JsonArray(value.map(::JsonPrimitive))
    override fun say(value: List<String>) = if (value.isEmpty()) none else value.joinToString(", ")

    private companion object {
        const val MAX_WORDS = 100
        const val MAX_LENGTH = 1_000
    }
}

data object Note : Kind<String>() {
    override val schema = buildJsonObject { put("type", "string") }
    override val expects = "uma frase curta"
    override fun read(json: JsonElement) = json.text?.trim()?.take(5_000)?.takeIf { it.isNotEmpty() }
    override fun write(value: String) = JsonPrimitive(value)
    override fun say(value: String) = value
}

/** A month from now on, up to three years ahead. */
class Deadline(private val now: () -> YearMonth = YearMonth::now) : Kind<YearMonth>() {
    override val schema = buildJsonObject {
        put("type", "string")
        put("description", "Mês no formato AAAA-MM")
    }

    override val expects = "um mês depois do atual e até daqui a três anos, no formato AAAA-MM"

    override fun read(json: JsonElement) = try {
        json.text?.let(YearMonth::parse)?.takeIf { it > now() && it <= now().plusYears(3) }
    } catch (_: DateTimeParseException) {
        null
    }

    fun inMonths(months: Int): YearMonth = now().plusMonths(months.toLong())
    fun monthsUntil(value: YearMonth) = ChronoUnit.MONTHS.between(now(), value).toInt()
    override fun write(value: YearMonth) = JsonPrimitive(value.toString())
    override fun say(value: YearMonth): String = "Até ${value.format(MonthName)}"

    private companion object {
        val MonthName: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Portuguese)
    }
}

enum class Availability(override val label: String) : Option { Yes("Dá"), Maybe("Talvez"), No("Nunca") }

/** Seven days, Monday first. */
data object Week : Kind<List<Availability>>() {
    private val Short = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")

    override val schema = buildJsonObject {
        put("type", "array")
        put("description", "Sete itens, de segunda a domingo")
        putJsonObject("items") { oneOf(Availability.entries) }
    }

    override val expects = "sete itens, de segunda a domingo, cada um ${Availability.entries.joinToString(" ou ") { it.name }}"

    override fun read(json: JsonElement): List<Availability>? = (json as? JsonArray)?.takeIf { it.size == 7 }
        ?.map { day -> Availability.entries.find { it.name == day.text } ?: return null }

    override fun write(value: List<Availability>) = JsonArray(value.map { JsonPrimitive(it.name) })

    override fun say(value: List<Availability>) = Availability.entries.mapNotNull { availability ->
        val days = value.indices.filter { value[it] == availability }.map { Short[it] }
        if (days.isEmpty()) null else "${availability.label}: ${days.joinToString(", ")}"
    }.joinToString(". ")
}

enum class BigLift(override val label: String) : Option {
    BenchPress("Supino reto"), Squat("Agachamento livre"), Deadlift("Levantamento terra"),
    ShoulderPress("Desenvolvimento"), Row("Remada curvada"), LegPress("Leg press"),
}

data class Lift(val exercise: BigLift, val kg: Double, val reps: Int)

/** What somebody lifts today, at most once per exercise. */
data object Lifts : Kind<List<Lift>>() {
    val Kilos = 0.0..500.0
    val Reps = 1..50

    override val schema = buildJsonObject {
        put("type", "array")
        putJsonObject("items") {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("exercise") { oneOf(BigLift.entries) }
                putJsonObject("kg") { put("type", "number") }
                putJsonObject("reps") { put("type", "integer") }
            }
            putJsonArray("required") { add("exercise"); add("kg"); add("reps") }
            put("additionalProperties", false)
        }
    }

    override val expects = "uma lista com exercise (${BigLift.entries.joinToString { it.name }}), kg de 0 a 500 e reps de 1 a 50. Sem carga ou sem repetições, não anota"

    override fun read(json: JsonElement): List<Lift>? = (json as? JsonArray)?.map { item ->
        val lift = item as? JsonObject ?: return null
        Lift(
            BigLift.entries.find { it.name == lift["exercise"]?.text } ?: return null,
            lift.number("kg")?.takeIf { it in Kilos } ?: return null,
            lift.number("reps")?.toInt()?.takeIf { it in Reps } ?: return null,
        )
    }?.distinctBy { it.exercise }?.takeIf { it.isNotEmpty() }

    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull

    override fun write(value: List<Lift>) = JsonArray(
        value.map {
            buildJsonObject {
                put("exercise", it.exercise.name)
                put("kg", it.kg)
                put("reps", it.reps)
            }
        },
    )

    override fun say(value: List<Lift>) = value.joinToString(", ") { "${it.exercise.label} ${kilos(it.kg)} × ${it.reps}" }
}

/** "2 anos e 3 meses" */
fun months(count: Int): String {
    val years = count / 12
    val rest = count % 12
    return listOfNotNull(
        if (years > 0) "$years ${if (years == 1) "ano" else "anos"}" else null,
        if (rest > 0 || years == 0) "$rest ${if (rest == 1) "mês" else "meses"}" else null,
    ).joinToString(" e ")
}

internal fun hours(value: Double) = "${value.formatted()} horas"

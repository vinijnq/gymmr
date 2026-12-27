package com.gymmr.app.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Choice
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Deadline
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Lift
import com.gymmr.app.athlete.Lifts
import com.gymmr.app.athlete.Note
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Option
import com.gymmr.app.athlete.Week
import com.gymmr.app.athlete.Words
import com.gymmr.app.athlete.months
import com.gymmr.app.home.DayNames
import com.gymmr.app.home.formatted
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import java.time.YearMonth

/**
 * The control that fits a [field], whatever it holds. Picking one of a few answers right away, and anything
 * that takes more than a tap has a button to say it is ready.
 */
@Composable
@Suppress("UNCHECKED_CAST") // Each kind only ever deals in its own type of value.
fun <T : Any> Answer(field: Field<T>, value: T?, accent: Color, onAnswer: (T) -> Unit, ready: String = "Pronto") {
    fun answer(any: Any) = onAnswer(any as T)

    when (val kind = field.kind) {
        is Number -> if (kind.presets.isEmpty()) {
            RulerAnswer(field.label, kind, value as Double?, accent, ready, ::answer)
        } else {
            Chips(kind.presets, { kind.say(it) }, { it == value }, accent, ::answer)
        }
        is Choice<*> -> Chips(kind.options, { (it as Option).label }, { it == value }, accent, ::answer)
        is Choices<*> -> SeveralAnswer(kind, value as List<*>?, accent, ready, ::answer)
        is Deadline -> Chips(listOf(3, 6, 12, 24), ::months, { it == (value as YearMonth?)?.let(kind::monthsUntil) }, accent) { answer(kind.inMonths(it)) }
        is Week -> WeekAnswer(value as List<Availability>? ?: AnyDay, ready, ::answer)
        is Lifts -> LiftsAnswer((value as List<Lift>?).orEmpty(), ready, ::answer)
        is Words -> WordsAnswer(kind, (value as List<String>?).orEmpty(), ready, ::answer)
        is Note -> NoteAnswer((value as String?).orEmpty(), ready, ::answer)
    }
}

val AnyDay = List(7) { Availability.Yes }

@Composable
private fun Ready(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Button(text, onClick, Modifier.fillMaxWidth(), enabled = enabled)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(options: List<T>, label: (T) -> String, selected: (T) -> Boolean, accent: Color, onPick: (T) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option -> Chip(label(option), { onPick(option) }, selected = selected(option), accent = accent) }
    }
}

@Composable
private fun WeekAnswer(value: List<Availability>, ready: String, onAnswer: (Any) -> Unit) {
    var days by remember { mutableStateOf(value) }
    Column {
        WeekPicker(days) { days = it }
        Ready(ready) { onAnswer(days) }
    }
}

@Composable
private fun RulerAnswer(label: String, kind: Number, value: Double?, accent: Color, ready: String, onAnswer: (Any) -> Unit) {
    var draft by remember(kind) { mutableStateOf(value ?: kind.start) }
    Column {
        Ruler(label, kind, draft, accent, { draft = it })
        Ready(ready) { onAnswer(draft) }
    }
}

@Composable
private fun SeveralAnswer(kind: Choices<*>, value: List<*>?, accent: Color, ready: String, onAnswer: (Any) -> Unit) {
    var picked by remember(kind) { mutableStateOf(value.orEmpty()) }
    Column {
        Chips<Any>(kind.options, { (it as Option).label }, { it in picked }, accent) {
            // "Nenhuma" and something else cannot both be true.
            fun none(one: Any?) = (one as? Option)?.name == "None"
            picked = if (none(it)) listOf(it) else picked.filterNot(::none).toggle(it, kind.max)
        }
        Ready(ready, enabled = picked.isNotEmpty()) { onAnswer(picked) }
    }
}

/** Adds or removes, and once full lets go of the last one picked. */
fun <T> List<T>.toggle(item: T, max: Int): List<T> = when {
    item in this -> this - item
    size < max -> this + item
    else -> dropLast(1) + item
}

/** The week as seven little windows: lit when it works, dim when maybe, dark when it never does. */
@Composable
fun WeekPicker(days: List<Availability>, onChange: (List<Availability>) -> Unit) {
    // Seven columns have no room for larger letters. Screen readers get the whole words.
    val small = Type.Small.copy(fontSize = Type.Small.fontSize * 0.86f / LocalDensity.current.fontScale.coerceAtLeast(1f), textAlign = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        days.forEachIndexed { index, day ->
            Column(
                Modifier
                    .weight(1f)
                    .pressable(shape = DayShape, label = "Mudar") {
                        val next = Availability.entries[(day.ordinal + 1) % Availability.entries.size]
                        onChange(days.toMutableList().also { it[index] = next })
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = DayNames[index]
                        stateDescription = day.label
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(DayNames[index].take(3), style = small)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().height(84.dp).clip(DayShape).background(Colors.Card)
                        .border(1.dp, if (day == Availability.Yes) Color.White.copy(alpha = 0.5f) else Colors.Border, DayShape),
                    Alignment.Center,
                ) {
                    if (day == Availability.No) {
                        Box(Modifier.width(12.dp).height(2.dp).background(Colors.Gray))
                    } else {
                        PixelScene(
                            if (day == Availability.Yes) Scene.Sunset else Scene.Night,
                            Modifier.fillMaxSize().padding(1.dp).clip(DayShape).graphicsLayer { alpha = if (day == Availability.Yes) 1f else 0.6f },
                            sun = { if (day == Availability.Yes) 0.8f else 0.2f }, pixel = 1.5.dp, animated = false,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(day.label, style = small.copy(color = if (day == Availability.Yes) Colors.White else Colors.Gray))
            }
        }
    }
}

private val DayShape = RoundedCornerShape(10.dp)

/** Loads are typed, since going from 0 to 100 in steps takes forever. */
@Composable
private fun LiftsAnswer(value: List<Lift>, ready: String, onAnswer: (Any) -> Unit) {
    val drafts = remember {
        mutableStateMapOf<BigLift, Pair<String, String>>().apply { value.forEach { put(it.exercise, it.kg.formatted() to it.reps.toString()) } }
    }
    val lifts = BigLift.entries.mapNotNull { exercise ->
        val (kg, reps) = drafts[exercise] ?: return@mapNotNull null
        Lift(
            exercise,
            kg.replace(',', '.').toDoubleOrNull()?.takeIf { it in Lifts.Kilos } ?: return@mapNotNull null,
            reps.toIntOrNull()?.takeIf { it in Lifts.Reps } ?: return@mapNotNull null,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BigLift.entries.forEach { exercise ->
            val (kg, reps) = drafts[exercise] ?: ("" to "")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(exercise.label, Modifier.weight(1f), Type.Strong)
                TextInput(kg, { drafts[exercise] = it.take(5) to reps }, "kg", Modifier.width(84.dp), keyboard = KeyboardType.Decimal)
                TextInput(reps, { drafts[exercise] = kg to it.take(2) }, "reps", Modifier.width(76.dp), keyboard = KeyboardType.Number)
            }
        }
        Ready(ready, enabled = lifts.isNotEmpty()) { onAnswer(lifts) }
    }
}

@Composable
private fun WordsAnswer(kind: Words, value: List<String>, ready: String, onAnswer: (Any) -> Unit) {
    var items by remember { mutableStateOf(value) }
    var typing by remember { mutableStateOf("") }
    fun all() = (items + typing.trim()).filter(String::isNotEmpty)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item, Modifier.weight(1f))
                IconButton(Icons.Close, "Tirar $item", { items = items - item })
            }
        }
        TextInput(typing, { typing = it }, "Adicionar", Modifier.fillMaxWidth(), onDone = {
            items = all()
            typing = ""
        })
        Ready(if (all().isEmpty()) kind.none else ready) { onAnswer(all()) }
    }
}

@Composable
private fun NoteAnswer(value: String, ready: String, onAnswer: (Any) -> Unit) {
    var text by remember { mutableStateOf(value) }
    Column {
        TextInput(text, { text = it }, "Escreva uma mensagem", Modifier.fillMaxWidth(), singleLine = false)
        Ready(ready, enabled = text.isNotBlank()) { onAnswer(text.trim()) }
    }
}

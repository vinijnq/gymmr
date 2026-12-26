package com.gymmr.app.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.home.formatted
import com.gymmr.app.onboarding.Chips
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The four that a day usually has, by when they are eaten. */
private val MealNames = listOf("Café da manhã", "Almoço", "Lanche", "Janta")

private fun mealAt(hour: Int) = when (hour) {
    in 4..10 -> MealNames[0]
    in 11..14 -> MealNames[1]
    in 15..18 -> MealNames[2]
    else -> MealNames[3]
}

private fun List<Nutrients>.sum() = fold(Nutrients(), Nutrients::plus)

/** What is in a meal, with every amount there to be put right. */
@Composable
fun MealSheet(meal: Meal, kitchen: Kitchen, accent: Color, onClose: () -> Unit, onDrop: () -> Unit) {
    val grams = remember(meal) { mutableStateListOf(*meal.items.map { it.grams }.toTypedArray()) }
    val kcal = meal.items.indices.sumOf { index -> meal.items[index].let { if (it.grams > 0) it.kcal * grams[index] / it.grams else 0.0 } }.roundToInt()
    val changed = meal.items.indices.any { meal.items[it].grams != grams[it] }
    Sheet(meal.name.replaceFirstChar(Char::uppercase), onClose) {
        Text("${kcal.formatted()} kcal", style = Type.Strong)
        if (!changed && meal.high - meal.low >= 40) {
            Text("Pode ser de ${meal.low.formatted()} a ${meal.high.formatted()}. Acerta as gramas e a conta fica mais justa.", style = Type.Small)
        }
        Spacer(Modifier.height(14.dp))
        meal.items.forEachIndexed { index, item ->
            if (index > 0) Divider(Modifier.padding(vertical = 10.dp))
            AmountRow(item.name, item.guess, grams[index], accent) { grams[index] = it }
        }
        kitchen.hitch?.let { HitchCard(it.text, Modifier.padding(top = 14.dp)) }
        Spacer(Modifier.height(18.dp))
        Button("Salvar", { kitchen.change(meal, grams.toList(), onClose) }, Modifier.fillMaxWidth(), enabled = changed && !kitchen.busy)
        Row {
            TextButton("Apagar refeição", onDrop)
            TextButton("Fechar", onClose)
        }
    }
}

private val Eaten.guess get() = when (sure) {
    "foto" -> "olhando a foto"
    "chute" -> "no chute"
    else -> null
}

/** Grams to nudge or to type. Zero takes it out. */
@Composable
private fun AmountRow(name: String, note: String?, grams: Double, accent: Color, onChange: (Double) -> Unit) {
    val step = if (grams <= 30) 5 else 10
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), Type.Strong.copy(color = if (grams > 0) Colors.White else Colors.Gray))
            if (grams <= 0) Text("sai", style = Type.Small) else if (note != null) Text(note, style = Type.Small.copy(color = accent))
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(Icons.Minus, "Menos $name", { onChange((grams - step).coerceAtLeast(0.0)) })
            // What is typed may be empty for a moment, on the way to another number.
            var typed by remember { mutableStateOf(grams.roundToInt().toString()) }
            LaunchedEffect(grams) { if ((typed.toIntOrNull() ?: 0) != grams.roundToInt()) typed = grams.roundToInt().toString() }
            TextInput(
                typed, { typed = it.filter(Char::isDigit).take(4); onChange((typed.toDoubleOrNull() ?: 0.0).coerceAtMost(MOST_GRAMS)) },
                "Gramas de $name", Modifier.width(92.dp), Type.Strong.copy(textAlign = TextAlign.Center), KeyboardType.Number,
            )
            IconButton(Icons.Plus, "Mais $name", { onChange((grams + step).coerceAtMost(MOST_GRAMS)) })
            Text("gramas", style = Type.Small)
        }
    }
}

private class Picked(val food: Food, grams: Double) {
    var grams by mutableDoubleStateOf(grams)
    val total get() = with(food) { Nutrients((kcal * grams / 100).roundToInt(), protein * grams / 100, carbs * grams / 100, fat * grams / 100) }
}

/** Writes a meal down straight from the table, which needs the server but not the AI. */
@Composable
fun SearchSheet(kitchen: Kitchen, day: LocalDate, accent: Color, onClose: () -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<Found?>(null) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(mealAt(LocalTime.now().hour)) }
    val picked = remember { mutableStateListOf<Picked>() }
    LaunchedEffect(words) {
        if (words.trim().length < 2) {
            found = null
            return@LaunchedEffect
        }
        delay(TYPING_MILLIS)
        kitchen.search(words.trim()).onSuccess { found = it; trouble = null }.onFailure { found = null; trouble = it.message }
    }
    Sheet("Procurar na tabela", onClose) {
        TextInput(words, { words = it.take(1_000) }, "Arroz, feijão, banana", Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        trouble?.let { HitchCard(it, Modifier.padding(bottom = 10.dp)) }
        found?.let { result ->
            if (result.note.isNotEmpty() || result.foods.isEmpty()) Text("Não achei igual. Tenta um nome mais simples, ou o mais parecido.", style = Type.Small)
            result.foods.take(MOST_FOUND).forEach { food ->
                Row(
                    Modifier.fillMaxWidth().pressable(label = "Pôr na refeição") {
                        if (picked.none { it.food.id == food.id }) picked += Picked(food, food.sizes.firstOrNull()?.grams ?: 100.0)
                        words = ""
                    }.semantics(mergeDescendants = true) {}.padding(vertical = 11.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Text(food.name, Modifier.weight(1f))
                    Text("${food.kcal.roundToInt()} kcal em 100\u00A0g", style = Type.Small)
                }
                Divider()
            }
        }
        if (picked.isEmpty()) {
            TextButton("Fechar", onClose, Modifier.padding(top = 6.dp))
            return@Sheet
        }
        Spacer(Modifier.height(10.dp))
        picked.toList().forEach { one ->
            key(one.food.id) {
                AmountRow(one.food.name, null, one.grams, accent) { if (it <= 0) picked.remove(one) else one.grams = it }
                if (one.food.sizes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Chips(one.food.sizes, { it.name }, { it.grams == one.grams }, accent) { one.grams = it.grams }
                }
                Divider(Modifier.padding(vertical = 14.dp))
            }
        }
        Chips(MealNames, { it }, { it == name }, accent) { name = it }
        Spacer(Modifier.height(14.dp))
        kitchen.hitch?.let { HitchCard(it.text, Modifier.padding(bottom = 14.dp)) }
        val total = picked.map { it.total }.sum()
        Button(
            "Anotar ${total.kcal.formatted()} kcal", { kitchen.write(day, name, picked.map { Amount(it.food.id, it.grams) }, onClose) },
            Modifier.fillMaxWidth(), enabled = !kitchen.busy,
        )
        TextButton("Fechar", onClose)
    }
}

private const val MOST_GRAMS = 3_000.0
private const val MOST_FOUND = 8
private const val TYPING_MILLIS = 350L

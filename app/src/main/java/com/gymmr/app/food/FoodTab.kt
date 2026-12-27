package com.gymmr.app.food

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Reason
import com.gymmr.app.coach.Talk
import com.gymmr.app.coach.Voice
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import com.gymmr.app.onboarding.Chips
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.card
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

val FoodScene = Scene.Valley

/** Where somebody can go from what they eat. */
class FoodActions(val onWeight: () -> Unit, val onWeigh: () -> Unit, val onHealth: () -> Unit, val onBuild: () -> Unit, val onReview: () -> Unit)

/** What was eaten on a day, next to what the diet asks for if there is one. */
class Plate(val pantry: Pantry, val day: LocalDate) {
    val meals = pantry.on(day)
    val goals = pantry.goals
    val eaten = meals.fold(Nutrients()) { sum, meal -> sum + meal.total }
    val left = goals?.let { it.kcal - eaten.kcal }
    val fraction = goals?.let { (eaten.kcal / it.kcal.toFloat()).coerceIn(0f, 1f) } ?: 0f

    /** Name, grams eaten and, with a diet, grams it asks for. */
    val macros = listOf(
        Triple("Proteína", eaten.protein, goals?.protein), Triple("Carbo", eaten.carbs, goals?.carbs), Triple("Gordura", eaten.fat, goals?.fat),
    )
}

/** The diet: today's food, how to write more of it down, the menu and the goals. */
@Composable
fun FoodTab(store: AthleteStore, kitchen: Kitchen, voice: Voice?, today: LocalDate, actions: FoodActions) {
    val scope = rememberCoroutineScope()
    val talk = remember(store, voice) { Talk(voice, scope, store) }
    LifecycleStartEffect(talk) { onStopOrDispose { talk.hush() } }
    val off = store.off
    when {
        !store.pantry.agreed -> Welcome(store, kitchen, today, actions, off)
        off != null -> WithoutNumbers(off, store, kitchen, talk, actions)
        else -> Diary(store, kitchen, talk, today, actions)
    }
}

/** A landscape and a column under it, with somewhere to talk always in reach. */
@Composable
private fun Valley(sun: Float, footer: (@Composable ColumnScope.() -> Unit)?, tall: Dp = 230.dp, content: @Composable ColumnScope.() -> Unit) {
    val height by animateFloatAsState(sun, tween(700), label = "sun")
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
            val landscape = (maxHeight * 0.28f).coerceIn(100.dp, tall)
            Column(Modifier.verticalScroll(scroll)) {
                PixelScene(FoodScene, Modifier.fillMaxWidth().height(landscape), sun = { height }, ceiling = 48.dp)
                Column(Modifier.align(Alignment.CenterHorizontally).column().padding(top = 12.dp, bottom = Space.Section), content = content)
            }
            StatusBarScrim { scroll.value }
        }
        if (footer != null) Column(Modifier.column().padding(vertical = 12.dp), content = footer)
    }
}

/** Before the first yes, nothing of this leaves the phone. */
@Composable
private fun Welcome(store: AthleteStore, kitchen: Kitchen, today: LocalDate, actions: FoodActions, off: Off?) {
    Valley(sun = 0.2f, footer = null, tall = 260.dp) {
        Text(if (off == null) "Comida de verdade" else "Comer bem, sem conta", Modifier.semantics { heading() }, Type.Display)
        Spacer(Modifier.height(8.dp))
        Text(
            if (off == null) "Conta o que tu comeu falando, escrevendo ou com uma foto. Eu somo, monto a dieta e ajusto conforme teu peso." else off.words,
            style = Type.Muted,
        )
        Spacer(Modifier.height(18.dp))
        Consent()
        Spacer(Modifier.height(18.dp))
        kitchen.hitch?.let { HitchCard(it.text, Modifier.padding(bottom = 14.dp)) }
        Button("Aceito, bora", kitchen::agree, Modifier.fillMaxWidth(), enabled = kitchen.hasServer && !kitchen.busy)
        if (!kitchen.hasServer) Text(Hitch.NoServer.text, Modifier.padding(top = 10.dp), Type.Small)
        Spacer(Modifier.height(28.dp))
        if (off == null) WeightCard(store.pantry.scale, today, actions.onWeight, actions.onWeigh) else WayBack(off, store, actions)
    }
}

@Composable
private fun Diary(store: AthleteStore, kitchen: Kitchen, talk: Talk, today: LocalDate, actions: FoodActions) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val day = today.minusDays(back.toLong())
    val pantry = store.pantry
    val plate = remember(pantry, day) { Plate(pantry, day) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val accent = FoodScene.accent
    fun say(text: String, photo: String?) = kitchen.say(kitchen.log, text, photo, if (back == 0) "" else "(Sobre o dia $day.)")

    Box(Modifier.fillMaxSize()) {
        Valley(
            plate.fraction,
            footer = {
                Answers(kitchen, accent)
                Composer(kitchen.log, talk, if (back == 0) "O que tu comeu?" else "O que tu comeu ${day.named(today)}?", accent, photos = true, onSay = ::say)
            },
        ) {
            DayPicker(day, today) { back = ChronoUnit.DAYS.between(it, today).toInt().coerceIn(0, DAYS_BACK) }
            Spacer(Modifier.height(14.dp))
            Total(plate)
            kitchen.hitch?.let { if (open == null && !searching) HitchCard(it.text, Modifier.padding(top = 18.dp)) }
            Spacer(Modifier.height(24.dp))
            Meals(plate, onOpen = { open = it.id }) { store.pantry = store.pantry.close(day, it) }
            Spacer(Modifier.height(12.dp))
            Button("Procurar na tabela", { kitchen.hitch = null; searching = true }, Modifier.fillMaxWidth(), outlined = true)
            Spacer(Modifier.height(28.dp))
            if (pantry.menu.isNotEmpty()) {
                MenuCard(pantry.menu, accent, ate = { menuDay, meal -> kitchen.ate(day, menuDay, meal) }, busy = kitchen.busy) { menuDay, meal -> kitchen.eat(day, menuDay, meal) }
                Spacer(Modifier.height(20.dp))
            }
            GoalsCard(pantry.goals, today, actions)
            Spacer(Modifier.height(20.dp))
            WeightCard(pantry.scale, today, actions.onWeight, actions.onWeigh)
            Spacer(Modifier.height(20.dp))
            TextButton("Minhas respostas de saúde", actions.onHealth)
            Credit()
        }
        pantry.meals.find { it.id == open }?.let { meal ->
            MealSheet(meal, kitchen, accent, onClose = { open = null; kitchen.hitch = null }) {
                store.pantry = store.pantry.drop(meal)
                open = null
            }
        }
        if (searching) SearchSheet(kitchen, day, accent) { searching = false; kitchen.hitch = null }
    }
}

/** What came of the last thing that was said, until it is put away. */
@Composable
private fun Answers(kitchen: Kitchen, accent: Color) {
    val table = kitchen.log
    if (table.lines.isEmpty() && !table.thinking && table.hitch == null) return
    val scroll = rememberScrollState()
    LaunchedEffect(table.saying, table.lines.size, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).card().padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 14.dp)) {
        Box(Modifier.weight(1f).padding(top = 10.dp).heightIn(max = 220.dp).verticalScroll(scroll)) {
            TableView(table, kitchen, accent, from = (table.lines.indexOfLast { it.mine }).coerceAtLeast(0))
        }
        if (!table.thinking) IconButton(Icons.Close, "Fechar resposta", { kitchen.startOver(table) }, color = Color.Transparent)
    }
}

/** What is left, or what was eaten when there is nothing to compare it with. */
@Composable
private fun Total(plate: Plate) {
    val left = plate.left
    Text("${abs(left ?: plate.eaten.kcal).formatted()} kcal", Modifier.semantics { heading() }, Type.Display)
    Text(
        when {
            left == null -> "anotadas. Com uma dieta montada eu digo quanto falta."
            left >= 0 -> "sobrando de ${plate.goals!!.kcal.formatted()}"
            else -> "acima de ${plate.goals!!.kcal.formatted()}. Um dia sozinho não muda nada."
        },
        style = Type.Muted,
    )
    Spacer(Modifier.height(18.dp))
    if (left != null) {
        val fraction by animateFloatAsState(plate.fraction, tween(700), label = "eaten")
        Bar(fraction, FoodScene.accent)
        Spacer(Modifier.height(18.dp))
    }
    Macros(plate)
}

@Composable
fun Macros(plate: Plate) {
    Row(Modifier.fillMaxWidth()) {
        plate.macros.forEach { (name, grams, target) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(name, style = Type.Small)
                Text(if (target != null) "${grams.roundToInt()} de ${target.roundToInt()}\u00A0g" else "${grams.roundToInt()}\u00A0g", style = Type.Strong)
            }
        }
    }
}

@Composable
private fun Meals(plate: Plate, onOpen: (Meal) -> Unit, onClose: (Boolean) -> Unit) {
    if (plate.meals.isEmpty()) {
        Text("Nada anotado ainda. Escreve, fala ou manda uma foto aí embaixo.", style = Type.Muted)
        return
    }
    val full = plate.pantry.isFull(plate.day)
    Card {
        plate.meals.forEach { meal ->
            Row(
                Modifier.fillMaxWidth().pressable(label = "Corrigir") { onOpen(meal) }.semantics(mergeDescendants = true) {}.padding(Space.CardInset, Space.RowInset),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(meal.name.replaceFirstChar(Char::uppercase), style = Type.Strong)
                    Text(meal.items.joinToString(", ") { it.name }, style = Type.Small)
                }
                Text(meal.total.kcal.formatted(), style = Type.Strong)
            }
            Divider()
        }
        Row(
            Modifier.fillMaxWidth().pressable(label = if (full) "Desmarcar" else "Marcar", role = Role.Checkbox) { onClose(!full) }
                .semantics(mergeDescendants = true) { toggleableState = if (full) ToggleableState.On else ToggleableState.Off }.padding(Space.CardInset, Space.RowInset),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Tick(full)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text("Anotei tudo desse dia", style = Type.Strong)
                Text("Só dia completo conta na hora de ajustar a dieta.", style = Type.Small)
            }
        }
    }
}

@Composable
private fun Tick(on: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(26.dp).background(if (on) FoodScene.accent else Color.Transparent, shape).border(1.5.dp, if (on) FoodScene.accent else Colors.Gray, shape),
        Alignment.Center,
    ) { if (on) Icon(Icons.Check, color = Colors.Black, size = 18.dp) }
}

/** What to eat, to be marked as eaten in one tap. */
@Composable
internal fun MenuCard(menu: List<MenuDay>, accent: Color, ate: (Int, Int) -> Boolean, busy: Boolean, onEat: ((Int, Int) -> Unit)?) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    val shown = at.coerceIn(menu.indices)
    Card {
        Column(Modifier.padding(Space.CardInset)) {
            Text("Cardápio", Modifier.semantics { heading() }, Type.Title)
            if (menu.size > 1) {
                Spacer(Modifier.height(12.dp))
                Chips(menu.indices.toList(), { menu[it].name }, { it == shown }, accent) { at = it }
            } else if (menu[0].name.isNotEmpty()) {
                Text(menu[0].name, style = Type.Small)
            }
        }
        menu[shown].meals.forEachIndexed { index, meal ->
            Divider()
            Column(Modifier.padding(Space.CardInset, Space.RowInset)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(listOf(meal.name.replaceFirstChar(Char::uppercase), meal.time).filter(String::isNotEmpty).joinToString(", "), Modifier.weight(1f), Type.Strong)
                    Text("${meal.total.kcal.formatted()} kcal", style = Type.Strong)
                }
                Spacer(Modifier.height(2.dp))
                meal.items.forEach { Text(listOf(it.name.replaceFirstChar(Char::uppercase), it.amount).filter(String::isNotEmpty).joinToString(", "), style = Type.Small) }
                if (meal.swap.isNotEmpty()) Text("Ou troca: ${meal.swap}", Modifier.padding(top = 4.dp), Type.Small.copy(color = accent))
                if (onEat != null) {
                    if (ate(shown, index)) {
                        Row(Modifier.defaultMinSize(minHeight = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Icon(Icons.Check, color = accent, size = 18.dp)
                            Text("Comido", style = Type.Strong.copy(color = accent))
                        }
                    } else {
                        Chip("Comi isso", { if (!busy) onEat(shown, index) }, Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalsCard(goals: DietGoals?, today: LocalDate, actions: FoodActions) {
    if (goals == null) {
        Card {
            Column(Modifier.padding(Space.CardInset)) {
                Text("Tua dieta", Modifier.semantics { heading() }, Type.Title)
                Text("Calorias, macros e um cardápio com comida que tu gosta, do teu objetivo e da tua rotina.", style = Type.Small)
                Spacer(Modifier.height(14.dp))
                Button("Montar dieta", actions.onBuild, Modifier.fillMaxWidth())
            }
        }
        return
    }
    val due = goals.reviewDue(today)
    Card {
        Column(Modifier.padding(Space.CardInset)) { GoalsText(goals) }
        Divider()
        Column(Modifier.padding(Space.CardInset)) {
            if (goals.review.isNotEmpty()) {
                Text(if (due) "Já dá pra revisar com o que tu anotou." else "Próxima revisão ${LocalDate.parse(goals.review).named(today)}.", style = Type.Small)
                Spacer(Modifier.height(12.dp))
            }
            Button("Revisar dieta", actions.onReview, Modifier.fillMaxWidth(), outlined = !due)
            TextButton("Montar outra do zero", actions.onBuild, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** The goals and what the AI had in mind when it picked them. */
@Composable
internal fun GoalsText(goals: DietGoals) {
    Text(goals.phaseName, Modifier.semantics { heading() }, Type.Title)
    Text(
        listOfNotNull(
            "${goals.kcal.formatted()} kcal por dia",
            goals.perWeek.takeIf { it != 0.0 }?.let { "${if (it > 0) "+" else "−"}${kilos(abs(it))} por semana" },
        ).joinToString(", "),
        style = Type.Muted,
    )
    Spacer(Modifier.height(12.dp))
    Text("Proteína ${goals.protein.roundToInt()}\u00A0g, carbo ${goals.carbs.roundToInt()}\u00A0g, gordura ${goals.fat.roundToInt()}\u00A0g", style = Type.Strong)
    if (goals.why.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(goals.why, style = Type.Small)
    }
}

/** Food without a single number, for whoever is better off that way. */
@Composable
private fun WithoutNumbers(off: Off, store: AthleteStore, kitchen: Kitchen, talk: Talk, actions: FoodActions) {
    val accent = FoodScene.accent
    val table = kitchen.log
    Valley(sun = 0.5f, tall = 260.dp, footer = {
        Composer(table, talk, "Pede uma ideia de comida", accent, photos = false) { text, _ -> kitchen.say(table, text) }
    }) {
        Text("Comer bem, sem conta", Modifier.semantics { heading() }, Type.Display)
        Spacer(Modifier.height(8.dp))
        Text(off.words, style = Type.Muted)
        Spacer(Modifier.height(20.dp))
        if (table.lines.isEmpty() && !table.thinking && table.hitch == null) {
            Chips(Ideas, { it }, { false }, accent) { kitchen.say(table, it) }
        } else {
            TableView(table, kitchen, accent)
        }
        Spacer(Modifier.height(28.dp))
        WayBack(off, store, actions)
    }
}

/** A wish is taken back with a tap, an answer about health by answering again, and an age only by waiting. */
@Composable
private fun WayBack(off: Off, store: AthleteStore, actions: FoodActions) {
    when (off.reason) {
        Reason.Asked.id -> TextButton("Quero ver os números de novo", { store.pantry = store.pantry.turn(true) })
        Reason.Minor.id -> Unit
        else -> TextButton("Rever minhas respostas de saúde", actions.onHealth)
    }
}

private val Ideas = listOf("Café da manhã rápido", "Lanche antes do treino", "Janta simples", "Marmita pra semana")

/** What the AI wrote for this person, or else something true for everybody with the same reason. */
private val Off.words get() = note.ifEmpty {
    when (reason) {
        Reason.Minor.id -> "Até os 18 eu não mexo com caloria nem com peso. Comida de verdade, várias vezes por dia, e treino já fazem o serviço."
        Reason.Pregnancy.id -> "Nessa fase quem cuida da tua alimentação é quem te acompanha. Aqui eu ajudo com ideia de comida."
        Reason.Eating.id -> "Aqui não tem número nenhum. Se a comida tá pesando na cabeça, conversar com quem cuida disso ajuda de verdade."
        Reason.Underweight.id -> "Agora não é hora de cortar nada. Um médico ou nutricionista olha isso contigo, e eu ajudo com ideia de comida."
        Reason.Illness.id -> "Com o que tu me contou, a conta fica com quem te acompanha. Eu ajudo com ideia de comida."
        else -> "Os números tão escondidos, como tu pediu. Eu ajudo com ideia de comida."
    }
}

/** TACO asks for its name wherever its numbers are. */
@Composable
private fun Credit() {
    Text(
        "Valores da TACO, Tabela Brasileira de Composição de Alimentos, 4ª edição, NEPA/UNICAMP, 2011. Foto e medida caseira são estimativa. Isso não substitui nutricionista.",
        Modifier.padding(top = 8.dp), Type.Small,
    )
}

/** The food on the way to other things, at the end of the day's page. */
@Composable
fun FoodCard(store: AthleteStore, today: LocalDate, onFood: () -> Unit) {
    val pantry = store.pantry
    val plate = remember(pantry, today) { Plate(pantry, today) }
    val off = store.off
    Card(Modifier.pressable(label = "Abrir dieta", shape = CardShape, onClick = onFood), Color(FoodScene.front)) {
        PixelScene(FoodScene, Modifier.fillMaxWidth().height(if (plate.goals != null && off == null) 150.dp else 96.dp), sun = { if (off != null) 0.5f else plate.fraction })
        Column(Modifier.padding(Space.CardInset)) {
            when {
                off != null -> {
                    Text("Ideia de comida", style = Type.Title)
                    Text("Me diz o que tem em casa e eu monto um prato.", style = Type.Muted)
                }
                plate.goals == null -> {
                    Text(if (plate.eaten.kcal > 0) "${plate.eaten.kcal.formatted()} kcal hoje" else "Tua dieta", style = Type.Title)
                    Text("Anota o que tu come e monta a dieta comigo.", style = Type.Muted)
                }
                else -> {
                    Total(plate)
                    // Written down by hand or marked in the menu, a lunch is a lunch.
                    pantry.menu.firstOrNull()?.meals?.find { planned -> plate.meals.none { it.name.equals(planned.name, ignoreCase = true) } }?.let { next ->
                        Spacer(Modifier.height(16.dp))
                        Text(listOf(next.name.replaceFirstChar(Char::uppercase), next.time).filter(String::isNotEmpty).joinToString(", "), style = Type.Strong)
                        Text(next.items.joinToString(", ") { it.name }, style = Type.Small)
                    }
                }
            }
        }
    }
}

/** The server keeps this many days, less one to be safe around midnight. */
private const val DAYS_BACK = 119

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import java.time.LocalDate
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
fun FoodTab(store: AthleteStore, kitchen: Kitchen, voice: Voice?, today: LocalDate, actions: FoodActions, bubble: @Composable () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val talk = remember(store, voice) { Talk(voice, scope, store) }
    LifecycleStartEffect(talk) { onStopOrDispose { talk.hush() } }
    val off = store.off
    if (!store.pantry.agreed || (off == null && store.pantry.needsSetup)) {
        Box(Modifier.fillMaxSize()) {
            if (!store.pantry.agreed) Welcome(store, kitchen, today, actions, off) else Setup(store, kitchen, today, actions)
            bubble()
        }
    } else key(off != null) { Diet(store, kitchen, talk, today, actions, off, bubble) }
}

/** The introduction and the initial choices share the same landscape. */
@Composable
private fun Valley(sun: Float, tall: Dp = 230.dp, content: @Composable ColumnScope.() -> Unit) {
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
    }
}

/** Before the first yes, nothing of this leaves the phone. */
@Composable
private fun Welcome(store: AthleteStore, kitchen: Kitchen, today: LocalDate, actions: FoodActions, off: Off?) {
    Valley(sun = 0.2f, tall = 260.dp) {
        Text(if (off == null) "Diário alimentar" else "Ideias de refeições", Modifier.semantics { heading() }, Type.Display)
        Spacer(Modifier.height(8.dp))
        Text(
            if (off == null) "Registre refeições por texto, voz ou foto. Use o histórico de peso e alimentação para ajustar o plano." else off.words,
            style = Type.Muted,
        )
        Spacer(Modifier.height(18.dp))
        Consent()
        Spacer(Modifier.height(18.dp))
        kitchen.hitch?.let { HitchCard(it.text, Modifier.padding(bottom = 14.dp)) }
        Button("Aceitar e continuar", kitchen::agree, Modifier.fillMaxWidth(), enabled = kitchen.hasServer && !kitchen.busy)
        if (!kitchen.hasServer) Text(Hitch.NoServer.text, Modifier.padding(top = 10.dp), Type.Small)
        Spacer(Modifier.height(28.dp))
        if (off == null) WeightCard(store.pantry.scale, today, actions.onWeight, actions.onWeigh) else WayBack(off, store, actions)
    }
}

@Composable
private fun Setup(store: AthleteStore, kitchen: Kitchen, today: LocalDate, actions: FoodActions) {
    Valley(sun = 0.3f) {
        Text("Como quer começar?", Modifier.semantics { heading() }, Type.Display)
        Spacer(Modifier.height(8.dp))
        Text("Monte um plano com metas e cardápio ou comece pelo diário de refeições.", style = Type.Muted)
        Spacer(Modifier.height(18.dp))
        kitchen.hitch?.let { HitchCard(it.text, Modifier.padding(bottom = 14.dp)) }
        Button("Montar dieta", actions.onBuild, Modifier.fillMaxWidth())
        TextButton("Conversar e pedir receitas", { store.pantry = store.pantry.copy(start = FoodStart.Chat) }, Modifier.align(Alignment.CenterHorizontally))
        TextButton("Registrar refeições", { store.pantry = store.pantry.copy(start = FoodStart.Diary) }, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(24.dp))
        WeightCard(store.pantry.scale, today, actions.onWeight, actions.onWeigh)
    }
}

private enum class Section(val label: String) { Diary("Diário"), Chat("Conversa"), Plan("Plano") }

/** Meals, conversation and menu share the selected date. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Diet(store: AthleteStore, kitchen: Kitchen, talk: Talk, today: LocalDate, actions: FoodActions, off: Off?, bubble: @Composable () -> Unit) {
    val hidden = off != null
    var section by rememberSaveable { mutableStateOf(if (hidden || store.pantry.start == FoodStart.Chat) Section.Chat else Section.Diary) }
    val typing = WindowInsets.isImeVisible
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val day = selected?.let(LocalDate::parse)?.coerceIn(today.minusDays(DAYS_BACK.toLong()), today) ?: today
    val pantry = store.pantry
    val plate = remember(pantry, day) { Plate(pantry, day) }
    val chats = kitchen.chats
    val table = chats.current(day, hidden)
    // Keep drafts across section changes. A recipe question must never become a diary entry.
    val mealDraft = remember(table) { Table(Skill.Log) }
    val mealPhoto = remember(table) { mutableStateOf<String?>(null) }
    val chatPhoto = remember(table) { mutableStateOf<String?>(null) }
    var history by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val accent = FoodScene.accent
    fun pick(date: LocalDate) {
        selected = date.takeUnless { it == today }?.toString()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Leave the meal composer and any open sheets above the coach button.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!typing) {
                        if (!hidden) FoodTabs(section) { section = it }
                        FoodDate(day, today, ::pick)
                    }
                    if (hidden || section == Section.Chat) {
                        if (!typing) {
                            Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton("Histórico", { history = true })
                                Spacer(Modifier.weight(1f))
                                TextButton("Nova conversa", { chats.new(day, hidden) }, color = accent)
                            }
                            Divider()
                        }
                        Conversation(table, kitchen, store, off, actions)
                    } else {
                        key(section, day) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.column().padding(top = 4.dp, bottom = 16.dp)) {
                                    kitchen.hitch?.let { if (open == null && !searching) HitchCard(it.text, Modifier.padding(bottom = 14.dp)) }
                                    if (section == Section.Diary) {
                                        Diary(store, plate, today, actions, onOpen = { open = it }, onPlan = { section = Section.Plan })
                                    } else {
                                        Plan(plate, today, kitchen, actions)
                                    }
                                }
                            }
                        }
                    }
                }
                bubble()
            }
            if (section != Section.Plan) {
                val diary = section == Section.Diary
                val separate = diary && table.ideasOnly
                val editor = if (separate) mealDraft else table
                Divider()
                Column(Modifier.column().padding(bottom = 10.dp)) {
                    if (diary) {
                        MealActions { kitchen.hitch = null; searching = true }
                    } else if (!hidden) {
                        LoggingSwitch(table)
                    } else {
                        Spacer(Modifier.height(10.dp))
                    }
                    key(editor) {
                        DisposableEffect(editor) { onDispose { talk.cancel() } }
                        val hint = when {
                            diary -> "O que você comeu?"
                            table.ideasOnly -> "Pedir uma ideia"
                            else -> "Escreva uma mensagem"
                        }
                        Composer(editor, talk, hint, accent, photoState = if (separate) mealPhoto else chatPhoto) { text, photo ->
                            val target = if (separate) chats.new(day, false).apply { ideasOnly = false } else table
                            section = Section.Chat
                            kitchen.say(target, text, photo)
                        }
                    }
                }
            }
        }
        if (history) FoodHistorySheet(chats, hidden, today, onClose = { history = false }) { chat ->
            pick(LocalDate.parse(chat.day))
            chats.select(chat)
            history = false
        }
        if (!hidden) {
            pantry.meals.find { it.id == open }?.let { meal ->
                MealSheet(meal, kitchen, accent, onClose = { open = null; kitchen.hitch = null }) {
                    store.pantry = store.pantry.drop(meal)
                    open = null
                }
            }
            if (searching) SearchSheet(kitchen, day, accent) { searching = false; kitchen.hitch = null }
        }
    }
}

@Composable
private fun FoodTabs(current: Section, onSelect: (Section) -> Unit) {
    Row(Modifier.column().selectableGroup()) {
        Section.entries.forEach { option ->
            val active = current == option
            Box(
                Modifier.weight(1f).pressable(role = Role.Tab) { onSelect(option) }
                    .semantics { selected = active }.defaultMinSize(minHeight = 52.dp),
                contentAlignment = Alignment.Center,
            ) {
                FitText(option.label, Type.Strong.copy(color = if (active) FoodScene.accent else Colors.Gray), Modifier.padding(vertical = 12.dp))
                if (active) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.55f).height(3.dp).background(FoodScene.accent, CircleShape))
            }
        }
    }
    Divider()
}

@Composable
private fun FoodDate(day: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    Row(Modifier.column().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val dateLabel = when (day) {
            today -> "Hoje, ${day.short()}"
            today.minusDays(1) -> "Ontem, ${day.short()}"
            else -> day.named(today).replaceFirstChar(Char::uppercase)
        }
        @Composable
        fun Arrow(label: String, enabled: Boolean, step: Long) {
            Box(
                Modifier.size(48.dp).pressable(enabled = enabled) { onPick(day.plusDays(step)) }
                    .semantics { contentDescription = label },
                Alignment.Center,
            ) {
                Icon(Icons.Back, Modifier.graphicsLayer { if (step > 0) rotationZ = 180f }, if (enabled) Colors.White else Colors.Empty, 19.dp)
            }
        }
        Arrow("Dia anterior", day > today.minusDays(DAYS_BACK.toLong()), -1)
        Text(dateLabel, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Type.Strong.copy(textAlign = TextAlign.Center))
        Arrow("Dia seguinte", day < today, 1)
    }
}

@Composable
private fun MealActions(onSearch: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val compact = maxWidth < 270.dp * LocalDensity.current.fontScale
        if (!compact) Text("Anotar refeição", Modifier.align(Alignment.CenterStart), Type.Strong)
        Row(Modifier.align(if (compact) Alignment.Center else Alignment.CenterEnd).pressable(onClick = onSearch).defaultMinSize(minHeight = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(Icons.Search, color = FoodScene.accent, size = 18.dp)
            Text("Buscar alimento", style = Type.Strong.copy(fontSize = 14.sp, color = FoodScene.accent))
        }
    }
}

@Composable
private fun LoggingSwitch(table: Table) {
    val logging = !table.ideasOnly
    Row(
        Modifier.fillMaxWidth().pressable(role = Role.Switch, enabled = !table.thinking) { table.ideasOnly = logging }
            .semantics { toggleableState = if (logging) ToggleableState.On else ToggleableState.Off }
            .defaultMinSize(minHeight = 48.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text("Registrar refeições no diário", Modifier.weight(1f), Type.Strong.copy(fontSize = 14.sp))
        Box(Modifier.size(40.dp, 24.dp).background(if (logging) FoodScene.accent else Colors.Empty, CircleShape).padding(3.dp)) {
            Spacer(Modifier.align(if (logging) Alignment.CenterEnd else Alignment.CenterStart).size(18.dp)
                .background(if (logging) Colors.Black else Colors.White, CircleShape))
        }
    }
}

@Composable
private fun ColumnScope.Conversation(table: Table, kitchen: Kitchen, store: AthleteStore, off: Off?, actions: FoodActions) {
    key(table) {
        val scroll = rememberScrollState()
        LaunchedEffect(table.lines.size, table.saying, scroll.maxValue) {
            if (table.lines.isNotEmpty()) scroll.scrollTo(scroll.maxValue)
        }
        Column(Modifier.weight(1f).column().verticalScroll(scroll).padding(vertical = 16.dp), Arrangement.spacedBy(14.dp)) {
            if (off != null) {
                Text("Ideias de refeições", Modifier.semantics { heading() }, Type.Title)
                Text(off.words, style = Type.Muted)
                WayBack(off, store, actions)
            }
            if (table.lines.isEmpty() && !table.thinking && table.hitch == null) {
                if (off == null) {
                    Text(if (table.ideasOnly) "Só ideias" else "Vamos conversar?", Modifier.semantics { heading() }, Type.Title)
                    Text(
                        if (table.ideasOnly) "Peça receitas ou estimativas sem registrar nada no diário."
                        else "Peça uma receita ou descreva uma refeição para registrá-la no diário.",
                        style = Type.Muted,
                    )
                }
                Chips(Ideas, { it }, { false }, FoodScene.accent) { idea ->
                    kitchen.say(table, "Quero uma sugestão de ${idea.lowercase()}.", ideasOnly = true)
                }
            }
            TableView(table, kitchen, FoodScene.accent)
        }
    }
}

@Composable
private fun Diary(store: AthleteStore, plate: Plate, today: LocalDate, actions: FoodActions, onOpen: (String) -> Unit, onPlan: () -> Unit) {
    DailySummary(plate, onPlan)
    Spacer(Modifier.height(22.dp))
    Text("Refeições", Modifier.semantics { heading() }, Type.Title.copy(fontSize = 22.sp))
    Spacer(Modifier.height(10.dp))
    Meals(plate, onOpen = { onOpen(it.id) }) { store.pantry = store.pantry.close(plate.day, it) }
    Spacer(Modifier.height(16.dp))
    if (plate.meals.isEmpty()) Divider()
    val weight = plate.pantry.scale.on(today)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).pressable(label = "Abrir peso", onClick = actions.onWeight).defaultMinSize(minHeight = 52.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(Icons.Scale, color = Colors.Gray)
            Column {
                Text("Peso de hoje", style = Type.Strong)
                if (weight != null) Text(weighed(weight), style = Type.Small)
            }
        }
        TextButton(if (weight == null) "Anotar peso" else "Corrigir", actions.onWeigh, color = FoodScene.accent)
    }
    Divider()
    Credit()
}

@Composable
private fun Plan(plate: Plate, today: LocalDate, kitchen: Kitchen, actions: FoodActions) {
    GoalsCard(plate.pantry.goals, today, actions)
    Spacer(Modifier.height(20.dp))
    if (plate.pantry.menu.isNotEmpty()) {
        MenuCard(plate.pantry.menu, FoodScene.accent, ate = { menuDay, meal -> kitchen.ate(plate.day, menuDay, meal) }, busy = kitchen.busy) { menuDay, meal -> kitchen.eat(plate.day, menuDay, meal) }
    }
    TextButton("Minhas respostas de saúde", actions.onHealth)
}

@Composable
private fun FoodHistorySheet(chats: FoodChats, hidden: Boolean, today: LocalDate, onClose: () -> Unit, onOpen: (FoodChat) -> Unit) {
    var deleting by remember { mutableStateOf<String?>(null) }
    Sheet("Conversas", onClose) {
        Text("Aqui ficam as conversas dos últimos 120 dias neste celular. As fotos não ficam salvas.", style = Type.Small)
        val history = chats.history(hidden, today)
        if (history.isEmpty()) Text("Nenhuma conversa salva ainda.", Modifier.padding(vertical = 18.dp))
        history.groupBy { it.day }.forEach { (day, group) ->
            Text(LocalDate.parse(day).named(today).replaceFirstChar(Char::uppercase), Modifier.padding(top = 20.dp), Type.Title)
            group.forEach { chat ->
                val title = chat.lines.first().text.ifBlank { "Foto da comida" }.take(70)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).pressable { onOpen(chat) }.padding(vertical = 14.dp)) {
                        Text(title, style = Type.Strong)
                        Text(chat.lines.last().text.take(90), style = Type.Small)
                    }
                    if (deleting == chat.id) TextButton("Apagar?", { chats.remove(chat); deleting = null })
                    else IconButton(Icons.Close, "Apagar conversa", { deleting = chat.id })
                }
                Divider()
            }
        }
        TextButton("Fechar", onClose)
    }
}

/** What is left, or what was eaten when there is nothing to compare it with. */
@Composable
private fun Total(plate: Plate) {
    val left = plate.left
    Text("${abs(left ?: plate.eaten.kcal).formatted()} kcal", Modifier.semantics { heading() }, Type.Display)
    Text(
        when {
            left == null -> "consumidas hoje"
            left >= 0 -> "restantes da meta de ${plate.goals!!.kcal.formatted()} kcal"
            else -> "acima da meta de ${plate.goals!!.kcal.formatted()} kcal"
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
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(FoodScene.accent.copy(alpha = 0.1f), CircleShape), Alignment.Center) {
                Icon(Icons.Bowl, color = FoodScene.accent, size = 30.dp)
            }
            Column(Modifier.weight(1f)) {
                Text("Nenhuma refeição ainda", style = Type.Strong)
                Text("Use texto, voz ou foto para registrar.", style = Type.Small)
            }
        }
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
                Column(horizontalAlignment = Alignment.End) {
                    Text(meal.total.kcal.formatted(), style = Type.Strong)
                    Text("kcal", style = Type.Small)
                }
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
                Text("Registrei todas as refeições", style = Type.Strong)
                Text("A revisão considera apenas dias completos.", style = Type.Small)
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
                if (meal.swap.isNotEmpty()) Text("Alternativa • ${meal.swap}", Modifier.padding(top = 4.dp), Type.Small.copy(color = accent))
                if (onEat != null) {
                    if (ate(shown, index)) {
                        Row(Modifier.defaultMinSize(minHeight = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Icon(Icons.Check, color = accent, size = 18.dp)
                            Text("Registrado", style = Type.Strong.copy(color = accent))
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
                Text("Plano alimentar", Modifier.semantics { heading() }, Type.Title)
                Text("Defina metas diárias e monte um cardápio com os alimentos que prefere.", style = Type.Small)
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
                Text(if (due) "Já há registros suficientes para revisar o plano." else "Próxima revisão ${LocalDate.parse(goals.review).named(today)}.", style = Type.Small)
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

/** A wish is taken back with a tap, an answer about health by answering again, and an age only by waiting. */
@Composable
private fun WayBack(off: Off, store: AthleteStore, actions: FoodActions) {
    when (off.reason) {
        Reason.Asked.id -> TextButton("Quero ver os números de novo", { store.pantry = store.pantry.turn(true) })
        Reason.Minor.id -> Unit
        else -> TextButton("Rever minhas respostas de saúde", actions.onHealth)
    }
}

private val Ideas = listOf("Café da manhã rápido", "Lanche antes do treino", "Jantar simples", "Marmita para a semana")

/** What the AI wrote for this person, or else something true for everybody with the same reason. */
private val Off.words get() = note.ifEmpty {
    when (reason) {
        Reason.Minor.id -> "Até os 18 anos, o app oferece ideias de refeições sem acompanhar peso ou calorias."
        Reason.Pregnancy.id -> "Converse sobre a alimentação com a equipe que acompanha essa fase. Aqui você pode pedir sugestões de refeições."
        Reason.Eating.id -> "Aqui você pode pedir ideias de refeições sem ver números. Se comer tem sido difícil, procure apoio profissional."
        Reason.Underweight.id -> "Procure um médico ou nutricionista antes de restringir a alimentação. Posso ajudar com ideias de refeições."
        Reason.Illness.id -> "Defina as metas com o profissional que acompanha o caso. Aqui você pode pedir ideias de refeições."
        else -> "Calorias e peso estão ocultos. Ainda é possível pedir sugestões de refeições."
    }
}

/** TACO asks for its name wherever its numbers are. */
@Composable
private fun Credit() {
    var details by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().pressable { details = !details }
            .semantics { stateDescription = if (details) "Expandido" else "Recolhido" }.defaultMinSize(minHeight = 48.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text("Fonte dos dados: TACO", Modifier.weight(1f), Type.Small)
        Icon(Icons.Back, Modifier.graphicsLayer { rotationZ = if (details) 90f else -90f }, Colors.Gray, 16.dp)
    }
    if (details) Text(
        "Valores da TACO, Tabela Brasileira de Composição de Alimentos, 4ª edição, NEPA/UNICAMP, 2011. Fotos e medidas caseiras são estimativas. Isso não substitui um nutricionista.",
        style = Type.Small,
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
                    Text("Ideias de refeições", style = Type.Title)
                    Text("Peça uma receita com os ingredientes que tem em casa.", style = Type.Muted)
                }
                plate.goals == null -> {
                    Text(if (plate.eaten.kcal > 0) "${plate.eaten.kcal.formatted()} kcal hoje" else "Plano alimentar", style = Type.Title)
                    Text("Registre refeições e monte um plano alimentar.", style = Type.Muted)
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

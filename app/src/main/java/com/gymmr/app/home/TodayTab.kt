package com.gymmr.app.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.gymmr.app.auth.Account
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Doing
import com.gymmr.app.training.Exercise
import com.gymmr.app.training.Load
import com.gymmr.app.training.Log
import com.gymmr.app.training.Session
import com.gymmr.app.training.Thumb
import com.gymmr.app.training.Today
import com.gymmr.app.training.Workout
import com.gymmr.app.training.gain
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ButtonShape
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import com.gymmr.app.ui.card
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

/**
 * The day: what to train, what the coach has to say about it, how the week is going and what else there is.
 *
 * @param going the workout that was started and not put away yet.
 * @param more the rest of the day, which is about weight and food.
 */
@Composable
fun TodayTab(
    today: Today,
    going: Session?,
    catalog: Catalog,
    account: Account,
    onTrain: (Workout) -> Unit,
    onMake: () -> Unit,
    onSignOut: () -> Unit,
    onErase: () -> Unit,
    onVoice: (() -> Unit)? = null,
    onLog: (Log, Doing) -> Unit = { _, _ -> },
    more: @Composable () -> Unit = {},
) {
    val workout = going?.let { session -> today.week.workouts.find { it.id == session.workout } } ?: today.workout
    val scene = workout?.scene(catalog) ?: Scene.Beach
    val log = workout?.let(today::done)
    val sets = going?.let { it.doneSets / it.totalSets.toFloat() } ?: if (log != null) 1f else 0f
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val landscape = (maxHeight * 0.30f / LocalDensity.current.fontScale).coerceIn(132.dp, 260.dp)
        Column(Modifier.verticalScroll(scroll)) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box {
                // The sun starts behind the mountains and climbs with every set.
                LivingScene(
                    scene,
                    if (log != null) Actor.Dog else Actor.Athlete,
                    Modifier.fillMaxWidth().height(landscape + statusBar),
                    sun = { sets },
                    ceiling = statusBar + 60.dp,
                )
                Row(
                    Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { AccountBar(account, onSignOut, onErase, onVoice) }
            }
            Column(Modifier.align(Alignment.CenterHorizontally).column().padding(top = 8.dp)) {
                if (today.adapting) {
                    Text("Semana 0", Modifier.semantics { heading() }, Type.Display)
                    Text(today.week.focus, style = Type.Title)
                    Spacer(Modifier.height(8.dp))
                    Text(today.month.adaptationWords(), style = Type.Muted)
                    if (workout != null) Spacer(Modifier.height(24.dp))
                }
                if (workout != null) TodayBlock(today, workout, log, going, catalog, scene.accent, onTrain, onMake, onLog)
            }
            Column(
                Modifier.align(Alignment.CenterHorizontally).column().padding(vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                if (today.week.workouts.isNotEmpty()) WeekStrip(today, catalog)
                more()
            }
        }
        StatusBarScrim { scroll.value }
    }
}

/** When a workout is, seen from today. */
private fun Today.say(workout: Workout): String {
    val time = "uns ${workout.minutes}\u00A0minutos"
    val name = DayNames[workout.day].lowercase(Portuguese)
    return when {
        adapting -> "${if (isToday(workout.day)) "Hoje" else DayNames[workout.day]}, $time · Opcional"
        isToday(workout.day) -> "Hoje, $time"
        !started -> "Começa ${if (workout.day == weekday) "$name que vem" else name}, $time"
        workout.day == weekday + 1 && !over -> "Hoje é descanso. Amanhã, $time"
        missed(workout) -> "Ficou de $name, $time"
        else -> "Hoje é descanso. ${DayNames[workout.day]}, $time"
    }
}

/** Everything needed before leaving for the gym: what, when, why, and how much to load. */
@Composable
private fun TodayBlock(today: Today, workout: Workout, log: Log?, going: Session?, catalog: Catalog, accent: Color, onTrain: (Workout) -> Unit, onMake: () -> Unit, onLog: (Log, Doing) -> Unit) {
    Text(going?.title ?: workout.title, Modifier.semantics { heading() }, Type.Display)
    Spacer(Modifier.height(4.dp))
    Text(
        when {
            going != null -> "${going.doneSets} de ${going.totalSets} séries feitas"
            log != null -> "Treino feito, ${log.entries.sumOf { it.sets.size }} séries em ${log.minutes}\u00A0minutos."
            today.over -> "Esse mês acabou."
            else -> today.say(workout)
        },
        style = Type.Muted,
    )
    Spacer(Modifier.height(20.dp))
    if (today.over && going == null) {
        Button("Montar o próximo mês", onMake, Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
    }
    if (going != null) {
        Button("Continuar treino", { onTrain(workout) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        going.blocks.forEach { block ->
            catalog[block.id]?.let { ExerciseRow(it, block.sets, block.reps, block.kg, block.done.size, accent) }
            Divider()
        }
        return
    }
    if (log == null) {
        Button(if (today.isToday(workout.day) || today.missed(workout)) "Começar treino" else "Fazer hoje mesmo", { onTrain(workout) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.Section))
    } else {
        Button("Compartilhar nos stories", { onLog(log, Doing.Share) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Button("Ver ou editar o treino", { onLog(log, Doing.See) }, Modifier.fillMaxWidth(), outlined = true)
        Spacer(Modifier.height(Space.Section))
    }
    CoachBlock(today, workout, log, catalog, accent)
    Spacer(Modifier.height(8.dp))
    workout.items.forEach { item ->
        catalog[item.id]?.let { ExerciseRow(it, item.sets, item.reps, item.kg, if (log != null) item.sets else 0, accent) }
        Divider()
    }
}

/** The number that went up the most goes first, with what the coach thought when picking it. */
@Composable
private fun CoachBlock(today: Today, workout: Workout, log: Log?, catalog: Catalog, accent: Color) {
    val up = workout.items.mapNotNull { item ->
        gain(today.book.best(item.id), item.kg)?.let { item to it }
    }.maxByOrNull { it.second }.takeIf { log == null }
    val box = Modifier.fillMaxWidth().clip(CardShape).background(accent).semantics(mergeDescendants = true) {}.padding(Space.CardInset)
    val number = @Composable { if (up != null) Text("+${kilos(up.second)}", style = Type.Title.copy(color = Colors.Black, fontSize = Type.Title.fontSize * 1.25f)) }
    val words = @Composable {
        val strong = Type.Strong.copy(color = Colors.Black)
        Text(if (up != null) "${catalog[up.first.id]?.name} vai pra ${kilos(up.first.kg)}" else today.week.focus, style = strong)
        Spacer(Modifier.height(4.dp))
        Text(up?.first?.why ?: workout.why, style = Type.Small.copy(color = Colors.Black))
    }
    // Side by side, large text would break in the middle of a word.
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(box, Arrangement.spacedBy(8.dp)) { number(); words() }
    } else {
        Row(box, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { number(); Column(Modifier.weight(1f)) { words() } }
    }
}

/**
 * The logo, and the way out.
 *
 * @param onErase leaves nothing about this account on the phone nor on the server.
 * @param onVoice picks another voice for the coach.
 */
@Composable
fun RowScope.AccountBar(account: Account, onSignOut: () -> Unit, onErase: (() -> Unit)? = null, onVoice: (() -> Unit)? = null) {
    var menuOpen by remember { mutableStateOf(false) }
    Wordmark()
    Spacer(Modifier.weight(1f))
    Box {
        Box(
            Modifier
                .size(48.dp)
                .pressable(label = "Abrir conta") { menuOpen = true }
                .background(veil())
                .border(1.dp, Colors.Border, ButtonShape)
                .semantics { contentDescription = "Conta de ${account.name}" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                account.name.ifBlank { account.email }.take(1).uppercase(Portuguese),
                Modifier.clearAndSetSemantics {},
                Type.Strong,
            )
        }
        if (menuOpen) AccountMenu(account, onDismiss = { menuOpen = false }, onSignOut = onSignOut, onErase = onErase, onVoice = onVoice)
    }
}

@Composable
private fun AccountMenu(account: Account, onDismiss: () -> Unit, onSignOut: () -> Unit, onErase: (() -> Unit)?, onVoice: (() -> Unit)?) {
    var sure by remember { mutableStateOf(false) }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(LocalDensity.current) { 56.dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(IntrinsicSize.Max).background(LocalGround.current, CardShape).card().padding(top = 16.dp, bottom = 4.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (account.name.isNotBlank()) Text(account.name, style = Type.Strong)
                Text(account.email, style = Type.Small)
            }
            Spacer(Modifier.height(4.dp))
            if (onVoice != null) TextButton("Voz do treinador", onVoice, color = Colors.White)
            TextButton("Sair da conta", onSignOut)
            if (onErase != null) {
                TextButton(
                    if (sure) "Apagar tudo, aqui e no servidor?" else "Apagar meus dados",
                    { if (sure) onErase() else sure = true },
                    color = if (sure) Colors.White else Colors.Gray,
                )
            }
        }
    }
}

private val DayLetters = listOf("S", "T", "Q", "Q", "S", "S", "D")
val DayNames = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")

/** Seven little windows: lit once the day has come, dim while still ahead, the beach on rest days. */
@Composable
internal fun WeekStrip(today: Today, catalog: Catalog) {
    val week = List(7) { day -> today.week.workouts.find { it.day == day } }
    val spoken = week.mapIndexed { index, workout ->
        "${DayNames[index]}: ${workout?.title ?: "descanso"}${if (workout != null && today.done(workout) != null) ", feito" else ""}"
    }.joinToString("; ")
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        week.forEachIndexed { index, workout ->
            val now = today.isToday(index)
            val done = workout != null && today.done(workout) != null
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(TileShape)
                        .background(Colors.Card)
                        .border(1.dp, if (now) Colors.White else Colors.Border, TileShape),
                ) {
                    PixelScene(
                        workout?.scene(catalog) ?: Scene.Beach,
                        Modifier.fillMaxSize().padding(1.dp).clip(TileShape)
                            .graphicsLayer { alpha = if (done || now || (workout == null && today.started && index < today.weekday)) 1f else 0.35f },
                        pixel = 1.5.dp,
                        animated = false,
                    )
                    if (done) {
                        Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(18.dp).background(Colors.White, CircleShape), Alignment.Center) {
                            Icon(Icons.Check, color = Colors.Black, size = 13.dp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(DayLetters[index], style = if (now) Type.Small.copy(color = Colors.White) else Type.Small)
            }
        }
    }
}

private val TileShape = RoundedCornerShape(10.dp)

@Composable
private fun ExerciseRow(exercise: Exercise, sets: Int, reps: Int, kg: Double, done: Int, accent: Color) {
    val spoken = if (exercise.cardio) "${exercise.name}, ${exercise.say(sets, reps, kg)}" else "${exercise.name}, $sets séries de ${exercise.count(reps)}, ${exercise.say(kg)}, $done feitas"
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(exercise, 58.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(exercise.name, style = Type.Strong)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(sets) { Box(Modifier.size(8.dp).background(if (it < done) accent else Colors.Empty, CircleShape)) }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(exercise.say(sets, reps, 0.0), style = Type.Strong)
            Text(if (exercise.cardio) "Cardio" else if (exercise.load == Load.Body) "Corpo" else kilos(kg), style = Type.Small)
        }
    }
}

package com.gymmr.app.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.gymmr.app.auth.Account
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ButtonShape
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import com.gymmr.app.ui.card
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

@Composable
fun TodayTab(
    plan: Plan,
    setsDone: Int,
    eaten: Eaten,
    account: Account,
    onTrain: () -> Unit,
    onFood: () -> Unit,
    onSignOut: () -> Unit,
) {
    val workout = plan.workout
    val finished = setsDone == workout.totalSets

    val scroll = rememberScrollState()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.verticalScroll(scroll)) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box {
                // The sun starts behind the mountains and climbs with every set.
                LivingScene(
                    workout.scene,
                    if (finished) Actor.Dog else Actor.Athlete,
                    Modifier.fillMaxWidth().height(276.dp + statusBar),
                    sun = { setsDone / workout.totalSets.toFloat() },
                    ceiling = statusBar + 60.dp,
                )
                Row(
                    Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { AccountBar(account, onSignOut) }
            }
            Column(Modifier.align(Alignment.CenterHorizontally).column()) {
                TodayBlock(workout, setsDone, finished, onTrain)
            }
            Column(
                Modifier.align(Alignment.CenterHorizontally).column().padding(vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                WeekStrip(plan, finished)
                FoodBlock(eaten, onFood)
            }
        }
        StatusBarScrim { scroll.value }
    }
}

/** Everything needed before leaving for the gym: what, when, what changed, and how much to load. */
@Composable
private fun TodayBlock(workout: Workout, setsDone: Int, finished: Boolean, onTrain: () -> Unit) {
    Text(workout.title, Modifier.semantics { heading() }, Type.Display)
    Spacer(Modifier.height(4.dp))
    Text(
        when {
            finished -> "Treino feito, ${workout.totalSets} séries."
            setsDone > 0 -> "$setsDone de ${workout.totalSets} séries feitas"
            else -> "Hoje às ${workout.time}, uns ${workout.minutes}\u00A0minutos"
        },
        style = Type.Muted,
    )
    Spacer(Modifier.height(20.dp))
    CoachBlock(workout)
    Spacer(Modifier.height(8.dp))
    workout.exercises.forEachIndexed { index, exercise ->
        ExerciseRow(exercise, workout.scene.accent, workout.setsDoneIn(index, setsDone))
        Divider()
    }
    if (!finished) {
        Spacer(Modifier.height(20.dp))
        Button(if (setsDone > 0) "Continuar treino" else "Começar treino", onTrain, Modifier.fillMaxWidth())
    }
}

/** The coach only speaks about a number, so the number goes first. */
@Composable
private fun CoachBlock(workout: Workout) {
    val lift = workout.highlight
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(workout.scene.accent)
            .semantics(mergeDescendants = true) {}
            .padding(16.dp, 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("+${lift.gainKg.formatted()}\u00A0kg", style = Type.Title.copy(color = Colors.Black, fontSize = Type.Title.fontSize * 1.25f))
        Column(Modifier.weight(1f)) {
            Text("${lift.name} vai pra ${lift.load}", style = Type.Small.copy(color = Colors.Black, fontWeight = Type.Strong.fontWeight))
            Text(workout.coachNote, style = Type.Small.copy(color = Colors.Black))
        }
    }
}

/**
 * The logo, and the way out.
 *
 * @param onErase leaves nothing about this account on the phone.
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
                    if (sure) "Apagar perfil, conversa e academia?" else "Apagar meus dados",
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
private fun WeekStrip(plan: Plan, todayDone: Boolean) {
    val spoken = plan.week.mapIndexed { index, workout ->
        val done = index < plan.today || (index == plan.today && todayDone)
        "${DayNames[index]}: ${workout?.title ?: "descanso"}${if (done && workout != null) ", feito" else ""}"
    }.joinToString("; ")
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        plan.week.forEachIndexed { index, workout ->
            val today = index == plan.today
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(TileShape)
                        .background(Colors.Card)
                        .border(1.dp, if (today) Colors.White else Colors.Border, TileShape),
                ) {
                    PixelScene(
                        workout?.scene ?: Scene.Beach,
                        Modifier.fillMaxSize().padding(1.dp).clip(TileShape)
                            .graphicsLayer { alpha = if (index > plan.today) 0.35f else 1f },
                        pixel = 1.5.dp,
                        animated = false,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(DayLetters[index], style = if (today) Type.Small.copy(color = Colors.White) else Type.Small)
            }
        }
    }
}

private val TileShape = RoundedCornerShape(10.dp)

@Composable
private fun ExerciseRow(exercise: Exercise, accent: Color, done: Int) {
    val spoken = "${exercise.name}, ${exercise.sets} séries de ${exercise.reps}, ${exercise.load}, $done feitas"
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SetGrid(exercise.sets, done, accent)
        Text(exercise.name, Modifier.weight(1f).padding(horizontal = 14.dp), Type.Strong)
        Text("${exercise.sets} × ${exercise.reps}", style = Type.Small)
        Text(
            exercise.load,
            Modifier.widthIn(min = 76.dp).padding(start = 12.dp),
            Type.Strong.copy(textAlign = TextAlign.End),
        )
    }
}

/** One dot per set, two by two. */
@Composable
private fun SetGrid(sets: Int, done: Int, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        (0 until sets).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                pair.forEach { Box(Modifier.size(8.dp).background(if (it < done) accent else Colors.Empty, CircleShape)) }
            }
        }
    }
}

@Composable
private fun FoodBlock(eaten: Eaten, onFood: () -> Unit) {
    Card(Modifier.pressable(label = "Abrir dieta", shape = CardShape, onClick = onFood), Color(Scene.Valley.front)) {
        PixelScene(Scene.Valley, Modifier.fillMaxWidth().height(150.dp), sun = { eaten.fraction })
        Column(Modifier.padding(20.dp)) {
            Text("${eaten.left.formatted()} kcal", style = Type.Display)
            Text("sobrando de ${eaten.plan.targetKcal.formatted()} hoje", style = Type.Muted)
            Spacer(Modifier.height(16.dp))
            Bar(eaten.fraction, Scene.Valley.accent)
            Spacer(Modifier.height(16.dp))
            Macros(eaten)
            eaten.next?.let { meal ->
                Spacer(Modifier.height(16.dp))
                Text("${meal.name} às ${meal.time}", style = Type.Strong)
                Text(meal.food, style = Type.Small)
            }
        }
    }
}

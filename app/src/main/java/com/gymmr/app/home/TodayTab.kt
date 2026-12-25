package com.gymmr.app.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ButtonShape
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.PixelBar
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import com.gymmr.app.ui.card
import com.gymmr.app.ui.pressable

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

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .widthIn(max = Space.MaxWidth)
                .padding(horizontal = Space.Margin)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TopBar(account, onSignOut)
            WorkoutCard(workout, setsDone, finished, onTrain)
            WeekStrip(plan, finished)
            Card {
                workout.exercises.forEachIndexed { index, exercise ->
                    if (index > 0) Divider()
                    ExerciseRow(exercise, workout.scene.accent, workout.setsDoneIn(index, setsDone))
                }
            }
            FoodCard(eaten, onFood)
        }
    }
}

@Composable
private fun WorkoutCard(workout: Workout, setsDone: Int, finished: Boolean, onTrain: () -> Unit) {
    Card {
        // The sun starts on the horizon and climbs with every set.
        PixelScene(
            workout.scene,
            Modifier.fillMaxWidth().height(230.dp),
            sun = { setsDone / workout.totalSets.toFloat() },
        )
        Column(Modifier.padding(20.dp)) {
            Text(workout.title, Modifier.semantics { heading() }, Type.Title)
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    finished -> "Treino feito, ${workout.totalSets} séries."
                    setsDone > 0 -> "$setsDone de ${workout.totalSets} séries feitas"
                    else -> "Hoje às ${workout.time}, uns ${workout.minutes}\u00A0minutos"
                },
                style = Type.Muted,
            )
            Spacer(Modifier.height(16.dp))
            Text(workout.coachNote)
            if (!finished) {
                Spacer(Modifier.height(20.dp))
                Button(if (setsDone > 0) "Continuar treino" else "Começar treino", onTrain, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TopBar(account: Account, onSignOut: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark()
        Box {
            Box(
                Modifier
                    .size(48.dp)
                    .pressable(label = "Abrir conta") { menuOpen = true }
                    .background(Colors.Card)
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
            if (menuOpen) AccountMenu(account, onDismiss = { menuOpen = false }, onSignOut = onSignOut)
        }
    }
}

@Composable
private fun AccountMenu(account: Account, onDismiss: () -> Unit, onSignOut: () -> Unit) {
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(LocalDensity.current) { 56.dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier.width(IntrinsicSize.Max).card().padding(top = 16.dp, bottom = 4.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (account.name.isNotBlank()) Text(account.name, style = Type.Strong)
                Text(account.email, style = Type.Small)
            }
            Spacer(Modifier.height(4.dp))
            TextButton("Sair da conta", onSignOut)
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
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }.padding(20.dp, 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = Type.Strong)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(exercise.sets) { set ->
                    Box(Modifier.size(8.dp).background(if (set < done) accent else Colors.Border))
                }
                Text("${exercise.sets} × ${exercise.reps}", Modifier.padding(start = 7.dp), Type.Small)
            }
        }
        Text(exercise.load, style = Type.Strong)
    }
}

@Composable
private fun FoodCard(eaten: Eaten, onFood: () -> Unit) {
    Card(Modifier.pressable(label = "Abrir dieta", shape = CardShape, onClick = onFood)) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            PixelScene(Scene.Valley, Modifier.width(118.dp).fillMaxHeight(), sun = { eaten.fraction }, pixel = 2.dp)
            Column(Modifier.weight(1f).padding(20.dp)) {
                Text("${eaten.left.formatted()} kcal", style = Type.Title)
                Text("sobrando hoje", style = Type.Muted)
                Spacer(Modifier.height(16.dp))
                PixelBar(eaten.fraction, Scene.Valley.accent)
                eaten.next?.let { meal ->
                    Spacer(Modifier.height(16.dp))
                    Text("${meal.name} às ${meal.time}", style = Type.Strong)
                    Text(meal.food, style = Type.Small)
                }
            }
        }
    }
}

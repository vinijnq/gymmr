package com.gymmr.app.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.body.BodyMap
import com.gymmr.app.food.short
import com.gymmr.app.gym.Gym
import com.gymmr.app.notify.ReminderCard
import com.gymmr.app.rank.Rank
import com.gymmr.app.rank.RankCard
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Credit
import com.gymmr.app.training.Evolution
import com.gymmr.app.training.HistoryCard
import com.gymmr.app.training.Item
import com.gymmr.app.training.Month
import com.gymmr.app.training.ProgressCard
import com.gymmr.app.training.Thumb
import com.gymmr.app.training.Today
import com.gymmr.app.training.Week
import com.gymmr.app.training.Workout
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import java.time.LocalDate
import kotlin.math.roundToInt

/** The whole month, a week at a time and one card per day. Tap a day to see its exercises. */
@Composable
fun TrainingTab(today: Today, catalog: Catalog, profile: Profile, gym: Gym, actions: ReadyActions, onTrain: (Workout) -> Unit, onProgress: () -> Unit = {}, onHistory: () -> Unit = {}, rank: Rank? = null, onRank: (() -> Unit)? = null) {
    val month = today.month
    var number by rememberSaveable(month.id, today.week.number) { mutableIntStateOf(today.week.number) }
    val week = month.calendar.find { it.number == number } ?: today.week
    val thisWeek = week.number == today.week.number
    var open by rememberSaveable(month.id, week.number) { mutableStateOf(today.workout?.id.takeIf { thisWeek }) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .widthIn(max = Space.MaxWidth)
                .padding(Space.Margin, 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text("Mês ${month.number}", style = Type.Small)
                Text(month.title, Modifier.semantics { heading() }, Type.Title)
                Spacer(Modifier.height(4.dp))
                Text(month.why, style = Type.Muted)
            }
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Text("Semana", Modifier.align(Alignment.CenterVertically).padding(end = 4.dp), Type.Muted)
                month.calendar.forEach { one ->
                    Chip(
                        one.number.toString(), { number = one.number },
                        Modifier.semantics { contentDescription = "Semana ${one.number}" },
                        selected = one.number == week.number, accent = Scene.Sunset.accent,
                    )
                }
            }
            WeekWords(week)
            if (onRank != null) RankCard(rank, onRank)
            HistoryCard(today.book, today.day, onHistory)
            ProgressCard(today.book, catalog, onProgress)
            if (week.number == 0 && thisWeek) {
                Text(month.adaptationWords(), style = Type.Muted)
                Button("Conferir minhas medidas", actions.onProfile, Modifier.fillMaxWidth(), outlined = true)
            }
            repeat(7) { day ->
                val workout = week.workouts.find { it.day == day }
                val name = if (thisWeek && today.isToday(day)) "Hoje" else DayNames[day]
                if (workout == null) {
                    if (week.number != 0) RestDay(name)
                } else {
                    val log = today.book.logOf(workout, week)
                    TrainingDay(
                        if (log != null) "$name, feito" else name, workout, catalog, workout.id == open,
                        onClick = { open = if (open == workout.id) null else workout.id },
                        onTrain = if (log == null && thisWeek && (!today.adapting || day >= today.weekday)) ({ onTrain(workout) }) else null,
                    )
                }
            }
            today.book.lastReview?.let { ReviewCard(it, profile) }
            Button("Refazer o plano", actions.onMake, Modifier.fillMaxWidth(), outlined = true)
            GymCard(gym, actions, space = 0.dp)
            ProfileCard(profile, actions)
            ReminderCard(profile)
            Credit()
        }
    }
}

internal fun Month.adaptationWords() =
    "A Semana 1 começa na segunda, ${LocalDate.parse(start).short()}. Até lá, confere suas medidas e conhece a academia. " +
        "Os treinos desta semana são opcionais."

/** What this week is for, and what the coach changed after reading the one before. */
@Composable
private fun WeekWords(week: Week) {
    Column(Modifier.fillMaxWidth().background(Scene.Sunset.accent, CardShape).padding(Space.CardInset), Arrangement.spacedBy(4.dp)) {
        Text(week.focus, style = Type.Strong.copy(color = Colors.Black))
        week.note?.let { Text(it, style = Type.Small.copy(color = Colors.Black)) }
    }
}

@Composable
private fun RestDay(day: String) {
    Card(color = Color(Scene.Beach.front)) {
        DaySummary(Scene.Beach, Actor.Nobody, day, "Descanso", "Dorme bem e bate a proteína. O músculo cresce hoje.")
    }
}

@Composable
private fun DaySummary(scene: Scene, actor: Actor, day: String, title: String, details: String) {
    // Use the same width split for intrinsic height and layout so wrapped details fit.
    Row(Modifier.height(IntrinsicSize.Min)) {
        // Held still halfway through a rep: a whole week moving at once would be a lot.
        PixelScene(scene, Modifier.weight(0.30f).fillMaxHeight(), actor = actor, pose = { 0.8f }, pixel = 1.5.dp, animated = false)
        Column(Modifier.weight(0.70f).padding(Space.CardInset)) {
            Text(day, style = Type.Small)
            Text(title, style = Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.15f))
            Spacer(Modifier.height(8.dp))
            Text(details, style = Type.Small)
        }
    }
}

@Composable
private fun TrainingDay(day: String, workout: Workout, catalog: Catalog, open: Boolean, onClick: () -> Unit, onTrain: (() -> Unit)?) {
    val scene = workout.scene(catalog)
    Card(Modifier.pressable(label = if (open) "Fechar" else "Ver exercícios", shape = CardShape, onClick = onClick), Color(scene.front)) {
        DaySummary(
            scene, Actor.Athlete, day, workout.title,
            "${workout.items.size} exercícios, ${workout.totalSets} séries, uns\u00A0${workout.minutes}\u00A0minutos",
        )
        AnimatedVisibility(open) {
            Column {
                Divider()
                Text(workout.why, Modifier.padding(Space.CardInset, Space.RowInset, Space.CardInset, 6.dp), Type.Small)
                workout.items.forEach { PlannedRow(it, catalog) }
                if (onTrain != null) TextButton("Fazer esse agora", onTrain, Modifier, color = scene.accent)
            }
        }
    }
}

/** An exercise, how much of it and why the coach picked that load. */
@Composable
private fun PlannedRow(item: Item, catalog: Catalog) {
    val exercise = catalog[item.id] ?: return
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(Space.CardInset, 10.dp), Arrangement.spacedBy(14.dp)) {
        Thumb(exercise, 58.dp)
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = Type.Strong)
            Text(exercise.say(item.sets, item.reps, item.kg), style = Type.Small.copy(color = Colors.White))
            Text(item.why, style = Type.Small)
        }
    }
}

/** What every muscle did in a month that is over. */
@Composable
private fun ReviewCard(month: Month, profile: Profile) {
    val review = month.review ?: return
    val accent = Scene.Valley.accent
    val trained = review.muscles.filter { it.sets > 0 }.sortedByDescending { it.strength ?: -999.0 }
    val of = trained.associateBy { it.muscle }
    val best = trained.maxOfOrNull { it.strength ?: 0.0 }?.coerceAtLeast(1.0) ?: 1.0
    Card(color = Color(Scene.Valley.front)) {
        Column(Modifier.padding(Space.CardInset)) {
            Text("O que evoluiu no mês ${month.number}", Modifier.semantics { heading() }, Type.Title)
            Text("${review.done} de ${review.planned} treinos feitos", style = Type.Small)
            Spacer(Modifier.height(10.dp))
            Text(review.text)
            Spacer(Modifier.height(16.dp))
            BodyMap(
                profile[Fields.SexField], tall = 300.dp,
                // The stronger it got, the brighter. Trained and nothing to compare with is just tinted.
                paint = { part, _ -> part.muscle?.let(of::get)?.let { accent.copy(alpha = 0.22f + 0.78f * ((it.strength ?: 0.0) / best).coerceIn(0.0, 1.0).toFloat()) } },
                captions = false,
            )
            Spacer(Modifier.height(12.dp))
            trained.forEachIndexed { index, one ->
                if (index > 0) Divider()
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(if ((one.strength ?: 0.0) > 0) accent else Colors.Empty, CircleShape))
                    Text(one.muscle.label, Modifier.weight(1f), Type.Strong)
                    Text("${one.sets.formatted()} séries", style = Type.Small)
                    Text(one.strengthText, Modifier.width(76.dp), Type.Strong.copy(color = if ((one.strength ?: 0.0) > 0) accent else Colors.Gray, textAlign = TextAlign.End))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("O percentual mostra a variação de força nos melhores exercícios de cada grupo muscular.", style = Type.Small)
        }
    }
}

private val Evolution.strengthText: String
    get() = strength?.roundToInt()?.let { if (it > 0) "+$it%" else "$it%" } ?: "novo"

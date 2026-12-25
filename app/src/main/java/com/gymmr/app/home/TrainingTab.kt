package com.gymmr.app.home

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** The whole week, one card per day. Tap a day to see its exercises. */
@Composable
fun TrainingTab(plan: Plan) {
    var open by rememberSaveable { mutableIntStateOf(plan.today) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .widthIn(max = Space.MaxWidth)
                .padding(Space.Margin, 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text("Tua semana", Modifier.semantics { heading() }, Type.Title)
                Text("Toca num dia pra ver os exercícios.", style = Type.Muted)
            }
            plan.week.forEachIndexed { index, workout ->
                val day = if (index == plan.today) "Hoje" else DayNames[index]
                if (workout == null) {
                    RestDay(day)
                } else {
                    TrainingDay(day, workout, index == open, onClick = { open = if (open == index) -1 else index })
                }
            }
        }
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
    Row(Modifier.height(IntrinsicSize.Min)) {
        // Held still halfway through a rep: a whole week moving at once would be a lot.
        PixelScene(scene, Modifier.width(118.dp).fillMaxHeight(), actor = actor, pose = { 0.8f }, pixel = 1.5.dp, animated = false)
        Column(Modifier.weight(1f).padding(20.dp)) {
            Text(day, style = Type.Small)
            Text(title, style = Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.15f))
            Spacer(Modifier.height(8.dp))
            Text(details, style = Type.Small)
        }
    }
}

@Composable
private fun TrainingDay(day: String, workout: Workout, open: Boolean, onClick: () -> Unit) {
    Card(Modifier.pressable(label = if (open) "Fechar" else "Ver exercícios", shape = CardShape, onClick = onClick), Color(workout.scene.front)) {
        DaySummary(
            workout.scene, Actor.Athlete, day, workout.title,
            "${workout.exercises.size} exercícios, ${workout.totalSets} séries, uns ${workout.minutes}\u00A0minutos",
        )
        AnimatedVisibility(open) {
            Column {
                workout.exercises.forEach { exercise ->
                    Divider()
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(20.dp, 12.dp)) {
                        Text(exercise.name, Modifier.weight(1f))
                        Text("${exercise.sets} × ${exercise.reps}", style = Type.Muted)
                        Text(exercise.load, Modifier.padding(start = 16.dp), Type.Strong)
                    }
                }
            }
        }
    }
}

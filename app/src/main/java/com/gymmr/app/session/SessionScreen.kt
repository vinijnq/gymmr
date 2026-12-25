package com.gymmr.app.session

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.home.Workout
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ClimbingLoad
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.veil
import kotlinx.coroutines.delay

private const val REST_SECONDS = 90L

/** One set at a time, readable from the floor of the gym. The sun climbs with every set. */
@Composable
fun SessionScreen(workout: Workout, setsDone: Int, onSetsDone: (Int) -> Unit, onClose: () -> Unit, announcer: Announcer? = null) {
    val sun by animateFloatAsState(setsDone / workout.totalSets.toFloat(), tween(1200), label = "sun")
    var restUntil by rememberSaveable { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(restUntil) {
        now = System.currentTimeMillis()
        while (now < restUntil) {
            delay(250)
            now = System.currentTimeMillis()
        }
    }
    val rest = ((restUntil - now + 999) / 1000).coerceAtLeast(0)
    LaunchedEffect(setsDone, rest > 0, rest in 1..10) {
        announcer?.announce(workout, setsDone, rest = if (rest > 0) REST_SECONDS else null, ending = rest <= 10)
    }
    BackHandler(onBack = onClose)

    CompositionLocalProvider(LocalGround provides Color(workout.scene.front)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(LocalGround.current), contentAlignment = Alignment.TopCenter) {
            // The scene takes whatever the words and buttons below leave free.
            val sceneHeight = (maxHeight - 340.dp * LocalDensity.current.fontScale).coerceAtLeast(160.dp)
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            // Only the dog for company: somebody doing another exercise here would look like instructions.
            LivingScene(
                workout.scene, Actor.Dog, Modifier.fillMaxWidth().height(sceneHeight),
                sun = { sun },
                ceiling = statusBar + 68.dp,
            )
            Column(
                Modifier.safeDrawingPadding().widthIn(max = Space.MaxWidth).fillMaxSize().padding(horizontal = Space.Margin),
            ) {
                Button("Fechar", onClose, Modifier.padding(top = 8.dp), outlined = true, color = veil())
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Words(workout, setsDone, rest)
                }
                Spacer(Modifier.height(20.dp))
                Bar(setsDone / workout.totalSets.toFloat(), workout.scene.accent, parts = workout.totalSets)
                Spacer(Modifier.height(20.dp))
                Actions(
                    workout = workout,
                    setsDone = setsDone,
                    resting = rest > 0,
                    onDone = {
                        onSetsDone(setsDone + 1)
                        restUntil = if (setsDone + 1 < workout.totalSets) System.currentTimeMillis() + REST_SECONDS * 1000 else 0
                    },
                    onSkipRest = { restUntil = 0 },
                    onUndo = {
                        onSetsDone(setsDone - 1)
                        restUntil = 0
                    },
                    onClose = onClose,
                )
            }
        }
    }
}

@Composable
private fun Words(workout: Workout, setsDone: Int, rest: Long) {
    val big = Type.Display.copy(fontSize = Type.Display.fontSize * 1.5f, lineHeight = Type.Display.lineHeight * 1.5f)
    val index = workout.currentExercise(setsDone)
    if (index == null) {
        Text("Treino feito.", Modifier.semantics { heading() }, Type.Display)
        Text("${workout.totalSets} séries, ${workout.exercises.size} exercícios.", style = Type.Muted)
        return
    }
    val exercise = workout.exercises[index]
    val set = workout.setsDoneIn(index, setsDone) + 1
    if (rest > 0) {
        Text("Descansa", Modifier.semantics { heading() }, Type.Title)
        Text("%d:%02d".format(rest / 60, rest % 60), style = big)
        Text("Depois: ${exercise.name}, série $set de ${exercise.sets}, ${exercise.load}", style = Type.Muted)
    } else {
        Text(exercise.name, Modifier.semantics { heading() }, Type.Title)
        ClimbingLoad(exercise.lastKg, exercise.loadKg, big)
        if (exercise.gainKg > 0) {
            Text("${kilos(exercise.gainKg)} a mais que na última", style = Type.Strong.copy(color = workout.scene.accent))
        }
        Text("Série $set de ${exercise.sets}, ${exercise.reps} repetições", style = Type.Muted)
    }
}

@Composable
private fun Actions(
    workout: Workout,
    setsDone: Int,
    resting: Boolean,
    onDone: () -> Unit,
    onSkipRest: () -> Unit,
    onUndo: () -> Unit,
    onClose: () -> Unit,
) {
    val finished = setsDone == workout.totalSets
    Button(
        text = when {
            finished -> "Voltar pro início"
            resting -> "Pular descanso"
            else -> "Concluir série"
        },
        onClick = when {
            finished -> onClose
            resting -> onSkipRest
            else -> onDone
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (setsDone > 0) TextButton("Desfazer série", onUndo)
    }
}

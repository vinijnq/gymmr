package com.gymmr.app.entry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.R
import com.gymmr.app.home.SampleWorkouts
import com.gymmr.app.home.Workout
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ClimbingLoad
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.PixelBar
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import com.gymmr.app.ui.card
import kotlinx.coroutines.delay

private const val DEMO_SETS = 4

/** Any higher and it would shine through the name of the app. */
private const val HIGHEST_SUN = 0.55f

/**
 * Landing and login in one place, over a workout that is already happening: the load goes up, the sets
 * get done, the sun climbs, and then the next workout brings its own scenery.
 */
@Composable
fun EntryScreen(
    atLogin: Boolean,
    signingIn: Boolean,
    error: String?,
    onStart: () -> Unit,
    onBack: () -> Unit,
    onGoogle: () -> Unit,
    onSkip: (() -> Unit)?,
) {
    var demo by remember { mutableIntStateOf(0) }
    var sets by remember { mutableIntStateOf(1) }
    LaunchedEffect(atLogin) {
        // Animations turned off in the system settings: show one moment of it and hold still.
        if (atLogin || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (true) {
            delay(1900)
            if (sets < DEMO_SETS) {
                sets++
            } else {
                demo = (demo + 1) % SampleWorkouts.size
                sets = 0
            }
        }
    }
    val sun by animateFloatAsState(if (atLogin) 1f else sets / DEMO_SETS.toFloat(), tween(1300, easing = MoveEasing), label = "sun")
    val move by animateFloatAsState(if (atLogin) 1f else 0f, tween(700, easing = MoveEasing), label = "move")
    BackHandler(enabled = atLogin, onBack = onBack)

    BoxWithConstraints(Modifier.fillMaxSize().background(Colors.Black), contentAlignment = Alignment.TopCenter) {
        // Without room for both, the words win over the demonstration.
        val roomy = maxHeight / LocalDensity.current.fontScale >= 540.dp
        Crossfade(SampleWorkouts[demo].scene, animationSpec = tween(900), label = "scene") { scene ->
            PixelScene(scene, Modifier.fillMaxWidth().fillMaxHeight(if (roomy) 0.60f else 0.42f), sun = { if (roomy) sun * HIGHEST_SUN else 0f }, pixel = 3.dp, fade = true)
        }
        Box(Modifier.safeDrawingPadding().widthIn(max = Space.MaxWidth).fillMaxSize().padding(horizontal = Space.Margin)) {
            Wordmark(Modifier.padding(top = 16.dp))
            if (atLogin) {
                Login(signingIn, error, onGoogle, onSkip, Modifier.graphicsLayer { alpha = fadeIn(move) })
            } else {
                Landing(
                    demo = if (roomy) SampleWorkouts[demo] else null,
                    sets = sets,
                    onStart = onStart,
                    modifier = Modifier.graphicsLayer { alpha = fadeIn(1f - move) },
                )
            }
        }
    }
}

private val MoveEasing = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)

/** Words only show up in the second half of the move, once the others are gone. */
private fun fadeIn(move: Float) = ((move - 0.5f) * 2f).coerceIn(0f, 1f)

@Composable
private fun Landing(demo: Workout?, sets: Int, onStart: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize().padding(top = 64.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true),
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (demo != null) {
                Demo(demo, sets)
                Spacer(Modifier.height(28.dp))
            }
            Text("Cada treino, um pouco mais alto.", Modifier.semantics { heading() }, Type.Display)
            Spacer(Modifier.height(12.dp))
            Text("O gymmr monta teu treino e tua dieta, e te diz a hora de subir a carga.", style = Type.Muted)
            Spacer(Modifier.height(24.dp))
        }
        Button("Começar", onStart, Modifier.fillMaxWidth().padding(bottom = 24.dp))
    }
}

/** The workout screen in miniature, doing its thing. */
@Composable
private fun Demo(workout: Workout, sets: Int) {
    val lift = workout.highlight
    Column(
        Modifier
            .fillMaxWidth()
            .card()
            .clearAndSetSemantics { contentDescription = "Exemplo: ${lift.name} sobe de ${kilos(lift.lastKg)} pra ${lift.load}" }
            .padding(20.dp, 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(lift.name, style = Type.Strong)
            Text("+${kilos(lift.gainKg)}", style = Type.Strong.copy(color = workout.scene.accent))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            ClimbingLoad(lift.lastKg, lift.loadKg, Type.Display)
            Text("$sets de $DEMO_SETS séries", Modifier.padding(bottom = 8.dp), Type.Small)
        }
        Spacer(Modifier.height(10.dp))
        PixelBar(sets / DEMO_SETS.toFloat(), workout.scene.accent, blocks = DEMO_SETS)
    }
}

@Composable
private fun Login(
    signingIn: Boolean,
    error: String?,
    onGoogle: () -> Unit,
    onSkip: (() -> Unit)?,
    modifier: Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            Text("Bora treinar.", Modifier.semantics { heading() }, Type.Display)
            Spacer(Modifier.height(12.dp))
            Text(
                error ?: "Entra com tua conta Google, sem criar senha.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                if (error == null) Type.Muted else Type.Strong,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                text = if (signingIn) "Abrindo o Google" else "Continuar com o Google",
                onClick = onGoogle,
                modifier = Modifier.fillMaxWidth(),
                enabled = !signingIn,
                icon = { Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp)) },
            )
            if (onSkip != null) TextButton("Pular login (só no debug)", onSkip, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

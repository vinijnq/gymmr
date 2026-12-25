package com.gymmr.app.entry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gymmr.app.R
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Terrain
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import com.gymmr.app.ui.drawPlateMoon
import com.gymmr.app.ui.drawStars

/** Landing and login in one place, over the same mountains: going in brings the moon up to meet you. */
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
    val move by animateFloatAsState(if (atLogin) 1f else 0f, tween(1100, easing = MoveEasing), label = "move")
    val rise = remember { Animatable(if (atLogin) 1f else 0f) }
    var travel by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(1800, easing = MoveEasing)) }
    LaunchedEffect(Unit) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis {
            // It glides slowly enough that 30 frames a second look the same and cost a fraction.
            val frame = (it - start) / 33
            travel = frame * 0.033f * ROWS_PER_SECOND
        }
    }
    BackHandler(enabled = atLogin, onBack = onBack)
    val terrain = remember { Terrain() }
    // Large text pushes the mountains down instead of running over the moon.
    var wordsBottom by remember { mutableFloatStateOf(0f) }

    Box(
        Modifier.fillMaxSize().background(Colors.Black).drawBehind {
            val unit = minOf(size.width, size.height * 0.5f)
            val landingHorizon = maxOf(size.height * 0.60f, wordsBottom + unit * 0.22f)
            val horizon = lerp(landingHorizon, size.height * 0.52f, move)
            val landingMoon = maxOf(horizon - unit * 0.20f, wordsBottom + unit * 0.15f)
            drawStars(top = lerp(maxOf(size.height * 0.42f, wordsBottom), 0f, move), bottom = horizon, alpha = rise.value)
            drawPlateMoon(
                center = Offset(
                    size.width / 2 + unit * lerp(0.24f, 0f, move),
                    lerp(horizon + unit * 0.2f, lerp(landingMoon, size.height * 0.30f, move), rise.value),
                ),
                radius = unit * lerp(0.115f, 0.27f, move),
                glow = rise.value,
                lines = 17,
            )
            terrain.draw(this, travel + move * 26f, horizon)
            drawRect(
                Brush.verticalGradient(
                    lerp(0.70f, 0.56f, move) to Color.Transparent,
                    lerp(0.90f, 0.78f, move) to Colors.Black,
                    startY = 0f,
                    endY = size.height,
                ),
            )
        }.safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = Space.MaxWidth).fillMaxSize().padding(horizontal = Space.Margin)) {
            if (atLogin) {
                Login(signingIn, error, onGoogle, onSkip, Modifier.graphicsLayer { alpha = fadeIn(move) })
            } else {
                Landing(onStart, onWordsBottom = { wordsBottom = it }, Modifier.graphicsLayer { alpha = fadeIn(1f - move) })
            }
        }
    }
}

private const val ROWS_PER_SECOND = 1.6f
private val MoveEasing = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)

/** Words only show up in the second half of the move, once the moon is out of their way. */
private fun fadeIn(move: Float) = ((move - 0.5f) * 2f).coerceIn(0f, 1f)

@Composable
private fun Landing(onStart: () -> Unit, onWordsBottom: (Float) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Wordmark(Modifier.padding(top = 16.dp))
            Spacer(Modifier.height(48.dp))
            Text("Cada treino,\num pouco\nmais alto.", Modifier.semantics { heading() }, Type.Display)
            Spacer(Modifier.height(16.dp))
            Text(
                "O gymmr monta teu treino e tua dieta, e te diz a hora de subir a carga.",
                Modifier.widthIn(max = 340.dp).onGloballyPositioned { onWordsBottom(it.boundsInRoot().bottom) },
                Type.Muted,
            )
        }
        Button("Começar", onStart, Modifier.fillMaxWidth().padding(bottom = 24.dp))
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Bora treinar.", Modifier.semantics { heading() }, Type.Display.copy(textAlign = TextAlign.Center))
            Spacer(Modifier.height(12.dp))
            Text(
                error ?: "Entra com tua conta Google, sem criar senha.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                (if (error == null) Type.Muted else Type.Strong).copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(28.dp))
            Button(
                text = if (signingIn) "Abrindo o Google" else "Continuar com o Google",
                onClick = onGoogle,
                modifier = Modifier.fillMaxWidth(),
                enabled = !signingIn,
                icon = { Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp)) },
            )
            if (onSkip != null) TextButton("Pular login (só no debug)", onSkip)
        }
    }
}

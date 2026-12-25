package com.gymmr.app.entry

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.gymmr.app.R
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ClimbingLoad
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private class Lift(val name: String, val scene: Scene, val fromKg: Double, val toKg: Double)

/** What plays on the landing. Each lift is the one its scene has the equipment for. */
private val Lifts = listOf(
    Lift("Supino reto", Scene.Sunset, fromKg = 60.0, toKg = 62.5),
    Lift("Barra fixa com peso", Scene.Night, fromKg = 7.5, toKg = 10.0),
    Lift("Agachamento livre", Scene.Dusk, fromKg = 75.0, toKg = 80.0),
)

private const val SETS = 4
private const val TICK_MILLIS = 66L
private const val REP_MILLIS = 3600L
private const val SCENE_MILLIS = REP_MILLIS * SETS + 1400L

/** Up with intent, a short hold, down slowly. Zero is the bottom of the movement. */
private fun rep(millis: Long): Float {
    val t = (millis % REP_MILLIS) / REP_MILLIS.toFloat()
    fun ease(x: Float) = x * x * (3 - 2 * x)
    return when {
        t < 0.10f -> 0f
        t < 0.42f -> ease((t - 0.10f) / 0.32f)
        t < 0.50f -> 1f
        else -> 1f - ease((t - 0.50f) / 0.50f)
    }
}

private val CameraEasing = CubicBezierEasing(0.5f, 0f, 0.1f, 1f)
private val HeadlineSize = 36.sp

/**
 * Landing and login over one landscape. Somebody trains in it, the sun climbs with every set, and going
 * in tilts the camera up to the open sky. The ground of the scene runs down behind the words.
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
    var elapsed by remember { mutableLongStateOf(REP_MILLIS * 3 / 2) }
    LaunchedEffect(Unit) {
        // Animations turned off in the system settings: hold still.
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (true) {
            delay(TICK_MILLIS)
            elapsed += TICK_MILLIS
        }
    }
    val playing by remember { derivedStateOf { (elapsed / SCENE_MILLIS % Lifts.size).toInt() } }
    val sets by remember { derivedStateOf { (elapsed % SCENE_MILLIS / REP_MILLIS).toInt().coerceAtMost(SETS) } }
    // Whatever was playing is where you log in.
    var chosen by remember { mutableIntStateOf(0) }
    if (!atLogin) chosen = playing
    val lift = Lifts[chosen]

    val move by animateFloatAsState(if (atLogin) 1f else 0f, tween(1100, easing = CameraEasing), label = "move")
    val climb by animateFloatAsState(
        if (atLogin) 1.25f else sets / SETS.toFloat(), tween(1600, easing = CameraEasing), label = "sun",
    )
    // The picture is only repainted when the sun would land on another pixel.
    val sun by remember { derivedStateOf { (climb * 90).roundToInt() / 90f } }
    val floorColor by animateColorAsState(Color(lift.scene.front), tween(1200), label = "floor")
    val skyColor by animateColorAsState(Color(lift.scene.sky.first()), tween(1200), label = "sky")
    BackHandler(enabled = atLogin, onBack = onBack)

    BoxWithConstraints(Modifier.fillMaxSize().background(floorColor)) {
        val density = LocalDensity.current
        val screen = maxHeight
        // Without room for both, the words win over the demonstration.
        val roomy = screen / density.fontScale >= 600.dp
        var landingWords by remember { mutableIntStateOf(with(density) { (screen * 0.42f).roundToPx() }) }
        var loginWords by remember { mutableIntStateOf(with(density) { (screen * 0.30f).roundToPx() }) }
        val visible = screen - with(density) { landingWords.toDp() }
        // Some extra sky for the camera to find, if the screen can spare it.
        val crop = (visible - 260.dp).coerceIn(0.dp, visible * 0.2f)
        val sceneHeight = visible + crop

        // Above the picture the sky just goes on.
        Box(Modifier.fillMaxWidth().height(visible * 0.8f).background(skyColor))
        Crossfade(
            targetState = lift.scene to atLogin,
            modifier = Modifier
                .fillMaxWidth()
                .height(sceneHeight)
                .graphicsLayer {
                    val words = lerp(landingWords.toFloat(), loginWords.toFloat(), move)
                    translationY = screen.toPx() - words - sceneHeight.toPx()
                },
            animationSpec = tween(1200),
            label = "scene",
        ) { (scene, resting) ->
            PixelScene(
                scene,
                Modifier.fillMaxSize(),
                sun = { sun },
                pixel = 2.dp,
                actor = if (resting) Actor.Dog else Actor.Athlete,
                pose = { if (resting) sin(elapsed / 420f) * 0.8f else rep(elapsed % SCENE_MILLIS) },
                ceiling = crop + 60.dp,
            )
        }
        Wordmark(Modifier.statusBarsPadding().padding(Space.Margin, 16.dp))
        Box(Modifier.align(Alignment.BottomCenter)) {
            if (atLogin) {
                Login(
                    signingIn, error, onGoogle, onSkip,
                    Modifier.onSizeChanged { loginWords = it.height }.graphicsLayer { alpha = fadeIn(move) },
                )
            } else {
                Landing(
                    lift = lift.takeIf { roomy },
                    sets = sets,
                    tallest = screen - 120.dp,
                    onStart = onStart,
                    modifier = Modifier.onSizeChanged { landingWords = it.height }.graphicsLayer { alpha = fadeIn(1f - move) },
                )
            }
        }
    }
}

/** Words only show up in the second half of the move, once the others are gone. */
private fun fadeIn(move: Float) = ((move - 0.5f) * 2f).coerceIn(0f, 1f)

private fun Modifier.words() = widthIn(max = Space.MaxWidth).fillMaxWidth().padding(horizontal = Space.Margin)

@Composable
private fun Landing(lift: Lift?, sets: Int, tallest: Dp, onStart: () -> Unit, modifier: Modifier) {
    Column(modifier.navigationBarsPadding().words()) {
        Column(Modifier.heightIn(max = tallest).verticalScroll(rememberScrollState())) {
            if (lift != null) {
                Demo(lift, sets)
                Spacer(Modifier.height(24.dp))
            }
            Text(
                "Cada treino, um pouco mais alto.",
                Modifier.semantics { heading() },
                Type.Display.copy(fontSize = HeadlineSize, lineHeight = HeadlineSize * 1.08f),
            )
            Spacer(Modifier.height(10.dp))
            Text("O gymmr monta teu treino e tua dieta, e te diz a hora de subir a carga.", style = Soft)
        }
        Button("Começar", onStart, Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 22.dp))
    }
}

/** Gray would go muddy on the colored ground, so quiet text is see-through white. */
private val Soft = Type.Body.copy(color = Color.White.copy(alpha = 0.72f))

/** The workout screen in miniature, following the person in the scene. */
@Composable
private fun Demo(lift: Lift, sets: Int) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.07f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clearAndSetSemantics { contentDescription = "Exemplo: ${lift.name} sobe de ${kilos(lift.fromKg)} pra ${kilos(lift.toKg)}" }
            .padding(18.dp, 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text(lift.name, style = Type.Strong)
                Text("+${kilos(lift.toKg - lift.fromKg)} desde a última", style = Type.Small.copy(color = lift.scene.accent))
            }
            ClimbingLoad(lift.fromKg, lift.toKg, Type.Title.copy(fontSize = Type.Title.fontSize * 1.2f))
        }
        Spacer(Modifier.height(14.dp))
        SetBar(sets, lift.scene.accent)
    }
}

/** One smooth stretch per set, filling up as it gets done. */
@Composable
private fun SetBar(sets: Int, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(SETS) { set ->
            val filled by animateFloatAsState(if (set < sets) 1f else 0f, tween(700, easing = CameraEasing), label = "set")
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                Box(Modifier.fillMaxWidth(filled).height(4.dp).clip(CircleShape).background(color))
            }
        }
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
    Column(modifier.navigationBarsPadding().words()) {
        Text(
            "Bora treinar.",
            Modifier.semantics { heading() },
            Type.Display.copy(fontSize = HeadlineSize, lineHeight = HeadlineSize * 1.08f),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            error ?: "Usa tua conta Google, sem criar senha.",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            if (error == null) Soft else Type.Strong,
        )
        Spacer(Modifier.height(22.dp))
        Button(
            text = if (signingIn) "Abrindo o Google" else "Continuar com o Google",
            onClick = onGoogle,
            modifier = Modifier.fillMaxWidth(),
            enabled = !signingIn,
            icon = { Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp)) },
        )
        if (onSkip != null) {
            TextButton("Pular login (só no debug)", onSkip, Modifier.align(Alignment.CenterHorizontally), Soft.color)
        }
        Spacer(Modifier.height(if (onSkip != null) 8.dp else 22.dp))
    }
}

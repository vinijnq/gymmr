package com.gymmr.app.entry

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.gymmr.app.R
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.Wordmark
import kotlin.random.Random

private val PanEasing = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)

/**
 * The gym, seen from the outside. Landing is the upper floors, login is the front door, and going from
 * one to the other is a camera moving down the building.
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
    val down by animateFloatAsState(if (atLogin) 1f else 0f, tween(900, easing = PanEasing), label = "down")
    BackHandler(enabled = atLogin, onBack = onBack)
    DarkSystemIcons()

    Box(Modifier.fillMaxSize().background(Facade.Wall).drawBehind { bricks() }) {
        if (down < 1f) Floors(onStart, Modifier.graphicsLayer { translationY = -down * size.height })
        if (down > 0f) FrontDoor(signingIn, error, onGoogle, onSkip, Modifier.graphicsLayer { translationY = (1f - down) * size.height })
    }
}

/** The wall is light, so the clock and battery need to be dark while it is on screen. */
@Composable
private fun DarkSystemIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = true
        onDispose { bars.isAppearanceLightStatusBars = false }
    }
}

/** A few bricks showing through the paint. */
private fun DrawScope.bricks() {
    val unit = 2.5.dp.toPx()
    val random = Random(7)
    repeat(16) {
        val at = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        // Two courses, the second one shifted, like real brickwork.
        drawRect(Color(0xFFF5B232), at, Size(unit * 7, unit * 2))
        drawRect(Color(0xFFF5B232), at + Offset(unit * 8, 0f), Size(unit * 4, unit * 2))
        drawRect(Color(0xFFF5B232), at + Offset(unit * 4, unit * 3), Size(unit * 7, unit * 2))
    }
}

@Composable
private fun Floors(onStart: () -> Unit, modifier: Modifier) {
    Box(modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Space.MaxWidth).fillMaxSize().padding(horizontal = Space.Margin).padding(bottom = 98.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Wordmark(Modifier.padding(top = 16.dp), Facade.Ink, Facade.Brick)
                Spacer(Modifier.height(24.dp))
                Text(
                    "A academia inteira no teu bolso.",
                    Modifier.semantics { heading() },
                    Type.Display.copy(color = Facade.Ink),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "O gymmr monta teu treino e tua dieta, e te diz a hora de subir a carga.",
                    style = Type.Strong.copy(color = Facade.Ink),
                )
                Spacer(Modifier.height(20.dp))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val rows = (maxHeight / 96.dp).toInt().coerceAtMost(3)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Room.entries.chunked(2).take(rows).forEach { pair ->
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { room ->
                                RoomWindow(
                                    room,
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(Facade.Ink)
                                        .padding(5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        InkButton("Começar", onStart, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun InkButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    Button(
        text,
        onClick,
        modifier.widthIn(max = Space.MaxWidth).fillMaxWidth().padding(Space.Margin, 22.dp),
        color = Facade.Ink,
        textColor = Color.White,
    )
}

@Composable
private fun FrontDoor(
    signingIn: Boolean,
    error: String?,
    onGoogle: () -> Unit,
    onSkip: (() -> Unit)?,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .statusBarsPadding()
                .widthIn(max = Space.MaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.Margin)
                .padding(top = 32.dp, bottom = 16.dp),
        ) {
            Text("Pode entrar.", Modifier.semantics { heading() }, Type.Display.copy(color = Facade.Ink))
            Spacer(Modifier.height(8.dp))
            Text(
                error ?: "Usa tua conta Google, sem criar senha.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                Type.Strong.copy(color = Facade.Ink),
            )
        }
        StreetScene(open = signingIn, Modifier.weight(1f).fillMaxWidth())
        Column(
            Modifier.fillMaxWidth().background(Facade.Street).navigationBarsPadding().padding(Space.Margin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                text = if (signingIn) "Abrindo o Google" else "Continuar com o Google",
                onClick = onGoogle,
                modifier = Modifier.widthIn(max = Space.MaxWidth).fillMaxWidth(),
                enabled = !signingIn,
                icon = { Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp)) },
            )
            if (onSkip != null) TextButton("Pular login (só no debug)", onSkip, color = Color.White)
        }
    }
}

package com.gymmr.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A question or a list under a landscape. The ground of the scene runs on behind everything, and the
 * [footer] stays in reach at the bottom.
 *
 * @param sun how high it stands, which is how screens say how far along somebody is.
 * @param tall a fixed height for the landscape, for screens with the logo in the [bar], which needs clear sky.
 * @param id changes when the content becomes another page, which starts from the top again.
 */
@Composable
fun SceneScreen(
    scene: Scene,
    actor: Actor,
    sun: Float,
    title: String,
    subtitle: String?,
    id: Any,
    bar: @Composable RowScope.() -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    tall: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ground by animateColorAsState(Color(scene.front), tween(700), label = "ground")
    val height by animateFloatAsState(sun, tween(1200), label = "sun")
    CompositionLocalProvider(LocalGround provides ground) {
        BoxWithConstraints(Modifier.fillMaxSize().background(ground)) {
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            // Without room for both, the answers win over the view.
            val spare = maxHeight / LocalDensity.current.fontScale
            val compact = spare < 700.dp
            val gap = if (compact) 8.dp else 12.dp
            val view = tall ?: if (spare < 520.dp) 84.dp else (maxHeight * 0.27f).coerceAtMost(260.dp)
            // What the landscape may shrink to, so that answers which nearly fit do not leave a little scroll behind.
            val smallest = tall ?: minOf(view, if (compact) 76.dp else 84.dp)
            Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                key(id) {
                    val scroll = rememberScrollState()
                    val arrival = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val room = constraints.maxHeight
                        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                            Layout(
                                content = {
                                    Box {
                                        LivingScene(scene, actor, Modifier.fillMaxSize(), sun = { height }, ceiling = statusBar + 58.dp)
                                        Row(
                                            Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            content = bar,
                                        )
                                    }
                                    Column(
                                        Modifier.column().padding(top = if (compact) 0.dp else 8.dp).graphicsLayer {
                                            alpha = arrival.value
                                            translationY = (1 - arrival.value) * 28.dp.toPx()
                                        },
                                    ) {
                                        Text(title, Modifier.semantics { heading() }, Headline)
                                        if (subtitle != null) {
                                            Spacer(Modifier.height(8.dp))
                                            Text(subtitle, style = Type.Muted)
                                        }
                                        Spacer(Modifier.height(if (compact) 16.dp else Space.Section))
                                        content()
                                        Spacer(Modifier.height(gap))
                                    }
                                },
                            ) { (art, body), limits ->
                                // The answers are measured first, and the landscape takes what they leave.
                                val answers = body.measure(limits.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
                                val least = (smallest + statusBar).roundToPx()
                                val most = (view + statusBar).roundToPx()
                                val picture = art.measure(Constraints.fixed(limits.maxWidth, (room - answers.height).coerceIn(least, most)))
                                layout(limits.maxWidth, picture.height + answers.height) {
                                    picture.place(0, 0)
                                    answers.place((limits.maxWidth - answers.width) / 2, picture.height)
                                }
                            }
                        }
                    }
                }
                if (footer != null) {
                    Column(Modifier.align(Alignment.CenterHorizontally).column().padding(top = gap, bottom = 16.dp), content = footer)
                }
            }
        }
    }
}

val Headline = Type.Display.copy(fontSize = 34.sp, lineHeight = 39.sp)

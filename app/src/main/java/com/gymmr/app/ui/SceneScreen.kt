package com.gymmr.app.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
            val view = tall ?: if (spare < 520.dp) 84.dp else (maxHeight * 0.27f).coerceAtMost(260.dp)
            Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                key(id) {
                    val scroll = rememberScrollState()
                    Column(Modifier.weight(1f).verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            LivingScene(scene, actor, Modifier.fillMaxWidth().height(view + statusBar), sun = { height }, ceiling = statusBar + 58.dp)
                            Row(
                                Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                content = bar,
                            )
                        }
                        Column(Modifier.column()) {
                            Text(title, Modifier.semantics { heading() }, Headline)
                            if (subtitle != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(subtitle, style = Type.Muted)
                            }
                            Spacer(Modifier.height(22.dp))
                            content()
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
                if (footer != null) {
                    Column(Modifier.align(Alignment.CenterHorizontally).column().padding(top = 8.dp, bottom = 16.dp), content = footer)
                }
            }
        }
    }
}

val Headline = Type.Display.copy(fontSize = 34.sp, lineHeight = 37.sp)

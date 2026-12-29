package com.gymmr.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gymmr.app.social.FeedScene
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

enum class Tab(val label: String) { Today("Hoje"), Training("Treino"), Food("Dieta"), Feed("Feed") }

/**
 * @param scene what Today and Training are painted with.
 * @param food what the diet shows.
 * @param feed what other people did, which says what landscape it is in. Without a server there is none.
 * @param training what the other two show, which depends on whether there is a plan yet. It gets a way to the diet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    scene: Scene, food: @Composable (bubble: @Composable () -> Unit) -> Unit, onCoach: (() -> Unit)? = null,
    feed: (@Composable (onScene: (Scene) -> Unit) -> Unit)? = null,
    training: @Composable (tab: Tab, onFood: () -> Unit) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    var seen by remember { mutableStateOf(FeedScene) }
    BackHandler(enabled = tab != Tab.Today) { tab = Tab.Today }

    val ground by animateColorAsState(Color((if (tab == Tab.Food) Scene.Valley else if (tab == Tab.Feed) seen else scene).front), tween(400), label = "ground")
    CompositionLocalProvider(LocalGround provides ground) {
        Column(Modifier.fillMaxSize().background(ground)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val bubble = @Composable {
                    if (onCoach != null && !WindowInsets.isImeVisible) CoachBubble(if (tab == Tab.Food) Scene.Valley else scene, onCoach)
                }
                rememberSaveableStateHolder().SaveableStateProvider(tab) {
                    if (tab == Tab.Food) food(bubble) else if (tab == Tab.Feed && feed != null) feed { seen = it } else {
                        training(tab) { tab = Tab.Food }
                        bubble()
                    }
                }
            }
            // Whoever is typing needs the room more.
            if (!WindowInsets.isImeVisible) TabBar(tab, Tab.entries.filter { it != Tab.Feed || feed != null }, onSelect = { tab = it })
        }
    }
}

@Composable
private fun TabBar(selected: Tab, tabs: List<Tab>, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Divider()
        Row(Modifier.widthIn(max = Space.MaxWidth).fillMaxWidth().padding(horizontal = Space.Margin, vertical = 8.dp).selectableGroup()) {
            tabs.forEach { tab ->
                val on = tab == selected
                Box(
                    Modifier
                        .weight(1f)
                        .pressable(role = Role.Tab) { onSelect(tab) }
                        .semantics { this.selected = on }
                        .background(if (on) Colors.Border else Color.Transparent)
                        .defaultMinSize(minHeight = 48.dp).padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FitText(tab.label, Type.Strong.copy(color = if (on) Colors.White else Colors.Gray))
                }
            }
        }
    }
}

/** Can slide out of the way of a button, including on a short screen. */
@Composable
private fun CoachBubble(scene: Scene, onClick: () -> Unit) {
    var height by rememberSaveable { mutableStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), contentAlignment = Alignment.BottomEnd) {
        val size = 56.dp
        val travel = (constraints.maxHeight - with(LocalDensity.current) { size.toPx() }).coerceAtLeast(1f)
        IconButton(
            Icons.Chat, "Conversar com o treinador", onClick,
            Modifier.offset { IntOffset(0, -(height * travel).toInt()) }
                .pointerInput(travel) { detectVerticalDragGestures { _, dy -> height = (height - dy / travel).coerceIn(0f, 1f) } }
                .shadow(8.dp, CircleShape),
            size = size, color = scene.accent, iconColor = Colors.Black,
        )
    }
}

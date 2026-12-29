package com.gymmr.app.rank

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.clickableQuietly
import com.gymmr.app.ui.column

private const val MOST = 4

/** After a workout that took somebody up, over whatever is there. The whole of them comes first, then the highest muscle. */
@Composable
fun RiseScreen(rises: List<Rise>, onSee: () -> Unit, onClose: () -> Unit) {
    val sorted = remember(rises) { rises.sortedWith(compareBy<Rise> { it.muscle != null }.thenByDescending { it.standing.altitude }) }
    val main = sorted.firstOrNull() ?: return
    val rest = sorted.drop(1)
    val division = main.standing.division
    val haptics = LocalHapticFeedback.current
    val arrival = remember(main) { Animatable(0.4f) }
    LaunchedEffect(main) {
        arrival.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    BackHandler(onBack = onClose)
    CompositionLocalProvider(LocalGround provides division.deep) {
        Box(Modifier.fillMaxSize().background(division.deep).clickableQuietly {}) {
            val high = main.standing.altitude
            Stretch(high, high, Modifier.fillMaxSize(), level = 0.30f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.30f to division.deep.copy(alpha = 0.25f), 0.62f to division.deep, 1f to division.deep)))
            Column(Modifier.align(Alignment.BottomCenter).column().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Emblem(division, 208.dp, Modifier.graphicsLayer { scaleX = arrival.value; scaleY = arrival.value; alpha = ((arrival.value - 0.4f) / 0.4f).coerceIn(0f, 1f) })
                Spacer(Modifier.height(18.dp))
                Column(Modifier.semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(main.muscle?.let { "${it.label} subiu" } ?: "Você subiu", style = Type.Muted)
                    FitText(main.standing.label, Type.Display.copy(fontSize = 54.sp, lineHeight = 60.sp, color = division.light, textAlign = TextAlign.Center))
                }
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    rest.take(MOST).forEach { one ->
                        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Emblem(one.standing.division, 40.dp)
                            FitText(one.muscle?.label ?: "Geral", Type.Strong, Modifier.weight(1f))
                            Text(one.standing.label, style = Type.Strong.copy(color = one.standing.division.light))
                        }
                    }
                    if (rest.size > MOST) Text("e mais ${rest.size - MOST}", style = Type.Small.copy(color = Colors.Gray))
                }
                Spacer(Modifier.height(26.dp))
                Button("Ver minha divisão", onSee, Modifier.fillMaxWidth())
                TextButton("Fechar", onClose)
            }
        }
    }
}

package com.gymmr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import com.gymmr.app.home.kilos
import kotlin.math.roundToInt

/** A load that climbs from what was lifted last time to what goes on the bar today, half a kilo at a time. */
@Composable
fun ClimbingLoad(from: Double, to: Double, style: TextStyle, modifier: Modifier = Modifier) {
    val load = remember(from, to) { Animatable(from.toFloat()) }
    LaunchedEffect(load) { load.animateTo(to.toFloat(), tween(900, delayMillis = 500, easing = FastOutSlowInEasing)) }
    Text(
        kilos((load.value * 2).roundToInt() / 2.0),
        modifier.clearAndSetSemantics { contentDescription = kilos(to) },
        style,
    )
}

package com.gymmr.app.rank

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.home.formatted
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import kotlin.math.roundToInt

private val Night = Color(0xFF0D0A18)

/** The whole mountain, with what every division takes. It opens at the height somebody is. */
@Composable
fun ClimbScreen(rank: Rank, onBack: () -> Unit) {
    val at = rank.overall?.altitude ?: 0.15f
    val scroll = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BackHandler(onBack = onBack)
    CompositionLocalProvider(LocalGround provides Night) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
            val view = rememberView(constraints.maxWidth, at)
            val density = LocalDensity.current
            val room = constraints.maxHeight
            if (view != null) {
                val side = view.side
                val whole = with(density) { (view.mountain.h * side).toDp() }
                LaunchedEffect(view) { scroll.scrollTo((view.mountain.rowOf(at) * side - room * 0.5f).roundToInt().coerceAtLeast(0)) }
                Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = statusBar + 58.dp)) {
                    Canvas(Modifier.fillMaxWidth().height(whole)) {
                        drawImage(view.picture, dstOffset = IntOffset.Zero, dstSize = IntSize(view.mountain.w * side, view.mountain.h * side), filterQuality = FilterQuality.None)
                    }
                    Division.entries.forEach { division ->
                        val here = rank.overall?.division == division
                        // Over the flag, and the one of whoever is there right below or above them.
                        val level = when {
                            here && at - division.ordinal >= 0.5f -> at - 0.03f
                            here -> at + 0.68f
                            division == Division.God -> 8.46f
                            else -> division.ordinal + 0.72f
                        }
                        val row = view.mountain.rowOf(level.coerceAtMost(8.55f))
                        Plaque(
                            division, rank.marks.find { it.division == division }, here,
                            Modifier.offset(y = with(density) { (row * side).toDp() }).padding(horizontal = 14.dp),
                        )
                    }
                }
            }
            // The plaques go by under this.
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().background(Night).padding(top = statusBar + 8.dp, bottom = 10.dp), Arrangement.Center) {
                    Row(Modifier.column(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        IconButton(Icons.Back, "Voltar", onBack)
                        Column {
                            Text("A montanha", Modifier.semantics { heading() }, Type.Strong)
                            Text("O que cada divisão pede pro seu peso", style = Type.Small)
                        }
                    }
                }
                Divider()
            }
        }
    }
}

@Composable
private fun Plaque(division: Division, mark: Mark?, here: Boolean, modifier: Modifier) {
    Row(
        modifier.background(division.deep.copy(alpha = 0.92f), CardShape).border(if (here) 2.dp else 1.dp, if (here) division.light else Colors.Border, CardShape)
            .semantics(mergeDescendants = true) {}.padding(12.dp, 10.dp, 16.dp, 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Emblem(division, 60.dp)
        Column {
            Text(if (here) "${division.label}, você está aqui" else division.label, Modifier.semantics { heading() }, Type.Strong.copy(color = division.light))
            if (mark != null) {
                Text("Supino 8 × ${mark.bench.formatted()} kg", style = Type.Small)
                // With big letters there is only room for one of them before the next plaque.
                if (LocalDensity.current.fontScale < 1.25f) {
                    Text("Agachamento 8 × ${mark.squat.formatted()} kg", style = Type.Small)
                    Text("Terra 8 × ${mark.deadlift.formatted()} kg", style = Type.Small)
                }
            } else if (division == Division.Bronze) Text("Todo mundo começa aqui", style = Type.Small)
        }
    }
}

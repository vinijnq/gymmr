package com.gymmr.app.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** Calories left on top, today's meals below. Tap a meal when you have eaten it. */
@Composable
fun FoodTab(eaten: Eaten, onToggle: (Int) -> Unit) {
    val fraction by animateFloatAsState(eaten.fraction, tween(700), label = "eaten")
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.verticalScroll(scroll)) {
            PixelScene(Scene.Valley, Modifier.fillMaxWidth().height(320.dp), sun = { fraction }, ceiling = 48.dp)
            Column(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = Space.MaxWidth)
                    .padding(horizontal = Space.Margin)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    "${eaten.left.formatted()} kcal",
                    Modifier.semantics { heading() },
                    Type.Display,
                )
                Text("sobrando de ${eaten.plan.targetKcal.formatted()} hoje", style = Type.Muted)
                Spacer(Modifier.height(20.dp))
                Bar(fraction, Scene.Valley.accent)
                Spacer(Modifier.height(20.dp))
                Macros(eaten)
                Spacer(Modifier.height(28.dp))
                Card {
                    eaten.plan.meals.forEachIndexed { index, meal ->
                        if (index > 0) Divider()
                        MealRow(meal, eaten.has(index), onClick = { onToggle(index) })
                    }
                }
            }
        }
        StatusBarScrim { scroll.value }
    }
}

@Composable
fun Macros(eaten: Eaten) {
    Row(Modifier.fillMaxWidth()) {
        eaten.macros.forEach { (name, grams, target) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(name, style = Type.Small)
                Text("$grams de $target\u00A0g", style = Type.Strong)
            }
        }
    }
}

@Composable
private fun MealRow(meal: Meal, eaten: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(label = if (eaten) "Desmarcar" else "Marcar como comido", role = Role.Checkbox, onClick = onClick)
            .semantics { toggleableState = if (eaten) ToggleableState.On else ToggleableState.Off }
            .padding(20.dp, 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Check(eaten)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text("${meal.name}, ${meal.time}", style = Type.Strong)
            Text(meal.food, style = Type.Small)
        }
        Text(meal.kcal.formatted(), style = Type.Strong)
    }
}

@Composable
private fun Check(on: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Canvas(
        Modifier
            .size(26.dp)
            .background(if (on) Scene.Valley.accent else Color.Transparent, shape)
            .border(1.5.dp, if (on) Scene.Valley.accent else Colors.Gray, shape),
    ) {
        if (!on) return@Canvas
        val tick = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.67f)
            lineTo(size.width * 0.73f, size.height * 0.35f)
        }
        drawPath(tick, Colors.Black, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

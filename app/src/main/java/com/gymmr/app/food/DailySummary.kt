package com.gymmr.app.food

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymmr.app.home.formatted
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import kotlin.math.abs
import kotlin.math.roundToInt

private val Ground = Color(FoodScene.front)
private val MacroColors = listOf(Scene.Beach.accent, Color(FoodScene.sun), Scene.Dusk.accent)

@Composable
internal fun DailySummary(plate: Plate, onPlan: () -> Unit) {
    val progress by animateFloatAsState(plate.fraction, tween(600), label = "calories")
    Card(color = Ground) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 306.dp * LocalDensity.current.fontScale
            Column {
                Energy(plate, progress, compact)
                Breakdown(plate, progress, compact, onPlan)
            }
        }
    }
}

@Composable
private fun Energy(plate: Plate, progress: Float, compact: Boolean) {
    val left = plate.left
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            PixelScene(FoodScene, Modifier.fillMaxWidth(if (compact) 0.48f else 0.66f).fillMaxHeight(), sun = { progress })
            Spacer(Modifier.matchParentSize().background(Brush.horizontalGradient(
                (if (compact) 0.52f else 0.34f) to Ground,
                (if (compact) 0.64f else 0.44f) to Ground.copy(alpha = 0.86f),
                (if (compact) 0.84f else 0.7f) to Color.Transparent,
            )))
            Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(
                0.55f to Color.Transparent, 1f to Ground,
            )))
        }
        Column(Modifier.fillMaxWidth(if (compact) 0.74f else 0.62f)
            .semantics(mergeDescendants = true) { heading() }.padding(start = Space.CardInset, top = 18.dp, bottom = 18.dp)) {
            val label = when {
                left == null -> "Calorias consumidas"
                left < 0 -> "Acima da meta"
                left == 0 -> "Meta atingida"
                else -> "Calorias restantes"
            }
            Text(label, style = Type.Strong.copy(color = FoodScene.accent))
            Spacer(Modifier.height(4.dp))
            val amount = if (left == null || left == 0) plate.eaten.kcal else abs(left)
            BasicText(buildAnnotatedString {
                append(amount.formatted())
                withStyle(Type.Strong.copy(fontSize = 19.sp).toSpanStyle()) { append(" kcal") }
            }, style = Type.Display, maxLines = 1, autoSize = TextAutoSize.StepBased(22.sp, Type.Display.fontSize))
        }
    }
}

@Composable
private fun Breakdown(plate: Plate, progress: Float, compact: Boolean, onPlan: () -> Unit) {
    val goals = plate.goals
    Column(Modifier.fillMaxWidth().background(Colors.Card).padding(Space.CardInset)) {
        if (goals != null) {
            if (compact) {
                Text("${plate.eaten.kcal.formatted()} de ${goals.kcal.formatted()} kcal", style = Type.Small)
            } else {
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween) {
                    Text("${plate.eaten.kcal.formatted()} kcal consumidas", style = Type.Small)
                    Text("Meta de ${goals.kcal.formatted()} kcal", style = Type.Small)
                }
            }
            Spacer(Modifier.height(8.dp))
            Bar(progress, FoodScene.accent)
            Spacer(Modifier.height(18.dp))
        }
        MacroProgress(plate, compact)
        if (goals == null) TextButton("Definir metas", onPlan, Modifier.align(Alignment.CenterHorizontally), color = FoodScene.accent)
    }
}

@Composable
private fun MacroProgress(plate: Plate, stacked: Boolean) {
    @Composable
    fun Macro(index: Int, modifier: Modifier) {
        val (name, grams, target) = plate.macros[index]
        val color = MacroColors[index]
        Column(modifier.semantics(mergeDescendants = true) {}) {
            val value = if (target == null) "${grams.roundToInt()}\u00A0g" else "${grams.roundToInt()} de ${target.roundToInt()}\u00A0g"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.size(7.dp).background(color, CircleShape))
                Text(name, if (stacked) Modifier.weight(1f) else Modifier, Type.Small)
                if (stacked) Text(value, style = Type.Strong.copy(fontSize = 15.sp))
            }
            if (!stacked) Text(value, style = Type.Strong.copy(fontSize = 15.sp))
            if (target != null && target > 0) {
                Spacer(Modifier.height(7.dp))
                Bar((grams / target).toFloat(), color, Modifier.height(4.dp))
            }
        }
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            plate.macros.indices.forEach { Macro(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            plate.macros.indices.forEach { Macro(it, Modifier.weight(1f)) }
        }
    }
}

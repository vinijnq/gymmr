package com.gymmr.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

val ButtonShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(18.dp)

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.Body) {
    BasicText(text = text, modifier = modifier, style = style)
}

/** Our answer to the ripple: the thing you press sinks a little. */
fun Modifier.pressable(
    enabled: Boolean = true,
    label: String? = null,
    shape: Shape = ButtonShape,
    role: Role = Role.Button,
    onClick: () -> Unit,
) = composed {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "press")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(if (focused) Modifier.border(2.dp, Colors.White, shape) else Modifier)
        .clip(shape)
        .clickable(
            interactionSource = interactions,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = label,
            onClick = onClick,
        )
}

/** White for the one thing to do on a screen, outlined for everything else. */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .pressable(enabled = enabled, onClick = onClick)
            .background(if (outlined) Colors.Card else Colors.White)
            .then(if (outlined) Modifier.border(1.dp, Colors.Border, ButtonShape) else Modifier)
            .defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke()
        Text(
            text,
            style = Type.Strong.copy(color = if (outlined) Colors.White else Colors.Black, textAlign = TextAlign.Center),
        )
    }
}

@Composable
fun TextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.Strong.copy(color = Colors.Gray))
    }
}

fun Modifier.card() = this.clip(CardShape).background(Colors.Card).border(1.dp, Colors.Border, CardShape)

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().card(), content = content)
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Colors.Border))
}

/** Progress in blocks, like the scenes. */
@Composable
fun PixelBar(fraction: Float, color: Color, modifier: Modifier = Modifier, blocks: Int = 20) {
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (blocks - 1)) / blocks
        repeat(blocks) { i ->
            val on = i < (fraction * blocks).roundToInt()
            drawRect(if (on) color else Colors.Border, Offset(i * (width + gap), 0f), Size(width, size.height))
        }
    }
}

@Composable
fun Logo(modifier: Modifier = Modifier, size: Dp = 26.dp) {
    Canvas(modifier.size(size)) { drawPlateMoon(center, this.size.minDimension / 2, glow = 0f, lines = 5, hole = 0.27f) }
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo()
        Text("gymmr", style = Type.Title.copy(fontSize = Type.Title.fontSize * 0.85f))
    }
}

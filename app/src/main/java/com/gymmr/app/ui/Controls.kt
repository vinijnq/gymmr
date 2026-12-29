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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ButtonShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(18.dp)

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.Body) {
    BasicText(text = text, modifier = modifier, style = style)
}

/** One line for a cell whose width is given. It shrinks instead of breaking a word in two. */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(6.sp, style.fontSize, 0.5.sp))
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
    color: Color = if (outlined) Colors.Card else Colors.White,
    textColor: Color = if (outlined) Colors.White else Colors.Black,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .pressable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .background(color)
            .then(if (outlined) Modifier.border(1.dp, Colors.Border, ButtonShape) else Modifier)
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke()
        Text(
            text,
            style = Type.Strong.copy(color = textColor, textAlign = TextAlign.Center),
        )
    }
}

@Composable
fun TextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Colors.Gray) {
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.Strong.copy(color = color, textAlign = TextAlign.Center))
    }
}

fun Modifier.card(color: Color = Colors.Card) =
    this.clip(CardShape).background(color).border(1.dp, Colors.Border, CardShape)

/** For controls that lie on top of a scene. */
@Composable
fun veil() = LocalGround.current.copy(alpha = 0.78f)

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = Colors.Card, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().card(color), content = content)
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Colors.Border))
}

/** Progress in [parts] smooth stretches, each one filling up in turn. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, parts: Int = 1) {
    Canvas(modifier.fillMaxWidth().height(if (parts == 1) 6.dp else 4.dp)) {
        val gap = (if (parts > 8) 3.dp else 6.dp).toPx()
        val part = Size((size.width - gap * (parts - 1)) / parts, size.height)
        val round = CornerRadius(size.height / 2)
        repeat(parts) { i ->
            val left = Offset(i * (part.width + gap), 0f)
            drawRoundRect(Colors.Empty, left, part, round)
            val filled = (fraction * parts - i).coerceIn(0f, 1f)
            if (filled > 0f) drawRoundRect(color, left, Size(part.width * filled, part.height), round)
        }
    }
}

/** Steps going up, and the sun they go up to. */
@Composable
private fun Logo(size: Dp = 28.dp) {
    Canvas(Modifier.size(size)) { logo(this.size.width) }
}

internal fun DrawScope.logo(side: Float) {
    val round = side * 0.05f
    // Drawn slightly small and then outlined with round joins, which is what softens the corners.
    val steps = Path().apply {
        moveTo(round, side - round)
        lineTo(round, side * 0.70f)
        lineTo(side * 0.37f, side * 0.70f)
        lineTo(side * 0.37f, side * 0.40f)
        lineTo(side * 0.69f, side * 0.40f)
        lineTo(side * 0.69f, side * 0.10f)
        lineTo(side - round, side * 0.10f)
        lineTo(side - round, side - round)
        close()
    }
    drawPath(steps, Colors.White)
    drawPath(steps, Colors.White, style = Stroke(round * 2, join = StrokeJoin.Round))
    drawCircle(Scene.Sunset.accent, side * 0.155f, Offset(side * 0.22f, side * 0.22f))
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo()
        Text("gymmr", style = Type.Title.copy(fontSize = Type.Title.fontSize * 0.85f))
    }
}

/** The one column everything lines up in. */
fun Modifier.column() = widthIn(max = Space.MaxWidth).fillMaxWidth().padding(horizontal = Space.Margin)

/** Keeps the clock readable once content scrolls under it. */
@Composable
fun StatusBarScrim(scrolled: () -> Int) {
    Spacer(
        Modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .graphicsLayer { alpha = (scrolled() / 300f).coerceAtMost(0.92f) }
            .background(LocalGround.current),
    )
}

/** For taps on things that are not buttons, like the dark around a sheet. */
fun Modifier.clickableQuietly(onClick: () -> Unit) = composed {
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

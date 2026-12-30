package com.gymmr.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line drawings on a grid of 24, all with the same stroke. */
object Icons {
    val Chat = lines("M21 11.5 C21 16.3 17 20 12 20 C10.4 20 9 19.7 7.8 19 L3 21 L4.3 16.2 C3.4 14.9 3 13.3 3 11.5 C3 6.7 7 3 12 3 C17 3 21 6.7 21 11.5 Z M8 11.5 H8.1 M12 11.5 H12.1 M16 11.5 H16.1")
    val Heart = lines("M12 19 C6 15 4 12 4 9.2 C4 6.9 5.8 5 8 5 C9.8 5 11.3 6.2 12 7.6 C12.7 6.2 14.2 5 16 5 C18.2 5 20 6.9 20 9.2 C20 12 18 15 12 19 Z")
    val Back = lines("M15 5 L8 12 L15 19")
    val Close = lines("M6 6 L18 18 M18 6 L6 18")
    val Check = lines("M5 12.5 L10 17.5 L19 7")
    val Send = lines("M12 19 V5 M6 11 L12 5 L18 11")
    val Undo = lines("M8 5 L4 9 L8 13 M4 9 H14 A5 5 0 0 1 14 19 H9")
    val Plus = lines("M12 5 V19 M5 12 H19")
    val Minus = lines("M5 12 H19")
    val Mic = lines("M12 3 A3 3 0 0 1 15 6 V11 A3 3 0 0 1 9 11 V6 A3 3 0 0 1 12 3 M5.5 11 A6.5 6.5 0 0 0 18.5 11 M12 17.5 V21")
    val Camera = lines("M4 8 H7.5 L9 5.5 H15 L16.5 8 H20 V18.5 H4 Z M12 10 A3 3 0 0 1 12 16 A3 3 0 0 1 12 10")
    val Sound = lines("M4 9.5 V14.5 H7.5 L12 18.5 V5.5 L7.5 9.5 Z M15.5 9 A4.2 4.2 0 0 1 15.5 15 M18 6.5 A7.8 7.8 0 0 1 18 17.5")
    val Muted = lines("M4 9.5 V14.5 H7.5 L12 18.5 V5.5 L7.5 9.5 Z M16 9.5 L21 14.5 M21 9.5 L16 14.5")
    val Unsure = lines("M8.5 9 A3.5 3.5 0 1 1 12 12.7 V14.2 M12 18 V18.1")

    val Search = lines("M17 10.5 A6.5 6.5 0 1 1 4 10.5 A6.5 6.5 0 1 1 17 10.5 M15.5 15.5 L21 21")
    val Scale = lines("M7 3 H17 Q21 3 21 7 V17 Q21 21 17 21 H7 Q3 21 3 17 V7 Q3 3 7 3 M8 8 Q12 5 16 8 M12 11 L14 8")
    val Bowl = lines("M3 11 H21 Q20 18 14 19 H10 Q4 18 3 11 Z M9 20 H15 M8 8 Q7 7 8 5 M12 7 Q11 5 12 3 M16 8 Q15 7 16 5")
    val List = lines("M9 6 H20 M9 12 H20 M9 18 H20 M4.5 6 V6.1 M4.5 12 V12.1 M4.5 18 V18.1")

    val Edit = lines("M4 20 L5 15.5 L16 4.5 L19.5 8 L8.5 19 Z M13.5 7 L17 10.5")
    val Up = lines("M3 19 L9.5 8 L13 13.5 L15.5 10 L21 19 Z M9.5 8 V3.5 L13.5 5 L9.5 6.5")
    val Bell = lines("M6 16.5 V11 A6 6 0 0 1 18 11 V16.5 L19.5 18.5 H4.5 Z M10 21 H14")
    val More = lines("M5.5 12 H5.6 M12 12 H12.1 M18.5 12 H18.6")
    val Person = lines("M12 4 A4 4 0 0 1 12 12 A4 4 0 0 1 12 4 M4.5 20.5 C5.5 16.5 8.5 15 12 15 C15.5 15 18.5 16.5 19.5 20.5")
    val Share = lines("M12 15 V3.5 M7.5 8 L12 3.5 L16.5 8 M5 12.5 V20 H19 V12.5")

    private fun lines(path: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.White), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}

@Composable
fun Icon(icon: ImageVector, modifier: Modifier = Modifier, color: Color = Colors.White, size: Dp = 22.dp) {
    Image(icon, null, modifier.size(size), colorFilter = ColorFilter.tint(color))
}

@Composable
fun IconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    color: Color = Colors.Card,
    iconColor: Color = Colors.White,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(size)
            .pressable(enabled = enabled, shape = shape, onClick = onClick)
            .background(color)
            .border(1.dp, Colors.Border, shape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, color = iconColor)
    }
}

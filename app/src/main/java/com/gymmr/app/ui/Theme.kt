package com.gymmr.app.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gymmr.app.R

/**
 * Color only comes from the scenes. Everything quiet is see-through white, so it takes on the ground of
 * whatever scene it lies on.
 */
object Colors {
    val Black = Color(0xFF080808)
    val White = Color(0xFFF7F7F7)
    val Card = Color.White.copy(alpha = 0.06f)
    val Border = Color.White.copy(alpha = 0.11f)
    val Empty = Color.White.copy(alpha = 0.16f)
    val Gray = Color.White.copy(alpha = 0.75f)
}

/** The ground of the scene on this screen, which runs on behind the content. */
val LocalGround = compositionLocalOf { Colors.Black }

object Space {
    val Margin = 20.dp
    val CardInset = 16.dp
    val RowInset = 14.dp
    val Section = 24.dp
    val MaxWidth = 480.dp
}

private fun mona(weight: Int) = Font(
    resId = R.font.mona_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(100f)),
)

private val Mona = FontFamily(mona(420), mona(560), mona(640))

object Type {
    val Display = TextStyle(
        fontFamily = Mona,
        fontWeight = FontWeight(640),
        fontSize = 44.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.045).em,
        color = Colors.White,
    )
    val Title = Display.copy(fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.03).em)
    val Body = TextStyle(
        fontFamily = Mona,
        fontWeight = FontWeight(420),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        color = Colors.White,
    )
    val Muted = Body.copy(color = Colors.Gray)
    val Strong = Body.copy(fontWeight = FontWeight(560))
    val Small = Muted.copy(fontSize = 14.sp, lineHeight = 20.sp)
}

package com.gymmr.app.ui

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

/** The interface is black, white and gray. Color only comes from the scenes. */
object Colors {
    val Black = Color(0xFF080808)
    val Card = Color(0xFF111112)
    val Border = Color(0xFF29292B)
    val Empty = Color(0xFF353538)
    val White = Color(0xFFF7F7F7)
    val Gray = Color(0xFFA0A0A5)
}

object Space {
    val Margin = 20.dp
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

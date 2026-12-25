package com.gymmr.app.home

import java.text.NumberFormat
import java.util.Locale

val Portuguese: Locale = Locale.forLanguageTag("pt-BR")
fun Number.formatted(): String = NumberFormat.getInstance(Portuguese).format(this)

fun kilos(kg: Double) = "${kg.formatted()}\u00A0kg"

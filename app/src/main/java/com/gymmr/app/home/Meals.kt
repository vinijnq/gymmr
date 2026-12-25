package com.gymmr.app.home

import java.text.NumberFormat
import java.util.Locale

val Portuguese: Locale = Locale.forLanguageTag("pt-BR")
fun Number.formatted(): String = NumberFormat.getInstance(Portuguese).format(this)

fun kilos(kg: Double) = "${kg.formatted()}\u00A0kg"

data class Meal(val name: String, val time: String, val food: String, val protein: Int, val carbs: Int, val fat: Int) {
    val kcal get() = protein * 4 + carbs * 4 + fat * 9
}

/** Made-up numbers so the diet has something to show until the real one exists. */
val SampleMeals = listOf(
    Meal("Café da manhã", "07:30", "Ovos, pão e banana", protein = 30, carbs = 54, fat = 16),
    Meal("Almoço", "12:30", "Frango, arroz, feijão e salada", protein = 55, carbs = 90, fat = 20),
    Meal("Lanche", "16:00", "Iogurte, aveia e whey", protein = 30, carbs = 48, fat = 12),
    Meal("Jantar", "20:30", "Carne moída, batata e legumes", protein = 45, carbs = 80, fat = 20),
    Meal("Ceia", "22:30", "Queijo branco e fruta", protein = 20, carbs = 18, fat = 12),
)

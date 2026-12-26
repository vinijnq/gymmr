package com.gymmr.app.gym

import androidx.annotation.DrawableRes
import com.gymmr.app.R
import java.util.UUID
import kotlinx.serialization.Serializable

/** Whether a gym has something. [Unsure] counts as not having it, and gets asked again at the gym. */
@Serializable
enum class Has(val label: String) { Yes("Tem"), No("Não tem"), Unsure("Não sei") }

/**
 * What a gym may have. To add one, make its model and picture with `art/equipment.py` and put an entry here.
 * The names are stored, so they never change.
 *
 * @param model the file in `assets/equipment`.
 * @param turn how many degrees to turn it so that its best side shows.
 */
enum class Equipment(val label: String, val use: String, val model: String, @DrawableRes val picture: Int, val turn: Float) {
    Dumbbells("Halteres", "Pesos de mão. Servem pra quase tudo.", "dumbbells", R.drawable.gym_dumbbells, 30f),
    Barbell("Barra com anilhas", "Supino, terra, remada e agachamento.", "barbell", R.drawable.gym_barbell, 40f),
    Bench("Banco regulável", "Deita, inclina ou senta pra usar os pesos.", "bench", R.drawable.gym_bench, 45f),
    SquatRack("Rack de agachamento", "Segura a barra na altura certa pra agachar.", "rack", R.drawable.gym_rack, 32f),
    PullUpBar("Barra fixa", "Puxa o próprio corpo. Costas e bíceps.", "pull_up_bar", R.drawable.gym_pull_up_bar, 30f),
    LatPulldown("Puxada alta", "Puxa a barra de cima até o peito. Costas.", "lat_pulldown", R.drawable.gym_lat_pulldown, 40f),
    CableCrossover("Crossover", "Duas torres de cabo. Peito, braço e ombro.", "crossover", R.drawable.gym_crossover, 22f),
    LegPress("Leg press", "Empurra a plataforma com os pés. Coxa e glúteo.", "leg_press", R.drawable.gym_leg_press, 45f),
    LegExtension("Cadeira extensora", "Senta e estica os joelhos. Frente da coxa.", "leg_extension", R.drawable.gym_leg_extension, 40f),
    LegCurl("Mesa flexora", "Deita de bruços e dobra os joelhos. Atrás da coxa.", "leg_curl", R.drawable.gym_leg_curl, 56f),
    Treadmill("Esteira", "Caminhada, com ou sem inclinação, e corrida.", "treadmill", R.drawable.gym_treadmill, 48f),
    ExerciseBike("Bicicleta ergométrica", "Pedala sentado, sem impacto.", "exercise_bike", R.drawable.gym_exercise_bike, 58f),
    Elliptical("Elíptico", "Perna e braço juntos, sem impacto.", "elliptical", R.drawable.gym_elliptical, 55f),
    Rower("Remo ergométrico", "Empurra com a perna e puxa o cabo. Corpo todo.", "rower", R.drawable.gym_rower, 58f),
}

/**
 * A place to train. It has an id of its own and belongs to nobody in particular, so several people may
 * train at the same one some day.
 *
 * @param saved whether the person went through it and said it was done.
 */
@Serializable
data class Gym(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    private val equipment: Map<String, Has> = emptyMap(),
    val saved: Boolean = false,
) {
    operator fun get(item: Equipment): Has? = equipment[item.name]
    fun with(item: Equipment, has: Has?) = copy(equipment = if (has == null) equipment - item.name else equipment + (item.name to has))

    val available get() = Equipment.entries.filter { this[it] == Has.Yes }
    val unanswered get() = Equipment.entries.filter { this[it] == null }

    /** What to check at the gym: anything unsure, and anything the app learned about after this gym was saved. */
    val toCheck get() = Equipment.entries.filter { this[it] == null || this[it] == Has.Unsure }
}

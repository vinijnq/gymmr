package com.gymmr.app.home

import com.gymmr.app.ui.Scene
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

val Portuguese: Locale = Locale.forLanguageTag("pt-BR")
fun Number.formatted(): String = NumberFormat.getInstance(Portuguese).format(this)

fun kilos(kg: Double) = "${kg.formatted()}\u00A0kg"

/** [lastKg] is what was lifted the last time around. */
data class Exercise(val name: String, val sets: Int, val reps: Int, val loadKg: Double, val lastKg: Double) {
    val load get() = kilos(loadKg)
    val gainKg get() = loadKg - lastKg
}

data class Workout(
    val title: String,
    val scene: Scene,
    val time: String,
    val minutes: Int,
    val coachNote: String,
    val exercises: List<Exercise>,
) {
    val totalSets = exercises.sumOf { it.sets }

    /** The lift that went up the most, which is what the coach talks about. */
    val highlight = exercises.maxBy { it.gainKg }

    /** How many sets of the exercise at [index] are done after [done] sets of the whole workout. */
    fun setsDoneIn(index: Int, done: Int): Int {
        val before = exercises.take(index).sumOf { it.sets }
        return (done - before).coerceIn(0, exercises[index].sets)
    }

    /** The exercise the next set belongs to, or null once everything is done. */
    fun currentExercise(done: Int): Int? =
        exercises.indices.firstOrNull { setsDoneIn(it, done) < exercises[it].sets }
}

data class Meal(val name: String, val time: String, val food: String, val protein: Int, val carbs: Int, val fat: Int) {
    val kcal get() = protein * 4 + carbs * 4 + fat * 9
}

/** [week] starts on Monday, null is a rest day. [today] always has a workout. */
data class Plan(val week: List<Workout?>, val today: Int, val meals: List<Meal>) {
    val workout: Workout = requireNotNull(week[today])
    val targetKcal = meals.sumOf { it.kcal }
}

private val Push = Workout(
    title = "Peito e tríceps",
    scene = Scene.Sunset,
    time = "18:30",
    minutes = 55,
    coachNote = "Na última tu fechou as quatro séries com 60\u00A0kg.",
    exercises = listOf(
        Exercise("Supino reto", sets = 4, reps = 8, loadKg = 62.5, lastKg = 60.0),
        Exercise("Supino inclinado", sets = 4, reps = 10, loadKg = 22.0, lastKg = 22.0),
        Exercise("Crucifixo no cabo", sets = 3, reps = 12, loadKg = 15.0, lastKg = 12.5),
        Exercise("Tríceps na corda", sets = 4, reps = 12, loadKg = 27.5, lastKg = 27.5),
        Exercise("Tríceps francês", sets = 3, reps = 10, loadKg = 20.0, lastKg = 20.0),
    ),
)

private val Pull = Workout(
    title = "Costas e bíceps",
    scene = Scene.Night,
    time = "18:30",
    minutes = 60,
    coachNote = "Na última tu fechou as quatro séries com 52,5\u00A0kg.",
    exercises = listOf(
        Exercise("Puxada na frente", sets = 4, reps = 10, loadKg = 55.0, lastKg = 52.5),
        Exercise("Remada curvada", sets = 4, reps = 10, loadKg = 50.0, lastKg = 50.0),
        Exercise("Remada baixa", sets = 3, reps = 12, loadKg = 45.0, lastKg = 45.0),
        Exercise("Rosca direta", sets = 4, reps = 10, loadKg = 25.0, lastKg = 22.5),
        Exercise("Rosca martelo", sets = 3, reps = 12, loadKg = 12.0, lastKg = 12.0),
    ),
)

private val Legs = Workout(
    title = "Perna completa",
    scene = Scene.Dusk,
    time = "18:30",
    minutes = 65,
    coachNote = "Já são duas semanas sobrando repetição com 75\u00A0kg.",
    exercises = listOf(
        Exercise("Agachamento livre", sets = 4, reps = 8, loadKg = 80.0, lastKg = 75.0),
        Exercise("Leg press", sets = 4, reps = 12, loadKg = 160.0, lastKg = 160.0),
        Exercise("Terra romeno", sets = 3, reps = 10, loadKg = 60.0, lastKg = 55.0),
        Exercise("Mesa flexora", sets = 3, reps = 12, loadKg = 40.0, lastKg = 40.0),
        Exercise("Panturrilha em pé", sets = 4, reps = 15, loadKg = 70.0, lastKg = 70.0),
    ),
)

val SampleWorkouts = listOf(Push, Pull, Legs)

/** Made-up numbers so the screens have something to show until the real plan exists. */
fun samplePlan(today: DayOfWeek = LocalDate.now().dayOfWeek): Plan {
    val week = mutableListOf(Push, Pull, Legs, null, Push, Pull, null)
    val index = today.value - 1
    if (week[index] == null) week[index] = Legs
    return Plan(
        week = week,
        today = index,
        meals = listOf(
            Meal("Café da manhã", "07:30", "Ovos, pão e banana", protein = 30, carbs = 54, fat = 16),
            Meal("Almoço", "12:30", "Frango, arroz, feijão e salada", protein = 55, carbs = 90, fat = 20),
            Meal("Lanche", "16:00", "Iogurte, aveia e whey", protein = 30, carbs = 48, fat = 12),
            Meal("Jantar", "20:30", "Carne moída, batata e legumes", protein = 45, carbs = 80, fat = 20),
            Meal("Ceia", "22:30", "Queijo branco e fruta", protein = 20, carbs = 18, fat = 12),
        ),
    )
}

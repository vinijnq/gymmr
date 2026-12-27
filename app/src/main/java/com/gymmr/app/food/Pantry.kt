package com.gymmr.app.food

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Reason
import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable
data class Nutrients(
    val kcal: Int = 0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0, val fiber: Double = 0.0, val alcohol: Double = 0.0,
) {
    operator fun plus(other: Nutrients) = Nutrients(
        kcal + other.kcal, protein + other.protein, carbs + other.carbs, fat + other.fat, fiber + other.fiber, alcohol + other.alcohol,
    )
}

/** @param sure where the amount came from, as the server calls it: `pesado`, `rotulo`, `medida`, `foto` or `chute`. */
@Serializable
data class Eaten(val name: String, val grams: Double, val kcal: Int = 0, val sure: String = "")

/**
 * Something that was eaten.
 *
 * @param key given by whoever wrote it down without the AI. A meal from the menu says which one it was.
 * @param low and [high] is how far off it may be, in calories.
 */
@Serializable
data class Meal(
    val id: String, val day: String, val name: String, val items: List<Eaten> = emptyList(), val total: Nutrients = Nutrients(),
    val low: Int = 0, val high: Int = 0, val key: String? = null,
)

/** What the diet asks for in a day. @param perWeek kilos a week, less than zero to lose. */
@Serializable
data class DietGoals(
    val phase: String, val kcal: Int, val protein: Double, val carbs: Double, val fat: Double, val fiber: Double = 0.0, val spends: Int = 0,
    val perWeek: Double = 0.0, val weeks: Int = 0, val since: String = "", val review: String = "", val why: String = "",
) {
    val phaseName get() = when (phase) {
        "cut" -> "Perder gordura"
        "bulk" -> "Ganhar massa"
        "recomposicao" -> "Recomposição"
        else -> "Manutenção"
    }

    fun reviewDue(today: LocalDate) = review.isNotEmpty() && today.toString() >= review
}

@Serializable
data class Portion(val name: String, val amount: String = "", val grams: Double = 0.0)

@Serializable
data class PlannedMeal(val name: String, val time: String = "", val items: List<Portion> = emptyList(), val swap: String = "", val total: Nutrients = Nutrients())

@Serializable
data class MenuDay(val name: String, val meals: List<PlannedMeal> = emptyList())

/** Why there are no numbers, and what the person reads in their place. */
@Serializable
data class Off(val reason: String, val note: String = "")

/** What the AI was told about somebody's health and the profile may not say yet. */
@Serializable
data class Noted(
    val pregnant: Boolean = false, val breastfeeding: Boolean = false, val eatingDisorder: Boolean = false, val kidneyDisease: Boolean = false,
    val glucoseMedicine: Boolean = false, val clearedByProfessional: Boolean = false, val other: String = "",
)

/** What the server keeps about somebody's food and weight. */
@Serializable
class KeptFood(
    val weights: List<WeighIn> = emptyList(), val meals: List<Meal> = emptyList(), val full: Set<String> = emptySet(),
    val goals: DietGoals? = null, val menu: List<MenuDay> = emptyList(), val off: Off? = null, val noted: Noted = Noted(),
) {
    val empty get() = weights.isEmpty() && meals.isEmpty() && full.isEmpty() && goals == null && menu.isEmpty() && off == null
}

@Serializable
enum class FoodStart { Diary, Chat }

/**
 * What somebody weighs and eats, as this phone knows it. Weights live here first and need no server. What was
 * changed here and has not got there yet is kept apart, so that nothing the server says undoes it.
 *
 * @param agreed whether the person said yes to the server keeping it and the AI reading it.
 * @param unsent weights to send, by day. Null is one that was taken back.
 * @param gone meals that were erased here.
 * @param closing days marked as whole here, or as not.
 * @param numbers whether the person just turned the numbers on or off.
 * @param answered whether they went through the health questions, which takes the place of what the AI had noted.
 * @param start where to begin if they chose to continue without making a diet.
 */
@Serializable
data class Pantry(
    val agreed: Boolean = false,
    val weights: List<WeighIn> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val full: Set<String> = emptySet(),
    val goals: DietGoals? = null,
    val menu: List<MenuDay> = emptyList(),
    val off: Off? = null,
    val noted: Noted = Noted(),
    val unsent: Map<String, Double?> = emptyMap(),
    val gone: Set<String> = emptySet(),
    val closing: Map<String, Boolean> = emptyMap(),
    val numbers: Boolean? = null,
    val answered: Boolean = false,
    val start: FoodStart? = null,
) {
    val needsSetup get() = start == null && goals == null && menu.isEmpty()
    val scale: Weights get() = Weights(weights)
    val waiting get() = unsent.isNotEmpty() || gone.isNotEmpty() || closing.isNotEmpty() || numbers != null || answered

    /** @param kg null takes the day back. */
    fun weigh(day: LocalDate, kg: Double?): Pantry {
        val others = weights.filter { it.day != day.toString() }
        return copy(
            weights = (if (kg == null) others else others + WeighIn(day.toString(), kg)).sortedBy { it.day },
            unsent = unsent + (day.toString() to kg),
        )
    }

    fun drop(meal: Meal) = copy(meals = meals.filter { it.id != meal.id }, gone = gone + meal.id)

    fun close(day: LocalDate, whole: Boolean) =
        copy(full = if (whole) full + day.toString() else full - day.toString(), closing = closing + (day.toString() to whole))

    fun turn(on: Boolean) = copy(off = if (on) null else off ?: Off(Reason.Asked.id), numbers = on)

    /** The health questions were just answered, so what the AI had concluded before gives way to them. */
    fun answered() = copy(answered = true, noted = Noted(), off = off?.takeIf { it.reason == Reason.Asked.id })

    fun on(day: LocalDate) = meals.filter { it.day == day.toString() }
    fun isFull(day: LocalDate) = day.toString() in full

    /** What the server got of [sent] is settled. Whatever changed since then still waits. */
    fun without(sent: Pantry) = copy(
        unsent = unsent.filter { (day, kg) -> day !in sent.unsent || sent.unsent[day] != kg },
        gone = gone - sent.gone,
        closing = closing.filter { (day, whole) -> sent.closing[day] != whole },
        numbers = numbers.takeIf { it != sent.numbers },
        answered = answered && !sent.answered,
    )

    /** Takes what the server has, under what is still waiting to go there. */
    fun with(kept: KeptFood): Pantry {
        val weights = kept.weights.filter { it.day !in unsent } + unsent.mapNotNull { (day, kg) -> kg?.let { WeighIn(day, it) } }
        return copy(
            weights = weights.sortedBy { it.day }, meals = kept.meals.filter { it.id !in gone },
            full = kept.full - closing.filterValues { !it }.keys + closing.filterValues { it }.keys,
            goals = kept.goals, menu = kept.menu, noted = if (answered) Noted() else kept.noted,
            off = when {
                numbers == false -> off
                numbers == true || (answered && kept.off?.reason != Reason.Asked.id) -> null
                else -> kept.off
            },
        )
    }
}

/**
 * Why this person has no numbers, or null when they do. The profile counts by itself, with or without a server:
 * whoever turns 18 gets them back, and nobody waits for a connection to stop seeing them.
 */
val AthleteStore.off: Off?
    get() {
        val here = profile.withoutNumbers
        val there = pantry.off
        return if (here != null) Off(here.id, there?.note.orEmpty()) else there?.takeIf { it.reason != Reason.Minor.id }
    }

/** Writes a day on the scale down, or takes it back with null, and has the profile say what is true now. */
fun AthleteStore.weigh(day: LocalDate, kg: Double?) {
    pantry = pantry.weigh(day, kg)
    noteWeight()
}

/** The profile has what somebody weighed when they started. From the first time on the scale it follows along. */
fun AthleteStore.noteWeight(today: LocalDate = LocalDate.now()) {
    val now = pantry.scale.now(today)?.let { (Fields.Weight.kind as Number).snap(it) } ?: return
    if (profile[Fields.Weight] != now) profile = profile.with(Fields.Weight, now)
}

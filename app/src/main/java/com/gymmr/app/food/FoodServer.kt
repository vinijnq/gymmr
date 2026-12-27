package com.gymmr.app.food

import com.gymmr.app.training.Athlete
import com.gymmr.app.training.Backend
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** One food of the TACO table. What it has is for 100 g. @param sizes what a spoon or a slice of it weighs. */
@Serializable
class Food(
    val id: Int, val name: String, val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0,
    val sizes: List<Helping> = emptyList(),
)

@Serializable
class Helping(val name: String, val grams: Double)

@Serializable
class Found(val foods: List<Food> = emptyList(), val note: String = "")

/** How much of a food, and whether a scale said so. */
@Serializable
class Amount(val id: Int, val grams: Double, val weighed: Boolean = false)

/** What the AI is asked to do, by the names the server gives it. */
enum class Skill(val id: String) { Log("log"), Build("build"), Review("review") }

@Serializable
class Said(val role: String, val text: String)

/** @param id the same when asking again, so that a dropped line never writes a meal down twice. */
@Serializable
data class Question(
    val id: String, val skill: String, val messages: List<Said>, val photo: String? = null,
    val day: String? = null, val ideasOnly: Boolean = false,
)

/** How far an answer is, see `FoodStep` in `server/src/diet.ts`. */
@Serializable
class FoodStep(val step: String, val text: String = "", val fresh: Boolean = false, val error: String = "")

/** The part of our server that knows about weight and food, see `server/src/food.ts`. */
class FoodServer(private val backend: Backend) {
    suspend fun read(): KeptFood = backend.decode(KeptFood.serializer(), backend.text(backend.request("/v1/food")))
    suspend fun tell(athlete: Athlete) = backend.tell(athlete)

    suspend fun weigh(changes: Map<String, Double?>) = send("/v1/food/weights", Changes.serializer(), Changes(changes.map { (day, kg) -> Change(day, kg) }))

    suspend fun search(words: String): Found = backend.decode(
        Found.serializer(), backend.text(backend.request("/v1/food/search?q=" + java.net.URLEncoder.encode(words, "UTF-8"))),
    )

    suspend fun write(key: String, day: String, name: String, items: List<Amount>) =
        backend.text(backend.request("/v1/food/meals") { post(body(Written.serializer(), Written(key, day, name, items))) })

    /** Something from the menu, by where it is there. */
    suspend fun write(key: String, day: String, menuDay: Int, meal: Int) =
        backend.text(backend.request("/v1/food/meals") { post(body(FromMenu.serializer(), FromMenu(key, day, Place(menuDay, meal)))) })

    /** @param grams one for each thing in the meal, in the same order. Zero takes it out. */
    suspend fun change(meal: String, grams: List<Double>) = send("/v1/food/meals/$meal", Grams.serializer(), Grams(grams))
    suspend fun drop(meal: String) = backend.text(backend.request("/v1/food/meals/$meal") { delete() })
    suspend fun close(day: String, full: Boolean) = send("/v1/food/days/$day", Full.serializer(), Full(full))
    suspend fun numbers(on: Boolean) = send("/v1/food/numbers", Numbers.serializer(), Numbers(on))
    suspend fun answered() = backend.text(backend.request("/v1/food/health") { post(ByteArray(0).toRequestBody()) })

    /** Asks the AI. Hanging up does not stop it: asking with the same id goes on from the start of the answer. */
    suspend fun ask(question: Question, onStep: (FoodStep) -> Unit) = backend.follow(
        backend.request("/v1/food/talk") { post(body(Question.serializer(), question)) },
        FoodStep.serializer(), { it.step == "done" || it.step == "error" }, onStep,
    )

    private fun <T> body(serializer: KSerializer<T>, value: T): RequestBody = backend.json(serializer, value)
    private suspend fun <T> send(path: String, serializer: KSerializer<T>, value: T) =
        backend.text(backend.request(path) { put(body(serializer, value)) })

    @Serializable private class Change(val day: String, val kg: Double?)
    @Serializable private class Changes(val weights: List<Change>)
    @Serializable private class Written(val key: String, val day: String, val name: String, val items: List<Amount>)
    @Serializable private class Place(val day: Int, val meal: Int)
    @Serializable private class FromMenu(val key: String, val day: String, val planned: Place)
    @Serializable private class Grams(val grams: List<Double>)
    @Serializable private class Full(val full: Boolean)
    @Serializable private class Numbers(val on: Boolean)
}

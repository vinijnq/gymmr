package com.gymmr.app.athlete

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Who wrote something down. A personal trainer would be one more. */
@Serializable
enum class Author { Athlete, Coach }

/** @param sure false for something the AI worked out and nobody has confirmed. */
@Serializable
data class Fact(val value: JsonElement, val sure: Boolean = true, val by: Author = Author.Athlete)

/**
 * Everything known about one person. It has an id of its own and says nothing about accounts, phones or
 * gyms, so one day somebody else may look after several of these.
 *
 * Reading and writing goes through a [Field], which is where the types and the rules are.
 *
 * @param skipped what the person did not know or did not want to say, not to be asked again right away.
 */
@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    private val facts: Map<String, Fact> = emptyMap(),
    private val skipped: Set<String> = emptySet(),
) {
    operator fun <T : Any> get(field: Field<T>): T? = facts[field.id]?.let { field.kind.read(it.value) }

    fun has(field: Field<*>) = get(field) != null
    fun sure(field: Field<*>) = facts[field.id]?.sure == true
    fun skipped(field: Field<*>) = field.id in skipped && !has(field)

    /** What is stored, for the AI to read. */
    fun raw(field: Field<*>): JsonElement? = facts[field.id]?.value?.takeIf { has(field) }

    fun <T : Any> say(field: Field<T>): String? = get(field)?.let(field.kind::say)

    fun <T : Any> with(field: Field<T>, value: T) = put(field, Fact(field.kind.write(value)))

    /**
     * Takes something the AI understood, or returns null if it does not hold up. A guess never replaces
     * what the person is sure about.
     */
    fun <T : Any> learn(field: Field<T>, value: JsonElement, sure: Boolean): Profile? {
        val read = field.kind.read(value) ?: return null
        if (!sure && sure(field)) return null
        if (read == get(field) && sure(field) == sure) return null
        if (field === Fields.TargetWeight && !healthyWeight(read as Double)) return null
        return put(field, Fact(field.kind.write(read), sure, Author.Coach))
    }

    fun confirm(field: Field<*>) = facts[field.id]?.let { put(field, it.copy(sure = true)) } ?: this
    fun without(field: Field<*>) = copy(facts = facts - field.id)
    fun skip(field: Field<*>) = copy(skipped = skipped + field.id)
    fun askAgain() = copy(skipped = emptySet())

    private fun put(field: Field<*>, fact: Fact) = copy(facts = facts + (field.id to fact), skipped = skipped - field.id)

    /** Below a body mass index of 18.5 the app does not help anybody get there. */
    fun healthyWeight(kg: Double): Boolean {
        val meters = (get(Fields.Height) ?: return true) / 100
        return kg / (meters * meters) >= 18.5
    }

    /** Questions that make no sense given what is already known. */
    private fun pointless(field: Field<*>) = when (field) {
        Fields.Paused, Fields.CurrentLifts, Fields.PastSplit, Fields.Worked, Fields.DidNotWork -> get(Fields.Experience) == 0.0
        Fields.Clear -> get(Fields.Injuries).isNullOrEmpty() && get(Fields.Surgeries).isNullOrEmpty()
        Fields.TargetDate -> !has(Fields.TargetWeight)
        else -> false
    }

    /** What the chat still has to find out, the most important first. */
    val missing get() = Fields.Chat.filter { !it.later && !has(it) && !skipped(it) && !pointless(it) }

    /** What is not known, whether or not it was skipped. */
    val unknown get() = Fields.All.filter { !has(it) && !pointless(it) }

    val hasQuickAnswers get() = Fields.Quick.all(::has)

    /** From 0 to 1, how much of what makes sense to know is known. */
    val completeness: Float
        get() {
            val known = Fields.All.count(::has)
            return known / (known + unknown.size).toFloat()
        }
}

package com.gymmr.app.athlete

import com.gymmr.app.onboarding.canAimForWeight
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Who wrote something down. A personal trainer would be one more. */
@Serializable
enum class Author { Athlete, Coach }

/** @param sure false for something the AI worked out and nobody has confirmed. */
@Serializable
data class Fact(val value: JsonElement, val sure: Boolean = true, val by: Author = Author.Athlete)

/** Why somebody has no numbers in the app. The [id] is the server's, see `REASONS` in `server/food/ferramentas`. */
enum class Reason(val id: String) {
    Minor("menor_de_idade"), Pregnancy("gravidez_ou_amamentacao"), Eating("transtorno_alimentar"), Underweight("baixo_peso"),
    Illness("doenca_ou_remedio"), Asked("pedido_da_pessoa"),
}

/** What came of something the AI understood. */
sealed interface Learning {
    class Kept(val profile: Profile) : Learning

    /** It was there already. */
    data object Known : Learning

    /** @param why in words the AI can act on. */
    class Refused(val why: String) : Learning

    /** Understood, and still not something to write down. @param tell what the person should hear about it. */
    class Unhealthy(val tell: String) : Learning
}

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
     * Takes something the AI understood, if it holds up. What the person is sure about only changes when they
     * take it back, and a list only grows, so that mentioning one more injury does not erase the others.
     *
     * @param replace whether the person took back what they had said, so nothing of it is left.
     */
    fun <T : Any> take(field: Field<T>, value: JsonElement, sure: Boolean, replace: Boolean = false): Learning {
        val read = field.kind.read(value) ?: return Learning.Refused("não serve $value, tem que ser ${field.kind.expects}")
        if (field === Fields.TargetWeight && !healthyWeight(read as Double)) {
            return Learning.Unhealthy("o peso que ela quer é baixo demais pra altura dela. Não incentiva, e diz com carinho que vale ver isso com um profissional de saúde")
        }
        val old = get(field)
        val new = if (old == null || replace) read else field.merge(old, read)
        if (new == old && (sure(field) || !sure)) return Learning.Known
        // The merge had no room for both.
        val erases = old != null && sure(field) && (old !is List<*> || new == null)
        if (new == null || (erases && !replace) || (!sure && sure(field))) {
            return Learning.Refused("já tem \"${old?.let(field.kind::say)}\". Só troca se ela disse que isso está errado ou mudou: aí manda o valor certo inteiro, com sure true e o campo em replaces")
        }
        return Learning.Kept(put(field, Fact(field.kind.write(new), sure, Author.Coach)))
    }

    /** Both together, or null when they do not fit. */
    @Suppress("UNCHECKED_CAST") // Each kind only ever deals in its own type of value.
    private fun <T : Any> Field<T>.merge(old: T, new: T): T? = when (val kind = kind) {
        is Words -> {
            val (before, now) = old as List<String> to new as List<String>
            when {
                now.isEmpty() && before.isNotEmpty() -> null
                this === Fields.Injuries -> mergeInjuries(before, now) as T
                else -> kind.merge(before, now) as T
            }
        }
        is Choices<*> -> ((old as List<Option>) + (new as List<Option>)).distinct().takeIf { it.size <= kind.max } as T?
        is Lifts -> ((new as List<Lift>) + (old as List<Lift>)).distinctBy { it.exercise } as T
        else -> new
    }

    /** What the AI worked out by itself, or null if it does not hold up. It takes the place of what was there. */
    fun <T : Any> learn(field: Field<T>, value: JsonElement, sure: Boolean): Profile? = (take(field, value, sure, replace = true) as? Learning.Kept)?.profile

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

    /** Why calories, goals and weight are better left out for this person, or null when they are fine. */
    val withoutNumbers: Reason?
        get() = when {
            get(Fields.Age)?.let { it < 18 } == true -> Reason.Minor
            get(Fields.Pregnant).let { it == Pregnancy.Pregnant || it == Pregnancy.Breastfeeding } -> Reason.Pregnancy
            get(Fields.EatingField) == Eating.Disorder -> Reason.Eating
            else -> null
        }

    /** Whether the health questions a diet needs were answered. */
    val healthTold: Boolean
        get() = listOf(Fields.Conditions, Fields.Medicines, Fields.EatingField).all(::has) && (has(Fields.Pregnant) || get(Fields.SexField) == Sex.Male)

    /** Whether something was said that somebody else should look after along with the diet. */
    val needsCare: Boolean
        get() = get(Fields.Conditions).orEmpty().any { it != Condition.None } || get(Fields.Medicines).orEmpty().any { it != Medicine.None }

    /** Questions that make no sense given what is already known. */
    private fun pointless(field: Field<*>) = when (field) {
        Fields.Paused, Fields.PastSplit, Fields.Worked, Fields.DidNotWork, Fields.HowMuch, Fields.HowHeavy, Fields.Loves, Fields.Hates -> get(Fields.Experience) == 0.0
        Fields.CurrentLifts -> get(Fields.Experience)?.let { it < 3 } == true
        Fields.TargetWeight -> !canAimForWeight || withoutNumbers != null
        Fields.Clear -> get(Fields.Injuries).isNullOrEmpty() && get(Fields.Surgeries).isNullOrEmpty()
        Fields.TargetDate -> !has(Fields.TargetWeight)
        else -> false
    }

    /** Tapped "Como de tudo" back when the screen only kept half of it. What the AI wrote down is just about allergies. */
    private val eatsEverything get() = get(Fields.Allergies)?.isEmpty() == true && facts[Fields.Allergies.id]?.by == Author.Athlete

    /**
     * What the chat still has to find out, the most important first.
     *
     * @param later whether it is already some other day.
     */
    fun missing(later: Boolean = false) = Fields.Chat.filter { (later || !it.later) && !has(it) && !skipped(it) && !pointless(it) && !(it === Fields.WillNotEat && eatsEverything) }

    /** Whether there is nothing left to ask, which is when the summary can be shown. It is the full bar of [settled]. */
    fun complete(later: Boolean = false) = missing(later).isEmpty()

    /** From 0 to 1, how much of what the chat is for was answered or turned down. It is 1 when there is nothing left to ask. */
    fun settled(later: Boolean = false): Float {
        val settled = Fields.Chat.count { (later || !it.later) && (has(it) || skipped(it)) && !pointless(it) }
        return settled / (settled + missing(later).size).coerceAtLeast(1).toFloat()
    }

    /** What is not known, whether or not it was skipped. */
    val unknown get() = Fields.Asked.filter { !has(it) && !pointless(it) }

    val hasQuickAnswers get() = Fields.Quick.all(::has)

    /** From 0 to 1, how much of what makes sense to know is known. */
    val completeness: Float
        get() {
            val known = Fields.Asked.count(::has)
            return known / (known + unknown.size).toFloat()
        }
}

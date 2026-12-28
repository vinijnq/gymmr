package com.gymmr.app.coach

import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.text.Normalizer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
enum class Speaker { Athlete, Coach, /** The fixed advice to see a doctor. The AI never writes it. */ Care }

/**
 * @param learned the ids of the fields that came out of this line.
 * @param spoken the same words with how to say them (see [Feeling]), for the coach to keep its manner.
 * @param workout what a workout looks like by now, one exercise after the other. It comes from the plan and never from the AI.
 */
@Serializable
data class Line(
    val speaker: Speaker, val text: String, val learned: List<String> = emptyList(), val spoken: String? = null, val workout: List<String> = emptyList(),
)

/**
 * @param asking the ids of the fields the last question is about. A single one decides the control shown for it.
 * @param replies short answers to tap, for questions without a control.
 * @param accepted whether the person agreed to what they say going to the AI.
 * @param offline whether the AI was out of reach the last time.
 * @param finished whether there is nothing left worth asking, or the person had enough.
 * @param tries how many times each field came up in this round, by id. One that is still open gets one more chance.
 * @param aside the ids of what was skipped or not understood, to come back to once the rest is over.
 * @param back whether that already happened. It is done once, and then it is up to the person to go on.
 */
@Serializable
data class Conversation(
    val lines: List<Line> = emptyList(),
    // It used to be a single id under another name, which old phones still have stored.
    @SerialName("questions") val asking: List<String> = emptyList(),
    val replies: List<String> = emptyList(),
    val accepted: Boolean = false,
    val offline: Boolean = false,
    val finished: Boolean = false,
    val tries: Map<String, Int> = emptyMap(),
    val aside: Set<String> = emptySet(),
    val back: Boolean = false,
) {
    /** The field whose control answers the last question, if it is about only one. */
    val question: Field<*>? get() = Fields[asking.singleOrNull()]

    /** How many questions are left, counting the one waiting for an answer. */
    fun left(profile: Profile): Int {
        if (finished) return 0
        return plan(profile, tries.keys, aside = asking.toSet()).size + if (asking.isEmpty()) 0 else 1
    }

    /** What to ask now, and the conversation that asks it. What was put aside comes back, once, when there is nothing else. */
    fun next(profile: Profile): Pair<Conversation, Hunch?> {
        plan(profile, tries.keys, aside, back).firstOrNull()?.let { return this to it }
        if (back) return this to null
        val again = copy(aside = emptySet(), back = true)
        return again to plan(profile, tries.keys, back = true).firstOrNull()
    }
}

/** Something the AI understood, before the app has checked it. */
class Learned(val field: String, val value: JsonElement, val sure: Boolean)

/**
 * What the AI got out of one message.
 *
 * @param replaces the ids of the fields where the person took back what was there.
 * @param unknown the ids of the fields the person does not know or will not say.
 * @param stop whether the person wants the conversation to end here.
 */
class Notes(
    val learned: List<Learned> = emptyList(),
    val replaces: Set<String> = emptySet(),
    val unknown: List<String> = emptyList(),
    val urgent: Boolean = false,
    val stop: Boolean = false,
)

/**
 * What the app made of the notes, for the AI to know before it speaks.
 *
 * @param profile what is known by now.
 * @param saved what is in the profile now that was not, in words.
 * @param refused what did not hold up, and why.
 * @param urgent whether the message had a sign that calls for a doctor.
 * @param careful what else the person should hear before the next question.
 * @param next what to ask now, or null when it is time to say goodbye.
 * @param open what nobody answered, in words, for the goodbye.
 */
class Checked(
    val profile: Profile,
    val saved: List<String>,
    val refused: List<String>,
    val urgent: Boolean,
    val next: Hunch?,
    val open: List<String>,
    val careful: List<String> = emptyList(),
)

/** Lowercase and without accents, which also end a word on some phones and not on others. */
internal fun String.plain() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{M}"""), "")

/** Signs that call for a doctor whether or not the AI is there to notice them. */
object Alarm {
    const val ADVICE = "Procure avaliação médica antes de treinar. Se os sintomas estiverem acontecendo agora, pare e ligue 192."

    private val signs = listOf(
        """(dor|dores|aperto|pressao|pontada|queimacao)( \w+){0,3} (no|do) peito""",
        """peito( \w+){0,2} (doi|doendo|aperta|apertado|apertando)""",
        """tontura|tonto\b|tonta\b""",
        """desmai|apaguei|passando mal""",
        """vista( \w+){0,2} (escur|embac|apag)|escurec\w*( \w+){0,2} vista""",
        """falta de ar|sem conseguir respirar""",
        """infarto|avc\b|arritmia|cardiac|problema (no|de) coracao""",
        """(perdi|perda de|sem) (a )?(forca|sensibilidade)( \w+){0,2} (no|na|nos|nas) (braco|perna|mao|pe|lado)""",
    ).map(::Regex)
    private val denied = Regex("""\b(nao|nunca|sem|nenhum|nenhuma|nem)\b( \w+){0,3} $""")

    fun hears(text: String): Boolean {
        val plain = text.plain()
        return signs.any { sign -> sign.findAll(plain).any { !denied.containsMatchIn(plain.take(it.range.first)) } }
    }
}

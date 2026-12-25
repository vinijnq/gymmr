package com.gymmr.app.coach

import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import java.text.Normalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
enum class Speaker { Athlete, Coach, /** The fixed advice to see a doctor. The AI never writes it. */ Care }

/**
 * @param learned the ids of the fields that came out of this line.
 * @param spoken the same words with how to say them (see [Feeling]), for the coach to keep its manner.
 */
@Serializable
data class Line(val speaker: Speaker, val text: String, val learned: List<String> = emptyList(), val spoken: String? = null)

/**
 * @param asking the id of the field the last question is about, which decides the control shown for it.
 * @param replies short answers to tap, for questions without a control.
 * @param accepted whether the person agreed to what they say going to the AI.
 * @param offline whether the AI was out of reach the last time.
 * @param finished whether there is nothing left worth asking right now.
 * @param asked the ids of the fields that came up in this round, so that none does twice.
 * @param from the line this round of questions started at. Coming back another day starts a new one.
 */
@Serializable
data class Conversation(
    val lines: List<Line> = emptyList(),
    val asking: String? = null,
    val replies: List<String> = emptyList(),
    val accepted: Boolean = false,
    val offline: Boolean = false,
    val finished: Boolean = false,
    val asked: Set<String> = emptySet(),
    val from: Int = 0,
) {
    val question: Field<*>? get() = Fields[asking]

    /** How many more questions this round is worth, since nobody wants to be interviewed forever. */
    val questionsLeft get() = (QUESTIONS - lines.drop(from).count { it.speaker == Speaker.Athlete }).coerceAtLeast(0)

    companion object {
        const val QUESTIONS = 6
    }
}

/** Something the AI understood, before the app has checked it. */
class Learned(val field: String, val value: JsonElement, val sure: Boolean)

/** What the AI answers with. */
class Turn(
    val say: String,
    val learned: List<Learned> = emptyList(),
    val unknown: List<String> = emptyList(),
    val asking: String? = null,
    val replies: List<String> = emptyList(),
    val urgent: Boolean = false,
    val finished: Boolean = false,
    val spoken: String? = null,
)

/** Signs that call for a doctor whether or not the AI is there to notice them. */
object Alarm {
    const val ADVICE = "Isso é coisa pra médico ver antes de tu treinar. Se estiver acontecendo agora, para tudo e liga 192."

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
        val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{M}"""), "")
        return signs.any { sign -> sign.findAll(plain).any { !denied.containsMatchIn(plain.take(it.range.first)) } }
    }
}

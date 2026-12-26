package com.gymmr.app.coach

/**
 * How something is said, in marks the voice understands and nobody reads: a direction in English in square
 * brackets, `[warm, curious] Dói quando?`, or a pair around a few words, `<emphasis>quando</emphasis>`.
 */
object Feeling {
    /** The pairs S3 Pro knows. */
    val Pairs = listOf("emphasis", "whisper", "soft", "slow", "fast", "stress", "forceful")

    // Each of these also matches a mark that is still being written.
    private val Cue = Regex("""\[[^\[\]]*(]|$)""")
    private val Mark = Regex("""</?([a-zA-Z|][^<>]*)?(>|$)""")
    private val Pair = Regex("""<(${Pairs.joinToString("|")})>[^<>]*</\1>""")

    /** A few plain words. The S3 Pro takes any, so what the AI makes up is held to this. */
    private val Plain = Regex("""\[[a-z][a-z ,'-]{1,59}]""")

    /** A coach is never any of these, least of all about somebody's pain. */
    private val Unfit = Regex("""sarcas|mock|ironic|disgust|contempt|disdain|angr|furious|rage|hostil|scream|shout|yell|cry|sob|hyster|seduc|flirt|sensual|drunk|bored|laugh""")

    private val Spaces = Regex("""\s+""")
    private val Loose = Regex(""" ([.,!?])""")

    private fun String.tidy() = replace(Spaces, " ").replace(Loose, "$1").trim()

    /** What goes on the screen. */
    fun written(text: String) = text.replace(Cue, " ").replace(Mark, "").tidy()

    /** What goes to the voice, with nothing but directions that suit a coach and pairs that close. */
    fun spoken(text: String): String {
        val cued = text.replace(Cue) { if (Plain.matches(it.value) && !Unfit.containsMatchIn(it.value)) it.value else " " }
        val out = StringBuilder()
        var from = 0
        Pair.findAll(cued).forEach {
            out.append(cued.substring(from, it.range.first).replace(Mark, "")).append(it.value)
            from = it.range.last + 1
        }
        return out.append(cued.substring(from).replace(Mark, "")).toString().tidy()
    }

    /** Where a sentence ends and another begins. The dot in "2.5" has no space after it. */
    private val End = Regex("""[.!?…]+(</[a-z]+>)?(?=\s+\S)""")

    /** In letters. Anything shorter is over before the rest is ready to be heard. */
    private const val SHORTEST = 16

    private fun String.count(part: String) = split(part).size - 1

    /** What of an answer that is still being written can be said already, marks included, or null while nothing can. */
    fun opening(text: String): String? = if (text.any { it in "{}`" }) null else End.findAll(text).map { text.take(it.range.last + 1) }.firstOrNull { start ->
        written(start).length >= SHORTEST && start.count("[") == start.count("]") && Pairs.all { start.count("<$it>") == start.count("</$it>") }
    }

    /** What is left of [text] after its [opening], in the same mood unless it has one of its own. */
    fun rest(text: String, opening: String): String {
        val left = text.removePrefix(opening).trim()
        val mood = Cue.findAll(opening).lastOrNull()?.value
        return if (mood == null || left.isEmpty() || left.startsWith("[")) left else "$mood $left"
    }

    /** The way a question of ours is asked. */
    fun curious(text: String) = "[curious, friendly] $text"

    /** For news that calls for a doctor, whatever mood the AI was in. */
    fun calm(text: String) = "[calm, slow, reassuring] ${written(text)}"
}

/**
 * Hands an answer over to be heard while it is still being written: the first sentence as soon as it is there, and
 * then all the rest. Each piece is one more request to the voice, so there are never more than two.
 */
class Aloud(private val say: (String) -> Unit) {
    /** What was handed over before the end, marks included. */
    var opening: String? = null
        private set

    /** @param text all there is of the answer so far. */
    fun write(text: String) {
        if (opening == null) opening = Feeling.opening(text)?.also { say(Feeling.spoken(it)) }
    }

    /** @param text the whole answer. */
    fun finish(text: String) {
        val rest = opening?.let { Feeling.rest(text, it) } ?: text
        if (Feeling.written(rest).isNotEmpty()) say(Feeling.spoken(rest))
    }
}

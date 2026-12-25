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

    /** The way a question of ours is asked. */
    fun curious(text: String) = "[curious, friendly] $text"

    /** For news that calls for a doctor, whatever mood the AI was in. */
    fun calm(text: String) = "[calm, slow, reassuring] ${written(text)}"
}

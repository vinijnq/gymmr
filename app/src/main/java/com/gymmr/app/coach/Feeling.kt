package com.gymmr.app.coach

/**
 * How something is said, in tags the voice understands and nobody reads: `[emotion=curious]Dói quando?`
 * An emotion or a pace lasts until the next one of its kind.
 */
object Feeling {
    /** The voice knows many more, but a coach is never sarcastic or disgusted, least of all about somebody's pain. */
    val Emotions = listOf("calm", "curious", "happy", "excited", "determined", "confident", "playful", "proud", "reflective", "apologetic")
    val Paces = listOf("slow", "moderate", "fast")

    private val allowed = (Emotions.map { "[emotion=$it]" } + Paces.map { "[pace=$it]" } + "[pause]").toSet()

    // Also one that is still being written.
    private val Tag = Regex("""\[[^\[\]]*(]|$)""")
    private val Mood = Regex("""\[(emotion|pace)=[^\[\]]*]""")
    private val Spaces = Regex("""\s+""")

    /** What goes on the screen. */
    fun written(text: String) = text.replace(Tag, " ").replace(Spaces, " ").replace(Regex(""" ([.,!?])"""), "$1").trim()

    /** What goes to the voice, with nothing but the tags we allow. */
    fun spoken(text: String) = text.replace(Tag) { if (it.value in allowed) it.value else " " }.replace(Spaces, " ").trim()

    /** For news that calls for a doctor, whatever mood the AI was in. */
    fun calm(text: String) = "[emotion=calm][pace=slow]" + spoken(text).replace(Mood, "")
}

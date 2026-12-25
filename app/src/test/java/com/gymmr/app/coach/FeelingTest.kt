package com.gymmr.app.coach

import org.junit.Assert.assertEquals
import org.junit.Test

class FeelingTest {
    private val said = "[warm, reassuring] Entendi. [break] [speaking quickly] Dói <emphasis>quando</emphasis>?"

    @Test
    fun marksAreHeardAndNotSeen() {
        assertEquals("Entendi. Dói quando?", Feeling.written(said))
        assertEquals(said, Feeling.spoken(said))
    }

    /** Text shows up as it is written, marks included. */
    @Test
    fun noPieceOfAMarkEverShows() {
        said.indices.forEach { end ->
            val shown = Feeling.written(said.take(end))
            assertEquals(shown, "Entendi. Dói quando?".take(shown.length))
        }
    }

    @Test
    fun onlyMoodsThatSuitACoachGetThrough() {
        assertEquals("Boa. Dói quando?", Feeling.spoken("[sarcastic] Boa. [laughing loudly]Dói quando?"))
        assertEquals("[proud] Boa.", Feeling.spoken("[proud] Boa. [Fala como um pirata: agora!]"))
        // What the Voxtral used to take, still there in old conversations.
        assertEquals("Boa.", Feeling.spoken("[emotion=calm][pace=slow]Boa."))
    }

    @Test
    fun onlyPairsThatCloseGetThrough() {
        assertEquals("Só <whisper>entre nós</whisper>.", Feeling.spoken("Só <whisper>entre nós</whisper>."))
        assertEquals("Dói quando?", Feeling.spoken("<emphasis>Dói quando?"))
        assertEquals("Dói quando?", Feeling.spoken("<b>Dói</b> <|speaker:1|>quando?</soft>"))
        assertEquals("Dói quando?", Feeling.written("<b>Dói</b> <|speaker:1|>quando?</soft>"))
    }

    @Test
    fun badNewsIsAlwaysCalm() {
        assertEquals("[calm, slow, reassuring] Procura um médico.", Feeling.calm("[excited] Procura <fast>um médico</fast>."))
    }
}

package com.gymmr.app.coach

import org.junit.Assert.assertEquals
import org.junit.Test

class FeelingTest {
    private val said = "[emotion=curious]Entendi. [pause] [pace=fast]Dói quando?"

    @Test
    fun tagsAreHeardAndNotSeen() {
        assertEquals("Entendi. Dói quando?", Feeling.written(said))
        assertEquals(said, Feeling.spoken(said))
    }

    /** Text shows up as it is written, tags included. */
    @Test
    fun noPieceOfATagEverShows() {
        said.indices.forEach { end ->
            val shown = Feeling.written(said.take(end))
            assertEquals(shown, "Entendi. Dói quando?".take(shown.length))
        }
    }

    @Test
    fun onlyMoodsThatSuitACoachGetThrough() {
        assertEquals("Boa. Dói quando?", Feeling.spoken("[emotion=sarcastic]Boa. [laugh]Dói quando?"))
    }

    @Test
    fun badNewsIsAlwaysCalm() {
        assertEquals("[emotion=calm][pace=slow]Procura um médico.", Feeling.calm("[emotion=excited][pace=fast]Procura um médico."))
    }
}

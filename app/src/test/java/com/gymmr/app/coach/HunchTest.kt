package com.gymmr.app.coach

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HunchTest {
    @Test
    fun anUnexplainedPainComesFirst() {
        val hurt = Profile().with(Fields.Injuries, listOf("Joelho direito, dói no treino")).with(Fields.Paused, 6.0)
        assertEquals("Tu marcou joelho direito. Em que movimento dói mais?", hunches(hurt).first().opener)

        val explained = hurt.with(Fields.Injuries, listOf("Joelho direito, dói no treino", "Joelho direito, dói descendo escada"))
        assertEquals(Fields.QuitBefore, hunches(explained).first().field)
    }

    @Test
    fun answersThatPullApartAreNoticed() {
        val torn = Profile().with(Fields.Priority, listOf(Muscle.Quads)).with(Fields.Hates, listOf("Agachamento livre"))
        assertTrue("agachamento livre" in hunches(torn).first().opener)
        assertTrue(hunches(torn.with(Fields.Hates, listOf("Rosca com halter"))).none { it.field == Fields.Avoids })
    }

    /** However little anybody says, each topic comes up once and then it is over. */
    @Test
    fun noTopicComesUpTwice() {
        val profile = Profile().with(Fields.Goals, listOf(Goal.GainMuscle))
        val asked = mutableSetOf<String>()
        while (true) {
            val topic = nextTopic(profile, asked) ?: break
            assertTrue(topic.field.id, asked.add(topic.field.id))
        }
        assertTrue(profile.missing.all { it.id in asked })
        assertNotNull(nextTopic(profile, emptySet()))
        assertNull(nextTopic(profile, asked))
    }
}

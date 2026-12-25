package com.gymmr.app.coach

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmTest {
    @Test
    fun hearsWhatNeedsADoctor() {
        val serious = listOf(
            "às vezes sinto uma pressão no peito", "Meu peito dói quando corro", "dá uma dor forte no peito", "tive tontura no treino",
            "quase desmaiei no agachamento", "fico com falta de ar", "tenho arritmia", "perdi a força na mão direita",
        )
        assertEquals(serious, serious.filter(Alarm::hears))
    }

    @Test
    fun leavesEverydayTalkAlone() {
        val fine = listOf(
            "quero priorizar peito", "treino peito e costas", "nunca tive tontura", "não sinto dor no peito", "dor no ombro direito",
            "sem força de vontade", "odeio crucifixo no peito",
        )
        assertEquals(emptyList<String>(), fine.filter(Alarm::hears))
    }
}

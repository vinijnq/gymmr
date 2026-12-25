package com.gymmr.app.coach

import kotlinx.serialization.Serializable

/**
 * Who the coach sounds like. The names are stored.
 *
 * @param id what the server calls it. Which voice of Fish Audio that is, only the server knows.
 */
@Serializable
enum class CoachVoice(val id: String, val label: String) {
    Female("feminina", "Feminina"),
    MaleOne("masculina1", "Masculina 1"),
    MaleTwo("masculina2", "Masculina 2");

    companion object {
        const val SAMPLE = "Oi! Eu vou te acompanhar no treino. Bora começar?"
        const val SPOKEN_SAMPLE = "[warm, friendly] $SAMPLE"
    }
}

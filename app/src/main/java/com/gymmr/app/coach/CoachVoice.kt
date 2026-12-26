package com.gymmr.app.coach

import kotlinx.serialization.Serializable

/**
 * Who the coach sounds like. The names are stored.
 *
 * @param id what the server calls it. Who that is, only the server knows (see `server/src/voices.ts`).
 */
@Serializable
enum class CoachVoice(val id: String, val label: String, val about: String) {
    Female("feminina", "Larissa", "Viva e simpática"),
    Livia("livia", "Lívia", "Rouca e animada"),
    Juliana("juliana", "Juliana", "Clara e alegre"),
    MaleOne("masculina1", "Enzo", "Jovem e de boa"),
    MaleTwo("masculina2", "Leandro", "Grave e firme"),
    Davi("davi", "Davi", "Rouco e sem pressa");

    companion object {
        const val SAMPLE = "Oi! Eu vou te acompanhar no treino. Bora começar?"
        const val SPOKEN_SAMPLE = "[warm, friendly] $SAMPLE"
    }
}

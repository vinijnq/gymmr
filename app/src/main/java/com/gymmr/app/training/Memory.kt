package com.gymmr.app.training

import kotlinx.serialization.Serializable

/**
 * Something that happened between the person and the coach during a workout.
 *
 * @param said what the person said, or null if this is about a button.
 * @param answer what the coach answered, or null if no answer ever got there.
 * @param changes what the coach changed in the workout for it, answer or not.
 * @param event what a button did, in words for the coach.
 */
@Serializable
data class Exchange(val said: String? = null, val answer: String? = null, val changes: List<String> = emptyList(), val event: String? = null)

/**
 * What the coach remembers of one workout. It is only on the phone, and goes away with the workout.
 *
 * @param session the [Session.id] it belongs to. Another workout starts with nothing.
 */
@Serializable
data class Memory(val session: String = "", val exchanges: List<Exchange> = emptyList())

/** Who says something to the AI, and what. */
data class Told(val role: String, val text: String)

/**
 * Everything so far as a conversation that ends with [now]. The person and the coach take turns, and what
 * nobody said out loud, like a button or an answer that never came, goes in front of what the person says next.
 */
fun List<Exchange>.told(now: String): List<Told> = buildList {
    val notes = mutableListOf<String>()
    fun person(text: String) {
        add(Told("user", if (notes.isEmpty()) text else "O QUE O APP ANOTOU DESDE A TUA ÚLTIMA FALA (já aconteceu, não faz de novo):\n${notes.joinToString("\n") { "- $it" }}\n\n$text"))
        notes.clear()
    }
    for (one in this@told) {
        val changes = one.changes.joinToString("; ")
        if (one.said != null && one.answer != null) {
            person("A PESSOA DISSE:\n${one.said}")
            add(Told("assistant", one.answer))
            if (changes.isNotEmpty()) notes += "Com essa tua fala mudou no treino: $changes"
        } else if (one.said != null) {
            notes += "Ela disse \"${one.said}\", e a tua resposta não chegou nela. ${if (changes.isEmpty()) "Nada mudou por isso." else "Mesmo assim já mudou no treino: $changes."}"
        }
        one.event?.let { notes += it }
    }
    person(now)
}

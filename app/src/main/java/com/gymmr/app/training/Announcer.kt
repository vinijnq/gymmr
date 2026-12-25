package com.gymmr.app.training

import com.gymmr.app.athlete.Tone

/**
 * Where a workout is, as far as the ear is concerned.
 *
 * @param resting whether the rest is still going.
 * @param ending whether it is about to be over.
 */
data class Point(val sets: Int, val block: String?, val resting: Boolean, val ending: Boolean) {
    constructor(session: Session, resting: Boolean, ending: Boolean) : this(session.doneSets, session.current?.key, resting, ending)
}

/**
 * What the coach says on its own as a workout goes on: the names of moments, each with its lines on the server
 * (`server/src/lines`), which keeps every one of them after the first time it is heard.
 *
 * @param before where it was the last time, or null if the screen has just opened.
 */
fun announcements(session: Session, before: Point?, now: Point, tone: Tone?): List<String> {
    val block = session.current ?: return emptyList()
    val manner = if (tone == Tone.Hard) "hard" else "calm"
    // Without weights there is nothing to say about them.
    val load = if (block.kg > 0) listOf("load:${plain(block.kg)}") else emptyList()
    val next = listOf("next:${block.id}") + load + "tip:${block.id}"
    val set = block.done.size + 1
    return when {
        before == null -> if (now.sets == 0 && !now.resting) listOf("start.$manner", "exercise:${block.id}") + load + "tip:${block.id}" else emptyList()
        now.sets > before.sets -> listOf("done.$manner") + if (now.resting) listOf("rest:${session.restFor}") else emptyList()
        // Something was taken back.
        now.sets < before.sets -> emptyList()
        now.resting -> if (now.ending && !before.ending) listOf("rest.ten") else emptyList()
        now.block != before.block || (before.resting && set == 1) -> next
        !before.resting -> emptyList()
        set == block.sets -> listOf("set.last")
        else -> listOf("rest.over.$manner", "set:$set")
    }
}

/** The way the server writes it: 62.5, and 80 instead of 80.0. */
private fun plain(kg: Double) = if (kg % 1.0 == 0.0) "${kg.toInt()}" else "$kg"

package com.gymmr.app.athlete

/** How much something hurts, and in which words that goes into the profile: "Ombro direito, dói no treino". */
enum class Ache(val label: String, val words: String) {
    Light("Incomoda", "incomoda de leve"),
    Training("No treino", "dói no treino"),
    Always("Sempre", "dói o tempo todo"),
}

/** The place an injury is about and what is known about it, which may be nothing yet. */
fun placeAndDetail(injury: String) = injury.substringBefore(',').trim() to injury.substringAfter(',', "").trim()

/** One entry for each place, with everything that was said about it: "Ombro direito, dói no treino, acima da cabeça". */
internal fun mergeInjuries(old: List<String>, new: List<String>) = new.fold(old) { all, item ->
    val (place, detail) = placeAndDetail(item)
    val at = all.indexOfFirst { placeAndDetail(it).first.equals(place, ignoreCase = true) }
    if (at < 0) return@fold all + item
    val known = placeAndDetail(all[at]).second
    val both = when {
        known.contains(detail, ignoreCase = true) -> known
        detail.contains(known, ignoreCase = true) -> detail
        else -> "$known, $detail"
    }
    all.toMutableList().also { it[at] = if (both.isEmpty()) place else "$place, $both" }
}

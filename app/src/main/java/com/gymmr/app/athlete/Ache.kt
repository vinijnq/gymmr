package com.gymmr.app.athlete

/** How much something hurts, and in which words that goes into the profile: "Ombro direito, dói no treino". */
enum class Ache(val label: String, val words: String) {
    Light("Incomoda", "incomoda de leve"),
    Training("No treino", "dói no treino"),
    Always("Sempre", "dói o tempo todo"),
}

/** The place an injury is about and what is known about it, which may be nothing yet. */
fun placeAndDetail(injury: String) = injury.substringBefore(',').trim() to injury.substringAfter(',', "").trim()

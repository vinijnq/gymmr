package com.gymmr.app.training

import com.gymmr.app.home.kilos

/** What a button of the notification does. Saying how a set felt is what marks it as done, here as on the screen. */
enum class Move(val label: String, val feel: Feel? = null) {
    Easy(Feel.Easy.label, Feel.Easy), Good(Feel.Good.label, Feel.Good), Hard(Feel.Hard.label, Feel.Hard),
    Start("Começar"), Ready("Já descansei"), More("+30 s"), Undo("Desfazer"),
}

/**
 * The workout in two lines, for a locked phone.
 *
 * @param until what a clock counts down to, or 0 without one.
 * @param moves the buttons. Android has room for three.
 */
data class Board(val title: String, val text: String, val until: Long = 0, val moves: List<Move> = emptyList())

private val Feels = listOf(Move.Easy, Move.Good, Move.Hard)

/** When the minutes of the cardio going on are over, or 0. */
val Session.cardioUntil: Long get() = since?.let { it + (repsNow ?: current?.reps ?: 0) * 60_000L } ?: 0

fun Session.board(catalog: Catalog, now: Long): Board {
    val block = current ?: return Board("Treino feito", "Toca aqui pra salvar.")
    val exercise = catalog[block.id] ?: return Board(title, "Toca aqui pra continuar.")
    val set = "série ${block.done.size + 1} de ${block.sets}"
    return when {
        restUntil > now -> Board("Descanso", "Depois: ${exercise.name}, ${if (exercise.cardio) "" else "$set, "}${aim(exercise, block)}.", restUntil, listOf(Move.Ready, Move.More, Move.Undo))
        !exercise.cardio -> Board(exercise.name, "${set.replaceFirstChar(Char::uppercase)}, ${aim(exercise, block)}. Fez? Toca como foi.", moves = Feels)
        since == null -> Board(exercise.name, "${aim(exercise, block)}. Toca em Começar que eu conto.", moves = listOf(Move.Start))
        cardioUntil > now -> Board(exercise.name, "Parou antes? Toca como foi.", cardioUntil, Feels)
        else -> Board(exercise.name, "Deu o tempo. Toca como foi.", moves = Feels)
    }
}

/** What the phone calls out when the time is up: a title and what comes now. */
fun Session.call(catalog: Catalog): Pair<String, String> {
    val block = current ?: return "Treino feito" to "Toca aqui pra salvar."
    val exercise = catalog[block.id] ?: return title to "Bora."
    return when {
        since != null -> "Deu o tempo" to "${exercise.name}: diz como foi."
        exercise.cardio -> "Bora, ${exercise.name}" to aim(exercise, block)
        else -> "Bora, série ${block.done.size + 1} de ${block.sets}" to "${exercise.name}, ${aim(exercise, block)}"
    }
}

/** "8 repetições com 62 kg" */
private fun Session.aim(exercise: Exercise, block: Block): String {
    val load = if (exercise.load == Load.Body || block.kg == 0.0) "" else " com ${kilos(block.kg)}"
    return exercise.spelled(repsNow ?: block.reps) + load + if (load.isNotEmpty() && exercise.load == Load.Each) " em cada mão" else ""
}

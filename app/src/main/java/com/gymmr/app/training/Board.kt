package com.gymmr.app.training

import com.gymmr.app.home.kilos

/** What a button of the notification does. Saying how a set felt is what marks it as done, here as on the screen. */
enum class Move(val label: String, val feel: Feel? = null) {
    Easy(Feel.Easy.label, Feel.Easy), Good(Feel.Good.label, Feel.Good), Hard(Feel.Hard.label, Feel.Hard),
    Start("Começar"), Ready("Já descansei"), More("+30 s"), Undo("Desfazer"),
}

/**
 * The workout in a few words, for a locked phone.
 *
 * @param title and [text] say it all in two lines, for a watch and whoever else asks the notification for its words.
 * @param until what a clock counts down to, or 0 without one.
 * @param moves the buttons.
 * @param brief what fits under [title] in a closed notification.
 * @param kicker goes over [name] in an open one, and [aim] under it.
 * @param done how many of the [sets] of this exercise are.
 */
data class Board(
    val title: String,
    val text: String,
    val until: Long = 0,
    val moves: List<Move> = emptyList(),
    val brief: String = text,
    val kicker: String = "",
    val name: String = title,
    val aim: String = text,
    val done: Int = 0,
    val sets: Int = 0,
)

private val Feels = listOf(Move.Easy, Move.Good, Move.Hard)

/** When the minutes of the cardio going on are over, or 0. */
val Session.cardioUntil: Long get() = since?.let { it + (repsNow ?: current?.reps ?: 0) * 60_000L } ?: 0

fun Session.board(catalog: Catalog, now: Long): Board {
    val block = current ?: return Board("Treino feito", "Toque para salvar.", kicker = "Treino feito", name = title)
    val exercise = catalog[block.id] ?: return Board(title, "Toque para continuar.")
    val set = "série ${block.done.size + 1} de ${block.sets}"
    val aim = aim(exercise, block)
    val few = few(exercise, block)
    val board = when {
        restUntil > now -> Board(
            "Descanso", "Depois: ${exercise.name}, ${if (exercise.cardio) "" else "$set, "}$aim.", restUntil, listOf(Move.Ready, Move.More, Move.Undo),
            brief = exercise.name, kicker = if (exercise.cardio) "Descanso, depois cardio" else "Descanso, depois $set", aim = few,
        )
        !exercise.cardio -> set.replaceFirstChar(Char::uppercase).let {
            Board(exercise.name, "$it, $aim. Como foi a série?", moves = Feels, brief = "$it, $few", kicker = it, aim = "$few. Como foi a série?")
        }
        since == null -> Board(exercise.name, "$aim. Toque em Começar para iniciar o cronômetro.", moves = listOf(Move.Start), brief = aim, kicker = "Cardio")
        cardioUntil > now -> Board(exercise.name, "Como foi até aqui?.", cardioUntil, Feels, brief = "Cardio em andamento", kicker = "Cardio em andamento")
        else -> Board(exercise.name, "Tempo esgotado. Como foi?", moves = Feels, brief = "Deu o tempo", kicker = "Deu o tempo", aim = "Como foi?")
    }
    return board.copy(name = exercise.name, done = block.done.size, sets = if (exercise.cardio) 0 else block.sets)
}

/** What the phone calls out when the time is up: a title and what comes now. */
fun Session.call(catalog: Catalog): Pair<String, String> {
    val block = current ?: return "Treino feito" to "Toque para salvar."
    val exercise = catalog[block.id] ?: return title to "Hora de voltar."
    return when {
        since != null -> "Deu o tempo" to "${exercise.name}: diz como foi."
        exercise.cardio -> "Próximo exercício: ${exercise.name}" to aim(exercise, block)
        else -> "Série ${block.done.size + 1} de ${block.sets}" to "${exercise.name}, ${aim(exercise, block)}"
    }
}

/** What shows when the time is up, with the words of [call]. The buttons are on the notification that stays. */
fun Session.ringing(catalog: Catalog, now: Long): Board {
    val (title, body) = call(catalog)
    val exercise = current?.let { catalog[it.id] }
    val aim = current?.takeIf { since == null }?.let { block -> exercise?.let { few(it, block) } }
    return board(catalog, now).copy(
        title = title, text = body, moves = emptyList(), kicker = title,
        brief = if (aim != null && exercise != null) "$aim, ${exercise.name}" else body, aim = aim ?: "Diz como foi.",
    )
}

/** "8 com 62 kg", for where there is little room. */
private fun Session.few(exercise: Exercise, block: Block): String {
    val reps = repsNow ?: block.reps
    return if (exercise.load == Load.Body || block.kg == 0.0) exercise.spelled(reps) else "${exercise.count(reps)} com ${kilos(block.kg)}"
}

/** "8 repetições com 62 kg" */
private fun Session.aim(exercise: Exercise, block: Block): String {
    val load = if (exercise.load == Load.Body || block.kg == 0.0) "" else " com ${kilos(block.kg)}"
    return exercise.spelled(repsNow ?: block.reps) + load + if (load.isNotEmpty() && exercise.load == Load.Each) " em cada mão" else ""
}

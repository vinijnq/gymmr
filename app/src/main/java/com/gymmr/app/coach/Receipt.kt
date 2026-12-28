package com.gymmr.app.coach

import com.gymmr.app.home.DayNames
import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.kilos
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Item
import com.gymmr.app.training.Month
import com.gymmr.app.training.Session
import com.gymmr.app.training.Week
import com.gymmr.app.training.Workout
import com.gymmr.app.training.clock
import com.gymmr.app.training.listed
import java.time.LocalDate

/**
 * What is different in the plan, worked out from the plan itself, before and after. The AI has no part in it, so
 * nothing is ever said to have changed that did not.
 *
 * @param text what changed, and how long the workout takes now.
 * @param workout the workout as it is now, one exercise after the other.
 */
internal class Receipt(val text: String, val workout: List<String> = emptyList()) {
    companion object {
        /**
         * Null when both are the same to whoever trains by them.
         *
         * @param undone whether it only went back to how it was, so that nobody has to read all of it the other way around.
         */
        fun of(before: Month, after: Month, day: LocalDate, catalog: Catalog, undone: Boolean = false): Receipt? {
            val old = before.places()
            val new = after.places()
            fun name(id: String) = catalog[id]?.name ?: id

            // The same thing in many workouts is said once, even if each week has a load of its own.
            val said = linkedMapOf<String, MutableList<Pair<Place, String>>>()
            val moves = mutableListOf<String>()
            val touched = mutableListOf<Place>()
            for (place in new.values.sortedBy { it.date }) {
                val was = old[place.workout.id]
                if (was == null) {
                    moves += "Montei ${place.workout.title} para ${place.named(day).lowercase(Portuguese)}."
                    touched += place
                    continue
                }
                if (was.date != place.date) moves += "${place.workout.title} passou de ${was.named(day).lowercase(Portuguese)} para ${place.named(day).lowercase(Portuguese)}."
                if (was.workout.items == place.workout.items) continue
                val words = if (rebuilt(was.workout, place.workout)) listOf("built ${place.workout.id}" to "Montei outro treino, ${place.workout.title}.") else differences(was.workout.items, place.workout.items, catalog, ::name)
                if (words.isEmpty()) continue
                words.forEach { (what, text) -> said.getOrPut(what) { mutableListOf() }.add(place to text) }
                touched += place
            }
            old.values.filter { it.workout.id !in new }.sortedBy { it.date }.forEach { moves += "Tirei o treino de ${it.workout.title}, ${it.named(day).lowercase(Portuguese)}." }
            if (moves.isEmpty() && said.isEmpty()) return null

            val changes = said.values.map { places ->
                val text = places.first().second.removeSuffix(".")
                when {
                    touched.size == 1 -> "$text."
                    places.size == 1 -> "$text (${places.first().first.named(day).lowercase(Portuguese)})."
                    places.all { it.second == places.first().second } -> "$text em ${places.size} treinos."
                    else -> "$text. O mesmo em mais ${places.size - 1} ${if (places.size == 2) "treino" else "treinos"} do plano, com a carga de cada um."
                }
            }
            // The one that comes first is what whoever asked is about to look at.
            val focus = touched.firstOrNull { it.date >= day } ?: touched.firstOrNull()
            val now = focus?.let { "${it.named(day)} ficou com uns ${it.workout.minutes}\u00A0minutos:" }
            if (undone) return Receipt(listOfNotNull("Voltei o plano para como estava antes.", now).joinToString(" "), focus?.workout?.said(catalog).orEmpty())
            return Receipt((moves + changes + listOfNotNull(now)).joinToString(" "), focus?.workout?.said(catalog).orEmpty())
        }

        /** The same for the workout going on, which keeps what changed by itself. */
        fun of(before: Session, after: Session, minutesLeft: Int, catalog: Catalog): Receipt? {
            val news = after.changes.drop(before.changes.size)
            if (news.isEmpty()) return if (after.changes.size < before.changes.size) Receipt("Voltei o treino para como estava. Faltam uns $minutesLeft\u00A0minutos:", after.said(catalog)) else null
            return Receipt("${news.joinToString(". ")}. Faltam uns $minutesLeft\u00A0minutos:", after.said(catalog))
        }

        private fun Session.said(catalog: Catalog) = blocks.filter { !it.finished }.map { block -> catalog[block.id]?.let { "${it.name}, ${it.say(block.sets - block.done.size, block.reps, block.kg)}" } ?: block.id }

        /** Nothing of it is left, or next to nothing, so that telling it one by one would be longer than the workout. */
        private fun rebuilt(was: Workout, now: Workout) = was.title != now.title && now.items.count { item -> was.items.any { it.id == item.id } } * 2 < now.items.size

        /** What each difference is about, for the same one somewhere else to be told apart from others, and the words for it. */
        private fun differences(was: List<Item>, now: List<Item>, catalog: Catalog, name: (String) -> String): List<Pair<String, String>> {
            val kept = was.map { it.id }.toSet() intersect now.map { it.id }.toSet()
            // What went and what came at the same place, between the same two, is a trade.
            fun List<Item>.loose() = filter { it.id !in kept }.map { item -> item to takeWhile { it !== item }.count { it.id in kept } }
            val gone = was.loose().toMutableList()
            val came = now.loose().toMutableList()
            val trades = gone.toList().mapNotNull { out ->
                came.find { it.second == out.second }?.let { into ->
                    gone -= out
                    came -= into
                    "trade ${out.first.id} ${into.first.id}" to "Troquei ${name(out.first.id)} por ${dose(into.first, catalog)}."
                }
            }
            val pairs = now.mapNotNull { item -> was.find { it.id == item.id }?.let { it to item } }
            val rests = pairs.filter { (old, new) -> old.rest != new.rest }
            return buildList {
                addAll(trades)
                if (gone.isNotEmpty()) add("gone ${gone.map { it.first.id }}" to "Tirei ${gone.map { name(it.first.id) }.listed()}.")
                if (came.isNotEmpty()) add("came ${came.map { it.first.id }}" to "Incluí ${came.map { dose(it.first, catalog) }.listed()}.")
                for ((old, new) in pairs) {
                    val exercise = catalog[new.id]
                    val news = listOfNotNull(
                        "${old.sets} → ${new.sets} séries".takeIf { old.sets != new.sets },
                        "${exercise?.count(old.reps) ?: old.reps} → ${exercise?.spelled(new.reps) ?: new.reps}".takeIf { old.reps != new.reps },
                        "${kilos(old.kg)} → ${kilos(new.kg)}".takeIf { old.kg != new.kg },
                        "descanso ${clock(old.rest)} → ${clock(new.rest)}".takeIf { old.rest != new.rest && rests.size <= FEW },
                    )
                    if (news.isNotEmpty()) add("dose ${new.id}" to "${name(new.id)}: ${news.joinToString(", ")}.")
                }
                if (rests.size > FEW) add("rest" to if (rests.all { it.second.rest < it.first.rest }) "Descanso mais curto em ${rests.size} exercícios." else if (rests.all { it.second.rest > it.first.rest }) "Descanso maior em ${rests.size} exercícios." else "Descanso novo em ${rests.size} exercícios.")
                if (pairs.map { it.second.id } != was.filter { it.id in kept }.map { it.id }) add("order" to "Mudei a ordem dos exercícios.")
            }
        }

        private fun dose(item: Item, catalog: Catalog) = catalog[item.id]?.let { "${it.name}, ${it.say(item.sets, item.reps, item.kg)}" } ?: item.id
        private const val FEW = 2
    }
}

/** A workout and when it is. */
internal class Place(val week: Week, val workout: Workout) {
    val date: LocalDate = LocalDate.parse(week.start).plusDays(workout.day.toLong())
    fun named(day: LocalDate) = date.named(day)
}

private fun Month.places() = calendar.flatMap { week -> week.workouts.map { Place(week, it) } }.associateBy { it.workout.id }

/** "Hoje", "Quinta", "Quinta que vem" or "Quinta, dia 22". */
internal fun LocalDate.named(day: LocalDate): String {
    val name = DayNames[dayOfWeek.value - 1]
    val monday = day.minusDays(day.dayOfWeek.value - 1L)
    return when {
        this == day -> "Hoje"
        this in monday..<monday.plusDays(7) -> name
        this in monday.plusDays(7)..<monday.plusDays(14) -> "$name que vem"
        else -> "$name, dia $dayOfMonth"
    }
}

/** Every exercise with how much of it, for the person to read. */
internal fun Workout.said(catalog: Catalog): List<String> = items.map { item -> catalog[item.id]?.let { "${it.name}, ${it.say(item.sets, item.reps, item.kg)}" } ?: item.id }

/** Catches a coach that says it did what it did not do. */
internal object Claims {
    private const val DID = "tirei|troquei|mudei|movi|passei|coloquei|botei|pus|inclui|adicionei|baixei|subi|aumentei|diminui|reduzi|cortei|encurtei|deixei|ajustei|alterei|atualizei|" +
        "substitui|guardei|anotei|salvei|montei|refiz|desfiz|voltei|removi|cancelei|pulei|retirei|limpei|adaptei"
    private const val DO = "tirar|trocar|mudar|mover|passar|colocar|botar|por|incluir|adicionar|baixar|subir|aumentar|diminuir|reduzir|cortar|encurtar|deixar|ajustar|alterar|atualizar|" +
        "substituir|guardar|anotar|salvar|montar|refazer|desfazer|remover|cancelar|pular|retirar|adaptar"
    private val done = Regex("""\b($DID)\b""")
    private val promised = Regex("""\b(vou|vamos|ja vou|estou|to) ($DO|tirando|trocando|mudando|ajustando|encurtando|alterando)\b""")
    private val passive = Regex("""\b(foi|foram|esta|estao|ta|tao|ficou|ficaram|fica|ja) (\w+ )?(tirad|removid|trocad|mudad|alterad|ajustad|encurtad|incluid|atualizad|cortad|cancelad|reduzid)\w+""")
    private val denied = Regex("""\b(nao|nada|nunca|nem)\b( \w+){0,3} $""")
    private val sentence = Regex("""(?<=[.!?…])\s+""")
    private val shorter = Regex("""\b(treino )?mais (curto|leve|rapido|pesado|longo) (hoje|pra|para)\b""")

    private fun claims(words: String): Boolean {
        val plain = words.plain()
        if (plain.trimEnd().endsWith("?")) return false
        return listOf(done, promised, passive, shorter).any { sign -> sign.findAll(plain).any { !denied.containsMatchIn(plain.take(it.range.first)) } }
    }

    /**
     * Whether [text] talks as if something had changed, when nothing did.
     *
     * @param there the names of the exercises that are still in the workouts ahead.
     */
    fun untrue(text: String, there: Collection<String>): Boolean = text.split(sentence).any { claims(it) || misses(it, there) }

    private fun misses(words: String, there: Collection<String>): Boolean {
        val plain = words.plain()
        return !plain.trimEnd().endsWith("?") && there.any { Regex("""\bsem (o |a |os |as )?${Regex.escape(it.plain())}\b""").containsMatchIn(plain) }
    }

    /** What is left of [text] once the plan itself has said what changed: the why, a hint, a question. */
    fun without(text: String, there: Collection<String> = emptyList()): String =
        text.split(sentence).filterNot { claims(it) || misses(it, there) }.joinToString(" ").trim()

    private val request = Regex(
        """\b(so tenho|tenho so|so vou ter|so tem|to com pressa|sem tempo|(tira|tire|troca|troque|muda|mude|move|passa|passe|bota|bote|coloca|coloque|poe|inclui|adiciona|aumenta|aumente|diminui|diminua|baixa|baixe|sobe|suba|""" +
            """encurta|encurte|corta|corte|pula|pule|remove|remova|cancela|refaz|monta|monte|desfaz|volta|(pode|quero|queria|preciso|da pra) ($DO|que tu|que voce))\b)""",
    )

    /** Whether somebody plainly wants something done. Only used to give the AI a second chance, never to decide what. */
    fun wants(text: String) = request.containsMatchIn(text.plain())
}

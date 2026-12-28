package com.gymmr.app.coach

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Changer
import com.gymmr.app.training.Going
import com.gymmr.app.training.Refused
import com.gymmr.app.training.Trainer
import java.io.IOException
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Local to one account. Only lasting exercise preferences go into the shared profile. */
@Serializable
internal data class CoachHistory(val lines: List<Line> = emptyList(), val asked: String = "") {
    fun add(line: Line) = copy(lines = (lines + line).takeLast(80))

    /** Look back across Monday too, but never count the optional adaptation or a session still running. */
    fun checkIn(book: Book, day: LocalDate, active: String?): CoachHistory {
        for (ago in 1L..7L) {
            val date = day.minusDays(ago)
            val week = book.month(date)?.weekOf(date)?.takeIf { it.number > 0 } ?: continue
            val workout = week.workouts.find { it.day == date.dayOfWeek.value - 1 } ?: continue
            if (workout.id == active || book.logOf(workout, week) != null) continue
            if (date.toString() <= asked) break
            val whenWasIt = if (ago == 1L) "de ontem" else "do dia ${date.dayOfMonth}"
            return add(Line(Speaker.Coach, "Não vi o treino de ${workout.title} $whenWasIt. O que aconteceu? Se quiser, a gente ajusta a semana."))
                .copy(asked = date.toString())
        }
        return this
    }
}

/**
 * The coach between workouts. It acts first and talks after: the first thing it says has to be a tool, it sees what came
 * of each one, and it goes on until everything that was asked for is done. What changed is never told by the AI. That
 * comes from the plan as it was saved, and what the AI has to add goes under it.
 */
internal class WeekCoach(
    private val store: AthleteStore, private val trainer: Trainer, private val ai: AiApi, private val catalog: Catalog,
) {
    /**
     * @param onDone what changed so far, while there is more on the way.
     * @return what the plan says changed, and then what the coach has to add. Most of the time it is only one of them.
     */
    suspend fun answer(text: String, day: LocalDate, onDone: (String) -> Unit = {}): List<Line> {
        if (Alarm.hears(text)) return listOf(Line(Speaker.Care, Alarm.ADVICE))
        if (!store.conversation.accepted || store.outdated || store.erasing) throw Refused("notice")
        val tools = WeekTools(store, trainer, catalog, day)
        val month = tools.month()
        val going = store.going.session

        /** What is different by now, whoever did it. */
        fun receipts() = listOfNotNull(
            going?.let { before -> store.going.session?.takeIf { it.id == before.id }?.let { Receipt.of(before, it, Changer(catalog, store.gym, store.profile, store.book.logs).minutesLeft(it), catalog) } },
            month?.let { before -> store.book.months.find { it.id == before.id }?.let { Receipt.of(before, it, day, catalog, tools.undone) } },
        )

        /** Puts together what the person reads. Only what the plan does not say itself is left to the [words] of the AI. */
        fun lines(words: String): List<Line> {
            val receipts = receipts()
            val kept = if (tools.kept.isEmpty()) null else "Guardei no perfil. ${tools.kept.joinToString(" ")}"
            val shown = tools.shown?.takeIf { receipts.isEmpty() }?.let { id -> tools.slots().find { it.place?.workout?.id == id } }
            val list = receipts.firstOrNull { it.workout.isNotEmpty() }?.workout ?: shown?.place?.workout?.said(catalog).orEmpty()
            val now = shown?.place?.let { "${it.named(day)} está assim, com uns ${it.workout.minutes}\u00A0minutos:" }
            val facts = (listOfNotNull(kept) + receipts.map { it.text } + listOfNotNull(now)).joinToString("\n\n")
            return listOfNotNull(
                Line(Speaker.Coach, facts, workout = list, spoken = aloud(facts)).takeIf { facts.isNotEmpty() },
                Claims.without(words, tools.ahead()).takeIf { it.isNotEmpty() }?.let { Line(Speaker.Coach, it) },
            )
        }

        val messages = buildList {
            add(message("system", WeekBriefing))
            // What the plan said and what the coach added are one answer.
            val said = store.coachHistory.lines.dropLast(1).takeLast(MEMORY).map { (it.speaker == Speaker.Athlete) to (listOf(it.text) + it.workout).joinToString("\n") }
            said.fold(listOf<Pair<Boolean, String>>()) { all, one ->
                if (all.lastOrNull()?.first == one.first) all.dropLast(1) + (one.first to "${all.last().second}\n${one.second}") else all + one
            }.forEach { (person, words) -> add(message(if (person) "user" else "assistant", words)) }
            add(message("user", "${tools.state()}\n\nMENSAGEM DE AGORA:\n$text"))
        }.toMutableList()
        fun tell(words: String) = messages.add(message("user", words))

        val asked = System.nanoTime()
        fun early() = System.nanoTime() - asked < THINKING * 1_000_000_000L
        var tried = false
        var doubted = false
        var corrected = false
        var answer = ""
        try {
            for (round in 0..<ROUNDS) {
                // Once something is done it may also just talk. Before that, talking is what got nothing done.
                val acted = receipts().isNotEmpty() || tools.kept.isNotEmpty()
                val reply = ai.chat(JsonArray(messages), tools.tools(), choice = if (acted) "auto" else "required", parallel = true, think = early())
                if (reply.calls.isEmpty()) {
                    answer = Feeling.written(reply.text)
                    if (acted || answer.isEmpty()) break
                }
                val talk = reply.calls.singleOrNull { it.name == "so_conversar" }?.takeIf { reply.calls.size == 1 }
                messages += called(reply)
                if (talk != null || reply.calls.isEmpty()) {
                    val (kind, words) = talk?.let(::said) ?: ("" to answer)
                    answer = Feeling.written(words)
                    val doubt = when {
                        acted -> null
                        answer.isEmpty() -> "Faltou a resposta."
                        !corrected && Claims.untrue(answer, tools.ahead()) -> "NADA MUDOU no treino, e essa resposta faz parecer que mudou ou que vai mudar. Se ela pediu mudança, chama agora a ferramenta que faz. Se não pediu, responde de novo sem dizer que mudou."
                        !doubted && !tried && month != null && (kind == "pergunta" || kind == "nao_da" || Claims.wants(text)) ->
                            "Nada foi feito ainda. Lê de novo a mensagem dela, a conversa e a lista. Se dá pra entender o pedido, escolhe você o que falta e chama a ferramenta agora. Só repete so_conversar se não tem mesmo o que mudar."
                        else -> null
                    }
                    if (doubt == null) break
                    corrected = corrected || Claims.untrue(answer, tools.ahead())
                    doubted = true
                    answer = ""
                    if (talk != null) messages += result(talk, doubt) else tell(doubt)
                    continue
                }
                var only = true
                for (call in reply.calls) {
                    if (call.name == "alerta") return listOf(Line(Speaker.Care, Alarm.ADVICE))
                    if (call.name == "so_conversar") {
                        messages += result(call, "Espera: primeiro lê o que as outras ferramentas fizeram.")
                        continue
                    }
                    // Before it goes, since the line may drop halfway.
                    if (call.name != "mostrar_treino") {
                        only = false
                        tried = true
                    }
                    val done = tools.run(call)
                    messages += result(call, done.text)
                    if (done.done) receipts().joinToString(" ") { it.text }.takeIf { it.isNotEmpty() }?.let(onDone)
                }
                // The plan speaks for itself.
                if (only && tools.shown != null) break
            }
        } catch (e: Blocked) {
            return if (receipts().isEmpty()) listOf(Line(Speaker.Coach, e.text)) + lines("") else lines("") + Line(Speaker.Coach, e.text.replace("Nada mudou.", "O resto não mudou."))
        } catch (e: IOException) {
            // The answer to an edit may be what got lost, so the server is asked how the plan is before anything is said.
            if (tried) trainer.sync()
            if (receipts().isEmpty() && tools.kept.isEmpty()) {
                if (tried) return listOf(Line(Speaker.Coach, "Perdi a conexão no meio, e não sei se a mudança foi salva. Confira o treino antes de pedir de novo."))
                throw e
            }
        } finally {
            going?.let { before -> store.going.session?.takeIf { it.id == before.id }?.let { store.going = Going(it.asOneSince(before)) } }
        }
        if (receipts().isNotEmpty() || tools.kept.isNotEmpty() || tools.shown != null) return lines(answer)
        // It was told, and it still says so. Better the plain truth than its words.
        if (answer.isEmpty() || Claims.untrue(answer, tools.ahead())) return listOf(Line(Speaker.Coach, "$NOTHING Me diga o que tirar, trocar ou incluir, e em que dia."))
        val question = answer.trimEnd().endsWith("?")
        val honest = Regex("""\b(nao mudei|nao mudou|nada mudou|continua igual|nao da|nao deu|nao consigo|nao consegui)\b""").containsMatchIn(answer.plain())
        return listOf(Line(Speaker.Coach, if (tried && !question && !honest) "$NOTHING $answer" else answer))
    }

    private fun said(call: ToolCall): Pair<String, String> = try {
        val given = Json.parseToJsonElement(call.arguments).jsonObject
        fun text(name: String) = (given[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
        text("tipo") to text("resposta")
    } catch (e: IllegalArgumentException) {
        "" to ""
    }

    private fun message(role: String, content: String) = buildJsonObject { put("role", role); put("content", content) }

    private fun called(reply: Reply) = buildJsonObject {
        put("role", "assistant")
        put("content", reply.text)
        if (reply.calls.isNotEmpty()) putJsonArray("tool_calls") {
            reply.calls.forEach { call ->
                addJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    putJsonObject("function") { put("name", call.name); put("arguments", call.arguments) }
                }
            }
        }
    }

    private fun result(call: ToolCall, content: String) = buildJsonObject {
        put("role", "tool")
        put("tool_call_id", call.id)
        put("name", call.name)
        put("content", content)
    }

    /** The list is for the eyes, and so are arrows and signs. */
    private fun aloud(facts: String) = "[confident, friendly] " + facts.replace(Regex("""(\d\S*) → """), "de $1 para ").replace("\u00A0kg", " quilos")
        .replace(Regex("""\u00A0min\b"""), " minutos").replace("×", "de").replace(Regex(""":(\s|$)"""), ".$1").replace(Regex("""\s+"""), " ").trim()

    private companion object {
        /** How much of the conversation goes along. A "pode tirar" is about something said a while ago at times. */
        const val MEMORY = 30

        /** How many times it may act and look at what came of it. */
        const val ROUNDS = 6

        /** For how many seconds it goes on thinking first. The server cuts each thought at twelve. */
        const val THINKING = 8
        const val NOTHING = "Não mudei nada no treino."
    }
}

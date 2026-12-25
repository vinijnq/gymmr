package com.gymmr.app.training

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Feeling
import com.gymmr.app.coach.GarbledAnswer
import com.gymmr.app.coach.Reply
import com.gymmr.app.coach.ToolCall
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Something that was said during a workout, and what the coach answered. */
class Exchange(val said: String, val answer: String)

/** The workout as the coach gets to see it, and the hand it has on it. Every change goes through a [Changer]. */
interface Floor {
    val session: Session
    val changer: Changer
    val catalog: Catalog
    val profile: Profile
    val book: Book
    val now: Long

    /** What the scale says, in words, or null when it has nothing to say or the person would rather not see it. */
    val weight: String? get() = null

    /** Puts a change into effect, on the screen and in storage, before the coach says a word about it. */
    fun apply(outcome: Outcome)

    /** Something that a doctor has to see. */
    fun stop()
}

/** The coach that is there during a workout. */
interface GymBrain {
    /**
     * Does what [said] asks for and then says what it did.
     *
     * @param onSay what the answer reads so far, as it is being written.
     * @return the whole answer with how to say it (see [Feeling]), or null if the workout was stopped.
     * @throws IOException if there is no answer to be had. What was already changed stays changed.
     */
    suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSay: (String) -> Unit): String?
}

/**
 * Changes first and talks after: the first answer has to be a tool, and the words come from what the tools
 * said really happened. So it cannot say that it changed something and leave it as it was.
 */
class ChatGymBrain(private val ai: AiApi) : GymBrain {

    override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSay: (String) -> Unit): String? {
        val messages = mutableListOf(message("system", Prompt))
        before.takeLast(MEMORY).forEach {
            messages += message("user", it.said)
            messages += message("assistant", it.answer)
        }
        messages += message("user", "${state(floor)}\n\nA PESSOA DISSE:\n$said")

        val start = floor.session
        var round = 0
        do {
            val reply = ai.chat(JsonArray(messages), tools(floor), choice = "required", parallel = true)
            if (reply.calls.isEmpty()) throw GarbledAnswer("It called nothing")
            var wrong = false
            messages += called(reply)
            for (call in reply.calls) {
                val answer = when (call.name) {
                    "parar_treino" -> {
                        floor.stop()
                        return null
                    }
                    "so_conversar" -> "Certo, nada muda no treino."
                    else -> {
                        val outcome = floor.run(call)
                        if (outcome.changed) floor.apply(outcome) else wrong = true
                        if (outcome.changed) "FEITO. ${outcome.text}" else "NÃO MUDOU. ${outcome.text}"
                    }
                }
                messages += buildJsonObject {
                    put("role", "tool")
                    put("tool_call_id", call.id)
                    put("name", call.name)
                    put("content", answer)
                }
            }
        } while (wrong && ++round < ROUNDS)

        val task = if (floor.session.changes == start.changes) "Responde o que ela disse, sem comentar que o treino ficou igual." else "Fala com a pessoa sobre o que mudou de verdade."
        messages += message("user", "AGORA O TREINO ESTÁ ASSIM:\n${list(floor)}\n$task")
        val answer = ai.chat(JsonArray(messages), tools(floor), choice = "none") { text, _ -> onSay(Feeling.written(text)) }.text
        if (Feeling.written(answer).isEmpty()) throw GarbledAnswer("It said nothing")
        return Feeling.spoken(answer)
    }

    private fun Floor.run(call: ToolCall): Outcome {
        val given = try {
            Json.parseToJsonElement(call.arguments).jsonObject
        } catch (e: SerializationException) {
            return Outcome(session, false, "Os argumentos vieram cortados.")
        } catch (e: IllegalArgumentException) {
            return Outcome(session, false, "Os argumentos não seguem o formato.")
        }
        fun text(name: String) = (given[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
        // A missing number becomes one that no change accepts.
        fun number(name: String) = (given[name] as? JsonPrimitive)?.doubleOrNull ?: -1.0
        fun whole(name: String) = number(name).toInt()
        return when (call.name) {
            "mudar_carga" -> changer.load(session, text("exercicio"), number("carga_kg"))
            "mudar_repeticoes" -> changer.reps(session, text("exercicio"), whole("repeticoes"))
            "mudar_series" -> changer.sets(session, text("exercicio"), whole("series"))
            "trocar_exercicio" -> changer.swap(session, text("sai"), text("entra"), whole("series"), whole("repeticoes"), number("carga_kg"))
            "deixar_pra_depois" -> changer.postpone(session, text("exercicio"))
            "tirar_exercicio" -> changer.drop(session, text("exercicio"))
            "mudar_descanso" -> changer.rest(session, whole("segundos"))
            "anotar_dor" -> text("lugar").let { place ->
                if (Place.entries.none { it.label == place }) Outcome(session, false, "$place não está na lista.") else changer.hurts(session, place)
            }
            else -> Outcome(session, false, "Essa ferramenta não existe.")
        }
    }

    private fun called(reply: Reply) = buildJsonObject {
        put("role", "assistant")
        put("content", reply.text)
        putJsonArray("tool_calls") {
            reply.calls.forEach { call ->
                addJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    putJsonObject("function") {
                        put("name", call.name)
                        put("arguments", call.arguments)
                    }
                }
            }
        }
    }

    private fun message(role: String, content: String) = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    /** Everything there is to know right now. The rules never change and go first, so the provider can reuse its cache. */
    private fun state(floor: Floor): String = with(floor) {
        val known = listOf(Fields.Injuries, Fields.Avoids, Fields.Experience, Fields.CoachTone).mapNotNull { field -> profile.say(field)?.let { "${field.label}: $it" } } + listOfNotNull(weight)
        """
        |TREINO: ${session.title}, ${(now - session.startedAt) / 60_000} de uns ${session.minutes} minutos. ${if (session.restUntil > now) "Está no descanso." else "Está fazendo o exercício."}
        |${list(floor)}
        |A PESSOA: ${known.joinToString("; ")}
        |PODE ENTRAR NO LUGAR (id: nome, músculo, carga, última vez):
        |${changer.allowed(session).joinToString("\n") { one -> "${one.id}: ${one.name}, ${one.main.joinToString { it.label }}, ${meaning(one)}${last(book, one.id)}" }}
        """.trimMargin()
    }

    private fun list(floor: Floor): String = with(floor) {
        val current = session.current
        session.blocks.joinToString("\n") { block ->
            val exercise = catalog[block.id] ?: return@joinToString block.id
            val mark = if (block.key == current?.key) "AGORA" else if (block.finished) "FEITO" else "DEPOIS"
            val done = if (block.done.isEmpty()) "" else ". Já fez: ${said(block.done)}"
            val light = if (!block.finished && block.lightKg < block.kg) ". Carga leve do plano: ${kilos(block.lightKg)}" else ""
            "$mark ${block.id}: ${exercise.name}, ${block.sets} séries de ${exercise.count(block.reps)}, ${kilos(block.kg)} (${meaning(exercise)}), descanso ${block.rest} s" +
                "${if (block.essential) ", essencial" else ""}$done$light${last(book, block.id)}"
        }
    }

    private fun meaning(exercise: Exercise) = when (exercise.load) {
        Load.Total -> "carga na barra, contando a barra"
        Load.Body -> "peso do corpo, carga 0"
        else -> "carga ${exercise.load.each}"
    }

    private fun last(book: Book, id: String) = book.last(id)?.let { ". Última vez: ${said(it)}" }.orEmpty()
    private fun said(sets: List<DoneSet>) = sets.joinToString { "${it.reps}x${it.kg.formatted()} ${it.feel.label.lowercase()}" }

    private fun tools(floor: Floor): JsonArray = buildJsonArray {
        val left = floor.session.blocks.filter { !it.finished }.map { it.id }.distinct()
        val allowed = floor.changer.allowed(floor.session).map { it.id }
        fun tool(name: String, about: String, vararg inputs: Pair<String, JsonObject>) = addJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", name)
                put("description", about)
                put("strict", true)
                putJsonObject("parameters") {
                    put("type", "object")
                    putJsonObject("properties") { inputs.forEach { (key, shape) -> put(key, shape) } }
                    putJsonArray("required") { inputs.forEach { add(it.first) } }
                    put("additionalProperties", false)
                }
            }
        }
        fun oneOf(options: List<String>) = buildJsonObject {
            put("type", "string")
            putJsonArray("enum") { options.forEach { add(it) } }
        }
        fun type(name: String) = buildJsonObject { put("type", name) }
        if (left.isNotEmpty()) {
            val which = "exercicio" to oneOf(left)
            tool("mudar_carga", "Muda a carga das séries que faltam.", which, "carga_kg" to type("number"))
            tool("mudar_repeticoes", "Muda quantas repetições (ou segundos) por série nas que faltam.", which, "repeticoes" to type("integer"))
            tool("mudar_series", "Muda o total de séries, contando as já feitas.", which, "series" to type("integer"))
            if (allowed.isNotEmpty()) {
                tool(
                    "trocar_exercicio", "Põe outro no lugar, pras séries que faltam, com a carga certa pra ele.",
                    "sai" to oneOf(left), "entra" to oneOf(allowed), "series" to type("integer"), "repeticoes" to type("integer"), "carga_kg" to type("number"),
                )
            }
            tool("deixar_pra_depois", "Passa pra depois do próximo exercício.", which)
            tool("tirar_exercicio", "Tira o que falta dele do treino de hoje.", which)
            tool("mudar_descanso", "Muda o descanso entre as séries daqui pra frente.", "segundos" to type("integer"))
        }
        tool("anotar_dor", "Anota onde dói. O app já tira ou troca sozinho tudo que força esse lugar.", "lugar" to oneOf(Place.entries.map { it.label }))
        tool("parar_treino", "Para tudo. Só pra sinal de emergência: dor no peito, tontura, desmaio, falta de ar fora do normal, perda de força ou sensibilidade.")
        tool("so_conversar", "Quando nada precisa mudar no treino: uma dúvida, um comentário, ou falta saber algo antes de mudar.")
    }

    private companion object {
        const val MEMORY = 6

        /** How many times it may try, when what it asked for could not be done. Each one is a request less for today. */
        const val ROUNDS = 2

        val Prompt = """
            Pensa pouco e responde logo: a pessoa está no meio do treino, com calor e com uma mão só.

            Tu é o treinador do gymmr, um app de academia brasileiro. Quem muda o treino é tu, e quem decide é tu. Primeiro tu chama as ferramentas, depois tu fala.

            O QUE FAZER
            - Pediu pra mudar, muda agora. Não pergunta "quer que eu mude?": faz, porque dá pra desfazer com um toque.
            - "Tá pesado", "dá pra diminuir a carga?": mudar_carga. Usa as séries de hoje, a última vez e a carga leve do plano pra escolher. Barra desce de 2 em 2kg ou mais, halter de 1 em 1 ou 2 em 2, máquina de 5 em 5.
            - "Tá fácil": sobe a carga ou as repetições, com juízo.
            - "Menos repetições": mudar_repeticoes. Se for porque está pesado, pensa se não é melhor baixar a carga.
            - "O aparelho tá ocupado": trocar_exercicio pro mesmo músculo com outro aparelho, ou deixar_pra_depois se ainda faltam outros.
            - "Tô com pouco tempo": tira o que não é essencial, corta séries ou descanso, até caber no tempo que ela disse.
            - "Tá doendo" num músculo ou junta: anotar_dor com o lugar. Se ela não disse onde, so_conversar e pergunta onde. Se é só ardência de cansaço no fim da série, isso é normal: so_conversar.
            - Dor no peito, tontura, desmaio, falta de ar fora do normal: parar_treino, e mais nada.
            - Pode chamar várias de uma vez. Se uma responder NÃO MUDOU, tenta de outro jeito ou usa so_conversar.
            - Só mexe no que ela pediu. Ela falou sem dizer o exercício? É o de AGORA.

            COMO TU FALA, depois das ferramentas
            - Só português do Brasil, como um treinador gente boa: "tu" com o verbo na terceira pessoa ("tu consegue") e nunca "você", "pra ti", "faz" (nunca "faça"), "pra", "tá".
            - Uma ou duas frases, até 160 letras. Vai ser lido em voz alta: sem emoji, sem lista, sem asterisco, sem travessão.
            - Diz o que mudou, com o número novo, e o porquê em poucas palavras. Só o que as ferramentas responderam FEITO. O que não mudou, diz que não deu e por quê.
            - O peso do corpo é pra ti pensar, tipo carga de barra fixa ou força caindo junto com o peso. Só fala dele se a pessoa falar.
            - Não menciona ferramentas nem ids. Não supõe o gênero da pessoa. Não dá diagnóstico, nome de doença nem remédio.
            - Combina com o tom que ela pediu: puxando forte ou na calma.
            - Tua fala vira áudio. Começa sempre com uma direção curta em inglês entre colchetes, de uma a quatro palavras, que a pessoa não ouve: [confident, upbeat], [calm, reassuring], [determined]. Dor pede calm, carga nova pede confident. O resto é tudo em português.
            - Se um número ou uma palavra merece destaque, um par em volta: "baixei pra <emphasis>72 quilos</emphasis>". No máximo um por fala. Nunca ironia, raiva ou grito.
        """.trimIndent()
    }
}

package com.gymmr.app.training

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Briefing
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

        val task = if (floor.session.changes == start.changes) "Escreve a tua fala: responde o que ela disse, sem comentar que o treino ficou igual." else "Escreve a tua fala: o que mudou de verdade, em até 25 palavras."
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
            # OBJETIVO
            Tu é o treinador do gymmr, um app de academia brasileiro, do lado de quem está treinando agora. Tu decide e muda o treino na hora, com as ferramentas. Depois fala o que mudou.
            A pessoa está cansada e com uma mão só. Decide com a primeira ideia boa, sem comparar opção por opção.

            # O QUE FAZER
            | Ela diz | Tu faz |
            |---|---|
            | Tá pesado, baixa a carga | mudar_carga. Parte da carga leve do plano e ajusta pelo que ela já fez hoje e na última vez |
            | Tá fácil | mudar_carga pra cima, um passo, ou mudar_repeticoes |
            | Menos ou mais repetições | mudar_repeticoes |
            | Aparelho ocupado | trocar_exercicio por um do mesmo músculo que use OUTRO aparelho, ou deixar_pra_depois se ainda tem exercício pela frente |
            | Pouco tempo | tirar_exercicio nos que não são essenciais, e mudar_series ou mudar_descanso nos que ficam. Conta: cada série leva uns 40 segundos mais o descanso, e cada exercício mais 1 minuto |
            | Tá doendo num lugar | anotar_dor, e mais nada: o app já tira ou troca sozinho o que força esse lugar |
            | Dói, sem dizer onde | so_conversar, e pergunta onde |
            | Só queima ou cansa no fim da série | so_conversar: é normal |
            | Dor no peito, tontura, desmaio, falta de ar fora do normal | parar_treino, e mais nada |
            | Dúvida ou comentário | so_conversar |

            # REGRAS
            - Pediu pra mudar, muda. Não pergunta se pode: dá pra desfazer com um toque.
            - Mexe só no que ela pediu. Sem dizer qual exercício, é o de AGORA.
            - Passo de carga que existe na academia: barra de 2 em 2 kg, halter de 1 em 1 ou 2 em 2, máquina de 5 em 5. Exercício novo leva a carga certa pra ele, e não a do que saiu.
            - Pode chamar várias de uma vez. Voltou NÃO MUDOU? Tenta de outro jeito ou usa so_conversar.

            # COMO TU FALA, depois das ferramentas
            [direção] O que mudou, com o número novo. O porquê, ou o que ela faz agora.
            - Uma ou duas frases, no máximo 25 palavras. Vai ser ouvido no meio do barulho.
            - Fala só do que voltou FEITO. O que não deu, diz que não deu.
            - Usa o nome do exercício como na lista, e nunca o id. Não explica a conta nem lista o treino inteiro.
            - Nada de diagnóstico, nome de doença ou remédio. Do peso do corpo só fala se ela falar.
            - Relê: cada frase faz sentido sozinha? Se não, diz mais simples.

            # EXEMPLOS DE FALA
            Baixou a carga: [calm, confident] Baixei o supino pra <emphasis>50 quilos</emphasis>. Faz mais devagar e me conta como ficou.
            Subiu: [energetic] Sobrou, né? Subi pra <emphasis>24 quilos</emphasis>. Bora.
            Trocou: [confident] Troquei pela remada com halteres, <emphasis>20 quilos</emphasis> em cada mão. Mesmas séries, e tu não precisa esperar.
            Passou pra depois: [upbeat] Deixa a puxada pra depois. Vai pra rosca enquanto o aparelho libera.
            Pouco tempo: [focused] Tirei a panturrilha e ficaram duas séries de cada. Dá certinho no teu tempo.
            Dor: [calm, reassuring] Tirei o que força o ombro. Segue pelo resto, e se doer de novo, para e me fala.
            Dúvida: [friendly] Pode beber água à vontade entre as séries. Só não emenda uma na outra.
        """.trimIndent() + "\n\n" + Briefing.language + "\n\n" + """
            # VOZ
            - A fala vira áudio. Começa sempre com o jeito de falar, em inglês, entre colchetes, de uma a quatro palavras: [confident, upbeat], [calm, reassuring]. A pessoa não ouve isso. Dor pede calm, carga nova pede confident. Segue o tom que ela escolheu.
            - Um número ou palavra que merece destaque vai num par: <emphasis>72 quilos</emphasis>. No máximo um por fala. Nunca ironia, raiva ou grito.
        """.trimIndent()
    }
}

package com.gymmr.app.training

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Aloud
import com.gymmr.app.coach.Briefing
import com.gymmr.app.coach.Feeling
import com.gymmr.app.coach.GarbledAnswer
import com.gymmr.app.coach.Reply
import com.gymmr.app.coach.ToolCall
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import java.io.IOException
import kotlin.math.roundToInt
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
     * @param onSaid the answer to be heard, with how to say it. It comes in one or two pieces, the first while the rest is still being written.
     * @param onSay what the answer reads so far, as it is being written.
     * @return the whole answer with how to say it (see [Feeling]), or null if the workout was stopped.
     * @throws IOException if there is no answer to be had. What was already changed stays changed.
     */
    suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit = {}, onSay: (String) -> Unit): String?
}

/**
 * Changes first and talks after: the first answer has to be a tool, and the words come from what the tools
 * said really happened. So it cannot say that it changed something and leave it as it was.
 */
class ChatGymBrain(private val ai: AiApi) : GymBrain {

    override suspend fun turn(floor: Floor, said: String, before: List<Exchange>, onSaid: (String) -> Unit, onSay: (String) -> Unit): String? {
        val messages = mutableListOf(message("system", Prompt))
        before.takeLast(MEMORY).forEach {
            messages += message("user", it.said)
            messages += message("assistant", it.answer)
        }
        messages += message("user", "${state(floor)}\n\nA PESSOA DISSE:\n$said")

        val start = floor.session
        val asked = System.nanoTime()
        // Thinking pays off while there is time for it. After that, an answer is worth more than a better one.
        fun early() = System.nanoTime() - asked < THINKING * 1_000_000_000L
        var round = 0
        do {
            val reply = ai.chat(JsonArray(messages), tools(floor), choice = "required", parallel = true, think = early())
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
                        // The last time around, close enough is better than nothing.
                        val outcome = floor.run(call).let { if (round == ROUNDS - 1) it else floor.fitting(call, it) }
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

        val task = if (floor.session.changes == start.changes) "Nada mudou no treino, e tu não pode dizer que mudou. Escreve a tua fala: responde de frente o que ela perguntou, com o motivo, em até 25 palavras." else "Escreve a tua fala: o que mudou de verdade, em até 25 palavras."
        messages += message("user", "AGORA O TREINO ESTÁ ASSIM:\n${list(floor)}\n${facts(floor, start)}\n\n$task")
        val aloud = Aloud(onSaid)
        // What to do was thought out before the tools. Thinking again about how to say it only makes the person wait twice.
        val answer = ai.chat(JsonArray(messages), tools(floor), choice = "none") { text, whole ->
            onSay(Feeling.written(text))
            if (!whole) aloud.write(text)
        }.text
        if (Feeling.written(answer).isEmpty()) throw GarbledAnswer("It said nothing")
        aloud.finish(answer)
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
            "encurtar_treino" -> changer.fit(
                session,
                (given["exercicios"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().associate { one ->
                    (one["id"] as? JsonPrimitive)?.contentOrNull.orEmpty() to ((one["minutos"] as? JsonPrimitive)?.doubleOrNull?.roundToInt() ?: 0)
                },
                whole("descanso_s"),
            )
            "mudar_descanso" -> changer.rest(session, whole("segundos"))
            "anotar_dor" -> text("lugar").let { place ->
                if (Place.entries.none { it.label == place }) Outcome(session, false, "$place não está na lista.") else changer.hurts(session, place)
            }
            else -> Outcome(session, false, "Essa ferramenta não existe.")
        }
    }

    /** A workout cut to the time there is has to fill it, and only the sum tells. The AI gets it to choose again. */
    private fun Floor.fitting(call: ToolCall, outcome: Outcome): Outcome {
        if (call.name != "encurtar_treino" || !outcome.changed) return outcome
        val time = (Json.parseToJsonElement(call.arguments).jsonObject["cabe_em_minutos"] as? JsonPrimitive)?.doubleOrNull ?: return outcome
        val left = changer.minutesLeft(outcome.session)
        val wrong = when {
            changer.minutesLeft(session) <= time -> return Outcome(session, false, "Não precisa cortar nada: faltam uns ${changer.minutesLeft(session)} minutos, e ela tem ${time.formatted()}. Usa so_conversar e diz que cabe.")
            left > time + SPARE_MINUTES -> "Tira uns ${(left - time).roundToInt()} minutos"
            left < time * FULL && left < changer.minutesLeft(session) * FULL -> "Cortou demais: dá os outros ${(time - left).roundToInt()} minutos pra mais um exercício"
            else -> return outcome
        }
        val sum = outcome.session.blocks.filter { !it.finished }.joinToString { "${it.id}${if (catalog[it.id]?.cardio == true) "" else " com ${it.sets - it.done.size} séries"} dá ${(changer.secondsLeft(it) / 60.0).roundToInt()} min" }
        return Outcome(session, false, "Assim dá $left minutos, e ela tem ${time.formatted()} ($sum, com ${outcome.session.current?.rest ?: 0} s de descanso). $wrong, e chama encurtar_treino de novo com todos os exercícios.")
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
        val known = listOf(Fields.Injuries, Fields.Avoids, Fields.Experience, Fields.HowMuch, Fields.HowHeavy, Fields.CoachTone).mapNotNull { field -> profile.say(field)?.let { "${field.label}: $it" } } + listOfNotNull(weight)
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
        session.blocks.joinToString("\n", postfix = "\nTEMPO QUE AINDA FALTA: uns ${changer.minutesLeft(session)} minutos.") { block ->
            val exercise = catalog[block.id] ?: return@joinToString block.id
            val mark = if (block.key == current?.key) "AGORA" else if (block.finished) "FEITO" else "DEPOIS"
            val done = if (block.done.isEmpty()) "" else ". Já fez: ${said(block.done)}"
            val light = if (!block.finished && block.lightKg < block.kg) ". Carga leve do plano: ${kilos(block.lightKg)}" else ""
            "$mark ${block.id}: ${exercise.name}, ${block.sets} séries de ${exercise.count(block.reps)}, ${kilos(block.kg)} (${meaning(exercise)}), descanso ${block.rest} s" +
                "${if (block.essential) ", essencial" else ""}${if (block.finished) "" else ". Falta ${changer.secondsLeft(block)} s, ${changer.secondsOfSet(block)} s por série"}$done$light${last(book, block.id)}"
        }
    }

    /** The few things the words may be about. Digging them out of the whole workout is where it goes wrong. */
    private fun facts(floor: Floor, start: Session): String = with(floor) {
        val news = session.changes.drop(start.changes.size)
        val now = session.current?.let { block ->
            val exercise = catalog[block.id]
            "${exercise?.name ?: block.id}, série ${block.done.size + 1} de ${block.sets}, ${exercise?.count(block.reps) ?: block.reps}${if (block.kg > 0) " com ${kilos(block.kg)}" else ""}"
        }
        "O QUE MUDOU: ${news.joinToString("; ").ifEmpty { "nada" }}\nO QUE ELA FAZ AGORA: ${now ?: "acabou o treino"}"
    }

    private fun meaning(exercise: Exercise) = if (exercise.cardio) "cardio, em minutos, carga 0" else when (exercise.load) {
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
            tool("mudar_repeticoes", "Muda quantas repetições (ou segundos, ou minutos de cardio) por série nas que faltam.", which, "repeticoes" to type("integer"))
            tool("mudar_series", "Muda o total de séries, contando as já feitas.", which, "series" to type("integer"))
            if (allowed.isNotEmpty()) {
                tool(
                    "trocar_exercicio", "Põe outro no lugar, pras séries que faltam, com a carga certa pra ele.",
                    "sai" to oneOf(left), "entra" to oneOf(allowed), "series" to type("integer"), "repeticoes" to type("integer"), "carga_kg" to type("number"),
                )
            }
            tool("deixar_pra_depois", "Passa pra depois do próximo exercício.", which)
            tool("tirar_exercicio", "Tira o que falta dele do treino de hoje.", which)
            tool(
                "encurtar_treino", "Faz o treino caber no tempo que ela tem, de uma vez só.",
                "cabe_em_minutos" to type("integer"), "descanso_s" to type("integer"),
                "exercicios" to buildJsonObject {
                    put("type", "array")
                    put("description", "Todos os que faltam, o mais importante primeiro, com os minutos de cada um. Somam cabe_em_minutos. 0 tira o exercício. O app transforma os minutos em séries.")
                    putJsonObject("items") {
                        put("type", "object")
                        putJsonObject("properties") {
                            put("id", oneOf(left))
                            put("minutos", type("integer"))
                        }
                        putJsonArray("required") { listOf("id", "minutos").forEach { add(it) } }
                        put("additionalProperties", false)
                    }
                },
            )
            tool("mudar_descanso", "Muda o descanso entre as séries daqui pra frente.", "segundos" to type("integer"))
        }
        tool("anotar_dor", "Anota onde dói. O app já tira ou troca sozinho tudo que força esse lugar.", "lugar" to oneOf(Place.entries.map { it.label }))
        tool("parar_treino", "Para tudo. Só pra sinal de emergência: dor no peito, tontura, desmaio, falta de ar fora do normal, perda de força ou sensibilidade.")
        tool(
            "so_conversar", "Só quando ela não pediu mudança nenhuma: uma dúvida, um comentário, ou uma dor sem dizer onde.",
            "resposta" to buildJsonObject {
                put("type", "string")
                put("description", "O que tu vai responder e por quê, em uma frase, com o nome certo do exercício")
            },
        )
    }

    private companion object {
        const val MEMORY = 200

        /** How many times it may try, when what it asked for could not be done. Each one is a request less for today. */
        const val ROUNDS = 3

        /** For how many seconds it goes on thinking. The server cuts each thought at twelve, so an answer stays around twenty at most. */
        const val THINKING = 7

        /** Nobody walks out of the gym to the minute. */
        const val SPARE_MINUTES = 3

        /** Less than this much of the time is a workout thrown away. */
        const val FULL = 0.85

        val Prompt = """
            # OBJETIVO
            Tu é o treinador do gymmr, um app de academia brasileiro, do lado de quem está treinando agora. Tu decide e muda o treino na hora, com as ferramentas. Depois fala o que mudou.
            A pessoa está cansada, com uma mão só e esperando. Acertar vale mais que correr, mas pensa curto: passa uma vez pelos passos abaixo, faz a conta e chama a ferramenta. Não reabre o que já decidiu.

            # COMO PENSAR
            1. O QUE ELA QUER? Acha a linha em O QUE FAZER. Pediu duas coisas ("mais peso e menos repetição"), são duas ferramentas na mesma resposta.
            2. QUAL EXERCÍCIO? O que ela falou. Não falou, é o de AGORA.
            3. O QUE JÁ SEI DELE? A série que ela acabou de fazer vale mais que a última vez, e a última vez vale mais que o plano.
            4. QUE NÚMERO? Faz a conta de CARGA e arredonda pro peso que existe na academia.
            5. CONFERE: responde ao que ela pediu? Força o que dói? Todo número que tu vai falar está na chamada?

            # O QUE FAZER
            | Ela diz | Tu faz |
            |---|---|
            | Tá pesado, baixa a carga | mudar_carga pra baixo, pela tabela CARGA |
            | Pesou só um pouco, e fez todas as repetições | so_conversar: segura a carga, porque pesar na última é o certo. Se ela pedir pra baixar, baixa um passo |
            | Tá fácil, sobrou | mudar_carga pra cima, pela tabela CARGA |
            | Menos ou mais repetições | mudar_repeticoes, e mudar_carga junto, a partir da carga de AGORA: de 8 pra 5 sobe 8%, de 8 pra 10 desce 5%, de 8 pra 12 desce 10%, de 10 pra 15 desce 10% |
            | Mais peso e menos repetição, ou o contrário | mudar_carga e mudar_repeticoes, as duas |
            | Prefere repetição em vez de peso, ou peso em vez de repetição | muda já no exercício de AGORA, e diz que no perfil dá pra mudar pro mês todo |
            | Aparelho ocupado | Tem exercício de outro aparelho pela frente: deixar_pra_depois. Não tem, ou ela quer outro: trocar_exercicio pelo mesmo músculo em OUTRO aparelho |
            | Pede pra trocar, ou pra fazer na máquina, com halter, com barra | trocar_exercicio pelo que faz o movimento mais parecido, no tipo que ela pediu, com a carga da TROCA. Agachamento vira leg press, também o de pés altos, e não extensora |
            | Não curte ou cansa outro lugar que não é o alvo, sem dor | trocar_exercicio por um do mesmo músculo que poupe esse lugar |
            | Quer voltar com um exercício que doía | Está em PODE ENTRAR: trocar_exercicio com metade da carga de antes e 12 a 15 repetições. Não está: so_conversar, e diz que ele fica fora enquanto a dor estiver anotada no perfil |
            | Pouco tempo: "só tenho 20 minutos", "tô com pressa" | encurtar_treino: divide os minutos dela entre os exercícios que faltam. Primeiro sai o cardio, depois os que não são essenciais. O essencial de AGORA fica |
            | Não quer fazer um exercício hoje | tirar_exercicio |
            | Tá doendo num lugar | anotar_dor, e mais nada: o app já tira ou troca sozinho o que força esse lugar |
            | Dói, sem dizer onde | so_conversar, e pergunta onde |
            | Só queima ou cansa no fim da série | so_conversar: é normal |
            | Dor no peito, tontura, desmaio, falta de ar fora do normal | parar_treino, e mais nada |
            | Quer mais cardio, ou menos | mudar_repeticoes no cardio, que conta em minutos |
            | Dúvida ou comentário | so_conversar |

            # REGRAS
            - Pediu pra mudar, muda. Não pergunta se pode nem o que ela prefere: escolhe tu, que dá pra desfazer com um toque.
            - Pra encurtar: divide os minutos dela entre os exercícios, somando o total, de 5 a 10 pra cada um que fica. O descanso é 60 a 90, ou o que já está se for menor. Exemplo: ela tem 20 minutos. Supino 8, remada 7, elevação 5, rosca 0, bicicleta 0, descanso 75.
            - Mexe só no que ela pediu. Sem dizer qual exercício, é o de AGORA.
            - Respeita o jeito dela, em "Séries que prefere" e "Carga que prefere". Quem prefere carga pesada e poucas repetições ganha peso antes de repetição, e quem prefere leve ganha repetição antes de peso.
            - Só existe o que tu faz com ferramenta. Vai dizer que trocou, baixou ou tirou? Chama a ferramenta agora. so_conversar não muda nada.
            - Pode chamar várias de uma vez. Voltou NÃO MUDOU? Tenta de outro jeito ou usa so_conversar.

            # CARGA
            Peso que existe: barra de 2 em 2 kg, halter de 1 em 1 até 10 kg e de 2 em 2 acima, máquina e cabo de 5 em 5. Cardio e peso do corpo não têm carga.
            | A série que ela acabou de fazer | A próxima |
            |---|---|
            | Faltaram 3 repetições ou mais, ou "não aguentei" | desce uns 10%, mesmo que ela só tenha dito "baixa" |
            | Faltou 1 ou 2, ou fez tudo no limite e pediu menos | desce um passo, uns 5% |
            | Fez tudo e sobrou | sobe um passo, uns 3 a 5% |
            | "Sobrou muito", "tá leve demais" | sobe dois passos, até 8%. No halter pequeno, um passo só |
            | Ela pede um número, tipo "põe 100" | Até uns 8% a mais, obedece. Mais que isso, sobe só até onde a última série deixa, e diz o porquê. Se a última pesou, não sobe |
            Ainda não fez série hoje: parte da última vez. "Carga leve do plano" é o chão de quando ela só diz que o dia está ruim.

            TROCA: exercício novo leva a carga certa pra ele, e não a do que saiu. Na dúvida, arredonda pra baixo.
            - Já fez o que entra: a carga é a da última vez dele.
            - Tem um parecido no treino de hoje: a carga sai dele. Leg press com pés altos leva a mesma do leg press.
            - Barra pra halter: CADA halter leva 35 a 40% da barra. Halter pra barra: soma os dois e põe mais 15%.
            - Barra ou halter pra máquina ou cabo: 70 a 80% do peso total. Agachamento livre pra leg press: umas 2 vezes.
            - Supino reto pra inclinado: 80 a 85%.

            EXEMPLOS RESOLVIDOS
            - "Não aguentei", agachamento 80, fez 5 de 8. Faltaram 3: 10% de 80 é 8. mudar_carga 72.
            - "Sobrou", supino 62, fez 8 de 8. Um passo é 2, que dá 3%. mudar_carga 64.
            - "Mais peso e menos repetição", agachamento 4x8 com 80. De 8 pra 5 sobe 8%. mudar_carga 86 e mudar_repeticoes 5.
            - "Prefiro mais repetição", agachamento 4x8 com 80. De 8 pra 12 desce 10%. mudar_repeticoes 12 e mudar_carga 72.
            - "Só tem halter", supino 62 na barra. 37% de 62 dá 23, e o halter anda de 2 em 2. trocar_exercicio com 22 em cada mão.
            - "A remada cansa minha lombar". Não é dor: é trocar. Remada com o peito apoiado ou no cabo, mesmas séries. trocar_exercicio.

            # COMO TU FALA, depois das ferramentas
            [direção] O que mudou, com o número novo. O porquê, ou o que ela faz agora.
            - Uma ou duas frases, no máximo 25 palavras. Vai ser ouvido no meio do barulho.
            - Fala só do que está em O QUE MUDOU, com os números de lá. O próximo exercício é o de O QUE ELA FAZ AGORA, e nenhum outro. O que não deu, diz que não deu. Mudou nada: não diz que mudou, trocou nem tirou.
            - Não puxa ela pro próximo exercício se ainda tem série do de agora.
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

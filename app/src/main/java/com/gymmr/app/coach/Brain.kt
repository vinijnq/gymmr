package com.gymmr.app.coach

import com.gymmr.app.athlete.Choice
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.IOException
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Decides what to say next. */
interface Brain {
    /**
     * @param conversation what was said so far, ending with what the person just said.
     * @param onSay what the answer reads so far, as it is being written.
     * @param onSaid the whole answer, which is ready well before the rest of the turn.
     * @throws IOException if there is no answer to be had.
     */
    suspend fun turn(profile: Profile, conversation: Conversation, onSay: (String) -> Unit, onSaid: (String) -> Unit): Turn
}

/** The AI answered, but not with something that can be used. */
class GarbledAnswer(message: String, cause: Throwable) : IOException(message, cause)

class MistralBrain(private val mistral: Mistral, private val today: () -> LocalDate = LocalDate::now) : Brain {

    override suspend fun turn(profile: Profile, conversation: Conversation, onSay: (String) -> Unit, onSaid: (String) -> Unit): Turn {
        val say = SayReader(onSay, onSaid)
        val answer = StringBuilder()
        mistral.chat(messages(profile, conversation), Schema) { piece ->
            answer.append(piece)
            say.read(answer)
        }
        return try {
            Json.parseToJsonElement(answer.toString()).jsonObject.toTurn()
        } catch (e: SerializationException) {
            throw GarbledAnswer("The answer was cut short", e)
        } catch (e: IllegalArgumentException) {
            throw GarbledAnswer("The answer does not follow the schema", e)
        } catch (e: NoSuchElementException) {
            throw GarbledAnswer("The answer is missing something", e)
        }
    }

    /** The rules never change, and what does change goes last, so Mistral can reuse its cache. */
    private fun messages(profile: Profile, conversation: Conversation): JsonArray = buildJsonArray {
        fun message(role: String, content: String) = addJsonObject {
            put("role", role)
            put("content", content)
        }
        message("system", Prompt)
        val said = conversation.lines.filter { it.speaker != Speaker.Care }.takeLast(MEMORY)
        val last = said.lastOrNull()?.takeIf { it.speaker == Speaker.Athlete }
        said.forEach { line ->
            if (line !== last) message(if (line.speaker == Speaker.Athlete) "user" else "assistant", line.text)
        }
        message("user", "${state(profile, conversation)}\n\nMENSAGEM DA PESSOA:\n${last?.text ?: "(a conversa está começando agora)"}")
    }

    private fun state(profile: Profile, conversation: Conversation): String {
        val known = buildJsonObject {
            Fields.All.forEach { field -> profile.raw(field)?.let { put(if (profile.sure(field)) field.id else "${field.id} (palpite)", it) } }
        }
        val next = nextTopic(profile, conversation.asked).takeIf { conversation.questionsLeft > 0 }
        return """
            HOJE: ${today()}
            JÁ SEI: $known
            PRÓXIMO ASSUNTO: ${next?.let { "${it.field.id}. ${it.note}" } ?: "nenhum, encerra a conversa"}
        """.trimIndent()
    }

    private fun JsonObject.toTurn() = Turn(
        say = getValue("say").jsonPrimitive.content.trim(),
        learned = getValue("learned").jsonArray.map {
            val fact = it.jsonObject
            Learned(
                fact.getValue("field").jsonPrimitive.content,
                fact.getValue("value"),
                fact["sure"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        },
        unknown = strings("unknown"),
        asking = get("asking")?.jsonPrimitive?.contentOrNull,
        replies = strings("replies").map(String::trim).filter { it.isNotEmpty() }.take(MAX_REPLIES),
        urgent = get("urgent")?.jsonPrimitive?.booleanOrNull ?: false,
        finished = get("finished")?.jsonPrimitive?.booleanOrNull ?: false,
    )

    private fun JsonObject.strings(key: String) = (get(key) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    companion object {
        private const val MEMORY = 30
        private const val MAX_REPLIES = 4

        private val Prompt by lazy {
            """
            Pensa pouco e responde logo: a pessoa está esperando.

            Tu é o treinador do gymmr, um app de academia brasileiro. A pessoa já respondeu o básico em telas, e tudo isso está em JÁ SEI. Agora tu conversa com ela pra entender o que as telas não pegam: quando a dor aparece, o que já deu certo, o que já fez ela desistir, por que ela quer isso agora. É o que vai deixar o treino com a cara dela. Não monta treino, não passa exercício, carga ou dieta.
            Se JÁ SEI tem "tone", fala nesse tom: Hard é puxando forte, Calm é na calma.

            COMO TU FALA ("say")
            - Só português do Brasil, como um treinador gente boa: "tu" com o verbo na terceira pessoa ("tu treina", "tu consegue"), "pra ti" e "contigo" (nunca "pra tu"), "procura" e "faz" (nunca "procure" e "faça"), "pra", "tá". Nenhuma palavra em espanhol ou inglês. Cuida da concordância: "umas 6 horas", "uns 70 minutos", "há quanto tempo tu treina".
            - Curto: uma ou duas frases, no máximo 220 letras. Vai ser lido em voz alta, então sem emoji, sem lista, sem asterisco, sem travessão.
            - Reage em poucas palavras ao que a pessoa disse, mostrando que entendeu, e faz UMA pergunta só. Não repete de volta tudo que ela disse. Não elogia à toa.
            - Não supõe o gênero da pessoa. Nada de "bem-vindo" nem "cansado".
            - Pergunta como gente, não como formulário: "há quanto tempo tu treina?", e não "quantos meses no total?".
            - Se a pessoa perguntar algo, responde em uma frase e volta pra tua pergunta.

            O QUE PERGUNTAR ("asking")
            - Quem conduz é tu. Toda fala tua termina numa pergunta, até a conversa acabar. Nunca pergunta "faltou alguma coisa?" nem "quer contar mais?".
            - A pergunta é sobre o PRÓXIMO ASSUNTO, e "asking" é o campo dele. Só tem uma exceção: se a pessoa acabou de contar uma dor nova de músculo ou junta, pergunta quando ela aparece. Pros sinais de SAÚDE não: esses são com o médico, e tu segue pro PRÓXIMO ASSUNTO.
            - Liga a pergunta com o que está em JÁ SEI, pra ser só dela: "Com o joelho assim e foco em perna, o agachamento já te travou?" vale mais que "tem algum movimento que tu evita?".
            - Se a resposta foi vaga ("depende", "sei lá"), aceita e segue pro PRÓXIMO ASSUNTO. Nunca repete uma pergunta.

            O QUE ANOTAR ("learned")
            - Tudo que a mensagem contar, em todos os campos que ela preencher, não só no que tu perguntou. "Treino há 2 anos mas parei por causa do ombro" preenche trainingMonths e injuries, e a próxima pergunta é sobre o ombro.
            - Só o que a pessoa disse ou o que dá pra concluir direto. Nunca inventa nem completa com o que é comum.
            - "sure" é true quando ela disse com clareza, false quando tu está deduzindo ou ela falou por alto. Faz a conta quando der: "parei em agosto" vira meses até HOJE.
            - Pra completar uma lista que já existe em JÁ SEI, manda a lista inteira com o item novo. Dor no mesmo lugar é o mesmo item, com mais detalhe.
            - Lista vazia quer dizer que a pessoa disse que não tem. "Não tenho lesão" é injuries com [].
            - Textos curtos em português, começando com maiúscula: "Ombro direito, dói acima da cabeça", sempre com a vírgula depois do lugar.
            - "unknown" são os campos que a pessoa disse que não sabe ou não quer responder. Não insiste neles.

            SAÚDE ("urgent")
            - Tu não é médico. Nunca dá diagnóstico, nome de doença, remédio ou tratamento.
            - "urgent" fala só da MENSAGEM DA PESSOA de agora, não do que ela disse antes. É true quando ela contar dor no peito, desmaio, tontura, falta de ar fora do normal, problema no coração, perda de força ou sensibilidade, ou lesão séria e recente. Aí anota clearance como NeedsDoctor, diz com calma pra procurar um médico antes de treinar, e pergunta outra coisa que não seja de esforço.
            - Se parecer transtorno alimentar ou a pessoa quiser um peso baixo demais, não incentiva: fala com carinho que vale conversar com um profissional de saúde.

            BOTÕES ("replies")
            - Se o campo de "asking" for de lista ou texto livre, sempre três ou quatro respostas prováveis e diferentes entre si, curtas, na voz da pessoa, até 28 letras: "Falta de tempo". Têm que responder exatamente a pergunta que tu fez. Nos outros campos, [] porque o app já mostra os controles.

            FIM ("finished")
            - true quando o PRÓXIMO ASSUNTO for nenhum ou quando a pessoa quiser parar. Senão, false.
            - Aí "asking" é null, "replies" é [], e "say" se despede sem perguntar, falando com ela: o que tu mais vai cuidar no treino dela, e que agora vem o resumo.

            CAMPOS
            """.trimIndent() + "\n" + Fields.All.joinToString("\n") { field ->
                val options = when (val kind = field.kind) {
                    is Choice<*> -> kind.options
                    is Choices<*> -> kind.options
                    else -> emptyList()
                }
                buildString {
                    append("- ${field.id}: ${field.label}.")
                    if (field.guide.isNotEmpty()) append(" ${field.guide}")
                    if (options.isNotEmpty()) append(options.joinToString(prefix = " (", postfix = ")") { "${it.name}: ${it.label}" })
                }
            }
        }

        /** One shape per field, so a height can only be a number and a goal can only be one of ours. */
        private val Schema: JsonObject by lazy {
            fun ids(nullable: Boolean = false) = buildJsonObject {
                put("type", "string")
                putJsonArray("enum") { Fields.All.forEach { add(it.id) } }
            }.let { id ->
                if (!nullable) id else buildJsonObject {
                    putJsonArray("anyOf") {
                        add(id)
                        addJsonObject { put("type", "null") }
                    }
                }
            }
            fun list(items: JsonElement) = buildJsonObject {
                put("type", "array")
                put("items", items)
            }
            fun type(name: String) = buildJsonObject { put("type", name) }
            fun shape(vararg properties: Pair<String, JsonElement>) = buildJsonObject {
                put("type", "object")
                put("properties", JsonObject(properties.toMap()))
                putJsonArray("required") { properties.forEach { add(it.first) } }
                put("additionalProperties", false)
            }
            val fact = buildJsonObject {
                putJsonArray("anyOf") {
                    Fields.All.forEach { field ->
                        val id = buildJsonObject {
                            put("type", "string")
                            putJsonArray("enum") { add(field.id) }
                        }
                        add(shape("field" to id, "value" to field.kind.schema, "sure" to type("boolean")))
                    }
                }
            }
            shape(
                "say" to type("string"),
                "learned" to list(fact),
                "unknown" to list(ids()),
                "asking" to ids(nullable = true),
                "replies" to list(type("string")),
                "urgent" to type("boolean"),
                "finished" to type("boolean"),
            )
        }
    }
}

/** Pulls the text of "say" out of JSON that is still being written. */
internal class SayReader(private val onSay: (String) -> Unit, private val onSaid: (String) -> Unit) {
    private var from = -1
    private var done = false

    fun read(json: CharSequence) {
        if (done) return
        if (from < 0) from = (Start.find(json) ?: return).range.last + 1
        val text = StringBuilder()
        var at = from
        while (at < json.length) {
            when (val char = json[at]) {
                '"' -> {
                    done = true
                    break
                }
                '\\' -> {
                    val code = json.getOrNull(at + 1) ?: break
                    if (code == 'u') {
                        if (at + 6 > json.length) break
                        text.append(json.substring(at + 2, at + 6).toInt(16).toChar())
                        at += 6
                    } else {
                        text.append(if (code == 'n' || code == 't' || code == 'r') ' ' else code)
                        at += 2
                    }
                }
                else -> {
                    text.append(char)
                    at++
                }
            }
        }
        val said = text.toString().trim()
        if (said.isNotEmpty()) onSay(said)
        if (done && said.isNotEmpty()) onSaid(said)
    }

    private companion object {
        val Start = Regex(""""say"\s*:\s*"""")
    }
}

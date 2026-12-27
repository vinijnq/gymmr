package com.gymmr.app.coach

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

/** Takes notes and puts the next question in words. What to ask, and when to stop, is up to the app. */
interface Brain {
    /**
     * @param profile what is known, before the last message.
     * @param conversation what was said so far, ending with what the person just said.
     * @param checked what came of the last message, when it needs no interpreting: a tap on a control says it all.
     * @param keep hands over what the AI understood, and gets back what the app made of it. It may be called more than once.
     * @param onSay what the answer reads so far, as it is being written.
     * @param onSaid the answer to be heard, with how to say it (see [Feeling]). It comes in pieces, each as soon as it is written.
     * @return the whole answer, with how to say it.
     * @throws IOException if there is no answer to be had.
     */
    suspend fun turn(
        profile: Profile, conversation: Conversation, checked: Checked?, keep: (Notes) -> Checked,
        onSay: (String) -> Unit, onSaid: (String) -> Unit,
    ): String
}

/** Now and then code comes out in the place of words. */
private fun String.isSpeech() = Feeling.written(this).isNotEmpty() && none { it in "{}`" }

/** The AI answered, but not with something that can be used. */
class GarbledAnswer(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Notes first, then the app checks them, and only then the words, which know what came of the notes. Two
 * requests for a message and one for a tap: there are only so many in a day, and none is spent on a maybe.
 */
class ChatBrain(private val ai: AiApi, private val today: () -> LocalDate = LocalDate::now) : Brain {

    override suspend fun turn(
        profile: Profile, conversation: Conversation, checked: Checked?, keep: (Notes) -> Checked,
        onSay: (String) -> Unit, onSaid: (String) -> Unit,
    ): String {
        val now = checked ?: takeNotes(profile, conversation, keep)
        val aloud = Aloud(onSaid)
        return try {
            speak(conversation, now, onSay, aloud)
        } catch (e: IOException) {
            // What the person said is already kept, so asking all over again would be a waste. The app has words of its own.
            if (e !is GarbledAnswer && e.silence != Silence.Busy && (e as? AiRefused)?.why != "upstream") throw e
            val question = now.plainly().also(onSaid)
            // What was heard already cannot be taken back, so it stays on the screen too.
            "${aloud.said} $question".trim()
        }
    }

    private suspend fun takeNotes(profile: Profile, conversation: Conversation, keep: (Notes) -> Checked): Checked {
        val said = conversation.lines.filter { it.speaker != Speaker.Care }.dropLast(1).takeLast(RECENT)
        var messages = messages(Briefing.notes, said, Briefing.toNote(profile, conversation, today()))
        var fixes = 0
        while (true) {
            val call = ai.chat(messages, Tools, choice = "required").calls.firstOrNull() ?: throw GarbledAnswer("No notes")
            val checked = keep(call.read())
            if (checked.refused.isEmpty() || fixes++ == MOST_FIXES) return checked
            messages = messages.after(call, checked)
        }
    }

    private suspend fun speak(conversation: Conversation, checked: Checked, onSay: (String) -> Unit, aloud: Aloud): String {
        val said = conversation.lines.filter { it.speaker != Speaker.Care }.dropLast(1).takeLast(MEMORY)
        val messages = messages(Briefing.speech, said, Briefing.toSay(conversation, checked))
        val text = ai.chat(messages, think = true) { text, whole ->
            if (!whole && text.isSpeech()) {
                onSay(Feeling.written(text))
                aloud.write(text)
            }
        }.text
        if (!text.isSpeech()) throw GarbledAnswer("Not something to say")
        aloud.finish(text)
        return Feeling.spoken(text)
    }

    /** The question as the app would ask it. */
    private fun Checked.plainly() = next?.let { Feeling.curious(it.opener) } ?: if (open.isEmpty()) GOODBYE else LATER

    private fun messages(rules: String, said: List<Line>, now: String): JsonArray = buildJsonArray {
        fun message(role: String, content: String) = addJsonObject {
            put("role", role)
            put("content", content)
        }
        // The rules never change, and what does change goes last, so the provider can reuse its cache.
        message("system", rules)
        said.forEach { message(if (it.speaker == Speaker.Athlete) "user" else "assistant", it.spoken?.let(Feeling::spoken) ?: it.text) }
        message("user", now)
    }

    private fun ToolCall.read(): Notes = try {
        val notes = Json.parseToJsonElement(arguments).jsonObject
        fun flag(key: String) = (notes[key] as? JsonPrimitive)?.booleanOrNull ?: false
        fun ids(key: String) = (notes[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        Notes(
            learned = notes.getValue("learned").jsonArray.map {
                val fact = it.jsonObject
                Learned(fact.getValue("field").jsonPrimitive.content, fact.getValue("value"), fact["sure"]?.jsonPrimitive?.booleanOrNull ?: false)
            },
            replaces = ids("replaces").toSet(),
            unknown = ids("unknown"),
            urgent = flag("urgent"),
            stop = flag("stop"),
        )
    } catch (e: SerializationException) {
        throw GarbledAnswer("The notes were cut short", e)
    } catch (e: IllegalArgumentException) {
        throw GarbledAnswer("The notes do not follow the schema", e)
    } catch (e: NoSuchElementException) {
        throw GarbledAnswer("The notes are missing something", e)
    }

    /** The same notes once the app looked at them. */
    private fun JsonArray.after(call: ToolCall, checked: Checked) = JsonArray(
        this + buildJsonObject {
            put("role", "assistant")
            put("content", "")
            putJsonArray("tool_calls") {
                addJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    putJsonObject("function") {
                        put("name", call.name)
                        put("arguments", call.arguments)
                    }
                }
            }
        } + buildJsonObject {
            put("role", "tool")
            put("tool_call_id", call.id)
            put("name", call.name)
            put("content", Briefing.toFix(checked))
        },
    )

    companion object {
        private const val MEMORY = 10_000
        private const val GOODBYE = "[warm] Fechou, já deu pra te conhecer. Agora vem o teu resumo."

        /** For whoever stops halfway. The summary only comes once nothing is missing. */
        private const val LATER = "[warm] Beleza, a gente para por aqui. Quando tu quiser, seguimos de onde parou."

        /** How much of the conversation it takes to understand one message. */
        private const val RECENT = 60
        private const val MOST_FIXES = 1

        /** One shape per field, so a height can only be a number and a goal can only be one of ours. */
        private val Tools: JsonArray by lazy {
            fun list(items: JsonElement) = buildJsonObject {
                put("type", "array")
                put("items", items)
            }
            fun type(name: String) = buildJsonObject { put("type", name) }
            fun JsonObject.about(text: String) = JsonObject(this + ("description" to JsonPrimitive(text)))
            fun shape(vararg properties: Pair<String, JsonElement>) = buildJsonObject {
                put("type", "object")
                put("properties", JsonObject(properties.toMap()))
                putJsonArray("required") { properties.forEach { add(it.first) } }
                put("additionalProperties", false)
            }
            val ids = list(
                buildJsonObject {
                    put("type", "string")
                    putJsonArray("enum") { Fields.All.forEach { add(it.id) } }
                },
            )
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
            buildJsonArray {
                addJsonObject {
                    put("type", "function")
                    putJsonObject("function") {
                        put("name", "anotar")
                        put("description", "Passa pra ficha o que a pessoa contou nesta mensagem. Chama sempre, uma vez, mesmo que ela não tenha contado nada: aí vai tudo vazio. O app confere cada campo, guarda o que serve e só te devolve o que recusou.")
                        put("strict", true)
                        // Going over the message in "each" before the rest is what lets it skip the long thinking.
                        put("parameters", shape(
                            "each" to list(type("string")).about("A mensagem inteira cortada em pedaços, cada um com o campo pra onde vai: \"parei em março > pausedMonths 9\". Vem primeiro"),
                            "learned" to list(fact).about("Tudo que ela contou, um item por campo. sure é true só se ela disse, e false se tu deduziu ou ela não tem certeza"),
                            "replaces" to ids.about("Campos que já estavam na ficha e que ela corrigiu ou contou que mudaram. Quase sempre vazio"),
                            "unknown" to ids.about("Partes da pergunta que ela disse que não sabe ou não quer contar. Parte de que ela não falou não entra"),
                            "urgent" to type("boolean").about("true só pra sinal de emergência nela mesma, agora: dor no peito, desmaio, tontura, falta de ar fora do normal, perda de força"),
                            "stop" to type("boolean").about("true só se ela quer encerrar a conversa agora"),
                        ))
                    }
                }
            }
        }
    }
}

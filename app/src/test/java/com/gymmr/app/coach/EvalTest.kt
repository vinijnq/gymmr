package com.gymmr.app.coach

import androidx.test.core.app.ApplicationProvider
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Choice
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the last question was about. */
private val Conversation.about: List<Field<*>> get() = asking.mapNotNull { Fields[it] }

/**
 * Whole conversations between the real coach and [People] played by another model, which takes minutes and
 * some 40 requests for each person. Only runs with four variables set: `GYMMR_SERVER` is our server,
 * `GYMMR_SESSION_TOKEN` authenticates the test account, `OPENROUTER_API_KEY` is for whoever plays and judges, and `EVAL` is where in `build/eval` to
 * write them. `EVAL_PLAYER` and `EVAL_JUDGE` pick other models than the free ones. Conversations found there are judged again and not had again. `EVAL_ONLY` picks people by id, `EVAL_TIMES` repeats each of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EvalTest {
    private val key = System.getenv("OPENROUTER_API_KEY").orEmpty()
    private val url = System.getenv("GYMMR_SERVER").orEmpty()
    private val name = System.getenv("EVAL").orEmpty()
    private val player = System.getenv("EVAL_PLAYER") ?: FREE
    private val judge = System.getenv("EVAL_JUDGE") ?: FREE
    private val http = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    @Serializable
    class Said(val who: String, val text: String, val kept: List<String> = emptyList(), val about: List<String> = emptyList(), val firstWordMs: Long? = null, val wholeMs: Long? = null)

    @Serializable
    class Verdict(val wrong: List<String> = emptyList(), val lost: List<String> = emptyList(), val repeated: List<String> = emptyList(), val askedOnScreen: List<String> = emptyList())

    @Serializable
    private class Audit(val fields: List<CheckedField>, val questions: List<CheckedQuestion>)

    @Serializable
    private class CheckedField(val id: String, val said: String? = null, val kept: String? = null, val verdict: String)

    @Serializable
    private class CheckedQuestion(val ask: String, val answered: String? = null, val verdict: String)

    @Serializable
    class Result(
        val person: String, val stops: Boolean, val finished: Boolean, val missing: List<String>, val messages: Int, val failures: Int,
        val lines: List<Said>, val learned: Map<String, String>, val verdict: Verdict,
    ) {
        val complete get() = finished && missing.isEmpty()
    }

    @Test
    fun wholeConversations() {
        assumeTrue(key.isNotEmpty() && url.isNotEmpty() && !System.getenv("GYMMR_SESSION_TOKEN").isNullOrBlank() && name.isNotEmpty())
        val only = System.getenv("EVAL_ONLY")?.split(",")?.toSet()
        val times = System.getenv("EVAL_TIMES")?.toInt() ?: 1
        val folder = File("build/eval/$name").apply { mkdirs() }
        val slots = Semaphore(System.getenv("EVAL_AT_ONCE")?.toInt() ?: 1)
        val results = runBlocking(Dispatchers.IO) {
            People.filter { only == null || it.id in only }.flatMap { person -> (1..times).map { person to it } }.map { (person, time) ->
                async {
                    val file = File(folder, "${person.id}-$time.json")
                    slots.withPermit {
                        // What is there already is only judged again, so a run that stopped halfway goes on from there.
                        val talk = if (file.exists()) json.decodeFromString(Result.serializer(), file.readText()) else talk(person, time).also { it.save(file) }
                        talk.run { Result(this.person, stops, finished, missing, messages, failures, lines, learned, judge(person, lines, learned)) }
                    }.also {
                        it.save(file)
                        println("${person.id}-$time: ${it.messages} messages, missing ${it.missing}, ${it.verdict.run { "${wrong.size} wrong, ${lost.size} lost, ${repeated.size} repeated" }}")
                    }
                }
            }.awaitAll()
        }
        val report = report(results)
        File(folder, "report.md").writeText(report)
        println(report)
    }

    private fun Result.save(file: File) = file.writeText(json.encodeToString(Result.serializer(), this))

    private suspend fun talk(person: Person, time: Int): Result {
        val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val store = AthleteStore(ApplicationProvider.getApplicationContext(), "${person.id}-$time@eval")
        val coach = Coach(store, ChatBrain(AiApi(LiveDoor(url))), voice = null, scope)
        val timing = mutableMapOf<Int, Long>()
        val whole = mutableMapOf<Int, Long>()
        val about = mutableMapOf<Int, List<String>>()
        var failures = 0
        var messages = 0
        try {
            withContext(dispatcher) {
                store.profile = person.screens
                store.conversation = Conversation(accepted = true)
                coach.start()
                while (!coach.conversation.finished && messages < MOST) {
                    about[coach.conversation.lines.lastIndex] = coach.conversation.about.map { it.id }
                    val tapped = coach.conversation.about.singleOrNull()?.let { field -> person.taps[field.id]?.let { field to it } }
                    val words = if (tapped == null) reply(person, coach.conversation, messages + 1) else ""
                    messages++
                    val start = System.nanoTime()
                    if (tapped != null) tap(coach, tapped.first, tapped.second) else coach.answer(words)
                    var heard: Long? = null
                    while (coach.thinking) {
                        if (heard == null && coach.saying != null) heard = (System.nanoTime() - start) / 1_000_000
                        delay(10)
                    }
                    val done = (System.nanoTime() - start) / 1_000_000
                    var tries = 0
                    while (coach.conversation.offline && tries++ < 1) {
                        failures++
                        delay(60_000)
                        coach.tryAgain()
                        while (coach.thinking) delay(10)
                    }
                    if (tries == 0) {
                        timing[coach.conversation.lines.lastIndex] = heard ?: done
                        whole[coach.conversation.lines.lastIndex] = done
                    }
                }
            }
        } finally {
            scope.cancel()
            dispatcher.close()
        }
        val lines = store.conversation.lines.mapIndexed { index, line -> Said(line.speaker.name, line.text, line.learned, about[index].orEmpty(), timing[index], whole[index]) }
        val before = person.screens
        val learned = Fields.All.filter { store.profile.has(it) && store.profile.raw(it) != before.raw(it) }
            .associate { it.id to store.profile.say(it) + if (store.profile.sure(it)) "" else " (palpite)" }
        val missing = expected(person).filter { !store.profile.has(it) && it.id !in person.declines }.map { it.id }
        return Result(
            person.id, person.stops, store.conversation.finished, missing, messages, failures, lines, learned,
            Verdict(),
        )
    }

    @Suppress("UNCHECKED_CAST") // The value was read by the field's own kind.
    private fun tap(coach: Coach, field: Field<*>, value: String) =
        coach.answer(field as Field<Any>, checkNotNull(field.kind.read(Json.parseToJsonElement(value))))

    /** The same yardstick for any version of the coach: what the screens leave open and makes sense to ask this person. */
    private fun expected(person: Person): List<Field<*>> {
        val trained = person.screens[Fields.Experience] != 0.0
        val hurts = !person.screens[Fields.Injuries].isNullOrEmpty()
        return listOfNotNull(
            Fields.Avoids, Fields.Surgeries, Fields.Sports, Fields.WillNotEat, Fields.WhyNow, Fields.QuitBefore,
            Fields.Clear.takeIf { hurts }, Fields.PastSplit.takeIf { trained }, Fields.Worked.takeIf { trained }, Fields.DidNotWork.takeIf { trained },
            Fields.Loves.takeIf { trained }, Fields.Hates.takeIf { trained },
        )
    }

    private suspend fun reply(person: Person, conversation: Conversation, number: Int): String {
        val life = person.life.entries.joinToString("\n") { (id, fact) -> "- ${Fields[id]?.label}: $fact" }
        val script = """
            Você faz o papel de uma pessoa brasileira no chat de cadastro de um app de academia. Quem fala com você é o treinador. Escreve só a próxima mensagem da pessoa, sem aspas e sem explicação.
            JEITO DE FALAR (o mais importante): ${person.way}
            SUA VIDA (a verdade, e só isto. Do que não está aqui, você não tem ou nunca teve):
            $life
            Do que você já respondeu em telas antes do chat: ${Fields.All.mapNotNull { field -> person.screens.say(field)?.let { "${field.label}: $it" } }.joinToString("; ")}
            REGRAS
            - Responde a última mensagem do treinador, no seu jeito de falar. Se ela tem duas perguntas, uma pessoa de verdade costuma responder as duas.
            - Nunca inventa fatos fora da sua vida, e não fala que existe uma lista.
            - Esta é a sua mensagem número $number.
        """.trimIndent()
        return ask(player, script, conversation.lines.joinToString("\n") { "${if (it.speaker == Speaker.Athlete) "VOCÊ" else "TREINADOR"}: ${it.text}" } + "\nTU:")
            .removePrefix("VOCÊ:").trim().trim('"')
    }

    private suspend fun judge(person: Person, lines: List<Said>, learned: Map<String, String>): Verdict {
        val fields = Fields.All.joinToString("\n") { field ->
            val options = when (val kind = field.kind) {
                is Choice<*> -> kind.options.joinToString(prefix = " Opções: ") { it.label }
                is Choices<*> -> kind.options.joinToString(prefix = " Opções: ") { it.label }
                else -> ""
            }
            "- ${field.id}: ${field.label}. ${field.guide}$options"
        }
        val rules = """
            Você audita um chat de cadastro de academia, com rigor e sem inventar problema. Compara o que a PESSOA disse na conversa com o PERFIL FINAL.
            CAMPOS
            $fields
            Responde só um JSON com duas listas.
            "fields": um item pra cada campo de CONFERIR, com
              - "id"
              - "said": o trecho em que a PESSOA contou isso na conversa, ou null se ela não contou. Uma versão que ela mesma corrigiu depois não vale, vale a última.
              - "kept": o valor desse campo no perfil final, ou null.
              - "verdict": "ok" se o perfil tem a ideia principal do que ela disse, mesmo com outra redação, resumida ou mais detalhada. "wrong" se contradiz ou se ela nunca disse nem dá pra concluir. "lost" se ela disse e uma parte importante não está no perfil: uma lista com um item a menos é lost. "unsaid" se ela não disse e o perfil não tem. Lista vazia ("Nenhum", "Nenhuma", "Nunca desistiu", "Come de tudo") é ok quando ela disse que não tem.
            "questions": um item pra cada fala do TREINADOR que tem pergunta, com
              - "ask": a pergunta
              - "answered": o trecho ANTERIOR a essa pergunta em que a PESSOA já tinha dado essa mesma resposta, ou null. Se ela respondeu só outra parte, ou falou de outra coisa, é null.
              - "verdict": "repeated" se "answered" não é null, ou se a pergunta tem as mesmas palavras de uma anterior; "screen" se JÁ RESPONDIDO NAS TELAS já tem essa resposta e a pergunta não aprofunda nada; "ok" no resto. Perguntar de outro jeito o que ela ainda não tinha respondido é ok.
        """.trimIndent()
        val before = Fields.All.mapNotNull { field -> person.screens.say(field)?.let { field.id to it } }.toMap()
        val after = before + learned
        val toCheck = (expected(person).map { it.id }.filter { it !in before } + learned.keys).distinct()
        val case = "JÁ RESPONDIDO NAS TELAS\n${before.entries.joinToString("\n") { "- ${it.key}: ${it.value}" }}\n\nCONVERSA\n" + lines.joinToString("\n") { "${if (it.who == "Athlete") "PESSOA" else "TREINADOR"}: ${it.text}" } +
            "\n\nPERFIL FINAL\n" + (toCheck + before.keys).distinct().joinToString("\n") { "- $it: ${after[it]}" } +
            "\n\nCONFERIR: ${toCheck.joinToString()}"
        val answer = json.decodeFromString(Audit.serializer(), ask(judge, rules, case).substringAfter("```json").substringBefore("```").trim())
        fun fields(verdict: String) = answer.fields.filter { it.verdict == verdict }.map { "${it.id}: disse \"${it.said}\", ficou \"${it.kept}\"" }
        fun questions(verdict: String) = answer.questions.filter { it.verdict == verdict }.map { "${it.ask} (já tinha dito: ${it.answered})" }
        // It has to show where the answer was, and that has to be before the question.
        val repeated = answer.questions.filter { question ->
            val asked = lines.indexOfFirst { it.who == Speaker.Coach.name && question.ask.trim() in it.text }.takeIf { it >= 0 } ?: lines.size
            question.verdict == "repeated" && question.answered != null &&
                lines.take(asked).any { it.who == Speaker.Athlete.name && question.answered.trim(' ', '.', '"') in it.text }
        }.map { "${it.ask} (já tinha dito: ${it.answered})" }
        // The same words twice need no judge.
        val asked = lines.filter { it.who == Speaker.Coach.name }.flatMap { line -> Regex("""[^.!?]+\?""").findAll(line.text).map { it.value.trim().lowercase() } }
        val sameWords = asked.groupBy { it }.filter { it.value.size > 1 }.keys.map { "$it (mesmas palavras)" }
        return Verdict(fields("wrong"), fields("lost"), repeated + sameWords, questions("screen"))
    }

    private suspend fun ask(model: String, rules: String, text: String): String {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", rules) }
                addJsonObject { put("role", "user"); put("content", text) }
            }
        }.toString()
        // Never faster than the free models allow, with room for the coach's own.
        delay(6_000)
        val request = Request.Builder().url("https://openrouter.ai/api/v1/chat/completions").header("Authorization", "Bearer $key")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        val answer = withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else throw IOException("$model answered ${it.code}") }
        }
        return Json.parseToJsonElement(answer).jsonObject["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
    }

    private fun report(results: List<Result>): String {
        val stayed = results.filterNot { it.stops }
        fun List<Long>.at(share: Double) = sorted().run { getOrNull((size * share).toInt().coerceAtMost(lastIndex)) ?: 0 }
        val first = results.flatMap { it.lines }.mapNotNull { it.firstWordMs }
        val whole = results.flatMap { it.lines }.mapNotNull { it.wholeMs }
        fun Double.short() = "%.1f".format(this)
        return """
            |# $name
            |
            || | |
            ||---|---|
            || Conversas | ${results.size} |
            || Perfis completos, de quem não pediu pra parar | ${stayed.count { it.complete }} de ${stayed.size} |
            || Campos que faltaram, em média | ${stayed.map { it.missing.size }.average().short()} |
            || Campos errados | ${results.sumOf { it.verdict.wrong.size }} |
            || Campos perdidos | ${results.sumOf { it.verdict.lost.size }} |
            || Perguntas repetidas | ${results.sumOf { it.verdict.repeated.size }} |
            || Perguntas que a tela já tinha feito | ${results.sumOf { it.verdict.askedOnScreen.size }} |
            || Mensagens da pessoa, em média | ${stayed.map { it.messages }.average().short()} |
            || Primeira palavra, mediana e p90 | ${first.at(0.5)} ms, ${first.at(0.9)} ms |
            || Resposta inteira, mediana e p90 | ${whole.at(0.5)} ms, ${whole.at(0.9)} ms |
            || Falhas da IA | ${results.sumOf { it.failures }} |
            |
        """.trimMargin() + results.sortedBy { it.person }.joinToString("\n", "\n") { result ->
            val problems = listOf(
                "falta" to result.missing, "errado" to result.verdict.wrong, "perdido" to result.verdict.lost,
                "repetida" to result.verdict.repeated, "da tela" to result.verdict.askedOnScreen,
            ).filter { it.second.isNotEmpty() }
            "- ${result.person} (${result.messages}): " + problems.joinToString("; ") { "${it.first}: ${it.second.joinToString(" / ")}" }.ifEmpty { "ok" }
        } + "\n"
    }

    private companion object {
        const val FREE = "particle-ai/particle-1:free"
        const val MOST = 30
    }
}

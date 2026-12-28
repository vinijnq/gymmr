package com.gymmr.app.coach

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.gym.Gym
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Going
import com.gymmr.app.training.Month
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Session
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.TrainingServer
import com.gymmr.app.training.Workout
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Whole conversations, with a script in the place of the AI and the answers of the real server, which
 * `server/test/coach-chat.json` holds. `server/test/stage.ts` says how they are recorded.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeekCoachTest {
    private val context = RuntimeEnvironment.getApplication()
    private val store = AthleteStore(context, "ana")
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val server = MockWebServer()
    private val file = File("../server/test/coach-chat.json")
    private val chat = Json.parseToJsonElement(file.readText()).jsonObject
    private val live = System.getenv("RECORD_CHAT")
    private val day = LocalDate.parse(chat.getValue("today").jsonPrimitive.content)
    private val catalog = Catalog.of(context)
    private val json = Json { ignoreUnknownKeys = true }
    private val before = json.decodeFromJsonElement(Month.serializer(), chat.getValue("month"))
    private lateinit var coach: WeekCoach

    /** What the AI answers, and what it was asked. */
    private val turns = ArrayDeque<String>()
    private val asked = mutableListOf<JsonObject>()

    /** What the server was asked to change and what it said, in the order it went. */
    private val edits = mutableListOf<JsonElement>()
    private var recorded = ArrayDeque<JsonObject>()
    private var name = ""
    private var oldServer = false
    private var broken = false

    private val today get() = workout(0)
    private fun workout(on: Int, week: Int = 0): Workout = month.weeks[week].workouts.single { it.day == on }
    private val month: Month get() = store.book.months.first()
    private val Workout.ids get() = items.map { it.id }

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/v1/chat/completions" -> {
                    asked += Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                    MockResponse.Builder().body("data: ${turns.removeFirst()}\n\ndata: [DONE]\n\n").build()
                }
                "/v1/training/edit" -> edit(request.body!!.utf8())
                else -> {
                    live?.let { http(request.method, request.url.encodedPath, request.body?.utf8()) }
                    MockResponse.Builder().code(if (request.method == "GET") 500 else 200).body("{}").build()
                }
            }
        }
        server.start()
        val door = object : Door {
            override val url = server.url("").toString().trimEnd('/')
            override suspend fun token() = "token"
        }
        coach = WeekCoach(store, Trainer(store, TrainingServer(door), Sprites(context.cacheDir, null), scope), AiApi(door), catalog)
        store.noticed = NOTICE
        store.conversation = Conversation(accepted = true, finished = true)
        val athlete = chat.getValue("athlete").jsonObject
        store.profile = json.decodeFromJsonElement(Profile.serializer(), athlete.getValue("profile"))
        store.gym = json.decodeFromJsonElement(Gym.serializer(), athlete.getValue("gym"))
        store.book = Book(agreed = true, months = listOf(before))
    }

    @After
    fun stop() {
        scope.cancel()
        server.close()
        if (live != null && edits.isNotEmpty()) {
            val now = Json.parseToJsonElement(file.readText()).jsonObject
            // One line for each answer, since whole months are long.
            val talks = (now.getValue("talks").jsonObject + (name to JsonArray(edits))).toSortedMap()
                .map { (name, all) -> "  \"$name\": [\n${all.jsonArray.joinToString(",\n") { "   $it" }}\n  ]" }.joinToString(",\n")
            file.writeText("{\n${listOf("today", "athlete", "month").joinToString(",\n") { " \"$it\": ${now[it]}" }},\n \"talks\": {\n$talks\n }\n}\n")
        }
    }

    private fun edit(body: String): MockResponse {
        if (oldServer) return MockResponse.Builder().code(404).build()
        if (broken) return MockResponse.Builder().code(502).build()
        val sent = Json.parseToJsonElement(body).jsonObject
        // It is another one every time, and the same for everything that comes out of one message.
        val turn = "t${asked.count { "MENSAGEM DE AGORA" in it.getValue("messages").jsonArray.last().toString() }}"
        val asks = JsonObject(sent + ("turn" to JsonPrimitive(turn)))
        val (status, answer) = if (live != null) http("POST", "/v1/training/edit", asks.toString()) else {
            val next = recorded.removeFirst()
            assertEquals(next["asked"], asks)
            next.getValue("status").jsonPrimitive.int to next.getValue("answer").toString()
        }
        edits += buildJsonObject {
            put("asked", asks)
            put("status", status)
            put("answer", Json.parseToJsonElement(answer))
        }
        return MockResponse.Builder().code(status).body(answer).build()
    }

    private fun http(method: String, path: String, body: String? = null): Pair<Int, String> {
        val line = URI("$live$path").toURL().openConnection() as HttpURLConnection
        line.requestMethod = method
        if (body != null) {
            line.doOutput = true
            line.outputStream.use { it.write(body.toByteArray()) }
        }
        return line.responseCode to ((if (line.responseCode < 400) line.inputStream else line.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty())
    }

    private fun talk(name: String, what: suspend () -> Unit) = runBlocking {
        this@WeekCoachTest.name = name
        if (live != null) http("GET", "/reset") else recorded = ArrayDeque(chat.getValue("talks").jsonObject[name]?.jsonArray.orEmpty().map { it.jsonObject })
        what()
        assertTrue("the AI had more to say", turns.isEmpty())
        assertTrue("the server had more to do", recorded.isEmpty())
    }

    private fun event(delta: String) = """{"choices":[{"delta":$delta}]}"""

    /** What the AI does in one answer. */
    private fun calls(vararg calls: Pair<String, String>) {
        turns += event("""{"tool_calls":[${calls.mapIndexed { index, (name, input) -> """{"id":"c$index","function":{"name":"$name","arguments":${JsonPrimitive(input)}}}""" }.joinToString()}]}""")
    }

    private fun writes(text: String) {
        turns += event("""{"content":${JsonPrimitive(text)}}""")
    }

    private fun chats(kind: String, text: String) = calls("so_conversar" to """{"tipo":"$kind","resposta":${JsonPrimitive(text)}}""")

    /** One message of the person, and everything they read back. */
    private suspend fun say(text: String): String {
        store.coachHistory = store.coachHistory.add(Line(Speaker.Athlete, text))
        val lines = coach.answer(text, day)
        lines.forEach { store.coachHistory = store.coachHistory.add(it) }
        return lines.joinToString("\n") { (listOf(it.text) + it.workout).joinToString("\n") }.replace('\u00A0', ' ')
    }

    /** The last things the tools told the AI. */
    private fun results() = asked.last().getValue("messages").jsonArray.map { it.jsonObject }.filter { it["role"]?.jsonPrimitive?.content == "tool" }.map { it.getValue("content").jsonPrimitive.content }

    private val fifty = "ajustar_tempo" to """{"treino":"seg","minutos":50,"porque":"O essencial de peito e ombro, pra caber em 50 minutos.","exercicios":[
        {"id":"bench-press","quanto":4,"descanso_s":0},{"id":"incline-bench-press","quanto":3,"descanso_s":0},{"id":"ohp","quanto":3,"descanso_s":0},{"id":"lateral-raise","quanto":3,"descanso_s":0},
        {"id":"tricep-pushdown","quanto":3,"descanso_s":0},{"id":"overhead-tricep-extension","quanto":3,"descanso_s":0},{"id":"cable-crunch","quanto":2,"descanso_s":0},{"id":"stationary-bike","quanto":0,"descanso_s":0}]}"""

    private fun remove(id: String, on: String = "seg", scope: String = "treino") = "tirar_exercicios" to """{"treino":"$on","exercicios":["$id"],"vale":"$scope","porque":"Só peito, ombro e tríceps."}"""

    // --- What he sent pictures of ---

    /** The very first message is enough, and everything after it finds the workout already changed. */
    @Test
    fun fiftyMinutesIsAllItTakes() = talk("fifty") {
        assertEquals(61, today.minutes)
        // The AI that asked instead of doing gets told to do it.
        chats("pergunta", "Você quer um treino mais curto ou pode ir em outro horário?")
        calls(fifty)
        writes("O principal de peito e ombro ficou inteiro. Tirei o cardio.")
        val answer = say("Mano hoje eu só tenho 50 minutos")
        assertTrue("${today.minutes}", today.minutes in 45..50)
        assertFalse("stationary-bike" in today.ids)
        assertEquals(listOf(70.0, 56.0, 40.0), today.items.take(3).map { it.kg })
        assertEquals("O essencial de peito e ombro, pra caber em 50 minutos.", today.why)
        assertTrue(answer, "Hoje ficou com uns ${today.minutes} minutos:" in answer)
        assertTrue(answer, "Supino reto com barra, 4 × 5 com 70 kg" in answer)
        assertTrue(answer, answer.endsWith("O principal de peito e ombro ficou inteiro."))
        assertFalse(answer, "?" in answer)
        // The rest of the plan is as it was.
        assertEquals(before.weeks[0].workouts.drop(1), month.weeks[0].workouts.drop(1))
        assertEquals(before.weeks.drop(1), month.weeks.drop(1))
        // It is what the app opens with next time, too.
        assertEquals(month, AthleteStore(context, "ana").book.months.first())

        calls("mostrar_treino" to """{"treino":"seg"}""")
        val now = say("Já alterou?")
        assertTrue(now, now.startsWith("Hoje está assim, com uns ${today.minutes} minutos:"))
        assertEquals(today.items.size + 1, now.lines().size)
    }

    @Test
    fun theWholeConversationOfThePictures() = talk("pictures") {
        // What the old coach said is still on the phone, lies and all.
        listOf(
            Speaker.Athlete to "Mano hoje eu só tenho 50 minutos", Speaker.Coach to "Beleza, só 50 minutos hoje. Você quer um treino mais curto ou pode ir em outro horário?",
            Speaker.Athlete to "Mais curto", Speaker.Coach to "Beleza, entendi. Mais curto hoje, pra caber nos 50 minutos.",
        ).forEach { (who, text) -> store.coachHistory = store.coachHistory.add(Line(who, text)) }
        calls(remove("cardio"))
        writes("")
        val cardio = say("Pode tirar o cardio")
        assertEquals("Tirei Bicicleta ergométrica. Hoje ficou com uns ${today.minutes} minutos:", cardio.lines().first())

        // On the floor there is none today. The one there is goes, and nobody is asked which.
        chats("pergunta", "O abdominal de hoje é no cabo, não no chão. Você quer tirar o do cabo de hoje ou o invertido de quinta?")
        calls(remove("cable-crunch"))
        writes("Sobrou só o que importa hoje.")
        val abs = say("Da pra tirar o abdominal no chão também")
        assertFalse("cable-crunch" in today.ids)
        assertTrue("reverse-crunches" in workout(3).ids)
        assertTrue(abs, abs.startsWith("Tirei Abdominal no cabo. Hoje ficou com uns 46 minutos:"))
        assertFalse(abs, "\nAbdominal" in abs)
        assertEquals(46, today.minutes)

        calls("mostrar_treino" to """{"treino":"seg"}""")
        val how = say("Como ficou o treino agora")
        assertEquals(listOf("Hoje está assim, com uns 46 minutos:", "Supino reto com barra, 4 × 5 com 70 kg", "Supino inclinado com barra, 3 × 5 com 56 kg", "Desenvolvimento com barra, 3 × 5 com 40 kg",
            "Elevação lateral, 3 × 10 com 8 kg", "Tríceps no cabo, 3 × 10 com 30 kg", "Tríceps francês, 3 × 10 com 12 kg"), how.lines())
        // The whole talk goes along, for "pode tirar" to mean something.
        assertTrue(asked.last().toString().contains("abdominal no chão também"))
    }

    /** "Entendido, só hoje sem o abdominal no cabo", with the abdominal still there. */
    @Test
    fun sayingItIsNotDoingIt() = talk("claims") {
        store.coachHistory = store.coachHistory.add(Line(Speaker.Athlete, "Pode tirar o do cabo")).add(Line(Speaker.Coach, "Entendido, só hoje sem o abdominal no cabo."))
        chats("conversa", "Já tirei, o treino está sem o abdominal no cabo.")
        calls(remove("cable-crunch"))
        writes("Foi mal, agora saiu de verdade.")
        val answer = say("Cara, tu é imbecil, mano. Tu não tirou o bagulho ainda, velho.")
        assertFalse("cable-crunch" in today.ids)
        assertTrue(answer, answer.startsWith("Tirei Abdominal no cabo."))
        assertTrue(results().first().startsWith("NADA MUDOU"))
    }

    @Test
    fun anAiThatOnlyTalksNeverGetsToSayThatItChanged() = talk("stubborn") {
        repeat(2) { chats("conversa", "Entendido, só hoje sem o abdominal no cabo.") }
        val answer = say("Tira o abdominal")
        assertTrue(answer, answer.startsWith("Não mudei nada no treino."))
        assertEquals(before, month)

        repeat(2) { chats("conversa", "Beleza, entendi. Mais curto hoje, pra caber nos 50 minutos.") }
        assertTrue(say("Mais curto").startsWith("Não mudei nada no treino."))
        repeat(2) { chats("nao_da", "Vou ajustar isso pra você.") }
        assertTrue(say("Arruma aí").startsWith("Não mudei nada no treino."))
        assertEquals(before, month)
    }

    // --- Everything else somebody asks a trainer for ---

    @Test
    fun manyThingsInOneMessage() = talk("many") {
        calls(
            remove("cardio"),
            "mudar_exercicios" to """{"treino":"seg","vale":"treino","porque":"Mais uma no supino.","exercicios":[{"id":"bench-press","series":5,"repeticoes":-1,"carga_kg":-1,"descanso_s":-1}]}""",
            "mover_treinos" to """{"movimentos":[{"treino":"ter","para":"qua"}]}""",
        )
        writes("No supino, segura a última com calma.")
        val answer = say("Tira o cardio, bota mais uma série de supino e passa o de amanhã pra quarta")
        assertEquals(5, today.items.first().sets)
        assertFalse("stationary-bike" in today.ids)
        assertEquals(listOf(0, 2, 3, 4), month.weeks[0].workouts.map { it.day })
        listOf("Costas e bíceps passou de terça para quarta.", "Tirei Bicicleta ergométrica", "Supino reto com barra: 4 → 5 séries", "uns ${today.minutes} minutos").forEach { assertTrue("$it in $answer", it in answer) }

        // All of it was one message, so it all goes back at once.
        calls("desfazer" to "{}")
        writes("Tudo certo.")
        val back = say("Volta como estava")
        assertTrue(back, back.startsWith("Voltei o plano para como estava antes. Hoje ficou com uns 61 minutos:"))
        assertEquals(before, month)
    }

    @Test
    fun aTradeBringsTheRightLoadAndLastsAsLongAsItWasAskedTo() = talk("trade") {
        fun trade(into: String, kg: Double, scope: String) = "trocar_exercicio" to
            """{"treino":"seg","sai":"bench-press","entra":"$into","series":4,"repeticoes":5,"carga_kg":$kg,"carga_leve_kg":${kg - 4},"descanso_s":120,"vale":"$scope","porque":"Com halter, o ombro trabalha mais solto."}"""
        // The weight of a bar in each hand is a mistake it gets to put right.
        calls(trade("db-bench-press", 70.0, "treino"))
        calls(trade("db-bench-press", 26.0, "plano"))
        writes("Desce os halteres até a linha do peito.")
        val answer = say("Não quero mais supino com barra, bota com halter")
        assertEquals("db-bench-press", today.items.first().id)
        assertEquals(listOf(26.0, 27.0, 27.0, 28.0), (0..3).map { workout(0, it).items.first().kg })
        assertTrue(answer, answer.startsWith("Troquei Supino reto com barra por Supino reto com halteres, 4 × 5 com 26 kg. O mesmo em mais 3 treinos do plano, com a carga de cada um. Hoje ficou"))
        assertTrue(asked[1].toString().contains("NÃO MUDOU. db-bench-press: 70kg num halter só é demais"))
    }

    @Test
    fun moreOrderAndAnotherLoad() = talk("details") {
        calls("incluir_exercicio" to """{"treino":"ter","entra":"crunches","depois_de":"fim","series":3,"repeticoes":15,"carga_kg":0,"carga_leve_kg":0,"descanso_s":45,"vale":"treino","porque":"Abdômen pra fechar."}""")
        writes("Sobe devagar.")
        val added = say("Bota um abdominal amanhã")
        assertEquals(listOf("hammer-curl", "crunches", "stationary-bike"), workout(1).ids.takeLast(3))
        assertTrue(added, added.startsWith("Incluí Abdominal curto, 3 × 15. Terça ficou com uns ${workout(1).minutes} minutos:"))

        calls("mudar_ordem" to """{"treino":"seg","exercicios":["ohp","bench-press"]}""")
        writes("Ombro descansado rende mais.")
        assertTrue(say("Quero começar pelo ombro").startsWith("Mudei a ordem dos exercícios."))
        assertEquals(listOf("ohp", "bench-press", "incline-bench-press"), today.ids.take(3))

        calls("mudar_exercicios" to """{"treino":"seg","vale":"treino","porque":"Mais leve, com a barra controlada.","exercicios":[{"id":"bench-press","series":-1,"repeticoes":8,"carga_kg":64,"descanso_s":120}]}""")
        writes("")
        val load = say("O supino tá pesado, prefiro mais repetição")
        assertTrue(load, load.startsWith("Supino reto com barra: 5 → 8 repetições, 70 kg → 64 kg, descanso 2:30 → 2:00."))
        val item = today.items.single { it.id == "bench-press" }
        assertEquals("Mais leve, com a barra controlada.", item.why)
        assertTrue(item.lightKg < item.kg)
        // Next week was not asked about.
        assertEquals(72.0, workout(0, 1).items.first().kg, 0.0)
    }

    @Test
    fun aWorkoutThatWasNotThere() = talk("build") {
        fun one(id: String, reps: Int, kg: Int) = """{"id":"$id","series":3,"repeticoes":$reps,"carga_kg":$kg,"carga_leve_kg":0,"descanso_s":60,"essencial":${id == "bicep-curl"}}"""
        calls("montar_treino" to """{"dia":"sab","titulo":"Só braço","porque":"Bíceps e tríceps, sem pressa.","exercicios":[${one("bicep-curl", 10, 10)},${one("bench-dips", 12, 0)},${one("hammer-curl", 10, 10)}]}""")
        writes("Capricha na descida.")
        val answer = say("Quero treinar braço no sábado também")
        assertTrue(answer, answer.startsWith("Montei Só braço para sábado. Sábado ficou com uns"))
        assertEquals(listOf("bicep-curl", "bench-dips", "hammer-curl"), workout(5).ids)

        calls("pular_treino" to """{"treino":"sex"}""")
        writes("")
        assertEquals("Tirei o treino de Peito e costas, sexta.", say("Sexta não vou, pode tirar"))
        assertEquals(listOf(0, 1, 3, 5), month.weeks[0].workouts.map { it.day })
    }

    @Test
    fun tradingDaysTakesBothMoves() = talk("days") {
        calls("mover_treinos" to """{"movimentos":[{"treino":"qui","para":"seg"}]}""")
        calls("mover_treinos" to """{"movimentos":[{"treino":"qui","para":"seg"},{"treino":"seg","para":"qui"}]}""")
        writes("")
        val answer = say("Hoje quero treinar perna")
        assertEquals("Pernas e abdômen", today.title)
        assertEquals("Peito, ombros e tríceps", workout(3).title)
        assertTrue(answer, "Pernas e abdômen passou de quinta para hoje." in answer)
        assertTrue(asked[1].toString().contains("manda os dois movimentos juntos"))
    }

    @Test
    fun whatLastsGoesToTheProfileAndToTheRestOfThePlan() = talk("lasting") {
        calls(
            "guardar_gosto" to """{"gosta":["Abdômen"],"nao_gosta":["Cardio"]}""",
            remove("cardio", scope = "plano"),
        )
        writes("Se um dia quiser, uma caminhada leve já ajuda.")
        val answer = say("Não quero mais cardio, prefiro abdominal")
        assertEquals(listOf("Cardio"), store.profile[Fields.Hates])
        assertEquals(listOf("Abdômen", "Supino"), store.profile[Fields.Loves])
        assertTrue(month.weeks.flatMap { it.workouts }.none { one -> one.items.any { catalog[it.id]!!.cardio } })
        assertTrue(answer, answer.startsWith("Guardei no perfil. Você prefere Abdômen. Você quer evitar Cardio."))
        assertTrue(answer, "Tirei Bicicleta ergométrica em 12 treinos." in answer)

        calls("mudar_rotina" to """{"minutos":45,"vezes":0,"dias":[],"series":"igual","carga":"pesada","prioridade":[]}""")
        writes("")
        assertEquals("Guardei no perfil. Tempo por treino: 45 minutos. Carga que prefere: Pesada.", say("Agora só vou ter 45 minutos por treino, e prefiro pegar pesado"))
        assertEquals(45.0, store.profile[Fields.Minutes])
    }

    @Test
    fun painLeavesTheWorkoutsAtOnce() = talk("pain") {
        calls("anotar_dor" to """{"lugar":"Joelho","quando":"no_treino"}""")
        writes("Se inchar ou doer pra andar, mostra pra um médico.")
        val answer = say("Meu joelho tá doendo quando agacho")
        assertEquals(listOf("Joelho, dói no treino"), store.profile[Fields.Injuries])
        assertTrue(month.weeks.all { week -> week.workouts.flatMap { it.ids }.none { it == "squat" || it == "leg-press" || it == "leg-extension" } })
        assertTrue(answer, "Dor: joelho" in answer)

        // Nobody brings it back by asking, and it hears why.
        calls("incluir_exercicio" to """{"treino":"qui","entra":"squat","depois_de":"inicio","series":4,"repeticoes":6,"carga_kg":60,"carga_leve_kg":50,"descanso_s":120,"vale":"treino","porque":"Agachamento de volta."}""")
        chats("nao_da", "O agachamento fica de fora enquanto o joelho estiver anotado no perfil.")
        val no = say("Bota o agachamento de volta na quinta")
        assertEquals("Não mudei nada no treino. O agachamento fica de fora enquanto o joelho estiver anotado no perfil.", no)
        assertFalse("squat" in workout(3).ids)
        assertTrue(results().last().contains("força o lugar que dói"))
    }

    @Test
    fun lyingAboutPartOfItDoesNotGetThrough() = talk("part") {
        calls(remove("cable-crunch"), "tirar_exercicios" to """{"treino":"seg","exercicios":["squat"],"vale":"treino","porque":"Sem agachamento."}""")
        writes("Tirei o abdominal e o agachamento. Bebe água no caminho.")
        val answer = say("Tira o abdominal e o agachamento de hoje")
        assertFalse(answer, "agachamento" in answer.lowercase())
        assertTrue(answer, answer.endsWith("Bebe água no caminho."))
        assertTrue(results().last().contains("não está em"))
    }

    // --- When it cannot be done ---

    @Test
    fun anOldServerIsSaidPlainly() = talk("") {
        oldServer = true
        calls(remove("cable-crunch"))
        assertEquals(WeekTools.OLD_SERVER, say("Tira o abdominal"))
        assertEquals(before, month)
    }

    @Test
    fun aLostLineNeverSoundsLikeAChange() = talk("") {
        broken = true
        calls(remove("cable-crunch"))
        assertTrue(say("Tira o abdominal").startsWith("Perdi a conexão no meio"))
        assertEquals(before, month)
    }

    @Test
    fun withoutAPlanThereIsNothingToChange() = talk("") {
        store.book = Book(agreed = true)
        chats("nao_da", "Ainda não tem um plano para mexer. Dá pra montar na aba Treino.")
        assertEquals("Ainda não tem um plano para mexer. Dá pra montar na aba Treino.", say("Tira o abdominal"))
        val names = asked.last().getValue("tools").jsonArray.map { it.jsonObject.getValue("function").jsonObject.getValue("name").jsonPrimitive.content }
        assertEquals(listOf("guardar_gosto", "mudar_rotina", "anotar_dor", "alerta", "so_conversar"), names)
    }

    @Test
    fun aQuestionIsJustAnswered() = talk("") {
        chats("duvida", "O supino vem primeiro porque é onde você faz mais força.")
        assertEquals("O supino vem primeiro porque é onde você faz mais força.", say("Por que o supino é o primeiro?"))
        assertEquals("required", asked.single().getValue("tool_choice").jsonPrimitive.content)
        assertFalse(asked.single().toString().contains(store.profile.id + "\""))
    }

    @Test
    fun urgentSignsStopAllChanges() = talk("") {
        assertEquals(Alarm.ADVICE, say("dor no peito"))
        assertTrue(asked.isEmpty())
        calls("alerta" to "{}", remove("bench-press"))
        assertEquals(Alarm.ADVICE, say("passei mal"))
        assertEquals(before, month)
    }

    /** It is the workout on the screen of the gym that changes, and the plan keeps what it had. */
    @Test
    fun theWorkoutGoingOnChangesToo() = talk("") {
        val week = month.weeks.first()
        store.going = Going(Session.of(today, week, day, 0))
        calls(remove("cable-crunch"), "mudar_exercicios" to """{"treino":"seg","vale":"treino","porque":"Leve.","exercicios":[{"id":"bench-press","series":3,"repeticoes":-1,"carga_kg":64,"descanso_s":-1}]}""")
        writes("Bora.")
        val answer = say("Tira o abdominal e deixa o supino mais leve")
        val session = store.going.session!!
        assertTrue(session.blocks.none { it.id == "cable-crunch" })
        assertEquals(3 to 64.0, session.blocks.first().run { sets to kg })
        assertTrue(answer, "Tirei Abdominal no cabo" in answer && "Faltam uns" in answer)
        assertEquals(before, month)
        calls("desfazer" to "{}")
        writes("")
        say("Volta")
        assertEquals(today.ids, store.going.session!!.blocks.map { it.id })
    }

    // --- The check-in ---

    @Test
    fun missedWorkoutsAreAskedAboutOnceAndNotDuringAWorkout() {
        val history = CoachHistory()
        val book = Sample.book().copy(logs = emptyList())
        val missed = Sample.book(Sample.Day.minusDays(1))
        assertEquals(history, history.checkIn(Sample.book(), Sample.Day, null))
        assertEquals(history, history.checkIn(missed, Sample.Day, "w2-1"))
        val asked = history.checkIn(book, Sample.Day, null)
        assertTrue(asked.lines.single().text.contains("Costas e bíceps"))
        assertEquals(asked, asked.checkIn(book, Sample.Day, null))
        assertTrue(history.checkIn(book, Sample.Day.minusDays(2), null).lines.single().text.contains("Peito e tríceps leve"))
        store.coachHistory = asked
        assertEquals(asked, AthleteStore(context, "ana").coachHistory)
        assertEquals(history, AthleteStore(context, "bia").coachHistory)
        store.eraseEverything()
        assertEquals(history, AthleteStore(context, "ana").coachHistory)
    }

    @Test
    fun claimsAreToldFromQuestionsAndFromWhatDidNotHappen() {
        val there = listOf("Abdominal no cabo", "Supino reto com barra")
        listOf(
            "Tirei o abdominal.", "Entendido, só hoje sem o abdominal no cabo.", "Beleza, entendi. Mais curto hoje, pra caber nos 50 minutos.", "Vou trocar o supino.", "O cardio já foi removido.",
            "Sem o abdominal no cabo, o treino fica mais perto dos 50 minutos que você tem.", "Pronto, ajustei tudo.",
        ).forEach { assertTrue(it, Claims.untrue(it, there)) }
        listOf(
            "Quer que eu tire o abdominal?", "Não mudei nada.", "Ainda não tirei o cardio.", "O supino vem primeiro porque pede mais força.", "Pode treinar sem o cinto.", "Dá pra fazer sem o abdominal no cabo?",
        ).forEach { assertFalse(it, Claims.untrue(it, there)) }
        assertEquals("Bebe água.", Claims.without("Tirei o supino. Bebe água."))
    }
}

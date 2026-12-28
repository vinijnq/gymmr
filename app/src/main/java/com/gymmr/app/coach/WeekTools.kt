package com.gymmr.app.coach

import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.RepStyle
import com.gymmr.app.athlete.Volume
import com.gymmr.app.athlete.mergeInjuries
import com.gymmr.app.home.DayNames
import com.gymmr.app.home.Portuguese
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Changer
import com.gymmr.app.training.DoneSet
import com.gymmr.app.training.Edit
import com.gymmr.app.training.Exercise
import com.gymmr.app.training.Going
import com.gymmr.app.training.Item
import com.gymmr.app.training.Limits
import com.gymmr.app.training.Load
import com.gymmr.app.training.Month
import com.gymmr.app.training.OldServer
import com.gymmr.app.training.Outcome
import com.gymmr.app.training.Refused
import com.gymmr.app.training.Session
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.Turn
import com.gymmr.app.training.Workout
import com.gymmr.app.training.monday
import java.time.LocalDate
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Nothing else can be done about it now. @param text for the person, and it is all they hear. */
internal class Blocked(val text: String) : Exception(text)

/** What came of a call. @param text for the AI, with the workout as it is by then. */
internal class Result(val done: Boolean, val text: String)

/** A day the AI may talk about, by the [code] it has for it: "seg" this week and "proxima_seg" in the next. */
internal class Slot(val code: String, val date: LocalDate, val week: String, val place: Place?, val state: State) {
    enum class State { Free, Ahead, Active, Done, Missed }

    val open get() = state == State.Ahead || state == State.Active
}

/**
 * The hands of the coach between workouts: what it sees of the plan and everything it may do to it. The server does
 * it, and checks it, and the plan here is only ever the one that came back.
 */
internal class WeekTools(private val store: AthleteStore, private val trainer: Trainer, private val catalog: Catalog, private val day: LocalDate) {
    /** The same for the whole message, so that it is all taken back at once. */
    private val turn = UUID.randomUUID().toString()

    /** What went into the profile, in words for the person. */
    val kept = mutableListOf<String>()

    /** The workout that was asked to be seen, by its id. */
    var shown: String? = null
        private set

    /** Whether all this message did to the plan was to take back another. */
    var undone = false
        private set

    val session: Session? get() = store.going.session
    private val active get() = session?.workout

    /** The one there is something to change about, or null. */
    fun month(): Month? = store.book.takeIf { it.agreed }?.month(day)?.takeIf { month -> month.review == null && weeks(month).isNotEmpty() }

    private fun weeks(month: Month) = month.calendar.filter { LocalDate.parse(it.start) in monday(day)..monday(day).plusDays(7) }

    fun slots(): List<Slot> = month()?.let(::weeks).orEmpty().flatMap { week ->
        val start = LocalDate.parse(week.start)
        val next = start > monday(day)
        (0..6).map { index ->
            val date = start.plusDays(index.toLong())
            val workout = week.workouts.find { it.day == index }
            val state = when {
                workout == null -> Slot.State.Free
                workout.id == active -> Slot.State.Active
                store.book.logOf(workout, week) != null -> Slot.State.Done
                date < day -> Slot.State.Missed
                else -> Slot.State.Ahead
            }
            Slot((if (next) "proxima_" else "") + Codes[index], date, week.start, workout?.let { Place(week, it) }, state)
        }
    }

    /** The names of everything that is still ahead. */
    fun ahead(): List<String> = month()?.calendar.orEmpty().filter { it.start >= monday(day).toString() }
        .flatMap { week -> week.workouts.filter { LocalDate.parse(week.start).plusDays(it.day.toLong()) >= day && store.book.logOf(it, week) == null && it.id != active }.flatMap { it.items }.map { it.id } }
        .plus(session?.blocks?.filter { !it.finished }?.map { it.id }.orEmpty()).distinct().mapNotNull { catalog[it]?.name }

    // --- What it sees ---

    private val changer get() = Changer(catalog, store.gym, store.profile, store.book.logs)

    private fun limits(): Limits {
        val since = day.minusDays(PAIN_DAYS).toString()
        return catalog.limits(store.profile, store.book.logs.filter { it.day >= since }.flatMap { it.pains }.map { it.place }.distinct())
    }

    private fun allowed(): List<Exercise> = limits().let { limits -> catalog.exercises.filter { catalog.refusal(it, store.gym, limits) == null } }

    /** Everything there is to know right now, for the message after the rules. */
    fun state(): String = buildString {
        appendLine("HOJE: ${DayNames[day.dayOfWeek.value - 1].lowercase(Portuguese)}, $day.")
        val month = month()
        val slots = slots()
        if (month == null) {
            appendLine("PLANO: não tem nenhum plano ativo pra mudar. O plano se monta na aba Treino.")
        } else {
            val week = month.weekOf(day)
            appendLine("PLANO: \"${month.title}\", ${week?.let { if (it.number == 0) "semana de adaptação" else "semana ${it.number} de ${month.weeks.size}, foco: ${it.focus}" } ?: "começa em ${month.start}"}.")
            appendLine("\nTREINOS QUE DÁ PRA MUDAR:")
            val open = slots.filter { it.open }
            if (open.isEmpty()) appendLine("nenhum")
            open.forEach { appendLine(say(it)) }
            slots.filter { it.state == Slot.State.Done }.forEach { appendLine("[${it.code}] ${it.place!!.workout.title}: JÁ FEITO, não muda.") }
            slots.filter { it.state == Slot.State.Missed }.forEach { appendLine("[${it.code}] ${it.place!!.workout.title}: PASSOU SEM REGISTRO, uns ${it.place.workout.minutes} min. Dá pra mover pra hoje ou pra um dia livre.") }
            appendLine("DIAS LIVRES: ${slots.filter { it.state == Slot.State.Free && it.date >= day }.joinToString { it.code }.ifEmpty { "nenhum" }}")
        }
        val known = listOf(
            Fields.Minutes, Fields.TimesPerWeek, Fields.Days, Fields.Experience, Fields.HowMuch, Fields.HowHeavy, Fields.Priority, Fields.Loves, Fields.Hates,
            Fields.Injuries, Fields.Avoids, Fields.Surgeries, Fields.Clear, Fields.CoachTone,
        ).mapNotNull { field -> store.profile.say(field)?.let { "${field.label}: $it" } }
        appendLine("\nA PESSOA: ${known.joinToString("; ").ifEmpty { "nada anotado" }}")
        if (month != null) {
            appendLine("\nPODE ENTRAR (id: nome, músculo, como conta a carga, última vez):")
            allowed().forEach { one -> appendLine("${one.id}: ${one.name}, ${one.main.joinToString { it.label }}, ${meaning(one)}${last(one.id)}") }
        }
    }.trim()

    /** One workout as the AI reads it. */
    fun say(slot: Slot): String {
        val workout = slot.place!!.workout
        val going = session?.takeIf { slot.state == Slot.State.Active }
        val head = "[${slot.code}] ${slot.date.named(day)}, ${slot.date}: ${workout.title}, " +
            if (going != null) "ROLANDO AGORA, faltam uns ${changer.minutesLeft(going)} min" else "dá uns ${workout.minutes} min"
        val lines = going?.blocks?.filter { !it.finished }?.map { row(it.id, it.sets - it.done.size, it.reps, it.kg, it.rest, it.essential) } ?: workout.items.map { row(it.id, it.sets, it.reps, it.kg, it.rest, it.essential) }
        return "$head\n${lines.joinToString("\n") { "  - $it" }}"
    }

    private fun row(id: String, sets: Int, reps: Int, kg: Double, rest: Int, essential: Boolean): String {
        val one = catalog[id] ?: return id
        val set = one.seconds(reps) + rest
        val much = if (one.cardio) "$reps minutos de cardio" else "$sets séries de ${one.count(reps)}, ${one.say(kg)} (${meaning(one)}), descanso $rest s"
        return "$id: ${one.name}, $much. Leva ${((60 + sets * set) / 60.0).roundToInt()} min${if (one.cardio) "" else ", $set s por série"}${if (essential) ", essencial" else ""}${last(id)}"
    }

    private fun meaning(one: Exercise) = if (one.cardio) "cardio, em minutos, carga 0" else (when (one.load) {
        Load.Total -> "carga na barra, contando a barra"
        Load.Body -> "peso do corpo, carga 0"
        else -> "carga ${one.load.each}"
    }) + if (one.timed) ", conta em segundos" else ""

    private fun last(id: String) = store.book.last(id)?.let { sets: List<DoneSet> -> ". Última vez: ${sets.joinToString { "${it.reps}x${it.kg.formatted()} ${it.feel.label.lowercase()}" }}" }.orEmpty()

    // --- What it does ---

    /** @throws Blocked when no other try would go any better. */
    suspend fun run(call: ToolCall): Result {
        val given = try {
            Given(Json.parseToJsonElement(call.arguments).jsonObject)
        } catch (e: IllegalArgumentException) {
            return Result(false, "NÃO MUDOU. Os argumentos vieram cortados. Manda de novo, inteiros.")
        }
        return try {
            act(call.name, given)
        } catch (e: Wrong) {
            Result(false, "NÃO MUDOU. ${e.message}")
        }
    }

    private class Wrong(message: String) : Exception(message)

    private class Given(private val all: JsonObject) {
        fun text(name: String) = (all[name] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
        fun number(name: String) = (all[name] as? JsonPrimitive)?.doubleOrNull ?: -1.0
        fun whole(name: String) = number(name).roundToInt()
        fun yes(name: String) = (all[name] as? JsonPrimitive)?.booleanOrNull == true
        fun texts(name: String) = (all[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotEmpty() }
        fun each(name: String) = (all[name] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().map(::Given)
    }

    private fun slot(code: String, needs: Boolean = true): Slot {
        val slot = slots().find { it.code == code } ?: throw Wrong("Não existe o dia $code. Os que tem: ${slots().joinToString { it.code }}.")
        if (needs && slot.place == null) throw Wrong("$code é dia livre, sem treino. Pra criar um é montar_treino.")
        return slot
    }

    private suspend fun act(name: String, given: Given): Result {
        fun JsonObjectBuilder.dose(from: Given) {
            put("sets", from.whole("series"))
            put("reps", from.whole("repeticoes"))
            put("kg", from.number("carga_kg"))
            put("lightKg", from.number("carga_leve_kg").coerceIn(0.0, from.number("carga_kg").coerceAtLeast(0.0)))
            put("rest", from.whole("descanso_s"))
        }
        val scope = when (given.text("vale")) { "semana" -> "week"; "plano" -> "month"; else -> "day" }
        val why = given.text("porque")
        return when (name) {
            "ajustar_tempo" -> slot(given.text("treino")).let { slot ->
                val minutes = given.whole("minutos")
                val keep = given.each("exercicios").map { Triple(it.text("id"), it.whole("quanto"), it.whole("descanso_s").coerceAtLeast(0)) }
                on(slot, "day", { shorter(it, minutes, keep) }) {
                    put("do", "fit"); put("workout", slot.id); put("minutes", minutes); put("why", why)
                    putJsonArray("keep") { keep.forEach { (id, amount, rest) -> addJsonObject { put("id", id); put("amount", amount); put("rest", rest) } } }
                }
            }
            "tirar_exercicios" -> slot(given.text("treino")).let { slot ->
                val ids = given.texts("exercicios")
                on(slot, scope, { session -> all(session, session.blocks.filter { !it.finished && (it.id in ids || ("cardio" in ids && catalog[it.id]?.cardio == true)) }.map { it.id }, ids) { now, id -> drop(now, id) } }) {
                    put("do", "remove"); put("workout", slot.id); put("scope", scope); put("why", why)
                    putJsonArray("items") { ids.forEach { add(it) } }
                }
            }
            "trocar_exercicio" -> slot(given.text("treino")).let { slot ->
                on(slot, scope, { swap(it, given.text("sai"), given.text("entra"), given.whole("series"), given.whole("repeticoes"), given.number("carga_kg")) }) {
                    put("do", "swap"); put("workout", slot.id); put("out", given.text("sai")); put("in", given.text("entra")); dose(given); put("scope", scope); put("why", why)
                }
            }
            "incluir_exercicio" -> slot(given.text("treino")).let { slot ->
                val after = given.text("depois_de")
                on(slot, scope, { session ->
                    val at = if (after == "inicio") Turn.Now else if (after == session.current?.id) Turn.Next else Turn.Last
                    add(session, given.text("entra"), at, given.whole("series"), given.whole("repeticoes"), given.number("carga_kg"))
                }) {
                    put("do", "add"); put("workout", slot.id); put("item", given.text("entra")); put("after", when (after) { "inicio" -> "start"; "fim", "" -> "end"; else -> after })
                    dose(given); put("scope", scope); put("why", why)
                }
            }
            "mudar_exercicios" -> slot(given.text("treino")).let { slot ->
                val changes = given.each("exercicios")
                on(slot, scope, { session -> all(session, changes, emptyList()) { now, one -> adjusted(now, one) } }) {
                    put("do", "set"); put("workout", slot.id); put("scope", scope); put("why", why)
                    putJsonArray("changes") {
                        changes.forEach { one ->
                            addJsonObject {
                                put("id", one.text("id"))
                                one.whole("series").let { if (it > 0) put("sets", it) }
                                one.whole("repeticoes").let { if (it > 0) put("reps", it) }
                                one.number("carga_kg").let { if (it >= 0) put("kg", it) }
                                one.whole("descanso_s").let { if (it >= 0) put("rest", it) }
                            }
                        }
                    }
                }
            }
            "mudar_ordem" -> slot(given.text("treino")).let { slot ->
                on(slot, "day", null) { put("do", "order"); put("workout", slot.id); putJsonArray("items") { given.texts("exercicios").forEach { add(it) } } }
            }
            "mover_treinos" -> {
                val moves = given.each("movimentos").map { slot(it.text("treino")) to slot(it.text("para"), needs = false) }
                if (moves.isEmpty()) throw Wrong("Falta dizer que treino vai pra que dia.")
                edit {
                    put("do", "move")
                    putJsonArray("moves") { moves.forEach { (from, to) -> addJsonObject { put("workout", from.id); put("week", to.week); put("day", to.date.dayOfWeek.value - 1) } } }
                }
            }
            "pular_treino" -> slot(given.text("treino")).let { slot -> on(slot, "day", null) { put("do", "skip"); put("workout", slot.id) } }
            "montar_treino" -> slot(given.text("dia"), needs = false).let { slot ->
                on(slot, "day", null) {
                    put("do", "build"); put("week", slot.week); put("day", slot.date.dayOfWeek.value - 1); put("title", given.text("titulo")); put("why", why)
                    putJsonArray("items") { given.each("exercicios").forEach { one -> addJsonObject { put("id", one.text("id")); dose(one); put("essential", one.yes("essencial")) } } }
                }
            }
            "desfazer" -> {
                val session = session
                if (session?.canUndo == true) {
                    store.going = Going(session.undo())
                    Result(true, "FEITO. O treino que está rolando voltou como estava.\n${slots().find { it.state == Slot.State.Active }?.let(::say).orEmpty()}")
                } else edit(step = { put("do", "undo") })
            }
            "guardar_gosto" -> taste(given.texts("gosta"), given.texts("nao_gosta"))
            "mudar_rotina" -> routine(given)
            "anotar_dor" -> hurts(given.text("lugar"), given.text("quando"))
            "mostrar_treino" -> slot(given.text("treino")).let { slot ->
                shown = slot.id
                Result(false, "O app já mostra a lista pra ela, do jeito que está no plano.\n${say(slot)}")
            }
            else -> Result(false, "NÃO MUDOU. Essa ferramenta não existe.")
        }
    }

    private val Slot.id get() = place!!.workout.id

    /** The workout going on changes here, and all the others at the server. */
    private suspend fun on(slot: Slot, scope: String, here: (Changer.(Session) -> Outcome)?, there: JsonObjectBuilder.() -> Unit): Result {
        if (slot.state != Slot.State.Active) return edit(step = there)
        here ?: throw Wrong("Esse treino está rolando agora. Dá pra tirar, trocar, incluir, mudar séries, carga e tempo, mas isso não.")
        val before = session!!
        val outcome = changer.here(before)
        if (outcome.changed) store.going = Going(outcome.session)
        val now = if (outcome.changed) "FEITO. ${outcome.text}\n${slots().find { it.state == Slot.State.Active }?.let(::say).orEmpty()}" else "NÃO MUDOU no treino que está rolando. ${outcome.text}"
        if (scope == "day") return Result(outcome.changed, now)
        val rest = edit(step = there)
        return Result(outcome.changed || rest.done, "$now\nNOS OUTROS TREINOS: ${rest.text}")
    }

    private fun <T> Changer.all(session: Session, each: List<T>, asked: List<String>, change: Changer.(Session, T) -> Outcome): Outcome {
        if (each.isEmpty()) return Outcome(session, false, "${asked.joinToString()} não está no que falta do treino.")
        val outcomes = mutableListOf<Outcome>()
        val after = each.fold(session) { now, one -> change(now, one).also { outcomes += it }.session }
        return Outcome(after, outcomes.any { it.changed }, outcomes.joinToString(". ") { it.text })
    }

    private fun Changer.adjusted(session: Session, given: Given): Outcome {
        val id = given.text("id")
        val block = session.find(id) ?: return Outcome(session, false, "$id não está no que falta do treino.")
        val steps = listOfNotNull<Changer.(Session) -> Outcome>(
            given.whole("series").takeIf { it > 0 && it != block.sets - block.done.size }?.let { sets -> { sets(it, id, sets + block.done.size) } },
            given.whole("repeticoes").takeIf { it > 0 && it != block.reps }?.let { reps -> { reps(it, id, reps) } },
            given.number("carga_kg").takeIf { it >= 0 && it != block.kg }?.let { kg -> { load(it, id, kg) } },
            given.whole("descanso_s").takeIf { it > 0 && it != session.current?.rest }?.let { rest -> { rest(it, rest) } },
        )
        return if (steps.isEmpty()) Outcome(session, false, "Já está assim.") else all(session, steps, emptyList()) { now, step -> step(now) }
    }

    private fun Changer.shorter(session: Session, minutes: Int, keep: List<Triple<String, Int, Int>>): Outcome {
        if (minutesLeft(session) <= minutes) return Outcome(session, false, "Já cabe: faltam uns ${minutesLeft(session)} minutos.")
        val rest = keep.map { it.third }.filter { it >= 20 }.minOrNull() ?: Int.MAX_VALUE
        val most = keep.associate { (id, amount, _) -> id to if (amount == 0 || catalog[id]?.cardio == true) amount else amount + (session.find(id)?.done?.size ?: 0) }
        val outcome = shorten(session, most, rest)
        val left = minutesLeft(outcome.session)
        return if (outcome.changed && left > minutes) Outcome(session, false, "Assim ainda faltam $left minutos, e ela tem $minutes. Corta mais, do menos importante.") else outcome
    }

    /** One step at the server, and what came of it. */
    private suspend fun edit(again: Boolean = true, step: JsonObjectBuilder.() -> Unit): Result {
        val before = month() ?: throw Blocked(NO_PLAN)
        if (trainer.making != null) throw Blocked("O plano ainda está sendo montado. Me chama de novo quando ele ficar pronto.")
        val after = try {
            trainer.edit(Edit(before.id, turn, buildJsonObject(step), active))
        } catch (e: OldServer) {
            throw Blocked(OLD_SERVER)
        } catch (e: Refused) {
            when (e.why) {
                "refused" -> return Result(false, "NÃO MUDOU. ${e.say}")
                "stale_week" -> {
                    // The plan is another one at the server. Whatever it is, it is worth one more try.
                    trainer.sync()
                    if (again) return edit(again = false, step = step)
                    return Result(false, "NÃO MUDOU. O plano mudou no servidor agora há pouco. Está assim:\n${slots().filter { it.open }.joinToString("\n", transform = ::say)}")
                }
                "needs_doctor" -> throw Blocked("Antes de mexer no treino, você precisa de liberação médica. Quando tiver, marque no seu perfil.")
                "making" -> throw Blocked("O plano ainda está sendo montado. Me chama de novo quando ele ficar pronto.")
                "no_gym", "no_profile" -> throw Blocked("Falta registrar a academia, com os aparelhos que ela tem. Depois disso eu mexo no treino.")
                else -> throw Blocked("Não consegui mexer no plano agora. Nada mudou.")
            }
        }
        val receipt = Receipt.of(before, after, day, catalog) ?: return Result(false, "NÃO MUDOU. Isso deixa o plano igual.")
        // Every workout of these two weeks that is different, so that the next step starts from what there is.
        val old = before.calendar.flatMap { it.workouts }.associateBy { it.id }
        val now = slots().filter { it.open && it.place!!.workout != old[it.id] }
        undone = JsonPrimitive("undo") == buildJsonObject(step)["do"]
        return Result(true, "FEITO. ${receipt.text.removeSuffix(":")}.\nAGORA ESTÁ ASSIM:\n${now.joinToString("\n", transform = ::say).ifEmpty { "Dias livres: ${slots().filter { it.state == Slot.State.Free && it.date >= day }.joinToString { it.code }}" }}")
    }

    // --- What lasts ---

    private fun save(profile: Profile, words: List<String>, more: String): Result {
        if (profile == store.profile) return Result(false, "Já estava guardado assim.")
        store.profile = profile
        kept += words
        return Result(true, "GUARDADO no perfil: ${words.joinToString(" ")} $more")
    }

    private fun taste(likes: List<String>, dislikes: List<String>): Result {
        if ((likes + dislikes).any { it.length > 60 } || likes.size + dislikes.size > 10) throw Wrong("Só nomes curtos de exercício ou de músculo, até dez.")
        fun String.key() = when (val word = plain().trim()) {
            "abdominais", "abdominal", "abs" -> "abdomen"
            "aerobico" -> "cardio"
            else -> word
        }
        fun update(old: List<String>, add: List<String>, remove: List<String>) =
            (add + old).distinctBy { it.key() }.filterNot { item -> remove.any { it.key() == item.key() } }.take(100)
        val profile = store.profile
        val loved = profile[Fields.Loves].orEmpty()
        val hated = profile[Fields.Hates].orEmpty()
        val loves = update(loved, likes, dislikes)
        val hates = update(hated, dislikes, likes)
        var next = profile
        if (loves != loved) next = next.with(Fields.Loves, loves)
        if (hates != hated) next = next.with(Fields.Hates, hates)
        val words = listOfNotNull(
            (loves - loved.toSet()).takeIf { it.isNotEmpty() }?.let { "Você prefere ${it.joinToString()}." },
            (hates - hated.toSet()).takeIf { it.isNotEmpty() }?.let { "Você quer evitar ${it.joinToString()}." },
        )
        return save(next, words.ifEmpty { listOf("Atualizei seus gostos.") }, "Isso vale pros próximos planos. Os treinos que já estão no plano não mudaram: se ela quer já, usa as ferramentas do treino com vale plano.")
    }

    private fun routine(given: Given): Result {
        val profile = store.profile
        var next = profile
        val words = mutableListOf<String>()
        fun <T : Any> put(field: com.gymmr.app.athlete.Field<T>, value: T) {
            if (profile[field] == value) return
            next = next.with(field, value)
            words += "${field.label}: ${next.say(field)}."
        }
        val minutes = given.whole("minutos")
        if (minutes > 0) if (minutes in 15..180) put(Fields.Minutes, minutes.toDouble()) else throw Wrong("O tempo de treino vai de 15 a 180 minutos.")
        val times = given.whole("vezes")
        if (times > 0) if (times in 1..7) put(Fields.TimesPerWeek, times.toDouble()) else throw Wrong("São de 1 a 7 treinos por semana.")
        val days = given.texts("dias").map { Codes.indexOf(it) }.filter { it >= 0 }.toSet()
        if (days.isNotEmpty()) {
            put(Fields.Days, List(7) { if (it in days) Availability.Yes else Availability.No })
            if ((next[Fields.TimesPerWeek] ?: 0.0) > days.size) put(Fields.TimesPerWeek, days.size.toDouble())
        }
        Volumes[given.text("series")]?.let { put(Fields.HowMuch, it) }
        Styles[given.text("carga")]?.let { put(Fields.HowHeavy, it) }
        val focus = given.texts("prioridade").mapNotNull { name -> Muscle.entries.find { it.label == name } }.distinct().take(5)
        if (focus.isNotEmpty()) put(Fields.Priority, focus)
        return save(next, words, "Vale do próximo ajuste em diante, que é domingo à noite. Os treinos que já estão no plano não mudaram: se ela quer já, usa ajustar_tempo, mover_treinos ou mudar_exercicios agora.")
    }

    /** What hurts leaves the workouts right away, and stays in the profile until the person takes it out. */
    private suspend fun hurts(place: String, whenever: String): Result {
        if (com.gymmr.app.training.Place.entries.none { it.label == place }) throw Wrong("$place não está na lista de lugares.")
        val detail = Pains[whenever] ?: Pains.values.first()
        val old = store.profile[Fields.Injuries].orEmpty()
        val new = mergeInjuries(old, listOf("$place, $detail"))
        val said = if (new == old) Result(false, "Essa dor já estava anotada.") else save(store.profile.with(Fields.Injuries, new), listOf("Dor: ${place.lowercase(Portuguese)}, $detail."), "")
        val going = session?.let { before ->
            val outcome = changer.hurts(before, place)
            if (outcome.changed) store.going = Going(outcome.session)
            " No treino que está rolando: ${outcome.text}."
        }.orEmpty()
        if (month() == null) return Result(said.done, said.text + going)
        val plan = edit { put("do", "protect") }
        val limits = limits()
        val stuck = slots().filter { slot -> slot.state == Slot.State.Ahead && slot.place!!.workout.items.any { item -> catalog[item.id]?.let { limits.refusal(it) } != null } }
        return Result(said.done || plan.done, "${said.text}$going\n" + (if (plan.done) plan.text else "Nada do que vem no plano força esse lugar.") +
            if (stuck.isEmpty()) "" else "\nSÓ TEM EXERCÍCIO QUE FORÇA AÍ em ${stuck.joinToString { it.code }}: refaz com montar_treino, sem forçar.")
    }

    // --- How it asks for it ---

    fun tools(): JsonArray = buildJsonArray {
        val slots = slots()
        val workouts = slots.filter { it.open }.map { it.code }
        val movable = slots.filter { it.open || it.state == Slot.State.Missed }.map { it.code }
        val days = slots.filter { it.date >= day }.map { it.code }
        val present = slots.filter { it.open }.flatMap { slot -> slot.place!!.workout.items.map(Item::id) + if (slot.state == Slot.State.Active) session!!.blocks.map { it.id } else emptyList() }.distinct()
        val allowed = allowed().map { it.id }
        val integer = type("integer")
        val number = type("number")
        val which = "treino" to oneOf(workouts, "O dia do treino. \"Hoje\" é o código de hoje")
        val reach = "vale" to oneOf(listOf("treino", "semana", "plano"), "treino: só esse dia. semana: os que faltam nesta semana. plano: todos até o fim do plano")
        val reason = "porque" to type("string", "Uma frase curta pra ela, que aparece no treino: o motivo da mudança")
        val dose = arrayOf(
            "series" to type("integer", "De 1 a 8. No cardio, 1"), "repeticoes" to type("integer", "Repetições, ou segundos no que conta em segundos, ou minutos no cardio"),
            "carga_kg" to type("number", "A carga certa pra este exercício. 0 no peso do corpo e no cardio"), "carga_leve_kg" to type("number", "De 10 a 20% abaixo, pra um dia ruim. 0 se não tem carga"),
            "descanso_s" to type("integer", "De 20 a 300. No cardio, 0"),
        )
        if (workouts.isNotEmpty()) {
            tool(
                "ajustar_tempo", "Faz um treino caber no tempo que ela tem. É a ferramenta de \"só tenho 50 minutos\", \"tô com pressa\", \"quero mais curto\". Você diz a importância e quanto fica de cada um, e o app faz a conta e acerta a sobra pra dar certo no tempo.",
                which, "minutos" to type("integer", "O tempo que ela tem"),
                "exercicios" to list("TODOS os exercícios do treino, o mais importante primeiro. Quando não couber, o app corta de baixo pra cima", shape(
                    "id" to oneOf(present), "quanto" to type("integer", "Séries que ficam, ou minutos se for cardio. 0 tira"), "descanso_s" to type("integer", "O descanso dele. 0 deixa como está"),
                )), reason,
            )
            tool("tirar_exercicios", "Tira um ou mais exercícios. O resto do treino fica igual.", which, "exercicios" to list("Os que saem. \"cardio\" vale por qualquer cardio", oneOf(present + "cardio")), reach, reason)
            if (allowed.isNotEmpty()) {
                tool("trocar_exercicio", "Tira um exercício e põe outro no mesmo lugar, com a carga certa pra ele.", which, "sai" to oneOf(present), "entra" to oneOf(allowed), *dose, reach, reason)
                tool("incluir_exercicio", "Põe um exercício a mais, sem tirar nenhum.", which, "entra" to oneOf(allowed), "depois_de" to oneOf(listOf("inicio", "fim") + present, "fim é o último da musculação, antes do cardio"), *dose, reach, reason)
            }
            tool(
                "mudar_exercicios", "Muda séries, repetições, carga ou descanso do que já está no treino. Vários de uma vez.", which,
                "exercicios" to list("Só os que mudam", shape(
                    "id" to oneOf(present), "series" to type("integer", "O total novo. -1 deixa como está"), "repeticoes" to type("integer", "O número novo, ou minutos no cardio. -1 deixa como está"),
                    "carga_kg" to type("number", "O peso novo inteiro, e não a diferença. -1 deixa como está"), "descanso_s" to type("integer", "-1 deixa como está"),
                )), reach, reason,
            )
            tool("mudar_ordem", "Muda a ordem dos exercícios de um treino.", which, "exercicios" to list("Os ids na ordem nova. O que faltar fica no fim, na ordem de antes", oneOf(present)))
        }
        if (movable.isNotEmpty()) {
            tool("mover_treinos", "Muda treinos de dia. Pra trocar dois de lugar, vão os dois movimentos na mesma chamada.", "movimentos" to list("Cada treino que muda", shape("treino" to oneOf(movable), "para" to oneOf(days, "O dia novo, de hoje em diante"))))
            tool("pular_treino", "Tira um treino inteiro da semana. Só quando ela não vai fazer e não quer passar pra outro dia.", "treino" to oneOf(movable))
        }
        if (days.isNotEmpty() && allowed.isNotEmpty()) {
            tool(
                "montar_treino", "Monta um treino inteiro num dia. Num dia livre cria um treino novo, e num dia com treino troca tudo. É pra \"hoje quero treinar perna\", \"faz um só de braço\", \"quero treinar sábado também\", \"tô em casa, sem aparelho\".",
                "dia" to oneOf(days), "titulo" to type("string", "Os músculos, como \"Costas e bíceps\""), reason,
                "exercicios" to list("Na ordem de fazer, com o cardio no fim", shape("id" to oneOf(allowed), *dose, "essencial" to type("boolean", "true nos 2 ou 3 mais importantes"))),
            )
            tool("desfazer", "Volta o plano pra como estava antes da última mudança que você fez na conversa.")
        }
        tool("guardar_gosto", "Guarda pra sempre o que ela gosta e não gosta de fazer. Só quando ela fala no geral, nunca por causa de hoje.", "gosta" to list("Nomes curtos, ou []", type("string")), "nao_gosta" to list("Nomes curtos, ou []", type("string")))
        tool(
            "mudar_rotina", "Guarda pra sempre como ela treina: tempo, dias, vezes e jeito. Só quando ela diz que é daqui pra frente.",
            "minutos" to type("integer", "Tempo de cada treino. 0 não muda"), "vezes" to type("integer", "Treinos por semana. 0 não muda"), "dias" to list("TODOS os dias em que ela pode, ou [] pra não mudar", oneOf(Codes)),
            "series" to oneOf(listOf("igual") + Volumes.keys), "carga" to oneOf(listOf("igual") + Styles.keys), "prioridade" to list("Os músculos, o principal primeiro, ou [] pra não mudar", oneOf(Muscle.entries.map { it.label })),
        )
        tool(
            "anotar_dor", "Anota onde dói e já tira ou troca, em todos os treinos que vêm, o que força esse lugar. Chama sozinha. Cansaço e músculo dolorido do treino de ontem não são isso.",
            "lugar" to oneOf(com.gymmr.app.training.Place.entries.map { it.label }), "quando" to oneOf(Pains.keys.toList()),
        )
        if (workouts.isNotEmpty()) tool("mostrar_treino", "Mostra pra ela a lista de um treino como está no plano. É a resposta de \"como ficou?\", \"o que tem hoje?\", \"já mudou?\".", which)
        tool("alerta", "Só emergência acontecendo: dor no peito, desmaio, tontura forte, falta de ar fora do normal, perda de força ou de sensibilidade.")
        tool(
            "so_conversar", "Quando não tem nada pra mudar. Não muda nada no treino.",
            "tipo" to oneOf(Talk, "duvida: respondeu uma pergunta. conversa: um comentário. pergunta: falta uma coisa que só ela sabe. nao_da: ela pediu e nenhuma ferramenta resolve"),
            "resposta" to type("string", "O que ela vai ler, em até três frases"),
        )
    }

    internal companion object {
        val Codes = listOf("seg", "ter", "qua", "qui", "sex", "sab", "dom")
        val Talk = listOf("duvida", "conversa", "pergunta", "nao_da")
        const val NO_PLAN = "Você ainda não tem um plano ativo para eu mexer. Abra a aba Treino para montar o mês."
        const val OLD_SERVER = "O servidor do gymmr ainda está numa versão antiga, que não deixa mudar o treino por aqui. Nada mudou. Assim que ele for atualizado, é só pedir de novo."

        private val Volumes = mapOf("poucas" to Volume.Low, "medias" to Volume.Medium, "muitas" to Volume.High)
        private val Styles = mapOf("leve" to RepStyle.Light, "media" to RepStyle.Mixed, "pesada" to RepStyle.Heavy)

        /** The words that `limits.json` goes by. */
        private val Pains = linkedMapOf("no_treino" to "dói no treino", "sempre" to "dói o tempo todo", "de_leve" to "incomoda de leve")

        /** The same as in the server and in [Changer]. */
        private const val PAIN_DAYS = 14L

        private fun kotlinx.serialization.json.JsonArrayBuilder.tool(name: String, about: String, vararg inputs: Pair<String, JsonObject>) = addJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", name)
                put("description", about)
                put("strict", true)
                put("parameters", shape(*inputs))
            }
        }

        private fun shape(vararg inputs: Pair<String, JsonObject>) = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") { inputs.forEach { (key, shape) -> put(key, shape) } }
            putJsonArray("required") { inputs.forEach { add(it.first) } }
            put("additionalProperties", false)
        }

        private fun oneOf(options: List<String>, about: String? = null) = buildJsonObject {
            put("type", "string")
            putJsonArray("enum") { options.forEach { add(it) } }
            about?.let { put("description", it) }
        }

        private fun type(name: String, about: String? = null) = buildJsonObject {
            put("type", name)
            about?.let { put("description", it) }
        }

        private fun list(about: String, items: JsonObject) = buildJsonObject {
            put("type", "array")
            put("description", about)
            put("items", items)
        }
    }
}

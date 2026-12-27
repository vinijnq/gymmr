package com.gymmr.app.food

import android.util.Log as Console
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Condition
import com.gymmr.app.athlete.DietCare
import com.gymmr.app.athlete.Eating
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Pregnancy
import com.gymmr.app.athlete.Profile
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.Silence
import com.gymmr.app.training.Athlete
import com.gymmr.app.training.OldServer
import com.gymmr.app.training.Refused
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What went wrong with the food, in words for the person. */
enum class Hitch(val text: String) {
    Offline("Sem conexão com o servidor. Verifique a internet e tente novamente."),
    OldServer("O serviço de alimentação está indisponível. Tente mais tarde."),
    NoServer("O serviço de alimentação não está configurado nesta versão."),
    Quota("Limite diário da IA atingido. Ainda é possível registrar refeições em “Buscar alimento”."),
    AiQuota("${Silence.Day.text} Use “Buscar alimento” para registrar a refeição."),
    AiBusy("${Silence.Busy.text} Use “Buscar alimento” para registrar a refeição."),
    Busy("Aguarde a resposta anterior antes de enviar outra mensagem."),
    Changed("A refeição mudou. Confira os dados antes de salvar novamente."),
    NoMenu("O cardápio mudou. Confira a versão atual."),
    Failed("Não foi possível concluir. Tente novamente."),
}

/** @param mine whether the person said it. @param photo whether a picture went along, which is not kept. */
@Serializable
data class Line(val text: String, val mine: Boolean, val photo: Boolean = false)

/** A conversation about food, for as long as the app is open. What came of it is in the [Pantry]. */
class Table(val skill: Skill, val chat: FoodChat? = null) {
    var lines by mutableStateOf(chat?.lines.orEmpty())
        internal set
    var ideasOnly by mutableStateOf(chat?.ideasOnly == true)
    var draft by mutableStateOf("")

    /** What the answer reads so far, or null when none is on its way. */
    var saying by mutableStateOf<String?>(null)
        internal set

    /** What the AI is doing this very moment. */
    var doing by mutableStateOf<String?>(null)
        internal set
    var hitch by mutableStateOf<Hitch?>(null)

    /** Whether the goals or the menu changed since the conversation started. */
    var changed by mutableStateOf(false)
        internal set
    val thinking get() = saying != null

    /** What failed to go through, to try again word by word. */
    internal var failed: Pair<Question, Line>? = null
    val canRetry get() = hitch != null && failed != null && !thinking

    /** Leaves nothing of what was said. What came of it stays. */
    internal fun clear() {
        lines = emptyList()
        draft = ""
        saying = null
        doing = null
        hitch = null
        changed = false
        failed = null
    }
}

/**
 * Looks after what somebody weighs and eats, as [com.gymmr.app.training.Trainer] does for the workouts. A
 * weight is written down on the phone and goes to the server when it can. The sums of the food are the
 * server's, which has the table and the AI.
 *
 * Nothing leaves the phone until the person agrees to it.
 *
 * @param line held by whoever is telling the server something, so that nothing goes there while it is erasing.
 */
class Kitchen(private val store: AthleteStore, private val server: FoodServer?, private val line: Mutex, private val scope: CoroutineScope) {
    val chats = FoodChats(store)
    val log get() = chats.current(LocalDate.now(), store.off != null)
    val build = Table(Skill.Build)
    val review = Table(Skill.Review)
    val hasServer get() = server != null

    /** Something a tap asked for is on its way. */
    var busy by mutableStateOf(false)
        private set
    var hitch by mutableStateOf<Hitch?>(null)

    private val jobs = mutableMapOf<Table, Job>()

    @OptIn(FlowPreview::class)
    suspend fun run(online: Flow<Boolean>) = coroutineScope {
        launch { online.distinctUntilChanged().collectLatest { if (it) sync() } }
        // The profile has the weight and the health answers, and moving the ruler changes it many times in a row.
        launch {
            snapshotFlow { Triple(store.profile, store.pantry.agreed, with(store.pantry) { listOf(unsent, gone, closing, numbers, answered) }) }
                .drop(1).debounce(SETTLE_MILLIS).collectLatest { sync() }
        }
    }

    suspend fun sync() {
        try {
            exchange()
        } catch (e: IOException) {
            Console.i(TAG, "Not in step with the server: ${e.message}")
        }
    }

    /** Sends what the server has not got and takes what is new there. */
    private suspend fun exchange() {
        val server = server ?: return
        line.withLock {
            if (store.erasing || !store.pantry.agreed) return
            val athlete = store.athlete()
            val text = Json.encodeToString(Athlete.serializer(), athlete)
            if (text != store.book.told) {
                server.tell(athlete)
                if (store.pantry.agreed) store.book = store.book.copy(told = text)
            }
            val sending = store.pantry
            // In this order: the answers about health decide whether the numbers may come back.
            if (sending.answered) server.answered()
            sending.numbers?.let { on -> unless("health") { server.numbers(on) } }
            sending.unsent.entries.chunked(MOST_WEIGHTS).forEach { some -> server.weigh(some.associate { it.key to it.value }) }
            sending.gone.forEach { server.drop(it) }
            sending.closing.forEach { (day, whole) -> server.close(day, whole) }
            take(server.read(), sending)
        }
    }

    /** What the server refuses for [why] is settled, and must not hold back the rest. */
    private suspend fun unless(why: String, what: suspend () -> Unit) {
        try {
            what()
        } catch (e: Refused) {
            if (e.why != why) throw e
        }
    }

    private fun take(kept: KeptFood, sent: Pantry? = null) {
        // The person may have erased everything while this was on its way.
        if (!store.pantry.agreed) return
        store.pantry = (if (sent != null) store.pantry.without(sent) else store.pantry).with(kept)
        store.noteWeight()
        val told = store.profile.hearing(store.pantry.noted)
        if (told != store.profile) store.profile = told
    }

    /** The person said yes to [Pantry.agreed]. */
    fun agree() {
        store.noticed = NOTICE
        store.pantry = store.pantry.copy(agreed = true)
        refresh()
    }

    /** Looks at the server again, saying so if it cannot be reached. */
    fun refresh() = act {}

    /** @param items the amounts, by the ids of the table. */
    fun write(day: LocalDate, name: String, items: List<Amount>, onDone: () -> Unit) {
        val key = UUID.randomUUID().toString()
        act(onDone) { it.write(key, day.toString(), name, items) }
    }

    /** Eating something of the menu, which can only be marked once a day. */
    fun eat(day: LocalDate, menuDay: Int, meal: Int) = act { it.write(menuKey(day, menuDay, meal), day.toString(), menuDay, meal) }

    /** Looks a food up in the table, without the AI. */
    suspend fun search(words: String): Result<Found> = try {
        Result.success((server ?: throw NoServer()).search(words))
    } catch (e: IOException) {
        Result.failure(Looking(e.hitch().text))
    }

    fun change(meal: Meal, grams: List<Double>, onDone: () -> Unit) = act(onDone) { it.change(meal.id, grams) }

    /** Whether what the menu has at this place was eaten on [day]. */
    fun ate(day: LocalDate, menuDay: Int, meal: Int) = menuKey(day, menuDay, meal).let { key -> store.pantry.meals.any { it.key == key } }

    // What the menu says is part of it, or the first lunch of a new menu would count as the one of the old.
    private fun menuKey(day: LocalDate, menuDay: Int, meal: Int) =
        "menu-$day-$menuDay-$meal-${store.pantry.menu.getOrNull(menuDay)?.meals?.getOrNull(meal).hashCode().toUInt().toString(16)}"

    /** Only one at a time, since the sums of one may depend on the other. */
    private fun act(onDone: () -> Unit = {}, what: suspend (FoodServer) -> Unit) {
        if (busy) return
        val server = server ?: run { hitch = Hitch.NoServer; return }
        busy = true
        hitch = null
        scope.launch {
            try {
                what(server)
                exchange()
                onDone()
            } catch (e: IOException) {
                Console.w(TAG, "It did not go through: ${e.message}")
                hitch = e.hitch()
            } finally {
                busy = false
            }
        }
    }

    // --- Asking the AI ---

    /** @param photo a JPEG in base64, kept only until the request succeeds or is discarded. */
    fun say(table: Table, text: String, photo: String? = null, ideasOnly: Boolean = table.ideasOnly) {
        val words = text.trim().take(MOST_LETTERS)
        if (!store.pantry.agreed || table.thinking || (words.isEmpty() && photo == null)) return
        val mine = Line(words, mine = true, photo = photo != null)
        val before = table.lines.takeLast(MEMORY).dropWhile { !it.mine }.map { Said(if (it.mine) "user" else "assistant", it.text.ifEmpty { PHOTO }) }
        val said = Said("user", words.ifEmpty { PHOTO })
        table.lines += mine
        ask(table, Question(UUID.randomUUID().toString(), table.skill.id, before + said, photo, table.chat?.day, ideasOnly), mine)
    }

    /** A new conversation, unless one is still going on. */
    fun startOver(table: Table) {
        if (!table.thinking) table.clear()
    }

    /** The same again, which the server knows by its id. */
    fun retry(table: Table) {
        if (!store.pantry.agreed || table.thinking) return
        val (question, mine) = table.failed ?: return
        table.lines += mine
        ask(table, question, mine)
    }

    private fun ask(table: Table, question: Question, mine: Line) {
        table.saying = ""
        table.doing = null
        table.hitch = null
        table.failed = null
        jobs[table] = scope.launch {
            try {
                val server = server ?: throw NoServer()
                // It answers from what the server has, so the weight of this morning has to be there.
                exchange()
                if (!store.pantry.agreed || (table.chat != null && table.chat.hidden != (store.off != null))) throw Refused("changed")
                follow(table, server, question)
                table.saying?.takeIf(String::isNotBlank)?.let { table.lines += Line(it.trim(), mine = false) }
                chats.save(table)
                table.saying = null
                exchange()
            } catch (e: IOException) {
                if (table.saying == null) return@launch
                Console.w(TAG, "The answer did not come: ${e.message}")
                table.hitch = e.hitch()
                table.failed = (if (e is Answered) question.copy(id = UUID.randomUUID().toString()) else question) to mine
                table.lines = table.lines.dropLast(1)
                table.saying = null
            } finally {
                table.doing = null
                if (jobs[table] == coroutineContext[Job]) jobs.remove(table)
            }
        }
    }

    private suspend fun follow(table: Table, server: FoodServer, question: Question) {
        var tries = 0
        while (true) {
            // The server tells it all from the start again, so what was here goes.
            table.saying = ""
            try {
                server.ask(question) { step ->
                    tries = 0
                    when (step.step) {
                        "doing" -> table.doing = step.text
                        "text" -> {
                            table.doing = null
                            table.saying = if (step.fresh) step.text else table.saying.orEmpty() + step.text
                        }
                        "meal" -> scope.launch { sync() }
                        "goals", "menu" -> table.changed = true
                        "error" -> throw Answered(step.error)
                    }
                }
                return
            } catch (e: OldServer) {
                throw e
            } catch (e: Refused) {
                throw e
            } catch (e: Answered) {
                throw e
            } catch (e: IOException) {
                if (++tries > TRIES) throw e
                delay(RETRY_MILLIS)
            }
        }
    }

    /** Lets go of everything, for when the person erases their data. */
    fun forget() {
        jobs.values.toList().forEach { it.cancel() }
        jobs.clear()
        chats.clear()
        listOf(build, review).forEach { it.clear() }
        hitch = null
    }

    /** What to tell somebody whose search went nowhere. */
    private class Looking(text: String) : Exception(text)

    private class NoServer : IOException("There is no server in this build")

    /** The server went through with it and it went wrong there, so trying again has to be a new question. */
    private class Answered(val why: String) : IOException("The AI failed: $why")

    private fun IOException.hitch() = when (this) {
        is NoServer -> Hitch.NoServer
        is OldServer -> Hitch.OldServer
        is Answered -> when (why) {
            "ai_quota" -> Hitch.AiQuota
            "ai_busy" -> Hitch.AiBusy
            else -> Hitch.Failed
        }
        is Refused -> when (why) {
            "quota" -> Hitch.Quota
            "busy" -> Hitch.Busy
            "changed" -> Hitch.Changed
            "no_menu" -> Hitch.NoMenu
            else -> Hitch.Failed
        }
        else -> Hitch.Offline
    }

    private companion object {
        const val TAG = "Kitchen"
        const val PHOTO = "Olha a foto."
        const val SETTLE_MILLIS = 1_500L
        const val RETRY_MILLIS = 3_000L
        const val TRIES = 4
        const val MOST_WEIGHTS = 1_000
        const val MOST_LETTERS = 200_000
        const val MEMORY = 300
    }
}

/** What the AI heard about somebody's health in a conversation about food belongs in their profile. */
internal fun Profile.hearing(noted: Noted): Profile {
    var told = this
    if (noted.pregnant) told = told.with(Fields.Pregnant, Pregnancy.Pregnant)
    else if (noted.breastfeeding) told = told.with(Fields.Pregnant, Pregnancy.Breastfeeding)
    if (noted.eatingDisorder) told = told.with(Fields.EatingField, Eating.Disorder)
    if (noted.kidneyDisease && Condition.Kidneys !in told[Fields.Conditions].orEmpty()) {
        told = told.with(Fields.Conditions, told[Fields.Conditions].orEmpty() - Condition.None + Condition.Kidneys)
    }
    if (noted.clearedByProfessional) told = told.with(Fields.DietCleared, DietCare.Cleared)
    return told
}

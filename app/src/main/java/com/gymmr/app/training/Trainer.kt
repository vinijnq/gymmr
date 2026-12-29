package com.gymmr.app.training

import android.util.Log as Console
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.Silence
import com.gymmr.app.food.FoodServer
import com.gymmr.app.food.Pantry
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.rank.Among
import com.gymmr.app.rank.Board
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** A week that is ready, in a month that is still being made. */
class MadeWeek(val focus: String, val exercises: List<String>)

/**
 * What the month being made looks like so far.
 *
 * @param considering the exercise the AI has on its mind, by its id.
 * @param since when it started, in milliseconds.
 */
data class Making(val month: String? = null, val weeks: List<MadeWeek> = emptyList(), val considering: String? = null, val since: Long = System.currentTimeMillis())

/** Why there is no plan, in words for the person. */
enum class Trouble(val text: String) {
    Offline("Sem conexão com o servidor. Verifique a internet e tente novamente."),
    OldServer("O servidor ainda não sabe montar treino. Ele vai ser atualizado, tenta mais tarde."),
    NoServer("Essa versão do app não tem servidor, e sem ele não dá pra montar o treino."),
    Quota("Limite diário de planos atingido. Tente novamente amanhã."),
    AiQuota("${Silence.Day.text} O treino atual continua disponível."),
    Busy("${Silence.Busy.text} Depois toca em tentar de novo, que eu sigo de onde parei."),
    Gym("Falta registrar a academia, com pelo menos um aparelho."),
    Doctor("É preciso ter liberação médica antes de montar o treino."),
    Failed("A IA se enrolou montando o plano. Tenta de novo."),
}

/**
 * Keeps the phone and the server telling the same story, and has the plan made. The phone comes first:
 * everything works from what is stored here, and the server gets it when it can.
 *
 * Nothing leaves the phone until the person agrees to it.
 */
class Trainer(
    private val store: AthleteStore,
    private val server: TrainingServer?,
    val sprites: Sprites,
    private val scope: CoroutineScope,
    private val food: FoodServer? = null,
) {
    /** Null when nothing is being made. */
    var making by mutableStateOf<Making?>(null)
        private set
    var trouble by mutableStateOf<Trouble?>(null)

    /** Held by whoever is telling the server something, so that nothing goes there while it is erasing. */
    val line = Mutex()
    private var work: Job? = null

    /** Looks after everything for as long as it is not cancelled. [online] says when the connection comes back. */
    @OptIn(FlowPreview::class)
    suspend fun run(online: Flow<Boolean>) = kotlinx.coroutines.coroutineScope {
        launch { online.distinctUntilChanged().collectLatest { if (it) sync() } }
        // Somebody going through their profile changes it many times in a row.
        launch { snapshotFlow { store.profile to store.gym }.drop(1).debounce(SETTLE_MILLIS).collectLatest { sync() } }
    }

    /** Sends what the server has not got and takes what is new there. Whatever fails is left for the next time. */
    suspend fun sync() {
        val server = server ?: return
        try {
            val kept = line.withLock {
                if (store.erasing) {
                    server.erase()
                    store.erasing = false
                }
                if (!store.book.agreed) return restore(server)
                exchange(server)
            }
            if (kept.making && making == null) make()
            store.book.month(LocalDate.now())?.let { month -> sprites.prepare(month.weeks.flatMap { it.workouts }.flatMap { it.items }.flatMap { listOf(it.id) + it.swaps.map(Swap::id) }.distinct()) }
        } catch (e: IOException) {
            Console.i(TAG, "Not in step with the server: ${e.message}")
        }
    }

    private suspend fun exchange(server: TrainingServer): Kept {
        tell(server)
        val sending = store.book.unsent
        sending.chunked(MOST_LOGS).forEach { server.send(it) }
        val kept = server.read()
        // Another workout may have ended in the meantime, and erasing may have started.
        if (store.book.agreed) store.book = store.book.copy(unsent = store.book.unsent.filter { log -> sending.none { it === log } }).with(kept)
        climb(server)
        return kept
    }

    /** The division is worked out over there, out of all there is. Without it everything else goes on as it was. */
    private suspend fun climb(server: TrainingServer) = try {
        val rank = server.rank()
        if (store.book.agreed && !store.erasing) store.climb = store.climb.with(rank)
        Unit
    } catch (e: IOException) {
        Console.i(TAG, "No division yet: ${e.message}")
        Unit
    }

    /** Whoever is not on the board yet sees it too, but only once others can see them. Null is no answer. */
    suspend fun board(among: Among): Result<Board> = try {
        Result.success((server ?: throw OldServer()).board(among))
    } catch (e: IOException) {
        Result.failure(e)
    }

    /** @return whether it was done. */
    suspend fun showOnBoard(shown: Boolean): Boolean = try {
        line.withLock { (server ?: throw OldServer()).showOnBoard(shown) }
        store.climb = store.climb.copy(rank = store.climb.rank?.copy(shown = shown))
        true
    } catch (e: IOException) {
        Console.w(TAG, "The board did not change: ${e.message}")
        false
    }

    private suspend fun tell(server: TrainingServer) {
        val athlete = store.athlete()
        val text = Json.encodeToString(Athlete.serializer(), athlete)
        if (text == store.book.told) return
        server.tell(athlete)
        if (store.book.agreed) store.book = store.book.copy(told = text)
    }

    /** Send the latest limits and offline logs first. An ordinary sync must never undo a chat edit. */
    internal suspend fun edit(edit: Edit): Month = line.withLock {
        val server = server ?: throw OldServer()
        fun ready() = store.book.agreed && !store.erasing && making == null && store.going.session?.workout == edit.active
        if (!ready()) throw Refused("stale_week")
        tell(server)
        store.book.unsent.chunked(MOST_LOGS).forEach { server.send(it) }
        if (!ready()) throw Refused("stale_week")
        val month = try {
            server.edit(edit)
        } catch (e: Refused) {
            if (e.why == "stale_week") scope.launch { sync() }
            throw e
        } catch (e: CancellationException) {
            scope.launch { sync() }
            throw e
        } catch (e: IOException) {
            // A lost response doesn't tell us whether the edit reached the server.
            scope.launch { sync() }
            throw e
        }
        if (!ready() || month.id != edit.month) throw Refused("stale_week")
        store.book = store.book.copy(months = store.book.months.map { if (it.id == month.id) month else it })
        month
    }

    /** On a new phone, picks up where the old one was, unless the person already started over here. */
    private suspend fun restore(server: TrainingServer) {
        fun untouched() = store.stage == Stage.entries.first() && Fields.All.none(store.profile::has) && !store.erasing
        if (!untouched()) return
        val kept = server.read()
        val athlete = kept.athlete ?: return
        // One from before the food has none to give.
        val eaten = try {
            food?.read()?.takeIf { !it.empty }
        } catch (e: OldServer) {
            null
        }
        if (!untouched()) return
        store.profile = athlete.profile
        store.gym = athlete.gym
        store.noticed = athlete.notice
        // Each was agreed to on its own, and somebody may only have wanted the diet.
        store.book = Book(agreed = kept.months.isNotEmpty() || kept.logs.isNotEmpty()).with(kept)
        if (eaten != null) store.pantry = Pantry(agreed = true).with(eaten)
        store.stage = Stage.Done
    }

    /** The person said yes to [Book.agreed], so from here on the server keeps their plan. */
    fun agreeAndMake() {
        store.noticed = NOTICE
        store.book = store.book.copy(agreed = true)
        make()
    }

    /** Has the AI make the next month. It goes on at the server if the app is closed. */
    fun make() {
        if (work?.isActive == true) return
        if (server == null) {
            trouble = Trouble.NoServer
            return
        }
        trouble = null
        making = Making()
        work = scope.launch {
            try {
                follow(server)
            } catch (e: OldServer) {
                trouble = Trouble.OldServer
            } catch (e: Refused) {
                trouble = when (e.why) {
                    "no_gym", "no_profile" -> Trouble.Gym
                    "needs_doctor" -> Trouble.Doctor
                    "quota" -> Trouble.Quota
                    "ai_quota" -> Trouble.AiQuota
                    "ai_busy" -> Trouble.Busy
                    else -> Trouble.Failed
                }
            } catch (e: IOException) {
                Console.w(TAG, "The plan did not come: ${e.message}")
                trouble = Trouble.Offline
            } finally {
                making = null
            }
            // On its own, or trying again right away would find this still busy.
            scope.launch { sync() }
        }
    }

    private suspend fun follow(server: TrainingServer) {
        val before = line.withLock { exchange(server) }
        val had = before.months.firstOrNull()?.id
        var tries = 0
        while (true) {
            try {
                // The server tells everything from the start again, so what was here goes.
                making = Making(since = making?.since ?: System.currentTimeMillis())
                server.makeMonth { step ->
                    val now = making ?: Making()
                    making = when (step.step) {
                        "considering" -> now.copy(considering = step.text)
                        "month" -> now.copy(month = step.text, considering = null)
                        "week" -> now.copy(weeks = now.weeks + MadeWeek(step.text, step.exercises), considering = null)
                        else -> now
                    }
                    tries = 0
                }
                store.book = store.book.with(server.read())
                return
            } catch (e: OldServer) {
                throw e
            } catch (e: Refused) {
                throw e
            } catch (e: IOException) {
                // Only the line dropped. Asking for a month again could make a second one, so first see how it went.
                val now = again(server, e) { ++tries }
                if (now.months.firstOrNull()?.id.let { it != null && it != had }) {
                    store.book = store.book.with(now)
                    return
                }
                if (!now.making && tries > 1) throw e
            }
        }
    }

    private suspend fun again(server: TrainingServer, cause: IOException, count: () -> Int): Kept {
        while (true) {
            if (count() > TRIES) throw cause
            delay(RETRY_MILLIS)
            try {
                return server.read()
            } catch (e: IOException) {
                Console.i(TAG, "Still no line: ${e.message}")
            }
        }
    }

    /** Puts a workout away, here at once and on the server when it can be. */
    fun finish(session: Session, now: Long, catalog: Catalog) {
        if (session.doneSets > 0 || session.stopped) store.book = store.book.with(session.log(now, catalog))
        store.going = Going()
        store.memory = Memory()
        scope.launch { sync() }
    }

    /** Puts a workout that is over right. The history, the records and the progress go by it at once, the server when it can. */
    fun correct(log: Log) {
        if (store.book.logs.none { it.id == log.id && it != log }) return
        store.book = store.book.with(log)
        scope.launch { sync() }
    }

    fun erase() {
        work?.cancel()
        making = null
        trouble = null
        store.eraseEverything()
        scope.launch { sync() }
    }

    private companion object {
        const val TAG = "Trainer"
        const val SETTLE_MILLIS = 2_000L
        const val RETRY_MILLIS = 4_000L
        const val TRIES = 5
        const val MOST_LOGS = 50
    }
}

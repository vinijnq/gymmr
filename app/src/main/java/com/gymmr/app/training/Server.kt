package com.gymmr.app.training

import com.gymmr.app.BuildConfig
import com.gymmr.app.athlete.Profile
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.ServerDoor
import com.gymmr.app.gym.Gym
import com.gymmr.app.rank.Among
import com.gymmr.app.rank.Board
import com.gymmr.app.rank.Rank
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Everything the server needs to know to make a plan by itself. Names and e-mails are not part of it.
 *
 * @param notice the last notice about the AI they said yes to. On Sundays the server only goes on by itself for
 * whoever knows where their data is going now.
 */
@Serializable
data class Athlete(val profile: Profile, val gym: Gym, val zone: String, val notice: Int = 0)

/** What the server keeps about one account. */
@Serializable
class Kept(
    val athlete: Athlete? = null,
    val months: List<Month> = emptyList(),
    val logs: List<Log> = emptyList(),
    val muscles: List<MuscleWeek> = emptyList(),
    val making: Boolean = false,
)

/**
 * One change that the coach makes to the plan.
 *
 * @param turn the same for everything that came out of one message, which is taken back together.
 * @param active the workout going on, which only changes here.
 * @param step what to do, in the shapes of `server/src/edit.ts`.
 */
@Serializable
internal data class Edit(val month: String, val turn: String, val step: JsonObject, val active: String? = null)

/** How far a month being made is. @param exercises the ids of what is in a week that was just finished. */
@Serializable
class Step(val step: String, val week: Int = 0, val text: String = "", val error: String = "", val exercises: List<String> = emptyList())

/** The part of our server that knows about workouts. */
class TrainingServer(internal val backend: Backend) {
    constructor(door: Door) : this(Backend(door))

    suspend fun read(): Kept = backend.decode(Kept.serializer(), backend.text(backend.request("/v1/training")))
    suspend fun tell(athlete: Athlete) = backend.tell(athlete)
    suspend fun send(logs: List<Log>) = backend.text(backend.request("/v1/training/logs") { post(backend.json(Logs.serializer(), Logs(logs))) })
    internal suspend fun edit(edit: Edit): Month = backend.decode(
        Month.serializer(), backend.text(backend.request("/v1/training/edit") { post(backend.json(Edit.serializer(), edit)) }),
    )
    suspend fun erase() = backend.text(backend.request("/v1/training") { delete() })

    suspend fun rank(): Rank = backend.decode(Rank.serializer(), backend.text(backend.request("/v1/rank")))

    /** Refused with `off` while nobody can see their profile. */
    suspend fun board(among: Among): Board = backend.decode(Board.serializer(), backend.text(backend.request("/v1/rank/board?among=${among.name.lowercase()}")))
    suspend fun showOnBoard(shown: Boolean) = backend.text(backend.request("/v1/rank/shown") { put("{\"shown\":$shown}".toRequestBody(AiApi.JsonType)) })

    /** How many frames there are of each exercise. */
    suspend fun sprites(): Map<String, Int> = backend.decode(SpriteList.serializer(), backend.text(backend.request("/v1/exercises"))).sprites
    suspend fun sprite(id: String): ByteArray = backend.answer(backend.request("/v1/exercises/$id.png")) { it.body.bytes() }

    /** Has the next month made. Hanging up does not stop it: asking again goes on from where it is. */
    suspend fun makeMonth(onStep: (Step) -> Unit) = backend.follow(
        backend.request("/v1/training/month") { post(ByteArray(0).toRequestBody()) }, Step.serializer(), { it.step == "done" },
    ) { step ->
        if (step.step == "error") throw Refused(step.error)
        onStep(step)
    }

    @Serializable
    private class Logs(val logs: List<Log>)

    @Serializable
    private class SpriteList(val sprites: Map<String, Int>)

    companion object {
        /** Null in a build that has no server. */
        fun connect(session: SessionStore): TrainingServer? =
            BuildConfig.SERVER_URL.takeIf(String::isNotBlank)?.let { TrainingServer(ServerDoor(it.trimEnd('/'), session, AiApi.Http)) }
    }
}

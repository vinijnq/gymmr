package com.gymmr.app.training

import com.gymmr.app.BuildConfig
import com.gymmr.app.athlete.Profile
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.Mistral
import com.gymmr.app.coach.ServerDoor
import com.gymmr.app.coach.await
import com.gymmr.app.gym.Gym
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Everything the server needs to know to make a plan by itself. Names and e-mails are not part of it. */
@Serializable
data class Athlete(val profile: Profile, val gym: Gym, val zone: String)

/** What the server keeps about one account. */
@Serializable
class Kept(
    val athlete: Athlete? = null,
    val months: List<Month> = emptyList(),
    val logs: List<Log> = emptyList(),
    val muscles: List<MuscleWeek> = emptyList(),
    val making: Boolean = false,
)

/** How far a month being made is. @param exercises the ids of what is in a week that was just finished. */
@Serializable
class Step(val step: String, val week: Int = 0, val text: String = "", val error: String = "", val exercises: List<String> = emptyList())

/** The server is from before it knew about workouts. It will be updated, so this passes. */
class OldServer : IOException("The server does not know about workouts yet")

/** @param why one of the reasons in `server/src/training.ts`. */
class Refused(val why: String) : IOException("Refused: $why")

/** The part of our server that knows about workouts. */
class TrainingServer(private val door: Door, private val http: OkHttpClient = Mistral.Http) {

    suspend fun read(): Kept = decode(Kept.serializer(), text(request("/v1/training")))
    suspend fun tell(athlete: Athlete) = text(request("/v1/training/athlete") { put(json(Athlete.serializer(), athlete)) })
    suspend fun send(logs: List<Log>) = text(request("/v1/training/logs") { post(json(Logs.serializer(), Logs(logs))) })
    suspend fun erase() = text(request("/v1/training") { delete() })

    /** How many frames there are of each exercise. */
    suspend fun sprites(): Map<String, Int> = decode(SpriteList.serializer(), text(request("/v1/exercises"))).sprites
    suspend fun sprite(id: String): ByteArray = answer(request("/v1/exercises/$id.png")) { it.body.bytes() }

    /** Has the next month made. Hanging up does not stop it: asking again goes on from where it is. */
    suspend fun makeMonth(onStep: (Step) -> Unit) = answer(request("/v1/training/month") { post(ByteArray(0).toRequestBody()) }) { response ->
        val source = response.body.source()
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val line = source.readUtf8Line() ?: throw IOException("The plan stopped halfway")
            if (!line.startsWith("data:")) continue
            val step = decode(Step.serializer(), line.removePrefix("data:").trim())
            if (step.step == "error") throw Refused(step.error)
            withContext(Dispatchers.Main.immediate) { onStep(step) }
            if (step.step == "done") break
        }
    }

    private fun request(path: String, change: Request.Builder.() -> Unit = {}) = Request.Builder().url(door.url + path).apply(change)
    private suspend fun text(request: Request.Builder): String = answer(request) { it.body.string() }

    private suspend fun <T> answer(request: Request.Builder, read: suspend (Response) -> T): T = withContext(Dispatchers.IO) {
        fun build(token: String) = http.newCall(request.header("Authorization", "Bearer $token").build())
        var response = build(door.token()).await()
        if (response.code == 401) {
            response.close()
            door.expired()
            response = build(door.token()).await()
        }
        response.use {
            when {
                it.isSuccessful -> read(it)
                it.code == 404 -> throw OldServer()
                it.code == 409 || it.code == 429 -> throw Refused(decode(Problem.serializer(), it.body.string()).error)
                else -> throw IOException("The server answered ${it.code}")
            }
        }
    }

    @Serializable
    private class Logs(val logs: List<Log>)

    @Serializable
    private class SpriteList(val sprites: Map<String, Int>)

    @Serializable
    private class Problem(val error: String = "")

    companion object {
        /** Null in a build that has no server. */
        fun connect(session: SessionStore): TrainingServer? =
            BuildConfig.SERVER_URL.takeIf(String::isNotBlank)?.let { TrainingServer(ServerDoor(it.trimEnd('/'), session, Mistral.Http)) }

        // An app from before some change has to go on reading what a newer server sends.
        private val Shape = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        private fun <T> json(serializer: KSerializer<T>, value: T): RequestBody = Shape.encodeToString(serializer, value).toRequestBody(Mistral.JsonType)

        private fun <T> decode(serializer: KSerializer<T>, text: String): T = try {
            Shape.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            throw IOException("The server sent something unreadable", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("The server sent something off", e)
        }
    }
}

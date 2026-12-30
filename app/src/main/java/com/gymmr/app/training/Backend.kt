package com.gymmr.app.training

import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.await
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

/** The server is from before it knew about what was asked. It will be updated, so this passes. */
class OldServer : IOException("The server does not know about this yet")

/**
 * @param why one of the reasons in `server/src/training.ts` or `server/src/food.ts`.
 * @param say the same in words, for the AI to do it another way. Only some have it.
 */
class Refused(val why: String, val say: String = "") : IOException("Refused: $why")

/** How to talk to our server, for the classes that know what to say. Whose data it is comes from the session. */
class Backend(private val door: Door, private val http: OkHttpClient = AiApi.Http) {
    /** Where the pages about it are too. */
    val site get() = door.url

    /** What any plan starts from, be it of workouts or of food. */
    suspend fun tell(athlete: Athlete) = text(request("/v1/training/athlete") { put(json(Athlete.serializer(), athlete)) })

    /** Follows something that takes a while, until [done]. */
    suspend fun <T> follow(request: Request.Builder, serializer: KSerializer<T>, done: (T) -> Boolean, onStep: (T) -> Unit) = answer(request) { response ->
        val source = response.body.source()
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val line = source.readUtf8Line() ?: throw IOException("It stopped halfway")
            if (!line.startsWith("data:")) continue
            val step = decode(serializer, line.removePrefix("data:").trim())
            withContext(Dispatchers.Main.immediate) { onStep(step) }
            if (done(step)) break
        }
    }

    fun request(path: String, change: Request.Builder.() -> Unit = {}) = Request.Builder().url(door.url + path).apply(change)
    suspend fun text(request: Request.Builder): String = answer(request) { it.body.string() }

    suspend fun <T> answer(request: Request.Builder, read: suspend (Response) -> T): T = withContext(Dispatchers.IO) {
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
                it.code == 403 -> {
                    door.barred(decode(Problem.serializer(), it.body.string()).error)
                    throw IOException("The server does not open for this account")
                }
                it.code == 409 || it.code == 429 -> throw decode(Problem.serializer(), it.body.string()).run { Refused(error, message) }
                else -> throw IOException("The server answered ${it.code}")
            }
        }
    }

    fun <T> json(serializer: KSerializer<T>, value: T): RequestBody = Shape.encodeToString(serializer, value).toRequestBody(AiApi.JsonType)

    fun <T> decode(serializer: KSerializer<T>, text: String): T = try {
        Shape.decodeFromString(serializer, text)
    } catch (e: SerializationException) {
        throw IOException("The server sent something unreadable", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("The server sent something off", e)
    }

    @Serializable
    private class Problem(val error: String = "", val message: String = "")

    private companion object {
        // An app from before some change has to go on reading what a newer server sends.
        val Shape = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}

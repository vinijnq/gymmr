package com.gymmr.app.coach

import android.util.Log
import com.gymmr.app.BuildConfig
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.training.Backend
import com.gymmr.app.training.OldServer
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class ToolCall(val id: String, val name: String, val arguments: String)

/** What came back: words for the person, and calls for the app. Either may be missing. */
class Reply(val text: String, val calls: List<ToolCall>)

/** Where the AI answers, and with which credentials. */
interface Door {
    val url: String

    /** @throws IOException if there is no way to get one. */
    suspend fun token(): String

    /** The token was turned down, so the next one has to be new. */
    fun expired() = Unit

    /** The server knows who it is, and does not open the app for them. @param why what is missing, see [com.gymmr.app.auth.Gate]. */
    fun barred(why: String) = Unit

    /** Asks whether the app opens for whoever is signed in. Without an answer everything stays as it was. */
    suspend fun check() = Unit
}

/** The server or the AI turned it down. @param why one of the reasons in `server/src/ai.ts` or `server/src/app.ts`. */
class AiRefused(val why: String) : IOException("Refused: $why")

/** Why the AI has nothing to say, in words for the person. */
enum class Silence(val text: String) {
    /** The free requests are for the whole account and start over at midnight UTC. */
    Day("A cota de IA de hoje acabou. Ela costuma voltar às 21h, no horário de Brasília."),
    Busy("Tem gente demais usando a IA agora. Espera um minuto."),
    Mine("Limite diário da IA atingido. Tente de novo amanhã."),
    Lost("Perdi a conexão com a IA."),
}

val IOException.silence get() = when ((this as? AiRefused)?.why) {
    "ai_quota" -> Silence.Day
    "ai_busy" -> Silence.Busy
    "quota" -> Silence.Mine
    else -> Silence.Lost
}

/** The AI, through our server, which picks the models and keeps the key. */
class AiApi(private val door: Door, private val http: OkHttpClient = Http) {

    /**
     * Streams an answer: text, which [onText] gets as it is written, and calls to [tools], which come whole
     * at the end and in the shape that the tools ask for.
     *
     * @param choice `required` makes it call a tool and `none` keeps it to text.
     * @param parallel whether it may call several tools at once.
     * @param think whether it thinks first, for what takes some working out. It takes a few seconds more.
     * @param onText everything written so far, and whether that is all of it.
     * @throws AiRefused if somebody said no. Asking again right away would only waste another request.
     */
    suspend fun chat(
        messages: JsonArray, tools: JsonArray? = null, choice: String = "none", parallel: Boolean = false, think: Boolean = false,
        onText: (String, Boolean) -> Unit = { _, _ -> },
    ): Reply {
        val body = buildJsonObject {
            put("messages", messages)
            tools?.let { put("tools", it) }
            put("tool_choice", choice)
            put("parallel_tool_calls", parallel)
            if (think) put("think", true)
        }
        val text = StringBuilder()
        var calls = emptyList<ToolCall>()
        stream("/v1/chat/completions", body) { event ->
            event["error"]?.let { throw AiRefused(it.jsonPrimitive.content) }
            val delta = event["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject ?: return@stream
            delta["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                text.append(it)
                if (text.isNotBlank()) onText(text.toString().trim(), false)
            }
            (delta["tool_calls"] as? JsonArray)?.let { all ->
                calls = all.map { item ->
                    val call = item.jsonObject
                    val function = call.getValue("function").jsonObject
                    ToolCall(call.getValue("id").jsonPrimitive.content, function.getValue("name").jsonPrimitive.content, function.getValue("arguments").jsonPrimitive.content)
                }
            }
        }
        if (text.isNotBlank()) onText(text.toString().trim(), true)
        return Reply(text.toString().trim(), calls)
    }

    /** Writes down what is said in [wav]. */
    suspend fun transcribe(wav: ByteArray): String = send("/v1/audio/transcriptions", wav.toRequestBody(WavType)) { response ->
        Json.parseToJsonElement(response.body.string()).jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    }

    private suspend fun stream(path: String, body: JsonObject, onEvent: suspend (JsonObject) -> Unit) = send(path, body.toString().toRequestBody(JsonType)) { response ->
        val source = response.body.source()
        while (true) {
            coroutineContext.ensureActive()
            val line = source.readUtf8Line() ?: throw IOException("$path stopped halfway")
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data == "[DONE]") break
            onEvent(Json.parseToJsonElement(data).jsonObject)
        }
    }

    private suspend fun <T> send(path: String, body: RequestBody, read: suspend (Response) -> T): T {
        val request = Request.Builder().url(door.url + path).header("Authorization", "Bearer ${door.token()}")
            // With it the server knows that this app has a screen for whoever is barred, and does not need the coach to say it.
            .header("X-App", BuildConfig.VERSION_CODE.toString()).post(body).build()
        return withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response ->
                try {
                    if (response.isSuccessful) return@use read(response)
                    val why = Json.parseToJsonElement(response.body.string()).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                    if (why != null && response.code == 403) door.barred(why)
                    throw if (why == null) IOException("$path answered ${response.code}") else AiRefused(why)
                } catch (e: SerializationException) {
                    throw IOException("$path sent something unreadable", e)
                } catch (e: IllegalArgumentException) {
                    throw IOException("$path sent something off", e)
                } catch (e: NoSuchElementException) {
                    throw IOException("$path left something out", e)
                }
            }
        }
    }

    companion object {
        internal val JsonType = "application/json".toMediaType()
        internal val Http by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(240, TimeUnit.SECONDS)
                .build()
        }

        private val WavType = "audio/wav".toMediaType()

        /** Our own server, or null in a build that has none: the app then asks its own questions. */
        fun server(session: SessionStore): Door? =
            BuildConfig.SERVER_URL.takeIf(String::isNotBlank)?.let { ServerDoor(it.trimEnd('/'), session, Http) }
    }
}

/** Our server, which trades the Google login for a token of its own the first time it is needed. */
class ServerDoor(override val url: String, private val session: SessionStore, private val http: OkHttpClient) : Door {
    override fun expired() {
        session.serverToken = null
    }

    override fun barred(why: String) = session.gated(why)

    override suspend fun check() {
        try {
            // Having got this far is the answer. What it says no to goes to [barred].
            Backend(this, http).run { text(request("/v1/access")) }
            session.gated(null)
        } catch (e: OldServer) {
            // It let the question through, and only does not know it.
            session.gated(null)
        } catch (e: IOException) {
            Log.i("Door", "Could not ask whether the app opens: ${e.message}")
        }
    }

    override suspend fun token(): String {
        session.serverToken?.let { return it }
        val google = session.googleIdToken ?: throw IOException("Missing Google ID token")
        val login = buildJsonObject { put("googleIdToken", google) }
        val request = Request.Builder().url("$url/v1/session")
            .post(login.toString().toRequestBody("application/json".toMediaType())).build()
        return withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response ->
                if (!response.isSuccessful) throw IOException("No session: ${response.code}")
                val token = Json.parseToJsonElement(response.body.string()).jsonObject["token"]?.jsonPrimitive?.contentOrNull
                    ?: throw IOException("No session: no token")
                session.serverToken = token
                token
            }
        }
    }
}

internal suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting ->
    waiting.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, unused, _ -> unused.close() }
        override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
    })
}

package com.gymmr.app.coach

import com.gymmr.app.BuildConfig
import com.gymmr.app.auth.SessionStore
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

const val CHAT_MODEL = "mistral-5-flash"
const val SPEECH_MODEL = "voxtral-mini-tts-3-1"
const val LISTEN_MODEL = "voxtral-mini-transcribe-realtime-3-1"

/** Gabriela, the only preset voice whose language is Portuguese. */
const val COACH_VOICE = "voice_480"

/** All the model can write. A tight limit cuts the answer in half whenever it thinks for longer. */
private const val MAX_REPLY_TOKENS = 256_000

class ToolCall(val id: String, val name: String, val arguments: String)

/** What came back: words for the person, and calls for the app. Either may be missing. */
class Reply(val text: String, val calls: List<ToolCall>)

/** Where Mistral answers, and with which credentials. */
interface Door {
    val url: String

    /** @throws IOException if there is no way to get one. */
    suspend fun token(): String

    /** The token was turned down, so the next one has to be new. */
    fun expired() = Unit
}

/**
 * Mistral's API. Our server speaks the same protocol, so whether there is one in between only changes the [door].
 */
class Mistral(private val door: Door, private val http: OkHttpClient = Http) {

    /**
     * Streams an answer: text, which [onText] gets as it is written, and calls to [tools], which come whole
     * at the end. Thinking is left out.
     *
     * @param choice `auto` leaves it to the model, `any` makes it call a tool and `none` keeps it to text.
     * @param parallel whether it may call several tools at once.
     * @param onText everything written so far, and whether that is all of it.
     */
    suspend fun chat(messages: JsonArray, tools: JsonArray, choice: String = "auto", parallel: Boolean = false, onText: (String, Boolean) -> Unit = { _, _ -> }): Reply {
        val body = buildJsonObject {
            put("model", CHAT_MODEL)
            // The least there is: the model always thinks, and somebody is waiting.
            put("reasoning_effort", "low")
            put("max_tokens", MAX_REPLY_TOKENS)
            put("stream", true)
            put("messages", messages)
            put("tools", tools)
            put("tool_choice", choice)
            put("parallel_tool_calls", parallel)
        }
        val text = StringBuilder()
        val calls = sortedMapOf<Int, ToolCall>()
        var said = false
        fun finishText() {
            if (!said && text.isNotBlank()) onText(text.toString().trim(), true)
            said = said || text.isNotBlank()
        }
        stream("/v1/chat/completions", body) { event ->
            val delta = event["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject ?: return@stream
            delta["content"]?.text()?.takeIf { it.isNotEmpty() }?.let {
                text.append(it)
                if (!said && text.isNotBlank()) onText(text.toString().trim(), false)
            }
            (delta["tool_calls"] as? JsonArray)?.forEach { item ->
                // Words come before the call, so by now they are all there.
                finishText()
                val call = item.jsonObject
                val function = call["function"]?.jsonObject
                val index = call["index"]?.jsonPrimitive?.intOrNull ?: 0
                val before = calls[index]
                calls[index] = ToolCall(
                    call["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() && it != "null" } ?: before?.id.orEmpty(),
                    function?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: before?.name.orEmpty(),
                    before?.arguments.orEmpty() + function?.get("arguments")?.arguments().orEmpty(),
                )
            }
        }
        finishText()
        return Reply(text.toString().trim(), calls.values.toList())
    }

    /** Usually JSON inside a string, but allowed to be the object itself. */
    private fun JsonElement.arguments() = if (this is JsonPrimitive) contentOrNull else toString()

    /** Content is plain text, or a list of blocks where only some are part of the answer. */
    private fun JsonElement.text(): String? = when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonArray -> filter { (it.jsonObject["type"] as? JsonPrimitive)?.contentOrNull == "text" }
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
        else -> null
    }

    /** Streams speech, giving [onAudio] base64 chunks of 32-bit float samples, mono, at 24 kHz. */
    suspend fun speech(text: String, onAudio: suspend (String) -> Unit) {
        val body = buildJsonObject {
            put("model", SPEECH_MODEL)
            put("input", text)
            put("voice_id", COACH_VOICE)
            put("language", "pt")
            put("response_format", "pcm")
            put("stream", true)
        }
        stream("/v1/audio/speech", body) { event ->
            event["audio_data"]?.jsonPrimitive?.contentOrNull?.let { onAudio(it) }
        }
    }

    suspend fun listen(listener: WebSocketListener): WebSocket {
        val request = Request.Builder()
            .url("${door.url}/v1/audio/transcriptions/realtime?model=$LISTEN_MODEL")
            .header("Authorization", "Bearer ${door.token()}")
            .build()
        return http.newWebSocket(request, listener)
    }

    private suspend fun stream(path: String, body: JsonObject, onEvent: suspend (JsonObject) -> Unit) {
        val request = Request.Builder()
            .url(door.url + path)
            .header("Authorization", "Bearer ${door.token()}")
            .post(body.toString().toRequestBody(JsonType))
            .build()
        withContext(Dispatchers.IO) {
            http.newCall(request).await().use { response ->
                if (!response.isSuccessful) throw IOException("$path answered ${response.code}")
                val source = response.body.source()
                try {
                    while (true) {
                        ensureActive()
                        val line = source.readUtf8Line() ?: throw IOException("$path stopped halfway")
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val event = Json.parseToJsonElement(data).jsonObject
                        onEvent(event)
                        if ((event["type"] as? JsonPrimitive)?.contentOrNull == "speech.audio.done") break
                    }
                } catch (e: SerializationException) {
                    throw IOException("$path sent something unreadable", e)
                }
            }
        }
    }

    companion object {
        internal val JsonType = "application/json".toMediaType()
        internal val Http by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
        }

        /** Null when this build has neither a server nor a test key: the app then asks its own questions. */
        fun connect(session: SessionStore): Mistral? = when {
            BuildConfig.SERVER_URL.isNotBlank() -> Mistral(ServerDoor(BuildConfig.SERVER_URL.trimEnd('/'), session, Http))
            BuildConfig.MISTRAL_TEST_KEY.isNotBlank() -> Mistral(TestKeyDoor)
            else -> null
        }
    }
}

private object TestKeyDoor : Door {
    override val url = "https://api.mistral.ai"
    override suspend fun token() = BuildConfig.MISTRAL_TEST_KEY
}

/** Our server, which trades the Google login for a token of its own the first time it is needed. */
class ServerDoor(override val url: String, private val session: SessionStore, private val http: OkHttpClient) : Door {
    override fun expired() {
        session.serverToken = null
    }

    override suspend fun token(): String {
        session.serverToken?.let { return it }
        val login = buildJsonObject {
            val google = session.googleIdToken
            when {
                google != null -> put("googleIdToken", google)
                BuildConfig.DEBUG -> put("dev", true)
                else -> throw IOException("Signed in before there was a server")
            }
        }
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

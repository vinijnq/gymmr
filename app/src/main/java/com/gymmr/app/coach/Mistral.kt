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

const val CHAT_MODEL = "mistral-5-nano"
const val SPEECH_MODEL = "voxtral-mini-tts-3-1"
const val LISTEN_MODEL = "voxtral-mini-transcribe-realtime-3-1"

/** Gabriela, the only preset voice whose language is Portuguese. */
const val COACH_VOICE = "voice_480"

/** Where Mistral answers, and with which credentials. */
interface Door {
    val url: String

    /** @throws IOException if there is no way to get one. */
    suspend fun token(): String
}

/**
 * Mistral's API. Our server speaks the same protocol, so whether there is one in between only changes the [door].
 */
class Mistral(private val door: Door, private val http: OkHttpClient = Http) {

    /** Streams an answer that follows [schema], giving [onPiece] the text as it comes. Thinking is left out. */
    suspend fun chat(messages: JsonArray, schema: JsonObject, onPiece: (String) -> Unit) {
        val body = buildJsonObject {
            put("model", CHAT_MODEL)
            put("reasoning_effort", "low")
            put("max_tokens", 3000)
            put("stream", true)
            put("messages", messages)
            putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "turn")
                    put("strict", true)
                    put("schema", schema)
                }
            }
        }
        stream("/v1/chat/completions", body) { event ->
            val content = event["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject?.get("content")
            content?.text()?.takeIf { it.isNotEmpty() }?.let(onPiece)
        }
    }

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
        private val JsonType = "application/json".toMediaType()
        private val Http by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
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

private suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting ->
    waiting.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, unused, _ -> unused.close() }
        override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
    })
}

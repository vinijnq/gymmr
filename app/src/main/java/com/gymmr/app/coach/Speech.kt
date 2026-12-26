package com.gymmr.app.coach

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/** Makes the sound. Both return once it was all heard, and cancelling cuts it short. */
interface Player {
    suspend fun recording(file: File)

    /** @param samples 16 bits each, one channel, never half of one. */
    suspend fun samples(rate: Int, samples: ReceiveChannel<ByteArray>)
}

/**
 * The coach out loud. Our server answers with a recording for the lines that are the same for everybody, and
 * otherwise with the samples as they are made, which play as they come. Either way it is kept on the [shelf] for the
 * next time. An answer of the AI is said while it is still being written, and not kept.
 */
class Speech(private val door: Door, private val shelf: Shelf, private val player: Player, private val http: OkHttpClient = Http) {
    private var lines: Map<String, List<String>>? = null
    private val last = mutableMapOf<String, String>()

    /**
     * Says [pieces] as they are written, all in one go with the server. If it does not pick up, they are said the usual
     * way once they are all here.
     *
     * @param onStart there is something to hear, and it plays when this returns.
     */
    suspend fun tell(pieces: ReceiveChannel<String>, voice: CoachVoice, onStart: suspend () -> Unit): Unit = withContext(Dispatchers.IO) {
        val rate = CompletableDeferred<Int>()
        val samples = Channel<ByteArray>(Channel.UNLIMITED)
        val line = http.newWebSocket(request("/v1/audio/live").build(), object : WebSocketListener() {
            private fun over(why: IOException?) {
                rate.completeExceptionally(why ?: IOException("Nothing to hear"))
                samples.close(why)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val start = try {
                    Json.parseToJsonElement(text).jsonObject
                } catch (e: IllegalArgumentException) {
                    return over(IOException("The voice sent something unreadable", e))
                }
                start["by"]?.jsonPrimitive?.contentOrNull?.let { shelf.by = it }
                start["rate"]?.jsonPrimitive?.intOrNull?.let(rate::complete)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                samples.trySend(bytes.toByteArray())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                over(if (code == 1000) null else IOException("The voice hung up: $code $reason"))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = over(IOException("The voice is gone", t))
        })
        fun send(key: String, value: JsonPrimitive) = line.send(buildJsonObject { put(key, value) }.toString())
        try {
            coroutineScope {
                // It goes on even with nobody on the line, for the text to be whole.
                val text = async {
                    val all = mutableListOf<String>()
                    send("voice", JsonPrimitive(voice.id))
                    for (piece in pieces) {
                        all += piece
                        send("text", JsonPrimitive(piece))
                    }
                    send("end", JsonPrimitive(true))
                    all.joinToString(" ")
                }
                val hertz = try {
                    rate.await()
                } catch (e: IOException) {
                    val whole = text.await()
                    if (whole.isNotBlank()) {
                        onStart()
                        say(whole, voice)
                    }
                    return@coroutineScope
                }
                onStart()
                player.samples(hertz, samples)
            }
        } finally {
            // Hanging up is what tells the server to be quiet. After the end it does nothing.
            line.cancel()
        }
    }

    suspend fun say(text: String, voice: CoachVoice) = withContext(Dispatchers.IO) {
        val kept = shelf.find(text, voice)
        if (kept != null) {
            try {
                return@withContext play(kept)
            } catch (e: IOException) {
                // Damaged, so it is fetched again.
                kept.delete()
            }
        }
        generate(text, voice) { response, draft ->
            val type = response.body.contentType()
            val rate = type?.parameter("rate")?.toIntOrNull()
            when {
                type?.subtype == "mpeg" -> play(recording(response, draft, text, voice))
                type?.subtype == "pcm" && rate != null -> {
                    // Whoever started may not be the one who speaks by the end.
                    val by = shelf.by
                    stream(response.body, rate, draft)
                    shelf.keep(draft, text, voice, "$rate.$SAMPLES", by)
                }
                else -> throw IOException("Speech came as $type")
            }
        }
        Unit
    }

    /** Fetches the lines of a moment that are not on the shelf yet, to be said later without any wait. */
    suspend fun prepare(moment: String, voice: CoachVoice) = withContext(Dispatchers.IO) {
        lines()[moment].orEmpty().filter { shelf.find(it, voice) == null }.forEach { text ->
            generate(text, voice) { response, draft ->
                val type = response.body.contentType()
                val rate = type?.parameter("rate")?.toIntOrNull()
                if (type?.subtype == "mpeg") recording(response, draft, text, voice)
                else if (type?.subtype == "pcm" && rate != null) recording(response, draft, text, voice, "$rate.$SAMPLES")
            }
        }
    }

    private suspend fun generate(text: String, voice: CoachVoice, use: suspend (Response, File) -> Unit) {
        val request = request("/v1/audio/speech").post(
            buildJsonObject {
                put("input", text)
                put("voice", voice.id)
            }.toString().toRequestBody("application/json".toMediaType()),
        ).build()
        http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("Speech answered ${response.code}")
            shelf.by = response.header("x-voice") ?: Shelf.FIRST
            val draft = shelf.draft()
            try {
                use(response, draft)
            } finally {
                draft.delete()
            }
        }
    }

    private fun recording(response: Response, draft: File, text: String, voice: CoachVoice, kind: String = RECORDING): File {
        draft.outputStream().use { response.body.byteStream().copyTo(it) }
        return shelf.keep(draft, text, voice, kind)
    }

    /**
     * One of the lines the server has for a moment, not the same twice in a row. Null if there are none.
     *
     * @param ready only those that are on the shelf in this voice.
     */
    suspend fun pick(moment: String, ready: CoachVoice? = null): String? {
        val options = lines()[moment].orEmpty().filter { ready == null || shelf.find(it, ready) != null }
        return (options - setOfNotNull(last[moment])).ifEmpty { options }.randomOrNull()?.also { last[moment] = it }
    }

    fun forget() = shelf.clear()

    private suspend fun lines(): Map<String, List<String>> = lines ?: withContext(Dispatchers.IO) {
        http.newCall(request("/v1/audio/lines").build()).await().use { response ->
            if (!response.isSuccessful) throw IOException("Lines answered ${response.code}")
            try {
                Json.decodeFromString<Map<String, List<String>>>(response.body.string())
            } catch (e: SerializationException) {
                throw IOException("The lines are unreadable", e)
            }
        }
    }.also { lines = it }

    private suspend fun request(path: String) = Request.Builder().url(door.url + path).header("Authorization", "Bearer ${door.token()}")

    private suspend fun play(file: File) {
        if (file.extension == RECORDING) return player.recording(file)
        val rate = file.nameWithoutExtension.substringAfterLast('.').toIntOrNull() ?: throw IOException("No rate")
        val samples = Channel<ByteArray>(1)
        samples.send(file.readBytes())
        samples.close()
        player.samples(rate, samples)
    }

    /** Plays while it is still coming, and writes it down on the way. */
    private suspend fun stream(body: ResponseBody, rate: Int, draft: File) = coroutineScope {
        val samples = Channel<ByteArray>(Channel.UNLIMITED)
        launch { player.samples(rate, samples) }
        try {
            draft.outputStream().use { out ->
                val source = body.byteStream()
                val chunk = ByteArray(CHUNK)
                var held = 0
                while (true) {
                    ensureActive()
                    val size = source.read(chunk, held, CHUNK - held)
                    if (size < 0) break
                    // A sample is two bytes, and the network may well stop between them.
                    val ready = held + size
                    held = ready % 2
                    out.write(chunk, 0, ready - held)
                    if (ready > held) samples.send(chunk.copyOf(ready - held))
                    if (held == 1) chunk[0] = chunk[ready - 1]
                }
            }
        } finally {
            samples.close()
        }
    }

    private companion object {
        const val RECORDING = "mp3"
        const val SAMPLES = "pcm"
        const val CHUNK = 8_192
        val Http by lazy { OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build() }
    }
}

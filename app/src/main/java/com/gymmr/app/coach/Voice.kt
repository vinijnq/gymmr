package com.gymmr.app.coach

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Says things out loud and writes down what it hears. */
interface Voice {
    /** Returns once everything was said. Cancelling it cuts the sentence short. */
    suspend fun say(text: String)

    /**
     * Writes down what the person says until [stop] is called, giving [onText] the words so far.
     * The microphone permission has to be there already.
     *
     * @return everything that was said.
     */
    suspend fun listen(onText: (String) -> Unit): String

    fun stop()
}

class MistralVoice(private val mistral: Mistral) : Voice {
    @Volatile
    private var recording: AtomicBoolean? = null

    override suspend fun say(text: String) = coroutineScope {
        val chunks = Channel<FloatArray>(Channel.UNLIMITED)
        launch {
            try {
                mistral.speech(text) { chunks.send(it.samples()) }
            } finally {
                chunks.close()
            }
        }
        withContext(Dispatchers.IO) { play(chunks) }
    }

    private suspend fun play(chunks: Channel<FloatArray>) {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(SPEECH_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val smallest = AudioTrack.getMinBufferSize(SPEECH_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(smallest, SPEECH_RATE * Float.SIZE_BYTES / 2))
            .build()
        var written = 0
        try {
            track.play()
            for (samples in chunks) {
                // Small bites, so that cutting it short does not have to wait for a whole chunk.
                for (from in samples.indices step BITE) {
                    val size = minOf(BITE, samples.size - from)
                    track.write(samples, from, size, AudioTrack.WRITE_BLOCKING)
                    written += size
                    delay(1)
                }
            }
            track.stop()
            val end = System.nanoTime() + 3_000_000_000
            while (track.playbackHeadPosition < written && System.nanoTime() < end) delay(40)
        } finally {
            withContext(NonCancellable) {
                track.pause()
                track.flush()
                track.release()
            }
        }
    }

    override fun stop() {
        recording?.set(false)
    }

    // The screen only offers the microphone once it has the permission.
    @SuppressLint("MissingPermission")
    override suspend fun listen(onText: (String) -> Unit): String = coroutineScope {
        val on = AtomicBoolean(true).also { recording = it }
        val ready = CompletableDeferred<Unit>()
        val all = CompletableDeferred<String>()
        val heard = StringBuilder()
        val socket = mistral.listen(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = Json.parseToJsonElement(text).jsonObject
                when (event["type"]?.jsonPrimitive?.contentOrNull) {
                    "session.created" -> webSocket.send(Setup.toString())
                    "session.updated" -> ready.complete(Unit)
                    "transcription.text.delta" -> onText(heard.append(event["text"]?.jsonPrimitive?.contentOrNull.orEmpty()).toString().trim())
                    "transcription.done" -> all.complete(event["text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim())
                    "error" -> fail(IOException("Listening failed"))
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = fail(IOException("Listening failed", t))
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = fail(IOException("Listening ended early: $code"))

            private fun fail(error: IOException) {
                ready.completeExceptionally(error)
                all.completeExceptionally(error)
                on.set(false)
            }
        })
        try {
            // Recording starts right away, and what is said before the connection is up goes as soon as it is.
            val audio = Channel<ByteArray>(Channel.UNLIMITED)
            launch(Dispatchers.IO) { record(on, audio) }
            withTimeout(CONNECT_MILLIS) { ready.await() }
            for (chunk in audio) {
                socket.send(
                    buildJsonObject {
                        put("type", "input_audio.append")
                        put("audio", Base64.encodeToString(chunk, Base64.NO_WRAP))
                    }.toString(),
                )
            }
            socket.send("""{"type":"input_audio.end"}""")
            withTimeout(FINISH_MILLIS) { all.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw IOException("Listening took too long", e)
        } finally {
            on.set(false)
            socket.close(1000, null)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun record(on: AtomicBoolean, audio: Channel<ByteArray>) {
        val smallest = AudioRecord.getMinBufferSize(LISTEN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val microphone = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, LISTEN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(smallest, CHUNK * 4),
        )
        try {
            if (microphone.state != AudioRecord.STATE_INITIALIZED) throw IOException("No microphone")
            microphone.startRecording()
            val end = System.nanoTime() + LONGEST_NANOS
            val chunk = ByteArray(CHUNK)
            while (on.get() && System.nanoTime() < end) {
                val size = microphone.read(chunk, 0, CHUNK)
                if (size < 0) throw IOException("The microphone stopped: $size")
                audio.send(chunk.copyOf(size))
            }
        } finally {
            microphone.release()
            audio.close()
        }
    }

    private companion object {
        const val SPEECH_RATE = 24_000
        const val BITE = 2_400
        const val LISTEN_RATE = 16_000

        /** A tenth of a second. */
        const val CHUNK = LISTEN_RATE / 10 * 2
        const val CONNECT_MILLIS = 8_000L
        const val FINISH_MILLIS = 8_000L
        const val LONGEST_NANOS = 120_000_000_000

        /** Words the model may otherwise mishear. */
        val Jargon = listOf(
            "supino", "agachamento", "levantamento terra", "leg press", "puxada", "remada", "desenvolvimento", "crossover",
            "bíceps", "tríceps", "panturrilha", "glúteo", "ABC", "ABCDE", "full body", "whey", "creatina", "manguito", "hérnia",
        )

        val Setup: JsonObject = buildJsonObject {
            put("type", "session.update")
            putJsonObject("session") {
                putJsonObject("audio_format") {
                    put("encoding", "pcm_s16le")
                    put("sample_rate", LISTEN_RATE)
                }
                put("target_streaming_delay_ms", 480)
                put("language", "pt")
                putJsonArray("context_bias") { Jargon.forEach { add(it) } }
            }
        }

        fun String.samples(): FloatArray {
            val floats = ByteBuffer.wrap(Base64.decode(this, Base64.DEFAULT)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(floats.remaining()).also(floats::get)
        }
    }
}

package com.gymmr.app.coach

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.toList
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Says things out loud and writes down what it hears. */
interface Voice {
    /** Whether it can talk, and not only listen. */
    val speaks: Boolean get() = true

    /** Returns once everything was said. Cancelling it cuts the sentence short. */
    suspend fun say(text: String, voice: CoachVoice)

    /**
     * Says an answer whose [pieces] are still being written, and returns once they are over and heard.
     *
     * @param onStart there is something to hear, and it plays when this returns.
     */
    suspend fun tell(pieces: ReceiveChannel<String>, voice: CoachVoice, onStart: suspend () -> Unit) {
        val text = pieces.toList().joinToString(" ")
        if (text.isBlank()) return
        onStart()
        say(text, voice)
    }

    /**
     * Says one of the lines the server has for [moment], or nothing if it has none.
     *
     * @param ready only one that is on the phone already, and so starts at once.
     */
    suspend fun cue(moment: String, voice: CoachVoice, ready: Boolean = false)

    /** Gets every line for [moment] onto the phone, without a sound. */
    suspend fun prepare(moment: String, voice: CoachVoice)

    /**
     * Records what the person says until [stop] is called, and only then has it written down.
     * The microphone permission has to be there already.
     *
     * @param onOver the recording is over and the words are on their way.
     * @return everything that was said, or nothing if there was nothing to hear.
     */
    suspend fun listen(onOver: () -> Unit): String

    fun stop()

    /** Drops everything it kept of what was said. */
    fun forget()
}

/** The voice and the ears, by way of our server. */
class CoachSenses(private val ai: AiApi, private val speech: Speech?) : Voice {
    @Volatile
    private var recording: AtomicBoolean? = null

    override val speaks get() = speech != null

    override suspend fun say(text: String, voice: CoachVoice) {
        speech?.say(text, voice)
    }

    override suspend fun tell(pieces: ReceiveChannel<String>, voice: CoachVoice, onStart: suspend () -> Unit) {
        speech?.tell(pieces, voice, onStart)
    }

    override suspend fun cue(moment: String, voice: CoachVoice, ready: Boolean) {
        speech?.pick(moment, voice.takeIf { ready })?.let { speech.say(it, voice) }
    }

    override suspend fun prepare(moment: String, voice: CoachVoice) {
        speech?.prepare(moment, voice)
    }

    override fun forget() {
        speech?.forget()
    }

    override fun stop() {
        recording?.set(false)
    }

    override suspend fun listen(onOver: () -> Unit): String {
        val on = AtomicBoolean(true).also { recording = it }
        val sound = try {
            withContext(Dispatchers.IO) { record(on) }
        } finally {
            on.set(false)
        }
        // A slip of the finger is not worth a request.
        if (sound.size < SHORTEST) return ""
        onOver()
        return ai.transcribe(wav(sound))
    }

    // The screen only offers the microphone once it has the permission.
    @SuppressLint("MissingPermission")
    private suspend fun record(on: AtomicBoolean): ByteArray {
        val smallest = AudioRecord.getMinBufferSize(LISTEN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val microphone = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, LISTEN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(smallest, CHUNK * 4),
        )
        val sound = ByteArrayOutputStream()
        try {
            if (microphone.state != AudioRecord.STATE_INITIALIZED) throw IOException("No microphone")
            microphone.startRecording()
            val end = System.nanoTime() + LONGEST_NANOS
            val chunk = ByteArray(CHUNK)
            while (on.get() && System.nanoTime() < end) {
                coroutineContext.ensureActive()
                val size = microphone.read(chunk, 0, CHUNK)
                if (size < 0) throw IOException("The microphone stopped: $size")
                sound.write(chunk, 0, size)
            }
        } finally {
            microphone.release()
        }
        return sound.toByteArray()
    }

    internal companion object {
        const val LISTEN_RATE = 16_000

        /** A tenth of a second. */
        const val CHUNK = LISTEN_RATE / 10 * 2
        const val SHORTEST = CHUNK * 4

        /** A little under what the server takes. */
        const val LONGEST_NANOS = 540_000_000_000

        /** Puts a header on [sound], or nobody would know how to play it. */
        fun wav(sound: ByteArray): ByteArray = ByteBuffer.allocate(44 + sound.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + sound.size).put("WAVE".toByteArray())
            put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(LISTEN_RATE).putInt(LISTEN_RATE * 2).putShort(2).putShort(16)
            put("data".toByteArray()).putInt(sound.size).put(sound)
        }.array()
    }
}

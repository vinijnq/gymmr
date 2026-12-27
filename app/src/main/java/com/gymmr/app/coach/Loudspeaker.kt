package com.gymmr.app.coach

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** The phone's own. The music of another app goes on, quieter for as long as there is something to say. */
class Loudspeaker(context: Context) : Player {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val later = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val quieter = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener({}, later).build()
    private val release = Runnable { audio.abandonAudioFocusRequest(quieter) }
    private var talking = 0

    /** Says nothing at all when Android refuses, which it does during a phone call. */
    private suspend fun over(play: suspend () -> Unit) {
        synchronized(this) {
            later.removeCallbacks(release)
            if (audio.requestAudioFocus(quieter) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
            talking++
        }
        try {
            play()
        } finally {
            // Several lines in a row are one speech, or the music would jump up and down between them.
            synchronized(this) { if (--talking == 0) later.postDelayed(release, BREATH_MILLIS) }
        }
    }

    override suspend fun recording(file: File) = over {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attributes)
            player.setDataSource(file.path)
            player.prepare()
            suspendCancellableCoroutine { waiting ->
                player.setOnCompletionListener { if (waiting.isActive) waiting.resume(Unit) }
                player.setOnErrorListener { _, what, _ ->
                    if (waiting.isActive) waiting.resumeWithException(IOException("Could not play: $what"))
                    true
                }
                player.start()
            }
        } finally {
            player.release()
        }
    }

    override suspend fun samples(rate: Int, samples: ReceiveChannel<ByteArray>) = over {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(rate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val smallest = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(smallest, rate * SAMPLE / 2))
            .build()
        // Small bites, a tenth of a second, so that cutting it short does not have to wait for a whole chunk.
        val bite = rate / 10 * SAMPLE
        var written = 0
        try {
            track.play()
            for (chunk in samples) {
                for (from in chunk.indices step bite) {
                    val size = minOf(bite, chunk.size - from)
                    track.write(chunk, from, size, AudioTrack.WRITE_BLOCKING)
                    written += size / SAMPLE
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

    private companion object {
        /** Bytes in one. */
        const val SAMPLE = 2
        const val BREATH_MILLIS = 700L
    }
}

package com.gymmr.app.coach

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the microphone is up to: taking in what is said, or waiting for it in words. */
enum class Ear { Open, Writing }

/** The mouth and the ears of a coach: one thing said at a time, and never while listening. */
class Talk(private val voice: Voice?, private val scope: CoroutineScope, private val store: AthleteStore) {
    /** Null when nobody is talking to it. */
    var ear by mutableStateOf<Ear?>(null)
        private set

    /** What went wrong the last time it listened, in words for the person. */
    var deaf by mutableStateOf<String?>(null)
        private set

    /** Whether it can listen. */
    val able get() = voice != null
    val speaks get() = voice?.speaks == true

    private var speech: Job? = null
    private var listening: Job? = null

    /** Whether what is being said is an answer, which nothing but another answer may cut short. */
    private var answering = false

    /** @param text with how to say it, see [Feeling]. */
    fun say(text: String) = speak(answer = true) { it.say(text, store.voice) }

    /** Fills the silence while the answer is on its way. It only speaks if it can right now, and the answer cuts it short. */
    fun fill(moment: String) = speak(answer = false) { it.cue(moment, store.voice, ready = true) }

    /** Says the server's lines for these [moments], unless there is something better to listen to. */
    fun announce(moments: List<String>) {
        if (moments.isEmpty() || ear != null || (answering && speech?.isActive == true)) return
        speak(answer = false) { voice -> moments.forEach { voice.cue(it, store.voice) } }
    }

    /** Gets the lines for [moment] onto the phone, for [fill] to have them at once. */
    fun prepare(moment: String) {
        val voice = voice?.takeIf { it.speaks } ?: return
        if (store.muted) return
        scope.launch {
            try {
                voice.prepare(moment, store.voice)
            } catch (e: IOException) {
                Log.w(TAG, "Could not get ready to speak", e)
            }
        }
    }

    private fun speak(answer: Boolean, what: suspend (Voice) -> Unit) {
        val voice = voice?.takeIf { it.speaks } ?: return
        if (store.muted) return
        speech?.cancel()
        answering = answer
        speech = scope.launch {
            try {
                what(voice)
            } catch (e: IOException) {
                // It is all written on the screen anyway.
                Log.w(TAG, "Could not speak", e)
            }
        }
    }

    fun quiet() {
        speech?.cancel()
    }

    fun listen(onHeard: (String) -> Unit) {
        val voice = voice ?: return
        if (ear != null) return
        speech?.cancel()
        deaf = null
        ear = Ear.Open
        listening = scope.launch {
            try {
                val said = voice.listen { if (ear != null) ear = Ear.Writing }
                ear = null
                if (said.isBlank()) deaf = UNHEARD else onHeard(said)
            } catch (e: IOException) {
                Log.w(TAG, "Could not listen", e)
                deaf = if (e.silence == Silence.Lost) UNHEARD else "${e.silence.text} Dá pra escrever."
            } finally {
                ear = null
            }
        }
    }

    /** Done talking: whatever was heard goes on. */
    fun finish() {
        voice?.stop()
    }

    fun cancel() {
        listening?.cancel()
        voice?.stop()
        ear = null
    }

    fun hush() {
        quiet()
        cancel()
    }

    private companion object {
        const val TAG = "Talk"
        const val UNHEARD = "Não consegui te ouvir. Tenta de novo ou escreve."
    }
}

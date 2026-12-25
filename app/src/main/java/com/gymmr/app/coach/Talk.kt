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

/** The mouth and the ears of a coach: one thing said at a time, and never while listening. */
class Talk(private val voice: Voice?, private val scope: CoroutineScope, private val store: AthleteStore) {
    /** What the microphone has picked up so far, or null when it is off. */
    var hearing by mutableStateOf<String?>(null)
        private set

    /** Something went wrong with the microphone and the person should know. */
    var deaf by mutableStateOf(false)
        private set

    /** Whether it can listen. */
    val able get() = voice != null
    val speaks get() = voice?.speaks == true

    private var speech: Job? = null
    private var ear: Job? = null

    /** Whether what is being said is an answer, which nothing but another answer may cut short. */
    private var answering = false

    /** @param text with how to say it, see [Feeling]. */
    fun say(text: String) = speak(answer = true) { it.say(text, store.voice) }

    /** Fills the silence while the answer is on its way. It only speaks if it can right now, and the answer cuts it short. */
    fun fill(moment: String) = speak(answer = false) { it.cue(moment, store.voice, ready = true) }

    /** Says the server's lines for these [moments], unless there is something better to listen to. */
    fun announce(moments: List<String>) {
        if (moments.isEmpty() || hearing != null || (answering && speech?.isActive == true)) return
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
        if (hearing != null) return
        speech?.cancel()
        deaf = false
        hearing = ""
        ear = scope.launch {
            try {
                val said = voice.listen { if (hearing != null) hearing = it }
                hearing = null
                onHeard(said)
            } catch (e: IOException) {
                Log.w(TAG, "Could not listen", e)
                deaf = true
            } finally {
                hearing = null
            }
        }
    }

    /** Done talking: whatever was heard goes on. */
    fun finish() {
        voice?.stop()
    }

    fun cancel() {
        ear?.cancel()
        voice?.stop()
        hearing = null
    }

    fun hush() {
        quiet()
        cancel()
    }

    private companion object {
        const val TAG = "Talk"
    }
}

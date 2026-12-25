package com.gymmr.app.coach

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The mouth and the ears of a coach: one thing said at a time, and never while listening. */
class Talk(private val voice: Voice?, private val scope: CoroutineScope, private val muted: () -> Boolean) {
    /** What the microphone has picked up so far, or null when it is off. */
    var hearing by mutableStateOf<String?>(null)
        private set

    /** Something went wrong with the microphone and the person should know. */
    var deaf by mutableStateOf(false)
        private set

    val able get() = voice != null

    private var speech: Job? = null
    private var ear: Job? = null

    /** @param text with how to say it, see [Feeling]. */
    fun say(text: String) {
        val voice = voice ?: return
        if (muted()) return
        speech?.cancel()
        speech = scope.launch {
            try {
                voice.say(text)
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

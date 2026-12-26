package com.gymmr.app.coach

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What the microphone is up to: taking in what is said, or waiting for it in words. */
enum class Ear { Open, Writing }

/** An answer on its way to be heard, piece by piece. Nothing of it is heard any more once something else is said. */
class Telling internal constructor(private val pieces: SendChannel<String>) {
    /** @param text with how to say it, see [Feeling]. */
    fun say(text: String) {
        pieces.trySend(text)
    }

    /** There is no more to come. It has to be called, or the answer never ends. */
    fun end() {
        pieces.close()
    }
}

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

    /** Waits for the first piece of an answer. */
    private var waiting: Job? = null

    /** Whether what is being said is an answer, which nothing but another answer may cut short. */
    private var answering = false

    /** @param text with how to say it, see [Feeling]. */
    fun say(text: String) = speak(answer = true) { it.say(text, store.voice) }

    /** Says an answer while it is still being written. What is being said now goes on until the first piece is here. */
    fun tell(): Telling {
        val pieces = Channel<String>(Channel.UNLIMITED)
        waiting?.cancel()
        waiting = scope.launch {
            val first = pieces.receiveCatching().getOrNull() ?: return@launch
            waiting = null
            speak(answer = true) { voice -> inTurn(voice, first, pieces) }
        }
        return Telling(pieces)
    }

    /** Each piece is fetched as soon as it is here, so that there is no gap when its turn comes. */
    private suspend fun inTurn(voice: Voice, first: String, pieces: ReceiveChannel<String>) = coroutineScope {
        val who = store.voice
        var before = launch { voice.say(first, who) }
        for (piece in pieces) {
            val last = before
            before = launch { voice.follow(piece, who) { last.join() } }
        }
    }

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
        quiet()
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
        waiting?.cancel()
        speech?.cancel()
    }

    fun listen(onHeard: (String) -> Unit) {
        val voice = voice ?: return
        if (ear != null) return
        quiet()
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

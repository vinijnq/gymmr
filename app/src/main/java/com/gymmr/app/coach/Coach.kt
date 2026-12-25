package com.gymmr.app.coach

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Note
import com.gymmr.app.athlete.Words
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Runs the conversation. The AI decides what to say and what it understood, this decides what to believe,
 * keeps it, and carries on with plain questions when the AI is out of reach.
 *
 * @param brain null when there is no AI in this build, or the person did not want it.
 */
class Coach(
    private val store: AthleteStore,
    private val brain: Brain?,
    private val voice: Voice?,
    private val scope: CoroutineScope,
) {
    /** What is being said at this very moment, before it becomes a line. */
    var saying by mutableStateOf<String?>(null)
        private set
    var thinking by mutableStateOf(false)
        private set

    /** What the microphone has picked up so far, or null when it is off. */
    var hearing by mutableStateOf<String?>(null)
        private set

    /** Something went wrong with the microphone and the person should know. */
    var deaf by mutableStateOf(false)
        private set

    val conversation get() = store.conversation
    val canListen get() = voice != null && !conversation.scripted
    val canSpeak get() = voice != null && !conversation.scripted
    val hasBrain get() = brain != null

    private var turn: Job? = null
    private var speech: Job? = null
    private var ear: Job? = null

    /** Opens the conversation, or picks it up where it stopped. */
    fun start() {
        if (turn != null) return
        val last = conversation.lines.lastOrNull()
        when {
            brain == null || conversation.scripted ->
                if (last == null || last.speaker != Speaker.Coach) askScripted(first = last == null)
            last == null || last.speaker != Speaker.Coach -> think()
        }
    }

    /** More to talk about, after having finished once. */
    fun resume() {
        store.profile = store.profile.askAgain()
        store.conversation = conversation.copy(finished = false, asking = null, replies = emptyList())
        if (conversation.scripted || brain == null) askScripted() else think()
    }

    /** What the person wrote, said or picked from the suggestions. */
    fun answer(text: String) {
        val said = text.trim().take(MAX_LENGTH)
        if (said.isEmpty() || thinking) return
        val field = conversation.question
        say(Line(Speaker.Athlete, said))
        if (Alarm.hears(said)) care()
        if (!conversation.scripted) return think()
        if (field != null) takeDown(field, said)
        askScripted()
    }

    /** What the person picked on a control, which needs no interpreting. */
    fun <T : Any> answer(field: Field<T>, value: T) {
        if (thinking) return
        store.profile = store.profile.with(field, value)
        say(Line(Speaker.Athlete, "${field.label}: ${field.kind.say(value)}", listOf(field.id)))
        next()
    }

    fun skip() {
        if (thinking) return
        conversation.question?.let { store.profile = store.profile.skip(it) }
        say(Line(Speaker.Athlete, "Prefiro pular essa."))
        next()
    }

    private fun next() = if (conversation.scripted) askScripted() else think()

    /** Gives the AI another chance after it was out of reach. */
    fun tryAgain() {
        store.conversation = conversation.copy(scripted = false)
        think()
    }

    fun mute(muted: Boolean) {
        store.muted = muted
        if (muted) speech?.cancel()
    }

    fun hush() {
        speech?.cancel()
        cancelListening()
    }

    fun listen() {
        val voice = voice ?: return
        if (hearing != null || thinking) return
        speech?.cancel()
        deaf = false
        hearing = ""
        ear = scope.launch {
            try {
                val said = voice.listen { if (hearing != null) hearing = it }
                hearing = null
                answer(said)
            } catch (e: IOException) {
                Log.w(TAG, "Could not listen", e)
                deaf = true
            } finally {
                hearing = null
            }
        }
    }

    /** Done talking: whatever was heard becomes the answer. */
    fun finishListening() {
        voice?.stop()
    }

    fun cancelListening() {
        ear?.cancel()
        voice?.stop()
        hearing = null
    }

    private fun think() {
        val brain = brain ?: return askScripted()
        thinking = true
        turn = scope.launch {
            try {
                val answer = brain.turn(store.profile, conversation.lines, onSay = { saying = it }, onSaid = ::speak)
                accept(answer)
            } catch (e: IOException) {
                Log.w(TAG, "The AI is out of reach", e)
                speech?.cancel()
                saying = null
                store.conversation = conversation.copy(scripted = true)
                askScripted(lostAi = true)
            } finally {
                thinking = false
                saying = null
            }
        }
    }

    private fun accept(answer: Turn) {
        var profile = store.profile
        val learned = mutableListOf<String>()
        answer.learned.forEach { fact ->
            val field = Fields[fact.field] ?: return@forEach
            profile.learn(field, fact.value, fact.sure)?.let {
                profile = it
                learned += field.id
            }
        }
        answer.unknown.mapNotNull { Fields[it] }.filterNot(profile::has).forEach { profile = profile.skip(it) }
        store.profile = profile
        if (learned.isNotEmpty()) noteOnLastAnswer(learned)
        if (answer.urgent) care()
        say(Line(Speaker.Coach, answer.say))
        // Going deeper into an injury is fine. A control for something already settled is not.
        val asking = Fields[answer.asking]?.takeUnless { answer.finished || (profile.sure(it) && !it.isFreeText) }
        store.conversation = conversation.copy(
            asking = asking?.id,
            // Fields with a control of their own do not need suggestions.
            replies = answer.replies.takeIf { asking == null || asking.isFreeText }.orEmpty().takeUnless { answer.finished }.orEmpty(),
            finished = answer.finished || profile.missing.isEmpty(),
        )
    }

    private fun noteOnLastAnswer(learned: List<String>) {
        val at = conversation.lines.indexOfLast { it.speaker == Speaker.Athlete }
        if (at < 0) return
        val lines = conversation.lines.toMutableList()
        lines[at] = lines[at].let { it.copy(learned = (it.learned + learned).distinct()) }
        store.conversation = conversation.copy(lines = lines)
    }

    /** Fixed words, because this is not the place for the AI to improvise. */
    private fun care() {
        store.profile = store.profile.with(Fields.Clear, Clearance.NeedsDoctor)
        if (conversation.lines.takeLast(3).none { it.speaker == Speaker.Care }) say(Line(Speaker.Care, Alarm.ADVICE))
    }

    /** Without the AI, free answers are kept as they were written. */
    private fun takeDown(field: Field<*>, said: String) {
        store.profile = when (field.kind) {
            is Words -> store.profile.with(field.typed<List<String>>(), said.split(',', ';', '\n').map(String::trim).filter(String::isNotEmpty))
            is Note -> store.profile.with(field.typed<String>(), said)
            else -> return
        }
        noteOnLastAnswer(listOf(field.id))
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> Field<*>.typed() = this as Field<T>

    private fun askScripted(first: Boolean = false, lostAi: Boolean = false) {
        val field = store.profile.missing.firstOrNull()
        val opening = when {
            lostAi -> "Perdi a conexão com a IA, mas dá pra seguir. "
            first -> "Vou te fazer umas perguntas rápidas. Pode pular o que quiser. "
            else -> ""
        }
        say(Line(Speaker.Coach, opening + (field?.question ?: "Era isso. Dá uma olhada no resumo.")))
        store.conversation = conversation.copy(scripted = true, asking = field?.id, replies = emptyList(), finished = field == null)
    }

    private fun say(line: Line) {
        store.conversation = conversation.copy(lines = conversation.lines + line)
    }

    private fun speak(text: String) {
        val voice = voice ?: return
        if (store.muted) return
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

    private companion object {
        const val TAG = "Coach"
        const val MAX_LENGTH = 1_200
    }
}

/** Whether a field is answered in the person's own words instead of on a control. */
val Field<*>.isFreeText get() = kind is Words || kind is Note

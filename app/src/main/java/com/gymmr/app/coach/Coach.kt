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
 * Runs the conversation. The AI decides what to say and what it understood, this decides what to believe
 * and keeps it.
 *
 * @param brain null when there is no AI in this build.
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
    val canListen get() = voice != null && !conversation.offline
    val canSpeak get() = voice?.speaks == true

    private var turn: Job? = null
    private var speech: Job? = null
    private var ear: Job? = null

    /** Opens the conversation, or picks it up where it stopped. */
    fun start() {
        if (turn != null || brain == null) return
        val last = conversation.lines.lastOrNull()
        when {
            last == null -> open()
            last.speaker == Speaker.Athlete && !conversation.offline -> think()
        }
    }

    /** More to talk about, after having finished once. */
    fun resume() {
        store.profile = store.profile.askAgain()
        store.conversation = conversation.copy(finished = false, offline = false, asked = emptySet(), from = conversation.lines.size)
        open()
    }

    /**
     * The first words are ours, so they come at once: something the answers so far give away, that a coach
     * would want to know more about.
     */
    private fun open() {
        val topic = nextTopic(store.profile, asked = emptySet())
        if (topic == null) {
            store.conversation = conversation.copy(finished = true, asking = null, replies = emptyList())
            return
        }
        if (conversation.lines.lastOrNull()?.text != topic.opener) say(Line(Speaker.Coach, topic.opener))
        ask(topic)
        speak(Feeling.curious(topic.opener))
    }

    private fun ask(topic: Hunch) {
        store.conversation = conversation.copy(asking = topic.field.id, replies = topic.replies, asked = conversation.asked + topic.field.id)
    }

    /** What the person wrote, said or picked from the suggestions. */
    fun answer(text: String) {
        val said = text.trim().take(MAX_LENGTH)
        if (said.isEmpty() || thinking) return
        say(Line(Speaker.Athlete, said))
        if (Alarm.hears(said)) care()
        think()
    }

    /** What the person picked on a control, which needs no interpreting. */
    fun <T : Any> answer(field: Field<T>, value: T) {
        if (thinking) return
        store.profile = store.profile.with(field, value)
        say(Line(Speaker.Athlete, "${field.label}: ${field.kind.say(value)}", listOf(field.id)))
        think()
    }

    fun skip() {
        if (thinking) return
        conversation.question?.let { store.profile = store.profile.skip(it) }
        say(Line(Speaker.Athlete, "Prefiro pular essa."))
        think()
    }

    /** Gives the AI another chance after it was out of reach. */
    fun tryAgain() {
        if (thinking) return
        store.conversation = conversation.copy(offline = false, lines = conversation.lines.filter { it.text != LOST })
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
        val brain = brain ?: return
        thinking = true
        turn = scope.launch {
            try {
                accept(
                    try {
                        brain.turn(store.profile, conversation, onSay = { saying = it }, onSaid = ::answerAloud)
                    } catch (e: GarbledAnswer) {
                        // It was there and said nonsense, which it seldom does twice.
                        Log.w(TAG, "Asking again", e)
                        saying = null
                        brain.turn(store.profile, conversation, onSay = { saying = it }, onSaid = ::answerAloud)
                    },
                )
            } catch (e: IOException) {
                Log.w(TAG, "The AI is out of reach", e)
                speech?.cancel()
                saying = null
                store.conversation = conversation.copy(offline = true, asking = null, replies = emptyList())
                say(Line(Speaker.Coach, LOST))
            } finally {
                thinking = false
                saying = null
            }
        }
    }

    private fun accept(answer: Turn) {
        var profile = store.profile
        val learned = mutableListOf<String>()
        // A bare "no" is about what was asked. Taken for anything else, it could rule out a surgery nobody asked about.
        val bareNo = conversation.lines.lastOrNull { it.speaker == Speaker.Athlete }?.text.orEmpty().isBareNo()
        answer.learned.forEach { fact ->
            val field = Fields[fact.field] ?: return@forEach
            if (bareNo && field.id != conversation.asking) return@forEach
            profile.learn(field, fact.value, fact.sure)?.let {
                profile = it
                learned += field.id
            }
        }
        // Some questions have no "none" to write down, so a no to them means leaving it be.
        if (bareNo) conversation.question?.takeUnless(profile::has)?.let { profile = profile.skip(it) }
        answer.unknown.mapNotNull { Fields[it] }.filterNot(profile::has).forEach { profile = profile.skip(it) }
        store.profile = profile
        if (learned.isNotEmpty()) noteOnLastAnswer(learned)
        if (answer.urgent) care()
        say(Line(Speaker.Coach, answer.say, spoken = answer.spoken))
        // Going deeper into an injury is fine. A control for something already settled is not.
        val asking = Fields[answer.asking]?.takeUnless { answer.finished || (profile.sure(it) && !it.isFreeText) }
        store.conversation = conversation.copy(
            asking = asking?.id,
            // Fields with a control of their own do not need suggestions.
            replies = answer.replies.takeIf { asking == null || asking.isFreeText }.orEmpty().takeUnless { answer.finished }.orEmpty(),
            asked = conversation.asked + setOfNotNull(asking?.id),
            finished = answer.finished,
        )
        if (!conversation.finished && '?' !in answer.say) leadOn()
    }

    /** The AI answered and then went quiet. A coach would not, so the next question is asked for it. */
    private fun leadOn() {
        val topic = nextTopic(store.profile, conversation.asked).takeIf { conversation.questionsLeft > 0 }
        if (topic == null) {
            store.conversation = conversation.copy(finished = true, asking = null, replies = emptyList())
        } else {
            say(Line(Speaker.Coach, topic.opener))
            ask(topic)
        }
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

    private fun say(line: Line) {
        store.conversation = conversation.copy(lines = conversation.lines + line)
    }

    private fun answerAloud(text: String) {
        val heard = conversation.lines.lastOrNull { it.speaker == Speaker.Athlete }?.text.orEmpty()
        speak(if (Alarm.hears(heard)) Feeling.calm(text) else text)
    }

    private fun speak(text: String) {
        val voice = voice?.takeIf { it.speaks } ?: return
        if (store.muted) return
        speech?.cancel()
        speech = scope.launch {
            try {
                voice.say(text, store.voice)
            } catch (e: IOException) {
                // It is all written on the screen anyway.
                Log.w(TAG, "Could not speak", e)
            }
        }
    }

    private companion object {
        const val TAG = "Coach"
        const val MAX_LENGTH = 20_000
        const val LOST = "Perdi a conexão com a IA. Dá pra tentar de novo ou seguir sem ela."
    }
}

private val BareNo = Regex("""(n|n[aã]o|nada|nenhum|nenhuma|nunca|nem)([\s,.!]+(n[aã]o|nada|nenhum|nenhuma|tenho|tem|mesmo))*[\s.!]*""", RegexOption.IGNORE_CASE)

/** "Não", "nada não", "nenhum": says no to the question, and nothing else. */
internal fun String.isBareNo() = BareNo.matches(trim())

/** Whether a field is answered in the person's own words instead of on a control. */
val Field<*>.isFreeText get() = kind is Words || kind is Note

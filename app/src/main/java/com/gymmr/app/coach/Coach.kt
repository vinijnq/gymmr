package com.gymmr.app.coach

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Learning
import com.gymmr.app.athlete.Note
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Split
import com.gymmr.app.athlete.Words
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * Runs the conversation. The AI takes notes and finds the words, and this decides what to believe, what to
 * ask next and when it is over: when there is nothing left worth asking, or the person had enough.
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
    val canSpeak get() = voice != null

    // About the message being answered, which may take the AI more than one go at the notes.
    private var stopping = false
    private var urgent = false
    private val careful = mutableSetOf<String>()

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
        store.conversation = conversation.copy(offline = false, tries = emptyMap(), later = true)
        open()
    }

    /** Back to the questions, after having asked to stop. */
    fun goOn() {
        if (!thinking) open()
    }

    /** What the last question was about may have been answered somewhere else in the meantime. */
    fun catchUp() {
        if (thinking || conversation.finished || conversation.offline || conversation.asking.isEmpty()) return
        if (conversation.asking.mapNotNull { Fields[it] }.all { store.profile.has(it) || store.profile.skipped(it) }) open()
    }

    /**
     * The first words are ours, so they come at once: something the answers so far give away, that a coach
     * would want to know more about.
     */
    private fun open() {
        val topic = plan(store.profile, conversation.tries.keys, conversation.later).firstOrNull()
        if (topic == null) return finish()
        if (conversation.lines.lastOrNull()?.text != topic.opener) say(Line(Speaker.Coach, topic.opener))
        ask(topic)
        speak("[emotion=curious]" + topic.opener)
    }

    private fun ask(topic: Hunch) {
        val ids = topic.fields.map { it.id }
        store.conversation = conversation.copy(
            asking = ids, finished = false, tries = conversation.tries + ids.associateWith { (conversation.tries[it] ?: 0) + 1 },
            // A field with a control of its own does not need suggestions.
            replies = topic.replies.takeIf { topic.fields.size > 1 || topic.fields.single().isFreeText }.orEmpty(),
        )
    }

    private fun finish() {
        store.conversation = conversation.copy(finished = true, asking = emptyList(), replies = emptyList())
    }

    /** What the person wrote, said or picked from the suggestions. */
    fun answer(text: String) {
        val said = text.trim().take(MAX_LENGTH)
        if (said.isEmpty() || thinking) return
        say(Line(Speaker.Athlete, said))
        if (Alarm.hears(said)) care()
        val denied = if (said.isBareNo()) deny() else null
        think { denied?.let { check(it) } }
    }

    /**
     * A bare "no" means no to all that was asked and to nothing else, which takes no AI to understand. Null
     * when it does take one, and otherwise what went into the profile, in words.
     */
    private fun deny(): List<String>? {
        val asked = pending.ifEmpty { return null }
        if (asked.any { it.no == null && it.kind !is Note }) return null
        val denied = asked.filter { it.no != null }
        var profile = store.profile
        asked.forEach { field -> profile = field.no?.let { profile.learn(field, it, sure = true) } ?: profile.skip(field) }
        store.profile = profile
        if (denied.isNotEmpty()) noteOnLastAnswer(denied.map { it.id })
        return denied.map { "${it.label}: ${profile.say(it)}" }
    }

    /** What the person picked on a control, which needs no interpreting. */
    fun <T : Any> answer(field: Field<T>, value: T) {
        if (thinking) return
        store.profile = store.profile.with(field, value)
        val said = "${field.label}: ${field.kind.say(value)}"
        say(Line(Speaker.Athlete, said, listOf(field.id)))
        think { check(listOf(said)) }
    }

    fun skip() {
        if (thinking) return
        store.profile = pending.fold(store.profile) { profile, field -> profile.skip(field) }
        say(Line(Speaker.Athlete, "Prefiro pular essa."))
        think { check() }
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

    /** What the last question was about and is still open. */
    private val pending get() = conversation.asking.mapNotNull { Fields[it] }.filterNot { store.profile.has(it) || store.profile.skipped(it) }

    private val lastAnswer get() = conversation.lines.lastOrNull { it.speaker == Speaker.Athlete }?.text.orEmpty()

    /** @param checked what came of the answer, when it needs no interpreting. */
    private fun think(checked: () -> Checked? = { null }) {
        val brain = brain ?: return
        thinking = true
        stopping = false
        urgent = Alarm.hears(lastAnswer)
        careful.clear()
        turn = scope.launch {
            suspend fun answer() = brain.turn(store.profile, conversation, checked(), guess(), ::keep, onSay = { saying = it }, onSaid = ::answerAloud)
            try {
                val said = try {
                    answer()
                } catch (e: GarbledAnswer) {
                    // It was there and said nonsense, which it seldom does twice.
                    Log.w(TAG, "Asking again", e)
                    saying = null
                    answer()
                }
                settle(said)
            } catch (e: IOException) {
                Log.w(TAG, "The AI is out of reach", e)
                speech?.cancel()
                saying = null
                store.conversation = conversation.copy(offline = true, replies = emptyList())
                say(Line(Speaker.Coach, LOST))
            } finally {
                thinking = false
                saying = null
            }
        }
    }

    /** Believes what holds up in the notes, and says what became of each one. */
    private fun keep(notes: Notes): Checked {
        var profile = store.profile
        val learned = mutableListOf<String>()
        val refused = mutableListOf<String>()
        // A bare "no" is about what was asked. Taken for anything else, it could rule out a surgery nobody asked about.
        val bareNo = lastAnswer.isBareNo()
        notes.learned.forEach { fact ->
            val field = Fields[fact.field] ?: return@forEach
            if (bareNo && field.id !in conversation.asking) return@forEach
            // What a doctor said is not for the AI to work out. It is asked.
            if (field === Fields.Clear && !fact.sure) return@forEach
            when (val result = profile.take(field, fact.value, fact.sure, replace = field.id in notes.replaces)) {
                is Learning.Kept -> {
                    profile = result.profile
                    learned += field.id
                }
                is Learning.Refused -> refused += "${field.label} (${field.id}): ${result.why}"
                is Learning.Unhealthy -> careful += result.tell
                Learning.Known -> Unit
            }
        }
        // Half an answer, or asking what something means, is not turning the rest down. That is asked once more.
        val turnedDown = lastAnswer.turnsDown() && !lastAnswer.isJustAQuestion()
        notes.unknown.filter { turnedDown || it.hadItsChances }
            .mapNotNull { Fields[it] }.filterNot(profile::has).forEach { profile = profile.skip(it) }
        store.profile = profile
        if (learned.isNotEmpty()) noteOnLastAnswer(learned)
        if (notes.urgent) {
            urgent = true
            care()
        }
        // Ending it by mistake loses everything that was left, and whoever is still answering is still here.
        stopping = stopping || notes.stop && (learned.none { it in conversation.asking } || lastAnswer.saysGoodbye())
        return check(learned.mapNotNull { Fields[it] }.map { "${it.label}: ${profile.say(it)}" }, refused)
    }

    /** People mostly answer what they were asked and nothing else, unless they ask something back. */
    private fun guess(): Checked? {
        if (urgent || conversation.finished) return null
        val settled = if (lastAnswer.asksBack()) store.profile else pending.fold(store.profile) { profile, field -> profile.skip(field) }
        val next = plan(settled, conversation.tries.keys, conversation.later).firstOrNull()
        return Checked(store.profile, listOf("o que ela disse agora"), emptyList(), urgent = false, next, open = emptyList())
    }

    private fun check(saved: List<String> = emptyList(), refused: List<String> = emptyList()): Checked {
        val (profile, next) = outlook()
        return Checked(profile, saved, refused, urgent, next, profile.missing(conversation.later).map { it.label }, careful.toList())
    }

    /** A question gets two chances, and one more for whoever asks what it means. Then it is left alone. */
    private val String.hadItsChances get() = (conversation.tries[this] ?: 0) >= if (lastAnswer.asksBack()) 3 else 2

    /** Where the conversation goes from here. */
    private fun outlook(): Pair<Profile, Hunch?> {
        // Some questions have no "none" to write down, so a no to them means leaving it be.
        val given = pending.filter { it.id.hadItsChances || lastAnswer.isBareNo() }
        val profile = given.fold(store.profile) { all, field -> all.skip(field) }
        // Whoever writes after the goodbye gets an answer, not another round of questions.
        val over = stopping || conversation.finished
        return profile to plan(profile, conversation.tries.keys, conversation.later).firstOrNull().takeUnless { over }
    }

    private fun settle(said: String) {
        val (profile, next) = outlook()
        store.profile = profile
        val written = Feeling.written(said)
        say(Line(Speaker.Coach, written, spoken = said))
        if (next == null) return finish()
        // The AI answered and then went quiet. A coach would not, so the question is asked for it.
        if (!written.asks()) say(Line(Speaker.Coach, next.opener))
        ask(next)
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
        speak(if (Alarm.hears(lastAnswer)) Feeling.calm(text) else text)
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
        const val MAX_LENGTH = 20_000
        const val LOST = "Perdi a conexão com a IA. Dá pra tentar de novo ou seguir sem ela."
    }
}

private val BareNo = Regex("""(n|n[aã]o|nada|nenhum|nenhuma|nunca|nem)([\s,.!]+(n[aã]o|nada|nenhum|nenhuma|tenho|tem|mesmo))*[\s.!]*""", RegexOption.IGNORE_CASE)

/** "Não", "nada não", "nenhum": says no to the question, and nothing else. */
internal fun String.isBareNo() = BareNo.matches(trim())

/** What a "no" to the question of a field writes down, for the ones where it can only mean one thing. */
private val Field<*>.no: JsonElement? get() = when {
    kind is Words -> JsonArray(emptyList())
    this === Fields.Clear -> JsonPrimitive(Clearance.NotChecked.name)
    this === Fields.PastSplit -> JsonPrimitive(Split.None.name)
    else -> null
}

private val Goodbye = Regex(
    """\b(chega|parar|para por aqui|encerra\w*|tchau|fui|depois|por hoje|(tenho|preciso|vou) (que |de |ter que )?(ir|sair|parar|desligar)|(nao|n) quero (mais )?(responder|falar)|(ir|quero) (logo )?(pro|o) (app|resumo))\b""",
)

internal fun String.saysGoodbye() = Goodbye.containsMatchIn(plain())

private fun String.asksBack() = trimEnd().endsWith('?')

private val TurnedDown = Regex(
    """\b((nao|n|nem|sem) (me |faco |tenho )?(sei|sabia|lembro|recordo|ideia|quero|gosto de falar|consigo dizer|vou (dizer|falar|responder))|sei la|sla|depende|mais ou menos|tanto faz|prefiro|pessoal|particular|pula|pular|proxima|passo)\b""",
)

/** Whether it says somewhere that they do not know, or would rather not say. */
internal fun String.turnsDown() = TurnedDown.containsMatchIn(plain())

/** "É pessoal. Pra que tu quer saber?" is not: it says no first. */
private fun String.isJustAQuestion() = asksBack() && trim().dropLast(1).none { it in ".!?" }

private val Asking = Regex("""\?|\b(me )?(conta|diz|fala|explica)\b( pra mim| mais)?( [\p{L}]+)+""", RegexOption.IGNORE_CASE)

/** Whether it leaves the person something to answer: "Me conta o que te fez parar" does too. */
internal fun String.asks() = Asking.containsMatchIn(this)

/** Whether a field is answered in the person's own words instead of on a control. */
val Field<*>.isFreeText get() = kind is Words || kind is Note

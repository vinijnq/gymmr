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
    voice: Voice?,
    private val scope: CoroutineScope,
) {
    /** What is being said at this very moment, before it becomes a line. */
    var saying by mutableStateOf<String?>(null)
        private set
    var thinking by mutableStateOf(false)
        private set

    private val talk = Talk(voice, scope, store)
    val ear get() = talk.ear
    val deaf get() = talk.deaf

    val conversation get() = store.conversation
    val canListen get() = talk.able && !conversation.offline
    val canSpeak get() = talk.speaks

    // About the message being answered, which may take the AI more than one go at the notes.
    private var stopping = false
    private var urgent = false
    private val careful = mutableSetOf<String>()

    private var turn: Job? = null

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
        store.conversation = conversation.copy(offline = false, tries = emptyMap(), aside = emptySet(), back = false)
        open()
    }

    /** Back to the questions, after having asked to stop or been through all of them. */
    fun goOn() {
        if (thinking) return
        if (conversation.back) store.conversation = conversation.copy(aside = emptySet())
        open()
    }

    /** What the last question was about may have been answered somewhere else in the meantime. */
    fun catchUp() {
        if (thinking || conversation.finished || conversation.offline || conversation.asking.isEmpty()) return
        if (conversation.asking.mapNotNull { Fields[it] }.all(store.profile::answered)) open()
    }

    /**
     * The first words are ours, so they come at once: something the answers so far give away, that a coach
     * would want to know more about.
     */
    private fun open() {
        val (now, topic) = conversation.next(store.profile)
        store.conversation = now
        if (topic == null) return finish()
        if (conversation.lines.lastOrNull()?.text != topic.opener) say(Line(Speaker.Coach, topic.opener))
        ask(topic)
        talk.say(Feeling.curious(topic.opener))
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
        val denied = if (said.isBareNo() || said.eatsEverything() && pending.all { it in Food }) deny() else null
        think { denied?.let { check(it) } }
    }

    /**
     * A bare "no" means no to all that was asked and to nothing else, which takes no AI to understand. So does
     * "I eat everything" when that is what was asked. Null
     * when it does take one, and otherwise what went into the profile, in words.
     */
    private fun deny(): List<String>? {
        val asked = pending.ifEmpty { return null }
        if (asked.any { it.no == null && it.noAnswer == null && it.kind !is Note }) return null
        var profile = store.profile
        asked.forEach { field -> profile = field.no?.let { profile.learn(field, it, sure = true) } ?: if (field.noAnswer != null) profile.skip(field) else profile }
        store.profile = profile
        val denied = asked.filter(profile::answered)
        // "Não" says nothing about why somebody is here, so that is still a question.
        putAside(asked - denied.toSet())
        if (denied.isNotEmpty()) noteOnLastAnswer(denied.map { it.id })
        return denied.map { "${it.label}: ${profile.say(it) ?: it.noAnswer}" }
    }

    private fun putAside(fields: List<Field<*>>) {
        if (fields.isNotEmpty()) store.conversation = conversation.copy(aside = conversation.aside + fields.map { it.id })
    }

    /** What the person picked on a control, which needs no interpreting. */
    fun <T : Any> answer(field: Field<T>, value: T) {
        if (thinking) return
        store.profile = store.profile.with(field, value)
        val said = "${field.label}: ${field.kind.say(value)}"
        say(Line(Speaker.Athlete, said, listOf(field.id)))
        think { check(listOf(said)) }
    }

    /** There is none to tell, or they do not know, for a field where that is an answer. */
    fun answerNone(field: Field<*>) {
        if (thinking) return
        store.profile = store.profile.without(field).skip(field)
        val said = "${field.label}: ${field.noAnswer}"
        say(Line(Speaker.Athlete, said, listOf(field.id)))
        think { check(listOf(said)) }
    }

    /** Not now. It comes back at the end. */
    fun skip() {
        if (thinking) return
        putAside(pending)
        say(Line(Speaker.Athlete, "Deixa essa pro final."))
        think { check() }
    }

    /** Gives the AI another chance after it was out of reach. */
    fun tryAgain() {
        if (thinking) return
        store.conversation = conversation.copy(offline = false, lines = conversation.lines.filter { line -> Silence.entries.none { it.toSay == line.text } })
        think()
    }

    fun mute(muted: Boolean) {
        store.muted = muted
        if (muted) talk.quiet()
    }

    fun hush() = talk.hush()

    fun listen() {
        if (!thinking) talk.listen(::answer)
    }

    /** Done talking: whatever was heard becomes the answer. */
    fun finishListening() = talk.finish()
    fun cancelListening() = talk.cancel()

    /** What the last question was about and is still open. */
    private val pending get() = conversation.asking.mapNotNull { Fields[it] }.filterNot { store.profile.answered(it) || it.id in conversation.aside }

    private val lastAnswer get() = conversation.lines.lastOrNull { it.speaker == Speaker.Athlete }?.text.orEmpty()

    /** @param checked what came of the answer, when it needs no interpreting. */
    private fun think(checked: () -> Checked? = { null }) {
        val brain = brain ?: return
        thinking = true
        stopping = false
        urgent = Alarm.hears(lastAnswer)
        careful.clear()
        val aloud = talk.tell()
        turn = scope.launch {
            try {
                settle(brain.turn(store.profile, conversation, checked(), ::keep, onSay = { saying = it }, onSaid = { aloud.say(inMood(it)) }))
            } catch (e: IOException) {
                Log.w(TAG, "The AI is out of reach", e)
                talk.quiet()
                saying = null
                store.conversation = conversation.copy(offline = true, replies = emptyList())
                say(Line(Speaker.Coach, e.silence.toSay))
            } finally {
                aloud.end()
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
        // Turning it down is no answer either, unless there is a way to say there is none. It comes back at the end.
        val turnedDown = lastAnswer.turnsDown() && !lastAnswer.isJustAQuestion()
        val (none, off) = notes.unknown.filter { turnedDown || it.hadItsChances }.mapNotNull { Fields[it] }.filterNot(profile::answered)
            .partition { turnedDown && it.noAnswer != null }
        none.forEach { profile = profile.skip(it) }
        store.profile = profile
        putAside(off)
        if (learned.isNotEmpty()) noteOnLastAnswer(learned)
        if (notes.urgent) {
            urgent = true
            care()
        }
        // Ending it by mistake loses everything that was left, so it takes the person's own words and not just the AI's.
        stopping = stopping || notes.stop && lastAnswer.saysGoodbye()
        return check(learned.mapNotNull { Fields[it] }.map { "${it.label}: ${profile.say(it)}" }, refused)
    }

    private fun check(saved: List<String> = emptyList(), refused: List<String> = emptyList()): Checked {
        val profile = store.profile
        return Checked(profile, saved, refused, urgent, outlook().second, profile.missing().map { it.label }, careful.toList())
    }

    /** A question gets two chances, and one more for whoever asks what it means. Then it waits for the end. */
    private val String.hadItsChances get() = (conversation.tries[this] ?: 0) >= if (lastAnswer.asksBack()) 3 else 2

    /** Where the conversation goes from here. */
    private fun outlook(): Pair<Conversation, Hunch?> {
        val now = conversation.copy(aside = conversation.aside + pending.map { it.id }.filter { it.hadItsChances })
        // Whoever writes after the goodbye gets an answer, not another round of questions.
        val over = stopping || conversation.finished
        return if (over) now to null else now.next(store.profile)
    }

    private fun settle(said: String) {
        val (now, next) = outlook()
        store.conversation = now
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

    /** Whatever mood the AI was in, news that calls for a doctor is given calmly. */
    private fun inMood(text: String) = if (Alarm.hears(lastAnswer)) Feeling.calm(text) else text

    private companion object {
        const val TAG = "Coach"
        const val MAX_LENGTH = 200_000
        val Silence.toSay get() = "$text Dá pra tentar de novo ou seguir sem ela."
    }
}

private val BareNo = Regex("""(n|n[aã]o|nada|nenhum|nenhuma|nunca|nem)([\s,.!]+(n[aã]o|nada|nenhum|nenhuma|tenho|tem|mesmo))*[\s.!]*""", RegexOption.IGNORE_CASE)

/** "Não", "nada não", "nenhum": says no to the question, and nothing else. */
internal fun String.isBareNo() = BareNo.matches(trim())

private val Food = listOf(Fields.Allergies, Fields.WillNotEat)

private val Everything = Regex("""((nada|nenhuma)[\s,.!]+)?(eu )?como (de )?tudo[\s.!]*""")

/** "Como de tudo", and nothing after it that could be an exception. */
internal fun String.eatsEverything() = Everything.matches(trim().plain())

/** What a "no" to the question of a field writes down, for the ones where it can only mean one thing. */
private val Field<*>.no: JsonElement? get() = when {
    kind is Words -> JsonArray(emptyList())
    this === Fields.Clear -> JsonPrimitive(Clearance.NotChecked.name)
    this === Fields.PastSplit -> JsonPrimitive(Split.None.name)
    else -> null
}

private val Goodbye = Regex(
    """\b(chega|cansei|basta|parar|mais tarde|outra hora|amanha|ate (logo|mais)|para por aqui|encerra\w*|tchau|fui|depois|por hoje|(tenho|preciso|vou) (que |de |ter que )?(ir|sair|parar|desligar)|(nao|n) quero (mais )?(responder|falar)|(ir|quero) (logo )?(pro|o) (app|resumo))\b""",
)

internal fun String.saysGoodbye() = Goodbye.containsMatchIn(plain())

private fun String.asksBack() = trimEnd().endsWith('?')

private val TurnedDown = Regex(
    """\b((nao|n|nem|sem) (me |faco |tenho )?(sei|sabia|lembro|recordo|ideia|quero|gosto de falar|consigo dizer|vou (dizer|falar|responder))|sei la|sla|depende|mais ou menos|tanto faz|prefiro|pessoal|particular|pula|pular|proxima|passo)\b""",
)

/** Whether it says somewhere that they do not know, or would rather not say. */
internal fun String.turnsDown() = TurnedDown.containsMatchIn(plain())

/** "É pessoal. Pra que você quer saber?" is not: it says no first. */
private fun String.isJustAQuestion() = asksBack() && trim().dropLast(1).none { it in ".!?" }

private val Asking = Regex("""\?|\b(me )?(conta|diz|fala|explica)\b( pra mim| mais)?( [\p{L}]+)+""", RegexOption.IGNORE_CASE)

/** Whether it leaves the person something to answer: "Me conta o que te fez parar" does too. */
internal fun String.asks() = Asking.containsMatchIn(this)

/** Whether a field is answered in the person's own words instead of on a control. */
val Field<*>.isFreeText get() = kind is Words || kind is Note

package com.gymmr.app.coach

import androidx.test.core.app.ApplicationProvider
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Split
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An answer for the fields that a list is not one of. */
private val Choices = mapOf("whyNow" to "\"Saúde\"", "split" to "\"ABC\"", "job" to "\"Mixed\"", "foodBudget" to "\"Medium\"")

/** What went wrong in real conversations, with a script in the place of the AI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoachTest {
    private val store = AthleteStore(ApplicationProvider.getApplicationContext(), "coach@test")

    /** Takes the notes it is told to, and then asks what it is told to, like a well-behaved model. */
    private class Script : Brain {
        val notes = ArrayDeque<Notes>()
        val fixes = ArrayDeque<Notes>()
        var trouble = IOException("Nothing left")
        val checked = mutableListOf<Checked>()
        var words: ((Checked) -> String)? = null
        override suspend fun turn(
            profile: Profile, conversation: Conversation, checked: Checked?, keep: (Notes) -> Checked,
            onSay: (String) -> Unit, onSaid: (String) -> Unit,
        ): String {
            var result = checked ?: keep(notes.removeFirstOrNull() ?: throw trouble)
            if (result.refused.isNotEmpty()) fixes.removeFirstOrNull()?.let { result = keep(it) }
            this.checked += result
            return words?.invoke(result) ?: result.next?.opener ?: "Fechou, agora vem o resumo."
        }
    }

    private val script = Script()
    private val coach = Coach(store, script, voice = null, CoroutineScope(Dispatchers.Unconfined))
    private val profile get() = store.profile
    private val asking get() = coach.conversation.asking

    private fun begin(screens: Profile = Person.screens()) {
        store.profile = screens
        coach.start()
    }

    private fun fact(field: String, value: String, sure: Boolean = true) = Learned(field, Json.parseToJsonElement(value), sure)
    private fun hear(text: String, vararg learned: Learned, replaces: Set<String> = emptySet(), unknown: List<String> = emptyList(), stop: Boolean = false) {
        script.notes += Notes(learned.toList(), replaces, unknown, stop = stop)
        coach.answer(text)
    }

    /** It used to end after six answers, whatever was missing. */
    @Test
    fun itGoesOnUntilNothingIsMissing() {
        begin()
        var answers = 0
        while (!coach.conversation.finished) {
            assertTrue(profile.missing().isNotEmpty())
            hear("resposta ${answers++}", *asking.map { fact(it, Choices[it] ?: "[]") }.toTypedArray())
        }
        assertEquals(emptyList<Any>(), profile.missing())
        assertEquals(8, answers)
        assertTrue(profile.complete)
        assertEquals(0, coach.conversation.left(profile))
    }

    @Test
    fun nobodyIsAskedForever() {
        begin()
        var answers = 0
        while (!coach.conversation.finished) hear("o jogo ontem, hein ${answers++}")
        // Twice each, once more at the end, and then it is up to the person. It is not over for that.
        assertTrue("$answers", answers in 1..45)
        assertFalse(profile.complete)
        val coachLines = coach.conversation.lines.filter { it.speaker == Speaker.Coach }.map { it.text }
        assertEquals(coachLines.distinct(), coachLines)
        assertTrue(Fields.WhyNow in profile.unknown)
    }

    /** What was answered ahead of time is not asked. */
    @Test
    fun anAnswerThatAlsoCoversTheNextQuestionSkipsIt() {
        begin()
        val next = plan(profile, coach.conversation.tries.keys).first { !it.again }.fields
        hear("tudo de uma vez", *(asking.map { fact(it, if (it == "whyNow") "\"Saúde\"" else "[]") } + next.map { fact(it.id, "[]") }).toTypedArray())
        assertTrue(next.none { it.id in asking })
        assertTrue(next.none { field -> script.checked.last().next!!.fields.any { it == field } })
    }

    @Test
    fun aRefusalSaysWhy() {
        begin()
        hear("treino 5 minutos", fact("minutes", "5"))
        assertTrue(script.checked.last().refused.single().let { "minutes" in it && "15 a 180" in it })
    }

    /** There is nothing for the AI to fix, and the person has to hear it, even if something else was fixed. */
    @Test
    fun anUnhealthyWeightIsTalkedAboutAndNotKept() {
        begin()
        val before = profile[Fields.TargetWeight]
        script.fixes += Notes(listOf(fact("sports", "[]")), urgent = false)
        hear("quero pesar 45 e treinar 5 minutos", fact("targetWeightKg", "45"), fact("minutes", "5"))
        assertEquals(before, profile[Fields.TargetWeight])
        val last = script.checked.last()
        assertEquals(emptyList<String>(), last.refused)
        assertTrue("profissional de saúde" in last.careful.single())
    }

    /** The AI said the person did not know about surgeries, when they had only answered the other half. */
    @Test
    fun halfAnAnswerIsNotTurningTheRestDown() {
        begin()
        hear("saúde, e o calor tá de matar", fact("whyNow", "\"Saúde\""), unknown = listOf("quitBefore"))
        assertEquals(listOf("quitBefore"), asking)
        listOf("sei lá", "n sei", "prefiro não falar", "não lembro direito", "sla kkk", "depende").forEach { assertTrue(it, it.turnsDown()) }
        listOf("nenhum movimento não", "não tenho dor", "a sogra ligou").forEach { assertFalse(it, it.turnsDown()) }
    }

    @Test
    fun turningItDownAndAskingWhyIsStillTurningItDown() {
        begin()
        val first = asking
        hear("Isso é pessoal, prefiro não falar. E pra que você quer saber?", unknown = first)
        assertTrue(first.none { it in asking })
    }

    /** Nobody said anything about a doctor, so that is still a question. */
    @Test
    fun whatADoctorSaidIsNeverGuessed() {
        begin(Person.screens(pains = listOf("Ombro direito, dói no treino")))
        hear("no supino", fact("avoids", "[\"Supino\"]"), fact("clearance", "\"NotChecked\"", sure = false))
        assertFalse(profile.has(Fields.Clear))
        assertTrue("clearance" in asking)
    }

    @Test
    fun anAnswerThatWasNotUnderstoodGetsOneMoreChance() {
        begin()
        val first = asking
        hear("mudando de assunto", fact("sports", "[]"))
        assertEquals(listOf(first.first()), asking)
        assertTrue(script.checked.last().next!!.again)
        hear("o calor tá demais")
        assertTrue(first.first() !in asking)
        assertTrue(first.first() in coach.conversation.aside)
    }

    @Test
    fun askingWhatSomethingMeansIsNotTurningItDown() {
        begin()
        val first = asking
        hear("como assim?", unknown = first)
        assertTrue(first.none { it in coach.conversation.aside })
        assertEquals(first.first(), asking.single())
        hear("tipo o quê?")
        assertEquals("a third chance", first.first(), asking.single())
        hear("sei lá", unknown = first)
        assertTrue(first.all { it in coach.conversation.aside })
    }

    /** The one after a pain is about the doctor. */
    @Test
    fun aBareNoAnswersAllThatWasAskedAndNothingElse() {
        begin(Person.screens(pains = listOf("Ombro direito, dói no treino")))
        assertEquals(listOf("avoids"), asking)
        coach.answer("não")
        assertEquals(emptyList<String>(), profile[Fields.Avoids])
        assertFalse(profile.has(Fields.Surgeries))
        assertEquals(listOf("clearance", "surgeries"), asking)
        coach.answer("nenhum")
        assertEquals(Clearance.NotChecked, profile[Fields.Clear])
        assertEquals(emptyList<String>(), profile[Fields.Surgeries])
        listOf("Não, nada", "nenhuma!", "não tenho").forEach { assertTrue(it, it.isBareNo()) }
        listOf("não sei", "não, mas operei o joelho", "nada de perna").forEach { assertFalse(it, it.isBareNo()) }
    }

    @Test
    fun eatingEverythingAnswersBothQuestionsAboutFood() {
        begin(Person.screens().without(Fields.Allergies))
        while (asking != listOf("allergies", "willNotEat")) coach.skip()
        coach.answer("Como de tudo")
        assertEquals(emptyList<String>(), profile[Fields.Allergies])
        assertEquals(emptyList<String>(), profile[Fields.WillNotEat])
        listOf("eu como de tudo!", "nada, como de tudo", "Como tudo").forEach { assertTrue(it, it.eatsEverything()) }
        listOf("não como tudo", "como de tudo menos peixe", "não como de tudo").forEach { assertFalse(it, it.eatsEverything()) }
    }

    /** The AI understands some of them, and even then it cannot spill over. */
    @Test
    fun aBareNoTheAiReadsStaysInTheQuestion() {
        begin(Person.screens().without(Fields.Cooking).with(Fields.Avoids, emptyList()))
        while (asking != listOf("cooks")) coach.skip()
        hear("não", fact("cooks", "\"Never\""), fact("sports", "[]"))
        assertTrue(profile.has(Fields.Cooking))
        assertNull(profile[Fields.Sports])
    }

    @Test
    fun mentioningOneMoreThingErasesNothing() {
        begin(Person.screens(pains = listOf("Ombro direito, dói no treino")))
        hear("e o joelho tbm", fact("injuries", "[\"Joelho esquerdo\"]"), fact("injuries", "[\"Ombro direito, no supino\"]"))
        assertEquals(listOf("Ombro direito, dói no treino, no supino", "Joelho esquerdo"), profile[Fields.Injuries])
        hear("já sarou tudo", fact("injuries", "[]"))
        assertTrue("replaces" in script.checked.last().refused.single())
        hear("na real era só o joelho", fact("injuries", "[\"Joelho esquerdo\"]"), replaces = setOf("injuries"))
        assertEquals(listOf("Joelho esquerdo"), profile[Fields.Injuries])
    }

    @Test
    fun stoppingEarlyLeavesARoadBack() {
        begin()
        hear("tenho que ir", stop = true)
        assertTrue(coach.conversation.finished)
        assertTrue(script.checked.last().open.isNotEmpty())
        assertFalse(profile.complete)
        val told = Briefing.toSay(coach.conversation, script.checked.last())
        assertTrue("não fala de resumo" in told && "agora vem o resumo" !in told)
        val lines = coach.conversation.lines.size
        hear("valeu!")
        assertTrue(coach.conversation.finished)
        coach.goOn()
        assertFalse(coach.conversation.finished)
        assertTrue(asking.isNotEmpty() && coach.conversation.lines.size > lines)
    }

    /** The AI took a complaint about a phone call for a goodbye, and the rest was never asked. */
    @Test
    fun aComplaintIsNotAGoodbye() {
        begin()
        val answer = fact("quitBefore", "[]")
        hear("nunca larguei. Aliás, a sogra ligou, tô louco pra desligar o celular", answer, stop = true)
        assertFalse(coach.conversation.finished)
        hear("saúde, mas agora tenho que ir", fact("whyNow", "\"Saúde\""), stop = true)
        assertTrue(coach.conversation.finished)
        listOf("chega de pergunta", "quero ir pro app logo", "o ônibus chegou, preciso sair", "por hoje é isso", "não quero mais responder").forEach { assertTrue(it, it.saysGoodbye()) }
    }

    @Test
    fun aSecondQuestionIsNotGluedToTheFirst() {
        begin()
        script.words = { "Fechou. Me conta o que você evita no treino." }
        hear("saúde, nunca larguei", fact("whyNow", "\"Saúde\""), fact("quitBefore", "[]"))
        assertEquals("Fechou. Me conta o que você evita no treino.", coach.conversation.lines.last().text)
        script.words = { "Tranquilo." }
        hear("nada", fact("avoids", "[]"))
        assertTrue(coach.conversation.lines.last().text.endsWith("?"))
        assertEquals("Tranquilo.", coach.conversation.lines.dropLast(1).last().text)
    }

    @Test
    fun whatWasAnsweredInTheProfileMeanwhileIsNotWaitedFor() {
        begin(Person.screens(pains = listOf("Ombro direito, dói no treino")))
        store.profile = profile.with(Fields.Avoids, listOf("Supino"))
        coach.catchUp()
        assertFalse("avoids" in asking)
        assertEquals(asking, plan(profile, setOf("avoids")).first().fields.map { it.id })
    }

    @Test
    fun aTapGoesStraightToTheNextQuestion() {
        begin()
        while (asking != listOf("split")) coach.skip()
        coach.answer(Fields.PastSplit, Split.ABC)
        assertEquals(Split.ABC, profile[Fields.PastSplit])
        assertTrue(script.checked.last().saved.single().endsWith("ABC"))
    }

    @Test
    fun whatIsSkippedComesBackOnceAndIsNeverAnAnswer() {
        begin()
        val open = profile.missing()
        while (!coach.conversation.back) {
            coach.skip()
            if (!coach.conversation.back) assertTrue(asking.none { (coach.conversation.tries[it] ?: 0) > 1 })
        }
        assertEquals(open.first().id, asking.single())
        while (!coach.conversation.finished) coach.skip()
        assertTrue(coach.conversation.tries.values.all { it == 2 })
        assertEquals(open, profile.missing())
        // Going on brings all of them again, and only answers get to the end.
        coach.goOn()
        assertFalse(coach.conversation.finished)
        while (!coach.conversation.finished) hear("tá", *asking.map { fact(it, Choices[it] ?: "[]") }.toTypedArray())
        assertTrue(profile.complete)
    }

    @Test
    fun notKnowingYourLoadsIsAnAnswer() {
        begin(Person.screens().without(Fields.CurrentLifts))
        while (asking != listOf("lifts")) coach.skip()
        coach.answerNone(Fields.CurrentLifts)
        assertFalse(Fields.CurrentLifts in profile.missing())
        assertTrue("Não sei minhas cargas" in script.checked.last().saved.single())
    }

    /** The AI said it was over when nobody had said so. */
    @Test
    fun theAiDoesNotEndItByItself() {
        begin()
        hear("sei lá, pode ser", stop = true)
        assertFalse(coach.conversation.finished)
    }

    @Test
    fun losingTheConnectionKeepsTheQuestion() {
        begin()
        val question = asking
        coach.answer("por saúde")
        assertTrue(coach.conversation.offline)
        assertEquals(question, asking)
        script.notes += Notes(listOf(fact("whyNow", "\"Saúde\"")))
        coach.tryAgain()
        assertEquals("Saúde", profile[Fields.WhyNow])
        assertFalse(coach.conversation.offline)
    }

    /** Each kind of trouble has its own words, and none of them stays in the conversation once it is over. */
    @Test
    fun runningOutOfRequestsIsSaidInItsOwnWords() {
        begin()
        val before = coach.conversation.lines.size
        coach.answer("por saúde")
        val said = listOf("ai_quota", "ai_busy", "quota", "upstream").map { why ->
            script.trouble = AiRefused(why)
            coach.tryAgain()
            assertTrue(coach.conversation.offline)
            assertEquals(before + 2, coach.conversation.lines.size)
            coach.conversation.lines.last().text
        }
        assertEquals(4, said.distinct().size)
        assertTrue(said.first().startsWith("A cota de IA de hoje acabou"))
    }
}

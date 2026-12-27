package com.gymmr.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Lift
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.RepStyle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.athlete.Tone
import com.gymmr.app.athlete.Volume
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.Brain
import com.gymmr.app.coach.CoachVoice
import com.gymmr.app.coach.Conversation
import com.gymmr.app.coach.Learned
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.Checked
import com.gymmr.app.coach.Notes
import com.gymmr.app.coach.Person
import com.gymmr.app.coach.Voice
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Has
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.ui.painting
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SMALL = "pt-rBR-w360dp-h640dp-320dpi"

/** From signing in to a registered gym, with somebody else playing the AI. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class OnboardingTest {
    init {
        // Painted in turn, so that a picture taken is of what is there by then.
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val rafa = Account("Rafa Lima", "rafa@example.com")
    private val store by lazy { AthleteStore(compose.activity, rafa.email) }

    /** What a new start of the app would find. */
    private val saved: AthleteStore
        get() {
            compose.waitForIdle()
            return AthleteStore(compose.activity, rafa.email)
        }
    private val brain = ScriptedBrain()
    private val voice = FakeVoice()

    /** What the AI makes of one message. */
    private class Turn(
        val say: String, val learned: List<Learned> = emptyList(), val replaces: Set<String> = emptySet(), val unknown: List<String> = emptyList(),
        val stop: Boolean = false,
    )

    /** Answers in order. With nothing left to say it is out of reach. */
    private class ScriptedBrain : Brain {
        val turns = ArrayDeque<Turn>()
        val heard = mutableListOf<String?>()
        val checked = mutableListOf<Checked>()
        override suspend fun turn(
            profile: Profile, conversation: Conversation, checked: Checked?, keep: (Notes) -> Checked,
            onSay: (String) -> Unit, onSaid: (String) -> Unit,
        ): String {
            heard += conversation.lines.lastOrNull()?.text
            val turn = turns.removeFirstOrNull() ?: throw IOException("Offline")
            this.checked += checked ?: keep(Notes(turn.learned, turn.replaces, turn.unknown, stop = turn.stop))
            onSaid(turn.say)
            return turn.say
        }
    }

    private class FakeVoice : Voice {
        val said = mutableListOf<String>()
        var over: (() -> Unit)? = null
        var ending = CompletableDeferred<String>()
        val voices = mutableListOf<CoachVoice>()
        override suspend fun say(text: String, voice: CoachVoice) {
            said += text
            voices += voice
        }
        override suspend fun cue(moment: String, voice: CoachVoice, ready: Boolean) = Unit
        override suspend fun prepare(moment: String, voice: CoachVoice) = Unit
        override fun forget() = Unit
        override suspend fun listen(onOver: () -> Unit): String {
            over = onOver
            return ending.await()
        }
        override fun stop() {
            ending.complete("Durmo umas 6 horas")
        }
    }

    private fun fact(field: String, value: String, sure: Boolean = true) = Learned(field, Json.parseToJsonElement(value), sure)

    private fun open(ai: Ai = Ai(brain, voice)) {
        val session = SessionStore(compose.activity).apply { signIn(rafa) }
        compose.setContent { GymmrApp(session, GoogleAuth(webClientId = ""), ai) }
    }

    private fun quickAnswers() = Profile()
        .with(Fields.Goals, listOf(Goal.GainMuscle, Goal.GetStronger)).with(Fields.Age, 28.0).with(Fields.SexField, Sex.Male)
        .with(Fields.Weight, 82.5).with(Fields.Height, 178.0).with(Fields.TimesPerWeek, 4.0)
        .with(Fields.Days, List(7) { if (it == 6) Availability.No else if (it == 5) Availability.Maybe else Availability.Yes })

    private fun snap(name: String) = compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    /** Some muscles show from both sides, and either will do. */
    private fun tapBody(part: String) = compose.onAllNodesWithContentDescription(part).onFirst().performClick()
    private fun tapLabel(label: String) = compose.onNodeWithContentDescription(label).performClick()

    /** A page that fits must not give way under the finger, not even a little. */
    private fun assertNothingScrolls(where: String) {
        compose.waitForIdle()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().forEach {
            assertEquals(where, 0f, it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue(), 0f)
        }
    }

    private fun quickSteps(prefix: String) {
        open()
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        tap("Ganhar massa")
        tap("Ficar mais forte")
        fun shot(name: String) {
            snap("$prefix-$name")
            assertNothingScrolls(name)
        }
        shot("goal")
        tap("Continuar")
        tap("Homem")
        listOf("Idade" to 28f, "Altura" to 178f, "Peso" to 82.5f).forEach { (label, value) ->
            compose.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        }
        shot("you")
        tap("Continuar")
        compose.onNodeWithContentDescription("Peso que quer").performSemanticsAction(SemanticsActions.SetProgress) { it(88f) }
        shot("target")
        tap("Continuar")
        compose.onNodeWithText("Treinar tudo igual").assertIsDisplayed()
        tapBody("Peito")
        tapBody("Costas")
        tapBody("Quadríceps")
        tapBody("Abdômen")
        tapBody("Panturrilha")
        shot("focus")
        tap("Continuar")
        compose.onNodeWithContentDescription("Tempo de treino").performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        shot("experience")
        tap("Continuar")
        compose.onNodeWithText("Não sei minhas cargas").assertIsDisplayed()
        tap("Agachamento")
        tap("Supino")
        compose.onNodeWithContentDescription("Supino reto").performSemanticsAction(SemanticsActions.SetProgress) { it(70f) }
        shot("strength")
        tap("Continuar")
        snap("$prefix-exercises")
        tapLabel("Amo")
        if (prefix == "onboarding") snap("onboarding-squat")
        tapLabel("Odeio")
        if (prefix == "onboarding") snap("onboarding-deadlift")
        tap("Pular")
        compose.onNodeWithContentDescription("Séries").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.onNodeWithContentDescription("Carga").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.onNodeWithText("Carga lá em cima, de 4 a 6 repetições.").assertIsDisplayed()
        shot("style")
        tap("Continuar")
        compose.onNodeWithText("Nada dói").assertIsDisplayed()
        tapBody("Joelho direito")
        tap("Incomoda")
        tapBody("Ombro direito")
        shot("pain")
        tap("Continuar")
        tapLabel("Sábado")
        repeat(2) { tapLabel("Domingo") }
        shot("week")
        tap("Continuar")
        shot("routine")
        tap("Continuar")
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        tap("Lactose")
        tap("Às vezes")
        shot("food")
        tap("Continuar")
        tap("Puxa forte")
        shot("tone")
        tap("Continuar")
        tap("Enzo")
        tapLabel("Ouvir a voz Leandro")
        shot("voice")
        assertEquals(CoachVoice.SPOKEN_SAMPLE to CoachVoice.MaleTwo, voice.said.last() to voice.voices.last())
        tap("Continuar")
        shot("notice")
    }

    @Test
    fun quickAnswersBecomeAProfile() {
        quickSteps("onboarding")
        val profile = saved.profile
        assertTrue(profile.hasQuickAnswers)
        assertEquals(listOf(Goal.GainMuscle, Goal.GetStronger), profile[Fields.Goals])
        assertEquals(82.5, profile[Fields.Weight])
        assertEquals(178.0, profile[Fields.Height])
        assertEquals(Availability.Maybe, profile[Fields.Days]?.get(5))
        assertEquals(Availability.No, profile[Fields.Days]?.get(6))
        assertEquals(88.0, profile[Fields.TargetWeight])
        // Our own arithmetic, so it stays a guess until somebody agrees.
        assertTrue(profile.has(Fields.TargetDate) && !profile.sure(Fields.TargetDate))
        assertEquals(listOf(Muscle.Chest, Muscle.Back, Muscle.Quads, Muscle.Abs, Muscle.Calves), profile[Fields.Priority])
        assertEquals(Lift(BigLift.BenchPress, 70.0, 8), profile[Fields.CurrentLifts]?.find { it.exercise == BigLift.BenchPress })
        assertEquals(4.0, profile[Fields.TimesPerWeek])
        assertEquals(listOf("Joelho direito, incomoda de leve", "Ombro direito, dói no treino"), profile[Fields.Injuries])
        assertEquals(listOf("Lactose"), profile[Fields.Allergies])
        assertEquals(listOf("Supino reto"), profile[Fields.Loves])
        assertEquals(listOf("Agachamento livre"), profile[Fields.Hates])
        assertEquals(Tone.Hard, profile[Fields.CoachTone])
        assertEquals(Volume.Low, profile[Fields.HowMuch])
        assertEquals(RepStyle.Heavy, profile[Fields.HowHeavy])
        assertEquals(60.0, profile[Fields.Minutes])
        // Hearing one is not picking it.
        assertEquals(CoachVoice.MaleOne, saved.voice)
    }

    @Test
    @Config(qualifiers = SMALL)
    fun quickAnswersOnASmallPhone() = quickSteps("small-onboarding")

    @Test
    fun beginnersSkipWhatTheyCannotAnswer() {
        store.profile = quickAnswers().with(Fields.Goals, listOf(Goal.FeelGood))
        store.stage = Stage.You
        open()
        tap("Continuar")
        compose.onNodeWithText("Qual teu foco?").assertIsDisplayed()
        tap("Treinar tudo igual")
        compose.onNodeWithContentDescription("Tempo de treino").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        tap("Continuar")
        compose.onNodeWithText("Onde dói?").assertIsDisplayed()
        tapLabel("Voltar")
        compose.onNodeWithText("Quanto tu já treinou?").assertIsDisplayed()
    }

    @Test
    fun aHurtingChestCallsForADoctorRightAway() {
        store.profile = quickAnswers()
        store.stage = Stage.Pain
        open()
        tapBody("Peito")
        compose.onNodeWithText(Alarm.ADVICE).assertExists()
        tap("Continuar")
        assertEquals(Clearance.NeedsDoctor, saved.profile[Fields.Clear])
    }

    private fun chat(prefix: String) {
        // Everything the screens ask, but for two things the chat then picks up.
        store.profile = Person.screens(pains = listOf("Ombro direito, dói no treino")).without(Fields.Experience).without(Fields.Minutes)
        store.stage = Stage.Notice
        brain.turns += Turn(
            "O ombro te parou, entendi. Ele dói em algum movimento?",
            listOf(fact("trainingMonths", "24"), fact("injuries", """["Ombro direito, desde agosto"]""")),
        )
        open()
        tap("Aceito, bora conversar")
        // It leads with what the answers gave away, before any AI is involved.
        compose.onNodeWithText("Tu marcou ombro direito. Em que movimento dói mais?").assertIsDisplayed()
        compose.onNodeWithText("No supino").assertIsDisplayed()
        snap("$prefix-start")
        compose.onNode(hasSetTextAction()).performTextInput("Treino há 2 anos mas parei por causa do ombro")
        tapLabel("Enviar")
        compose.onNodeWithText("Acima da cabeça").assertIsDisplayed()
        snap(prefix)
    }

    @Test
    fun oneAnswerFillsInTwoFieldsAndPullsTheNextQuestion() {
        chat("chat")
        assertEquals(24.0, saved.profile[Fields.Experience])
        assertEquals(listOf("Ombro direito, dói no treino, desde agosto"), saved.profile[Fields.Injuries])
        assertEquals(2, voice.said.size)
        // It was asked and not answered, so it is still what the question is about.
        assertEquals(listOf("avoids"), saved.conversation.asking)

        // A field with a few answers is picked right there, with no need for the AI to read it.
        brain.turns += Turn("Anotado. Quanto tempo tu tem por treino?", listOf(fact("avoids", """["Desenvolvimento"]""")))
        brain.turns += Turn("Uma hora rende bem. E o que te trouxe pra cá?")
        tap("Acima da cabeça")
        compose.onNodeWithText("60 minutos").performScrollTo().performClick()
        assertEquals(60.0, saved.profile[Fields.Minutes])
        assertEquals("Tempo por treino: 60 minutos", brain.heard.last())
        snap("chat-control")
    }

    @Test
    @Config(qualifiers = SMALL)
    fun chatOnASmallPhone() = chat("small-chat")

    @Test
    fun whatIsSaidOutLoudIsWrittenAndSent() {
        Shadows.shadowOf(compose.activity.application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        brain.turns += Turn("Seis horas é pouco pra crescer. O que te trouxe pra cá?", listOf(fact("sleepHours", "6")))
        open()
        compose.mainClock.autoAdvance = false
        tapLabel("Falar")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Pode falar", substring = true).assertIsDisplayed()
        snap("chat-listening")
        voice.over?.invoke()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Escrevendo o que tu falou").assertIsDisplayed()
        compose.onNodeWithText("Enviar").assertDoesNotExist()
        snap("chat-writing")
        voice.stop()
        compose.mainClock.advanceTimeBy(1500)
        assertEquals("Durmo umas 6 horas", brain.heard.last())
        assertEquals(6.0, saved.profile[Fields.Sleep])
    }

    /** The summary is for a profile that is complete. Whoever leaves early goes on without one. */
    @Test
    fun stoppingEarlyDoesNotOfferTheSummary() {
        store.profile = Person.screens()
        store.conversation = store.conversation.copy(accepted = true)
        store.noticed = NOTICE
        store.stage = Stage.Chat
        brain.turns += Turn("Fechou, a gente segue de onde parou.", stop = true)
        open()
        compose.onNodeWithText("Faltam", substring = true).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("tenho que ir")
        tapLabel("Enviar")
        compose.onNodeWithText("Responder o que falta").assertIsDisplayed()
        snap("chat-stopped")
        compose.onNodeWithText("Ver meu resumo").assertDoesNotExist()
        compose.onNodeWithText("Pronto").assertDoesNotExist()
        tap("Continuar depois")
        assertEquals(Stage.Gym, saved.stage)
        // Back is the chat, and not a summary it never got to.
        tapLabel("Voltar")
        compose.onNodeWithText("Responder o que falta").assertIsDisplayed()
    }

    @Test
    fun theSummaryComesOnceNothingIsMissing() {
        val answers = mapOf("whyNow" to "\"Saúde\"", "split" to "\"ABC\"", "job" to "\"Mixed\"", "foodBudget" to "\"Medium\"")
        store.profile = (Person.screens().missing() - Fields.Avoids).fold(Person.screens()) { profile, field ->
            profile.learn(field, Json.parseToJsonElement(answers[field.id] ?: "[]"), sure = true)!!
        }
        store.stage = Stage.Chat
        brain.turns += Turn("Fechou. Agora vem o teu resumo.")
        open()
        compose.onNodeWithText("Ver meu resumo").assertDoesNotExist()
        tap("Nenhum")
        compose.onNodeWithText("Tudo respondido").assertIsDisplayed()
        snap("chat-complete")
        tap("Ver meu resumo")
        compose.onNodeWithText("O que eu entendi").assertIsDisplayed()
    }

    /** What was left out can also be answered in the summary itself. */
    @Test
    fun whatIsMissingCanBeAnsweredInTheSummary() {
        store.profile = Person.screens()
        store.stage = Stage.Summary
        open()
        compose.onNodeWithText("Ficaram faltando", substring = true).assertIsDisplayed()
        snap("summary-missing")
        tap("Divisão que já fez")
        tap("ABC")
        assertEquals("ABC", saved.profile.say(Fields.PastSplit))
        compose.onNodeWithText("Outros esportes").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mutingStopsTheVoice() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        store.muted = true
        open()
        compose.onNodeWithContentDescription("Ligar a voz").assertIsDisplayed()
        assertEquals(emptyList<String>(), voice.said)
    }

    @Test
    fun warningSignsGetTheSameAdviceWhateverTheAiSays() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        brain.turns += Turn("Entendi. Quanto tempo tu tem por treino?")
        open()
        compose.onNode(hasSetTextAction()).performTextInput("às vezes sinto uma pressão no peito")
        tapLabel("Enviar")
        compose.onNodeWithText(Alarm.ADVICE).assertExists()
        assertEquals(Clearance.NeedsDoctor, saved.profile[Fields.Clear])
        assertTrue(voice.said.last().startsWith("[calm, slow, reassuring]"))
        snap("chat-care")
    }

    @Test
    fun losingTheConnectionLeavesAWayOut() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        open()
        compose.onNode(hasSetTextAction()).performTextInput("Meu joelho dói")
        tapLabel("Enviar")
        compose.onNodeWithText("Perdi a conexão", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ver meu resumo").assertDoesNotExist()
        compose.onNodeWithText("Continuar depois").assertIsDisplayed()
        snap("chat-offline")

        brain.turns += Turn("Voltei. Dói quando?")
        tap("Tentar de novo")
        compose.onNodeWithText("Voltei. Dói quando?").assertIsDisplayed()
        assertEquals("Meu joelho dói", brain.heard.last())
    }

    @Test
    fun withoutAnyAiThereIsNoChat() {
        store.profile = quickAnswers()
        store.stage = Stage.Notice
        open(Ai())
        compose.onNodeWithText("Teu perfil até aqui").assertIsDisplayed()
        compose.onNodeWithText("Aceito, bora conversar").assertDoesNotExist()
    }

    @Test
    fun skippingTheChatSendsNothing() {
        store.profile = quickAnswers()
        store.stage = Stage.Notice
        open()
        tap("Pular a conversa")
        compose.onNodeWithText("E a tua academia?").assertIsDisplayed()
        tapLabel("Voltar")
        compose.onNodeWithText("Aceito, bora conversar").assertIsDisplayed()
        assertEquals(emptyList<String?>(), brain.heard)
        assertEquals(emptyList<String>(), voice.said)
    }

    @Test
    fun closingHalfwayPicksUpWhereItStopped() {
        store.profile = quickAnswers()
        store.stage = Stage.Pain
        open()
        assertEquals(Stage.Pain, saved.stage)
        assertEquals(store.profile, saved.profile)
        // Somebody else on the same phone sees none of it.
        assertFalse(AthleteStore(compose.activity, "outra@example.com").profile.has(Fields.Age))
    }

    private fun summary(prefix: String) {
        store.profile = quickAnswers().with(Fields.Experience, 24.0).with(Fields.Injuries, listOf("Ombro direito, dói acima da cabeça"))
            .with(Fields.Priority, listOf(Muscle.Chest, Muscle.Glutes)).with(Fields.Minutes, 60.0).learn(Fields.Sleep, Json.parseToJsonElement("6"), sure = false)!!
        store.stage = Stage.Summary
        open()
        compose.onNodeWithText("Tem um palpite meu. Confere e toca no que quiser mudar.").assertIsDisplayed()
        snap(prefix)
        compose.onNodeWithText("palpite", useUnmergedTree = true).performScrollTo()
        snap("$prefix-guess")
        compose.onNodeWithText("Sono", substring = true).performClick()
        snap("$prefix-edit")
        tap("7 horas")
        assertEquals(7.0, saved.profile[Fields.Sleep])
        assertTrue(saved.profile.sure(Fields.Sleep))

        // The muscles are picked on the figure here too.
        compose.onNodeWithText("Prioridade", substring = true).performScrollTo().performClick()
        tapBody("Costas")
        snap("$prefix-focus")
        tap("Salvar")
        assertEquals(listOf(Muscle.Chest, Muscle.Glutes, Muscle.Back), saved.profile[Fields.Priority])
    }

    @Test
    fun everythingCanBeCorrected() = summary("summary")

    @Test
    @Config(qualifiers = SMALL)
    fun summaryOnASmallPhone() = summary("small-summary")

    private fun gym(prefix: String) {
        store.profile = quickAnswers().with(Fields.Experience, 24.0).with(Fields.Minutes, 60.0)
        store.stage = Stage.Gym
        open()
        snap("$prefix-invite")
        assertNothingScrolls("invite")
        tap("Registrar agora")
        snap("$prefix-pick")
        assertNothingScrolls("pick")
        tap("Me mostra um por um")
        snap("$prefix-swipe")
        compose.onNodeWithText("Halteres").performTouchInput { down(center); moveBy(Offset(width * 0.3f, 20f)) }
        snap("$prefix-swiping")
        compose.onNodeWithText("Halteres").performTouchInput { moveBy(Offset(width * 0.4f, 0f)); up() }
        compose.onNodeWithText("2 de 14").assertIsDisplayed()
        compose.onNodeWithText("Barra com anilhas").performTouchInput { swipeLeft() }
        compose.onNodeWithText("3 de 14").assertIsDisplayed()
        tapLabel("Não sei")
        assertEquals(listOf(Has.Yes, Has.No, Has.Unsure), listOf(Equipment.Dumbbells, Equipment.Barbell, Equipment.Bench).map { saved.gym[it] })
        tapLabel("Desfazer")
        assertNull(saved.gym[Equipment.Bench])
        tapLabel("Não sei")
        repeat(11) { tapLabel("Tem") }
        compose.onNodeWithText("O que tem na tua academia").assertIsDisplayed()
        snap("$prefix-list")
        tap("Salvar academia")
        compose.onNodeWithText("Pronto pra montar o treino").assertIsDisplayed()
        snap("$prefix-ready")
    }

    @Test
    fun swipingRegistersTheGym() {
        gym("gym")
        assertEquals(12, saved.gym.available.size)
        compose.onNodeWithText("Começar treino").assertDoesNotExist()
        compose.onNodeWithText("Tô na academia, bora conferir").performScrollTo().performClick()
        compose.onNodeWithText("Banco regulável").assertIsDisplayed()
        compose.onNodeWithText("1 de 1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SMALL)
    fun gymOnASmallPhone() = gym("small-gym")

    @Test
    fun withoutAGymThereIsNoWorkoutToSee() {
        store.profile = quickAnswers().with(Fields.Experience, 24.0).with(Fields.Injuries, listOf("Ombro"))
        store.stage = Stage.Gym
        open()
        tap("Depois, quando eu estiver lá")
        compose.onNodeWithText("Só falta a academia").assertIsDisplayed()
        snap("home-no-gym")
        listOf("Começar treino", "Peito e tríceps", "Supino reto").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        tap("Treino")
        compose.onNodeWithText("Teu treino vai morar aqui").assertIsDisplayed()
        compose.onNodeWithText("Peito e tríceps").assertDoesNotExist()
        snap("training-no-gym")
        compose.onNodeWithText("Registrar academia").performClick()
        tap("Já sei, quero a lista")
        compose.onNodeWithText("Marca o que ela tem").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Leg press: Tem").performScrollTo().performClick()
        tap("Salvar academia")
        assertEquals(listOf(Equipment.LegPress), saved.gym.available)
    }

    @Test
    fun erasingLeavesNothingBehind() {
        store.profile = quickAnswers()
        store.gym = store.gym.with(Equipment.Bench, Has.Yes).copy(saved = true)
        store.stage = Stage.Done
        open()
        tapLabel("Conta de Rafa Lima")
        tap("Apagar meus dados")
        tap("Apagar tudo, aqui e no servidor?")
        compose.onNodeWithText("Rafa, o que tu quer da academia?").assertIsDisplayed()
        assertFalse(saved.profile.has(Fields.Age))
        assertFalse(saved.gym.saved)
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun tinyPhoneWithLargeText() {
        open()
        tap("Ganhar massa")
        snap("large-text-goal")
        tap("Continuar")
        compose.onNodeWithText("Mulher").performScrollTo().performClick()
        snap("large-text-you")
        tap("Continuar")
        snap("large-text-target")
        tap("Continuar")
        compose.onNodeWithContentDescription("Glúteos").performScrollTo().performClick()
        snap("large-text-focus")
        tap("Continuar")
        tap("Continuar")
        compose.onNodeWithText("Supino").performScrollTo().performClick()
        snap("large-text-strength")
        tap("Continuar")
        tap("Pular")
        snap("large-text-style")
        tap("Continuar")
        snap("large-text-pain")
        tap("Nada dói")
        compose.onNodeWithText("3").performScrollTo().performClick()
        snap("large-text-week")
        tap("Continuar")
        tap("Continuar")
        compose.onNodeWithText("Como de tudo").performScrollTo().performClick()
        compose.onNodeWithText("Nunca").performScrollTo().performClick()
        snap("large-text-food")
        tap("Continuar")
        assertEquals("Come de tudo", saved.profile.say(Fields.WillNotEat))
        compose.onNodeWithText("Puxa forte").performScrollTo().performClick()
        tap("Continuar")
        compose.onNodeWithText("Leandro").performScrollTo().performClick()
        snap("large-text-voice")
        tap("Continuar")
        tap("Aceito, bora conversar")
        snap("large-text-chat")
    }
}

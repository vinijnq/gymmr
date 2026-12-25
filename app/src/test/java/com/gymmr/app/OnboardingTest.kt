package com.gymmr.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.Brain
import com.gymmr.app.coach.Learned
import com.gymmr.app.coach.Line
import com.gymmr.app.coach.Turn
import com.gymmr.app.coach.Voice
import com.gymmr.app.gym.Equipment
import com.gymmr.app.gym.Has
import com.gymmr.app.onboarding.Stage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Answers in order. With nothing left to say it is out of reach. */
    private class ScriptedBrain : Brain {
        val turns = ArrayDeque<Turn>()
        val heard = mutableListOf<String?>()
        override suspend fun turn(profile: Profile, lines: List<Line>, onSay: (String) -> Unit, onSaid: (String) -> Unit): Turn {
            heard += lines.lastOrNull()?.text
            val turn = turns.removeFirstOrNull() ?: throw IOException("Offline")
            onSaid(turn.say)
            return turn
        }
    }

    private class FakeVoice : Voice {
        val said = mutableListOf<String>()
        var words: ((String) -> Unit)? = null
        var ending = CompletableDeferred<String>()
        override suspend fun say(text: String) {
            said += text
        }
        override suspend fun listen(onText: (String) -> Unit): String {
            words = onText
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
    private fun tapLabel(label: String) = compose.onNodeWithContentDescription(label).performClick()

    private fun quickSteps(prefix: String) {
        open()
        compose.onNodeWithText("Continuar").assertIsNotEnabled()
        tap("Ganhar massa")
        tap("Ficar mais forte")
        snap("$prefix-goal")
        tap("Continuar")
        compose.onNodeWithContentDescription("Idade").performSemanticsAction(SemanticsActions.SetProgress) { it(28f) }
        compose.onNodeWithText("Homem").performScrollTo().performClick()
        snap("$prefix-you")
        tap("Continuar")
        compose.onNodeWithContentDescription("Peso").performSemanticsAction(SemanticsActions.SetProgress) { it(82.5f) }
        compose.onNodeWithContentDescription("Altura").performSemanticsAction(SemanticsActions.SetProgress) { it(178f) }
        snap("$prefix-measures")
        tap("Continuar")
        compose.onNodeWithContentDescription("Sábado").performScrollTo().performClick()
        repeat(2) { tapLabel("Domingo") }
        compose.onNodeWithText("4").performScrollTo().performClick()
        snap("$prefix-week")
        tap("Continuar")
        snap("$prefix-notice")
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
    }

    @Test
    @Config(qualifiers = SMALL)
    fun quickAnswersOnASmallPhone() = quickSteps("small-onboarding")

    private fun chat(prefix: String) {
        store.profile = quickAnswers()
        store.stage = Stage.Notice
        brain.turns += Turn("Ganhar massa em 4 treinos por semana, fechou. Há quanto tempo tu treina?", asking = "trainingMonths")
        brain.turns += Turn(
            "O ombro te parou, entendi. Ele dói em algum movimento?",
            listOf(fact("trainingMonths", "24"), fact("injuries", """["Ombro"]""")),
            asking = "injuries", replies = listOf("Acima da cabeça", "No supino", "Não dói mais"),
        )
        open()
        tap("Aceito, bora conversar")
        compose.onNodeWithText("Há quanto tempo", substring = true).assertIsDisplayed()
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
        assertEquals(listOf("Ombro"), saved.profile[Fields.Injuries])
        assertEquals(2, voice.said.size)

        // A field with a control of its own is answered there, with no need for the AI to read it.
        brain.turns += Turn("Anotado. Quanto tempo tu tem por treino?", listOf(fact("injuries", """["Ombro, dói acima da cabeça"]""")), asking = "minutes")
        brain.turns += Turn("Uma hora rende bem. Quantas horas tu dorme?", asking = "sleepHours")
        tap("Acima da cabeça")
        tap("60 minutos")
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
        brain.turns += Turn("Quantas horas tu dorme por noite?", asking = "sleepHours")
        brain.turns += Turn("Seis horas é pouco pra crescer. E o trabalho, é mais sentado?", listOf(fact("sleepHours", "6")), asking = "job")
        open()
        compose.mainClock.autoAdvance = false
        tapLabel("Falar")
        compose.mainClock.advanceTimeBy(500)
        voice.words?.invoke("Durmo umas")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Durmo umas").assertIsDisplayed()
        snap("chat-listening")
        compose.onNodeWithText("Enviar").performClick()
        compose.mainClock.advanceTimeBy(1500)
        assertEquals("Durmo umas 6 horas", brain.heard.last())
        assertEquals(6.0, saved.profile[Fields.Sleep])
    }

    @Test
    fun mutingStopsTheVoice() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        store.muted = true
        brain.turns += Turn("Há quanto tempo tu treina?", asking = "trainingMonths")
        open()
        compose.onNodeWithContentDescription("Ligar a voz").assertIsDisplayed()
        assertEquals(emptyList<String>(), voice.said)
    }

    @Test
    fun warningSignsGetTheSameAdviceWhateverTheAiSays() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        brain.turns += Turn("Tem alguma lesão ou dor?", asking = "injuries", replies = listOf("Nenhuma"))
        brain.turns += Turn("Entendi. Quanto tempo tu tem por treino?", asking = "minutes")
        open()
        compose.onNode(hasSetTextAction()).performTextInput("às vezes sinto uma pressão no peito")
        tapLabel("Enviar")
        compose.onNodeWithText(Alarm.ADVICE).assertExists()
        assertEquals(Clearance.NeedsDoctor, saved.profile[Fields.Clear])
        snap("chat-care")
    }

    @Test
    fun withoutTheAiTheQuestionsGoOn() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        open()
        compose.onNodeWithText("Perdi a conexão", substring = true).assertIsDisplayed()
        tap("2 anos")
        tap("Treinando agora")
        compose.onNodeWithText("Tem alguma lesão", substring = true).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("Joelho esquerdo, lombar")
        tapLabel("Enviar")
        assertEquals(24.0, saved.profile[Fields.Experience])
        assertEquals(listOf("Joelho esquerdo", "lombar"), saved.profile[Fields.Injuries])
        snap("chat-offline")

        brain.turns += Turn("Voltei. Que movimento tu evita?", asking = "avoids")
        tap("Ligar a IA")
        compose.onNodeWithText("Voltei. Que movimento tu evita?").assertIsDisplayed()
    }

    @Test
    fun withoutAnyAiItFinishesAnyway() {
        store.profile = quickAnswers()
        store.stage = Stage.Notice
        open(Ai())
        tap("Bora")
        repeat(40) { if (!saved.conversation.finished) compose.onNodeWithText("Pular").performScrollTo().performClick() }
        tap("Ver meu resumo")
        compose.onNodeWithText("O que eu entendi").assertIsDisplayed()
    }

    @Test
    fun closingHalfwayPicksUpWhereItStopped() {
        store.profile = quickAnswers()
        store.stage = Stage.Chat
        brain.turns += Turn("Há quanto tempo tu treina?", asking = "trainingMonths")
        open()
        assertEquals(Stage.Chat, saved.stage)
        assertEquals("trainingMonths", saved.conversation.asking)
        assertEquals(store.profile, saved.profile)
        // Somebody else on the same phone sees none of it.
        assertFalse(AthleteStore(compose.activity, "outra@example.com").profile.has(Fields.Age))
    }

    private fun summary(prefix: String) {
        store.profile = quickAnswers().with(Fields.Experience, 24.0).with(Fields.Injuries, listOf("Ombro direito, dói acima da cabeça"))
            .with(Fields.Minutes, 60.0).learn(Fields.Sleep, Json.parseToJsonElement("6"), sure = false)!!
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
        tap("Registrar agora")
        snap("$prefix-pick")
        tap("Me mostra um por um")
        snap("$prefix-swipe")
        compose.onNodeWithText("Halteres").performTouchInput { down(center); moveBy(Offset(width * 0.3f, 20f)) }
        snap("$prefix-swiping")
        compose.onNodeWithText("Halteres").performTouchInput { moveBy(Offset(width * 0.4f, 0f)); up() }
        compose.onNodeWithText("2 de 10").assertIsDisplayed()
        compose.onNodeWithText("Barra com anilhas").performTouchInput { swipeLeft() }
        compose.onNodeWithText("3 de 10").assertIsDisplayed()
        tapLabel("Não sei")
        assertEquals(listOf(Has.Yes, Has.No, Has.Unsure), listOf(Equipment.Dumbbells, Equipment.Barbell, Equipment.Bench).map { saved.gym[it] })
        tapLabel("Desfazer")
        assertNull(saved.gym[Equipment.Bench])
        tapLabel("Não sei")
        repeat(7) { tapLabel("Tem") }
        compose.onNodeWithText("O que tem na tua academia").assertIsDisplayed()
        snap("$prefix-list")
        tap("Salvar academia")
        compose.onNodeWithText("Pronto pra montar o treino").assertIsDisplayed()
        snap("$prefix-ready")
    }

    @Test
    fun swipingRegistersTheGym() {
        gym("gym")
        assertEquals(8, saved.gym.available.size)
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
        tap("Apagar perfil, conversa e academia?")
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
        tap("Continuar")
        compose.onNodeWithText("3").performScrollTo().performClick()
        snap("large-text-week")
        brain.turns += Turn("Há quanto tempo tu treina?", asking = "trainingMonths")
        tap("Continuar")
        tap("Aceito, bora conversar")
        snap("large-text-chat")
    }
}

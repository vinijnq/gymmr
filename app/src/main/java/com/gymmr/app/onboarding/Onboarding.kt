package com.gymmr.app.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Sex
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.ChatScreen
import com.gymmr.app.gym.GymInvite
import com.gymmr.app.gym.GymScreen
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

/** From the first question to a profile, and a gym if there is one at hand. Every step is saved on the way. */
@Composable
fun Onboarding(store: AthleteStore, ai: Ai, firstName: String) {
    // The chat and what comes before it only exist where there is an AI to talk to.
    val stage = store.stage.let { if (ai.brain == null && (it == Stage.Notice || it == Stage.Chat)) Stage.Summary else it }
    fun go(to: Stage) {
        store.stage = to
    }
    val previous = when {
        stage == Stage.Summary && ai.brain == null -> Stage.Tone
        // Going back must not open a chat that was never agreed to.
        stage == Stage.Summary && !store.conversation.accepted -> Stage.Notice
        else -> Stage.entries.getOrNull(stage.ordinal - 1)
    }
    val back: (() -> Unit)? = previous?.let { { go(it) } }
    BackHandler(enabled = back != null) { back?.invoke() }

    when (stage) {
        Stage.Goal -> GoalStep(store, firstName) { go(Stage.You) }
        Stage.You -> YouStep(store, back) { go(Stage.Measures) }
        Stage.Measures -> MeasuresStep(store, back) { go(Stage.Week) }
        Stage.Week -> WeekStep(store, back) { go(Stage.Experience) }
        Stage.Experience -> ExperienceStep(store, back) { go(Stage.Pain) }
        Stage.Pain -> PainStep(store, back) { go(Stage.Exercises) }
        Stage.Exercises -> ExercisesStep(store, onBack = { go(Stage.Pain) }, onDone = { go(Stage.Routine) })
        Stage.Routine -> RoutineStep(store, back) { go(Stage.Tone) }
        Stage.Tone -> ToneStep(store, ai.voice, back) { go(if (ai.brain != null) Stage.Notice else Stage.Summary) }
        Stage.Notice -> NoticeStep(
            back,
            onAccept = {
                store.conversation = store.conversation.copy(accepted = true, offline = false)
                go(Stage.Chat)
            },
            onSkip = { go(Stage.Summary) },
        )
        Stage.Chat -> ChatScreen(store, ai, onBack = { go(Stage.Notice) }, onDone = { go(Stage.Summary) })
        Stage.Summary -> ProfileScreen(store, onBack = { back?.invoke() }, doneText = "Tá certo", onDone = { go(Stage.Gym) })
        Stage.Gym -> {
            var registering by remember { mutableStateOf(false) }
            if (registering) {
                GymScreen(store, onClose = { registering = false }, onSaved = { go(Stage.Done) })
            } else {
                GymInvite(back, onNow = { registering = true }, onLater = { go(Stage.Done) })
            }
        }
        Stage.Done -> Unit
    }
}

private val QuickSteps = listOf(
    Stage.Goal, Stage.You, Stage.Measures, Stage.Week, Stage.Experience, Stage.Pain, Stage.Exercises, Stage.Routine, Stage.Tone,
)

@Composable
internal fun Step(
    stage: Stage,
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    ready: Boolean,
    onNext: () -> Unit,
    scene: Scene = stage.scene,
    sun: Float? = null,
    content: @Composable () -> Unit,
) {
    val at = QuickSteps.indexOf(stage) + 1
    SceneScreen(
        scene = scene,
        actor = Actor.Athlete,
        sun = sun ?: (at / (QuickSteps.size + 1f)),
        title = title,
        subtitle = subtitle,
        id = stage,
        bar = { StepBar(onBack, at, QuickSteps.size, scene.accent) },
        footer = { Button("Continuar", onNext, Modifier.fillMaxWidth(), enabled = ready) },
        content = { content() },
    )
}

@Composable
private fun RowScope.StepBar(onBack: (() -> Unit)?, at: Int, of: Int, accent: Color) {
    if (onBack != null) {
        IconButton(Icons.Back, "Voltar", onBack, color = veil())
        Spacer(Modifier.width(16.dp))
    }
    Bar(at / of.toFloat(), accent, Modifier.weight(1f).padding(vertical = 22.dp), parts = of)
}

@Composable
private fun GoalStep(store: AthleteStore, firstName: String, onNext: () -> Unit) {
    var goals by remember { mutableStateOf(store.profile[Fields.Goals].orEmpty()) }
    Step(
        Stage.Goal,
        if (firstName.isBlank()) "O que tu quer da academia?" else "$firstName, o que tu quer da academia?",
        "Escolhe até duas. A primeira manda mais.",
        onBack = null,
        ready = goals.isNotEmpty(),
        onNext = {
            store.profile = store.profile.with(Fields.Goals, goals)
            onNext()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Goal.entries.forEach { goal ->
                val place = goals.indexOf(goal)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressable(shape = CardShape, role = Role.Checkbox) { goals = goals.toggle(goal, 2) }
                        .semantics(mergeDescendants = true) { selected = place >= 0 }
                        .background(if (place == 0) Stage.Goal.scene.accent else Colors.Card)
                        .border(1.dp, if (place == 1) Stage.Goal.scene.accent else Colors.Border, CardShape)
                        .padding(18.dp, 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(goal.label, style = Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.12f, color = if (place == 0) Colors.Black else Colors.White))
                        Text(goal.means, style = Type.Small.copy(color = if (place == 0) Colors.Black else Colors.Gray))
                    }
                    if (place >= 0) Text("${place + 1}ª", style = Type.Title.copy(color = if (place == 0) Colors.Black else Stage.Goal.scene.accent))
                }
            }
        }
    }
}

@Composable
private fun YouStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val kind = Fields.Age.kind as Number
    var age by remember { mutableStateOf(store.profile[Fields.Age] ?: kind.start) }
    var sex by remember { mutableStateOf(store.profile[Fields.SexField]) }
    Step(
        Stage.You, "Quem vai treinar?", null, onBack,
        ready = sex != null,
        onNext = {
            store.profile = store.profile.with(Fields.Age, age).with(Fields.SexField, sex ?: Sex.Unsaid)
            onNext()
        },
    ) {
        Column {
            Label("Idade")
            Ruler("Idade", kind, age, Stage.You.scene.accent, { age = it })
            Spacer(Modifier.height(28.dp))
            Label("Sexo")
            Text("Entra na conta das calorias.", style = Type.Small)
            Spacer(Modifier.height(12.dp))
            Chips(Sex.entries, { it.label }, { it == sex }, Stage.You.scene.accent) { sex = it }
        }
    }
}

@Composable
private fun MeasuresStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val weights = Fields.Weight.kind as Number
    val heights = Fields.Height.kind as Number
    var weight by remember { mutableStateOf(store.profile[Fields.Weight] ?: weights.start) }
    var height by remember { mutableStateOf(store.profile[Fields.Height] ?: heights.start) }
    Step(
        Stage.Measures, "Teu corpo hoje", "Desliza a régua. Mais ou menos já serve.", onBack,
        ready = true,
        onNext = {
            store.profile = store.profile.with(Fields.Weight, weight).with(Fields.Height, height)
            onNext()
        },
    ) {
        Column {
            Label("Peso")
            Ruler("Peso", weights, weight, Stage.Measures.scene.accent, { weight = it })
            Spacer(Modifier.height(28.dp))
            Label("Altura")
            Ruler("Altura", heights, height, Stage.Measures.scene.accent, { height = it })
        }
    }
}

@Composable
private fun WeekStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val counts = Fields.TimesPerWeek.kind as Number
    var days by remember { mutableStateOf(store.profile[Fields.Days] ?: AnyDay) }
    var times by remember { mutableStateOf(store.profile[Fields.TimesPerWeek]) }
    val possible = days.count { it != Availability.No }
    val tooMany = (times ?: 0.0) > possible
    Step(
        Stage.Week, "Como é tua semana?", "Toca no dia pra trocar entre dá, talvez e nunca.", onBack,
        ready = times != null && !tooMany,
        onNext = {
            store.profile = store.profile.with(Fields.Days, days).with(Fields.TimesPerWeek, times ?: counts.start)
            onNext()
        },
    ) {
        Column {
            WeekPicker(days) { days = it }
            Spacer(Modifier.height(28.dp))
            Label("Quantos treinos por semana?")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                counts.presets.forEach { count ->
                    val on = count == times
                    Box(
                        Modifier
                            .weight(1f)
                            .pressable(shape = CircleShape, role = Role.RadioButton) { times = count }
                            .semantics { selected = on }
                            .background(if (on) Stage.Week.scene.accent else Colors.Card)
                            .border(1.dp, Colors.Border, CircleShape)
                            .defaultMinSize(minHeight = 48.dp),
                        Alignment.Center,
                    ) {
                        Text("${count.toInt()}", style = Type.Strong.copy(color = if (on) Colors.Black else Colors.White))
                    }
                }
            }
            if (tooMany) {
                Spacer(Modifier.height(12.dp))
                Text(if (possible == 0) "Libera pelo menos um dia." else "Só cabem $possible com os dias que tu marcou.", style = Type.Small)
            }
        }
    }
}

@Composable
internal fun Label(text: String) = Text(text, Modifier.semantics { heading() }, Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.12f))

/** Says where the answers go before any of them does. Health is the sensitive part, so it is named. */
@Composable
internal fun NoticeStep(onBack: (() -> Unit)?, onAccept: () -> Unit, onSkip: () -> Unit) {
    val accent = Stage.Notice.scene.accent
    SceneScreen(
        scene = Stage.Notice.scene,
        actor = Actor.Dog,
        sun = 0.15f,
        title = "Faltou alguma coisa?",
        subtitle = "Conta pro treinador com IA, falando ou escrevendo.",
        id = Stage.Notice,
        bar = { if (onBack != null) IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = {
            Button("Aceito, bora conversar", onAccept, Modifier.fillMaxWidth())
            TextButton("Não faltou nada", onSkip, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        val points = listOf(
            "Teu perfil e a conversa vão pra IA da Mistral" to "Inclusive lesão, dor e alergia. Ela pode guardar um tempo.",
            "Teu nome e teu e-mail ficam aqui" to "A gente não manda junto.",
            "Tu manda no que conta" to "Dá pra corrigir no fim e apagar tudo deste celular.",
        )
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            points.forEach { (title, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Check, color = accent, size = 24.dp)
                    Column {
                        Text(title, style = Type.Strong)
                        Text(text, style = Type.Small)
                    }
                }
            }
        }
    }
}

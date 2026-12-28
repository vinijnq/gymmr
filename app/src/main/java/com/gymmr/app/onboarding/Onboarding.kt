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
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Availability
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Sex
import com.gymmr.app.coach.AI_NOTICE
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.ChatScreen
import com.gymmr.app.coach.plan
import com.gymmr.app.gym.GymInvite
import com.gymmr.app.gym.GymScreen
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Ruler
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

/** From the first question to a profile, and a gym if there is one at hand. Every step is saved on the way. */
@Composable
fun Onboarding(store: AthleteStore, ai: Ai, firstName: String) {
    val hasAi = ai.brain != null
    val speaks = ai.voice?.speaks == true
    val stage = store.stage.let { if (it.fits(store.profile, hasAi, speaks)) it else Stage.Summary }
    fun go(to: Stage) {
        store.stage = to
    }
    // What fits changes with the answers, so it is looked up when leaving and not before.
    fun next() = go(Stage.entries.first { it > stage && it.fits(store.profile, hasAi, speaks) })
    val previous = Stage.entries.lastOrNull {
        // Going back must not open a chat that was never agreed to.
        // Nor a summary while something is missing.
        it < stage && it.fits(store.profile, hasAi, speaks) && (it != Stage.Chat || store.conversation.accepted) &&
            (it != Stage.Summary || !hasAi || store.profile.complete)
    }
    val back: (() -> Unit)? = previous?.let { { go(it) } }
    BackHandler(enabled = back != null) { back?.invoke() }

    when (stage) {
        Stage.Goal -> GoalStep(store, firstName, ::next)
        Stage.You -> YouStep(store, back, ::next)
        Stage.Target -> TargetStep(store, back, ::next)
        Stage.Focus -> FocusStep(store, back, ::next)
        Stage.Experience -> ExperienceStep(store, back, ::next)
        Stage.Strength -> StrengthStep(store, back, ::next)
        Stage.Exercises -> ExercisesStep(store, onBack = { back?.invoke() }, onDone = ::next)
        Stage.Style -> StyleStep(store, back, ::next)
        Stage.Pain -> PainStep(store, back, ::next)
        Stage.Week -> WeekStep(store, back, ::next)
        Stage.Routine -> RoutineStep(store, back, ::next)
        Stage.Food -> FoodStep(store, back, ::next)
        Stage.Tone -> ToneStep(store, ai.voice?.takeIf { speaks }, back, ::next)
        Stage.Voice -> VoiceStep(store, ai.voice, onBack = { back?.invoke() }, doneText = "Continuar", onDone = ::next)
        Stage.Notice -> NoticeStep(
            store.profile, back,
            onAccept = {
                store.noticed = NOTICE
                store.conversation = store.conversation.copy(accepted = true, offline = false)
                go(Stage.Chat)
            },
            onSkip = { go(if (store.profile.complete) Stage.Summary else Stage.Gym) },
        )
        Stage.Chat -> ChatScreen(store, ai, onBack = { go(Stage.Notice) }, onDone = { go(Stage.Summary) }, onLeave = { go(Stage.Gym) })
        Stage.Summary -> ProfileScreen(store, onBack = { back?.invoke() }, doneText = "Confirmar", onDone = { go(Stage.Gym) })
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

/** @param profile what is known by now, which decides how many steps there are. */
@Composable
internal fun Step(
    stage: Stage,
    profile: Profile,
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    ready: Boolean,
    onNext: () -> Unit,
    scene: Scene = stage.scene,
    sun: Float? = null,
    nextText: String = "Continuar",
    content: @Composable () -> Unit,
) {
    val steps = Stage.quick(profile)
    val at = steps.indexOf(stage) + 1
    SceneScreen(
        scene = scene,
        actor = Actor.Athlete,
        sun = sun ?: (at / (steps.size + 1f)),
        title = title,
        subtitle = subtitle,
        id = stage,
        bar = { StepBar(onBack, at, steps.size, scene.accent) },
        footer = { Button(nextText, onNext, Modifier.fillMaxWidth(), enabled = ready) },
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
        Stage.Goal, store.profile,
        if (firstName.isBlank()) "Qual é seu objetivo?" else "$firstName, qual a meta?",
        "Até duas, em ordem de prioridade.",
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
                        .padding(Space.CardInset, Space.RowInset),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(goal.label, style = Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.12f, color = if (place == 0) Colors.Black else Colors.White))
                        Text(goal.means, style = Type.Small.copy(color = if (place == 0) Colors.Black else Colors.Gray))
                    }
                    if (place >= 0) Text("${place + 1}ª", style = Type.Title.copy(color = if (place == 0) Colors.Black else Stage.Goal.scene.accent))
                }
            }
        }
    }
}

/** Everything about the body in one go, because each of these takes a second. */
@Composable
private fun YouStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    var sex by remember { mutableStateOf(store.profile[Fields.SexField]) }
    val rulers = remember {
        listOf(Fields.Age, Fields.Height, Fields.Weight).map { field ->
            val kind = field.kind as Number
            Triple(field, kind, mutableDoubleStateOf(store.profile[field] ?: kind.start))
        }
    }
    val accent = Stage.You.scene.accent
    Step(
        Stage.You, store.profile, "Quem vai treinar?", "Arrasta as réguas. Mais ou menos já serve.", onBack,
        ready = sex != null,
        onNext = {
            store.profile = rulers.fold(store.profile.with(Fields.SexField, sex ?: Sex.Unsaid)) { profile, (field, _, value) ->
                profile.with(field, value.doubleValue)
            }
            onNext()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            OneOf(Sex.entries, { if (it == Sex.Unsaid) "Não dizer" else it.label }, sex, accent) { sex = it }
            rulers.forEach { (field, kind, value) ->
                Ruler(field.label, kind, value.doubleValue, accent, { value.doubleValue = it }, compact = true)
            }
        }
    }
}

/** A few short options side by side, one of them picked. */
@Composable
internal fun <T> OneOf(options: List<T>, label: (T) -> String, picked: T?, accent: Color, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = option == picked
            Box(
                Modifier
                    .weight(1f)
                    .pressable(shape = CircleShape, role = Role.RadioButton) { onPick(option) }
                    .semantics { selected = on }
                    .background(if (on) accent else Colors.Card)
                    .border(1.dp, if (on) Color.Transparent else Colors.Border, CircleShape)
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                Alignment.Center,
            ) {
                FitText(label(option), Type.Strong.copy(color = if (on) Colors.Black else Colors.White, textAlign = TextAlign.Center))
            }
        }
    }
}

/** How often is a good start, for whoever has not decided. */
private fun suggestedTimes(profile: Profile): Double {
    val months = profile[Fields.Experience] ?: 0.0
    val stopped = profile[Fields.Paused] ?: 0.0
    return if (months < 6 || stopped >= 3) 3.0 else if (months < 36) 4.0 else 5.0
}

private fun timesMean(times: Double, profile: Profile) = when {
    times == 1.0 -> "Um treino por semana é um ponto de partida."
    times <= 3 -> "Cada treino pode trabalhar o corpo inteiro."
    times >= 5 && suggestedTimes(profile) == 3.0 -> "Considere começar com menos dias e aumentar aos poucos."
    times >= 6 -> "O plano vai reservar tempo para descanso."
    else -> "É possível trabalhar cada grupo muscular duas vezes por semana."
}

@Composable
private fun WeekStep(store: AthleteStore, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val counts = Fields.TimesPerWeek.kind as Number
    var days by remember { mutableStateOf(store.profile[Fields.Days] ?: AnyDay) }
    var times by remember { mutableDoubleStateOf(store.profile[Fields.TimesPerWeek] ?: suggestedTimes(store.profile)) }
    val possible = days.count { it != Availability.No }
    val tooMany = times > possible
    Step(
        Stage.Week, store.profile, "Dias de treino", "Toque nos dias para indicar a disponibilidade.", onBack,
        ready = !tooMany,
        onNext = {
            store.profile = store.profile.with(Fields.Days, days).with(Fields.TimesPerWeek, times)
            onNext()
        },
    ) {
        Column {
            WeekPicker(days) { days = it }
            Spacer(Modifier.height(28.dp))
            Label("Quantos treinos por semana?")
            Spacer(Modifier.height(12.dp))
            OneOf(counts.presets, { "${it.toInt()}" }, times, Stage.Week.scene.accent) { times = it }
            Spacer(Modifier.height(12.dp))
            Text(
                if (possible == 0) "Selecione pelo menos um dia." else if (tooMany) "Dias disponíveis para treinar: $possible." else timesMean(times, store.profile),
                style = Type.Small,
            )
        }
    }
}

@Composable
internal fun Label(text: String) = Text(text, Modifier.semantics { heading() }, Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.12f))

/** For whoever said yes to the AI before the data started going somewhere else. Nothing goes until they answer. */
@Composable
internal fun ChangedNotice(onAccept: () -> Unit, onDecline: () -> Unit) = SceneScreen(
    scene = Stage.Notice.scene,
    actor = Actor.Dog,
    sun = 0.15f,
    title = "Mudanças no uso da IA",
    subtitle = "Confira como seus dados serão usados.",
    id = "changed-notice",
    bar = {},
    footer = {
        Button("Aceitar mudanças", onAccept, Modifier.fillMaxWidth())
        TextButton("Agora não", onDecline, Modifier.align(Alignment.CenterHorizontally))
    },
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("A IA recebe os dados do perfil, relatos de dor, treinos, refeições, fotos de comida e conversas.")
        Text(AI_NOTICE, style = Type.Small)
        Text("Se preferir não aceitar, os dados continuam salvos e a IA fica desativada. Você pode decidir de novo ao usar esse recurso.", style = Type.Small)
    }
}

/** What the coach is curious about, and where the answers go. Health is the sensitive part, so it is named. */
@Composable
internal fun NoticeStep(profile: Profile, onBack: (() -> Unit)?, onAccept: () -> Unit, onSkip: () -> Unit, coaching: Boolean = false) {
    val accent = Stage.Notice.scene.accent
    SceneScreen(
        scene = Stage.Notice.scene,
        actor = Actor.Dog,
        sun = 0.15f,
        title = if (coaching) "Seu treinador" else "Seu perfil",
        subtitle = "Responda por texto ou voz.",
        id = Stage.Notice,
        bar = { if (onBack != null) IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = {
            Button("Aceitar e conversar", onAccept, Modifier.fillMaxWidth())
            TextButton("Pular a conversa", onSkip, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (coaching) {
                Text("A IA recebe também sua semana de treino. A conversa fica neste celular. Preferências duradouras vão para o perfil e os ajustes entram no plano.")
            } else remember(profile) { plan(profile).take(3) }.forEach { hunch ->
                Row(
                    Modifier.fillMaxWidth().background(Colors.Card, CardShape).border(1.dp, Colors.Border, CardShape).padding(16.dp, 9.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(accent, CircleShape))
                    Text(hunch.topic, style = Type.Strong)
                }
            }
            Text(
                "A IA recebe o perfil e a conversa, incluindo dores e alergias. $AI_NOTICE",
                style = Type.Small,
            )
        }
    }
}

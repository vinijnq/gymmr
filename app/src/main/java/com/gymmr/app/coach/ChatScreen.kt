package com.gymmr.app.coach

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Choice
import com.gymmr.app.athlete.Choices
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Profile
import com.gymmr.app.onboarding.ProfileScreen
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

private val NightScene = Stage.Chat.scene

/**
 * The conversation. The moon climbs as the profile fills in, and the dog listens.
 *
 * @param onDone goes on to the summary, which is only offered once nothing is missing from the profile.
 * @param onLeave the way out for whoever stops before that, or is left without the AI.
 * @param more whether it opens again after the onboarding, to ask what was left out.
 */
@Composable
fun ChatScreen(store: AthleteStore, ai: Ai, onBack: () -> Unit, onDone: () -> Unit, onLeave: () -> Unit = onDone, more: Boolean = false) {
    val scope = rememberCoroutineScope()
    val coach = remember(store, ai) { Coach(store, ai.brain, ai.voice, scope) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(coach) { if (more) coach.resume() else coach.start() }
    // A question may have been answered in the profile while it waited here.
    LaunchedEffect(coach, showProfile) { if (!showProfile) coach.catchUp() }
    LifecycleStartEffect(coach) { onStopOrDispose { coach.hush() } }
    BackHandler(onBack = onBack)

    if (showProfile) {
        BackHandler { showProfile = false }
        ProfileScreen(store, onBack = { showProfile = false }, doneText = "Voltar pra conversa", onDone = { showProfile = false })
        return
    }
    CompositionLocalProvider(LocalGround provides Color(NightScene.front)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(LocalGround.current)) {
            val roomy = maxHeight / LocalDensity.current.fontScale > 700.dp
            Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Header(store, coach, roomy, onBack, onDone, onLeave, onProfile = { showProfile = true })
                ChatLines(coach.conversation.lines, coach.saying, coach.thinking, Modifier.weight(1f))
                Column(Modifier.column().padding(bottom = 12.dp).animateContentSize()) { Reply(store.profile, coach, onDone, onLeave) }
            }
        }
    }
}

/** A strip of sky and one line about the profile, so that the conversation gets the rest of the screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(store: AthleteStore, coach: Coach, roomy: Boolean, onBack: () -> Unit, onDone: () -> Unit, onLeave: () -> Unit, onProfile: () -> Unit) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val typing = WindowInsets.isImeVisible
    val height by animateDpAsState(if (typing || !roomy) 64.dp else 112.dp, tween(300), label = "view")
    val known by animateFloatAsState(store.profile.settled, tween(1200), label = "known")
    val left = remember(store.profile, store.conversation) { store.conversation.left(store.profile) }
    Box(Modifier.fillMaxWidth().height(height + statusBar)) {
        LivingScene(NightScene, Actor.Dog, Modifier.fillMaxSize(), sun = { known }, ceiling = statusBar + 40.dp)
        Row(
            Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(Icons.Back, "Voltar", onBack, color = veil())
            Spacer(Modifier.weight(1f))
            if (coach.canSpeak) {
                IconButton(
                    if (store.muted) Icons.Muted else Icons.Sound, if (store.muted) "Ligar a voz" else "Desligar a voz",
                    { coach.mute(!store.muted) }, color = veil(),
                )
            }
            val complete = store.profile.complete
            TextButton(if (complete) "Pronto" else "Sair", if (complete) onDone else onLeave, Modifier.background(veil(), CircleShape), color = Colors.White)
        }
    }
    Row(
        Modifier.column().padding(top = 8.dp).pressable(label = "Ver meu perfil", shape = CardShape, onClick = onProfile)
            .semantics(mergeDescendants = true) {}.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Perfil", style = Type.Small)
        Bar(known, NightScene.accent, Modifier.weight(1f))
        Text(
            when {
                left > 1 -> "Faltam $left perguntas"
                left == 1 -> "Última pergunta"
                store.profile.complete -> "Tudo respondido"
                else -> "Dá pra completar depois"
            },
            style = Type.Small.copy(color = NightScene.accent),
        )
    }
}

@Composable
internal fun ChatLines(lines: List<Line>, saying: String?, thinking: Boolean, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size, saying, thinking, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxWidth().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.column().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            lines.forEachIndexed { index, line ->
                key(index) {
                    when (line.speaker) {
                        Speaker.Coach -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val latest = index == lines.lastIndex && saying == null
                            Said(line.text, latest)
                            if (line.workout.isNotEmpty()) Planned(line.workout, latest)
                        }
                        Speaker.Athlete -> Mine(line)
                        Speaker.Care -> CareCard(line.text)
                    }
                }
            }
            if (saying != null) {
                // The place the line will have, so that it goes on being written once it becomes one.
                key(lines.size) { Said(saying, latest = true, live = true) }
            } else if (thinking) {
                Thinking(NightScene.accent)
            }
        }
    }
}

private val CoachStyle = Type.Body.copy(fontSize = 19.sp, lineHeight = 27.sp)

/** @param live whether it is still arriving. It comes a few words at a time, and this lets them flow. */
@Composable
private fun Said(text: String, latest: Boolean, live: Boolean = false) {
    var shown by remember { mutableIntStateOf(if (live) 0 else Int.MAX_VALUE) }
    LaunchedEffect(text) {
        while (shown < text.length) withFrameNanos { shown += 1 + (text.length - shown) / 16 }
    }
    Text(
        text.take(shown),
        // Read out once it is all there, and not again with every letter.
        Modifier.padding(end = 24.dp).semantics { if (latest && shown >= text.length) liveRegion = LiveRegionMode.Polite },
        CoachStyle.copy(color = if (latest) Colors.White else Colors.Gray),
    )
}

/** The workout as it is by now, under what the coach has to say about it. */
@Composable
private fun Planned(workout: List<String>, latest: Boolean) {
    Column(Modifier.padding(end = 24.dp), Arrangement.spacedBy(6.dp)) {
        workout.forEach { Text(it, style = Type.Small.copy(color = if (latest) Colors.White else Colors.Gray)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mine(line: Line) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(Modifier.widthIn(max = 320.dp).background(Colors.Border, MineShape).padding(16.dp, 12.dp)) { Text(line.text) }
        val fields = line.learned.mapNotNull { Fields[it] }
        if (fields.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp, Alignment.End)) {
                fields.forEach { field ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Check, color = NightScene.accent, size = 14.dp)
                        Text(field.label, style = Type.Small.copy(color = NightScene.accent))
                    }
                }
            }
        }
    }
}

private val MineShape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)

/** Advice to see a doctor, which has to stand out from everything else. */
@Composable
fun CareCard(text: String) {
    Column(Modifier.fillMaxWidth().background(Colors.White, CardShape).padding(18.dp, 14.dp)) {
        Text("Fala com um médico primeiro", style = Type.Strong.copy(color = Colors.Black))
        Text(text, style = Type.Small.copy(color = Colors.Black))
    }
}

@Composable
internal fun Thinking(accent: Color) {
    val transition = rememberInfiniteTransition(label = "thinking")
    Row(Modifier.height(27.dp).semantics { contentDescription = "Pensando" }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        repeat(3) { dot ->
            val glow by transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = dot * 160), RepeatMode.Reverse), label = "dot")
            Box(Modifier.size(8.dp).graphicsLayer { alpha = glow }.background(accent, CircleShape))
        }
    }
}

/** One line of things to tap, and the keyboard or the microphone. It never grows past that. */
@Composable
private fun ColumnScope.Reply(profile: Profile, coach: Coach, onDone: () -> Unit, onLeave: () -> Unit) {
    val conversation = coach.conversation
    coach.ear?.let { return Listening(it, NightScene.accent, coach::cancelListening, coach::finishListening) }

    val complete = profile.complete
    if (conversation.offline) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Tentar de novo", { coach.tryAgain() }, Modifier.weight(1f))
            if (complete) Button("Ver meu resumo", onDone, Modifier.weight(1f), outlined = true) else Button("Continuar depois", onLeave, Modifier.weight(1f), outlined = true)
        }
        return
    }
    if (conversation.finished && !coach.thinking) {
        if (complete) {
            Button("Ver meu resumo", onDone, Modifier.fillMaxWidth())
        } else {
            Button("Responder o que falta", { coach.goOn() }, Modifier.fillMaxWidth())
            TextButton("Continuar depois", onLeave, Modifier.align(Alignment.CenterHorizontally))
        }
        Spacer(Modifier.height(10.dp))
    }
    coach.deaf?.let { Text(it, Modifier.padding(bottom = 10.dp), Type.Small) }
    if (!coach.thinking && !conversation.finished) {
        val field = conversation.question
        val values = field?.let { quickAnswers(it, coach) }.orEmpty()
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            values.forEach { (label, pick) -> Chip(label, pick) }
            conversation.replies.forEach { Chip(it, { coach.answer(it) }) }
            if (field?.noAnswer != null) Chip(field.noAnswer, { coach.answerNone(field) })
            if (conversation.asking.isNotEmpty()) Chip("Deixar pro final", { coach.skip() }, quiet = true)
        }
    }
    Writing(coach.thinking, coach.canListen, coach::listen, coach::answer)
}

/** The answers to [field] that are short enough to tap. Anything else is typed or said. */
@Suppress("UNCHECKED_CAST") // Each kind only ever deals in its own type of value.
private fun quickAnswers(field: Field<*>, coach: Coach): List<Pair<String, () -> Unit>> = when (val kind = field.kind) {
    is Number -> kind.presets.map { value -> kind.say(value) to { coach.answer(field as Field<Double>, value) } }
    is Choice<*> -> kind.options.map { option -> option.label to { coach.answer(field as Field<Any>, option as Any) } }
    is Choices<*> -> kind.options.map { option -> option.label to { coach.answer(field as Field<Any>, listOf(option)) } }
    else -> emptyList()
}

@Composable
internal fun Writing(thinking: Boolean, canListen: Boolean, listen: () -> Unit, answer: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val microphone = rememberMicrophone(listen)
    fun send() {
        if (thinking || text.isBlank()) return
        answer(text)
        text = ""
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextInput(
            text, { text = it }, if (canListen) "Escreve ou fala" else "Escreva uma mensagem", Modifier.weight(1f),
            singleLine = false, action = ImeAction.Send, onDone = ::send,
        )
        if (text.isBlank() && canListen) {
            IconButton(
                Icons.Mic, "Falar", microphone,
                size = 52.dp, color = Colors.White, iconColor = Colors.Black, enabled = !thinking,
            )
        } else {
            IconButton(Icons.Send, "Enviar", ::send, size = 52.dp, color = Colors.White, iconColor = Colors.Black, enabled = !thinking && text.isNotBlank())
        }
    }
}

/** Starts listening, asking Android for the microphone first if it has to. */
@Composable
internal fun rememberMicrophone(onListen: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) onListen() }
    return {
        val allowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (allowed) onListen() else ask.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** While the person talks, and then while what they said is being written down. */
@Composable
internal fun Listening(ear: Ear, accent: Color, onCancel: () -> Unit, onSend: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "listening")
        .animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    Column(Modifier.fillMaxWidth().background(Colors.Card, CardShape).border(1.dp, accent, CardShape).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse }.background(accent, CircleShape))
            Text(if (ear == Ear.Open) "Ouvindo" else "Transcrevendo áudio", style = Type.Small.copy(color = accent))
        }
        Spacer(Modifier.height(8.dp))
        if (ear == Ear.Open) Text("Pode falar. Quando acabar, toca em Enviar.", style = CoachStyle.copy(color = Colors.Gray)) else Thinking(accent)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Cancelar", onCancel, Modifier.weight(1f), outlined = true)
            if (ear == Ear.Open) Button("Enviar", onSend, Modifier.weight(1f))
        }
    }
}

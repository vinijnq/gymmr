package com.gymmr.app.training

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.coach.AI_NOTICE
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.coach.Thinking
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.veil
import kotlinx.coroutines.delay

private const val WEEKS = 4
private const val MOST_DRAWINGS = 10

/** Asks to keep what the plan needs on the server, and then shows the month being put together, week by week. */
@Composable
fun MakeScreen(store: AthleteStore, trainer: Trainer, onClose: () -> Unit, onGym: () -> Unit) {
    BackHandler(onBack = onClose)
    DisposableEffect(trainer) { onDispose { trainer.trouble = null } }
    val making = trainer.making
    val trouble = trainer.trouble
    val needsDoctor = store.profile[Fields.Clear] == Clearance.NeedsDoctor
    // Back to the home by itself once it is there.
    var started by rememberSaveable { mutableStateOf(making != null) }
    LaunchedEffect(making == null, trouble) { if (started && making == null) if (trouble == null) onClose() else started = false }
    fun start() {
        started = true
        trainer.agreeAndMake()
        if (trainer.making == null) started = false
    }

    val scene = Scene.Sunset
    val sun by animateFloatAsState(if (making == null) 0.1f else 0.2f + 0.8f * making.weeks.size / WEEKS, tween(1200), label = "sun")
    val bar: @Composable RowScope.() -> Unit = { IconButton(Icons.Back, "Voltar", onClose, color = veil()) }
    when {
        needsDoctor -> SceneScreen(
            scene, Actor.Dog, sun, "Antes de treinar", "Os sintomas relatados precisam de avaliação médica.", id = "doctor", bar = bar,
            footer = {
                Button(
                    "Tenho liberação médica",
                    {
                        store.profile = store.profile.with(Fields.Clear, Clearance.Cleared)
                        // Whoever has a plan came here from the button that starts a workout.
                        if (store.book.months.isNotEmpty()) onClose()
                    },
                    Modifier.fillMaxWidth(),
                )
                TextButton("Voltar", onClose, Modifier.align(Alignment.CenterHorizontally))
            },
        ) { CareCard(Alarm.ADVICE) }

        !store.gym.saved || store.gym.available.isEmpty() -> SceneScreen(
            scene, Actor.Dog, sun, "Falta a academia", "Informe os aparelhos disponíveis para montar o treino.", id = "gym", bar = bar,
            footer = { Button("Registrar academia", onGym, Modifier.fillMaxWidth()) },
        ) {}

        making != null -> SceneScreen(
            scene, Actor.Athlete, sun, "Montando o plano", "Leva cerca de 3 minutos. Você pode sair do app enquanto o plano é preparado.", id = "making", bar = bar,
        ) { Progress(store, making) }

        else -> SceneScreen(
            scene, Actor.Athlete, sun,
            if (store.book.months.isEmpty()) "Planeje o próximo mês" else "Montar de novo",
            if (store.book.months.isEmpty()) "Quatro semanas de treino com os aparelhos disponíveis na academia." else "O novo plano substitui o atual e encerra este mês de treino.",
            id = "agree", bar = bar,
            footer = { Button(if (trouble == null) "Aceitar e montar treino" else "Tentar de novo", ::start, Modifier.fillMaxWidth()) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (trouble != null) {
                    Box(Modifier.fillMaxWidth().background(Colors.White, CardShape).padding(18.dp, 14.dp)) {
                        Text(trouble.text, style = Type.Body.copy(color = Colors.Black))
                    }
                }
                listOf(
                    "O plano considera seu perfil, os relatos de dor e as cargas que já usa.",
                    "Aos domingos, o plano é ajustado com base nos treinos da semana.",
                    "No fim do mês, confira a evolução por grupo muscular.",
                ).forEach { Promise(it) }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Para gerar e ajustar o plano, o gymmr salva no servidor os dados do perfil, da academia e dos treinos, incluindo dores e lesões. Os dados ficam vinculados à sua conta e são enviados à IA. $AI_NOTICE",
                    style = Type.Small,
                )
            }
        }
    }
}

@Composable
private fun Promise(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(Icons.Check, Modifier.padding(top = 1.dp), Scene.Sunset.accent)
    Text(text)
}

/** What is known already, what the AI is looking at this very moment, and the weeks as they get ready. */
@Composable
private fun Progress(store: AthleteStore, making: Making) {
    val catalog = Catalog.of(LocalContext.current)
    val facts = remember(store.profile, store.gym) { facts(store, catalog) }
    Column(Modifier.animateContentSize(), Arrangement.spacedBy(10.dp)) {
        Column(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(7.dp)) { facts.forEach { Promise(it) } }
        if (making.month == null) Thinking(making, making.considering?.let(catalog::get)) else Part("A ideia do mês", making.month, done = true, now = false)
        repeat(WEEKS) { index ->
            val week = making.weeks.getOrNull(index)
            val now = making.month != null && index == making.weeks.size
            val writing = making.considering?.let(catalog::get)?.let { "Escrevendo: ${it.name}" } ?: "Escrevendo os treinos"
            Part("Semana ${index + 1}", week?.focus ?: writing.takeIf { now }, done = week != null, now = now) {
                // The weeks have nearly the same exercises, so only the last one that got ready shows them.
                if (week != null && index == making.weeks.lastIndex && week.exercises.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                        week.exercises.mapNotNull(catalog::get).take(MOST_DRAWINGS).forEach { Thumb(it, 56.dp, moving = true) }
                    }
                }
            }
        }
    }
}

/** What the plan starts from, in numbers of this person. */
private fun facts(store: AthleteStore, catalog: Catalog): List<String> {
    val profile = store.profile
    val (all, left) = Changer(catalog, store.gym, profile, emptyList()).choices()
    val time = listOfNotNull(
        profile[Fields.TimesPerWeek]?.toInt()?.let { if (it == 1) "1 treino por semana" else "$it treinos por semana" },
        profile[Fields.Minutes]?.toInt()?.let { "$it\u00A0minutos cada" },
    )
    return listOfNotNull(
        time.takeIf { it.isNotEmpty() }?.joinToString(", "),
        "Exercícios disponíveis em ${store.gym.name.ifBlank { "sua academia" }}: $all",
        if (left < all) "Excluídos por dor ou preferência: ${all - left}" else null,
        profile[Fields.Priority]?.takeIf { it.isNotEmpty() }?.let { muscles -> "Prioridade pra ${muscles.map { it.label.lowercase() }.listed()}" },
    )
}

@Composable
private fun Thinking(making: Making, exercise: Exercise?) {
    val accent = Scene.Sunset.accent
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    Row(
        Modifier.fillMaxWidth().background(Colors.Card, CardShape).border(1.dp, accent, CardShape).padding(14.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        AnimatedContent(exercise, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "considering") { one ->
            if (one != null) Thumb(one, 64.dp, moving = true) else Box(Modifier.size(64.dp), Alignment.Center) { Thinking(accent) }
        }
        Column(Modifier.weight(1f)) {
            Text("Escolhendo exercícios e cargas", style = Type.Strong)
            Text(if (exercise == null) "Analisando o perfil" else "Avaliando: ${exercise.name}", style = Type.Small.copy(color = accent))
            Text("Pensando há ${clock(((now - making.since) / 1000).toInt().coerceAtLeast(0))}", style = Type.Small)
        }
    }
}

@Composable
private fun Part(title: String, text: String?, done: Boolean, now: Boolean, more: @Composable () -> Unit = {}) {
    val accent = Scene.Sunset.accent
    Row(
        Modifier.fillMaxWidth().background(if (done || now) Colors.Card else Color.Transparent, CardShape)
            .border(1.dp, if (now) accent else Colors.Border, CardShape).padding(16.dp, 13.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp), Alignment.Center) {
            if (done) Icon(Icons.Check, color = accent, size = 20.dp) else Box(Modifier.size(9.dp).background(if (now) accent else Colors.Empty, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Strong.copy(color = if (done || now) Colors.White else Colors.Gray))
            if (!text.isNullOrBlank()) Text(text, style = Type.Small)
            more()
        }
        if (now) Thinking(accent)
    }
}

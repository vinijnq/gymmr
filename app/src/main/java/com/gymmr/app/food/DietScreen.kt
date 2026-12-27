package com.gymmr.app.food

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.coach.Talk
import com.gymmr.app.coach.Voice
import com.gymmr.app.onboarding.Chips
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.veil
import java.time.LocalDate

/** A question the screen asks before the AI gets to work, and how the answers read. */
private class Pick(val question: String, val options: List<String>, val start: String)

private val BuildPicks = listOf(
    Pick("Qual é o objetivo?", listOf("Sugerir com base no perfil", "Perder gordura", "Ganhar massa", "Manter o peso"), "Sugerir com base no perfil"),
    Pick("Quer cardápio?", listOf("Com cardápio", "Só as metas"), "Com cardápio"),
    Pick("Tem balança de cozinha?", listOf("Tenho balança", "Uso medidas caseiras"), "Uso medidas caseiras"),
)
private val ReviewPicks = listOf(
    Pick("Fome", listOf("Pouca", "Normal", "Muita"), "Normal"),
    Pick("Força no treino", listOf("Subindo", "Igual", "Caindo"), "Igual"),
    Pick("Sono", listOf("Bom", "Mais ou menos", "Ruim"), "Bom"),
)

/** The answers as one message, since the AI reads words. */
private fun List<Pick>.words(answers: List<String>, note: String) =
    zip(answers) { pick, answer -> "${pick.question.trimEnd('?')}: $answer." }.joinToString(" ") + if (note.isBlank()) "" else " ${note.trim()}"

/**
 * Has the diet made, or looked at again: a few taps, then the AI at work, then what came of it with room to
 * talk it over.
 */
@Composable
fun DietScreen(store: AthleteStore, kitchen: Kitchen, voice: Voice?, building: Boolean, today: LocalDate, onLeave: () -> Unit) {
    val table = if (building) kitchen.build else kitchen.review
    // What is finished was seen. What is still being made is picked up where it is the next time.
    val onClose = {
        kitchen.startOver(table)
        onLeave()
    }
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val talk = remember(store, voice) { Talk(voice, scope, store) }
    LifecycleStartEffect(talk) { onStopOrDispose { talk.hush() } }
    if (store.off != null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val accent = FoodScene.accent
    val bar: @Composable RowScope.() -> Unit = { IconButton(Icons.Back, "Voltar", onClose, color = veil()) }
    if (table.lines.isEmpty() && !table.thinking && table.hitch == null) {
        Asking(store, kitchen, table, building, today, accent, bar)
        return
    }
    val done = !table.thinking && table.hitch == null
    val sun by animateFloatAsState(if (done) 0.9f else 0.45f, tween(1200), label = "sun")
    SceneScreen(
        FoodScene, Actor.Athlete, sun,
        when {
            table.thinking && table.lines.size <= 1 -> if (building) "Montando o plano alimentar" else "Lendo as últimas semanas"
            table.changed -> if (building) "Plano alimentar" else "Dieta ajustada"
            building -> "Falta um detalhe"
            else -> "Revisão da dieta"
        },
        if (table.thinking && table.lines.size <= 1) "O processamento continua mesmo se você sair do app." else null,
        id = "diet-result", bar = bar,
        footer = {
            if (done) Button("Pronto", onClose, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Composer(table, talk, "Quer mudar alguma coisa?", accent) { text, photo -> kitchen.say(table, text, photo) }
        },
    ) {
        // The first message was put together here out of taps, so nobody needs to read it.
        TableView(table, kitchen, accent, from = 1)
        val pantry = store.pantry
        if (done && table.changed) {
            pantry.goals?.let { goals ->
                Spacer(Modifier.height(20.dp))
                Card { Column(Modifier.padding(18.dp)) { GoalsText(goals) } }
            }
            if (pantry.menu.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                MenuCard(pantry.menu, accent, ate = { _, _ -> false }, busy = false, onEat = null)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Asking(store: AthleteStore, kitchen: Kitchen, table: Table, building: Boolean, today: LocalDate, accent: Color, bar: @Composable RowScope.() -> Unit) {
    val picks = if (building) BuildPicks else ReviewPicks
    var answers by rememberSaveable { mutableStateOf(picks.map { it.start }) }
    var note by rememberSaveable { mutableStateOf("") }
    SceneScreen(
        FoodScene, Actor.Athlete, 0.2f,
        if (building) "Monte seu plano alimentar" else "Como foram essas semanas?",
        if (building) "Confirme o objetivo e escolha como quer acompanhar as porções." else "A revisão considera as pesagens, as refeições registradas e como foi esse período.",
        id = "diet-ask", bar = bar,
        footer = { Button(if (building) "Montar" else "Revisar", { kitchen.say(table, picks.words(answers, note)) }, Modifier.fillMaxWidth()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            picks.forEachIndexed { index, pick ->
                Column {
                    Text(pick.question, Modifier.semantics { heading() }, Type.Strong)
                    Spacer(Modifier.height(10.dp))
                    Chips(pick.options, { it }, { it == answers[index] }, accent) { one -> answers = answers.toMutableList().also { it[index] = one } }
                }
            }
            TextInput(
                note, { note = it.take(50_000) }, if (building) "Como é sua alimentação no dia a dia? (opcional)" else "Algo mais? Viagem, doença, humor (opcional)",
                Modifier.fillMaxWidth(), singleLine = false,
            )
            if (!building) Basis(store, today)
        }
    }
}

/** What there is to go by. With little, the answer is to wait, and it is good to know why. */
@Composable
private fun Basis(store: AthleteStore, today: LocalDate) {
    val pantry = store.pantry
    val weighed = pantry.scale.recent(today)
    val whole = (0L until Weights.TREND_DAYS).count { pantry.isFull(today.minusDays(it)) }
    Text(
        "Nas últimas 4 semanas: $weighed ${if (weighed == 1) "pesagem" else "pesagens"} e $whole ${if (whole == 1) "dia completo" else "dias completos"} de comida." +
            if (pantry.scale.trend(today) == null || whole < 7) " Mais registros ajudam a avaliar se o plano precisa de ajustes." else "",
        style = Type.Small,
    )
}

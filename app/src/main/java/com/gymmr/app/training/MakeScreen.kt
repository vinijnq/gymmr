package com.gymmr.app.training

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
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

private const val WEEKS = 4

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
            scene, Actor.Dog, sun, "Primeiro o médico", "Tu me contou uma coisa que precisa ser vista antes de treinar.", id = "doctor", bar = bar,
            footer = {
                Button(
                    "Já passei e tô liberado",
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
            scene, Actor.Dog, sun, "Falta a academia", "Sem saber que aparelhos tem lá, eu ia chutar. Registra ela e eu monto.", id = "gym", bar = bar,
            footer = { Button("Registrar academia", onGym, Modifier.fillMaxWidth()) },
        ) {}

        making != null -> SceneScreen(
            scene, Actor.Athlete, sun, "Montando teu mês", "Leva uns minutos. Pode sair do app que eu continuo daqui.", id = "making", bar = bar,
        ) {
            Column(Modifier.animateContentSize(), Arrangement.spacedBy(10.dp)) {
                Stage(if (making.month == null) "Pensando em ti" else "O mês", making.month, done = making.month != null, now = making.month == null)
                repeat(WEEKS) { index ->
                    Stage("Semana ${index + 1}", making.weeks.getOrNull(index), done = index < making.weeks.size, now = making.month != null && index == making.weeks.size)
                }
            }
        }

        else -> SceneScreen(
            scene, Actor.Athlete, sun,
            if (store.book.months.isEmpty()) "Bora montar teu mês" else "Montar de novo",
            if (store.book.months.isEmpty()) "Quatro semanas pensadas pra ti, com o que tem na tua academia." else "O mês de agora fecha aqui e o novo entra no lugar.",
            id = "agree", bar = bar,
            footer = { Button(if (trouble == null) "Aceito, monta meu treino" else "Tentar de novo", ::start, Modifier.fillMaxWidth()) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (trouble != null) {
                    Box(Modifier.fillMaxWidth().background(Colors.White, CardShape).padding(18.dp, 14.dp)) {
                        Text(trouble.text, style = Type.Body.copy(color = Colors.Black))
                    }
                }
                listOf(
                    "Exercícios e cargas saem do teu perfil, das tuas dores e do que tu já levanta.",
                    "Todo domingo eu leio a semana e ajusto a próxima.",
                    "No fim do mês eu mostro o que cada músculo evoluiu.",
                ).forEach { Promise(it) }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pra isso rodar sozinho, teu perfil, tua academia e teus treinos ficam guardados no servidor do gymmr, só na tua conta, e vão pra IA da Mistral, inclusive dores e lesões. Teu nome e teu e-mail não vão pra ela. Em \"Apagar meus dados\" some tudo, aqui e lá.",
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

@Composable
private fun Stage(title: String, text: String?, done: Boolean, now: Boolean) {
    val accent = Scene.Sunset.accent
    Row(
        Modifier.fillMaxWidth().background(if (done || now) Colors.Card else Color.Transparent, CardShape)
            .border(1.dp, if (now) accent else Colors.Border, CardShape).padding(16.dp, 13.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), Alignment.Center) {
            if (done) Icon(Icons.Check, color = accent, size = 20.dp) else Box(Modifier.size(9.dp).background(if (now) accent else Colors.Empty, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Strong.copy(color = if (done || now) Colors.White else Colors.Gray))
            if (!text.isNullOrBlank()) Text(text, style = Type.Small)
        }
        if (now) Thinking(accent)
    }
}

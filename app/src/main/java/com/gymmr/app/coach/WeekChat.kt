package com.gymmr.app.coach

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.home.WeekStrip
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Today
import com.gymmr.app.training.Trainer
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.veil
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeekChat(store: AthleteStore, trainer: Trainer, door: Door, voice: Voice?, catalog: Catalog, day: LocalDate, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scope = rememberCoroutineScope()
    val coach = remember(trainer, door) { WeekCoach(store, trainer, AiApi(door), catalog) }
    val talk = remember(store, voice) { Talk(voice, scope, store) }
    var visible by remember { mutableStateOf(false) }
    LifecycleStartEffect(talk) {
        visible = true
        onStopOrDispose { visible = false; talk.hush() }
    }
    var thinking by remember { mutableStateOf(false) }

    // What already changed, while the coach is still at it.
    var done by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(store, day) {
        store.coachHistory = store.coachHistory.checkIn(store.book, day, store.going.session?.workout)
    }
    fun send(message: String) {
        if (thinking || message.isBlank()) return
        val text = message.trim()
        talk.quiet()
        thinking = true
        store.coachHistory = store.coachHistory.add(Line(Speaker.Athlete, text))
        scope.launch {
            try {
                val lines = coach.answer(text, day) { done = it }
                lines.forEach { store.coachHistory = store.coachHistory.add(it) }
                if (visible) talk.say(lines.joinToString(" ") { it.spoken ?: it.text })
            } catch (e: IOException) {
                val reason = if (e is GarbledAnswer) "Não entendi a resposta. Tente de novo." else e.silence.text
                store.coachHistory = store.coachHistory.add(Line(Speaker.Coach, reason))
            } finally {
                thinking = false
                done = null
            }
        }
    }

    val scene = Scene.Night
    val typing = WindowInsets.isImeVisible
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val lines = store.coachHistory.lines
    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Column(
            Modifier.fillMaxSize().background(LocalGround.current).navigationBarsPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(status + if (typing) 64.dp else 132.dp)) {
                LivingScene(scene, Actor.Dog, Modifier.fillMaxSize(), sun = { 0.65f }, ceiling = status + 40.dp)
                Row(
                    Modifier.align(Alignment.TopCenter).column().padding(top = status + 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    IconButton(Icons.Back, "Voltar", onClose, color = veil())
                    Text("Treinador", Modifier.weight(1f), Type.Title)
                    if (talk.speaks) IconButton(
                        if (store.muted) Icons.Muted else Icons.Sound, if (store.muted) "Ligar a voz" else "Desligar a voz",
                        { store.muted = !store.muted; if (store.muted) talk.quiet() }, color = veil(),
                    )
                }
            }
            if (!typing) {
                val today = Today.of(store.book, day)
                if (today != null && today.month.weekOf(day) != null && today.week.workouts.isNotEmpty()) {
                    Box(Modifier.column().padding(top = 12.dp)) { WeekStrip(today, catalog) }
                }
            }
            val welcome = "O que você quer mudar no treino? Posso encurtar, tirar, trocar ou incluir exercícios, mexer na carga e mudar os dias."
            ChatLines(lines.ifEmpty { listOf(Line(Speaker.Coach, welcome)) }, done, thinking, Modifier.weight(1f))
            Column(Modifier.column().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val ear = talk.ear
                if (ear != null) {
                    Listening(ear, scene.accent, talk::cancel, talk::finish)
                } else {
                    if (!typing && !thinking && lines.none { it.speaker == Speaker.Athlete }) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("Só tenho 40 minutos", { send("Hoje só tenho 40 minutos.") })
                            Chip("Pegar mais leve", { send("Deixa o treino de hoje mais leve.") })
                            Chip("Não vou hoje", { send("Hoje não consigo ir. Passa o treino para outro dia.") })
                        }
                    }
                    talk.deaf?.let { Text(it, style = Type.Small) }
                    Writing(thinking, talk.able, { talk.listen(::send) }, ::send)
                }
            }
        }
    }
}

package com.gymmr.app.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Field
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Topic
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.clickableQuietly
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

/** Everything the app understood, by topic. What it is only guessing says so, and any of it can be changed. */
@Composable
fun ProfileScreen(store: AthleteStore, onBack: () -> Unit, doneText: String, onDone: () -> Unit) {
    var editing by remember { mutableStateOf<Field<*>?>(null) }
    val profile = store.profile
    val scene = Stage.Summary.scene
    val guesses = Fields.All.count { profile.has(it) && !profile.sure(it) }
    CompositionLocalProvider(LocalGround provides Color(scene.front)) { Box(Modifier.fillMaxSize()) {
        SceneScreen(
            scene = scene,
            actor = Actor.Dog,
            sun = profile.completeness,
            title = "O que eu entendi",
            subtitle = when (guesses) {
                0 -> "Toca no que quiser mudar."
                1 -> "Tem um palpite meu. Confere e toca no que quiser mudar."
                else -> "Tem $guesses palpites meus. Confere e toca no que quiser mudar."
            },
            id = "profile",
            bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
            footer = { Button(doneText, onDone, Modifier.fillMaxWidth()) },
        ) {
            if (profile[Fields.Clear] == Clearance.NeedsDoctor) {
                CareCard(Alarm.ADVICE)
                Spacer(Modifier.height(24.dp))
            }
            Topic.entries.forEach { topic ->
                val known = Fields.All.filter { it.topic == topic && profile.has(it) }
                val open = profile.unknown.filter { it.topic == topic }
                if (known.isEmpty() && open.isEmpty()) return@forEach
                Label(topic.label)
                Spacer(Modifier.height(10.dp))
                Card {
                    (known + open).forEachIndexed { index, field ->
                        if (index > 0) Divider()
                        FactRow(profile, field, scene.accent) { editing = field }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        editing?.let { field ->
            FieldEditor(field, profile, scene.accent, onClose = { editing = null }) {
                store.profile = it
                editing = null
            }
        }
    } }
}

@Composable
private fun FactRow(profile: Profile, field: Field<*>, accent: Color, onClick: () -> Unit) {
    val value = profile.say(field)
    Row(
        Modifier.fillMaxWidth().pressable(label = "Mudar", onClick = onClick).semantics(mergeDescendants = true) {}.padding(18.dp, 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(field.label, style = Type.Small)
            Text(value ?: "Não sei ainda", style = if (value == null) Type.Muted else Type.Strong)
        }
        if (value != null && !profile.sure(field)) {
            Text("palpite", Modifier.background(accent, RoundedCornerShape(8.dp)).padding(8.dp, 2.dp), Type.Small.copy(color = Colors.Black))
        }
    }
}

/** One field over whatever is on the screen. */
@Composable
fun <T : Any> FieldEditor(field: Field<T>, profile: Profile, accent: Color, onClose: () -> Unit, onChange: (Profile) -> Unit) {
    BackHandler(onBack = onClose)
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), Alignment.BottomCenter) {
        val tallest = maxHeight * 0.86f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickableQuietly(onClose))
        Column(
            Modifier.fillMaxWidth().heightIn(max = tallest).clip(SheetShape).background(LocalGround.current).background(Colors.Card)
                .clickableQuietly {}.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.column()) {
                Text(field.question, Modifier.semantics { heading() }, Type.Title)
                Spacer(Modifier.height(18.dp))
                Answer(field, profile[field], accent, ready = "Salvar", onAnswer = { onChange(profile.with(field, it)) })
                Row(Modifier.padding(top = 8.dp)) {
                    if (profile.has(field) && !profile.sure(field)) TextButton("Tá certo", { onChange(profile.confirm(field)) }, color = Colors.White)
                    if (profile.has(field) && field !in Fields.Quick) TextButton("Apagar", { onChange(profile.without(field).skip(field)) })
                    TextButton("Fechar", onClose)
                }
            }
        }
    }
}

private val SheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

package com.gymmr.app.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.gymmr.app.athlete.placeAndDetail
import com.gymmr.app.body.BodyMap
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
            // What the chat did not get to, or got no answer for, can be answered right here. What was turned down
            // on a screen was a choice, and can wait at the end.
            val (left, rest) = profile.unknown.partition { !it.later && (!profile.skipped(it) || it.id in store.conversation.tries) }
            Unanswered(if (left.size == 1) "Ficou faltando 1 resposta" else "Ficaram faltando ${left.size} respostas", left, scene.accent) { editing = it }
            Portrait(profile, scene.accent)
            Topic.entries.forEach { topic ->
                val known = Fields.All.filter { it.topic == topic && profile.has(it) }
                if (known.isEmpty()) return@forEach
                Label(topic.label)
                Spacer(Modifier.height(10.dp))
                Card {
                    known.forEachIndexed { index, field ->
                        if (index > 0) Divider()
                        FactRow(profile, field, scene.accent) { editing = field }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            Unanswered("Se quiser contar mais", rest, scene.accent) { editing = it }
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
private fun Unanswered(title: String, fields: List<Field<*>>, accent: Color, onPick: (Field<*>) -> Unit) {
    if (fields.isEmpty()) return
    Label(title)
    Text("Toca pra contar, se quiser.", style = Type.Small)
    Spacer(Modifier.height(12.dp))
    Chips(fields, { it.label }, { false }, accent, onPick)
    Spacer(Modifier.height(24.dp))
}

/** The person as the app sees them: what grows in the color of the scene, what hurts in white. */
@Composable
private fun Portrait(profile: Profile, accent: Color) {
    val focus = profile[Fields.Priority].orEmpty()
    val pains = profile[Fields.Injuries].orEmpty()
    val places = pains.map { placeAndDetail(it).first }.distinct()
    if (focus.isEmpty() && places.isEmpty()) return
    Card(Modifier.semantics(mergeDescendants = true) {}) {
        Row(Modifier.padding(14.dp, 18.dp, 18.dp, 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            BodyMap(
                sex = profile[Fields.SexField],
                tall = 190.dp,
                paint = { part, side ->
                    val place = focus.indexOf(part.muscle)
                    when {
                        part.one != null && places.any { it.equals(part.name(side), ignoreCase = true) } -> Colors.White
                        place >= 0 -> focusColor(place, accent)
                        else -> null
                    }
                },
                modifier = Modifier.weight(1.25f),
                joints = true,
                captions = false,
            )
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                if (focus.isNotEmpty()) Legend("Foco", focus.joinToString(", ") { it.label }, accent)
                if (places.isNotEmpty()) Legend("Cuidado", places.joinToString(", "), Colors.White)
            }
        }
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Legend(title: String, text: String, color: Color) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(9.dp).background(color, CircleShape))
            Text(title, style = Type.Small)
        }
        Text(text, style = Type.Strong)
    }
}

@Composable
private fun FactRow(profile: Profile, field: Field<*>, accent: Color, onClick: () -> Unit) {
    val value = profile.say(field) ?: return
    Row(
        Modifier.fillMaxWidth().pressable(label = "Mudar", onClick = onClick).semantics(mergeDescendants = true) {}.padding(18.dp, 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(field.label, style = Type.Small)
            Text(value, style = Type.Strong)
        }
        if (!profile.sure(field)) {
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
                if (field.id == Fields.Priority.id) {
                    var picked by remember { mutableStateOf(profile[Fields.Priority].orEmpty()) }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        MusclePicker(profile[Fields.SexField], picked, figureHeight(rest = 400.dp), accent) { picked = it }
                        Spacer(Modifier.height(12.dp))
                        Button("Salvar", { onChange(profile.with(Fields.Priority, picked)) }, Modifier.fillMaxWidth(), enabled = picked.isNotEmpty())
                    }
                } else {
                    Answer(field, profile[field], accent, ready = "Salvar", onAnswer = { onChange(profile.with(field, it)) })
                }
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

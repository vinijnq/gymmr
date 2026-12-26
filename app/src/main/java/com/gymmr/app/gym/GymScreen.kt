package com.gymmr.app.gym

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.card
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil

enum class GymMode { Pick, Swipe, List }

internal val GymScene = Scene.Sunset

/** Light behind a piece of equipment, borrowed from the sky of the scene. */
internal val Backdrop = Brush.verticalGradient(
    0f to Color(GymScene.sky[1]), 0.55f to Color(0xFF7A3440), 1f to Color(GymScene.front),
)

@Composable
fun GymInvite(onBack: (() -> Unit)?, onNow: () -> Unit, onLater: () -> Unit) {
    SceneScreen(
        scene = GymScene,
        actor = Actor.Athlete,
        sun = 0.85f,
        title = "E a tua academia?",
        subtitle = "Preciso saber que aparelhos ela tem pra montar teu treino. Leva um minuto.",
        id = "invite",
        bar = { if (onBack != null) IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = {
            Button("Registrar agora", onNow, Modifier.fillMaxWidth())
            TextButton("Depois, quando eu estiver lá", onLater, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Equipment.LegPress, Equipment.Dumbbells, Equipment.LatPulldown).forEach {
                Picture(it.picture, Modifier.weight(1f).aspectRatio(0.72f))
            }
        }
    }
}

@Composable
internal fun Picture(@DrawableRes picture: Int, modifier: Modifier) {
    Box(modifier.clip(PictureShape).background(Backdrop).border(1.dp, Colors.Border, PictureShape), Alignment.Center) {
        EquipmentArt(picture, Modifier.fillMaxSize().padding(6.dp))
    }
}

private val PictureShape = RoundedCornerShape(14.dp)

/** Two ways to say what a gym has. Both write to the same place, so going back and forth loses nothing. */
@Composable
fun GymScreen(store: AthleteStore, onClose: () -> Unit, onSaved: () -> Unit, start: GymMode = if (store.gym.saved) GymMode.List else GymMode.Pick) {
    var mode by rememberSaveable { mutableStateOf(start) }
    val back = { if (mode == start) onClose() else mode = start }
    BackHandler(onBack = back)
    when (mode) {
        GymMode.Pick -> PickWay(back, onPick = { mode = it })
        GymMode.Swipe -> SwipeDeck(store, back, onDone = { mode = GymMode.List })
        GymMode.List -> EquipmentList(
            store, back,
            onSwipe = { mode = GymMode.Swipe },
            onSave = {
                store.gym = store.gym.copy(saved = true)
                onSaved()
            },
        )
    }
}

@Composable
private fun PickWay(onBack: () -> Unit, onPick: (GymMode) -> Unit) {
    SceneScreen(
        scene = GymScene, actor = Actor.Dog, sun = 0.85f,
        title = "Tu conhece bem os aparelhos?",
        subtitle = null,
        id = "pick",
        bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Way("Me mostra um por um", "Tu vê o aparelho e arrasta: direita tem, esquerda não tem.", Equipment.LegPress) { onPick(GymMode.Swipe) }
            Way("Já sei, quero a lista", "Marca tudo de uma vez.", Equipment.Dumbbells) { onPick(GymMode.List) }
        }
    }
}

@Composable
private fun Way(title: String, text: String, item: Equipment, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(shape = CardShape, onClick = onClick).card().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picture(item.picture, Modifier.size(84.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = Type.Strong.copy(fontSize = Type.Strong.fontSize * 1.12f))
            Text(text, style = Type.Small)
        }
    }
}

@Composable
private fun EquipmentList(store: AthleteStore, onBack: () -> Unit, onSwipe: () -> Unit, onSave: () -> Unit) {
    val gym = store.gym
    SceneScreen(
        scene = GymScene, actor = Actor.Dog, sun = 1f,
        title = "O que tem na tua academia",
        subtitle = "Na dúvida, deixa em não sei. Eu não uso o aparelho e te pergunto de novo quando tu estiver lá.",
        id = "list",
        bar = { IconButton(Icons.Back, "Voltar", onBack, color = veil()) },
        footer = {
            Button(
                if (gym.available.isEmpty()) "Marca o que ela tem" else "Salvar academia", onSave,
                Modifier.fillMaxWidth(), enabled = gym.available.isNotEmpty(),
            )
        },
    ) {
        TextInput(gym.name, { store.gym = gym.copy(name = it.take(60)) }, "Nome da academia (opcional)", Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Equipment.entries.forEach { item ->
            EquipmentRow(item, gym[item]) { store.gym = store.gym.with(item, it) }
            Divider()
        }
        if (gym.toCheck.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            TextButton("Ver um por um os que faltam", onSwipe)
        }
        Spacer(Modifier.height(12.dp))
        Text("Modelos 3D: vinish.dev (vinish.dev/free-3d-models), CC BY 4.0, modificados. Barra fixa, extensora e flexora são do gymmr.", style = Type.Small)
    }
}

@Composable
private fun EquipmentRow(item: Equipment, has: Has?, onChange: (Has) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(item.picture, Modifier.size(56.dp))
        Text(item.label, Modifier.weight(1f).padding(horizontal = 12.dp), Type.Strong)
        listOf(Has.No, Has.Unsure, Has.Yes).forEach { option ->
            val on = option == (has ?: Has.Unsure)
            Box(
                Modifier
                    .size(44.dp)
                    .pressable(role = Role.RadioButton) { onChange(option) }
                    .semantics {
                        contentDescription = "${item.label}: ${option.label}"
                        selected = on
                    }
                    .background(if (!on) Color.Transparent else if (option == Has.Yes) GymScene.accent else Colors.Border),
                Alignment.Center,
            ) {
                Icon(option.icon, color = if (!on) Colors.Gray else if (option == Has.Yes) Colors.Black else Colors.White, size = 20.dp)
            }
        }
    }
}

internal val Has.icon get() = when (this) {
    Has.Yes -> Icons.Check
    Has.No -> Icons.Close
    Has.Unsure -> Icons.Unsure
}

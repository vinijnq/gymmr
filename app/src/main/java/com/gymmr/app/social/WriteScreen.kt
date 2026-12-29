package com.gymmr.app.social

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gymmr.app.food.HitchCard
import com.gymmr.app.food.named
import com.gymmr.app.food.rememberPhotos
import com.gymmr.app.home.kilos
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Log
import com.gymmr.app.training.date
import com.gymmr.app.training.doneSets
import com.gymmr.app.training.lifted
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card as Panel
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private const val PHOTO_SIDE = 1440

/** Picks a workout, unless one came along, and shows the post exactly as the others will see it. */
@Composable
internal fun WriteScreen(social: Social, workout: String?, book: Book, catalog: Catalog, now: Instant) {
    // Straight from a workout, somebody may not have been to the feed yet.
    val standing = social.standing
    LaunchedEffect(social) { if (standing == null) social.check() }
    if (standing?.on != true) {
        Plain("Postar treino", social::back) { if (standing == null) Waiting(social) else Invitation(social, standing) }
        return
    }
    var picked by rememberSaveable { mutableStateOf(workout) }
    val log = book.logs.find { it.id == picked }
    if (log == null) Pick(social, book, catalog, now) { picked = it } else Write(social, log, catalog, now)
}

@Composable
private fun Pick(social: Social, book: Book, catalog: Catalog, now: Instant, onPick: (String) -> Unit) {
    val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
    val posted = social.standing?.posted.orEmpty()
    val logs = remember(book.logs, posted) { book.logs.asReversed().filter { it.id !in posted && it.doneSets > 0 }.take(30) }
    Plain("Qual treino?", social::back) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (logs.isEmpty()) item { Text(if (book.logs.isEmpty()) "Termine um treino e ele aparece aqui para postar." else "Todos os seus treinos já estão no feed.", Modifier.column().padding(vertical = 12.dp), Type.Muted) }
            items(logs, key = { it.id }) { log ->
                val scene = remember(log, catalog) { log.scene(catalog) }
                Box(Modifier.column().padding(bottom = 10.dp)) {
                    Panel(Modifier.pressable(shape = CardShape) { onPick(log.id) }.semantics(mergeDescendants = true) {}, Color(scene.front)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PixelScene(scene, Modifier.weight(0.32f).height(96.dp), animated = false)
                            Column(Modifier.weight(0.68f).padding(16.dp, 10.dp)) {
                                Text(log.date.named(today).replaceFirstChar(Char::uppercase), style = Type.Small.copy(color = scene.accent))
                                One(log.title.ifBlank { "Treino" }, Type.Strong)
                                val lifted = log.lifted(catalog).roundToInt()
                                Text(listOfNotNull("${log.doneSets} ${if (log.doneSets == 1) "série" else "séries"}", lifted.takeIf { it > 0 }?.let { kilos(it.toDouble()) }).joinToString("  ·  "), style = Type.Small)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Write(social: Social, log: Log, catalog: Catalog, now: Instant) {
    var shown by remember(log.id) { mutableStateOf<Shown?>(null) }
    LaunchedEffect(log.id) { social.draft(log.id) { shown = it } }
    var caption by rememberSaveable { mutableStateOf("") }
    var scene by rememberSaveable { mutableStateOf(log.scene(catalog)) }
    var photo by remember { mutableStateOf<String?>(null) }
    val image = remember(photo) { photo?.let(::decoded) }
    val photos = rememberPhotos({ photo = it }, PHOTO_SIDE) { social.hitch = "Não consegui abrir essa foto. Escolha outra." }
    val me = social.standing?.me ?: return
    Plain("Postar treino", social::back, scene) {
        Column(Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            shown?.let { PostView(Post("draft", created = now.toString(), by = me.card, workout = it, scene = scene.name, caption = caption.trim()), catalog, now, null, photo = image) }
                ?: Text(if (social.hitch == null) "Preparando o post..." else "", Modifier.column().padding(vertical = 24.dp), Type.Muted)
            Column(Modifier.column().padding(bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
                social.hitch?.let {
                    HitchCard(it)
                    if (shown == null) TextButton("Tentar de novo", { social.draft(log.id) { got -> shown = got } }, color = Colors.White)
                }
                if (shown == null) return@Column
                TextInput(caption, { caption = it.take(300) }, "Escreva uma legenda", Modifier.fillMaxWidth(), singleLine = false, action = ImeAction.Default)
                if (photo == null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    Button("Tirar foto", photos.take, Modifier.weight(1f), outlined = true, icon = { Icon(Icons.Camera, size = 20.dp) })
                    Button("Galeria", photos.choose, Modifier.weight(1f), outlined = true)
                } else Button("Tirar a foto do post", { photo = null }, Modifier.fillMaxWidth(), outlined = true)
                if (photo == null) Scenes(scene) { scene = it }
            }
        }
        Column(Modifier.column().navigationBarsPadding().padding(top = 10.dp, bottom = 16.dp)) {
            Text(
                (if (social.mutual) "Vai aparecer para quem você segue e segue você de volta." else "Vai aparecer para todo mundo que tem perfil no gymmr.") + " Peso do corpo, comida e saúde não vão junto.",
                Modifier.padding(bottom = 10.dp), Type.Small,
            )
            Button(if (social.busy) "Postando..." else "Postar", { social.publish(log.id, caption.trim(), photo, scene) }, Modifier.fillMaxWidth(), enabled = shown != null && !social.busy)
        }
    }
}

@Composable
private fun Scenes(scene: Scene, onPick: (Scene) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
        Scene.entries.forEach { one ->
            val on = one == scene
            Box(
                Modifier.weight(1f).height(52.dp).pressable(shape = Tile, role = Role.RadioButton) { onPick(one) }
                    .semantics { contentDescription = "Paisagem ${one.ordinal + 1}"; selected = on }
                    .border(if (on) 2.dp else 1.dp, if (on) Colors.White else Colors.Border, Tile),
            ) { PixelScene(one, Modifier.fillMaxSize().padding(if (on) 2.dp else 1.dp).clip(Tile), pixel = 1.5.dp, animated = false) }
        }
    }
}

private val Tile = RoundedCornerShape(10.dp)

internal fun decoded(photo: String): ImageBitmap? = Base64.decode(photo, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()

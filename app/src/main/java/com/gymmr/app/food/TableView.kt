package com.gymmr.app.food

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gymmr.app.coach.Listening
import com.gymmr.app.coach.Talk
import com.gymmr.app.coach.Thinking
import com.gymmr.app.coach.rememberMicrophone
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import kotlinx.coroutines.cancel

/** What the AI is up to, by the name of the tool it is using. */
private val Doing = mapOf(
    "buscar_alimento" to "Procurando na tabela",
    "registrar_comida" to "Somando",
    "estimar_gasto" to "Estimando o gasto diário",
    "salvar_metas" to "Fechando as metas",
    "salvar_cardapio" to "Conferindo o cardápio",
    "calcular_tendencia" to "Analisando peso e alimentação",
    "ler_referencia" to "Consultando as anotações",
    "anotar_saude" to "Guardando o cuidado",
)

/**
 * The conversation so far, with what is going on right now at the end.
 *
 * @param from how many of the first lines to leave out, for what the person never typed.
 */
@Composable
fun TableView(table: Table, kitchen: Kitchen, accent: Color, modifier: Modifier = Modifier, from: Int = 0) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        val lines = table.lines.drop(from)
        lines.forEachIndexed { index, line ->
            if (line.mine) {
                Box(Modifier.align(Alignment.End).widthIn(max = 320.dp).background(Colors.Border, MineShape).padding(16.dp, 11.dp)) {
                    Text(if (line.photo) listOf("Foto", line.text).filter(String::isNotEmpty).joinToString(". ") else line.text)
                }
            } else {
                val latest = index == lines.lastIndex && !table.thinking
                Text(line.text, Modifier.semantics { if (latest) liveRegion = LiveRegionMode.Polite }, if (latest) Type.Body else Type.Muted)
            }
        }
        table.saying?.let { saying ->
            if (saying.isNotBlank()) Text(saying.trim())
            if (saying.isBlank() || table.doing != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thinking(accent)
                    Doing[table.doing]?.let { Text(it, style = Type.Small) }
                }
            }
        }
        table.hitch?.let { hitch ->
            HitchCard(hitch.text)
            if (table.canRetry) Button("Tentar de novo", { kitchen.retry(table) }, Modifier.fillMaxWidth(), outlined = true)
        }
    }
}

private val MineShape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)

/** Something did not work, and the person can do something about it. */
@Composable
fun HitchCard(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().background(Colors.White, CardShape).semantics { liveRegion = LiveRegionMode.Polite }.padding(18.dp, 14.dp)) {
        Text(text, style = Type.Body.copy(color = Colors.Black))
    }
}

/**
 * Where things are said: typed, spoken or, for a meal, shown in a photo.
 */
@Composable
fun Composer(
    table: Table, talk: Talk, hint: String, accent: Color,
    // Never saved to screen state or history. Keep the attachment only while its draft is active.
    photoState: MutableState<String?> = remember(table) { mutableStateOf(null) },
    onSay: (text: String, photo: String?) -> Unit,
) {
    var text by table::draft
    var photo by photoState
    var picking by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }
    val camera = rememberPhotos({ photo = it; trouble = null }) { trouble = "Não foi possível abrir a foto. Escolha outra imagem." }
    val microphone = rememberMicrophone { talk.listen { onSay(it, photo); photo = null } }
    fun send() {
        if (table.thinking || (text.isBlank() && photo == null)) return
        onSay(text, photo)
        text = ""
        photo = null
        trouble = null
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        talk.ear?.let { return@Column Listening(it, accent, talk::cancel, talk::finish) }
        val note = trouble ?: talk.deaf
        if (note != null) Text(note, style = Type.Small)
        if (picking) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Tirar foto", { picking = false; camera.take() })
                Chip("Da galeria", { picking = false; camera.choose() })
                Chip("Deixa", { picking = false }, quiet = true)
            }
        }
        if (photo != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Check, color = accent, size = 18.dp)
                Text("Foto pronta", Modifier.weight(1f).padding(horizontal = 8.dp), Type.Small)
                if (talk.able && text.isBlank()) IconButton(Icons.Mic, "Falar sobre a foto", microphone, enabled = !table.thinking)
                TextButton("Remover", { photo = null })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (photo == null) IconButton(Icons.Camera, "Foto da comida", { picking = !picking }, size = 52.dp, enabled = !table.thinking)
            TextInput(text, { text = it.take(200_000) }, hint, Modifier.weight(1f), singleLine = false, action = ImeAction.Send, onDone = ::send)
            if (text.isBlank() && photo == null && talk.able) {
                IconButton(Icons.Mic, "Falar", microphone, size = 52.dp, color = accent, iconColor = Colors.Black, enabled = !table.thinking)
            } else {
                IconButton(Icons.Send, "Enviar", ::send, size = 52.dp, color = accent, iconColor = Colors.Black, enabled = !table.thinking && (text.isNotBlank() || photo != null))
            }
        }
    }
}

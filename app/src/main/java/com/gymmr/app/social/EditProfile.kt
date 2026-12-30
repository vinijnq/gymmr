package com.gymmr.app.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gymmr.app.food.HitchCard
import com.gymmr.app.food.rememberPhotos
import com.gymmr.app.home.Portuguese
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card as Panel
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import java.text.Normalizer

private const val FACE_SIDE = 512

/** A handle out of a name, for a start: "Vinícius Duarte" gets "vinicius.duarte". */
internal fun handleOf(name: String) = Normalizer.normalize(name.lowercase(Portuguese), Normalizer.Form.NFD).replace(Regex("""\p{M}"""), "")
    .replace(Regex("[^a-z0-9]+"), ".").trim('.').take(20).trim('.')

/**
 * Makes the profile, which is what turns it on, or changes it.
 *
 * @param account the name Google gave, to begin with. It goes nowhere unless it is left there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditProfile(social: Social, account: String) {
    val standing = social.standing ?: return
    val me = standing.me
    val first = account.trim().substringBefore(' ')
    var name by rememberSaveable { mutableStateOf(me?.name ?: first) }
    var handle by rememberSaveable { mutableStateOf(me?.handle ?: handleOf(account)) }
    var bio by rememberSaveable { mutableStateOf(me?.bio.orEmpty()) }
    var gym by rememberSaveable { mutableStateOf(me?.gymId) }
    // Null is leaving it as it is, and nothing in it is taking it off.
    var photo by remember { mutableStateOf<String?>(null) }
    var sure by rememberSaveable { mutableStateOf(false) }
    val image = remember(photo) { photo?.takeIf(String::isNotEmpty)?.let(::decoded) }
    val photos = rememberPhotos({ photo = it }, FACE_SIDE) { social.hitch = "Não consegui abrir essa foto. Escolha outra." }
    val links = LocalUriHandler.current
    val agreed = me?.agreed == true
    val face = Card(me?.id ?: "novo", name.ifBlank { "?" }, handle, me?.photo.takeIf { photo == null })
    Plain(if (me == null) "Criar perfil" else "Editar perfil", social::back, face.scene) {
        Column(Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.column().padding(bottom = 24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Face(face, 96.dp, own = image)
                    Column {
                        TextButton("Escolher foto", photos.choose, color = Colors.White)
                        if (face.photo != null || image != null) TextButton("Tirar foto do perfil", { photo = "" })
                        else TextButton("Usar a câmera", photos.take)
                    }
                }
                Label("Nome")
                TextInput(name, { name = it.take(40) }, "Como quer aparecer", Modifier.fillMaxWidth(), action = ImeAction.Next)
                Label("@ para acharem você")
                TextInput(handle, { typed -> handle = typed.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }.take(20) }, "seu.nome", Modifier.fillMaxWidth(), keyboard = KeyboardType.Ascii, action = ImeAction.Next)
                Label("Sobre você (opcional)")
                TextInput(bio, { bio = it.replace('\n', ' ').take(140) }, "O que você treina, seu objetivo", Modifier.fillMaxWidth(), singleLine = false)
                if (standing.gyms.isNotEmpty()) {
                    Label("Mostrar academia")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Não mostrar", { gym = null }, selected = gym == null)
                        standing.gyms.forEach { Chip(it.name, { gym = it.id }, selected = gym == it.id) }
                    }
                }
                if (!agreed) Rules(standing.mutual) { social.rulesPage?.let(links::openUri) }
                if (me != null && agreed) Leaving(social, sure) { sure = true }
            }
        }
        Column(Modifier.column().navigationBarsPadding().padding(top = 10.dp, bottom = 16.dp)) {
            social.hitch?.let { HitchCard(it, Modifier.padding(bottom = 10.dp)) }
            val done = {
                social.save(About(name.trim(), handle, bio.trim(), gym, photo)) {
                    val visiting = social.visiting
                    social.back()
                    // On to somebody to follow, unless there is a workout waiting to be posted.
                    if (me == null && social.trail.isEmpty() && !visiting) social.open(Place.Search)
                }
            }
            Button(if (social.busy) "Salvando..." else if (!agreed) "Aceitar as regras e ligar perfil" else "Salvar", done, Modifier.fillMaxWidth(), enabled = !social.busy && name.isNotBlank() && handle.length >= 3)
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(top = 20.dp, bottom = 8.dp), Type.Strong)

/** The short of it. The whole text is one tap away, and it is what they say yes to. */
@Composable
private fun Rules(mutual: Boolean, onRead: () -> Unit) {
    Spacer(Modifier.height(26.dp))
    Panel {
        Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(8.dp)) {
            Text("Regras do feed", style = Type.Strong)
            Text(if (mutual) "Quem você segue e segue você de volta vê o que você postar. Seu nome, @ e foto aparecem para quem tem perfil." else "Quem tem perfil no gymmr vê seu nome, @, foto e o que você postar.", style = Type.Small)
            Text("Não pode ofensa, assédio, nudez, venda de substância, golpe nem se passar por outra pessoa.", style = Type.Small)
            Text("Dá para denunciar e bloquear. Quem quebra as regras sai do feed.", style = Type.Small)
            TextButton("Ler as regras completas", onRead, color = Colors.White)
        }
    }
}

@Composable
private fun Leaving(social: Social, sure: Boolean, onAsk: () -> Unit) {
    Spacer(Modifier.height(26.dp))
    Divider()
    TextButton("Pessoas bloqueadas", { social.open(Place.Blocked) }, color = Colors.White)
    TextButton("Esconder meu perfil", { social.show(false) }, color = Colors.White)
    TextButton(if (sure) "Apagar perfil, posts e comentários? Não tem volta" else "Apagar tudo do feed", { if (sure) social.erase() else onAsk() }, color = if (sure) Warning else Colors.Gray)
}

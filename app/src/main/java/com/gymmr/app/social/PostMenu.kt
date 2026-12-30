package com.gymmr.app.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymmr.app.food.HitchCard
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Sheet
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.pressable

/** What a complaint is about. @param by whoever is behind it. */
data class Suspect(val kind: String, val id: String, val by: Card, val post: String? = null)

/** Everything that can be done about somebody or something they wrote, on whatever screen it is. */
class PostMenu(private val social: Social) {
    private var about by mutableStateOf<Suspect?>(null)
    private var mine by mutableStateOf(false)
    private var reporting by mutableStateOf(false)
    private var sent by mutableStateOf(false)
    private var sure by mutableStateOf<String?>(null)

    val actions = PostActions(
        onPerson = { social.open(Place.Somebody(it)) }, onOpen = { social.open(Place.Opened(it)) }, onCheer = social::cheer,
        onMenu = { open(Suspect("post", it.id, it.by, it.id), it.mine) },
    )

    /** @param mine whether it is their own, or said to something of theirs, which they may take off. */
    fun open(what: Suspect, mine: Boolean) {
        social.hitch = null
        about = what
        this.mine = mine
        reporting = false
        sent = false
        sure = null
    }

    private fun close() {
        about = null
    }

    /** They lie on top of everything, the bar at the bottom too. */
    @Composable
    fun Sheets() {
        val what = about ?: return
        val name = what.by.name.substringBefore(' ')
        Dialog(::close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            CompositionLocalProvider(LocalGround provides Color(FeedScene.front)) { Sheet(if (sent) "Denúncia enviada" else if (reporting) "Qual é o problema?" else if (what.kind == "profile") what.by.name else if (what.kind == "post") "Este post" else "Este comentário", ::close) {
                social.hitch?.let { HitchCard(it, Modifier.padding(bottom = 12.dp)) }
                when {
                    sent -> {
                        Text("Vamos olhar. ${what.by.name} não fica sabendo que foi você.", style = Type.Muted)
                        Spacer(Modifier.height(18.dp))
                        Button("Bloquear $name também", { social.block(what.by.id, true); close() }, Modifier.fillMaxWidth(), outlined = true)
                        Spacer(Modifier.height(10.dp))
                        Button("Pronto", ::close, Modifier.fillMaxWidth())
                    }
                    reporting -> Reason.entries.forEach { reason -> Row(reason.label) { social.report(what.kind, what.id, reason) { sent = true } } }
                    else -> {
                        val drop = {
                            if (what.kind == "comment") social.uncomment(what.post!!, what.id) else social.drop(what.id)
                            close()
                        }
                        if (what.kind != "profile" && (mine || social.admin)) {
                            val words = if (what.kind == "post") "Apagar post" else "Apagar comentário"
                            Row(if (sure == "drop") "Apagar mesmo? Não tem volta" else if (mine) words else "$words (admin)", strong = sure == "drop") { if (sure == "drop") drop() else sure = "drop" }
                        }
                        if (!what.by.me && what.by.id != social.standing?.me?.id) {
                            Row("Denunciar") { reporting = true }
                            Row(if (sure == "block") "Bloquear mesmo? Vocês deixam de se ver" else "Bloquear $name", strong = sure == "block") {
                                if (sure == "block") { social.block(what.by.id, true); close() } else sure = "block"
                            }
                        }
                    }
                }
            } }
        }
    }

    @Composable
    private fun Row(text: String, strong: Boolean = false, onClick: () -> Unit) {
        Column {
            Row(Modifier.fillMaxWidth().pressable(enabled = !social.busy, onClick = onClick).defaultMinSize(minHeight = 56.dp).padding(vertical = 12.dp), Arrangement.Start, Alignment.CenterVertically) {
                Text(text, style = Type.Strong.copy(color = if (strong) Warning else Colors.White))
            }
            Divider()
        }
    }
}

/** For the last word before something that cannot be taken back. */
internal val Warning = Color(0xFFFF9C8F)

@Composable
fun rememberPostMenu(social: Social): PostMenu = remember(social) { PostMenu(social) }

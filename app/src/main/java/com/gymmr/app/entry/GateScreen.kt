package com.gymmr.app.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.Gate
import com.gymmr.app.home.AccountBar
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import kotlinx.coroutines.launch

/**
 * For whoever is signed in and still has something to do on the site before the app opens. The dog waits with them.
 *
 * @param site where our pages are, without a slash at the end.
 * @param onRetry asks the server again. The app also does it by itself whenever it comes back to the front.
 */
@Composable
fun GateScreen(gate: Gate, account: Account, site: String, onRetry: suspend () -> Unit, onSignOut: () -> Unit, onErase: () -> Unit) {
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    // It brings them back here instead of offering the app again.
    val page = "$site/${gate.page}?de=app"
    var asking by remember { mutableStateOf(false) }
    var note by remember(gate) { mutableStateOf<String?>(null) }
    val scene = Scene.Dusk
    val ground = Color(scene.front)
    CompositionLocalProvider(LocalGround provides ground) {
        BoxWithConstraints(Modifier.fillMaxSize().background(ground).navigationBarsPadding()) {
            // The scene takes what the words leave, and never less than this.
            val words = maxHeight - 160.dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    LivingScene(scene, Actor.Dog, Modifier.fillMaxSize(), sun = { 0.4f }, ceiling = 110.dp)
                    Row(
                        Modifier.align(Alignment.TopCenter).statusBarsPadding().widthIn(max = Space.MaxWidth).fillMaxWidth().padding(horizontal = Space.Margin, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { AccountBar(account, onSignOut, onErase) }
                }
                Column(Modifier.widthIn(max = Space.MaxWidth).fillMaxWidth().heightIn(max = words).verticalScroll(rememberScrollState()).padding(horizontal = Space.Margin)) {
                    Text(if (gate == Gate.NoAccount) "Falta criar tua conta." else "Falta escolher teu plano.", Modifier.semantics { heading() }, EntryTitle)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        note ?: if (gate == Gate.NoAccount) "Cria no nosso site com ${account.email} e volta aqui." else "Escolhe no nosso site com ${account.email} e volta aqui.",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        if (note == null) Soft else Type.Strong,
                    )
                    Spacer(Modifier.height(22.dp))
                    Button(
                        if (gate == Gate.NoAccount) "Criar conta no site" else "Escolher plano no site",
                        onClick = {
                            try {
                                browser.openUri(page)
                            } catch (e: IllegalArgumentException) {
                                // No browser to open it with.
                                note = "Não consegui abrir. Entra em ${page.substringAfter("://").substringBefore("?")} pelo navegador."
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        if (asking) "Conferindo" else if (gate == Gate.NoAccount) "Já criei" else "Já escolhi",
                        onClick = {
                            if (!asking) scope.launch {
                                asking = true
                                onRetry()
                                asking = false
                                note = "Ainda não apareceu aqui. Vê a internet e se a conta do site é ${account.email}."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}

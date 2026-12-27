package com.gymmr.app.notify

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import kotlinx.coroutines.launch

/** No permission prompt, modal or interruption to sign-in and training. */
@Composable
internal fun UpdateNotice(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<Int?>(null) }
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { available = Updates.check(context.applicationContext) }
        onPauseOrDispose { job.cancel() }
    }
    Column(Modifier.fillMaxSize()) {
        available?.let { code ->
            var failed by remember(code) { mutableStateOf(false) }
            fun dismiss() {
                Updates.acknowledge(context, code)
                available = null
            }
            Row(
                Modifier.fillMaxWidth().background(Colors.Black).statusBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (failed) "Abra o site do gymmr para baixar o app." else "Nova versão disponível", Modifier.weight(1f), Type.Small)
                TextButton("Baixar", {
                    try {
                        context.startActivity(Updates.download())
                        dismiss()
                    } catch (_: ActivityNotFoundException) {
                        failed = true
                    }
                }, color = Scene.Valley.accent)
                IconButton(Icons.Close, "Dispensar atualização", ::dismiss)
            }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

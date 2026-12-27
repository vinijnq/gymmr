package com.gymmr.app.notify

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.Door
import com.gymmr.app.coach.NoSession
import com.gymmr.app.coach.await
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** What came of asking for a push: the [seconds] until it gets here, or zero and what is in the way. */
class TestPush(val words: String, val seconds: Int = 0)

/** @param phone Firebase's address for this phone, the only one that gets it. */
suspend fun askForPush(door: Door, phone: String, http: OkHttpClient = AiApi.Http): TestPush = try {
    withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("token", phone) }.toString()
        suspend fun ask() = http.newCall(
            Request.Builder().url("${door.url}/v1/push/test").header("Authorization", "Bearer ${door.token()}")
                .post(body.toRequestBody(AiApi.JsonType)).build(),
        ).await().use { it.code to it.body.string() }

        var (code, text) = ask()
        if (code == 401) {
            door.expired()
            ask().let { code = it.first; text = it.second }
        }
        read(code, text)
    }
} catch (_: NoSession) {
    SignInAgain
} catch (_: IOException) {
    TestPush("Não consegui falar com o servidor. Vê a internet e se ele tá no ar.")
}

private val SignInAgain = TestPush("O servidor não aceitou teu login. Sai da conta e entra de novo.")

private fun read(code: Int, text: String): TestPush {
    val said = try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
    val seconds = (said?.get("seconds") as? JsonPrimitive)?.intOrNull ?: 0
    return when ((said?.get("error") as? JsonPrimitive)?.contentOrNull) {
        "unauthorized" -> SignInAgain
        "push_off" -> TestPush("O push tá desligado no servidor. Falta a FCM_SERVICE_ACCOUNT.")
        "unknown_phone" -> TestPush("O servidor não conhece este celular. Fecha o app de vez, abre de novo e tenta outra vez.")
        "firebase" -> TestPush("O Firebase recusou o envio. O motivo tá no log do servidor.")
        "waiting" -> TestPush("Já tem um a caminho. Fecha o app e espera.", seconds)
        else -> when {
            code == 200 && seconds > 0 -> TestPush("Pedido aceito. Fecha o app e espera.", seconds)
            // What the server says about any address it does not have. The proxy in front of it words it differently.
            code == 404 && text == "404 Not Found" -> TestPush("O servidor ainda não tem este teste. Falta o redeploy.")
            else -> TestPush("O servidor respondeu com erro $code.")
        }
    }
}

/** Only for debug builds. The server counts the time, so that the app can be closed by then. */
@Composable
fun TestPushButton(ask: suspend () -> TestPush) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf<TestPush?>(null) }
    var left by remember { mutableIntStateOf(0) }
    LaunchedEffect(test) {
        val until = SystemClock.elapsedRealtime() + (test?.seconds ?: 0) * 1000L
        while (left > 0) {
            delay(200)
            left = ((until - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)
        }
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Button(
            when {
                asking -> "Pedindo pro servidor"
                left > 0 -> "Chega em $left s"
                else -> "Testar push em 30 segundos"
            },
            onClick = {
                asking = true
                scope.launch {
                    val answer = ask()
                    left = answer.seconds
                    test = answer
                    asking = false
                }
            },
            Modifier.fillMaxWidth(),
            outlined = true,
            enabled = !asking && left == 0,
        )
        Text(
            test.let {
                when {
                    it == null -> "Só no debug. Toca, fecha o app e espera a notificação."
                    it.seconds > 0 && left == 0 -> "Já era pra ter chegado. Se não chegou, procura \"push test\" no log do servidor."
                    else -> it.words
                }
            },
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            Type.Small.copy(textAlign = TextAlign.Center),
        )
    }
}

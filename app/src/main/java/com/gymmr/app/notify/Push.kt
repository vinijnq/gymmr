package com.gymmr.app.notify

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.gymmr.app.BuildConfig
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.coach.AiApi
import com.gymmr.app.coach.ServerDoor
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Messages that our server pushes through Firebase. A build without `app/google-services.json` has no
 * Firebase, and everything here then does nothing.
 */
object Push {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http by lazy { OkHttpClient() }

    fun configured(context: Context) = BuildConfig.SERVER_URL.isNotBlank() && FirebaseApp.getApps(context).isNotEmpty()

    /** Tells the server where to reach this phone. Safe to call every time the app opens. */
    fun register(context: Context) {
        if (!configured(context)) return
        val app = context.applicationContext
        FirebaseMessaging.getInstance().token.addOnSuccessListener { send(app, it) }
    }

    fun send(context: Context, token: String) {
        val session = SessionStore(context)
        if (session.account == null) return
        val server = BuildConfig.SERVER_URL.trimEnd('/')
        scope.launch {
            try {
                val bearer = ServerDoor(server, session, http).token()
                val body = buildJsonObject { put("token", token) }.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url("$server/v1/push/token")
                    .header("authorization", "Bearer $bearer").post(body).build()
                http.newCall(request).execute().use { if (!it.isSuccessful) Log.w("Push", "Server said ${it.code}") }
            } catch (e: IOException) {
                Log.w("Push", "Could not register, will try the next time the app opens", e)
            }
        }
    }

    /** Has the server push something to this phone in a while, and says what is in the way if it cannot. */
    suspend fun test(context: Context, session: SessionStore): TestPush {
        val server = AiApi.server(session) ?: return TestPush("Este APK foi montado sem o endereço do servidor.")
        if (!configured(context)) return TestPush("Este APK foi montado sem o Firebase.")
        if (!Notices.showsPush(context)) return TestPush("As notificações tão desligadas neste celular. Libera o gymmr e a categoria Avisos nas configurações do Android.")
        val phone = suspendCancellableCoroutine<String?> { waiting ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { waiting.resume(if (it.isSuccessful) it.result else null) }
        } ?: return TestPush("O Firebase não deu um endereço pra este celular. Vê a internet e tenta de novo.")
        return askForPush(server, phone)
    }

    /** Stops messages meant for whoever signed out from reaching this phone. */
    fun forget(context: Context) {
        if (configured(context)) FirebaseMessaging.getInstance().deleteToken()
    }
}

/** With the app in the background Android shows the message by itself; this covers the foreground. */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = Push.send(this, token)

    override fun onMessageReceived(message: RemoteMessage) {
        val note = message.notification ?: return
        Notices.show(this, Notices.PUSH, note.title.orEmpty(), note.body.orEmpty())
    }
}

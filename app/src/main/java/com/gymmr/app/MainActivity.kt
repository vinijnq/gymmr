package com.gymmr.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.auth.SignInResult
import com.gymmr.app.entry.EntryScreen
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.samplePlan
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val session = SessionStore(this)
        setContent { GymmrApp(session) }
    }
}

@Composable
fun GymmrApp(session: SessionStore, auth: GoogleAuth = remember { GoogleAuth() }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = session.account

    if (account != null) {
        val plan = remember { samplePlan() }
        HomeScreen(
            plan = plan,
            account = account,
            onSignOut = {
                session.signOut()
                scope.launch { auth.signOut(context) }
            },
        )
        return
    }

    var atLogin by rememberSaveable { mutableStateOf(session.seenLanding) }
    var signingIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    EntryScreen(
        atLogin = atLogin,
        signingIn = signingIn,
        error = error,
        onStart = {
            session.markLandingSeen()
            atLogin = true
        },
        onBack = { atLogin = false },
        onGoogle = {
            signingIn = true
            error = null
            scope.launch {
                when (val result = auth.signIn(context)) {
                    is SignInResult.Success -> session.signIn(result.account)
                    is SignInResult.Failure -> error = result.message
                    SignInResult.Cancelled -> Unit
                }
                signingIn = false
            }
        },
        onSkip = { session.signIn(Account("Teste", "teste@gymmr.app")) }.takeIf { BuildConfig.DEBUG },
    )
}

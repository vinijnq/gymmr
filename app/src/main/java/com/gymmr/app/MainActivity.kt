package com.gymmr.app

import android.Manifest
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.auth.SignInResult
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.ChatScreen
import com.gymmr.app.entry.EntryScreen
import com.gymmr.app.gym.GymMode
import com.gymmr.app.gym.GymScreen
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.ReadyActions
import com.gymmr.app.home.ReadyTab
import com.gymmr.app.home.samplePlan
import com.gymmr.app.notify.Notices
import com.gymmr.app.notify.Push
import com.gymmr.app.notify.Reminders
import com.gymmr.app.onboarding.NoticeStep
import com.gymmr.app.onboarding.Onboarding
import com.gymmr.app.onboarding.ProfileScreen
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.onboarding.VoiceStep
import com.gymmr.app.session.Announcer
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val session = SessionStore(this)
        Notices.createChannels(this)
        Reminders.schedule(this)
        setContent { GymmrApp(session) }
    }
}

@Composable
fun GymmrApp(session: SessionStore, auth: GoogleAuth = remember { GoogleAuth() }, ai: Ai = connectedAi(session)) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = session.account

    if (account != null) {
        val store = remember(account.email) { AthleteStore(context, account.email) }
        // Once per start: the server may have lost the phone's address, or Firebase given it a new one.
        LaunchedEffect(account.email) { Push.register(context) }
        val signOut = {
            Reminders.clear(context)
            Push.forget(context)
            session.signOut()
            scope.launch { auth.signOut(context) }
            Unit
        }
        if (store.stage == Stage.Done) SignedIn(store, account, ai, signOut) else Onboarding(store, ai, account.name.substringBefore(' '))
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
                    is SignInResult.Success -> session.signIn(result.account, result.idToken)
                    is SignInResult.Failure -> error = result.message
                    SignInResult.Cancelled -> Unit
                }
                signingIn = false
            }
        },
        onSkip = { session.signIn(Account("Teste", "teste@gymmr.app")) }.takeIf { BuildConfig.DEBUG },
    )
}

@Composable
private fun connectedAi(session: SessionStore): Ai {
    val context = LocalContext.current
    return remember(session) { Ai.connect(context.applicationContext, session) }
}

private enum class Page { Home, Gym, CheckGym, Profile, Chat, Voice }

/** The home, and what opens on top of it to change what the onboarding found out. */
@Composable
private fun SignedIn(store: AthleteStore, account: Account, ai: Ai, onSignOut: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    val voice = ai.voice?.takeIf { it.speaks }
    val announcer = remember(voice, store) { voice?.let { Announcer(it, store) } }
    AskForPush()
    val home = { page = Page.Home }
    when (page) {
        Page.Home -> {
            // Workouts are still samples, so nobody gets to see them. Meals are too, and say so in the README.
            val plan = remember { samplePlan() }
            HomeScreen(plan, account, onSignOut, announcer) { tab ->
                ReadyTab(
                    tab, store.profile, store.gym, account,
                    ReadyActions(
                        onGym = { page = Page.Gym },
                        onCheckGym = { page = Page.CheckGym },
                        onProfile = { page = Page.Profile },
                        onChat = { page = if (ai.brain != null) Page.Chat else Page.Profile },
                        onErase = {
                            store.eraseEverything()
                            ai.voice?.forget()
                        },
                        onSignOut = onSignOut,
                        onVoice = { page = Page.Voice }.takeIf { voice != null },
                    ),
                )
            }
        }
        Page.Gym -> GymScreen(store, onClose = home, onSaved = home)
        Page.CheckGym -> GymScreen(store, onClose = home, onSaved = home, start = GymMode.Swipe)
        Page.Profile -> {
            BackHandler(onBack = home)
            ProfileScreen(store, onBack = home, doneText = "Fechar", onDone = home)
        }
        Page.Voice -> {
            BackHandler(onBack = home)
            VoiceStep(store, voice, onBack = home, doneText = "Pronto", onDone = home)
        }
        Page.Chat -> if (store.conversation.accepted) {
            ChatScreen(store, ai, onBack = home, onDone = home, more = true)
        } else {
            // Whoever skipped the chat still has to be told where their words go.
            BackHandler(onBack = home)
            NoticeStep(
                store.profile,
                onBack = home,
                onAccept = { store.conversation = store.conversation.copy(accepted = true, offline = false) },
                onSkip = home,
            )
        }
    }
}

/** Push shows nothing without the permission, so a build that has push asks for it at home. */
@Composable
private fun AskForPush() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        // Android itself stops showing the question after it was turned down twice.
        if (Push.configured(context) && !Notices.allowed(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

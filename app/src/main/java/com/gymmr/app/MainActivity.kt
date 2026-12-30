package com.gymmr.app

import android.Manifest
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Clearance
import com.gymmr.app.athlete.Fields
import com.gymmr.app.auth.Account
import com.gymmr.app.auth.GoogleAuth
import com.gymmr.app.auth.SessionStore
import com.gymmr.app.auth.SignInResult
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.ChatScreen
import com.gymmr.app.coach.NOTICE
import com.gymmr.app.coach.WeekChat
import com.gymmr.app.entry.EntryScreen
import com.gymmr.app.entry.GateScreen
import com.gymmr.app.food.DietScreen
import com.gymmr.app.food.FoodActions
import com.gymmr.app.food.FoodCard
import com.gymmr.app.food.FoodTab
import com.gymmr.app.food.HealthScreen
import com.gymmr.app.food.Kitchen
import com.gymmr.app.food.WeighSheet
import com.gymmr.app.food.WeightCard
import com.gymmr.app.food.WeightScreen
import com.gymmr.app.food.off
import com.gymmr.app.food.weighIn
import com.gymmr.app.gym.GymMode
import com.gymmr.app.gym.GymScreen
import com.gymmr.app.home.HomeScreen
import com.gymmr.app.home.ReadyActions
import com.gymmr.app.home.ReadyTab
import com.gymmr.app.home.Tab
import com.gymmr.app.home.TodayTab
import com.gymmr.app.home.TrainingTab
import com.gymmr.app.notify.Notices
import com.gymmr.app.notify.Push
import com.gymmr.app.notify.Reminders
import com.gymmr.app.notify.TrainingInvitation
import com.gymmr.app.notify.UpdateNotice
import com.gymmr.app.notify.Updates
import com.gymmr.app.onboarding.ChangedNotice
import com.gymmr.app.onboarding.NoticeStep
import com.gymmr.app.onboarding.Onboarding
import com.gymmr.app.onboarding.ProfileScreen
import com.gymmr.app.onboarding.Stage
import com.gymmr.app.onboarding.VoiceStep
import com.gymmr.app.rank.RankPages
import com.gymmr.app.rank.RiseScreen
import com.gymmr.app.social.FeedTab
import com.gymmr.app.social.Place
import com.gymmr.app.social.Social
import com.gymmr.app.social.SocialScreens
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Changer
import com.gymmr.app.training.Connection
import com.gymmr.app.training.Doing
import com.gymmr.app.training.Going
import com.gymmr.app.training.HistoryScreen
import com.gymmr.app.training.LocalSprites
import com.gymmr.app.training.MakeScreen
import com.gymmr.app.training.ProgressScreen
import com.gymmr.app.training.Session
import com.gymmr.app.training.SessionScreen
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Today
import com.gymmr.app.training.Trainer
import com.gymmr.app.training.Week
import com.gymmr.app.training.Workout
import com.gymmr.app.training.WorkoutService
import com.gymmr.app.training.scene
import com.gymmr.app.ui.Scene
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val session = SessionStore(this)
        Notices.createChannels(this)
        Reminders.scheduleAll(this)
        if (!BuildConfig.DEBUG) Updates.schedule(this)
        setContent {
            if (BuildConfig.DEBUG) GymmrApp(session)
            else UpdateNotice { GymmrApp(session) }
        }
    }
}

@Composable
fun GymmrApp(session: SessionStore, auth: GoogleAuth = remember { GoogleAuth() }, ai: Ai = connectedAi(session)) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = session.account

    if (account != null) {
        val store = remember(account.email) { AthleteStore.shared(context, account.email) }
        val trainer = remember(store, ai) { Trainer(store, ai.server, Sprites(File(context.noBackupFilesDir, "exercises"), ai.server), scope, ai.food) }
        val online = remember { Connection.watch(context) }
        val kitchen = remember(trainer) { Kitchen(store, ai.food, trainer.line, scope) }
        val social = remember(trainer) { ai.social?.let { Social(it, scope) { trainer.sync() } } }
        val gate = session.gate
        // They start over when the gate opens, since all they had to tell or to ask was turned down until then.
        LaunchedEffect(trainer, gate) { trainer.run(online) }
        LaunchedEffect(store, store.book.months) { Reminders.Training.schedule(context) }
        LaunchedEffect(kitchen, gate) { kitchen.run(online) }
        // Once per start: the server may have lost the phone's address, or Firebase given it a new one.
        LaunchedEffect(account.email, gate) { if (gate == null) Push.register(context) }
        // Whoever went to the site comes back this way, and so does whoever lost the plan in the meantime.
        LifecycleResumeEffect(account.email) {
            val asking = scope.launch { ai.door?.check() }
            onPauseOrDispose { asking.cancel() }
        }
        val signOut = {
            WorkoutService.stop(context)
            Reminders.clearAll(context)
            Push.forget(context)
            session.signOut()
            scope.launch { auth.signOut(context) }
            Unit
        }
        CompositionLocalProvider(LocalSprites provides trainer.sprites) {
            // Whoever is in the middle of a workout finishes it first. All of it is on the phone.
            if (gate != null && store.going.session == null) {
                GateScreen(gate, account, ai.door?.url.orEmpty(), onRetry = { ai.door?.check() }, onSignOut = signOut, onErase = { erase(context, kitchen, trainer, ai) })
            } else if (store.outdated) {
                ChangedNotice(onAccept = { store.noticed = NOTICE }, onDecline = store::withoutAi)
            } else if (store.stage == Stage.Done) {
                val connected by online.collectAsState(true)
                SignedIn(store, trainer, kitchen, social, account, ai, connected, signOut)
            } else {
                Onboarding(store, ai, account.name.substringBefore(' '))
            }
        }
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
                    is SignInResult.Success -> {
                        // Asked before going in, so that nobody sees the app for a moment and then is taken out of it.
                        session.arriving(result.idToken)
                        ai.door?.check()
                        session.signIn(result.account, result.idToken)
                    }
                    is SignInResult.Failure -> error = result.message
                    SignInResult.Cancelled -> Unit
                }
                signingIn = false
            }
        },
    )
}

@Composable
private fun connectedAi(session: SessionStore): Ai {
    val context = LocalContext.current
    return remember(session) { Ai.connect(context.applicationContext, session) }
}

/** Leaves nothing about this account on the phone nor on the server. */
private fun erase(context: Context, kitchen: Kitchen, trainer: Trainer, ai: Ai) {
    kitchen.forget()
    trainer.erase()
    Reminders.Weight.clear(context)
    ai.voice?.forget()
}

private enum class Page { Home, Gym, CheckGym, Profile, Chat, Coach, Make, Workout, Voice, Weight, Health, Build, Review, Progress, History, Rank }

/** The home, and what opens on top of it to change what the onboarding found out. */
@Composable
private fun SignedIn(store: AthleteStore, trainer: Trainer, kitchen: Kitchen, social: Social?, account: Account, ai: Ai, online: Boolean, onSignOut: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    val voice = ai.voice?.takeIf { it.speaks }
    AskForPush()
    val context = LocalContext.current
    val catalog = Catalog.of(context)
    val day = rememberDay()
    val today = Today.of(store.book, day)
    var weighing by rememberSaveable { mutableStateOf(false) }
    // The workout to open in the history, and what for.
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    var doing by rememberSaveable { mutableStateOf(Doing.See) }
    // Where the health questions go on to once they are answered.
    var after by rememberSaveable { mutableStateOf(Page.Home) }
    // Nobody who turned the numbers off is asked for one.
    val withoutNumbers = store.off != null
    LaunchedEffect(withoutNumbers) { if (withoutNumbers) Reminders.Weight.clear(context) }
    val scene = store.going.session?.scene(store.book, catalog)
        ?: today?.workout?.scene(catalog) ?: if (today?.adapting == true) Scene.Beach else Scene.Sunset
    val home = { page = Page.Home }
    val actions = ReadyActions(
        onMake = { page = Page.Make },
        onGym = { page = Page.Gym },
        onCheckGym = { page = Page.CheckGym },
        onProfile = { page = Page.Profile },
        onChat = { page = if (ai.brain != null) Page.Chat else Page.Profile },
        onErase = { erase(context, kitchen, trainer, ai) },
        onSignOut = onSignOut,
        onVoice = { page = Page.Voice }.takeIf { voice != null },
    )
    fun train(workout: Workout, week: Week) {
        // Only one at a time, and never against what a doctor still has to look at.
        if (store.going.session == null) {
            if (store.profile[Fields.Clear] == Clearance.NeedsDoctor) {
                page = Page.Make
                return
            }
            val fresh = Session.of(workout, week, LocalDate.now(), System.currentTimeMillis())
            // The gym or a pain may have changed since the plan was made.
            store.going = Going(Changer(catalog, store.gym, store.profile, store.book.logs).checked(fresh))
        }
        page = Page.Workout
    }
    fun diet(to: Page) {
        after = to
        page = if (store.profile.healthTold) to else Page.Health
    }
    val food = FoodActions(
        onWeight = { page = Page.Weight },
        onWeigh = { weighing = true },
        onHealth = { after = Page.Home; page = Page.Health },
        onBuild = { diet(Page.Build) },
        onReview = { diet(Page.Review) },
    )
    val rest = @Composable { onFood: () -> Unit ->
        if (!withoutNumbers) WeightCard(store.pantry.scale, day, food.onWeight, food.onWeigh)
        FoodCard(store, day, onFood)
    }
    val homeState = rememberSaveableStateHolder()
    // Somebody or something of the feed is open, over whatever page it was opened from.
    if (social != null && social.trail.isNotEmpty()) {
        SocialScreens(social, store.book, catalog, account.name, rememberNow())
        return
    }
    when (page) {
        Page.Home -> homeState.SaveableStateProvider(Page.Home) {
            HomeScreen(scene, food = { FoodTab(store, kitchen, ai.voice, day, food, it) }, onCoach = ai.door?.let { { page = Page.Coach } }, feed = social?.let { { onScene -> FeedTab(it, catalog, rememberNow(), onScene) } }) { tab, onFood ->
                when {
                    today == null -> ReadyTab(tab, store.profile, store.gym, account, actions) { rest(onFood) }
                    tab == Tab.Today -> TodayTab(
                        today, store.going.session, catalog, account,
                        onTrain = { train(it, today.week) }, onMake = actions.onMake, onSignOut = onSignOut, onErase = actions.onErase, onVoice = actions.onVoice,
                        onLog = { log, what -> shown = log.id; doing = what; page = Page.History },
                    ) {
                        TrainingInvitation(store.profile, today.book, day)
                        rest(onFood)
                    }
                    else -> TrainingTab(today, catalog, store.profile, store.gym, actions, onTrain = { train(it, today.week) }, onProgress = { page = Page.Progress }, onHistory = { shown = null; page = Page.History }, rank = store.climb.rank, onRank = { page = Page.Rank }.takeIf { store.book.agreed && ai.server != null })
                }
            }
        }
        Page.Workout -> if (store.going.session != null) SessionScreen(store, trainer, ai, scene, online, home) else LaunchedEffect(Unit) { home() }
        Page.Make -> MakeScreen(store, trainer, onClose = home, onGym = { page = Page.Gym })
        Page.Gym -> GymScreen(store, onClose = home, onSaved = home)
        Page.CheckGym -> GymScreen(store, onClose = home, onSaved = home, start = GymMode.Swipe)
        Page.Profile -> {
            BackHandler(onBack = home)
            ProfileScreen(store, onBack = home, doneText = "Fechar", onDone = home, onWeight = { page = Page.Weight }.takeIf { store.pantry.weights.isNotEmpty() })
        }
        Page.Rank -> homeState.SaveableStateProvider(Page.Rank) { RankPages(store, trainer, social, catalog, onBack = home) }
        Page.Progress -> ProgressScreen(store.book, catalog, day, home)
        Page.History -> HistoryScreen(store.book, catalog, day, trainer::correct, home, shown, doing, onPost = social?.let { { log -> it.open(Place.Write(log.id)) } })
        Page.Weight -> WeightScreen(store, kitchen, day, home)
        Page.Health -> HealthScreen(store, onBack = home) { page = if (store.off == null) after else Page.Home }
        Page.Build, Page.Review -> DietScreen(store, kitchen, ai.voice, page == Page.Build, day, home)
        Page.Voice -> {
            BackHandler(onBack = home)
            VoiceStep(store, voice, onBack = home, doneText = "Pronto", onDone = home)
        }
        Page.Coach, Page.Chat -> if (store.conversation.accepted && page == Page.Coach && ai.door != null) {
            WeekChat(store, trainer, ai.door, ai.voice, catalog, day, home)
        } else if (store.conversation.accepted) {
            ChatScreen(store, ai, onBack = home, onDone = home, more = true)
        } else {
            // Whoever skipped the chat still has to be told where their words go.
            BackHandler(onBack = home)
            NoticeStep(
                store.profile,
                onBack = home,
                onAccept = {
                    store.noticed = NOTICE
                    store.conversation = store.conversation.copy(accepted = true, offline = false)
                },
                onSkip = home,
                coaching = page == Page.Coach,
            )
        }
    }
    // Never in the middle of anything: it waits for them to be back here.
    if (page == Page.Home && !weighing && store.going.session == null && store.climb.rises.isNotEmpty()) {
        RiseScreen(store.climb.rises, onSee = { store.climb = store.climb.copy(rises = emptyList()); page = Page.Rank }) { store.climb = store.climb.copy(rises = emptyList()) }
    }
    if (weighing && !withoutNumbers) {
        WeighSheet(store, day, day, onClose = { weighing = false }) { at, kg ->
            store.weighIn(context, at, kg, day)
            weighing = false
        }
    }
}

/** Today, which changes under an app that stays open past midnight. */
@Composable
private fun rememberDay(): LocalDate {
    var day by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(day) {
        val now = ZonedDateTime.now()
        val midnight = day.plusDays(1).atStartOfDay(now.zone)
        delay((midnight.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(1))
        day = LocalDate.now()
    }
    LifecycleResumeEffect(Unit) {
        day = LocalDate.now()
        onPauseOrDispose {}
    }
    return day
}

/** What time it is, for saying how long ago something was. */
@Composable
private fun rememberNow(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Instant.now()
        }
    }
    return now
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

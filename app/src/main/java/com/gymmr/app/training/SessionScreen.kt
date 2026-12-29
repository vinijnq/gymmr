package com.gymmr.app.training

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.coach.Ai
import com.gymmr.app.coach.Alarm
import com.gymmr.app.coach.CareCard
import com.gymmr.app.coach.Listening
import com.gymmr.app.coach.Thinking
import com.gymmr.app.coach.rememberMicrophone
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import com.gymmr.app.notify.Notices
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Bar
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.ButtonShape
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.clickableQuietly
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** What lies on top of the workout. */
private enum class Sheet { None, List, Pain }

/**
 * The workout going on, one exercise at a time. Made for one sweaty hand: everything that is touched in
 * every set is big and in the lower half, and saying how a set felt is also what marks it as done.
 *
 * @param online whether there is a connection. Nothing here waits for one but talking to the coach.
 */
@Composable
fun SessionScreen(store: AthleteStore, trainer: Trainer, ai: Ai, scene: Scene, online: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val catalog = Catalog.of(context)
    val session = store.going.session ?: return
    // It goes on without this screen, which only comes and goes.
    val underway = remember(store, ai, session.id) { Underway.of(context, store, ai) }
    val coach = underway.coach
    var ending by rememberSaveable { mutableStateOf(false) }
    LifecycleStartEffect(underway, session.stopped) {
        underway.seen = true
        // While it is in sight, because Android starts none for an app in the background.
        if (!session.stopped) WorkoutService.start(context)
        onStopOrDispose {
            underway.seen = false
            coach.unseen()
        }
    }
    AskToNotify()
    LaunchedEffect(coach, store.muted, online) { if (online) coach.prepare() }
    KeepScreenOn()
    // An app that was updated halfway through a workout may not know an exercise any more.
    val unknown = session.current?.let { catalog[it.id] == null } == true
    LaunchedEffect(unknown) { if (unknown) coach.check() }

    fun finish() {
        trainer.finish(session, System.currentTimeMillis(), catalog)
        onClose()
    }
    when {
        session.stopped -> {
            BackHandler {}
            Stopped(onEnd = ::finish, onSlip = coach::resume)
        }
        session.finished || ending -> {
            BackHandler { if (session.finished) onClose() else ending = false }
            Summary(session, coach, catalog, scene, online, onEnd = ::finish, onUndo = { if (session.finished) coach.undoSet() else ending = false })
        }
        else -> {
            var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
            BackHandler { if (sheet != Sheet.None) sheet = Sheet.None else onClose() }
            CompositionLocalProvider(LocalGround provides Color(scene.front)) {
                Box(Modifier.fillMaxSize().background(LocalGround.current)) {
                    Exercising(coach, session, scene, online, store.muted, onClose, onSheet = { sheet = it })
                    Sheet(sheet != Sheet.None, onDismiss = { sheet = Sheet.None }) {
                        when (sheet) {
                            Sheet.List -> ListSheet(session, catalog, scene, onPick = { coach.first(it); sheet = Sheet.None }, onEnd = { sheet = Sheet.None; ending = true })
                            Sheet.Pain -> PainSheet(
                                catalog[(coach.question ?: session.current)?.id.orEmpty()],
                                onPlace = { sheet = Sheet.None; coach.hurts(it) },
                                onAlarm = { sheet = Sheet.None; coach.stop() },
                            )
                            Sheet.None -> Unit
                        }
                    }
                }
            }
        }
    }
}

/** Without a yes the workout goes on behind a locked phone all the same, but there is nothing to see or touch there. */
@Composable
private fun AskToNotify() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) WorkoutService.start(context) }
    // Android itself stops asking after two times no.
    LaunchedEffect(Unit) { if (!Notices.allowed(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Seconds left to show, counted by the clock on the wall, so that locking the phone does not stretch it. */
@Composable
private fun rememberRest(until: Long): Int {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        now = System.currentTimeMillis()
        if (now >= until) return@LaunchedEffect
        while (now < until) {
            delay(200)
            now = System.currentTimeMillis()
        }
    }
    // The clock is looked at five times a second, but only a new second is worth drawing the screen again for.
    val left by remember(until) { derivedStateOf { ((until - now + 999) / 1000).coerceAtLeast(0).toInt() } }
    return left
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Exercising(coach: SessionCoach, session: Session, scene: Scene, online: Boolean, muted: Boolean, onClose: () -> Unit, onSheet: (Sheet) -> Unit) {
    val block = session.current ?: return
    val exercise = coach.catalog[block.id] ?: return
    val rest = rememberRest(session.restUntil)
    val question = session.question.takeIf { rest > 0 }
    val hint = coach.hint.takeIf { rest > 0 }
    val typing = WindowInsets.isImeVisible
    val sun by animateFloatAsState(session.doneSets / session.totalSets.toFloat(), tween(1200), label = "sun")
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // Looked at only while measuring, so that the keyboard sliding in moves things without composing them again.
    val keyboard = WindowInsets.ime.exclude(WindowInsets.navigationBars)
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
        val spare = maxHeight / LocalDensity.current.fontScale
        val tight = spare < 700.dp
        val pixel = if (typing || spare < 640.dp) 1.dp else if (spare < 780.dp) 1.5.dp else 2.dp
        val whole = constraints.maxHeight
        // Words and buttons are measured first, and the landscape takes what they leave.
        Layout(
            modifier = Modifier.imePadding().verticalScroll(rememberScrollState()),
            content = {
                Box {
                    ExerciseScene(scene, exercise, Modifier.fillMaxSize(), sun = { sun }, ceiling = statusBar + 58.dp, pixel = pixel)
                    TopBar(coach, session, online, muted, Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp), onClose, onList = { onSheet(Sheet.List) })
                }
                Column(Modifier.column().padding(top = 8.dp, bottom = 16.dp).animateContentSize(tween(220))) {
                    Naming(exercise, block, resting = rest > 0, cue = !tight && coach.note == null && question == null && hint == null && !typing, scene.accent)
                    if (!typing) {
                        Spacer(Modifier.height(14.dp))
                        if (exercise.cardio && rest == 0) Moving(session, exercise, block, coach, scene.accent) else if (rest > 0) Resting(rest, session, exercise, block, coach, scene.accent) else Working(session, exercise, block, coach, scene.accent)
                    }
                    Spacer(Modifier.height(14.dp))
                    Asking(coach, scene.accent, session, exercise, block, hint, question, onPain = { onSheet(Sheet.Pain) })
                }
            },
        ) { (art, body), limits ->
            val words = body.measure(limits.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
            val room = whole - keyboard.getBottom(this)
            val picture = art.measure(Constraints.fixed(limits.maxWidth, (room - words.height).coerceAtLeast((statusBar + if (typing) 60.dp else 150.dp).roundToPx())))
            layout(limits.maxWidth, picture.height + words.height) {
                picture.place(0, 0)
                words.place((limits.maxWidth - words.width) / 2, picture.height)
            }
        }
    }
}

@Composable
private fun TopBar(coach: SessionCoach, session: Session, online: Boolean, muted: Boolean, modifier: Modifier, onClose: () -> Unit, onList: () -> Unit) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Back, "Voltar pro início, o treino fica salvo", onClose, color = veil())
            Spacer(Modifier.weight(1f))
            if (coach.talk.speaks) {
                IconButton(if (muted) Icons.Muted else Icons.Sound, if (muted) "Ligar a voz" else "Desligar a voz", { coach.mute(!muted) }, color = veil())
            }
            val at = session.blocks.count { it.finished } + 1
            Row(
                Modifier.pressable(label = "Ver o treino todo", shape = CircleShape, onClick = onList).background(veil()).border(1.dp, Colors.Border, CircleShape).height(48.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.List, size = 18.dp)
                Text("$at de ${session.blocks.size}", style = Type.Strong)
            }
        }
        AnimatedVisibility(!online) {
            Text(
                "Sem internet. O treino continua salvo neste celular.",
                Modifier.padding(top = 8.dp).background(veil(), CircleShape).padding(14.dp, 7.dp),
                Type.Small.copy(color = Colors.White),
            )
        }
    }
}

@Composable
private fun Naming(exercise: Exercise, block: Block, resting: Boolean, cue: Boolean, accent: Color) {
    val set = block.done.size + 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (exercise.cardio && block.sets == 1) "Cardio" else if (resting) "Depois do descanso, série $set de ${block.sets}" else "Série $set de ${block.sets}",
            Modifier.weight(1f), Type.Strong.copy(color = accent),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(block.sets) { Box(Modifier.size(if (it == block.done.size) 20.dp else 9.dp, 9.dp).background(if (it < block.done.size) accent else if (it == block.done.size) Colors.White else Colors.Empty, CircleShape)) }
        }
    }
    Text(exercise.name, Modifier.semantics { heading() }, Type.Title)
    if (cue) Text(exercise.cue, Modifier.padding(top = 4.dp), Type.Small)
}

private val Figures = Type.Display.copy(fontSize = 42.sp, lineHeight = 46.sp, textAlign = TextAlign.Center)
internal val PanelHeight
    @Composable get() = LocalDensity.current.fontScale.coerceAtLeast(1f).let { maxOf(90.dp + 68.dp * it, 60.dp + 88.dp * it) }

@Composable
private fun Working(session: Session, exercise: Exercise, block: Block, coach: SessionCoach, accent: Color) {
    val plan = block.planned
    val few = if (exercise.timed) 5 else 1
    Row(Modifier.fillMaxWidth().height(PanelHeight), Arrangement.spacedBy(12.dp)) {
        if (exercise.load != Load.Body) {
            val step = exercise.load.step
            Dial(
                block.kg.formatted(), "kg ${exercise.load.each}", "carga",
                onLess = { coach.session.current?.let { coach.adjust((it.kg - step).coerceAtLeast(0.0), it.reps) } },
                onMore = { coach.session.current?.let { coach.adjust(it.kg + step, it.reps) } },
                Modifier.weight(1f), accent, plan = kilos(plan.kg).takeIf { plan.kg != block.kg },
                onPlan = { coach.session.current?.let { coach.adjust(it.planned.kg, it.reps) } },
            )
        }
        Dial(
            block.reps.toString(), if (exercise.timed) "segundos" else "repetições", if (exercise.timed) "segundos" else "repetições",
            onLess = { coach.session.current?.let { coach.adjust(it.kg, (it.reps - few).coerceAtLeast(1)) } },
            onMore = { coach.session.current?.let { coach.adjust(it.kg, it.reps + few) } },
            Modifier.weight(1f), accent, plan = exercise.count(plan.reps).takeIf { plan.reps != block.reps },
            onPlan = { coach.session.current?.let { coach.adjust(it.kg, it.planned.reps) } },
        )
    }
    Spacer(Modifier.height(14.dp))
    Feeling("Como foi a série?", session, coach)
}

/** Minutes on a machine: how many, and then a clock that counts them down. */
@Composable
private fun Moving(session: Session, exercise: Exercise, block: Block, coach: SessionCoach, accent: Color) {
    val minutes = block.reps
    val since = session.since
    val left = rememberRest(since?.plus(minutes * 60_000L) ?: 0)
    if (since == null) {
        Row(Modifier.fillMaxWidth().height(PanelHeight), Arrangement.spacedBy(12.dp)) {
            Dial(
                minutes.toString(), "minutos", "minutos",
                onLess = { coach.session.current?.let { coach.adjust(it.kg, (it.reps - 1).coerceAtLeast(1)) } },
                onMore = { coach.session.current?.let { coach.adjust(it.kg, it.reps + 1) } },
                Modifier.weight(1f), accent, plan = exercise.count(block.planned.reps).takeIf { block.planned.reps != minutes },
                onPlan = { coach.session.current?.let { coach.adjust(it.kg, it.planned.reps) } },
            )
            Box(
                Modifier.weight(1f).fillMaxHeight().pressable(label = "Começar a contar ${exercise.count(minutes)}", shape = CardShape, onClick = coach::start).background(accent),
                Alignment.Center,
            ) { FitText("Começar", Type.Title.copy(color = Colors.Black)) }
        }
    } else {
        Column(
            Modifier.fillMaxWidth().height(PanelHeight).clip(CardShape).background(Colors.Card).border(1.dp, Colors.Border, CardShape).padding(horizontal = 18.dp),
            Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(if (left > 0) "Faltam" else "Tempo", style = Type.Small)
                    FitText(clock(left), Type.Display.copy(fontSize = 56.sp, lineHeight = 60.sp))
                }
                SmallUndo("Zerar", coach::cancel)
            }
            Spacer(Modifier.height(8.dp))
            val gone by animateFloatAsState(1 - left / (minutes * 60f), tween(900), label = "cardio")
            Bar(gone, accent)
        }
    }
    Spacer(Modifier.height(14.dp))
    Feeling(if (since != null && left > 0) "Como foi até aqui?" else "Como foi o exercício?", session, coach)
}

/** Saying how it felt is also what marks it as done. */
@Composable
private fun Feeling(question: String, session: Session, coach: SessionCoach) {
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(question, Modifier.weight(1f), Type.Small)
        if (session.doneSets > 0) SmallUndo("Desfazer série", coach::undoSet)
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Feel.entries.forEach { feel ->
            Box(
                Modifier.weight(if (feel == Feel.Good) 1.25f else 1f)
                    .pressable(label = "Marcar a série como feita") { haptics.performHapticFeedback(HapticFeedbackType.Confirm); coach.complete(feel) }
                    .background(if (feel == Feel.Good) Colors.White else Colors.Card)
                    .border(1.dp, if (feel == Feel.Good) Color.Transparent else Colors.Border, ButtonShape)
                    .defaultMinSize(minHeight = 66.dp).padding(horizontal = 6.dp),
                Alignment.Center,
            ) { FitText(feel.label, Type.Strong.copy(fontSize = 17.sp, color = if (feel == Feel.Good) Colors.Black else Colors.White)) }
        }
    }
}

@Composable
private fun SmallUndo(text: String, onClick: () -> Unit) {
    Row(
        Modifier.pressable(onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 8.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Undo, color = Colors.Gray, size = 16.dp)
        Text(text, style = Type.Small)
    }
}

private val PlanInset = 6.dp

/** What the plan was, there for as long as the numbers are something else, whoever changed them. A tap goes back to it. */
@Composable
private fun Planned(plan: String, accent: Color, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.pressable(label = "Voltar pro plano", shape = CircleShape, onClick = onBack).padding(horizontal = PlanInset),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Undo, color = accent, size = 13.dp)
        FitText("Plano: $plan", Type.Small.copy(fontSize = 13.sp, lineHeight = 18.sp, color = accent))
    }
}

/**
 * A number with a big minus and a big plus under it. Holding one keeps going.
 *
 * @param plan what it was going to be, or null if that is what it is.
 */
@Composable
internal fun Dial(
    value: String, unit: String, what: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier,
    accent: Color, plan: String? = null, onPlan: () -> Unit = {},
) {
    Column(modifier.fillMaxHeight().clip(CardShape).background(Colors.Card).border(1.dp, Colors.Border, CardShape)) {
        Column(Modifier.fillMaxWidth().weight(1f).semantics(mergeDescendants = true) {}.padding(horizontal = 8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            FitText(value, Figures)
            FitText(unit, Type.Small)
            if (plan != null) Planned(plan, accent, onPlan)
        }
        Divider()
        Row(Modifier.height(54.dp)) {
            Hold(Icons.Minus, "Menos $what", onLess, Modifier.weight(1f))
            Box(Modifier.size(1.dp, 54.dp).background(Colors.Border))
            Hold(Icons.Plus, "Mais $what", onMore, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun Hold(icon: ImageVector, label: String, onTick: () -> Unit, modifier: Modifier) {
    val tick by rememberUpdatedState(onTick)
    val haptics = LocalHapticFeedback.current
    var down by remember { mutableStateOf(false) }
    Box(
        modifier.fillMaxHeight().background(if (down) Colors.Border else Color.Transparent)
            // A button of its own even inside a sheet, which would otherwise swallow it for screen readers and tests.
            .semantics(mergeDescendants = true) { contentDescription = label; role = Role.Button; onClick { tick(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    down = true
                    fun go() {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        tick()
                    }
                    var wait = 420L
                    var ticked = false
                    // Until the finger lifts, faster and faster. A scroll takes the gesture away and counts for nothing.
                    while (true) {
                        val over = withTimeoutOrNull(wait) { waitForUpOrCancellation() to true }
                        if (over != null) {
                            if (over.first != null && !ticked) go()
                            break
                        }
                        go()
                        ticked = true
                        wait = (wait * 0.7).toLong().coerceAtLeast(70L)
                    }
                    down = false
                }
            },
        Alignment.Center,
    ) { Icon(icon, size = 24.dp) }
}

@Composable
private fun Resting(rest: Int, session: Session, exercise: Exercise, block: Block, coach: SessionCoach, accent: Color) {
    Column(
        Modifier.fillMaxWidth().height(PanelHeight).clip(CardShape).background(Colors.Card).border(1.dp, Colors.Border, CardShape).padding(horizontal = 18.dp),
        Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                FitText("Descansa", Type.Small)
                FitText(clock(rest), Type.Display.copy(fontSize = 56.sp, lineHeight = 60.sp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(exercise.spelled(block.reps), style = Type.Strong)
                Text(exercise.say(block.kg), style = Type.Strong)
                if (exercise.load.each.isNotEmpty() && exercise.load != Load.Added) Text(exercise.load.each, style = Type.Small)
            }
        }
        exercise.planned(block)?.let { plan -> Planned(plan, accent, { coach.adjust(block.planned.kg, block.planned.reps) }, Modifier.align(Alignment.End).offset(x = PlanInset)) }
        Spacer(Modifier.height(8.dp))
        val left by animateFloatAsState(rest / session.restFor.coerceAtLeast(1).toFloat(), tween(900), label = "rest")
        Bar(left, accent)
    }
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (coach.looking) "Vendo a próxima série" else "Aviso no fim do descanso", Modifier.weight(1f), Type.Small)
        SmallUndo("Desfazer série", coach::undoSet)
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button("+30 s", coach::moreRest, Modifier.weight(1f).heightIn(min = 66.dp), outlined = true)
        Button("Continuar treino", coach::skipRest, Modifier.weight(2.2f).heightIn(min = 66.dp))
    }
}

/** What the coach did and said, the quick buttons, and the ways to talk to it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Asking(coach: SessionCoach, accent: Color, session: Session, exercise: Exercise, block: Block, hint: Hint?, question: Block?, onPain: () -> Unit) {
    coach.talk.ear?.let { return Listening(it, accent, onCancel = coach.talk::cancel, onSend = coach.talk::finish) }

    val note = coach.note
    if (note != null) {
        NoteCard(note, coach, session, accent)
    } else if (hint != null) {
        NextSet(hint, exercise, coach, accent)
    } else if (question != null) {
        coach.talk.deaf?.let { Text(it, Modifier.padding(bottom = 8.dp), Type.Small) }
        Why(question, coach, session, onPain)
    } else {
        coach.talk.deaf?.let { Text(it, Modifier.padding(bottom = 8.dp), Type.Small) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            // It says what it does, because saying how a set felt is what the big buttons are for.
            if (exercise.cardio) Chip("Ritmo forte demais", { coach.quick(Changer::easier) })
            else if (block.lightKg < block.kg) Chip("Carga leve: ${kilos(block.lightKg)}", { coach.quick(Changer::easier) })
            Chip("Aparelho ocupado", { coach.quick(Changer::busy) })
            Chip("Tá doendo", onPain)
            Chip("Menos repetições", { coach.quick(Changer::fewer) })
            Chip("Pouco tempo", { coach.quick(Changer::hurry) })
            Chip("Passando mal", coach::stop)
        }
    }
    if (!coach.canTalk) return
    Spacer(Modifier.height(10.dp))
    Writing(coach, accent, if (note == null && hint == null && question != null) "Outro motivo" else "Fala com o coach")
}

/** What the coach would do in the next set, with the numbers on the button that takes them. */
@Composable
private fun NextSet(hint: Hint, exercise: Exercise, coach: SessionCoach, accent: Color) {
    val news = exercise.apart(hint.to, hint.from)
    Notice(accent, onClose = coach::forget, action = news?.let { "Usar $it" }, icon = Icons.Check, onAction = coach::take) {
        if (news == null) Text("Mantém ${exercise.say(hint.to)}", style = Type.Strong)
        Text(hint.why)
    }
}

/** Asks once why an exercise was done another way. It is only there while the rest lasts, and nothing waits for it. */
@Composable
private fun Why(block: Block, coach: SessionCoach, session: Session, onPain: () -> Unit) {
    val exercise = coach.catalog[block.id] ?: return
    val hand = block.hands.last()
    val which = if (block.key == session.current?.key) "Por que" else "${exercise.name}: por que"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$which mudou pra ${exercise.say(hand.to)}?", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Type.Strong)
        Box(Modifier.size(48.dp).pressable(onClick = coach::ignore).semantics { contentDescription = "Não responder" }, Alignment.Center) { Icon(Icons.Close, color = Colors.Gray, size = 20.dp) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        hand.reasons.forEach { reason -> Chip(reason.label, { coach.answer(reason) }) }
        if (hand.eased) Chip("Senti dor", onPain)
    }
}

/** Apart from everything else, so that a letter only draws this again. */
@Composable
private fun Writing(coach: SessionCoach, accent: Color, hint: String) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val microphone = rememberMicrophone(coach::listen)
    fun send() {
        if (coach.thinking || text.isBlank()) return
        coach.hear(text)
        text = ""
        focus.clearFocus()
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextInput(text, { text = it }, hint, Modifier.weight(1f), singleLine = false, action = ImeAction.Send, onDone = ::send)
        if (text.isBlank() && coach.talk.able) {
            IconButton(Icons.Mic, "Falar com o coach", microphone, size = 56.dp, color = accent, iconColor = Colors.Black, enabled = !coach.thinking)
        } else {
            IconButton(Icons.Send, "Enviar", ::send, size = 56.dp, color = accent, iconColor = Colors.Black, enabled = !coach.thinking && text.isNotBlank())
        }
    }
}

@Composable
private fun NoteCard(note: Note, coach: SessionCoach, session: Session, accent: Color) {
    LaunchedEffect(note) {
        if (!note.passing) return@LaunchedEffect
        delay(NOTE_MILLIS)
        coach.dismiss()
    }
    Notice(accent, onClose = coach::dismiss, action = "Desfazer".takeIf { note.undo && session.canUndo && !coach.thinking }, icon = Icons.Undo, onAction = coach::undo) {
        note.changes.forEach { change ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Check, Modifier.padding(top = 3.dp), accent, 18.dp)
                Text(change, style = Type.Strong)
            }
        }
        if (note.say != null) Text(note.say) else if (coach.thinking) Thinking(accent)
    }
}

/** Something the coach has to say, with a way to put it away and at most one thing to do about it. */
@Composable
private fun Notice(accent: Color, onClose: () -> Unit, action: String?, icon: ImageVector, onAction: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(CardShape).background(accent.copy(alpha = 0.13f)).border(1.dp, accent.copy(alpha = 0.55f), CardShape)) {
        Row(Modifier.padding(start = 16.dp)) {
            Column(Modifier.weight(1f).padding(vertical = 13.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(5.dp), content = content)
            Box(Modifier.size(48.dp).pressable(onClick = onClose).semantics { contentDescription = "Fechar" }, Alignment.Center) { Icon(Icons.Close, color = Colors.Gray, size = 20.dp) }
        }
        if (action != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.3f)))
            Row(Modifier.fillMaxWidth().pressable(onClick = onAction).height(48.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Icon(icon, size = 18.dp)
                Text(action, style = Type.Strong)
            }
        }
    }
}

/** Long enough to read one line, twice. */
private const val NOTE_MILLIS = 4_000L

// --- Sheets ---

/** Comes up from the bottom, where the thumb is. */
@Composable
private fun Sheet(open: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickableQuietly(onDismiss))
    }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        val most = maxHeight * 0.86f
        AnimatedVisibility(open, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(
                Modifier.fillMaxWidth().clip(SheetShape).background(LocalGround.current).background(Colors.Card).border(1.dp, Colors.Border, SheetShape).clickableQuietly {}
                    .navigationBarsPadding().heightIn(max = most).verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Column(Modifier.column(), content = content) }
        }
    }
}

private val SheetShape = RoundedCornerShape(26.dp, 26.dp, 0.dp, 0.dp)

@Composable
private fun ListSheet(session: Session, catalog: Catalog, scene: Scene, onPick: (Block) -> Unit, onEnd: () -> Unit) {
    val current = session.current
    Text(session.title, Modifier.semantics { heading() }, Type.Title)
    Text("Selecione um exercício para começar agora.", style = Type.Small)
    Spacer(Modifier.height(12.dp))
    session.blocks.forEach { block ->
        val exercise = catalog[block.id] ?: return@forEach
        val now = block.key == current?.key
        Row(
            Modifier.fillMaxWidth().pressable(enabled = !block.finished && !now, label = "Fazer agora") { onPick(block) }
                .graphicsLayer { alpha = if (block.finished) 0.55f else 1f }.padding(vertical = 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Thumb(exercise, 60.dp)
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = Type.Strong.copy(color = if (now) scene.accent else Colors.White))
                Text(exercise.say(block.sets, block.reps, block.kg), style = Type.Small)
            }
            if (block.finished) Icon(Icons.Check, color = scene.accent) else Text(if (now) "Agora" else "${block.done.size}/${block.sets}", style = Type.Small)
        }
    }
    session.current?.why?.takeIf(String::isNotBlank)?.let {
        Spacer(Modifier.height(8.dp))
        Card { Column(Modifier.padding(16.dp, 13.dp)) { Text("Por que essa carga", style = Type.Small); Text(it) } }
    }
    Spacer(Modifier.height(16.dp))
    Button("Encerrar treino", onEnd, Modifier.fillMaxWidth(), outlined = true)
    Credit()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PainSheet(exercise: Exercise?, onPlace: (Place) -> Unit, onAlarm: () -> Unit) {
    Text("Onde sente dor?", Modifier.semantics { heading() }, Type.Title)
    Text("Tiro do treino o que força esse lugar. Ardência no fim da série é normal, dor em junta não.", style = Type.Small)
    Spacer(Modifier.height(16.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Place.around(exercise).forEach { Chip(it.label, { onPlace(it) }) }
    }
    Spacer(Modifier.height(18.dp))
    Button("Dor no peito, tontura ou falta de ar", onAlarm, Modifier.fillMaxWidth())
}

// --- The end ---

@Composable
private fun Stopped(onEnd: () -> Unit, onSlip: () -> Unit) = SceneScreen(
    scene = Scene.Night, actor = Actor.Dog, sun = 0.4f,
    title = "Pare e sente-se",
    subtitle = "Treino interrompido. Respire devagar e avise alguém por perto.",
    id = "stopped", bar = {},
    footer = {
        Button("Encerrar treino", onEnd, Modifier.fillMaxWidth())
        TextButton("Toquei sem querer, tô bem", onSlip, Modifier.align(Alignment.CenterHorizontally))
    },
) { CareCard(Alarm.ADVICE) }

@Composable
private fun Summary(session: Session, coach: SessionCoach, catalog: Catalog, scene: Scene, online: Boolean, onEnd: () -> Unit, onUndo: () -> Unit) {
    val log = remember(session) { session.log(System.currentTimeMillis(), catalog) }
    val done = session.blocks.filter { it.done.isNotEmpty() }
    SceneScreen(
        scene, Actor.Dog, sun = if (session.finished) 1f else session.doneSets / session.totalSets.coerceAtLeast(1).toFloat(),
        title = if (session.finished) "Treino feito." else "Fechar por hoje?",
        subtitle = "${session.doneSets} ${if (session.doneSets == 1) "série" else "séries"} em ${log.minutes}\u00A0min" + if (session.finished) "" else ", de ${session.totalSets} planejadas",
        id = "summary", bar = {},
        footer = {
            Button(if (session.doneSets == 0) "Sair sem salvar" else "Salvar treino", onEnd, Modifier.fillMaxWidth())
            TextButton(if (session.finished) "Desfazer última série" else "Continuar treinando", onUndo, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        if (!online) {
            Text("Sem internet agora. Fica salvo aqui e eu mando quando ela voltar.", style = Type.Small)
            Spacer(Modifier.height(14.dp))
        }
        if (session.finished && coach.canTalk) {
            val note = coach.note
            if (coach.thinking) Thinking(scene.accent) else Button("Adicionar exercício", { coach.hear(ONE_MORE) }, Modifier.fillMaxWidth(), outlined = true)
            note?.say?.let { Text(it, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
            Spacer(Modifier.height(14.dp))
        }
        done.forEachIndexed { index, block ->
            val exercise = catalog[block.id] ?: return@forEachIndexed
            if (index > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Thumb(exercise, 60.dp)
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, style = Type.Strong)
                    Text(block.done.joinToString("  ") { if (it.kg > 0) "${it.reps}×${it.kg.formatted()}" else exercise.count(it.reps) }, style = Type.Small)
                }
                gain(coach.book.best(block.id), block.done.maxOf { it.kg })?.let { Text("+${kilos(it)}", style = Type.Strong.copy(color = scene.accent)) }
            }
        }
        val changes = session.changes + session.byHand(catalog)
        if (changes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Card {
                Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(4.dp)) {
                    Text("O que mudou no caminho", style = Type.Strong)
                    changes.forEach { Text(it, style = Type.Small) }
                    Text("Domingo eu leio isso pra ajustar a semana que vem.", style = Type.Small.copy(color = Colors.White))
                }
            }
        }
    }
}

/** What the button at the end asks the coach for. */
private const val ONE_MORE = "Fechei o treino e quero fazer mais um exercício. Escolhe um que combine com o que eu fiz hoje."

/** How many more kilos than before, or null if there are none. */
internal fun gain(before: Double?, now: Double): Double? = before?.let { (now - it).takeIf { more -> more > 0 } }

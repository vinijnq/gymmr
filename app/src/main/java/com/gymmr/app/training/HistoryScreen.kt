package com.gymmr.app.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymmr.app.food.Figure
import com.gymmr.app.food.named
import com.gymmr.app.home.formatted
import com.gymmr.app.home.kilos
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Card
import com.gymmr.app.ui.CardShape
import com.gymmr.app.ui.ChipShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Headline
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.SceneScreen
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.paintScene
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** Looking back is done lying down. */
private val HistoryScene = Scene.Beach

/** What to do with the workout that is open. */
enum class Doing { See, Edit, Share }

private fun Log.name() = title.ifBlank { "Treino" }
private fun sets(count: Int) = "$count ${if (count == 1) "série" else "séries"}"
private fun workouts(count: Int) = "$count ${if (count == 1) "treino" else "treinos"}"

/** "15 séries · 58 min · 9.320 kg", without what there is none of. */
private fun Log.facts(catalog: Catalog) = listOfNotNull(
    sets(doneSets), "$minutes\u00A0min".takeIf { minutes > 0 }, lifted(catalog).roundToInt().takeIf { it > 0 }?.let { kilos(it.toDouble()) },
).joinToString("  ·  ")

/** The way in, from the plan. */
@Composable
fun HistoryCard(book: Book, today: LocalDate, onOpen: () -> Unit) {
    val last = book.logs.lastOrNull()
    Card(Modifier.pressable(label = "Ver treinos feitos", shape = CardShape, onClick = onOpen), Color(HistoryScene.front)) {
        Column(Modifier.padding(20.dp, 16.dp)) {
            Text("Treinos feitos", style = Type.Title)
            Text(
                if (last == null) "Cada treino que terminar fica guardado aqui, pra ver, corrigir e compartilhar."
                else "${workouts(book.logs.size)}. O último foi ${last.name()}, ${last.date.named(today)}.",
                style = Type.Muted,
            )
        }
    }
}

/**
 * Every workout that is over, and one of them to look at, put right or show to others.
 *
 * @param start the id of a workout to open right away, or null for the list. Going back from it closes everything.
 * @param doing what to do with that one.
 * @param onPost takes one to the feed, or null without one.
 */
@Composable
fun HistoryScreen(book: Book, catalog: Catalog, today: LocalDate, onCorrect: (Log) -> Unit, onBack: () -> Unit, start: String? = null, doing: Doing = Doing.See, onPost: ((Log) -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(start) }
    var now by rememberSaveable { mutableStateOf(doing) }
    val records = remember(book.logs, catalog) { book.records(catalog) }
    val log = book.logs.find { it.id == open }
    val list = rememberLazyListState()
    if (log == null) {
        // It may have been erased in the meantime.
        if (start != null && open != null) LaunchedEffect(Unit) { onBack() }
        BackHandler(onBack = onBack)
        All(book, records, catalog, today, list, onBack) { open = it; now = Doing.See }
        return
    }
    val scene = remember(log, catalog) { log.scene(catalog) }
    val best = records[log.id].orEmpty()
    val close = { if (start != null) onBack() else open = null }
    when (now) {
        Doing.See -> {
            BackHandler(onBack = close)
            One(log, best, scene, catalog, today, close, onEdit = { now = Doing.Edit }, onShare = { now = Doing.Share })
        }
        Doing.Edit -> EditScreen(log, scene, book, catalog, today, onSave = { onCorrect(it); now = Doing.See }, onBack = { now = Doing.See })
        Doing.Share -> {
            val back = { if (doing == Doing.Share) close() else now = Doing.See }
            BackHandler(onBack = back)
            ShareScreen(remember(log, best) { Story.of(log, best, catalog) }, scene, "gymmr-${log.day}", back, onPost?.let { { it(log) } })
        }
    }
}

/** The newest first, month by month, each with the landscape it was done in. */
@Composable
private fun All(
    book: Book, records: Map<String, Map<String, Double>>, catalog: Catalog, today: LocalDate, list: LazyListState, onBack: () -> Unit, onOpen: (String) -> Unit,
) {
    val months = remember(book.logs) { book.logs.asReversed().groupBy { YearMonth.from(it.date) }.toList() }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // There are only a few landscapes, however many workouts there are.
    val pictures = remember { mutableStateMapOf<Triple<Scene, Int, Int>, ImageBitmap>() }
    CompositionLocalProvider(LocalGround provides Color(HistoryScene.front)) {
        Box(Modifier.fillMaxSize().background(LocalGround.current)) {
            LazyColumn(Modifier.fillMaxSize(), list, horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    LivingScene(HistoryScene, Actor.Dog, Modifier.fillMaxWidth().height(200.dp + statusBar), sun = { 0.7f }, ceiling = statusBar + 58.dp)
                    Column(Modifier.column().padding(top = 8.dp)) {
                        Text("Treinos feitos", Modifier.semantics { heading() }, Headline)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (book.logs.isEmpty()) "Seu primeiro treino aparece aqui assim que terminar. Dá pra corrigir o que ficou errado e compartilhar nos stories."
                            else "Toque num treino pra ver tudo, corrigir ou compartilhar.",
                            style = Type.Muted,
                        )
                    }
                }
                months.forEach { (month, logs) ->
                    item(key = month.toString()) {
                        Row(Modifier.column().padding(top = 28.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
                            Text(month.named(today), Modifier.weight(1f).semantics { heading() }, Type.Title)
                            Text(workouts(logs.size), style = Type.Muted)
                        }
                    }
                    items(logs, key = { it.id }) { log ->
                        Done(log, records[log.id].orEmpty().size, catalog, today, pictures) { onOpen(log.id) }
                    }
                }
                item { Spacer(Modifier.height(24.dp + navigation)) }
            }
            StatusBarScrim { if (list.firstVisibleItemIndex > 0) 300 else list.firstVisibleItemScrollOffset }
            Box(Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp)) { IconButton(Icons.Back, "Voltar", onBack, color = veil()) }
        }
    }
}

@Composable
private fun Done(log: Log, records: Int, catalog: Catalog, today: LocalDate, pictures: MutableMap<Triple<Scene, Int, Int>, ImageBitmap>, onOpen: () -> Unit) {
    val scene = remember(log, catalog) { log.scene(catalog) }
    Box(Modifier.column().padding(bottom = 12.dp)) {
        Card(Modifier.pressable(label = "Ver treino", shape = CardShape, onClick = onOpen).semantics(mergeDescendants = true) {}, Color(scene.front)) {
            Box {
                Canvas(Modifier.fillMaxWidth().height(112.dp).clipToBounds()) {
                    val side = 2.dp.toPx().roundToInt().coerceAtLeast(1)
                    val w = (size.width / side).toInt() + 1
                    val h = (size.height / side).toInt() + 1
                    val picture = pictures.getOrPut(Triple(scene, w, h)) { paintScene(scene, w, h, Actor.Nobody) }
                    drawImage(picture, dstOffset = IntOffset(0, size.height.toInt() - h * side), dstSize = IntSize(w * side, h * side), filterQuality = FilterQuality.None)
                }
                if (records > 0) Badge(if (records == 1) "1 recorde" else "$records recordes", scene.accent, Modifier.align(Alignment.TopEnd).padding(12.dp))
            }
            Column(Modifier.padding(16.dp, 6.dp, 16.dp, 16.dp)) {
                Text(log.date.named(today).replaceFirstChar(Char::uppercase), style = Type.Small.copy(color = scene.accent))
                Text(log.name(), style = Type.Title)
                Spacer(Modifier.height(2.dp))
                Text(log.facts(catalog), style = Type.Small)
            }
        }
    }
}

@Composable
private fun Badge(words: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.background(color, ChipShape).padding(10.dp, 3.dp)) { Text(words, style = Type.Small.copy(color = Colors.Black)) }
}

/** All of one workout. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun One(log: Log, records: Map<String, Double>, scene: Scene, catalog: Catalog, today: LocalDate, onBack: () -> Unit, onEdit: () -> Unit, onShare: () -> Unit) {
    val (done, missing) = log.entries.partition { it.sets.isNotEmpty() }
    val lifted = log.lifted(catalog).roundToInt()
    SceneScreen(
        scene, Actor.Dog, sun = 1f, title = log.name(), subtitle = log.date.named(today).replaceFirstChar(Char::uppercase), id = log.id,
        bar = {
            IconButton(Icons.Back, "Voltar", onBack, color = veil())
            Spacer(Modifier.weight(1f))
            IconButton(Icons.Edit, "Editar treino", onEdit, color = veil())
        },
        footer = if (done.isEmpty()) null else ({ Button("Compartilhar", onShare, Modifier.fillMaxWidth()) }),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Figure(if (log.doneSets == 1) "Série" else "Séries", log.doneSets.toString(), Modifier.weight(1f))
            if (log.minutes > 0) Figure("Minutos", log.minutes.toString(), Modifier.weight(1f))
            if (lifted > 0) Figure("Quilos", lifted.formatted(), Modifier.weight(1.3f))
        }
        Spacer(Modifier.height(14.dp))
        done.forEachIndexed { index, entry ->
            val exercise = catalog[entry.id] ?: return@forEachIndexed
            if (index > 0) Divider()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 12.dp), Arrangement.spacedBy(14.dp)) {
                Thumb(exercise, 58.dp)
                Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(exercise.name, style = Type.Strong)
                        if (entry.id in records) Badge("Recorde", scene.accent)
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        entry.sets.forEach { set ->
                            Box(Modifier.background(Colors.Card, SetShape).border(1.dp, Colors.Border, SetShape).padding(9.dp, 4.dp)) {
                                Text(exercise.brief(set), style = Type.Small.copy(color = Colors.White))
                            }
                        }
                    }
                }
            }
        }
        val names = missing.mapNotNull { catalog[it.id]?.name }
        if (names.isNotEmpty()) {
            Divider()
            Text("Ficou sem fazer: ${names.joinToString(", ")}.", Modifier.padding(vertical = 12.dp), Type.Small)
        }
        val changes = log.changes.filter { it != CORRECTED }
        if (changes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Card {
                Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(4.dp)) {
                    Text("O que mudou no caminho", style = Type.Strong)
                    changes.forEach { Text(it, style = Type.Small) }
                }
            }
        }
        if (CORRECTED in log.changes) Text("Séries corrigidas por você depois do treino.", Modifier.padding(top = 12.dp), Type.Small)
        TextButton("Editar treino", onEdit, Modifier.align(Alignment.CenterHorizontally))
        Credit()
    }
}

private val SetShape = CardShape

/** "8×62", as short as it gets. */
internal fun Exercise.brief(set: DoneSet) = if (set.kg > 0 && load != Load.Body) "${count(set.reps)}×${set.kg.formatted()}" else count(set.reps)

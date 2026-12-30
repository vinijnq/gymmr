package com.gymmr.app.social

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.text.BasicText
import com.gymmr.app.food.named
import com.gymmr.app.food.short
import com.gymmr.app.home.formatted
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.sum
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.ChipShape
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.FitText
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Space
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** How many exercises show before asking for the rest. */
private const val FEW = 3

/** "agora", "há 5 min", "há 3 h", "ontem" or "3 de mar". */
fun ago(created: String, now: Instant): String {
    val then = runCatching { Instant.parse(created) }.getOrDefault(now)
    val minutes = Duration.between(then, now).toMinutes()
    val day = then.atZone(ZoneId.systemDefault()).toLocalDate()
    return when {
        minutes < 1 -> "agora"
        minutes < 60 -> "há $minutes\u00A0min"
        minutes < 24 * 60 -> "há ${minutes / 60}\u00A0h"
        minutes < 48 * 60 -> "ontem"
        else -> day.short()
    }
}

/** What can be done with a post. */
class PostActions(
    val onPerson: (String) -> Unit, val onOpen: (String) -> Unit, val onCheer: (String, Cheer?) -> Unit, val onMenu: (Post) -> Unit,
)

/**
 * A workout as a place: the sky with who did it and how much, and the ground with the rest. It takes the whole width, so
 * that going down the feed is going from one landscape to the next.
 *
 * @param actions null for how a post will look, before it is one.
 * @param photo one that is still on the phone.
 * @param whole whether every exercise shows right away.
 */
@Composable
fun PostView(post: Post, catalog: Catalog, now: Instant, actions: PostActions?, modifier: Modifier = Modifier, photo: ImageBitmap? = null, whole: Boolean = false) {
    val scene = post.scene(catalog)
    val ground = Color(scene.front)
    val picture = photo ?: rememberPicture(post.photo)
    Column(modifier.fillMaxWidth().background(ground), horizontalAlignment = Alignment.CenterHorizontally) {
        if (post.photo != null || photo != null) Framed(post, scene, picture, now, actions) else Painted(post, scene, now, actions)
        Column(Modifier.column().padding(top = 4.dp, bottom = if (actions == null) 20.dp else 10.dp)) {
            Text(post.workout.title, style = Type.Title)
            Text(post.workout.facts(), Modifier.padding(top = 2.dp), Type.Small)
            if (post.caption.isNotEmpty()) Text(post.caption, Modifier.padding(top = 12.dp), Type.Body)
            Spacer(Modifier.height(12.dp))
            Efforts(post, scene, catalog, whole)
            if (post.hidden) Text("Só você vê este post. Ele recebeu denúncias e vai ser revisto.", Modifier.padding(top = 10.dp), Type.Small.copy(color = scene.accent))
            if (actions != null) Bar(post, scene, actions)
        }
    }
}

private fun Shown.facts(): String {
    val exercises = "${lines.size} ${if (lines.size == 1) "exercício" else "exercícios"}"
    return listOfNotNull(exercises, "$sets ${if (sets == 1) "série" else "séries"}", "$minutes\u00A0min".takeIf { minutes > 0 }).joinToString("  ·  ")
}

/** The number that goes big, its unit and what it is. */
private fun Shown.big(): Triple<String, String, String> = when {
    kilos > 0 -> Triple(kilos.formatted(), "kg", "Carga total")
    minutes > 0 -> Triple(minutes.toString(), "min", "Tempo de treino")
    else -> Triple(sets.toString(), "", if (sets == 1) "Série feita" else "Séries feitas")
}

@Composable
private fun Painted(post: Post, scene: Scene, now: Instant, actions: PostActions?) {
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.7f)
    Box(Modifier.fillMaxWidth().height(346.dp * scale), Alignment.TopCenter) {
        // Whoever beat a record is still at it. The others are done for the day, and the dog has the place.
        val actor = if (post.workout.lines.any { it.best }) Actor.Athlete else Actor.Dog
        Canvas(Modifier.fillMaxSize().clipToBounds()) { landscape(scene, actor, ceiling = 162.dp * scale) }
        Box(Modifier.fillMaxWidth().height(170.dp).background(Brush.verticalGradient(listOf(Color(scene.front).copy(alpha = 0.55f), Color.Transparent))))
        Column(Modifier.column()) {
            Author(post, now, actions)
            // Across from the sun, or it would shine through the number.
            Number(post.workout, Modifier.align(if (scene.sunX < 0.5f) Alignment.End else Alignment.Start), if (scene.sunX < 0.5f) Alignment.End else Alignment.Start)
        }
    }
}

@Composable
private fun Framed(post: Post, scene: Scene, picture: ImageBitmap?, now: Instant, actions: PostActions?) {
    val ground = Color(scene.front)
    // As tall as it is, but never so much that nothing else fits.
    val shape = picture?.let { it.width / it.height.toFloat() }?.coerceIn(0.8f, 1.35f) ?: 1f
    Box(Modifier.fillMaxWidth().aspectRatio(shape), Alignment.TopCenter) {
        if (picture != null) Image(picture, "Foto do treino", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(ground.copy(alpha = 0.82f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(Color.Transparent, ground.copy(alpha = 0.75f), ground))))
        Column(Modifier.column()) { Author(post, now, actions) }
        Column(Modifier.align(Alignment.BottomCenter).column().padding(bottom = 6.dp)) { Number(post.workout) }
    }
}

@Composable
private fun Author(post: Post, now: Instant, actions: PostActions?) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        val person = if (actions == null) Modifier else Modifier.pressable(label = "Ver perfil") { actions.onPerson(post.by.id) }
        Row(Modifier.weight(1f).then(person), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Face(post.by, 44.dp)
            Column {
                One(post.by.name, Type.Strong)
                One("${ago(post.created, now)}  ·  @${post.by.handle}", Type.Small.copy(color = Colors.White.copy(alpha = 0.86f)))
            }
        }
        if (actions != null) {
            Box(Modifier.size(48.dp).offset(x = 10.dp).pressable { actions.onMenu(post) }.semantics { contentDescription = "Mais opções" }, Alignment.Center) { Icon(Icons.More) }
        }
    }
}

@Composable
internal fun One(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = 1)
}

@Composable
private fun Number(workout: Shown, modifier: Modifier = Modifier, side: Alignment.Horizontal = Alignment.Start) {
    val (number, unit, about) = workout.big()
    Column(modifier.semantics(mergeDescendants = true) {}.padding(top = 10.dp), horizontalAlignment = side) {
        // Over it: under it stand the gear and whoever is at it.
        Text(about, style = Type.Small.copy(color = Colors.White))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(number, Modifier.alignByBaseline(), Type.Display.copy(fontSize = 64.sp, lineHeight = 64.sp))
            if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline().padding(start = 5.dp), Type.Title)
        }
    }
}

/** What was done, the records first in color. */
@Composable
private fun Efforts(post: Post, scene: Scene, catalog: Catalog, whole: Boolean) {
    var all by rememberSaveable(post.id) { mutableStateOf(whole) }
    val lines = post.workout.lines.filter { catalog[it.id] != null }
    // One more than fits is not worth asking for.
    val shown = if (all || lines.size <= FEW + 1) lines else lines.sortedByDescending { it.best }.take(FEW).sortedBy(lines::indexOf)
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        shown.forEach { line ->
            val exercise = catalog[line.id]!!
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(exercise.name, Modifier.weight(1f), Type.Body.copy(fontSize = 15.sp, lineHeight = 20.sp))
                val work = exercise.sum(line.sets.map { it.set })
                if (line.best) {
                    Box(Modifier.background(scene.accent, ChipShape).padding(10.dp, 2.dp)) { Text(work, Modifier.semantics { contentDescription = "Recorde, $work" }, Type.Small.copy(color = Colors.Black)) }
                } else Text(work, style = Type.Small.copy(textAlign = TextAlign.End))
            }
        }
        if (shown.size < lines.size) {
            Text(
                "Ver os ${lines.size} exercícios",
                Modifier.pressable { all = true }.defaultMinSize(minHeight = 48.dp).padding(vertical = 13.dp), Type.Small.copy(color = Colors.White),
            )
        }
    }
}

@Composable
private fun Bar(post: Post, scene: Scene, actions: PostActions) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        CheerButton(post, scene) { actions.onCheer(post.id, it) }
        Row(
            Modifier.pressable(label = "Ver comentários", shape = ChipShape) { actions.onOpen(post.id) }
                .semantics(mergeDescendants = true) { contentDescription = if (post.comments == 1) "1 comentário" else "${post.comments} comentários" }
                .background(Colors.Card).border(1.dp, Colors.Border, ChipShape).defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Icon(Icons.Chat, size = 20.dp)
            Text(if (post.comments > 0) post.comments.toString() else "Comentar", Modifier.clearAndSetSemantics {}, Type.Strong)
        }
    }
}

/** A tap says "Força" or takes it back. Holding it shows the others. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CheerButton(post: Post, scene: Scene, onCheer: (Cheer?) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val own = Cheer.of(post.cheered)
    val total = post.cheers.values.sum()
    val given = Cheer.entries.filter { (post.cheers[it.id] ?: 0) > 0 }.sortedByDescending { post.cheers[it.id] }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(own) {
        if (own != null) {
            pop.snapTo(0.7f)
            pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        }
    }
    Box {
        Row(
            Modifier.clip(ChipShape)
                .combinedClickable(
                    remember { MutableInteractionSource() }, indication = null, role = Role.Button, onLongClickLabel = "Escolher outra reação",
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); choosing = true },
                ) { onCheer(if (own == null) Cheer.Strong else null) }
                .semantics(mergeDescendants = true) {
                    contentDescription = if (total == 1) "1 reação" else "$total reações"
                    stateDescription = own?.let { "Você reagiu com ${it.label}" } ?: "Você ainda não reagiu"
                }
                .background(if (own != null) scene.accent.copy(alpha = 0.22f) else Colors.Card)
                .border(1.dp, if (own != null) scene.accent.copy(alpha = 0.6f) else Colors.Border, ChipShape)
                .defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                (if (given.isEmpty()) listOf(Cheer.Strong) else given.take(3)).forEach { one ->
                    CheerIcon(one, 24.dp, Modifier.graphicsLayer { if (one == own) { scaleX = pop.value; scaleY = pop.value }; alpha = if (given.isEmpty()) 0.75f else 1f })
                }
            }
            Text(if (total > 0) total.toString() else Cheer.Strong.label, Modifier.clearAndSetSemantics {}, Type.Strong)
        }
        if (choosing) Popup(
            Alignment.TopStart, IntOffset(0, with(LocalDensity.current) { (-84).dp.roundToPx() }), { choosing = false }, PopupProperties(focusable = true),
        ) { CheerPicker(own) { choosing = false; onCheer(it.takeIf { it != own }) } }
    }
}

@Composable
internal fun CheerPicker(own: Cheer?, onPick: (Cheer) -> Unit) {
    Row(Modifier.background(Color(0xFF17171C), PickerShape).border(1.dp, Colors.Border, PickerShape).padding(6.dp)) {
        Cheer.entries.forEach { one ->
            Column(
                Modifier.width(72.dp).pressable { onPick(one) }.background(if (one == own) Colors.Border else Color.Transparent).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CheerIcon(one, 32.dp)
                Spacer(Modifier.height(4.dp))
                FitText(one.label, Type.Small.copy(color = Colors.White, fontSize = 12.sp, lineHeight = 16.sp))
            }
        }
    }
}

private val PickerShape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)

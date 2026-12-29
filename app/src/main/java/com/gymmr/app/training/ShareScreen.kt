package com.gymmr.app.training

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.util.Log as Console
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Chip
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.PixelScene
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.painting
import com.gymmr.app.ui.pressable
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Scene.label get() = when (this) {
    Scene.Sunset -> "Pôr do sol"
    Scene.Night -> "Noite"
    Scene.Dusk -> "Entardecer"
    Scene.Valley -> "Vale"
    Scene.Beach -> "Praia"
}

/**
 * The picture exactly as it will be posted, with what can be chosen about it.
 *
 * @param own the scene of the workout, which it starts with.
 * @param name of the file, which some apps show.
 * @param onPost takes the workout to our own feed instead.
 */
@Composable
fun ShareScreen(story: Story, own: Scene, name: String, onBack: () -> Unit, onPost: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val painter = remember(context) { StoryPainter(context.applicationContext) }
    var look by rememberSaveable { mutableStateOf(Look.Number) }
    var scene by rememberSaveable { mutableStateOf(own) }
    var failed by remember { mutableStateOf(false) }
    // The last one stays up until the next is ready.
    val picture by produceState<Bitmap?>(null, story, look, scene) { value = withContext(painting) { painter.paint(story, look, scene) } }

    fun send(picture: Bitmap) {
        scope.launch {
            failed = try {
                val file = withContext(Dispatchers.IO) { saveStory(context, picture, name) }
                context.startActivity(sendStory(context, file))
                false
            } catch (e: IOException) {
                Console.w("Story", "Could not leave the picture for others", e)
                true
            } catch (e: ActivityNotFoundException) {
                Console.w("Story", "Nothing takes a picture", e)
                true
            }
        }
    }

    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Column(Modifier.fillMaxSize().background(LocalGround.current).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.column().padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                IconButton(Icons.Back, "Voltar", onBack)
                Text("Compartilhar", Modifier.weight(1f).semantics { heading() }, Type.Title)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) {
                val frame = Modifier.aspectRatio(9 / 16f).clip(StoryShape).border(1.dp, Colors.Border, StoryShape)
                val spoken = "Prévia: ${story.title}, ${story.day}. ${story.number} ${story.unit} ${story.about}. ${story.facts}. ${story.record.orEmpty()}"
                picture?.let { Image(remember(it) { it.asImageBitmap() }, null, frame.semantics { contentDescription = spoken }) } ?: Box(frame.background(Colors.Card))
            }
            Column(Modifier.column().padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
                    Look.entries.forEach { Chip(it.label, { look = it }, Modifier.weight(1f), selected = it == look, accent = scene.accent) }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
                    Scene.entries.forEach { one ->
                        val on = one == scene
                        Box(
                            Modifier.weight(1f).height(52.dp).pressable(shape = TileShape, role = Role.RadioButton) { scene = one }
                                .semantics { contentDescription = one.label; selected = on }
                                .border(if (on) 2.dp else 1.dp, if (on) Colors.White else Colors.Border, TileShape),
                        ) { PixelScene(one, Modifier.fillMaxSize().padding(if (on) 2.dp else 1.dp).clip(TileShape), pixel = 1.5.dp, animated = false) }
                    }
                }
                if (failed) Text("Não consegui abrir o compartilhamento. Tente de novo.", Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, Type.Small)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    if (onPost != null) Button("Postar no feed", onPost, Modifier.weight(1f), outlined = true)
                    Button(if (onPost != null) "Nos stories" else "Compartilhar", { picture?.let(::send) }, Modifier.weight(1f), enabled = picture != null)
                }
            }
        }
    }
}

private val StoryShape = RoundedCornerShape(18.dp)
private val TileShape = RoundedCornerShape(10.dp)

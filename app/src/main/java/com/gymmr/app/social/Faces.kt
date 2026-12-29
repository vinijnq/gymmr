package com.gymmr.app.social

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymmr.app.home.Portuguese
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.paintScene
import com.gymmr.app.ui.painting
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

/** The photos of the others. They are never written down on the phone, so that what was erased is not still here. */
class Pictures(private val server: SocialServer?) {
    private val kept = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun ready(id: String): ImageBitmap? = kept.get(id)
    fun put(id: String, image: ImageBitmap) { kept.put(id, image) }

    suspend fun load(id: String): ImageBitmap? = ready(id) ?: try {
        server?.picture(id)?.let { bytes -> withContext(painting) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } }?.asImageBitmap()?.also { put(id, it) }
    } catch (e: IOException) {
        null
    }
}

val LocalPictures = compositionLocalOf { Pictures(null) }

/** Null until it is there, and for good if it never comes. */
@Composable
fun rememberPicture(id: String?): ImageBitmap? {
    val pictures = LocalPictures.current
    val image by produceState(id?.let(pictures::ready), id, pictures) { value = id?.let { pictures.load(it) } }
    return image
}

/** A landscape that does not move. There are only a few of them, however many posts there are. */
private val Landscapes = LruCache<List<Any>, ImageBitmap>(24)

fun DrawScope.landscape(scene: Scene, actor: Actor = Actor.Nobody, pixel: Dp = 3.dp, ceiling: Dp = 0.dp, sun: Float = 0.9f) {
    val side = pixel.toPx().roundToInt().coerceAtLeast(1)
    val w = (size.width / side).toInt() + 1
    val h = (size.height / side).toInt() + 1
    val top = (ceiling.toPx() / side).toInt()
    val image = Landscapes.get(listOf(scene, w, h, actor, top, sun)) ?: paintScene(scene, w, h, actor, sun, top, pose = 0.8f).also { Landscapes.put(listOf(scene, w, h, actor, top, sun), it) }
    drawImage(image, dstOffset = IntOffset(0, size.height.toInt() - h * side), dstSize = IntSize(w * side, h * side), filterQuality = FilterQuality.None)
}

/** Everybody has a landscape of their own, for as long as the profile is the same. */
val Card.scene get() = Scene.entries[id.sumOf { it.code }.mod(Scene.entries.size)]
val Person.scene get() = card.scene

/** A photo, or else the first letter over their own landscape. */
@Composable
fun Face(card: Card, size: Dp, modifier: Modifier = Modifier, own: ImageBitmap? = null) {
    val photo = own ?: rememberPicture(card.photo)
    val shape = RoundedCornerShape(size * 0.3f)
    Box(modifier.size(size).clip(shape).background(Color(card.scene.front)).border(1.dp, Colors.Border, shape).clearAndSetSemantics {}, Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            Canvas(Modifier.fillMaxSize()) { landscape(card.scene, pixel = if (size > 72.dp) 2.dp else 1.dp, sun = 0.2f) }
            Text(card.name.trim().take(1).uppercase(Portuguese), style = Type.Display.copy(fontSize = (size.value * 0.48f).sp, lineHeight = (size.value * 0.6f).sp))
        }
    }
}

package com.gymmr.app.training

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How big a frame is, on both sides. */
const val FRAME = 128

/**
 * One exercise, drawn in pixels: its frames side by side, from the start of the movement to its peak.
 *
 * @param floor how many rows from the top the ground is.
 */
class Strip(val bitmap: Bitmap) {
    val frames = bitmap.width / FRAME
    val floor: Int = IntArray(bitmap.width * bitmap.height).let { pixels ->
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        (pixels.indexOfLast { it ushr 24 != 0 } / bitmap.width + 1).coerceIn(1, FRAME)
    }

    /** Which frame shows after [millis]: there and back, with a rest at both ends. Two poses only take turns. */
    fun frame(millis: Long): Int {
        if (frames < 2) return 0
        val hold = if (frames == 2) 1000L else HOLD
        val way = (frames - 2) * STEP
        val at = millis % (2 * (hold + way))
        return when {
            at < hold -> 0
            at < hold + way -> 1 + ((at - hold) / STEP).toInt()
            at < 2 * hold + way -> frames - 1
            else -> frames - 2 - ((at - 2 * hold - way) / STEP).toInt()
        }
    }

    companion object {
        const val STEP = 90L
        private const val HOLD = 540L
    }
}

/**
 * The drawings, which come from the server and stay on the phone. They are made from RepDB, whose licence
 * lets the app show them but not hand them out, so they are not in the repository nor in the APK.
 */
class Sprites(private val folder: File, private val server: TrainingServer?) {
    private val memory = LruCache<String, Strip>(12)
    private val one = Mutex()
    private var known: Map<String, Int>? = null

    fun ready(id: String): Strip? = memory[id]

    /** Null when it is not here and cannot be brought now, or when there is no drawing of it. */
    suspend fun get(id: String): Strip? = memory[id] ?: withContext(Dispatchers.IO) {
        val file = File(folder, "$id.png")
        (read(file) ?: try {
            fetch(id, file)
        } catch (e: IOException) {
            null
        })?.also { memory.put(id, it) }
    }

    /** Brings everything a plan needs, so that it is all there once the gym has no signal. */
    suspend fun prepare(ids: Collection<String>) = withContext(Dispatchers.IO) {
        for (id in ids) {
            val file = File(folder, "$id.png")
            if (!file.exists()) fetch(id, file)
        }
    }

    private suspend fun fetch(id: String, file: File): Strip? = one.withLock {
        read(file)?.let { return it }
        val server = server ?: return null
        val list = known ?: server.sprites().also { known = it }
        if (id !in list) return null
        folder.mkdirs()
        // Written aside first, or a download cut short would pass for a drawing.
        val part = File(folder, "$id.part")
        part.writeBytes(server.sprite(id))
        part.renameTo(file)
        read(file)
    }

    private fun read(file: File): Strip? = if (!file.exists()) null else {
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inScaled = false })
            ?.takeIf { it.height == FRAME && it.width >= FRAME && it.width % FRAME == 0 }?.let(::Strip)
    }
}

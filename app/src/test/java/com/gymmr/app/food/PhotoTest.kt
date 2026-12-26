package com.gymmr.app.food

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27, 36])
class PhotoTest {
    private val context = RuntimeEnvironment.getApplication()
    private val file = File(context.cacheDir, "meal.jpg")

    /** The server only takes what starts like a JPEG, and not too much of it. */
    @Test
    fun aPhotoIsMadeSmall() {
        file.outputStream().use { Bitmap.createBitmap(6000, 4000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val sent = shrink(context, Uri.fromFile(file))
        assertTrue(sent.startsWith("/9j/"))
        val bytes = Base64.decode(sent, Base64.NO_WRAP)
        val small = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertTrue("${small.width}x${small.height}", small.width in 1500..3000)
        assertEquals(1.5, small.width / small.height.toDouble(), 0.01)
    }

    @Test
    fun whatIsNotAPictureIsTurnedDown() {
        file.writeText("not a picture")
        assertThrows(IOException::class.java) { shrink(context, Uri.fromFile(file)) }
    }
}

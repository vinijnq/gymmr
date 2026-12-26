package com.gymmr.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The picture gives way to whoever is typing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-160dpi")
class PixelSurfaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun onlyTheFirstPictureIsPaintedWhereTheTypingIs() {
        painting = Dispatchers.Default
        class Painted(val h: Int, val here: Boolean)
        val painted = CopyOnWriteArrayList<Painted>()
        var tall by mutableStateOf(100)
        var color by mutableStateOf(0xFFFF0000.toInt())
        compose.setContent {
            PixelSurface(Modifier.width(80.dp).height(tall.dp), 2.dp, frameMillis = 0) { _, h ->
                { out, _ ->
                    out.fill(color)
                    painted += Painted(h, Looper.myLooper() == Looper.getMainLooper())
                }
            }
        }
        fun shown(): Int = compose.runOnUiThread {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }.getPixel(40, 10)
        }
        compose.waitForIdle()
        assertEquals(0xFFFF0000.toInt(), shown())
        // The keyboard comes up: another size every frame.
        for (h in 98 downTo 60 step 2) {
            tall = h
            compose.waitForIdle()
        }
        compose.waitUntil(5_000) { painted.last().h == 30 }
        color = 0xFF00FF00.toInt()
        compose.waitUntil(5_000) { shown() == 0xFF00FF00.toInt() }
        assertEquals(50, painted.first().h)
        assertTrue(painted.first().here)
        assertTrue(painted.drop(1).none { it.here })
    }
}

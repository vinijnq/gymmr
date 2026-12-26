package com.gymmr.app.gym

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.unit.IntSize
import com.gymmr.app.R
import com.gymmr.app.onboarding.Exercises
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class EquipmentArtTest {
    @Test
    fun theFlatPressHasItsOwnPicture() {
        val press = Exercises.single { it.name == "Supino reto" }
        assertEquals(R.drawable.gym_bench_press, press.picture)
        assertNotEquals(Equipment.Bench.picture, press.picture)
    }

    @Test
    fun everyStillHasTransparentEdgesAndALimitedPalette() {
        val resources = RuntimeEnvironment.getApplication().resources
        val pictures = Equipment.entries.map { it.picture } + Exercises.map { it.picture }
        for (id in pictures.distinct()) {
            val image = resources.equipmentArt(id)
            val name = resources.getResourceEntryName(id)
            assertTrue(name, image.width in 112..113)
            assertEquals(name, image.width, image.height)
            assertEquals(name, Color.TRANSPARENT, image.getPixel(0, 0))
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            assertTrue(name, pixels.toSet().size in 5..28)
        }
    }

    @Test
    fun turningModelsKeepSquarePixelsAndSampleTheCenterOfEachSquare() {
        val card = IntSize(896, 1344)
        assertEquals(IntSize(112, 168), modelGrid(card.width, card.height))
        assertEquals(IntSize(168, 112), modelGrid(card.height, card.width))

        val frame = Bitmap.createBitmap(24, 8, Bitmap.Config.ARGB_8888)
        // Only the centers are painted. A filtered frame should contain two solid squares and an empty one.
        Canvas(frame).apply {
            drawRect(3f, 3f, 5f, 5f, Paint().apply { color = Color.RED })
            drawRect(11f, 3f, 13f, 5f, Paint().apply { color = Color.WHITE })
        }
        val filter = modelShader(card)
        filter.setInputShader("model", BitmapShader(frame, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
        val result = Bitmap.createBitmap(24, 8, Bitmap.Config.ARGB_8888)
        // Let Robolectric's native Skia execute the shader on a bitmap without a device GPU.
        val canvas = object : Canvas(result) {
            override fun isHardwareAccelerated() = true
        }
        canvas.drawPaint(Paint().apply { shader = filter })
        val pad = result.getPixel(0, 0)
        val bar = result.getPixel(8, 0)
        assertTrue(Color.red(pad) > Color.green(pad))
        assertTrue(Color.green(bar) > Color.green(pad))
        assertEquals(pad, result.getPixel(7, 7))
        assertEquals(bar, result.getPixel(15, 7))
        assertEquals(Color.TRANSPARENT, result.getPixel(16, 0))
    }
}

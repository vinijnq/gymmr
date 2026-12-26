package com.gymmr.app.gym

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** The 900px stills and the turning model use about the same number of squares across the card. */
private const val ART_WIDTH = 112

internal fun modelGrid(width: Int, height: Int): IntSize {
    val scale = ART_WIDTH.toFloat() / minOf(width, height).coerceAtLeast(1)
    return IntSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
}

// Steel in the sunset, from purple shadows to warm highlights. The second row is for red grips and pads.
private val steel = intArrayOf(
    0x15121F, 0x272336, 0x3D3548, 0x53495B, 0x6B6170, 0x877C85,
    0xA59898, 0xBFB0A9, 0xDDC9B7, 0xF4DDC1, 0xFFEDD0, 0xFFF9E8,
)
private val red = intArrayOf(
    0x241326, 0x461B30, 0x692036, 0x902339, 0xAE2B38, 0xCD3437,
    0xE74A39, 0xF56340, 0xFF844E, 0xFFA966, 0xFFD18E, 0xFFE7B5,
)

internal fun Resources.equipmentArt(@DrawableRes picture: Int): Bitmap {
    val bitmap = BitmapFactory.decodeResource(this, picture, BitmapFactory.Options().apply {
        inSampleSize = 8
        inMutable = true
    })
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val color = pixels[i]
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val alpha = Color.alpha(color)
        val warm = r > g * 1.25f + 24 && r > b + 24
        val tone = if (warm) (2 * r + g + b) / 4 else (r + 2 * g + b) / 4
        val palette = if (warm) red else steel
        pixels[i] = when {
            alpha < 32 -> 0
            alpha < 128 -> ((alpha / 32 * 32) shl 24) or steel.first()
            else -> Color.BLACK or palette[tone * palette.size / 256]
        }
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    return bitmap
}

@Composable
internal fun EquipmentArt(@DrawableRes picture: Int, modifier: Modifier) {
    val resources = LocalResources.current
    val image = remember(resources, picture) { resources.equipmentArt(picture).asImageBitmap() }
    Image(image, null, modifier, filterQuality = FilterQuality.None)
}

/** Sample the center of each Filament texel, undoing TextureView's smoothing without reading frames back to the CPU. */
@RequiresApi(33)
internal fun modelShader(size: IntSize): RuntimeShader {
    val grid = modelGrid(size.width, size.height)
    val colors = (steel + red).map { it or Color.BLACK }.toIntArray()
    val palette = Bitmap.createBitmap(colors, steel.size, 2, Bitmap.Config.ARGB_8888)
    val shader = RuntimeShader("""
        uniform shader model;
        uniform shader palette;
        uniform float2 cell;
        half4 main(float2 point) {
            half4 pixel = model.eval((floor(point / cell) + 0.5) * cell);
            if (pixel.a < 0.125) return half4(0);
            if (pixel.a < 0.5) return palette.eval(float2(0.5, 0.5)) * (floor(pixel.a * 8.0) / 8.0);
            half3 rgb = pixel.rgb / pixel.a;
            bool warm = rgb.r > max(rgb.g * 1.25, rgb.b) + 24.0 / 255.0;
            float tone = (rgb.r + rgb.g + rgb.b + (warm ? rgb.r : rgb.g)) * 0.25;
            return palette.eval(float2(floor(tone * ${steel.size}.0) + 0.5, warm ? 1.5 : 0.5));
        }
    """)
    shader.setFloatUniform("cell", size.width.toFloat() / grid.width, size.height.toFloat() / grid.height)
    shader.setInputShader("palette", BitmapShader(palette, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    return shader
}

@RequiresApi(33)
internal fun modelEffect(size: IntSize) =
    RenderEffect.createRuntimeShaderEffect(modelShader(size), "model").asComposeRenderEffect()

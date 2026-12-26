package com.gymmr.app.gym

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Texture
import com.google.android.filament.View
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.IBLPrefilterContext
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import com.gymmr.app.BuildConfig
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Whether this phone can draw in 3D. Finding out loads the renderer, so it only happens once. */
private val canRender: Boolean by lazy {
    try {
        Utils.init()
        true
    } catch (e: LinkageError) {
        Log.w("ModelView", "No 3D here", e)
        false
    }
}

/**
 * Remembers whether 3D ever took the app down on this phone. When a driver refuses a shader Filament aborts
 * the process, and nothing can catch that. So a note is left before the first frame and taken away once a
 * model is on screen: finding it there when starting means the last try ended the app, and the pictures stay.
 */
internal class Attempt(context: Context) {
    private val notes = context.getSharedPreferences("model-view", Context.MODE_PRIVATE)

    // Per version, so an update gets another chance.
    private val key = "trying-${BuildConfig.VERSION_CODE}"
    val allowed = !notes.getBoolean(key, false)

    /** Written right away, because the process may be gone before a background write happens. */
    @SuppressLint("ApplySharedPref")
    fun begin() {
        notes.edit().putBoolean(key, true).commit()
    }

    fun survived() = notes.edit().remove(key).apply()
}

/**
 * A piece of equipment turning slowly in the light of the sunset, over whatever is behind it.
 *
 * @param nudge extra turn in degrees, for the model to follow the finger.
 * @param onShown true once [item] can be seen, false while it is loading.
 */
@Composable
fun ModelView(item: Equipment, nudge: () -> Float, onShown: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    if (!canRender) return
    val app = LocalContext.current.applicationContext
    val assets = app.assets
    val attempt = remember { Attempt(app) }
    if (!attempt.allowed) return
    val shown by rememberUpdatedState(onShown)
    var studio by remember { mutableStateOf<Studio?>(null) }
    val warp = remember { Matrix() }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val pixels = remember(size) {
        if (Build.VERSION.SDK_INT >= 33 && size.width > 0 && size.height > 0) modelEffect(size) else null
    }

    AndroidView(
        factory = { context ->
            TextureView(context).also {
                it.isOpaque = false
                attempt.begin()
                studio = Studio(it, nudge)
            }
        },
        modifier = modifier.onSizeChanged { size = it }.graphicsLayer { renderEffect = pixels }.drawBehind {
            // The shadow lies on the floor under the model, so it is laid there in perspective and turns with it.
            val here = studio ?: return@drawBehind
            // Read first: it is what changes every frame, and what asks for this to be drawn again.
            val floor = here.floor ?: return@drawBehind
            val picture = here.shadow?.picture ?: return@drawBehind
            val w = picture.width.toFloat()
            val h = picture.height.toFloat()
            warp.setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, floor, 0, 4)
            drawIntoCanvas { it.nativeCanvas.drawBitmap(picture, warp, paint) }
        },
        onRelease = {
            studio?.close()
            studio = null
        },
    )
    val here = studio ?: return
    LifecycleStartEffect(here) {
        here.play()
        onStopOrDispose {
            here.pause()
            attempt.survived()
        }
    }
    LaunchedEffect(here, item) {
        shown(false)
        val (model, shadow) = withContext(Dispatchers.IO) { assets.model(item) to assets.shadow(item) }
        if (model == null) return@LaunchedEffect
        here.show(model, item.turn, shadow)
        // Really drawn, not just asked for: shaders compile with the first frames.
        here.drawn(3)
        shown(true)
        attempt.survived()
    }
}

private fun AssetManager.model(item: Equipment): ByteBuffer? = try {
    val bytes = open("equipment/${item.model}.glb").use { it.readBytes() }
    ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { rewind() }
} catch (e: IOException) {
    Log.e("ModelView", "No model for $item", e)
    null
}

/**
 * A picture of the shadow under a model, and the square of floor it covers, in the model's own meters.
 * `art/shadows.mjs` makes both.
 */
internal class Shadow(val picture: Bitmap, val x: Float, val floor: Float, val z: Float, val half: Float)

internal fun AssetManager.shadow(item: Equipment): Shadow? = try {
    val squares = open("equipment/shadows.json").use { it.reader().readText() }
    val (x, floor, z, half) = Json.parseToJsonElement(squares).jsonObject.getValue(item.model).jsonArray.map { it.jsonPrimitive.float }
    val picture = open("equipment/${item.model}_shadow.png").use { BitmapFactory.decodeStream(it) }
    picture?.let { Shadow(it, x, floor, z, half) }
} catch (e: IOException) {
    Log.e("ModelView", "No shadow for $item", e)
    null
}

/** One renderer that shows one model at a time. Everything happens on the main thread, as Filament wants. */
@SuppressLint("ClickableViewAccessibility")
private class Studio(private val view: TextureView, private val nudge: () -> Float) : Choreographer.FrameCallback {
    private val engine = Engine.create()
    private val camera = Manipulator.Builder()
        .targetPosition(0f, 0f, 0f)
        .orbitHomePosition(0f, DISTANCE * sin(TILT), DISTANCE * cos(TILT))
        .viewport(1, 1)
        .build(Manipulator.Mode.ORBIT)
    private val surface = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply { isOpaque = false }
    private val viewer = ModelViewer(view, engine, surface, camera)
    private val choreographer = Choreographer.getInstance()
    private val reflections: Texture
    private val sky: IndirectLight
    private var playing = false
    private var start = 0L
    private var turn = 0f
    private var rendered = 0

    var shadow: Shadow? = null
        private set

    /** Where the four corners of the shadow's square fall on the screen, as x and y in turn. */
    var floor by mutableStateOf<FloatArray?>(null)
        private set

    init {
        viewer.cameraFocalLength = FOCAL_LENGTH
        viewer.scene.skybox = null
        viewer.view.blendMode = View.BlendMode.TRANSLUCENT
        viewer.renderer.clearOptions = viewer.renderer.clearOptions.apply {
            clear = true
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        }
        // Multisample within each square so thin cables survive, without smoothing across squares.
        viewer.view.antiAliasing = View.AntiAliasing.NONE
        viewer.view.multiSampleAntiAliasingOptions = viewer.view.multiSampleAntiAliasingOptions.apply { enabled = true }
        viewer.view.ambientOcclusionOptions = viewer.view.ambientOcclusionOptions.apply { enabled = true }

        // The sun comes low from the left, like in the pictures.
        engine.lightManager.run {
            val sun = getInstance(viewer.light)
            setColor(sun, 1f, 0.84f, 0.70f)
            setDirection(sun, 0.75f, -0.55f, -0.65f)
            setIntensity(sun, 75_000f)
        }
        reflections = reflections()
        sky = IndirectLight.Builder().reflections(reflections).intensity(26_000f).build(engine)
        viewer.scene.indirectLight = sky
    }

    /** What shiny parts reflect: a dusky room with two big soft lights in it. Without it steel looks black. */
    private fun reflections(): Texture {
        val w = 128
        val h = 64
        val pixels = ByteBuffer.allocateDirect(w * h * 3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        fun glow(u: Float, v: Float, atU: Float, atV: Float, size: Float): Float {
            val du = minOf(kotlin.math.abs(u - atU), 1 - kotlin.math.abs(u - atU)) * 2
            val d = hypot(du, v - atV) / size
            return exp(-d * d)
        }
        for (y in 0 until h) for (x in 0 until w) {
            val u = (x + 0.5f) / w
            val v = (y + 0.5f) / h
            val sky = 0.55f * (1 - v) + 0.12f
            val sun = 7f * glow(u, v, 0.30f, 0.36f, 0.20f)
            val fill = 2.6f * glow(u, v, 0.80f, 0.30f, 0.30f)
            pixels.putFloat(sky * 1.05f + sun + fill * 0.85f)
            pixels.putFloat(sky * 0.86f + sun * 0.80f + fill * 0.86f)
            pixels.putFloat(sky * 0.98f + sun * 0.62f + fill)
        }
        pixels.rewind()
        val flat = Texture.Builder().width(w).height(h).levels(0xff)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.R11F_G11F_B10F)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
        flat.setImage(engine, 0, Texture.PixelBufferDescriptor(pixels, Texture.Format.RGB, Texture.Type.FLOAT))
        flat.generateMipmaps(engine)
        val context = IBLPrefilterContext(engine)
        val toCube = IBLPrefilterContext.EquirectangularToCubemap(context)
        val blur = IBLPrefilterContext.SpecularFilter(context)
        val cube = toCube.run(flat)
        val result = blur.run(cube)
        engine.destroyTexture(flat)
        engine.destroyTexture(cube)
        toCube.destroy()
        blur.destroy()
        context.destroy()
        return result
    }

    fun show(model: ByteBuffer, turn: Float, shadow: Shadow?) {
        this.turn = turn
        this.shadow = shadow
        floor = null
        start = System.nanoTime()
        viewer.loadModelGlb(model)
        place()
    }

    fun play() {
        if (playing) return
        playing = true
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        playing = false
        choreographer.removeFrameCallback(this)
    }

    /** Waits until [frames] more frames went all the way through the driver. */
    suspend fun drawn(frames: Int) {
        val until = rendered + frames
        while (rendered < until) delay(32)
        engine.flushAndWait()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!playing) return
        choreographer.postFrameCallback(this)
        if (!surface.isReadyToRender || view.width == 0 || view.height == 0) return
        // Render at sprite resolution even on Android versions without runtime shaders.
        val grid = modelGrid(view.width, view.height)
        if (surface.desiredWidth != grid.width || surface.desiredHeight != grid.height) {
            surface.setDesiredSize(grid.width, grid.height)
        }
        place()
        viewer.render(frameTimeNanos)
        rendered++
    }

    /** Fits the model whichever way it faces, and turns it back and forth around its best side. */
    private fun place() {
        val asset = viewer.asset ?: return
        val center = asset.boundingBox.center
        val half = asset.boundingBox.halfExtent
        if (view.width == 0 || view.height == 0) return
        // What the camera sees at the model's distance, from the middle to each edge. The card is taller than
        // it is wide, so the width is what runs out first as a long machine turns.
        val tall = DISTANCE * HALF_SENSOR / FOCAL_LENGTH
        val wide = tall * view.width / view.height
        val scale = min(wide * FILL_WIDE / hypot(half[0], half[2]), tall * FILL_TALL / half[1])
        val seconds = (System.nanoTime() - start) / 1e9f
        val angle = (turn + SWING * sin(seconds * 2 * PI.toFloat() / SWING_SECONDS) + nudge()) * PI.toFloat() / 180
        val c = cos(angle) * scale
        val s = sin(angle) * scale
        val transform = floatArrayOf(
            c, 0f, -s, 0f,
            0f, scale, 0f, 0f,
            s, 0f, c, 0f,
            -(c * center[0] + s * center[2]), -scale * center[1], s * center[0] - c * center[2], 1f,
        )
        engine.transformManager.run { setTransform(getInstance(asset.root), transform) }
        shadow?.let { floor = onScreen(it, center, c, s, scale) }
    }

    /**
     * Where the shadow's square ends up, seen by the same camera as the model: orbiting [DISTANCE] away,
     * [TILT] up and looking at the middle. [c] and [s] are the turn, already scaled.
     */
    private fun onScreen(cast: Shadow, center: FloatArray, c: Float, s: Float, scale: Float): FloatArray {
        val focal = view.height / 2f * FOCAL_LENGTH / HALF_SENSOR
        val y = scale * (cast.floor - center[1])
        val out = FloatArray(8)
        Corners.forEachIndexed { i, (cornerX, cornerZ) ->
            val dx = cast.x + cornerX * cast.half - center[0]
            val dz = cast.z + cornerZ * cast.half - center[2]
            val x = c * dx + s * dz
            val z = -s * dx + c * dz
            val depth = DISTANCE - y * sin(TILT) - z * cos(TILT)
            out[i * 2] = view.width / 2f + x / depth * focal
            out[i * 2 + 1] = view.height / 2f - (y * cos(TILT) - z * sin(TILT)) / depth * focal
        }
        return out
    }

    /**
     * Only stops drawing. ModelViewer destroys itself, engine included, when its view leaves the window, so
     * touching the engine from here would crash the app.
     */
    fun close() {
        pause()
    }

    private companion object {
        const val DISTANCE = 5.4f
        const val TILT = 0.24f
        const val FOCAL_LENGTH = 60f

        /** Half the height of the sensor Filament assumes, in millimetres. */
        const val HALF_SENSOR = 12f

        /** How much of the card the model may take, leaving room around it for what comes closer. */
        const val FILL_WIDE = 0.82f
        const val FILL_TALL = 0.72f

        /** How far it turns to each side, and how long going there and back takes. */
        const val SWING = 32f
        const val SWING_SECONDS = 9f

        /** In the order of the picture's corners, going round from its top left. */
        val Corners = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
    }
}

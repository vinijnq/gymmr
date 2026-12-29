package com.gymmr.app.food

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The two ways of getting a photo of a meal. */
class Photos(val take: () -> Unit, val choose: () -> Unit)

/**
 * @param onPhoto gets a JPEG in base64, made small and without where and when it was taken.
 * @param onFail when what came back is not a picture that can be read.
 * @param longest how many pixels its longer side may have.
 */
@Composable
fun rememberPhotos(onPhoto: (String) -> Unit, longest: Int = LONGEST, onFail: () -> Unit): Photos {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val got by rememberUpdatedState(onPhoto)
    val failed by rememberUpdatedState(onFail)
    fun read(uri: Uri, erase: File? = null) {
        scope.launch {
            val photo = withContext(Dispatchers.IO) {
                try {
                    shrink(context, uri, longest)
                } catch (e: IOException) {
                    Log.w("Photos", "Could not read the photo", e)
                    null
                } finally {
                    erase?.delete()
                }
            }
            if (photo != null) got(photo) else failed()
        }
    }
    val file = File(File(context.cacheDir, "photos"), "meal.jpg")
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read(Uri.fromFile(file), erase = file) else file.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { read(it) } }
    return Photos(
        take = {
            file.parentFile?.mkdirs()
            try {
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.photos", file))
            } catch (e: ActivityNotFoundException) {
                Log.w("Photos", "There is no camera", e)
                failed()
            }
        },
        choose = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}

/** Drawn again as a small JPEG, which also leaves behind everything a camera writes into the file. */
@Throws(IOException::class)
internal fun shrink(context: Context, uri: Uri, longest: Int = LONGEST): String {
    val picture = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = longest.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    } else {
        decodeOld(context, uri, longest)
    }
    val bytes = ByteArrayOutputStream()
    picture.compress(Bitmap.CompressFormat.JPEG, 80, bytes)
    return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
}

/** Before Android 9. A photo may come lying on its side, which does not keep the AI from seeing what is in it. */
private fun decodeOld(context: Context, uri: Uri, longest: Int): Bitmap {
    fun <T> open(read: (InputStream) -> T): T = (context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing to read")).use(read)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longest) sample *= 2
    return open { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: throw IOException("Not a picture")
}

private const val LONGEST = 2560

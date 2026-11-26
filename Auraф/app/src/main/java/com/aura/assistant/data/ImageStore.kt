package com.aura.assistant.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max

class ImageStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "aura_images").apply { mkdirs() }

    suspend fun importFromUri(uri: Uri, maxDim: Int = 1280): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decode(uri, maxDim) ?: return@runCatching null
            val scaled = scaleDown(bitmap, maxDim)
            val file = File(dir, "img_${UUID.randomUUID()}.jpg")
            file.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
            file.absolutePath
        }.getOrNull()
    }

    suspend fun loadBitmap(path: String, maxDim: Int = 900): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(path, opts) ?: return@runCatching null
            scaleDown(bitmap, maxDim)
        }.getOrNull()
    }

    suspend fun base64(path: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = File(path).readBytes()
            if (bytes.size > 8 * 1024 * 1024) return@runCatching null
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        runCatching { File(path).delete() }
        Unit
    }

    private fun decode(uri: Uri, maxDim: Int): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.isMutableRequired = false
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > maxDim) {
                    decoder.setTargetSampleSize(max(1, longest / maxDim))
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { BitmapFactory.decodeStream(it) }
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}

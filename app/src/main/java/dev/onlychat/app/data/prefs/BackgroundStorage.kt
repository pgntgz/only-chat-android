package dev.onlychat.app.data.prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Stores, downscales, and caches custom chat background images on disk & in memory.
 */
object BackgroundStorage {
    private const val MAX_EDGE_PX = 1920
    private val cache = LruCache<String, ImageBitmap>(2)

    private fun dir(context: Context): File {
        return File(context.filesDir, "backgrounds").apply { if (!exists()) mkdirs() }
    }

    fun getCached(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return cache.get(path)
    }

    suspend fun load(path: String?): ImageBitmap? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        cache.get(path)?.let { return@withContext it }
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching null
            bmp.asImageBitmap().also { cache.put(path, it) }
        }.getOrNull()
    }

    suspend fun importBackground(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val rawLongest = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (rawLongest / sampleSize > MAX_EDGE_PX * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("无法解码所选图片")

            val longest = max(decoded.width, decoded.height)
            val finalBmp = if (longest > MAX_EDGE_PX) {
                val ratio = MAX_EDGE_PX.toFloat() / longest.toFloat()
                val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, w, h, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val folder = dir(context)
            // Remove older background files to avoid wasting disk space
            folder.listFiles()?.forEach { old -> runCatching { old.delete() } }

            val outFile = File(folder, "chat_bg_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            cache.evictAll()
            cache.put(outFile.absolutePath, finalBmp.asImageBitmap())
            outFile.absolutePath
        }
    }

    fun clearBackground(context: Context, path: String?) {
        cache.evictAll()
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
        runCatching {
            dir(context).listFiles()?.forEach { it.delete() }
        }
    }
}

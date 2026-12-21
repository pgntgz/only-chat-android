package dev.onlychat.app.data.prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.onlychat.app.data.model.MessagePart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Local storage helper for chat attachments (images & documents).
 * Copies picked files into `filesDir/attachments/`, downscales large images so
 * multimodal base64 payloads stay fast and within upstream API limits, and
 * provides UTF-8 text extraction for code/document files.
 */
object AttachmentStorage {

    private const val MAX_IMAGE_EDGE = 1536
    private const val MAX_TEXT_CHARS = 120_000
    private val thumbCache = LruCache<String, ImageBitmap>(48)

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "jsonl", "csv", "tsv", "log",
        "xml", "html", "htm", "css", "scss", "js", "mjs", "ts", "tsx", "jsx",
        "kt", "kts", "java", "py", "rb", "go", "rs", "c", "h", "cpp", "hpp", "cs",
        "swift", "php", "sh", "bash", "zsh", "sql", "yaml", "yml", "toml", "ini",
        "conf", "cfg", "properties", "gradle", "env", "dockerfile", "gitignore"
    )

    private fun dir(context: Context): File {
        return File(context.filesDir, "attachments").apply { if (!exists()) mkdirs() }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<MessagePart.Attachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri)?.lowercase().orEmpty()
                val rawName = queryDisplayName(context, uri)?.trim()?.takeIf { it.isNotBlank() } ?: "attachment"
                val ext = rawName.substringAfterLast('.', "").lowercase()
                val isImage = mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

                val targetDir = dir(context)
                if (isImage) {
                    val decoded = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: error("无法读取图片「$rawName」")

                    val maxEdge = max(decoded.width, decoded.height)
                    val finalBmp = if (maxEdge > MAX_IMAGE_EDGE) {
                        val scale = MAX_IMAGE_EDGE.toFloat() / maxEdge.toFloat()
                        val w = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                        val h = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(decoded, w, h, true)
                    } else {
                        decoded
                    }

                    val isPng = mime == "image/png" || ext == "png"
                    val outExt = if (isPng) "png" else "jpg"
                    val outMime = if (isPng) "image/png" else "image/jpeg"
                    val tmpFile = File(targetDir, ".tmp_${UUID.randomUUID()}.$outExt")
                    val digest = MessageDigest.getInstance("SHA-256")
                    FileOutputStream(tmpFile).use { fos ->
                        DigestOutputStream(fos, digest).use { dos ->
                            if (isPng) {
                                finalBmp.compress(Bitmap.CompressFormat.PNG, 92, dos)
                            } else {
                                finalBmp.compress(Bitmap.CompressFormat.JPEG, 86, dos)
                            }
                        }
                    }
                    val sha256 = toHex(digest.digest())
                    val outFile = commitContentAddressed(tmpFile, File(targetDir, "$sha256.$outExt"))
                    thumbCache.put(outFile.absolutePath, finalBmp.asImageBitmap())
                    if (finalBmp !== decoded) decoded.recycle()

                    MessagePart.Attachment(
                        uriPath = outFile.absolutePath,
                        displayName = rawName,
                        mimeType = outMime,
                        sizeBytes = outFile.length(),
                        isImage = true
                    )
                } else {
                    val safeExt = ext.takeIf { it.isNotBlank() && it.length <= 10 }?.let { ".$it" }.orEmpty()
                    val tmpFile = File(targetDir, ".tmp_${UUID.randomUUID()}$safeExt")
                    val digest = MessageDigest.getInstance("SHA-256")
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            DigestOutputStream(output, digest).use { dos ->
                                input.copyTo(dos)
                            }
                        }
                    } ?: error("无法读取文件「$rawName」")

                    val sha256 = toHex(digest.digest())
                    val outFile = commitContentAddressed(tmpFile, File(targetDir, "$sha256$safeExt"))
                    val resolvedMime = mime.ifBlank { guessMime(ext) }
                    MessagePart.Attachment(
                        uriPath = outFile.absolutePath,
                        displayName = rawName,
                        mimeType = resolvedMime,
                        sizeBytes = outFile.length(),
                        isImage = false
                    )
                }
            }
        }

    fun getCachedThumbnail(path: String): ImageBitmap? = thumbCache.get(path)

    suspend fun loadThumbnail(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(path)?.let { return@withContext it }
        runCatching {
            val f = File(path)
            if (!f.exists()) return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, opts)
            var sample = 1
            while (opts.outWidth / sample > 512 || opts.outHeight / sample > 512) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(f.absolutePath, decodeOpts)?.asImageBitmap()?.also {
                thumbCache.put(path, it)
            }
        }.getOrNull()
    }

    fun isTextAttachment(att: MessagePart.Attachment): Boolean {
        if (att.isImage) return false
        val mime = att.mimeType.lowercase()
        if (mime.startsWith("text/") || mime in setOf("application/json", "application/xml", "application/javascript")) {
            return true
        }
        val ext = att.displayName.substringAfterLast('.', "").lowercase()
        return ext in TEXT_EXTENSIONS
    }

    fun readBase64(path: String): String? = runCatching {
        val f = File(path)
        if (!f.exists()) return@runCatching null
        Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
    }.getOrNull()

    fun readTextContent(path: String, maxChars: Int = MAX_TEXT_CHARS): String? = runCatching {
        val f = File(path)
        if (!f.exists()) return@runCatching null
        val bytes = f.readBytes()
        val raw = String(bytes, StandardCharsets.UTF_8)
        if (raw.length > maxChars) raw.take(maxChars) + "\n\n[...内容过长，已截断前 $maxChars 字符]" else raw
    }.getOrNull()

    fun deleteFile(path: String) {
        thumbCache.remove(path)
        runCatching { File(path).delete() }
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "${bytes}B"
        bytes < 1024L * 1024L -> String.format("%.1fKB", bytes / 1024.0)
        else -> String.format("%.1fMB", bytes / (1024.0 * 1024.0))
    }

    private fun guessMime(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "json" -> "application/json"
        "md", "markdown" -> "text/markdown"
        "csv" -> "text/csv"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        else -> if (ext in TEXT_EXTENSIONS) "text/plain" else "application/octet-stream"
    }

    private fun commitContentAddressed(tmpFile: File, targetFile: File): File {
        if (targetFile.exists() && targetFile.length() == tmpFile.length()) {
            tmpFile.delete()
            return targetFile
        }
        if (tmpFile.renameTo(targetFile)) {
            return targetFile
        }
        tmpFile.copyTo(targetFile, overwrite = true)
        tmpFile.delete()
        return targetFile
    }

    private fun toHex(bytes: ByteArray): String {
        val hex = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

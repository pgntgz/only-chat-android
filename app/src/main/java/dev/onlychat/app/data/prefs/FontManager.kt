package dev.onlychat.app.data.prefs

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class DownloadableFont(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val fileName: String,
    val url: String,
    val approxSizeLabel: String
)

object DownloadableFonts {
    val SOURCE_HAN_MONO_SC = DownloadableFont(
        id = "noto_sans_mono_cjk_sc",
        displayName = "思源等宽黑体",
        subtitle = "Noto Sans Mono CJK SC · 代码与中文等宽对齐",
        fileName = "NotoSansMonoCJKsc-Regular.otf",
        url = "https://github.com/notofonts/noto-cjk/raw/main/Sans/Mono/NotoSansMonoCJKsc-Regular.otf",
        approxSizeLabel = "约 16 MB"
    )

    val SOURCE_HAN_SANS_SC = DownloadableFont(
        id = "noto_sans_cjk_sc",
        displayName = "思源黑体",
        subtitle = "Noto Sans CJK SC · 清晰舒朗的阅读无衬线字体",
        fileName = "NotoSansCJKsc-Regular.otf",
        url = "https://github.com/notofonts/noto-cjk/raw/main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Regular.otf",
        approxSizeLabel = "约 16 MB"
    )

    val WQY_MICROHEI = DownloadableFont(
        id = "wqy_microhei",
        displayName = "文泉驿微米黑",
        subtitle = "WenQuanYi Micro Hei · 轻量锐利的开源中文字体",
        fileName = "wqy-microhei.ttc",
        url = "https://github.com/anthonyfok/fonts-wqy-microhei/raw/master/wqy-microhei.ttc",
        approxSizeLabel = "约 5 MB"
    )

    val WQY_ZENHEI = DownloadableFont(
        id = "wqy_zenhei",
        displayName = "文泉驿正黑",
        subtitle = "WenQuanYi Zen Hei · 经典均衡的高可读性黑体",
        fileName = "wqy-zenhei.ttc",
        url = "https://github.com/vuleetu/.fonts/raw/master/wqy-zenhei.ttc",
        approxSizeLabel = "约 16 MB"
    )

    val ALL = listOf(SOURCE_HAN_MONO_SC, SOURCE_HAN_SANS_SC, WQY_MICROHEI, WQY_ZENHEI)
}

object FontManager {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun fontsDir(context: Context): File {
        return File(context.filesDir, "custom_fonts").apply {
            if (!exists()) mkdirs()
        }
    }

    fun resolveFontFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(fontsDir(context), fileName)
        return file.takeIf { it.exists() && it.length() > 1024L }
    }

    fun loadFontFamily(context: Context, fileName: String): FontFamily {
        val file = resolveFontFile(context, fileName) ?: return FontFamily.Default
        return runCatching {
            // Use Font(file) instead of FontFamily(Typeface) so Compose properly synthesizes
            // faux-bold / italic when FontWeight.Bold or FontStyle.Italic is requested.
            FontFamily(Font(file = file, weight = FontWeight.Normal))
        }.getOrDefault(FontFamily.Default)
    }

    suspend fun importFontFromUri(context: Context, uri: Uri): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = queryDisplayName(context, uri)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "自定义字体.ttf"
                val ext = displayName.substringAfterLast('.', "").lowercase()
                require(ext == "ttf" || ext == "otf" || ext == "ttc") {
                    "仅支持 .ttf / .otf / .ttc 字体文件"
                }
                val safeFileName = "imported_${System.currentTimeMillis()}.$ext"
                val target = File(fontsDir(context), safeFileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("无法读取所选字体文件")

                // Validate typeface before accepting
                val valid = runCatching { Typeface.createFromFile(target) }.getOrNull()
                if (valid == null || target.length() < 1024L) {
                    target.delete()
                    error("该文件不是有效的字体文件")
                }
                val cleanLabel = displayName.substringBeforeLast('.')
                safeFileName to cleanLabel
            }
        }

    suspend fun downloadFont(
        context: Context,
        font: DownloadableFont,
        onProgress: (Float) -> Unit
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = fontsDir(context)
            val target = File(dir, font.fileName)
            val temp = File(dir, "${font.fileName}.tmp")

            val request = Request.Builder()
                .url(font.url)
                .header("User-Agent", "OnlyChat-Android")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("下载失败 (HTTP ${response.code})")
                }
                val body = response.body ?: error("响应内容为空")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(temp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            if (temp.length() < 10_000L) {
                temp.delete()
                error("下载的文件异常或过小")
            }
            val valid = runCatching { Typeface.createFromFile(temp) }.getOrNull()
            if (valid == null) {
                temp.delete()
                error("下载完成但字体校验失败")
            }
            if (target.exists()) target.delete()
            check(temp.renameTo(target)) { "保存字体文件失败" }
            onProgress(1f)
            font.fileName to font.displayName
        }
    }

    fun deleteFontFile(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        runCatching {
            val file = File(fontsDir(context), fileName)
            if (file.exists()) file.delete()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}

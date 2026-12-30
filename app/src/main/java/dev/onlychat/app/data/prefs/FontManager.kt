package dev.onlychat.app.data.prefs

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class FontTrack {
    UI,
    CODE
}

sealed interface FontSourceSpec {
    /** Direct single-file Regular + optional Bold downloads from official GitHub raw/release URLs. */
    data class DirectFiles(
        val regularFileName: String,
        val regularUrl: String,
        val boldFileName: String? = null,
        val boldUrl: String? = null
    ) : FontSourceSpec

    /** Official GitHub Release `.7z` archive from which Regular + optional SemiBold + Bold `.ttf` entries are extracted. */
    data class SevenZArchive(
        val archiveUrl: String,
        val archiveName: String,
        val regularEntryName: String,
        val regularFileName: String,
        val boldEntryName: String,
        val boldFileName: String,
        val semiBoldEntryName: String? = null,
        val semiBoldFileName: String? = null
    ) : FontSourceSpec
}

data class FontPack(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val track: FontTrack,
    val supportsNativeBold: Boolean,
    val supportsOpenTypeChws: Boolean,
    val supportsLigatures: Boolean = false,
    val isVariableFont: Boolean = false,
    val approxSizeLabel: String,
    val licenseLabel: String,
    val recommended: Boolean = false,
    val source: FontSourceSpec
) {
    val regularFileName: String
        get() = when (val s = source) {
            is FontSourceSpec.DirectFiles -> s.regularFileName
            is FontSourceSpec.SevenZArchive -> s.regularFileName
        }

    val semiBoldFileName: String?
        get() = when (val s = source) {
            is FontSourceSpec.DirectFiles -> null
            is FontSourceSpec.SevenZArchive -> s.semiBoldFileName
        }

    val boldFileName: String?
        get() = when (val s = source) {
            is FontSourceSpec.DirectFiles -> s.boldFileName
            is FontSourceSpec.SevenZArchive -> s.boldFileName
        }
}

/**
 * Official upstream font catalog (SIL OFL / FOSS only).
 * All URLs point strictly to official GitHub releases/raw repositories.
 */
object FontPackCatalog {
    private const val SARASA_VERSION = "1.0.44"
    private const val SARASA_BASE =
        "https://github.com/be5invis/Sarasa-Gothic/releases/download/v$SARASA_VERSION"

    val SOURCE_HAN_SANS_SC_VF = FontPack(
        id = "noto_sans_sc_vf",
        displayName = "思源黑体 SC 可变版 (VF)",
        subtitle = "100–900 无级字重 · 标点挤压",
        track = FontTrack.UI,
        supportsNativeBold = true,
        supportsOpenTypeChws = true,
        isVariableFont = true,
        approxSizeLabel = "约 18 MB",
        licenseLabel = "SIL OFL-1.1",
        recommended = true,
        source = FontSourceSpec.DirectFiles(
            regularFileName = "NotoSansSC-VF.ttf",
            regularUrl = "https://raw.githubusercontent.com/notofonts/noto-cjk/main/Sans/Variable/TTF/Subset/NotoSansSC-VF.ttf"
        )
    )

    val SARASA_UI_SC = FontPack(
        id = "sarasa_ui_sc",
        displayName = "更纱黑体 UI SC",
        subtitle = "400 / 600 / 700 字重 · 窄标点与标点挤压",
        track = FontTrack.UI,
        supportsNativeBold = true,
        supportsOpenTypeChws = true,
        approxSizeLabel = "约 46 MB",
        licenseLabel = "SIL OFL-1.1",
        recommended = true,
        source = FontSourceSpec.SevenZArchive(
            archiveUrl = "$SARASA_BASE/SarasaUiSC-TTF-Unhinted-$SARASA_VERSION.7z",
            archiveName = "SarasaUiSC-TTF-Unhinted-$SARASA_VERSION.7z",
            regularEntryName = "SarasaUiSC-Regular.ttf",
            regularFileName = "SarasaUiSC-Regular.ttf",
            semiBoldEntryName = "SarasaUiSC-SemiBold.ttf",
            semiBoldFileName = "SarasaUiSC-SemiBold.ttf",
            boldEntryName = "SarasaUiSC-Bold.ttf",
            boldFileName = "SarasaUiSC-Bold.ttf"
        )
    )

    val SARASA_MONO_SC_CODE = FontPack(
        id = "sarasa_mono_sc",
        displayName = "更纱等宽黑体 SC",
        subtitle = "2:1 中西文等宽 · 编程连字",
        track = FontTrack.CODE,
        supportsNativeBold = true,
        supportsOpenTypeChws = true,
        supportsLigatures = true,
        approxSizeLabel = "约 48 MB",
        licenseLabel = "SIL OFL-1.1",
        recommended = true,
        source = FontSourceSpec.SevenZArchive(
            archiveUrl = "$SARASA_BASE/SarasaMonoSC-TTF-Unhinted-$SARASA_VERSION.7z",
            archiveName = "SarasaMonoSC-TTF-Unhinted-$SARASA_VERSION.7z",
            regularEntryName = "SarasaMonoSC-Regular.ttf",
            regularFileName = "SarasaMonoSC-Regular.ttf",
            semiBoldEntryName = "SarasaMonoSC-SemiBold.ttf",
            semiBoldFileName = "SarasaMonoSC-SemiBold.ttf",
            boldEntryName = "SarasaMonoSC-Bold.ttf",
            boldFileName = "SarasaMonoSC-Bold.ttf"
        )
    )

    val SOURCE_HAN_SANS_SC = FontPack(
        id = "noto_sans_cjk_sc",
        displayName = "思源黑体 SC",
        subtitle = "Noto Sans CJK SC · 成对 Regular + Bold 真粗体",
        track = FontTrack.UI,
        supportsNativeBold = true,
        supportsOpenTypeChws = true,
        approxSizeLabel = "下载约 33 MB",
        licenseLabel = "SIL OFL-1.1",
        source = FontSourceSpec.DirectFiles(
            regularFileName = "NotoSansCJKsc-Regular.otf",
            regularUrl = "https://raw.githubusercontent.com/notofonts/noto-cjk/main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Regular.otf",
            boldFileName = "NotoSansCJKsc-Bold.otf",
            boldUrl = "https://raw.githubusercontent.com/notofonts/noto-cjk/main/Sans/OTF/SimplifiedChinese/NotoSansCJKsc-Bold.otf"
        )
    )

    val SOURCE_HAN_MONO_SC = FontPack(
        id = "noto_sans_mono_cjk_sc",
        displayName = "思源等宽黑体 SC",
        subtitle = "Noto Sans Mono CJK SC · 代码与中文等宽对齐 + 真粗体",
        track = FontTrack.CODE,
        supportsNativeBold = true,
        supportsOpenTypeChws = true,
        approxSizeLabel = "下载约 33 MB",
        licenseLabel = "SIL OFL-1.1",
        source = FontSourceSpec.DirectFiles(
            regularFileName = "NotoSansMonoCJKsc-Regular.otf",
            regularUrl = "https://raw.githubusercontent.com/notofonts/noto-cjk/main/Sans/Mono/NotoSansMonoCJKsc-Regular.otf",
            boldFileName = "NotoSansMonoCJKsc-Bold.otf",
            boldUrl = "https://raw.githubusercontent.com/notofonts/noto-cjk/main/Sans/Mono/NotoSansMonoCJKsc-Bold.otf"
        )
    )

    val WQY_MICROHEI = FontPack(
        id = "wqy_microhei",
        displayName = "文泉驿微米黑",
        subtitle = "轻量怀旧备选（单字重，无原生粗体与标点挤压）",
        track = FontTrack.UI,
        supportsNativeBold = false,
        supportsOpenTypeChws = false,
        approxSizeLabel = "下载约 5 MB",
        licenseLabel = "GPL-3.0 / Apache-2.0",
        source = FontSourceSpec.DirectFiles(
            regularFileName = "wqy-microhei.ttc",
            regularUrl = "https://raw.githubusercontent.com/anthonyfok/fonts-wqy-microhei/master/wqy-microhei.ttc"
        )
    )

    val WQY_ZENHEI = FontPack(
        id = "wqy_zenhei",
        displayName = "文泉驿正黑",
        subtitle = "经典均衡怀旧备选（单字重，无原生粗体与标点挤压）",
        track = FontTrack.UI,
        supportsNativeBold = false,
        supportsOpenTypeChws = false,
        approxSizeLabel = "下载约 16 MB",
        licenseLabel = "GPL-2.0 + Font Exception",
        source = FontSourceSpec.DirectFiles(
            regularFileName = "wqy-zenhei.ttc",
            regularUrl = "https://raw.githubusercontent.com/vuleetu/.fonts/master/wqy-zenhei.ttc"
        )
    )

    val UI_PACKS = listOf(SOURCE_HAN_SANS_SC_VF, SARASA_UI_SC, SOURCE_HAN_SANS_SC, WQY_MICROHEI, WQY_ZENHEI)
    val CODE_PACKS = listOf(SARASA_MONO_SC_CODE, SOURCE_HAN_MONO_SC)
    val ALL_PACKS = UI_PACKS + CODE_PACKS

    fun findById(id: String): FontPack? = ALL_PACKS.firstOrNull { it.id == id }
}

data class FontDownloadProgress(
    val fraction: Float,
    val statusText: String
)

object FontManager {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun fontsDir(context: Context): File {
        return File(context.filesDir, "custom_fonts").apply {
            if (!exists()) mkdirs()
        }
    }

    fun resolveFontFile(context: Context, fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val file = File(fontsDir(context), fileName)
        return file.takeIf { it.exists() && it.length() > 1024L }
    }

    fun isPackInstalled(context: Context, pack: FontPack): Boolean {
        val regOk = resolveFontFile(context, pack.regularFileName) != null
        val boldName = pack.boldFileName
        val boldOk = boldName == null || resolveFontFile(context, boldName) != null
        return regOk && boldOk
    }

    fun totalFontsCacheBytes(context: Context): Long {
        val dir = File(context.filesDir, "custom_fonts")
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearUnusedFontCache(context: Context, activeIds: Set<String>) {
        val keepFiles = HashSet<String>()
        for (id in activeIds) {
            if (id.startsWith("custom:")) {
                keepFiles.add(id.removePrefix("custom:"))
            } else {
                FontPackCatalog.findById(id)?.let { pack ->
                    keepFiles.add(pack.regularFileName)
                    pack.semiBoldFileName?.let { keepFiles.add(it) }
                    pack.boldFileName?.let { keepFiles.add(it) }
                }
            }
        }
        val dir = File(context.filesDir, "custom_fonts")
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keepFiles) {
                runCatching { file.delete() }
            }
        }
    }

    /**
     * Loads a [FontFamily] for either UI or CODE track.
     * Pairs Regular + Bold when both files exist so Compose renders true bold outlines
     * rather than blurry synthetic faux bold.
     */
    fun loadFontFamilyForId(context: Context, fontId: String, track: FontTrack): FontFamily {
        val fallback = if (track == FontTrack.CODE) FontFamily.Monospace else FontFamily.Default
        if (fontId.isBlank() || fontId == "system" || fontId == "system_mono") return fallback

        if (fontId.startsWith("custom:")) {
            val file = resolveFontFile(context, fontId.removePrefix("custom:")) ?: return fallback
            return runCatching {
                FontFamily(Font(file = file, weight = FontWeight.Normal))
            }.getOrDefault(fallback)
        }

        val pack = FontPackCatalog.findById(fontId) ?: return fallback
        val regFile = resolveFontFile(context, pack.regularFileName) ?: return fallback
        if (pack.isVariableFont) {
            val weights = listOf(
                FontWeight.Light,
                FontWeight.Normal,
                FontWeight.Medium,
                FontWeight.SemiBold,
                FontWeight.Bold,
                FontWeight.ExtraBold,
                FontWeight.Black
            )
            return runCatching {
                FontFamily(
                    weights.map { w ->
                        Font(
                            file = regFile,
                            weight = w,
                            variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))
                        )
                    }
                )
            }.getOrDefault(fallback)
        }
        val semiBoldFile = resolveFontFile(context, pack.semiBoldFileName)
        val boldFile = resolveFontFile(context, pack.boldFileName)
        return runCatching {
            when {
                semiBoldFile != null && boldFile != null -> FontFamily(
                    Font(file = regFile, weight = FontWeight.Normal),
                    Font(file = regFile, weight = FontWeight.Medium),
                    Font(file = semiBoldFile, weight = FontWeight.SemiBold),
                    Font(file = boldFile, weight = FontWeight.Bold),
                    Font(file = boldFile, weight = FontWeight.ExtraBold),
                    Font(file = boldFile, weight = FontWeight.Black)
                )
                boldFile != null -> FontFamily(
                    Font(file = regFile, weight = FontWeight.Normal),
                    Font(file = regFile, weight = FontWeight.Medium),
                    Font(file = boldFile, weight = FontWeight.SemiBold),
                    Font(file = boldFile, weight = FontWeight.Bold),
                    Font(file = boldFile, weight = FontWeight.ExtraBold),
                    Font(file = boldFile, weight = FontWeight.Black)
                )
                else -> FontFamily(Font(file = regFile, weight = FontWeight.Normal))
            }
        }.getOrDefault(fallback)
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

                val valid = runCatching { Typeface.createFromFile(target) }.getOrNull()
                if (valid == null || target.length() < 1024L) {
                    target.delete()
                    error("该文件不是有效的字体文件")
                }
                val cleanLabel = displayName.substringBeforeLast('.')
                safeFileName to cleanLabel
            }
        }

    suspend fun downloadPack(
        context: Context,
        pack: FontPack,
        onProgress: (FontDownloadProgress) -> Unit
    ): Result<FontPack> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = fontsDir(context)
            when (val src = pack.source) {
                is FontSourceSpec.DirectFiles -> {
                    val hasBold = src.boldUrl != null && src.boldFileName != null
                    downloadSingleFile(
                        url = src.regularUrl,
                        target = File(dir, src.regularFileName),
                        label = "${pack.displayName} Regular",
                        rangeStart = 0f,
                        rangeEnd = if (hasBold) 0.5f else 1f,
                        onProgress = onProgress
                    )
                    if (hasBold) {
                        downloadSingleFile(
                            url = src.boldUrl!!,
                            target = File(dir, src.boldFileName!!),
                            label = "${pack.displayName} Bold",
                            rangeStart = 0.5f,
                            rangeEnd = 1f,
                            onProgress = onProgress
                        )
                    }
                }
                is FontSourceSpec.SevenZArchive -> {
                    val tempArchive = File(context.cacheDir, "${src.archiveName}.tmp")
                    try {
                        downloadRawFile(
                            url = src.archiveUrl,
                            dest = tempArchive,
                            statusPrefix = "下载 ${pack.displayName}",
                            rangeStart = 0f,
                            rangeEnd = 0.78f,
                            onProgress = onProgress
                        )
                        onProgress(FontDownloadProgress(0.82f, "正在解压字重文件…"))
                        val regTemp = File(dir, "${src.regularFileName}.tmp")
                        val semiBoldTemp = src.semiBoldFileName?.let { File(dir, "$it.tmp") }
                        val boldTemp = File(dir, "${src.boldFileName}.tmp")
                        var gotReg = false
                        var gotSemiBold = false
                        var gotBold = false

                        SevenZFile.builder().setFile(tempArchive).get().use { archive ->
                            while (true) {
                                val entry = archive.nextEntry ?: break
                                if (entry.isDirectory) continue
                                val baseName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                                when {
                                    baseName.equals(src.regularEntryName, ignoreCase = true) -> {
                                        extractEntry(archive, regTemp)
                                        gotReg = true
                                    }
                                    src.semiBoldEntryName != null && semiBoldTemp != null &&
                                        baseName.equals(src.semiBoldEntryName, ignoreCase = true) -> {
                                        extractEntry(archive, semiBoldTemp)
                                        gotSemiBold = true
                                    }
                                    baseName.equals(src.boldEntryName, ignoreCase = true) -> {
                                        extractEntry(archive, boldTemp)
                                        gotBold = true
                                    }
                                }
                                val needSemi = src.semiBoldEntryName != null
                                if (gotReg && gotBold && (!needSemi || gotSemiBold)) break
                            }
                        }

                        if (!gotReg || !gotBold) {
                            regTemp.delete()
                            semiBoldTemp?.delete()
                            boldTemp.delete()
                            error("压缩包中未找到预期的 Regular / Bold 字体文件")
                        }
                        onProgress(FontDownloadProgress(0.94f, "正在校验字重文件…"))
                        validateAndCommit(regTemp, File(dir, src.regularFileName))
                        if (gotSemiBold && semiBoldTemp != null && src.semiBoldFileName != null) {
                            runCatching { validateAndCommit(semiBoldTemp, File(dir, src.semiBoldFileName)) }
                                .onFailure { semiBoldTemp.delete() }
                        } else {
                            semiBoldTemp?.delete()
                        }
                        validateAndCommit(boldTemp, File(dir, src.boldFileName))
                    } finally {
                        if (tempArchive.exists()) tempArchive.delete()
                    }
                }
            }
            onProgress(FontDownloadProgress(1f, "已完成"))
            pack
        }
    }

    private fun extractEntry(archive: SevenZFile, dest: File) {
        if (dest.exists()) dest.delete()
        FileOutputStream(dest).use { out ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = archive.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
    }

    private fun downloadSingleFile(
        url: String,
        target: File,
        label: String,
        rangeStart: Float,
        rangeEnd: Float,
        onProgress: (FontDownloadProgress) -> Unit
    ) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            downloadRawFile(
                url = url,
                dest = temp,
                statusPrefix = "下载 $label",
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                onProgress = onProgress
            )
            validateAndCommit(temp, target)
        } catch (t: Throwable) {
            if (temp.exists()) temp.delete()
            throw t
        }
    }

    private fun downloadRawFile(
        url: String,
        dest: File,
        statusPrefix: String,
        rangeStart: Float,
        rangeEnd: Float,
        onProgress: (FontDownloadProgress) -> Unit
    ) {
        if (dest.exists()) dest.delete()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "OnlyChat-Android/1.0")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("下载失败（HTTP ${response.code}），请检查网络或代理设置")
            }
            val body = response.body ?: error("响应内容为空")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastEmitMs = 0L
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 120L) {
                            lastEmitMs = now
                            val frac = if (totalBytes > 0L) {
                                val local = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                rangeStart + (rangeEnd - rangeStart) * local
                            } else {
                                rangeStart
                            }
                            val mb = downloaded / (1024f * 1024f)
                            val totalText = if (totalBytes > 0L) {
                                String.format(" / %.1f MB", totalBytes / (1024f * 1024f))
                            } else ""
                            onProgress(FontDownloadProgress(frac, String.format("%s · %.1f MB%s", statusPrefix, mb, totalText)))
                        }
                    }
                }
            }
        }
    }

    private fun validateAndCommit(temp: File, target: File) {
        if (temp.length() < 10_000L) {
            temp.delete()
            error("下载的文件异常或过小")
        }
        val valid = runCatching { Typeface.createFromFile(temp) }.getOrNull()
        if (valid == null) {
            temp.delete()
            error("字体文件校验失败")
        }
        if (target.exists()) target.delete()
        check(temp.renameTo(target)) { "保存字体文件失败" }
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

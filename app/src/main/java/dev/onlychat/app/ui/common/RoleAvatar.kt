package dev.onlychat.app.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.onlychat.app.ui.theme.LocalAssistantShapeOverrides
import dev.onlychat.app.ui.theme.LocalDefaultAvatarShape
import dev.onlychat.app.ui.theme.M3EColorEngine
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.rememberAnimatedMorphShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.min

private data class AvatarPalette(val bg: Color, val fg: Color)

private val ROLE_AVATAR_PALETTES = listOf(
    AvatarPalette(Color(0xFF4F5D8C), Color(0xFFF3F5FC)), // calm indigo
    AvatarPalette(Color(0xFF3E6E68), Color(0xFFEEF7F5)), // muted teal
    AvatarPalette(Color(0xFF6B5B82), Color(0xFFF5F1FA)), // dusty plum
    AvatarPalette(Color(0xFF5A6E52), Color(0xFFF1F5EF)), // sage
    AvatarPalette(Color(0xFF8C624C), Color(0xFFFCF4EF)), // warm terracotta
    AvatarPalette(Color(0xFF4D667D), Color(0xFFF0F4F8)), // slate blue
    AvatarPalette(Color(0xFF7D5665), Color(0xFFFAF1F4)), // muted rose
    AvatarPalette(Color(0xFF756847), Color(0xFFF9F6EE)), // olive ochre
    AvatarPalette(Color(0xFF486B6B), Color(0xFFEEF5F5)), // sea slate
    AvatarPalette(Color(0xFF625A8A), Color(0xFFF3F2FA))  // soft violet
)

object RoleAvatarStorage {
    private val bitmapCache = LruCache<String, ImageBitmap>(32)
    private val seedColorCache = LruCache<String, Color>(32)

    private fun dir(context: Context): File {
        return File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }
    }

    fun getCached(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return bitmapCache.get(path)
    }

    fun putCached(path: String, bitmap: ImageBitmap) {
        bitmapCache.put(path, bitmap)
    }

    suspend fun extractOrGetSeedColor(path: String?, fallbackKey: String): Color {
        if (!path.isNullOrBlank()) {
            seedColorCache.get(path)?.let { return it }
            val extracted = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(path)
                    if (f.exists()) {
                        BitmapFactory.decodeFile(f.absolutePath)?.let { bmp ->
                            try {
                                M3EColorEngine.extractSeedFromBitmap(bmp)
                            } finally {
                                bmp.recycle()
                            }
                        }
                    } else null
                }.getOrNull()
            }
            if (extracted != null) {
                seedColorCache.put(path, extracted)
                return extracted
            }
        }
        return M3EColorEngine.deterministicSeedForKey(fallbackKey)
    }

    suspend fun importAvatar(context: Context, uri: Uri, assistantId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: error("无法读取所选图片")
                saveSquaredAvatar(context, raw, assistantId)
            }
        }

    suspend fun importAvatarFromBytes(context: Context, bytes: ByteArray, assistantId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: error("无法解码图片数据")
                saveSquaredAvatar(context, raw, assistantId)
            }
        }

    private fun saveSquaredAvatar(context: Context, raw: Bitmap, assistantId: String): String {
        val size = min(raw.width, raw.height)
        val x = (raw.width - size) / 2
        val y = (raw.height - size) / 2
        val squared = Bitmap.createBitmap(raw, x, y, size, size)
        val scaled = Bitmap.createScaledBitmap(squared, 256, 256, true)

        val outFile = File(dir(context), "avatar_${assistantId}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)
        }
        val imageBmp = scaled.asImageBitmap()
        if (squared !== raw) squared.recycle()
        if (raw !== scaled) raw.recycle()
        // Keep scaled alive in cache
        bitmapCache.put(outFile.absolutePath, imageBmp)
        return outFile.absolutePath
    }

    fun deleteAvatar(path: String?) {
        if (path.isNullOrBlank()) return
        bitmapCache.remove(path)
        runCatching { File(path).delete() }
    }
}

/**
 * Displays a custom avatar image if [avatarPath] points to a valid local file;
 * otherwise renders an initial avatar clipped to the active M3E [M3EShapePreset]
 * (optionally morphing smoothly when [morphed] is true).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoleAvatar(
    name: String,
    size: Dp = 32.dp,
    avatarPath: String? = null,
    assistantId: String? = null,
    shapeOverride: M3EShapePreset? = null,
    morphed: Boolean = false,
    morphTarget: M3EShapePreset? = null,
    modifier: Modifier = Modifier
) {
    val defaultShape = LocalDefaultAvatarShape.current
    val overrides = LocalAssistantShapeOverrides.current
    val resolvedPreset = shapeOverride
        ?: assistantId?.let { overrides[it] }
        ?: defaultShape
    val effectiveShape: Shape = if (morphTarget != null && morphTarget != resolvedPreset) {
        rememberAnimatedMorphShape(
            start = resolvedPreset.toPolygon(),
            end = morphTarget.toPolygon(),
            morphed = morphed,
            label = "roleAvatarMorph"
        )
    } else {
        resolvedPreset.toComposeShape()
    }

    val cached = remember(avatarPath) { RoleAvatarStorage.getCached(avatarPath) }
    val imageBitmap = cached ?: produceState<ImageBitmap?>(initialValue = null, avatarPath) {
        value = if (avatarPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(avatarPath)
                    if (f.exists()) {
                        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()?.also {
                            RoleAvatarStorage.putCached(avatarPath, it)
                        }
                    } else null
                }.getOrNull()
            }
        }
    }.value

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(effectiveShape)
        )
        return
    }

    val clean = name.trim()
    val initial = remember(clean) {
        if (clean.isEmpty()) "助"
        else {
            val cp = clean.codePointAt(0)
            String(Character.toChars(cp)).uppercase()
        }
    }
    val palette = remember(clean) {
        val idx = if (clean.isEmpty()) 0 else abs(clean.hashCode()) % ROLE_AVATAR_PALETTES.size
        ROLE_AVATAR_PALETTES[idx]
    }
    val fontSize = remember(size, initial) {
        val base = size.value * 0.44f
        (if (initial.length == 1 && initial[0].code > 127) base * 0.96f else base).sp
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(effectiveShape)
            .background(palette.bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = palette.fg,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

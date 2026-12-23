package dev.onlychat.app.ui.markdown

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ru.noties.jlatexmath.JLatexMathDrawable

data class RenderedMath(
    val bitmap: ImageBitmap,
    val widthPx: Int,
    val heightPx: Int
)

private data class MathCacheKey(
    val latex: String,
    val textSizePxInt: Int,
    val colorArgb: Int,
    val isDisplay: Boolean
)

/**
 * Pure-native Android Canvas LaTeX renderer backed by JLaTeXMath (zero WebView).
 * Caches rendered [ImageBitmap]s in an in-memory [LruCache] for smooth LazyColumn scrolling.
 */
object MathRenderer {
    private const val MAX_BITMAP_WIDTH = 4096
    private const val MAX_BITMAP_HEIGHT = 2048

    private val cache = LruCache<MathCacheKey, RenderedMath>(160)

    fun render(
        latex: String,
        textSizePx: Float,
        colorArgb: Int,
        isDisplay: Boolean
    ): RenderedMath? {
        val cleaned = latex.trim()
        if (cleaned.isEmpty()) return null
        val key = MathCacheKey(
            latex = cleaned,
            textSizePxInt = textSizePx.toInt().coerceIn(10, 200),
            colorArgb = colorArgb,
            isDisplay = isDisplay
        )
        cache.get(key)?.let { return it }

        return runCatching {
            val drawable = JLatexMathDrawable.builder(cleaned)
                .textSize(textSizePx)
                .color(colorArgb)
                .align(if (isDisplay) JLatexMathDrawable.ALIGN_CENTER else JLatexMathDrawable.ALIGN_LEFT)
                .build()
            val rawW = drawable.intrinsicWidth
            val rawH = drawable.intrinsicHeight
            if (rawW <= 0 || rawH <= 0) return null

            val pad = if (isDisplay) 6 else 2
            val w = (rawW + pad * 2).coerceAtMost(MAX_BITMAP_WIDTH)
            val h = (rawH + pad * 2).coerceAtMost(MAX_BITMAP_HEIGHT)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(pad, pad, w - pad, h - pad)
            drawable.draw(canvas)

            RenderedMath(
                bitmap = bmp.asImageBitmap(),
                widthPx = w,
                heightPx = h
            ).also { cache.put(key, it) }
        }.getOrNull()
    }
}

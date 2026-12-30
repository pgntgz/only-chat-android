package dev.onlychat.app.ui.theme

import android.graphics.Bitmap
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import dev.onlychat.app.data.prefs.AppColorPreset

enum class M3EPaletteStyle(val label: String, val subtitle: String) {
    EXPRESSIVE("表现力", "跨色相撞色，对比鲜明"),
    VIBRANT("活力", "高饱和色彩"),
    FRUIT_SALAD("果盘", "双色相跳跃搭配"),
    RAINBOW("彩虹", "主副色相分离"),
    FIDELITY("原色", "贴近种子原本色相"),
    TONAL_SPOT("经典", "同色系柔和配色"),
    NEUTRAL("中性", "低饱和灰调"),
    MONOCHROME("黑白", "无彩色阶")
}

enum class UiContrastLevel(val label: String, val value: Double) {
    STANDARD("标准", 0.0),
    MEDIUM("较高", 0.5),
    HIGH("极高", 1.0)
}

data class ExpressiveSeedSwatch(
    val id: String,
    val label: String,
    val argb: Long
) {
    val color: Color get() = Color(argb)
}

object ExpressiveSeedCatalog {
    val SWATCHES = listOf(
        ExpressiveSeedSwatch("electric_iris", "电光鸢尾", 0xFF635BFF),
        ExpressiveSeedSwatch("coral_pulse", "珊瑚橘红", 0xFFFF6B4A),
        ExpressiveSeedSwatch("emerald_mint", "翡翠森林", 0xFF1F9D6E),
        ExpressiveSeedSwatch("cobalt_wave", "钴蓝海浪", 0xFF2B7CE9),
        ExpressiveSeedSwatch("berry_rose", "野莓玫瑰", 0xFFD8437F),
        ExpressiveSeedSwatch("amber_gold", "琥珀暖金", 0xFFD98A1A),
        ExpressiveSeedSwatch("sakura_plum", "暮樱紫藤", 0xFF9C5BD4),
        ExpressiveSeedSwatch("teal_lagoon", "孔雀青碧", 0xFF0E9AA7),
        ExpressiveSeedSwatch("terracotta", "赤陶暖纸", 0xFFB85D3B),
        ExpressiveSeedSwatch("lime_spark", "青柠抹茶", 0xFF689F38),
        ExpressiveSeedSwatch("crimson_ink", "朱砂绯红", 0xFFC93B4B),
        ExpressiveSeedSwatch("slate_steel", "深邃钢蓝", 0xFF456D8F)
    )

    fun seedForPreset(preset: AppColorPreset): Color = Color(preset.swatchPrimary)
}

object M3EColorEngine {

    /**
     * Generates a complete 48-slot Material 3 1.5.0 [ColorScheme] using the official
     * Material Color Utilities 2025 Expressive HCT specification.
     */
    fun buildColorScheme(
        seedColor: Color,
        isDark: Boolean,
        style: M3EPaletteStyle = M3EPaletteStyle.EXPRESSIVE,
        contrast: UiContrastLevel = UiContrastLevel.STANDARD,
        pureBlack: Boolean = false
    ): ColorScheme {
        val hct = Hct.fromInt(seedColor.toArgb())
        val spec = ColorSpec.SpecVersion.SPEC_2025
        val scheme: DynamicScheme = when (style) {
            M3EPaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.VIBRANT -> SchemeVibrant(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.RAINBOW -> SchemeRainbow(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.FIDELITY -> SchemeFidelity(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.TONAL_SPOT -> SchemeTonalSpot(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.NEUTRAL -> SchemeNeutral(hct, isDark, contrast.value, spec)
            M3EPaletteStyle.MONOCHROME -> SchemeMonochrome(hct, isDark, contrast.value, spec)
        }

        val mapped = ColorScheme(
            primary = Color(scheme.primary),
            onPrimary = Color(scheme.onPrimary),
            primaryContainer = Color(scheme.primaryContainer),
            onPrimaryContainer = Color(scheme.onPrimaryContainer),
            inversePrimary = Color(scheme.inversePrimary),
            secondary = Color(scheme.secondary),
            onSecondary = Color(scheme.onSecondary),
            secondaryContainer = Color(scheme.secondaryContainer),
            onSecondaryContainer = Color(scheme.onSecondaryContainer),
            tertiary = Color(scheme.tertiary),
            onTertiary = Color(scheme.onTertiary),
            tertiaryContainer = Color(scheme.tertiaryContainer),
            onTertiaryContainer = Color(scheme.onTertiaryContainer),
            background = Color(scheme.background),
            onBackground = Color(scheme.onBackground),
            surface = Color(scheme.surface),
            onSurface = Color(scheme.onSurface),
            surfaceVariant = Color(scheme.surfaceVariant),
            onSurfaceVariant = Color(scheme.onSurfaceVariant),
            surfaceTint = Color(scheme.surfaceTint),
            inverseSurface = Color(scheme.inverseSurface),
            inverseOnSurface = Color(scheme.inverseOnSurface),
            error = Color(scheme.error),
            onError = Color(scheme.onError),
            errorContainer = Color(scheme.errorContainer),
            onErrorContainer = Color(scheme.onErrorContainer),
            outline = Color(scheme.outline),
            outlineVariant = Color(scheme.outlineVariant),
            scrim = Color(scheme.scrim),
            surfaceBright = Color(scheme.surfaceBright),
            surfaceDim = Color(scheme.surfaceDim),
            surfaceContainer = Color(scheme.surfaceContainer),
            surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
            surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
            surfaceContainerLow = Color(scheme.surfaceContainerLow),
            surfaceContainerLowest = Color(scheme.surfaceContainerLowest),
            primaryFixed = Color(scheme.primaryFixed),
            primaryFixedDim = Color(scheme.primaryFixedDim),
            onPrimaryFixed = Color(scheme.onPrimaryFixed),
            onPrimaryFixedVariant = Color(scheme.onPrimaryFixedVariant),
            secondaryFixed = Color(scheme.secondaryFixed),
            secondaryFixedDim = Color(scheme.secondaryFixedDim),
            onSecondaryFixed = Color(scheme.onSecondaryFixed),
            onSecondaryFixedVariant = Color(scheme.onSecondaryFixedVariant),
            tertiaryFixed = Color(scheme.tertiaryFixed),
            tertiaryFixedDim = Color(scheme.tertiaryFixedDim),
            onTertiaryFixed = Color(scheme.onTertiaryFixed),
            onTertiaryFixedVariant = Color(scheme.onTertiaryFixedVariant)
        )

        return if (isDark && pureBlack) {
            mapped.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0C0C10),
                surfaceContainer = Color(0xFF14141A),
                surfaceContainerHigh = Color(0xFF1D1D24),
                surfaceContainerHighest = Color(0xFF272730)
            )
        } else {
            mapped
        }
    }

    /**
     * Extracts a vivid, expressive seed color from an assistant avatar bitmap.
     */
    fun extractSeedFromBitmap(bitmap: Bitmap): Color? {
        return runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val argb = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
            argb?.let { Color(it) }
        }.getOrNull()
    }

    /**
     * Deterministic pleasant HCT seed color for text-only assistants (no custom avatar image).
     */
    fun deterministicSeedForKey(key: String): Color {
        val clean = key.trim().ifEmpty { "default" }
        var hash = 0
        for (ch in clean) hash = (hash * 31) + ch.code
        val idx = (hash and 0x7FFFFFFF) % ExpressiveSeedCatalog.SWATCHES.size
        return ExpressiveSeedCatalog.SWATCHES[idx].color
    }
}

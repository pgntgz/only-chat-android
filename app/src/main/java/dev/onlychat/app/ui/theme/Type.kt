package dev.onlychat.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

@Immutable
data class TypographyOptions(
    val panguSpacing: Boolean = true,
    val punctuationCompression: Boolean = true,
    val codeLigatures: Boolean = true
)

val LocalCodeFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }
val LocalTypographyOptions = staticCompositionLocalOf { TypographyOptions() }

private val ZhCnLocaleList = LocaleList("zh-CN")

/**
 * Chinese-calibrated Material 3 Expressive dual-track typography scale:
 * - 15 baseline styles calibrated for calm CJK long-form reading (line-height 1.68x - 1.69x)
 * - 15 `*Emphasized` styles with stronger weight contrast and tight CJK tracking
 * - `LocaleList("zh-CN")` to lock Simplified Chinese glyph forms
 * - `LineBreak.Paragraph` for proper CJK kinsoku (避头尾) wrapping
 * - Optional OpenType `chws, halt` punctuation compression
 */
fun buildOnlyChatTypography(
    fontFamily: FontFamily = FontFamily.Default,
    options: TypographyOptions = TypographyOptions()
): Typography {
    val base = Typography()
    val punctFeatures = if (options.punctuationCompression) "chws, halt" else null
    val bodyBreak = LineBreak.Paragraph

    val displayLarge = base.displayLarge.copy(
        fontFamily = fontFamily,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val displayMedium = base.displayMedium.copy(
        fontFamily = fontFamily,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val displaySmall = base.displaySmall.copy(
        fontFamily = fontFamily,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val headlineLarge = base.headlineLarge.copy(
        fontFamily = fontFamily,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val headlineMedium = base.headlineMedium.copy(
        fontFamily = fontFamily,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val headlineSmall = base.headlineSmall.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 29.sp,
        letterSpacing = 0.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val titleSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 27.sp,
        letterSpacing = 0.1.sp,
        localeList = ZhCnLocaleList,
        lineBreak = bodyBreak,
        fontFeatureSettings = punctFeatures
    )
    val bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 23.5.sp,
        letterSpacing = 0.1.sp,
        localeList = ZhCnLocaleList,
        lineBreak = bodyBreak,
        fontFeatureSettings = punctFeatures
    )
    val bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        localeList = ZhCnLocaleList,
        lineBreak = bodyBreak,
        fontFeatureSettings = punctFeatures
    )
    val labelLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )
    val labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
        localeList = ZhCnLocaleList,
        fontFeatureSettings = punctFeatures
    )

    return Typography(
        displayLarge = displayLarge,
        displayMedium = displayMedium,
        displaySmall = displaySmall,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMedium,
        headlineSmall = headlineSmall,
        titleLarge = titleLarge,
        titleMedium = titleMedium,
        titleSmall = titleSmall,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        bodySmall = bodySmall,
        labelLarge = labelLarge,
        labelMedium = labelMedium,
        labelSmall = labelSmall,
        displayLargeEmphasized = displayLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp),
        displayMediumEmphasized = displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.15).sp),
        displaySmallEmphasized = displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp),
        headlineLargeEmphasized = headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
        headlineMediumEmphasized = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        headlineSmallEmphasized = headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        titleLargeEmphasized = titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
        titleMediumEmphasized = titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        titleSmallEmphasized = titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        bodyLargeEmphasized = bodyLarge.copy(fontWeight = FontWeight.Medium),
        bodyMediumEmphasized = bodyMedium.copy(fontWeight = FontWeight.Medium),
        bodySmallEmphasized = bodySmall.copy(fontWeight = FontWeight.Medium),
        labelLargeEmphasized = labelLarge.copy(fontWeight = FontWeight.Bold),
        labelMediumEmphasized = labelMedium.copy(fontWeight = FontWeight.Bold),
        labelSmallEmphasized = labelSmall.copy(fontWeight = FontWeight.Bold)
    )
}

val OnlyChatTypography = buildOnlyChatTypography()

val CodeTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 20.sp
)

/** Returns a code TextStyle bound to the user's selected CODE font track and ligature setting. */
@Composable
fun rememberCodeTextStyle(fontSizeSp: Float = 13f, lineHeightSp: Float = 20f): TextStyle {
    val codeFamily = LocalCodeFontFamily.current
    val options = LocalTypographyOptions.current
    return TextStyle(
        fontFamily = codeFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontFeatureSettings = if (options.codeLigatures) "calt, liga" else "calt 0, liga 0"
    )
}

/** Enables OpenType tabular numerals (`tnum`) for aligned metrics, timestamps, and table columns. */
fun TextStyle.withTabularNumerals(): TextStyle {
    val existing = fontFeatureSettings?.trim().orEmpty()
    val merged = when {
        existing.isEmpty() -> "tnum"
        existing.contains("tnum") -> existing
        else -> "$existing, tnum"
    }
    return copy(fontFeatureSettings = merged)
}

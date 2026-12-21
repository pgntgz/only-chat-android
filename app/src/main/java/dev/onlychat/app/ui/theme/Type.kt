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
 * Chinese-calibrated typography scale per `docs/TYPOGRAPHY_SPEC.md`:
 * - Body line-height 1.68x - 1.69x for comfortable CJK long-form reading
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

    return Typography(
        displayLarge = base.displayLarge.copy(
            fontFamily = fontFamily,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        displayMedium = base.displayMedium.copy(
            fontFamily = fontFamily,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        displaySmall = base.displaySmall.copy(
            fontFamily = fontFamily,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = fontFamily,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = fontFamily,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 29.sp,
            letterSpacing = 0.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 25.sp,
            letterSpacing = 0.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 27.sp,
            letterSpacing = 0.1.sp,
            localeList = ZhCnLocaleList,
            lineBreak = bodyBreak,
            fontFeatureSettings = punctFeatures
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 23.5.sp,
            letterSpacing = 0.1.sp,
            localeList = ZhCnLocaleList,
            lineBreak = bodyBreak,
            fontFeatureSettings = punctFeatures
        ),
        bodySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.5.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp,
            localeList = ZhCnLocaleList,
            lineBreak = bodyBreak,
            fontFeatureSettings = punctFeatures
        ),
        labelLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        ),
        labelSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.2.sp,
            localeList = ZhCnLocaleList,
            fontFeatureSettings = punctFeatures
        )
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

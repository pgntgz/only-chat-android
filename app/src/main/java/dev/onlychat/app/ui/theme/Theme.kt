package dev.onlychat.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.prefs.ThemeMode

private val IndigoLightColors = lightColorScheme(
    primary = Color(0xFF5250B8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E2FA),
    onPrimaryContainer = Color(0xFF151256),
    secondary = Color(0xFF5C5D72),
    secondaryContainer = Color(0xFFE2E2F5),
    onSecondaryContainer = Color(0xFF1A1B2C),
    tertiary = Color(0xFF7D4E6E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFAD8EC),
    onTertiaryContainer = Color(0xFF311027),
    background = Color(0xFFF8F8FC),
    surface = Color(0xFFF8F8FC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F2F8),
    surfaceContainer = Color(0xFFECECF4),
    surfaceContainerHigh = Color(0xFFE5E5EE),
    surfaceContainerHighest = Color(0xFFDEDEE8),
    outlineVariant = Color(0xFFC8C7D4)
)

private val IndigoDarkColors = darkColorScheme(
    primary = Color(0xFFB8B6F5),
    onPrimary = Color(0xFF25236E),
    primaryContainer = Color(0xFF39377D),
    onPrimaryContainer = Color(0xFFE3E2FA),
    secondary = Color(0xFFC4C4DA),
    secondaryContainer = Color(0xFF3A3B4E),
    onSecondaryContainer = Color(0xFFE2E2F5),
    tertiary = Color(0xFFECB5D7),
    onTertiary = Color(0xFF49223C),
    tertiaryContainer = Color(0xFF633754),
    onTertiaryContainer = Color(0xFFFAD8EC),
    background = Color(0xFF121218),
    surface = Color(0xFF121218),
    surfaceContainerLowest = Color(0xFF0D0D12),
    surfaceContainerLow = Color(0xFF181820),
    surfaceContainer = Color(0xFF1E1E27),
    surfaceContainerHigh = Color(0xFF262630),
    surfaceContainerHighest = Color(0xFF30303C),
    outlineVariant = Color(0xFF3C3C4A)
)

private val WarmPaperLightColors = lightColorScheme(
    primary = Color(0xFF8C5A32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF2DFCF),
    onPrimaryContainer = Color(0xFF341A06),
    secondary = Color(0xFF726254),
    secondaryContainer = Color(0xFFEDE2D8),
    onSecondaryContainer = Color(0xFF291D14),
    tertiary = Color(0xFF536E57),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD5EBD6),
    onTertiaryContainer = Color(0xFF112615),
    background = Color(0xFFF8F3EC),
    surface = Color(0xFFF8F3EC),
    surfaceContainerLowest = Color(0xFFFDFBF8),
    surfaceContainerLow = Color(0xFFF3ECE3),
    surfaceContainer = Color(0xFFECE4D9),
    surfaceContainerHigh = Color(0xFFE6DDD0),
    surfaceContainerHighest = Color(0xFFDFD5C7),
    onSurface = Color(0xFF231D17),
    onSurfaceVariant = Color(0xFF5D534A),
    outlineVariant = Color(0xFFCBBFB2)
)

private val WarmPaperDarkColors = darkColorScheme(
    primary = Color(0xFFD9A97F),
    onPrimary = Color(0xFF43260F),
    primaryContainer = Color(0xFF5E3B20),
    onPrimaryContainer = Color(0xFFF5E2D1),
    secondary = Color(0xFFC9B8A8),
    secondaryContainer = Color(0xFF42362C),
    onSecondaryContainer = Color(0xFFEDE2D8),
    tertiary = Color(0xFFB3D1B6),
    onTertiary = Color(0xFF253B28),
    tertiaryContainer = Color(0xFF3A543E),
    onTertiaryContainer = Color(0xFFD5EBD6),
    background = Color(0xFF171411),
    surface = Color(0xFF171411),
    surfaceContainerLowest = Color(0xFF110F0C),
    surfaceContainerLow = Color(0xFF1E1A16),
    surfaceContainer = Color(0xFF24201B),
    surfaceContainerHigh = Color(0xFF2D2822),
    surfaceContainerHighest = Color(0xFF37312A),
    onSurface = Color(0xFFEDE5DC),
    onSurfaceVariant = Color(0xFFB5AAA0),
    outlineVariant = Color(0xFF4A423A)
)

private val SlateInkLightColors = lightColorScheme(
    primary = Color(0xFF3B688E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E6F5),
    onPrimaryContainer = Color(0xFF0B253B),
    secondary = Color(0xFF546372),
    secondaryContainer = Color(0xFFDCE5EE),
    onSecondaryContainer = Color(0xFF16212C),
    tertiary = Color(0xFF6B538C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECDCFF),
    onTertiaryContainer = Color(0xFF251240),
    background = Color(0xFFF4F6F9),
    surface = Color(0xFFF4F6F9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEDF1F5),
    surfaceContainer = Color(0xFFE6ECF1),
    surfaceContainerHigh = Color(0xFFDFE6EC),
    surfaceContainerHighest = Color(0xFFD7DFE7),
    onSurface = Color(0xFF182028),
    onSurfaceVariant = Color(0xFF4B5764),
    outlineVariant = Color(0xFFBDC8D3)
)

private val SlateInkDarkColors = darkColorScheme(
    primary = Color(0xFF9AC3E6),
    onPrimary = Color(0xFF13334F),
    primaryContainer = Color(0xFF264968),
    onPrimaryContainer = Color(0xFFD6E6F5),
    secondary = Color(0xFFB6C6D6),
    secondaryContainer = Color(0xFF323E4B),
    onSecondaryContainer = Color(0xFFDCE5EE),
    tertiary = Color(0xFFD4BBF6),
    onTertiary = Color(0xFF3A2558),
    tertiaryContainer = Color(0xFF523C71),
    onTertiaryContainer = Color(0xFFECDCFF),
    background = Color(0xFF10151B),
    surface = Color(0xFF10151B),
    surfaceContainerLowest = Color(0xFF0B0F14),
    surfaceContainerLow = Color(0xFF161C24),
    surfaceContainer = Color(0xFF1C232D),
    surfaceContainerHigh = Color(0xFF242C37),
    surfaceContainerHighest = Color(0xFF2D3643),
    onSurface = Color(0xFFE2E8EF),
    onSurfaceVariant = Color(0xFFA0AEBD),
    outlineVariant = Color(0xFF3B4654)
)

private val SageLightColors = lightColorScheme(
    primary = Color(0xFF3F6E57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E9DE),
    onPrimaryContainer = Color(0xFF0D2B1D),
    secondary = Color(0xFF53635A),
    secondaryContainer = Color(0xFFDCE6E0),
    onSecondaryContainer = Color(0xFF16221B),
    tertiary = Color(0xFF8C5E3C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6DFCE),
    onTertiaryContainer = Color(0xFF331C08),
    background = Color(0xFFF3F6F4),
    surface = Color(0xFFF3F6F4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFECF1EE),
    surfaceContainer = Color(0xFFE5ECE8),
    surfaceContainerHigh = Color(0xFFDDE5E0),
    surfaceContainerHighest = Color(0xFFD5DFD9),
    onSurface = Color(0xFF18211C),
    onSurfaceVariant = Color(0xFF4B5A52),
    outlineVariant = Color(0xFFBCC8C1)
)

private val SageDarkColors = darkColorScheme(
    primary = Color(0xFF9AC9B0),
    onPrimary = Color(0xFF143A28),
    primaryContainer = Color(0xFF27503C),
    onPrimaryContainer = Color(0xFFD5E9DE),
    secondary = Color(0xFFB5C7BD),
    secondaryContainer = Color(0xFF313F37),
    onSecondaryContainer = Color(0xFFDCE6E0),
    tertiary = Color(0xFFE3B997),
    onTertiary = Color(0xFF472A12),
    tertiaryContainer = Color(0xFF624024),
    onTertiaryContainer = Color(0xFFF6DFCE),
    background = Color(0xFF111613),
    surface = Color(0xFF111613),
    surfaceContainerLowest = Color(0xFF0C100E),
    surfaceContainerLow = Color(0xFF171D1A),
    surfaceContainer = Color(0xFF1D2420),
    surfaceContainerHigh = Color(0xFF252D28),
    surfaceContainerHighest = Color(0xFF2E3832),
    onSurface = Color(0xFFE1EAE5),
    onSurfaceVariant = Color(0xFF9FB0A7),
    outlineVariant = Color(0xFF3A4640)
)

private val DuskRoseLightColors = lightColorScheme(
    primary = Color(0xFF81506E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF0DAE7),
    onPrimaryContainer = Color(0xFF311226),
    secondary = Color(0xFF6B5964),
    secondaryContainer = Color(0xFFEBDFE6),
    onSecondaryContainer = Color(0xFF251820),
    tertiary = Color(0xFF49697D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDE5F7),
    onTertiaryContainer = Color(0xFF0A2433),
    background = Color(0xFFF7F2F5),
    surface = Color(0xFFF7F2F5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2ECEF),
    surfaceContainer = Color(0xFFECE5E9),
    surfaceContainerHigh = Color(0xFFE5DDE2),
    surfaceContainerHighest = Color(0xFFDDD4DA),
    onSurface = Color(0xFF221A1F),
    onSurfaceVariant = Color(0xFF5A4C55),
    outlineVariant = Color(0xFFCBC0C7)
)

private val DuskRoseDarkColors = darkColorScheme(
    primary = Color(0xFFD6A5C2),
    onPrimary = Color(0xFF422136),
    primaryContainer = Color(0xFF5B364D),
    onPrimaryContainer = Color(0xFFF0DAE7),
    secondary = Color(0xFFCBB8C3),
    secondaryContainer = Color(0xFF3E333A),
    onSecondaryContainer = Color(0xFFEBDFE6),
    tertiary = Color(0xFFAACBE0),
    onTertiary = Color(0xFF1B3546),
    tertiaryContainer = Color(0xFF314D5F),
    onTertiaryContainer = Color(0xFFCDE5F7),
    background = Color(0xFF161215),
    surface = Color(0xFF161215),
    surfaceContainerLowest = Color(0xFF100D0F),
    surfaceContainerLow = Color(0xFF1D181C),
    surfaceContainer = Color(0xFF231E22),
    surfaceContainerHigh = Color(0xFF2C262A),
    surfaceContainerHighest = Color(0xFF362F34),
    onSurface = Color(0xFFECE3E8),
    onSurfaceVariant = Color(0xFFB3A4AD),
    outlineVariant = Color(0xFF483E44)
)

val OnlyChatShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private fun ColorScheme.withPureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C0C0F),
    surfaceContainer = Color(0xFF141418),
    surfaceContainerHigh = Color(0xFF1C1C22),
    surfaceContainerHighest = Color(0xFF25252C)
)

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

val LocalDefaultAvatarShape = staticCompositionLocalOf { M3EShapePreset.COOKIE_9 }
val LocalAssistantShapeOverrides = staticCompositionLocalOf<Map<String, M3EShapePreset>> { emptyMap() }
val LocalUiShapeStyle = staticCompositionLocalOf { UiShapeStyle.EXPRESSIVE }

@Composable
fun OnlyChatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorPreset: AppColorPreset = AppColorPreset.DYNAMIC,
    pureBlack: Boolean = false,
    paletteStyle: M3EPaletteStyle = M3EPaletteStyle.EXPRESSIVE,
    contrastLevel: UiContrastLevel = UiContrastLevel.STANDARD,
    customSeedArgb: Long = 0L,
    overrideSeedColor: Color? = null,
    defaultAvatarShape: M3EShapePreset = M3EShapePreset.COOKIE_9,
    assistantShapeOverrides: Map<String, M3EShapePreset> = emptyMap(),
    uiShapeStyle: UiShapeStyle = UiShapeStyle.EXPRESSIVE,
    expressiveMotion: Boolean = true,
    fontFamily: FontFamily = FontFamily.Default,
    codeFontFamily: FontFamily = FontFamily.Monospace,
    typographyOptions: TypographyOptions = TypographyOptions(),
    content: @Composable () -> Unit
) {
    val darkTheme = resolveDarkTheme(themeMode)
    val context = LocalContext.current

    // Resolve the effective HCT seed color:
    // 1. Optional per-screen seed override (e.g. per-assistant avatar dynamic tint)
    // 2. Explicit user-picked seed color (customSeedArgb != 0L)
    // 3. System wallpaper dynamic primary seed on Android 12+ when colorPreset == DYNAMIC
    // 4. Preset's seed color
    val dynamicSystemScheme = if (colorPreset == AppColorPreset.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val colorScheme = remember(
        darkTheme,
        colorPreset,
        pureBlack,
        paletteStyle,
        contrastLevel,
        customSeedArgb,
        overrideSeedColor,
        dynamicSystemScheme
    ) {
        val effectiveSeed: Color? = when {
            overrideSeedColor != null -> overrideSeedColor
            customSeedArgb != 0L -> Color(customSeedArgb)
            dynamicSystemScheme != null -> {
                // If user wants standard TonalSpot at Standard contrast, honor native Android dynamic scheme directly;
                // otherwise re-synthesize wallpaper seed through the chosen M3E HCT PaletteStyle (Expressive/Vibrant/etc.)!
                if (paletteStyle == M3EPaletteStyle.TONAL_SPOT && contrastLevel == UiContrastLevel.STANDARD) {
                    null
                } else {
                    dynamicSystemScheme.primary
                }
            }
            else -> ExpressiveSeedCatalog.seedForPreset(colorPreset)
        }

        if (effectiveSeed != null) {
            M3EColorEngine.buildColorScheme(
                seedColor = effectiveSeed,
                isDark = darkTheme,
                style = paletteStyle,
                contrast = contrastLevel,
                pureBlack = pureBlack
            )
        } else {
            val base = dynamicSystemScheme ?: if (darkTheme) IndigoDarkColors else IndigoLightColors
            if (darkTheme && pureBlack) base.withPureBlack() else base
        }
    }

    val typography = remember(fontFamily, typographyOptions.punctuationCompression) {
        buildOnlyChatTypography(fontFamily, typographyOptions)
    }
    val shapes = remember(uiShapeStyle) { uiShapeStyle.toMaterialShapes() }
    val motionScheme = remember(expressiveMotion) {
        if (expressiveMotion) MotionScheme.expressive() else MotionScheme.standard()
    }

    CompositionLocalProvider(
        LocalCodeFontFamily provides codeFontFamily,
        LocalTypographyOptions provides typographyOptions,
        LocalDefaultAvatarShape provides defaultAvatarShape,
        LocalAssistantShapeOverrides provides assistantShapeOverrides,
        LocalUiShapeStyle provides uiShapeStyle
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

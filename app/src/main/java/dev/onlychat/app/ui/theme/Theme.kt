package dev.onlychat.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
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

@Composable
fun OnlyChatTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorPreset: AppColorPreset = AppColorPreset.DYNAMIC,
    pureBlack: Boolean = false,
    fontFamily: FontFamily = FontFamily.Default,
    codeFontFamily: FontFamily = FontFamily.Monospace,
    typographyOptions: TypographyOptions = TypographyOptions(),
    content: @Composable () -> Unit
) {
    val darkTheme = resolveDarkTheme(themeMode)
    val context = LocalContext.current
    val baseScheme = when (colorPreset) {
        AppColorPreset.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) IndigoDarkColors else IndigoLightColors
            }
        }
        AppColorPreset.INDIGO -> if (darkTheme) IndigoDarkColors else IndigoLightColors
        AppColorPreset.WARM_PAPER -> if (darkTheme) WarmPaperDarkColors else WarmPaperLightColors
        AppColorPreset.SLATE_INK -> if (darkTheme) SlateInkDarkColors else SlateInkLightColors
        AppColorPreset.SAGE -> if (darkTheme) SageDarkColors else SageLightColors
        AppColorPreset.DUSK_ROSE -> if (darkTheme) DuskRoseDarkColors else DuskRoseLightColors
    }
    val colorScheme = if (darkTheme && pureBlack) baseScheme.withPureBlack() else baseScheme
    val typography = remember(fontFamily, typographyOptions.punctuationCompression) {
        buildOnlyChatTypography(fontFamily, typographyOptions)
    }

    CompositionLocalProvider(
        LocalCodeFontFamily provides codeFontFamily,
        LocalTypographyOptions provides typographyOptions
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = OnlyChatShapes,
            content = content
        )
    }
}

package dev.onlychat.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF1A5FD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF001B47),
    secondary = Color(0xFF535E76),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7E1F9),
    onSecondaryContainer = Color(0xFF101C30),
    background = Color(0xFFF9F9FC),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFF9F9FC),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE1E4EE),
    onSurfaceVariant = Color(0xFF454A56),
    outline = Color(0xFF757B89),
    outlineVariant = Color(0xFFC5C9D4)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFADC6FF),
    onPrimary = Color(0xFF002F73),
    primaryContainer = Color(0xFF0045A1),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFBBC6DF),
    onSecondary = Color(0xFF253046),
    secondaryContainer = Color(0xFF3B475E),
    onSecondaryContainer = Color(0xFFD7E1F9),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E5EC),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E5EC),
    surfaceVariant = Color(0xFF434854),
    onSurfaceVariant = Color(0xFFC4C8D4),
    outline = Color(0xFF8E929E),
    outlineVariant = Color(0xFF434854)
)

@Composable
fun OnlyChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = OnlyChatTypography,
        content = content
    )
}

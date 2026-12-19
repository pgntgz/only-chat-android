package dev.onlychat.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/**
 * Pure MD3 default type scale (bodyLarge 16/24, titleLarge 22 Regular, labelLarge 14 Medium).
 * Only code/wire previews use the dedicated monospace [CodeTextStyle].
 */
val OnlyChatTypography = Typography()

val CodeTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 20.sp
)

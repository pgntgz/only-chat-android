package dev.onlychat.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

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

/**
 * YouTube / Google Contacts–style circular initial avatar for roles without a custom image.
 * Deterministic color derived from role name so each role keeps a stable visual anchor.
 */
@Composable
fun RoleAvatar(
    name: String,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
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
            .clip(CircleShape)
            .background(palette.bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = palette.fg,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

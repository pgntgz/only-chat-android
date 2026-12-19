package dev.onlychat.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ProviderType

data class BrandSpec(
    val iconRes: Int,
    val tint: Color,
    val containerColor: Color
)

fun brandForModelOrProvider(
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null
): BrandSpec {
    val m = modelId.orEmpty().lowercase()
    val n = providerName.orEmpty().lowercase()

    // Prefer model vendor prefix first
    return when {
        m.contains("gemini") || m.startsWith("google/") || m.contains("gemma") -> BrandSpec(
            iconRes = R.drawable.ic_brand_google,
            tint = Color(0xFF4285F4),
            containerColor = Color(0x1F4285F4)
        )
        m.contains("claude") || m.startsWith("anthropic/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_anthropic,
            tint = Color(0xFFD97757),
            containerColor = Color(0x1FD97757)
        )
        m.startsWith("openai/") || m.startsWith("gpt-") || m.contains("/gpt-") ||
            m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") -> BrandSpec(
            iconRes = R.drawable.ic_brand_openai,
            tint = Color(0xFF10A37F),
            containerColor = Color(0x1F10A37F)
        )
        m.contains("deepseek") -> BrandSpec(
            iconRes = R.drawable.ic_brand_deepseek,
            tint = Color(0xFF4D6BFE),
            containerColor = Color(0x1F4D6BFE)
        )
        m.contains("qwen") || m.startsWith("alibaba/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_qwen,
            tint = Color(0xFF635BFF),
            containerColor = Color(0x1F635BFF)
        )
        m.contains("llama") || m.startsWith("meta") -> BrandSpec(
            iconRes = R.drawable.ic_brand_meta,
            tint = Color(0xFF0866FF),
            containerColor = Color(0x1F0866FF)
        )
        m.contains("grok") || m.startsWith("x-ai/") || m.startsWith("xai/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_xai,
            tint = Color(0xFF71717A),
            containerColor = Color(0x1F71717A)
        )
        providerType == ProviderType.OPENROUTER || n.contains("openrouter") -> BrandSpec(
            iconRes = R.drawable.ic_brand_openrouter,
            tint = Color(0xFF6366F1),
            containerColor = Color(0x1F6366F1)
        )
        providerType == ProviderType.NANOGPT || n.contains("nano") -> BrandSpec(
            iconRes = R.drawable.ic_brand_nanogpt,
            tint = Color(0xFF0EA5E9),
            containerColor = Color(0x1F0EA5E9)
        )
        providerType == ProviderType.GOOGLE_AI_STUDIO || n.contains("google") || n.contains("gemini") -> BrandSpec(
            iconRes = R.drawable.ic_brand_google,
            tint = Color(0xFF4285F4),
            containerColor = Color(0x1F4285F4)
        )
        else -> BrandSpec(
            iconRes = R.drawable.ic_dns,
            tint = Color(0xFF64748B),
            containerColor = Color(0x1A64748B)
        )
    }
}

@Composable
fun BrandBadge(
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val spec = brandForModelOrProvider(modelId, providerType, providerName)
    val iconSize = (size.value * 0.6f).dp
    Box(
        modifier = modifier
            .size(size)
            .background(spec.containerColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(spec.iconRes),
            contentDescription = null,
            tint = spec.tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

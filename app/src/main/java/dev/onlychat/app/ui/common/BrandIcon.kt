package dev.onlychat.app.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ProviderType

data class BrandSpec(
    val iconRes: Int,
    /** Null means monochrome adaptive tint (follows theme onSurface). */
    val tint: Color?
)

fun brandForModelOrProvider(
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null
): BrandSpec {
    val m = modelId.orEmpty().lowercase()
    val n = providerName.orEmpty().lowercase()

    // 1. Prefer model vendor prefix / family first
    return when {
        m.contains("gemini") || m.startsWith("google/") || m.contains("gemma") -> BrandSpec(
            iconRes = R.drawable.ic_brand_google,
            tint = Color(0xFF4285F4)
        )
        m.contains("claude") || m.startsWith("anthropic/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_anthropic,
            tint = Color(0xFFD97757)
        )
        m.startsWith("openai/") || m.startsWith("gpt-") || m.contains("/gpt-") ||
            m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") ||
            m.contains("/o1") || m.contains("/o3") || m.contains("/o4") ||
            m.contains("chatgpt") -> BrandSpec(
            iconRes = R.drawable.ic_brand_openai,
            tint = null
        )
        m.contains("deepseek") -> BrandSpec(
            iconRes = R.drawable.ic_brand_deepseek,
            tint = Color(0xFF4D6BFE)
        )
        m.contains("qwen") || m.contains("qwq") || m.startsWith("alibaba/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_qwen,
            tint = Color(0xFF635BFF)
        )
        m.contains("llama") || m.startsWith("meta") -> BrandSpec(
            iconRes = R.drawable.ic_brand_meta,
            tint = Color(0xFF0866FF)
        )
        m.contains("grok") || m.startsWith("x-ai/") || m.startsWith("xai/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_xai,
            tint = null
        )
        m.contains("mistral") || m.contains("mixtral") || m.contains("codestral") || m.contains("pixtral") -> BrandSpec(
            iconRes = R.drawable.ic_brand_mistral,
            tint = Color(0xFFFA520F)
        )
        m.contains("kimi") || m.contains("moonshot") -> BrandSpec(
            iconRes = R.drawable.ic_brand_moonshot,
            tint = null
        )
        m.contains("glm") || m.contains("zhipu") || m.contains("chatglm") -> BrandSpec(
            iconRes = R.drawable.ic_brand_zhipu,
            tint = Color(0xFF3859FF)
        )
        m.contains("sonar") || m.contains("perplexity") -> BrandSpec(
            iconRes = R.drawable.ic_brand_perplexity,
            tint = Color(0xFF20808D)
        )
        m.contains("command") || m.contains("cohere") -> BrandSpec(
            iconRes = R.drawable.ic_brand_cohere,
            tint = Color(0xFF4CA98F)
        )
        m.contains("doubao") || m.contains("bytedance") -> BrandSpec(
            iconRes = R.drawable.ic_brand_doubao,
            tint = Color(0xFF3370FF)
        )
        m.contains("minimax") || m.contains("abab") -> BrandSpec(
            iconRes = R.drawable.ic_brand_minimax,
            tint = Color(0xFFF23F5D)
        )
        m.startsWith("yi-") || m.contains("/yi-") || m.contains("01-ai") -> BrandSpec(
            iconRes = R.drawable.ic_brand_yi,
            tint = null
        )
        m.contains("step-") || m.contains("stepfun") -> BrandSpec(
            iconRes = R.drawable.ic_brand_stepfun,
            tint = Color(0xFF1677FF)
        )
        m.contains("nemotron") || m.startsWith("nvidia/") -> BrandSpec(
            iconRes = R.drawable.ic_brand_nvidia,
            tint = Color(0xFF76B900)
        )

        // 2. Fallback to provider type / provider name
        providerType == ProviderType.OPENROUTER || n.contains("openrouter") -> BrandSpec(
            iconRes = R.drawable.ic_brand_openrouter,
            tint = null
        )
        providerType == ProviderType.NANOGPT || n.contains("nano") -> BrandSpec(
            iconRes = R.drawable.ic_brand_nanogpt,
            tint = Color(0xFF0EA5E9)
        )
        providerType == ProviderType.GOOGLE_AI_STUDIO || n.contains("google") || n.contains("gemini") -> BrandSpec(
            iconRes = R.drawable.ic_brand_google,
            tint = Color(0xFF4285F4)
        )
        n.contains("openai") -> BrandSpec(
            iconRes = R.drawable.ic_brand_openai,
            tint = null
        )
        n.contains("anthropic") || n.contains("claude") -> BrandSpec(
            iconRes = R.drawable.ic_brand_anthropic,
            tint = Color(0xFFD97757)
        )
        n.contains("deepseek") -> BrandSpec(
            iconRes = R.drawable.ic_brand_deepseek,
            tint = Color(0xFF4D6BFE)
        )
        n.contains("silicon") || n.contains("硅基") -> BrandSpec(
            iconRes = R.drawable.ic_brand_siliconflow,
            tint = Color(0xFF7C3AED)
        )
        n.contains("groq") -> BrandSpec(
            iconRes = R.drawable.ic_brand_groq,
            tint = Color(0xFFF55036)
        )
        n.contains("together") -> BrandSpec(
            iconRes = R.drawable.ic_brand_together,
            tint = Color(0xFF0F6FFF)
        )
        n.contains("fireworks") -> BrandSpec(
            iconRes = R.drawable.ic_brand_fireworks,
            tint = Color(0xFF6720FF)
        )
        n.contains("perplexity") -> BrandSpec(
            iconRes = R.drawable.ic_brand_perplexity,
            tint = Color(0xFF20808D)
        )
        n.contains("mistral") -> BrandSpec(
            iconRes = R.drawable.ic_brand_mistral,
            tint = Color(0xFFFA520F)
        )
        n.contains("moonshot") || n.contains("kimi") || n.contains("月之暗面") -> BrandSpec(
            iconRes = R.drawable.ic_brand_moonshot,
            tint = null
        )
        n.contains("zhipu") || n.contains("智谱") || n.contains("bigmodel") -> BrandSpec(
            iconRes = R.drawable.ic_brand_zhipu,
            tint = Color(0xFF3859FF)
        )
        n.contains("qwen") || n.contains("dashscope") || n.contains("阿里") || n.contains("通义") -> BrandSpec(
            iconRes = R.drawable.ic_brand_qwen,
            tint = Color(0xFF635BFF)
        )
        n.contains("xai") || n.contains("x.ai") || n.contains("grok") -> BrandSpec(
            iconRes = R.drawable.ic_brand_xai,
            tint = null
        )
        n.contains("ollama") || n.contains("lm studio") || n.contains("llama.cpp") -> BrandSpec(
            iconRes = R.drawable.ic_brand_ollama,
            tint = null
        )
        n.contains("venice") -> BrandSpec(
            iconRes = R.drawable.ic_shield_alert,
            tint = Color(0xFFDD4B39)
        )
        n.contains("chutes") || n.contains("featherless") || n.contains("cerebras") ||
            n.contains("deepinfra") || n.contains("nebius") || n.contains("requesty") -> BrandSpec(
            iconRes = R.drawable.ic_route,
            tint = Color(0xFF6366F1)
        )
        n.contains("nvidia") -> BrandSpec(
            iconRes = R.drawable.ic_brand_nvidia,
            tint = Color(0xFF76B900)
        )
        n.contains("cohere") -> BrandSpec(
            iconRes = R.drawable.ic_brand_cohere,
            tint = Color(0xFF4CA98F)
        )
        n.contains("doubao") || n.contains("火山") || n.contains("volc") || n.contains("豆包") -> BrandSpec(
            iconRes = R.drawable.ic_brand_doubao,
            tint = Color(0xFF3370FF)
        )
        n.contains("minimax") -> BrandSpec(
            iconRes = R.drawable.ic_brand_minimax,
            tint = Color(0xFFF23F5D)
        )
        n.contains("stepfun") || n.contains("阶跃") -> BrandSpec(
            iconRes = R.drawable.ic_brand_stepfun,
            tint = Color(0xFF1677FF)
        )
        n.contains("hugging") -> BrandSpec(
            iconRes = R.drawable.ic_brand_huggingface,
            tint = Color(0xFFFFD21E)
        )
        n.contains("cloudflare") -> BrandSpec(
            iconRes = R.drawable.ic_brand_cloudflare,
            tint = Color(0xFFF38020)
        )
        n.contains("azure") -> BrandSpec(
            iconRes = R.drawable.ic_brand_azure,
            tint = Color(0xFF0078D4)
        )
        n.contains("bedrock") || n.contains("aws") -> BrandSpec(
            iconRes = R.drawable.ic_brand_bedrock,
            tint = Color(0xFFFF9900)
        )
        n.contains("vertex") -> BrandSpec(
            iconRes = R.drawable.ic_brand_vertexai,
            tint = Color(0xFF4285F4)
        )
        n.contains("github") -> BrandSpec(
            iconRes = R.drawable.ic_brand_github,
            tint = null
        )
        n.contains("meta") -> BrandSpec(
            iconRes = R.drawable.ic_brand_meta,
            tint = Color(0xFF0866FF)
        )
        else -> BrandSpec(
            iconRes = R.drawable.ic_dns,
            tint = null
        )
    }
}

/**
 * Clean, background-free vendor/model brand icon.
 * No ugly circle container — renders the authentic brand glyph directly.
 */
@Composable
fun BrandBadge(
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val spec = remember(modelId, providerType, providerName) {
        brandForModelOrProvider(modelId, providerType, providerName)
    }
    Icon(
        painter = painterResource(spec.iconRes),
        contentDescription = null,
        tint = spec.tint ?: MaterialTheme.colorScheme.onSurface,
        modifier = modifier.size(size)
    )
}

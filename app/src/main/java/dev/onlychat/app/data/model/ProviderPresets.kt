package dev.onlychat.app.data.model

enum class ProviderPresetCategory(val label: String) {
    AGGREGATOR("聚合路由（原生策略）"),
    OFFICIAL("海外官方直连"),
    RELAY_AND_FAST("隐私 / 小众中转与高速推理"),
    LOCAL("本地自托管"),
    CUSTOM("自定义")
}

data class ProviderPreset(
    val id: String,
    val name: String,
    val type: ProviderType,
    val baseUrl: String,
    val category: ProviderPresetCategory,
    val tag: String
)

/**
 * Curated quick-add provider presets focused on privacy-respecting international providers,
 * niche/ZDR relays, and local self-hosted backends.
 */
object ProviderPresetCatalog {
    val ALL: List<ProviderPreset> = listOf(
        // 1. Native-policy aggregators & Google AI Studio
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            type = ProviderType.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            category = ProviderPresetCategory.AGGREGATOR,
            tag = "聚合路由 · :floor / ZDR / 提供商定向"
        ),
        ProviderPreset(
            id = "nanogpt",
            name = "NanoGPT",
            type = ProviderType.NANOGPT,
            baseUrl = "https://api.nano-gpt.com/api/v1",
            category = ProviderPresetCategory.AGGREGATOR,
            tag = "隐私友好 · 按次计费 · 丰富无审查开源模型"
        ),
        ProviderPreset(
            id = "google_ai_studio",
            name = "Google AI Studio",
            type = ProviderType.GOOGLE_AI_STUDIO,
            baseUrl = "https://generativelanguage.googleapis.com",
            category = ProviderPresetCategory.AGGREGATOR,
            tag = "Gemini 原生 REST · thinkingConfig / 搜索"
        ),

        // 2. Overseas official APIs (OpenAI-compatible)
        ProviderPreset(
            id = "openai",
            name = "OpenAI",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.openai.com/v1",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "OpenAI 官方端点"
        ),
        ProviderPreset(
            id = "xai",
            name = "xAI (Grok)",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.x.ai/v1",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "Grok 官方 API"
        ),
        ProviderPreset(
            id = "mistral",
            name = "Mistral",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.mistral.ai/v1",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "欧洲官方端点 · Mistral / Codestral"
        ),
        ProviderPreset(
            id = "perplexity",
            name = "Perplexity",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.perplexity.ai",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "Sonar 原生实时联网搜索"
        ),
        ProviderPreset(
            id = "cohere",
            name = "Cohere",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.cohere.ai/compatibility/v1",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "Command 系列兼容端点"
        ),
        ProviderPreset(
            id = "anthropic_compat",
            name = "Anthropic (兼容端点)",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.anthropic.com/v1",
            category = ProviderPresetCategory.OFFICIAL,
            tag = "Claude 官方 OpenAI 兼容层"
        ),

        // 3. Privacy / ZDR / Niche relays & fast inference
        ProviderPreset(
            id = "venice",
            name = "Venice AI",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.venice.ai/api/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "零日志隐私 · 无审查开源模型"
        ),
        ProviderPreset(
            id = "chutes",
            name = "Chutes.ai",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://llm.chutes.ai/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "去中心化算力 · 高性价比开源模型"
        ),
        ProviderPreset(
            id = "featherless",
            name = "Featherless.ai",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.featherless.ai/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "海量开源与 RP 模型无审查推理"
        ),
        ProviderPreset(
            id = "groq",
            name = "Groq",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.groq.com/openai/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "超低延迟 LPU 推理"
        ),
        ProviderPreset(
            id = "cerebras",
            name = "Cerebras",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.cerebras.ai/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "极速晶圆级推理引擎"
        ),
        ProviderPreset(
            id = "together",
            name = "Together AI",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.together.xyz/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "主流开源模型托管平台"
        ),
        ProviderPreset(
            id = "fireworks",
            name = "Fireworks AI",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.fireworks.ai/inference/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "高速开源模型推理"
        ),
        ProviderPreset(
            id = "deepinfra",
            name = "DeepInfra",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.deepinfra.com/v1/openai",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "高性价比开源模型推理"
        ),
        ProviderPreset(
            id = "nebius",
            name = "Nebius AI Studio",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.studio.nebius.com/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "欧洲隐私合规 GPU 推理"
        ),
        ProviderPreset(
            id = "requesty",
            name = "Requesty",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://router.requesty.ai/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "多厂商统一路由中转"
        ),
        ProviderPreset(
            id = "huggingface",
            name = "Hugging Face Router",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://router.huggingface.co/v1",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "HF Inference Providers 聚合"
        ),
        ProviderPreset(
            id = "github_models",
            name = "GitHub Models",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://models.inference.ai.azure.com",
            category = ProviderPresetCategory.RELAY_AND_FAST,
            tag = "GitHub Token 免费开发者额度"
        ),

        // 4. Local self-hosted
        ProviderPreset(
            id = "ollama",
            name = "Ollama",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "http://127.0.0.1:11434/v1",
            category = ProviderPresetCategory.LOCAL,
            tag = "本地自托管 · 完全离线隐私"
        ),
        ProviderPreset(
            id = "lmstudio",
            name = "LM Studio / llama.cpp",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "http://127.0.0.1:1234/v1",
            category = ProviderPresetCategory.LOCAL,
            tag = "本地 OpenAI 兼容服务器"
        ),

        // 5. Custom
        ProviderPreset(
            id = "custom",
            name = "自定义服务商",
            type = ProviderType.OPENAI_COMPAT,
            baseUrl = "https://api.openai.com/v1",
            category = ProviderPresetCategory.CUSTOM,
            tag = "自由填写任意兼容 Base URL"
        )
    )
}

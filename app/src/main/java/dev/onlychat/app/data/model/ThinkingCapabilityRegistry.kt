package dev.onlychat.app.data.model

import java.util.concurrent.ConcurrentHashMap

sealed interface MinThinkingSpec {
    data class GeminiBudget(val budget: Int) : MinThinkingSpec
    data class GeminiLevel(val level: String) : MinThinkingSpec
    data class OpenRouterEffort(val effort: String) : MinThinkingSpec
    data class NanoGptEffort(val effort: String) : MinThinkingSpec
    /** Omit thinking/reasoning parameter entirely when provider rejects all explicit levels. */
    data object Omit : MinThinkingSpec

    fun shortLabel(): String = when (this) {
        is GeminiBudget -> if (budget == 0) "关闭 (budget=0)" else "最低 (budget=$budget)"
        is GeminiLevel -> "level=$level"
        is OpenRouterEffort -> if (effort == "none") "关闭 (none)" else "effort=$effort"
        is NanoGptEffort -> if (effort == "none") "关闭 (none)" else "effort=$effort"
        Omit -> "默认（省略参数）"
    }
}

/**
 * Resolves the lowest safe thinking/reasoning setting for 2026 models AND provides
 * an ordered auto-fallback chain (off -> minimal -> low -> omit) when upstream APIs
 * reject a level with HTTP 400/422.
 */
object ThinkingCapabilityRegistry {

    private val learnedSpecs = ConcurrentHashMap<String, MinThinkingSpec>()

    private fun cacheKey(providerType: ProviderType, baseModelId: String): String {
        return "${providerType.name}:${baseModelId.trim().lowercase()}"
    }

    fun recordWorkingSpec(providerType: ProviderType, baseModelId: String, spec: MinThinkingSpec) {
        learnedSpecs[cacheKey(providerType, baseModelId)] = spec
    }

    fun clearLearnedCache() {
        learnedSpecs.clear()
    }

    fun resolveMinThinking(providerType: ProviderType, baseModelId: String): MinThinkingSpec {
        return fallbackChain(providerType, baseModelId).first()
    }

    /**
     * Ordered list of thinking specs to try when `autoMinThinking` is enabled.
     * - Known models that strictly require `low` (e.g. Gemini 4, Gemini 3/3.1 Pro, o1/o3/o4)
     *   start directly at `low` so we never waste a 400 round-trip sending `minimal` or `none`.
     * - All other models follow the strict cascade: off/none -> minimal -> low -> omit.
     * - If a previous call already discovered a working level for this (provider, model),
     *   start from that working level and keep any safer fallbacks after it.
     */
    fun fallbackChain(providerType: ProviderType, baseModelId: String): List<MinThinkingSpec> {
        val id = baseModelId.trim().lowercase()
        val baseChain = when (providerType) {
            ProviderType.GOOGLE_AI_STUDIO -> geminiChain(id)
            ProviderType.OPENROUTER -> openRouterChain(id)
            ProviderType.NANOGPT -> nanoGptChain(id)
            ProviderType.OPENAI_COMPAT -> openAiCompatChain(id)
        }
        val learned = learnedSpecs[cacheKey(providerType, id)] ?: return baseChain
        val idx = baseChain.indexOf(learned)
        return if (idx >= 0) baseChain.subList(idx, baseChain.size) else listOf(learned) + baseChain
    }

    private fun isGeminiLowMinimumModel(id: String): Boolean {
        return id.contains("gemini-4") ||
            id.contains("carbon") ||
            id.contains("neon") ||
            id.contains("hydrogen") ||
            id.contains("argon") ||
            id.contains("gemini-3.8") ||
            (id.contains("gemini-3") && id.contains("pro"))
    }

    private fun isGeminiMinimalSupportedFlash(id: String): Boolean {
        if (isGeminiLowMinimumModel(id)) return false
        return id.contains("flash-lite") ||
            id.contains("helium") ||
            (id.contains("gemini-3") && id.contains("flash"))
    }

    private fun isAlwaysThinkingLowModel(id: String): Boolean {
        return isGeminiLowMinimumModel(id) ||
            id.contains("gemini-2.5-pro") ||
            id.startsWith("openai/o1") || id.startsWith("o1-") || id == "o1" ||
            id.startsWith("openai/o3") || id.startsWith("o3-") || id == "o3" ||
            id.startsWith("openai/o4") || id.startsWith("o4-") || id == "o4"
    }

    private fun geminiChain(id: String): List<MinThinkingSpec> = when {
        id.contains("gemini-2.5-pro") -> listOf(
            MinThinkingSpec.GeminiBudget(128),
            MinThinkingSpec.Omit
        )
        id.contains("gemini-2.5-flash") -> listOf(
            MinThinkingSpec.GeminiBudget(0),
            MinThinkingSpec.GeminiBudget(128),
            MinThinkingSpec.Omit
        )
        isGeminiLowMinimumModel(id) -> listOf(
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
        isGeminiMinimalSupportedFlash(id) -> listOf(
            MinThinkingSpec.GeminiLevel("minimal"),
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
        // Unknown Google model: try low directly instead of risking 400 on minimal
        else -> listOf(
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun openRouterChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) -> listOf(
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        id.contains("deepseek-r1") || id.contains("qwq") || id.contains("grok-3-mini") -> listOf(
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.OpenRouterEffort("none"),
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun nanoGptChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) ||
            id.contains("deepseek-r1") || id.contains("qwq") || id.contains("grok-3-mini") -> listOf(
            MinThinkingSpec.NanoGptEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.NanoGptEffort("none"),
            MinThinkingSpec.NanoGptEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun openAiCompatChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) -> listOf(
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.OpenRouterEffort("none"),
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    /**
     * Heuristic check for whether an HTTP 400/422 error was caused by an unsupported
     * thinking/reasoning parameter level, warranting an automatic retry with the next
     * fallback spec in [fallbackChain].
     */
    fun isThinkingParamError(statusCode: Int?, errorMessage: String?): Boolean {
        if (statusCode != null && statusCode != 400 && statusCode != 422) return false
        val msg = errorMessage.orEmpty().lowercase()
        if (msg.isBlank()) return false
        return msg.contains("thinking") ||
            msg.contains("reasoning") ||
            msg.contains("effort") ||
            msg.contains("budget") ||
            msg.contains("minimal") ||
            msg.contains("invalid_argument") ||
            msg.contains("unsupported value") ||
            msg.contains("not supported")
    }

    fun describeMinThinking(providerType: ProviderType, baseModelId: String): String {
        val chain = fallbackChain(providerType, baseModelId)
        val first = chain.first()
        val cascade = chain.joinToString(" → ") { it.shortLabel() }
        return "首选 ${first.shortLabel()}（自动降级链：$cascade）"
    }
}

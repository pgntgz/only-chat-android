package dev.onlychat.app.data.model

sealed interface MinThinkingSpec {
    data class GeminiBudget(val budget: Int) : MinThinkingSpec
    data class GeminiLevel(val level: String) : MinThinkingSpec
    data class OpenRouterEffort(val effort: String) : MinThinkingSpec
    data class NanoGptEffort(val effort: String) : MinThinkingSpec
}

/**
 * Resolves the lowest safe thinking/reasoning setting for popular models (2026 lineup).
 * Models that can disable thinking receive `none` / `budget=0`; models that reject disable
 * receive their lowest supported level (`minimal`, `low`, or `budget=128`) to avoid HTTP 400.
 */
object ThinkingCapabilityRegistry {

    fun resolveMinThinking(providerType: ProviderType, baseModelId: String): MinThinkingSpec {
        val id = baseModelId.trim().lowercase()
        return when (providerType) {
            ProviderType.GOOGLE_AI_STUDIO -> resolveGeminiMin(id)
            ProviderType.OPENROUTER -> resolveOpenRouterMin(id)
            ProviderType.NANOGPT -> resolveNanoGptMin(id)
            ProviderType.OPENAI_COMPAT -> MinThinkingSpec.OpenRouterEffort("none")
        }
    }

    private fun resolveGeminiMin(id: String): MinThinkingSpec = when {
        id.contains("gemini-2.5-pro") -> MinThinkingSpec.GeminiBudget(128)
        id.contains("gemini-2.5-flash") -> MinThinkingSpec.GeminiBudget(0)
        id.contains("gemini-3") && id.contains("flash") -> MinThinkingSpec.GeminiLevel("minimal")
        id.contains("gemini-3") && id.contains("pro") -> MinThinkingSpec.GeminiLevel("low")
        id.contains("gemini-4") || id.contains("helium") || id.contains("carbon") ||
            id.contains("neon") || id.contains("argon") -> MinThinkingSpec.GeminiLevel("low")
        id.contains("flash-lite") -> MinThinkingSpec.GeminiLevel("minimal")
        else -> MinThinkingSpec.GeminiLevel("low")
    }

    private fun isAlwaysThinkingModel(id: String): Boolean {
        return id.startsWith("openai/o1") || id.startsWith("o1") ||
            id.startsWith("openai/o3") || id.startsWith("o3") ||
            id.startsWith("openai/o4") || id.startsWith("o4") ||
            id.contains("gemini-2.5-pro") ||
            (id.contains("gemini-3") && id.contains("pro")) ||
            id.contains("gemini-4") || id.contains("helium") ||
            id.contains("carbon") || id.contains("neon") || id.contains("argon")
    }

    private fun isMinimalThinkingOnlyModel(id: String): Boolean {
        return id.contains("deepseek-r1") || id.contains("qwq") || id.contains("grok-3-mini")
    }

    private fun resolveOpenRouterMin(id: String): MinThinkingSpec = when {
        isAlwaysThinkingModel(id) -> MinThinkingSpec.OpenRouterEffort("low")
        isMinimalThinkingOnlyModel(id) -> MinThinkingSpec.OpenRouterEffort("minimal")
        else -> MinThinkingSpec.OpenRouterEffort("none")
    }

    private fun resolveNanoGptMin(id: String): MinThinkingSpec = when {
        isAlwaysThinkingModel(id) || isMinimalThinkingOnlyModel(id) -> MinThinkingSpec.NanoGptEffort("low")
        else -> MinThinkingSpec.NanoGptEffort("none")
    }

    fun describeMinThinking(providerType: ProviderType, baseModelId: String): String {
        return when (val spec = resolveMinThinking(providerType, baseModelId)) {
            is MinThinkingSpec.GeminiBudget ->
                if (spec.budget == 0) "将发送 thinkingBudget = 0（关闭思考）" else "将发送 thinkingBudget = ${spec.budget}（最低预算）"
            is MinThinkingSpec.GeminiLevel -> "将发送 thinkingLevel = ${spec.level}"
            is MinThinkingSpec.OpenRouterEffort -> "将发送 reasoning.effort = ${spec.effort}"
            is MinThinkingSpec.NanoGptEffort -> "将发送 :reasoning-effort/${spec.effort}"
        }
    }
}

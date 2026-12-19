package dev.onlychat.app

import dev.onlychat.app.data.model.MinThinkingSpec
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class ThinkingCapabilityRegistryTest {

    @Test
    fun gemini_resolvesLowestSafeSetting() {
        assertEquals(
            MinThinkingSpec.GeminiBudget(0),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-2.5-flash")
        )
        assertEquals(
            MinThinkingSpec.GeminiBudget(128),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-2.5-pro")
        )
        assertEquals(
            MinThinkingSpec.GeminiLevel("minimal"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-3.6-flash")
        )
        assertEquals(
            MinThinkingSpec.GeminiLevel("low"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-3.1-pro-preview")
        )
        assertEquals(
            MinThinkingSpec.GeminiLevel("low"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-4-carbon")
        )
    }

    @Test
    fun openRouterAndNanoGpt_resolveLowestSafeEffort() {
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "anthropic/claude-opus-5.5")
        )
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "openai/gpt-6.3-astra")
        )
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("low"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "openai/o3")
        )
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("minimal"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "deepseek/deepseek-r1")
        )
        assertEquals(
            MinThinkingSpec.NanoGptEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.NANOGPT, "deepseek/deepseek-v4.1-flash-1214")
        )
        assertEquals(
            MinThinkingSpec.NanoGptEffort("low"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.NANOGPT, "google/gemini-4-neon")
        )
    }
}

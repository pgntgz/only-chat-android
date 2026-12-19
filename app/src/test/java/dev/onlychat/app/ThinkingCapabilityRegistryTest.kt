package dev.onlychat.app

import dev.onlychat.app.data.model.MinThinkingSpec
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ThinkingCapabilityRegistryTest {

    @Before
    fun resetCache() {
        ThinkingCapabilityRegistry.clearLearnedCache()
    }

    @Test
    fun gemini_resolvesLowestSafeSetting_neverSendsMinimalToLowMinModels() {
        assertEquals(
            MinThinkingSpec.GeminiBudget(0),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-2.5-flash")
        )
        assertEquals(
            MinThinkingSpec.GeminiBudget(128),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, "gemini-2.5-pro")
        )
        assertEquals(
            listOf(MinThinkingSpec.GeminiLevel("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.GOOGLE_AI_STUDIO, "gemini-3.1-pro-preview")
        )
        assertEquals(
            listOf(MinThinkingSpec.GeminiLevel("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.GOOGLE_AI_STUDIO, "gemini-4-carbon")
        )
        assertEquals(
            listOf(MinThinkingSpec.GeminiLevel("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.GOOGLE_AI_STUDIO, "gemini-4-hydrogen")
        )
        assertEquals(
            listOf(MinThinkingSpec.GeminiLevel("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.GOOGLE_AI_STUDIO, "gemini-3.8-flash")
        )
        assertEquals(
            listOf(MinThinkingSpec.GeminiLevel("minimal"), MinThinkingSpec.GeminiLevel("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.GOOGLE_AI_STUDIO, "gemini-3.6-flash")
        )
    }

    @Test
    fun openRouterAndNanoGpt_cascadeFromOffToMinimalToLow() {
        assertEquals(
            listOf(
                MinThinkingSpec.OpenRouterEffort("none"),
                MinThinkingSpec.OpenRouterEffort("minimal"),
                MinThinkingSpec.OpenRouterEffort("low"),
                MinThinkingSpec.Omit
            ),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "anthropic/claude-opus-5.5")
        )
        assertEquals(
            listOf(MinThinkingSpec.OpenRouterEffort("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "openai/o3")
        )
        assertEquals(
            listOf(MinThinkingSpec.OpenRouterEffort("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "google/gemini-4-neon")
        )
        assertEquals(
            listOf(
                MinThinkingSpec.NanoGptEffort("none"),
                MinThinkingSpec.NanoGptEffort("low"),
                MinThinkingSpec.Omit
            ),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.NANOGPT, "deepseek/deepseek-v4.1-flash-1214")
        )
    }

    @Test
    fun learnedWorkingSpec_startsFromRememberedLevel() {
        ThinkingCapabilityRegistry.recordWorkingSpec(
            ProviderType.OPENROUTER,
            "some/new-model",
            MinThinkingSpec.OpenRouterEffort("low")
        )
        assertEquals(
            listOf(MinThinkingSpec.OpenRouterEffort("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "some/new-model")
        )
    }

    @Test
    fun isThinkingParamError_matches400ThinkingErrorsOnly() {
        assertTrue(ThinkingCapabilityRegistry.isThinkingParamError(400, "INVALID_ARGUMENT: thinkingLevel minimal is not supported"))
        assertTrue(ThinkingCapabilityRegistry.isThinkingParamError(422, "reasoning.effort unsupported value"))
        assertFalse(ThinkingCapabilityRegistry.isThinkingParamError(401, "Invalid API key"))
        assertFalse(ThinkingCapabilityRegistry.isThinkingParamError(429, "Rate limit exceeded"))
        assertFalse(ThinkingCapabilityRegistry.isThinkingParamError(500, "Internal error"))
    }
}

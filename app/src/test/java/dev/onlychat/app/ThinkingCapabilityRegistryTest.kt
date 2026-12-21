package dev.onlychat.app

import dev.onlychat.app.data.model.MinThinkingSpec
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCacheStore
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ThinkingCapabilityRegistryTest {

    private class InMemoryStore : ThinkingCacheStore {
        var value: String = ""
        override fun load(): String = value
        override fun save(json: String) {
            value = json
        }
    }

    @Before
    fun resetCache() {
        ThinkingCapabilityRegistry.detachStoreForTest()
        ThinkingCapabilityRegistry.clearLearnedCache()
    }

    @After
    fun tearDown() {
        ThinkingCapabilityRegistry.detachStoreForTest()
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
    fun learnedWorkingSpec_isolatesByProviderIdAndPersistsAcrossReload() {
        val store = InMemoryStore()
        var now = 1_000_000L
        ThinkingCapabilityRegistry.clock = { now }
        ThinkingCapabilityRegistry.attachStore(store)

        ThinkingCapabilityRegistry.recordWorkingSpec(
            providerType = ProviderType.OPENROUTER,
            baseModelId = "some/new-model",
            spec = MinThinkingSpec.OpenRouterEffort("low"),
            providerId = "prov-a"
        )

        // Different providerId with same model must NOT share learned override
        assertEquals(
            listOf(
                MinThinkingSpec.OpenRouterEffort("none"),
                MinThinkingSpec.OpenRouterEffort("minimal"),
                MinThinkingSpec.OpenRouterEffort("low"),
                MinThinkingSpec.Omit
            ),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "some/new-model", providerId = "prov-b")
        )

        // Reload from persisted store
        ThinkingCapabilityRegistry.attachStore(store)
        assertEquals(
            listOf(MinThinkingSpec.OpenRouterEffort("low"), MinThinkingSpec.Omit),
            ThinkingCapabilityRegistry.fallbackChain(ProviderType.OPENROUTER, "some/new-model", providerId = "prov-a")
        )
    }

    @Test
    fun learnedWorkingSpec_expiresAfter14DaysAndSupportsTargetedInvalidation() {
        val store = InMemoryStore()
        var now = 1_000_000L
        ThinkingCapabilityRegistry.clock = { now }
        ThinkingCapabilityRegistry.attachStore(store)

        ThinkingCapabilityRegistry.recordWorkingSpec(
            ProviderType.OPENROUTER,
            "model-1",
            MinThinkingSpec.OpenRouterEffort("low"),
            providerId = "prov-1"
        )
        ThinkingCapabilityRegistry.recordWorkingSpec(
            ProviderType.OPENROUTER,
            "model-2",
            MinThinkingSpec.OpenRouterEffort("minimal"),
            providerId = "prov-1"
        )

        // Targeted model invalidation removes only model-1
        ThinkingCapabilityRegistry.invalidateForModel("prov-1", "model-1")
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "model-1", providerId = "prov-1")
        )
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("minimal"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "model-2", providerId = "prov-1")
        )

        // Advance past 14-day TTL -> model-2 auto-expires
        now += ThinkingCapabilityRegistry.TTL_MS + 1L
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "model-2", providerId = "prov-1")
        )

        // Provider-wide invalidation clears all models under that provider
        ThinkingCapabilityRegistry.recordWorkingSpec(
            ProviderType.OPENROUTER,
            "model-3",
            MinThinkingSpec.OpenRouterEffort("low"),
            providerId = "prov-x"
        )
        ThinkingCapabilityRegistry.recordWorkingSpec(
            ProviderType.OPENROUTER,
            "model-3",
            MinThinkingSpec.OpenRouterEffort("low"),
            providerId = "prov-y"
        )
        ThinkingCapabilityRegistry.invalidateForProvider("prov-x")
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("none"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "model-3", providerId = "prov-x")
        )
        assertEquals(
            MinThinkingSpec.OpenRouterEffort("low"),
            ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, "model-3", providerId = "prov-y")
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

package dev.onlychat.app

import dev.onlychat.app.api.ChatTurn
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.GeminiPolicy
import dev.onlychat.app.data.model.GeminiSafetyPreset
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.NanoGptEndpointMode
import dev.onlychat.app.data.model.NanoGptPolicy
import dev.onlychat.app.data.model.NanoGptRoutingSuffix
import dev.onlychat.app.data.model.NanoGptThinkingMode
import dev.onlychat.app.data.model.OpenRouterDataCollection
import dev.onlychat.app.data.model.OpenRouterPolicy
import dev.onlychat.app.data.model.OpenRouterSort
import dev.onlychat.app.data.model.OpenRouterSuffix
import dev.onlychat.app.data.model.ProviderType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestBuilderTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val sampleTurns = listOf(
        ChatTurn(MessageRole.USER, listOf(MessagePart.Text("Hello")))
    )

    @Test
    fun openRouter_suffixAndProviderObjectAndDeepMergeExtraBody() {
        val policy = ApiPolicy(
            temperature = 0.6,
            openRouter = OpenRouterPolicy(
                suffix = OpenRouterSuffix.FLOOR,
                order = listOf("anthropic", "deepinfra"),
                allowFallbacks = false,
                sort = OpenRouterSort.PRICE,
                dataCollection = OpenRouterDataCollection.DENY,
                zdr = true,
                webSearch = true,
                reasoningEffort = "high",
                middleOutTransform = true
            ),
            extraBodyJson = """{"provider":{"max_price":{"prompt":1}},"custom_flag":true}"""
        )

        val built = RequestBuilder.buildRequest(
            providerType = ProviderType.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "sk-or-test",
            baseModelId = "anthropic/claude-sonnet-4",
            systemPrompt = "You are concise.",
            turns = sampleTurns,
            policy = policy
        )

        assertEquals("https://openrouter.ai/api/v1/chat/completions", built.url)
        assertEquals("anthropic/claude-sonnet-4:floor", built.effectiveModelId)
        assertEquals("Bearer sk-or-test", built.headers["Authorization"])

        val body = json.parseToJsonElement(built.bodyJson).jsonObject
        assertEquals("anthropic/claude-sonnet-4:floor", body["model"]!!.jsonPrimitive.content)
        assertTrue(body["custom_flag"]!!.jsonPrimitive.boolean)

        val providerObj = body["provider"]!!.jsonObject
        assertEquals("price", providerObj["sort"]!!.jsonPrimitive.content)
        assertEquals("deny", providerObj["data_collection"]!!.jsonPrimitive.content)
        assertFalse(providerObj["allow_fallbacks"]!!.jsonPrimitive.boolean)
        assertTrue(providerObj["zdr"]!!.jsonPrimitive.boolean)
        assertEquals(2, providerObj["order"]!!.jsonArray.size)
        // Deep-merged field preserved alongside built fields
        assertEquals(1, providerObj["max_price"]!!.jsonObject["prompt"]!!.jsonPrimitive.int)
        assertEquals("high", body["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("web", body["plugins"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("middle-out", body["transforms"]!!.jsonArray[0].jsonPrimitive.content)
    }

    @Test
    fun nanoGpt_suffixesAndXProviderAndEndpointMode() {
        val policy = ApiPolicy(
            nanoGpt = NanoGptPolicy(
                routingSuffix = NanoGptRoutingSuffix.FLOOR,
                thinkingMode = NanoGptThinkingMode.THINKING,
                reasoningEffort = "high",
                online = true,
                xProvider = "deepinfra",
                endpointMode = NanoGptEndpointMode.LEGACY
            )
        )

        val built = RequestBuilder.buildRequest(
            providerType = ProviderType.NANOGPT,
            baseUrl = "https://api.nano-gpt.com/api/v1",
            apiKey = "sk-nano-test",
            baseModelId = "deepseek-chat",
            systemPrompt = "",
            turns = sampleTurns,
            policy = policy
        )

        assertEquals("https://api.nano-gpt.com/api/v1legacy/chat/completions", built.url)
        assertEquals("deepinfra", built.headers["X-Provider"])
        // NanoGPT forbids combining routing suffixes (:floor) with X-Provider
        assertEquals("deepseek-chat:thinking:reasoning-effort/high:online", built.effectiveModelId)
        val body = json.parseToJsonElement(built.bodyJson).jsonObject
        assertEquals("high", body["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun autoMinThinking_appliesLowestSafeParamPerProvider() {
        val autoPolicy = ApiPolicy(autoMinThinking = true)

        val orReq = RequestBuilder.buildRequest(
            providerType = ProviderType.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "sk-or-test",
            baseModelId = "anthropic/claude-opus-5.5",
            systemPrompt = "",
            turns = sampleTurns,
            policy = autoPolicy
        )
        val orBody = json.parseToJsonElement(orReq.bodyJson).jsonObject
        assertEquals("none", orBody["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)

        val gemReq = RequestBuilder.buildRequest(
            providerType = ProviderType.GOOGLE_AI_STUDIO,
            baseUrl = "https://generativelanguage.googleapis.com",
            apiKey = "AIzaTest",
            baseModelId = "gemini-4-carbon",
            systemPrompt = "",
            turns = sampleTurns,
            policy = autoPolicy
        )
        val gemBody = json.parseToJsonElement(gemReq.bodyJson).jsonObject
        assertEquals(
            "low",
            gemBody["generationConfig"]!!.jsonObject["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content
        )

        val nanoReq = RequestBuilder.buildRequest(
            providerType = ProviderType.NANOGPT,
            baseUrl = "https://api.nano-gpt.com/api/v1",
            apiKey = "sk-nano",
            baseModelId = "deepseek/deepseek-v4.1-flash-1214",
            systemPrompt = "",
            turns = sampleTurns,
            policy = autoPolicy
        )
        assertEquals("deepseek/deepseek-v4.1-flash-1214:reasoning-effort/none", nanoReq.effectiveModelId)
    }

    @Test
    fun geminiNative_thinkingLevelAndBudgetAreMutuallyExclusive() {
        val levelPolicy = ApiPolicy(
            gemini = GeminiPolicy(
                thinkingMode = GeminiThinkingMode.LEVEL,
                thinkingLevel = "high",
                thinkingBudget = 4096,
                includeThoughts = true,
                safetyPreset = GeminiSafetyPreset.OFF,
                googleSearch = true,
                urlContext = true
            )
        )
        val builtLevel = RequestBuilder.buildRequest(
            providerType = ProviderType.GOOGLE_AI_STUDIO,
            baseUrl = "https://generativelanguage.googleapis.com",
            apiKey = "AIzaTest",
            baseModelId = "gemini-3-flash",
            systemPrompt = "Sys",
            turns = sampleTurns,
            policy = levelPolicy
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3-flash:streamGenerateContent?alt=sse",
            builtLevel.url
        )
        assertEquals("AIzaTest", builtLevel.headers["x-goog-api-key"])
        val levelBody = json.parseToJsonElement(builtLevel.bodyJson).jsonObject
        val levelThink = levelBody["generationConfig"]!!.jsonObject["thinkingConfig"]!!.jsonObject
        assertEquals("high", levelThink["thinkingLevel"]!!.jsonPrimitive.content)
        assertNull(levelThink["thinkingBudget"])
        assertEquals(4, levelBody["safetySettings"]!!.jsonArray.size)
        assertEquals("OFF", levelBody["safetySettings"]!!.jsonArray[0].jsonObject["threshold"]!!.jsonPrimitive.content)
        assertEquals(2, levelBody["tools"]!!.jsonArray.size)

        val budgetPolicy = ApiPolicy(
            gemini = GeminiPolicy(
                thinkingMode = GeminiThinkingMode.BUDGET,
                thinkingLevel = "low",
                thinkingBudget = 2048,
                includeThoughts = false
            )
        )
        val builtBudget = RequestBuilder.buildRequest(
            providerType = ProviderType.GOOGLE_AI_STUDIO,
            baseUrl = "https://generativelanguage.googleapis.com",
            apiKey = "AIzaTest",
            baseModelId = "gemini-2.5-pro",
            systemPrompt = "",
            turns = sampleTurns,
            policy = budgetPolicy
        )
        val budgetBody = json.parseToJsonElement(builtBudget.bodyJson).jsonObject
        val budgetThink = budgetBody["generationConfig"]!!.jsonObject["thinkingConfig"]!!.jsonObject
        assertEquals(2048, budgetThink["thinkingBudget"]!!.jsonPrimitive.int)
        assertNull(budgetThink["thinkingLevel"])
    }
}

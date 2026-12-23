package dev.onlychat.app

import dev.onlychat.app.api.ChatTurn
import dev.onlychat.app.api.LlmStreamingClient
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.api.StreamEvent
import dev.onlychat.app.data.model.AnthropicCacheMode
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.PromptCachePolicy
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.websearch.WebSearchClient
import dev.onlychat.app.data.websearch.WebSearchConfig
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.ui.markdown.InlineSpan
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V120FeaturesTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // -------------------------------------------------------------------------
    // 1. LaTeX Math Parser tests
    // -------------------------------------------------------------------------

    @Test
    fun mathParser_extractsBlockAndInlineMath_preservingUnderscores() {
        val md = """
            已知能量公式 ${'$'}E = mc^2${'$'} 与数列 \(a_1 + a_2 = b_n\)。

            $$
            \int_0^\infty e^{-x^2}\,dx = \frac{\sqrt{\pi}}{2}
            $$

            \[
            \mathbf{A}_{i,j} = \sum_{k=1}^{n} x_{i,k} y_{k,j}
            \]
        """.trimIndent()

        val blocks = MarkdownParser.parse(md, isStreaming = false)
        assertEquals(3, blocks.size)

        val para = blocks[0] as MarkdownBlock.Paragraph
        val mathSpans = para.spans.filterIsInstance<InlineSpan.Math>()
        assertEquals(2, mathSpans.size)
        assertEquals("E = mc^2", mathSpans[0].latex)
        assertEquals("a_1 + a_2 = b_n", mathSpans[1].latex)

        val block1 = blocks[1] as MarkdownBlock.MathBlock
        assertTrue(block1.isClosed)
        assertTrue(block1.latex.contains("\\int_0^\\infty"))

        val block2 = blocks[2] as MarkdownBlock.MathBlock
        assertTrue(block2.isClosed)
        assertTrue(block2.latex.contains("\\mathbf{A}_{i,j}"))
    }

    @Test
    fun mathParser_protectsCurrencyAndCodeFromFalsePositives() {
        val md = """
            The price is ${'$'}100 today, or ${'$'}5 to ${'$'}10 for small plans.
            Inline code `${'$'}x + y${'$'}` stays code.

            ```tex
            ${'$'}${'$'}x^2 + y^2 = z^2${'$'}${'$'}
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parse(md, isStreaming = false)
        val para = blocks[0] as MarkdownBlock.Paragraph
        assertTrue("Currency must not be parsed as math", para.spans.filterIsInstance<InlineSpan.Math>().isEmpty())
        assertTrue(para.spans.filterIsInstance<InlineSpan.Code>().any { it.code == "${'$'}x + y${'$'}" })
        assertTrue("Fenced code block must stay CodeBlock", blocks[1] is MarkdownBlock.CodeBlock)
    }

    @Test
    fun mathParser_handlesStreamingUnclosedDisplayMath() {
        val md = "推导如下：\n\n$$\n\\alpha + \\beta"
        val blocks = MarkdownParser.parse(md, isStreaming = true)
        val mathBlock = blocks.filterIsInstance<MarkdownBlock.MathBlock>().firstOrNull()
        assertNotNull(mathBlock)
        assertFalse(mathBlock!!.isClosed)
        assertEquals("\\alpha + \\beta", mathBlock.latex)
    }

    // -------------------------------------------------------------------------
    // 2. Gemini & OpenAI Diagnostics + Usage Parser tests
    // -------------------------------------------------------------------------

    @Test
    fun geminiParser_capturesPromptFeedbackBlockAndGroundingCitations() {
        val client = LlmStreamingClient()
        val blockedPayload = """
            {
              "promptFeedback": {
                "blockReason": "PROHIBITED_CONTENT",
                "blockReasonMessage": "Blocked by core policy",
                "safetyRatings": [
                  {"category": "HARM_CATEGORY_DANGEROUS_CONTENT", "probability": "HIGH", "blocked": true}
                ]
              }
            }
        """.trimIndent()
        val blockedEvents = client.parseGeminiChunk(json.parseToJsonElement(blockedPayload).jsonObject, null)
        val diag = blockedEvents.filterIsInstance<StreamEvent.DiagnosticsUpdate>().firstOrNull()
        assertNotNull(diag)
        assertEquals("PROHIBITED_CONTENT", diag!!.blockReason)
        assertEquals("Blocked by core policy", diag.blockReasonMessage)
        assertTrue(diag.flaggedSafetyCategories.any { it.contains("DANGEROUS_CONTENT") })

        val groundingPayload = """
            {
              "candidates": [{
                "content": {"parts": [{"text": "Answer [1]"}]},
                "finishReason": "STOP",
                "groundingMetadata": {
                  "webSearchQueries": ["OnlyChat Android"],
                  "groundingChunks": [
                    {"web": {"uri": "https://example.com/a", "title": "Example A"}}
                  ]
                }
              }]
            }
        """.trimIndent()
        val groundingEvents = client.parseGeminiChunk(json.parseToJsonElement(groundingPayload).jsonObject, null)
        val cit = groundingEvents.filterIsInstance<StreamEvent.CitationsUpdate>().firstOrNull()
        assertNotNull(cit)
        assertEquals(listOf("OnlyChat Android"), cit!!.queries)
        assertEquals(1, cit.sources.size)
        assertEquals("https://example.com/a", cit.sources[0].url)
    }

    @Test
    fun openAiUsageParser_extractsAnthropicAndDeepSeekCacheFields() {
        val client = LlmStreamingClient()
        val anthropicStyle = """
            {
              "usage": {
                "prompt_tokens": 10000,
                "completion_tokens": 500,
                "cache_read_input_tokens": 8200,
                "cache_creation_input_tokens": 1800
              }
            }
        """.trimIndent()
        val usage1 = client.parseOpenAiUsage(json.parseToJsonElement(anthropicStyle).jsonObject, "Anthropic")
        assertNotNull(usage1)
        assertEquals(8200, usage1!!.cachedTokens)
        assertEquals(1800, usage1.cacheCreationTokens)

        val deepSeekStyle = """
            {
              "usage": {
                "prompt_tokens": 4000,
                "completion_tokens": 200,
                "prompt_cache_hit_tokens": 3500
              }
            }
        """.trimIndent()
        val usage2 = client.parseOpenAiUsage(json.parseToJsonElement(deepSeekStyle).jsonObject, "DeepSeek")
        assertNotNull(usage2)
        assertEquals(3500, usage2!!.cachedTokens)
    }

    // -------------------------------------------------------------------------
    // 3. Prompt Cache Policy injection tests
    // -------------------------------------------------------------------------

    @Test
    fun requestBuilder_injectsAnthropicCacheControlAndOpenAiCacheKey() {
        val policy = ApiPolicy(
            promptCache = PromptCachePolicy(
                anthropicCacheMode = AnthropicCacheMode.SYSTEM_AND_RECENT,
                anthropicExtendedTtl = true,
                openAiCacheKeyEnabled = true,
                openAiCacheRetention24h = true
            )
        )
        val turns = listOf(
            ChatTurn(MessageRole.USER, listOf(MessagePart.Text("First question"))),
            ChatTurn(MessageRole.ASSISTANT, listOf(MessagePart.Text("First answer"))),
            ChatTurn(MessageRole.USER, listOf(MessagePart.Text("Second question")))
        )
        val built = RequestBuilder.buildRequest(
            providerType = ProviderType.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "sk-or-test",
            baseModelId = "anthropic/claude-opus-5.5",
            systemPrompt = "You are a helpful engineer.",
            turns = turns,
            policy = policy,
            conversationId = "conv-1234567890"
        )
        val root = json.parseToJsonElement(built.bodyJson).jsonObject
        assertEquals("oc_conv-1234567890", root["prompt_cache_key"]?.jsonPrimitive?.content)
        assertEquals("24h", root["prompt_cache_retention"]?.jsonPrimitive?.content)

        val msgs = root["messages"]!!.jsonArray
        // System message (index 0) should have cache_control with ttl=1h
        val sysContent = msgs[0].jsonObject["content"]!!.jsonArray[0].jsonObject
        val sysCc = sysContent["cache_control"]!!.jsonObject
        assertEquals("ephemeral", sysCc["type"]?.jsonPrimitive?.content)
        assertEquals("1h", sysCc["ttl"]?.jsonPrimitive?.content)

        // Penultimate turn (index 2 in msgs = assistant "First answer") should have cache_control
        val recentContent = msgs[2].jsonObject["content"]!!.jsonArray[0].jsonObject
        assertEquals("ephemeral", recentContent["cache_control"]!!.jsonObject["type"]?.jsonPrimitive?.content)
    }

    // -------------------------------------------------------------------------
    // 4. Built-in Web Search Client tests (all 5 engines via OkHttp Mock)
    // -------------------------------------------------------------------------

    @Test
    fun webSearchClient_buildsAndParsesAllFiveEngines() = runBlocking {
        val mockResponses = mapOf(
            WebSearchEngine.SEARXNG to """{"results":[{"title":"SearX Doc","url":"https://searx.example/1","content":"SearX snippet"}]}""",
            WebSearchEngine.TAVILY to """{"results":[{"title":"Tavily Doc","url":"https://tavily.example/1","content":"Tavily snippet"}]}""",
            WebSearchEngine.EXA to """{"results":[{"title":"Exa Paper","url":"https://exa.example/1","highlights":["Exa highlight"]}]}""",
            WebSearchEngine.BRAVE to """{"web":{"results":[{"title":"Brave Page","url":"https://brave.example/1","description":"Brave desc"}]}}""",
            WebSearchEngine.BOCHA to """{"data":{"webPages":{"value":[{"name":"博查结果","url":"https://bocha.example/1","summary":"博查摘要"}]}}}"""
        )

        for ((engine, body) in mockResponses) {
            val mockHttp = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()
            val client = WebSearchClient(mockHttp)
            val cfg = WebSearchConfig(
                engine = engine,
                baseUrl = if (engine == WebSearchEngine.SEARXNG) "https://searx.local" else "",
                apiKey = if (engine.requiresApiKey) "test-key" else "",
                maxResults = 5
            )
            val results = client.search(cfg, "test query").getOrThrow()
            assertEquals("Engine $engine should return 1 result", 1, results.size)
            assertTrue(results[0].url.startsWith("https://"))
            assertTrue(results[0].snippet.isNotBlank())
        }
    }
}

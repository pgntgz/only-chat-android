package dev.onlychat.app

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.model.ConversationPromptOverride
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.data.model.ProviderPresetCatalog
import dev.onlychat.app.data.model.WireTrace
import dev.onlychat.app.data.websearch.RemoteResearchMcpClient
import dev.onlychat.app.data.websearch.ResearchPipeline
import dev.onlychat.app.data.websearch.ResearchSettings
import dev.onlychat.app.data.websearch.WebSearchClient
import dev.onlychat.app.data.websearch.WebSearchConfig
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.ui.inspector.WireTraceFormatter
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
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

class V130FeaturesTest {

    @Test
    fun providerPresetsExcludeNvidiaAndDomesticProviders() {
        val names = ProviderPresetCatalog.ALL.map { it.name.lowercase() }
        val urls = ProviderPresetCatalog.ALL.map { it.baseUrl.lowercase() }
        assertTrue("Expected OpenRouter preset", names.any { it.contains("openrouter") })
        assertTrue("Expected NanoGPT preset", names.any { it.contains("nanogpt") })
        assertTrue("Expected Google AI Studio preset", names.any { it.contains("google ai studio") })
        assertTrue("Expected Venice AI preset", names.any { it.contains("venice") })
        assertTrue("Expected Chutes preset", names.any { it.contains("chutes") })
        assertTrue("Expected Ollama preset", names.any { it.contains("ollama") })

        // Explicitly excluded
        assertFalse("NVIDIA must not be in presets", names.any { it.contains("nvidia") } || urls.any { it.contains("nvidia") })
        val forbiddenDomestic = listOf("zhipu", "bigmodel", "dashscope", "qwen", "moonshot", "deepseek.com", "volces", "siliconflow", "minimax", "stepfun")
        for (term in forbiddenDomestic) {
            assertFalse("Domestic provider '$term' must not appear", names.any { it.contains(term) } || urls.any { it.contains(term) })
        }
    }

    @Test
    fun migration7To8AddsColumnsAndPopulatesFtsDocMap() {
        val driver = BundledSQLiteDriver()
        val conn = driver.open(":memory:")
        try {
            conn.execSQL(
                """
                CREATE TABLE `conversations` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `title` TEXT NOT NULL,
                    `assistantId` TEXT NOT NULL,
                    `systemPrompt` TEXT NOT NULL,
                    `activeProviderId` TEXT,
                    `activeModelId` TEXT,
                    `policyOverrideJson` TEXT NOT NULL,
                    `preview` TEXT NOT NULL,
                    `isPinned` INTEGER NOT NULL,
                    `sourceApp` TEXT,
                    `externalId` TEXT,
                    `contentHash` TEXT,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            conn.execSQL(OnlyChatDatabase.CREATE_FTS5_SQL)
            conn.execSQL("INSERT INTO `conversations` VALUES ('c1', '旧会话', 'a1', '', NULL, NULL, '{}', '', 0, NULL, NULL, NULL, 100, 200)")
            conn.execSQL("INSERT INTO `message_search_fts` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES ('v1', 'n1', 'c1', 'a1', '', '测 试')")
            conn.execSQL("INSERT INTO `message_search_fts` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES ('title:c1', '', 'c1', 'a1', '旧 会 话', '')")

            OnlyChatDatabase.MIGRATION_7_8.migrate(conn)

            val convStmt = conn.prepare("SELECT `promptOverrideJson`, `isResearchMode` FROM `conversations` WHERE `id` = 'c1'")
            try {
                assertTrue(convStmt.step())
                assertEquals("{}", convStmt.getText(0))
                assertEquals(0L, convStmt.getLong(1))
            } finally {
                convStmt.close()
            }

            val mapStmt = conn.prepare("SELECT `docKey`, `ftsRowId`, `nodeId`, `conversationId` FROM `fts_doc_map` ORDER BY `docKey` ASC")
            val rows = mutableListOf<Triple<String, Long, String>>()
            try {
                while (mapStmt.step()) {
                    rows += Triple(mapStmt.getText(0), mapStmt.getLong(1), mapStmt.getText(2))
                }
            } finally {
                mapStmt.close()
            }
            assertEquals(2, rows.size)
            val v1Row = rows.first { it.first == "v1" }
            assertEquals("n1", v1Row.third)
            assertTrue(v1Row.second > 0L)

            // Verify O(log M) rowid delete removes the exact FTS5 row
            val del = conn.prepare("DELETE FROM `message_search_fts` WHERE `rowid` = ?")
            try {
                del.bindLong(1, v1Row.second)
                del.step()
            } finally {
                del.close()
            }
            val cnt = conn.prepare("SELECT COUNT(*) FROM `message_search_fts`")
            try {
                assertTrue(cnt.step())
                assertEquals(1L, cnt.getLong(0))
            } finally {
                cnt.close()
            }
        } finally {
            conn.close()
        }
    }

    @Test
    fun conversationPromptOverrideSupportsAddingAndDisablingModules() {
        val modA = PromptModuleEntity(id = "m-zh", name = "中文", content = "仅用简体中文")
        val modB = PromptModuleEntity(id = "m-concise", name = "简洁", content = "直给结论")
        val modC = PromptModuleEntity(id = "m-net", name = "网络工程师", content = "网络工程师视角")
        val map = mapOf(modA.id to modA, modB.id to modB, modC.id to modC)
        val assistant = AssistantEntity(id = "a1", name = "Role", corePrompt = "核心人设")

        val override = ConversationPromptOverride(
            disabledModuleIds = listOf("m-concise"),
            addedModuleIds = listOf("m-net"),
            extraPrompt = "本次分析 Linux Wi-Fi 驱动",
            disableAssistantCore = false
        )
        val effective = PromptAssembler.resolveEffectivePrompt(
            conversationOverride = "",
            assistant = assistant,
            moduleMap = map,
            moduleIds = listOf("m-zh", "m-concise"),
            promptOverride = override
        )
        assertTrue(effective.contains("核心人设"))
        assertTrue(effective.contains("仅用简体中文"))
        assertFalse(effective.contains("直给结论"))
        assertTrue(effective.contains("网络工程师视角"))
        assertTrue(effective.contains("本次分析 Linux Wi-Fi 驱动"))

        // Round-trip serialization
        val encoded = ConversationPromptOverride.encode(override)
        val decoded = ConversationPromptOverride.decode(encoded)
        assertEquals(override, decoded)
        assertEquals("+1 -1 补充", decoded.summaryBadge())

        // Disabling assistant core works cleanly
        val noCore = PromptAssembler.resolveEffectivePrompt(
            conversationOverride = "",
            assistant = assistant,
            moduleMap = map,
            moduleIds = listOf("m-zh"),
            promptOverride = ConversationPromptOverride(disableAssistantCore = true)
        )
        assertFalse(noCore.contains("核心人设"))
        assertTrue(noCore.contains("仅用简体中文"))
    }

    @Test
    fun wireTraceFormatterProvidesPlainLanguageTreeAndMultiFrameResponseParsing() {
        val hugeB64 = "A".repeat(2048)
        val rawReq = """
            {
              "model": "anthropic/claude-opus-5.5:floor",
              "stream": true,
              "temperature": 0.6,
              "provider": {"only": ["anthropic"], "zdr": true, "data_collection": "deny"},
              "reasoning": {"effort": "low"},
              "messages": [
                {"role": "system", "content": [{"type": "text", "text": "第一行\n第二行", "cache_control": {"type": "ephemeral", "ttl": "1h"}}]},
                {"role": "user", "content": [{"type": "text", "text": "看看图"}, {"type": "image_url", "image_url": {"url": "data:image/png;base64,$hugeB64"}}]}
              ]
            }
        """.trimIndent()

        val stripped = PolicyMerger.stripBase64ForWireTrace(rawReq)
        assertFalse("Raw base64 must be stripped before persistence", stripped.contains(hugeB64))
        assertTrue(stripped.contains("[Base64 image/png omitted"))

        val trace = WireTrace(
            url = "https://openrouter.ai/api/v1/chat/completions",
            requestBody = stripped,
            responseStatus = 200,
            actualProvider = "Anthropic",
            finishReason = "STOP",
            rawResponseTail = """{"truncated":true,"bad""" + "\n---\n" + """{"choices":[{"finish_reason":"stop"}],"usage":{"prompt_tokens":100}}"""
        )

        val plainSections = WireTraceFormatter.explainRequestPlainLanguage(trace)
        val allPlainText = plainSections.flatMap { it.items }.joinToString("\n") { "${it.label}: ${it.value} ${it.detail.orEmpty()}" }
        assertTrue(allPlainText.contains("便宜优先路由"))
        assertTrue(allPlainText.contains("零留存"))
        assertTrue(allPlainText.contains("低思考"))
        assertTrue(allPlainText.contains("1 处 ephemeral 断点"))

        // Multi-frame response parsing survives left-truncated first frame
        val frames = WireTraceFormatter.parseRawResponseFrames(trace.rawResponseTail)
        assertEquals(2, frames.size)
        assertEquals(null, frames[0].parsedJson)
        assertNotNull(frames[1].parsedJson)

        // Collapsible JSON tree expands core keys while collapsing messages by default
        val parsed = WireTraceFormatter.parseJsonOrNull(stripped)!!
        val coreExpanded = WireTraceFormatter.computeCoreExpandedPaths(parsed)
        val rows = WireTraceFormatter.flattenJsonTree(parsed, coreExpanded)
        val msgRow = rows.first { it.keyLabel == "messages" }
        assertFalse("messages array should be collapsed by default", msgRow.isExpanded)
        val provRow = rows.first { it.keyLabel == "provider" }
        assertTrue("small provider object should be expanded in core mode", provRow.isExpanded)
    }

    @Test
    fun zeroConfigSearchRemoteMcpAndMultiStepResearchPipelineWorkEndToEnd() = runTest {
        // 1. DuckDuckGo HTML parser & HTML body extractor
        val ddgHtml = """
            <html><body>
            <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Fcoroutines.html">Kotlin Coroutines</a>
            <a class="result__snippet">Official guide to Kotlin coroutines.</a>
            </body></html>
        """.trimIndent()
        val searchClientUnit = WebSearchClient()
        val ddgParsed = searchClientUnit.parseDuckDuckGoHtml(ddgHtml, 5)
        assertEquals(1, ddgParsed.size)
        assertEquals("https://kotlinlang.org/docs/coroutines.html", ddgParsed[0].url)
        assertEquals("Kotlin Coroutines", ddgParsed[0].title)

        val cleanedBody = WebSearchClient.extractPlainTextFromHtml(
            "<html><head><script>alert(1)</script><style>body{}</style></head><body><nav>Menu</nav><main><h1>Title</h1><p>Clean &amp; readable article content.</p></main></body></html>"
        )
        assertFalse(cleanedBody.contains("alert"))
        assertFalse(cleanedBody.contains("Menu"))
        assertTrue(cleanedBody.contains("Clean & readable article content."))

        // 2. Remote MCP SSE extraction & Exa-style citation parser
        val mcpClientUnit = RemoteResearchMcpClient()
        val sseRaw = "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"tools\":[{\"name\":\"web_search_exa\"}]}}\n\n"
        val extracted = mcpClientUnit.extractRpcJsonObject(sseRaw)
        assertNotNull(extracted)
        val toolResultObj = Json.parseToJsonElement(
            """{"content":[{"type":"text","text":"Title: Wi-Fi 7 802.11be Guide\nURL: https://example.org/wifi7\nText: MLO allows multi-link operation."}]}"""
        ).jsonObject
        val mcpCitations = mcpClientUnit.parseToolResultToCitations(toolResultObj, "web_search_exa", 5)
        assertEquals(1, mcpCitations.size)
        assertEquals("https://example.org/wifi7", mcpCitations[0].url)

        // 3. Multi-step ResearchPipeline (2 rounds: plan -> search -> reflect insufficient -> follow-up search -> sufficient)
        val searchCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val reqUrl = chain.request().url.toString()
                val body = if (reqUrl.contains("wikipedia.org")) {
                    val callNum = searchCalls.incrementAndGet()
                    """{"query":{"search":[{"title":"Topic $callNum","pageid":$callNum,"snippet":"Detail about topic $callNum"}]}}"""
                } else {
                    "<html><body><p>${"Long technical explanation content. ".repeat(10)}</p></body></html>"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .addHeader("Content-Type", if (reqUrl.contains("wikipedia.org")) "application/json" else "text/html")
                    .body(body.toResponseBody("text/plain".toMediaType()))
                    .build()
            })
            .build()

        val pipeline = ResearchPipeline(WebSearchClient(mockHttp))
        var llmStep = 0
        val outcome = pipeline.run(
            userQuestion = "Explain 802.11be MLO",
            recentContextSummary = "",
            searchConfig = WebSearchConfig(engine = WebSearchEngine.WIKIPEDIA, maxResults = 3),
            settings = ResearchSettings(maxRounds = 3, fetchWebPages = true, useAuxForPlanning = true),
            runPlannerLlm = { _, _ ->
                llmStep++
                when (llmStep) {
                    1 -> Result.success("""{"queries":["IEEE 802.11be","Wi-Fi 7 MLO"]}""")
                    2 -> Result.success("""{"sufficient":false,"reason":"缺少 Linux 驱动支持情况","next_queries":["Linux mac80211 MLO"]}""")
                    else -> Result.success("""{"sufficient":true,"reason":"资料已完整","next_queries":[]}""")
                }
            },
            onProgress = {}
        )

        assertEquals(2, outcome.roundsExecuted)
        assertEquals(3, outcome.queries.size)
        assertEquals(3, outcome.sources.size)
        assertTrue(outcome.referenceBlock.contains("深度研究模式"))
        assertTrue(outcome.steps.any { it.action.contains("安排补搜") })
    }
}

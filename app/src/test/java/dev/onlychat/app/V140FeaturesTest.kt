package dev.onlychat.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.onlychat.app.data.websearch.WebSearchClient
import dev.onlychat.app.data.websearch.WebSearchConfig
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.ui.markdown.InlineSpan
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import dev.onlychat.app.ui.markdown.TitleMarkdownFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V140FeaturesTest {

    @Test
    fun googleGroundingReusesStudioKeyAndParsesChunks() {
        val client = WebSearchClient()
        val cfg = WebSearchConfig(
            engine = WebSearchEngine.GOOGLE_GROUNDING,
            googleStudioApiKey = "AIza-studio-key-test",
            googleStudioBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
        )
        assertTrue(cfg.isReady())
        val req = client.buildRequest(cfg, "Kotlin 2.1 release", 5)
        assertEquals("AIza-studio-key-test", req.header("x-goog-api-key"))
        assertTrue(req.url.toString().contains("gemini-2.5-flash:generateContent"))

        val fakeResponse = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Kotlin 2.1 was released with K2 improvements." } ] },
                  "groundingMetadata": {
                    "groundingChunks": [
                      { "web": { "uri": "https://kotlinlang.org/docs/whatsnew21.html", "title": "What's new in Kotlin 2.1" } },
                      { "web": { "uri": "https://blog.jetbrains.com/kotlin/", "title": "Kotlin Blog" } }
                    ],
                    "groundingSupports": [
                      {
                        "segment": { "text": "Kotlin 2.1 introduces guard conditions in when." },
                        "groundingChunkIndices": [0]
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val results = client.parseResponse(WebSearchEngine.GOOGLE_GROUNDING, fakeResponse, 5, "Kotlin 2.1")
        assertEquals(2, results.size)
        assertEquals("What's new in Kotlin 2.1", results[0].title)
        assertTrue(results[0].snippet.contains("guard conditions"))
    }

    @Test
    fun googleCseAndSerperBuildAndParseCorrectly() {
        val client = WebSearchClient()
        val cseCfg = WebSearchConfig(
            engine = WebSearchEngine.GOOGLE_CSE,
            apiKey = "cse-key",
            googleCx = "cx-12345"
        )
        assertTrue(cseCfg.isReady())
        val cseReq = client.buildRequest(cseCfg, "android compose", 4)
        assertEquals("cx-12345", cseReq.url.queryParameter("cx"))
        assertEquals("cse-key", cseReq.url.queryParameter("key"))
        val cseParsed = client.parseResponse(
            WebSearchEngine.GOOGLE_CSE,
            """{"items":[{"title":"Compose Docs","link":"https://developer.android.com/compose","snippet":"Modern UI toolkit"}]}""",
            4
        )
        assertEquals(1, cseParsed.size)
        assertEquals("Compose Docs", cseParsed[0].title)

        val serperCfg = WebSearchConfig(engine = WebSearchEngine.SERPER, apiKey = "serper-key")
        assertTrue(serperCfg.isReady())
        val serperReq = client.buildRequest(serperCfg, "rust async", 5)
        assertEquals("serper-key", serperReq.header("X-API-KEY"))
        val serperParsed = client.parseResponse(
            WebSearchEngine.SERPER,
            """{"organic":[{"title":"Async Book","link":"https://rust-lang.github.io/async-book/","snippet":"Asynchronous programming in Rust","date":"2026-01-01"}]}""",
            5
        )
        assertEquals(1, serperParsed.size)
        assertTrue(serperParsed[0].snippet.contains("[2026-01-01]"))
    }

    @Test
    fun titleMarkdownFormatterRendersValidInlineAndStripsUnrenderableSymbols() {
        val annotated = TitleMarkdownFormatter.formatTitleAnnotated(
            raw = "### **量子计算** 与 *纠缠* `Qubit` [维基](https://example.com) **残缺",
            codeBg = Color.DarkGray,
            codeFg = Color.White,
            codeFontFamily = FontFamily.Monospace
        )
        assertFalse("Block hash should be stripped: ${annotated.text}", annotated.text.contains("#"))
        assertFalse("Dangling ** should be stripped: ${annotated.text}", annotated.text.contains("*"))
        assertFalse("Link URL should be stripped: ${annotated.text}", annotated.text.contains("https://"))
        assertTrue(annotated.text.contains("量子计算"))
        assertTrue(annotated.text.contains("纠缠"))
        assertTrue(annotated.text.contains("Qubit"))
        assertTrue(annotated.text.contains("维基"))
        assertTrue(annotated.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(annotated.spanStyles.any { it.item.fontStyle == FontStyle.Italic })

        val plain = TitleMarkdownFormatter.sanitizeTitlePlain("### 「**Wi-Fi 协议分析**」")
        assertEquals("Wi-Fi 协议分析", plain)
    }

    @Test
    fun markdownHeadingsNormalizeMalformedHashesAndStripDanglingSyntax() {
        val md = """
            ###**无空格加粗标题**
            ####### 七级标题 **未闭合
            普通段落里保留 #hashtag 标签
        """.trimIndent()
        val blocks = MarkdownParser.parse(md, isStreaming = false)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        val h1 = blocks[0] as MarkdownBlock.Heading
        assertEquals(3, h1.level)
        assertTrue(h1.spans.any { it is InlineSpan.Strong })

        assertTrue(blocks[1] is MarkdownBlock.Heading)
        val h2 = blocks[1] as MarkdownBlock.Heading
        assertEquals(6, h2.level)
        val h2Text = h2.spans.filterIsInstance<InlineSpan.Text>().joinToString("") { it.text }
        assertFalse("Unclosed ** should be stripped from heading: $h2Text", h2Text.contains("**"))
        assertFalse("Extra # should not leak into heading: $h2Text", h2Text.contains("#"))

        assertTrue(blocks[2] is MarkdownBlock.Paragraph)
        val pText = (blocks[2] as MarkdownBlock.Paragraph).spans.filterIsInstance<InlineSpan.Text>().joinToString("") { it.text }
        assertTrue("Inline #hashtag must stay intact: $pText", pText.contains("#hashtag"))
    }
}

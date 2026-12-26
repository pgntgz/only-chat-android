package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

/**
 * Pure OkHttp lightweight web search client supporting:
 * - Zero-config backends: DuckDuckGo (no key), Wikipedia API (no key)
 * - Single isolated Remote Research MCP (Streamable HTTP)
 * - Bring-your-own search APIs: SearXNG, Tavily, Exa, Brave, Bocha
 * - Optional lightweight HTML page excerpt fetcher for Deep Research mode
 */
class WebSearchClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val remoteMcpClient: RemoteResearchMcpClient = RemoteResearchMcpClient(httpClient)
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun search(
        config: WebSearchConfig,
        query: String
    ): Result<List<CitationSource>> = withContext(Dispatchers.IO) {
        if (config.engine == WebSearchEngine.REMOTE_MCP) {
            return@withContext remoteMcpClient.search(
                endpointUrl = config.effectiveEndpoint,
                authHeader = config.mcpAuthHeader,
                preferredToolName = config.mcpToolName,
                query = query.trim(),
                maxResults = config.maxResults
            )
        }
        runCatching {
            val cleanQuery = query.trim()
            require(cleanQuery.isNotEmpty()) { "检索词不能为空" }
            val limit = config.maxResults.coerceIn(1, 10)
            val request = buildRequest(config, cleanQuery, limit)
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (config.engine == WebSearchEngine.DUCKDUCKGO &&
                    (resp.code == 202 || resp.code == 403 || body.contains("anomaly-modal", ignoreCase = true) || body.contains("captcha", ignoreCase = true))
                ) {
                    error("DuckDuckGo 当前触发了访问验证/限流（HTTP ${resp.code}），建议切换至「Wikipedia」或「远程研究 MCP」")
                }
                if (!resp.isSuccessful) {
                    error("搜索服务返回 HTTP ${resp.code}: ${body.take(300).ifBlank { resp.message }}")
                }
                parseResponse(config.engine, body, limit, cleanQuery)
            }
        }
    }

    suspend fun testRemoteMcp(
        endpointUrl: String,
        authHeader: String
    ): Result<Pair<String, List<RemoteMcpTool>>> =
        remoteMcpClient.connectAndListTools(endpointUrl, authHeader)

    /**
     * Best-effort, read-only lightweight webpage text extractor for Deep Research mode.
     * Never attempts to bypass paywalls, logins, or anti-bot/CAPTCHA challenges — simply
     * returns null on any non-200 / challenge / empty page so the pipeline falls back to search snippets.
     */
    suspend fun fetchPageExcerpt(
        url: String,
        maxChars: Int = 2200
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = url.toHttpUrlOrNull() ?: return@runCatching null
            if (parsed.scheme != "http" && parsed.scheme != "https") return@runCatching null
            val req = Request.Builder()
                .url(parsed)
                .get()
                .header("User-Agent", "OnlyChat/1.3 (Research Reader)")
                .header("Accept", "text/html, text/plain;q=0.9")
                .build()
            val pageClient = httpClient.newBuilder()
                .callTimeout(8, TimeUnit.SECONDS)
                .readTimeout(7, TimeUnit.SECONDS)
                .build()
            pageClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                if (ct.isNotBlank() && !ct.contains("text/html") && !ct.contains("text/plain") && !ct.contains("application/xhtml")) {
                    return@runCatching null
                }
                val source = resp.body?.source() ?: return@runCatching null
                source.request(128L * 1024L)
                val rawBytes = source.buffer.clone().readByteArray(minOf(source.buffer.size, 128L * 1024L))
                val html = rawBytes.toString(Charsets.UTF_8)
                if (html.contains("cf-turnstile", ignoreCase = true) ||
                    html.contains("g-recaptcha", ignoreCase = true) ||
                    html.contains("Just a moment...", ignoreCase = true)
                ) {
                    return@runCatching null
                }
                val cleaned = extractPlainTextFromHtml(html)
                cleaned.takeIf { it.length >= 120 }?.take(maxChars)
            }
        }.getOrNull()
    }

    internal fun buildRequest(config: WebSearchConfig, query: String, limit: Int): Request {
        return when (config.engine) {
            WebSearchEngine.DUCKDUCKGO -> {
                val parsed = config.effectiveEndpoint.toHttpUrlOrNull()
                    ?: error("DuckDuckGo 地址格式无效")
                val url = parsed.newBuilder()
                    .addQueryParameter("q", query)
                    .build()
                Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) OnlyChat/1.3")
                    .build()
            }
            WebSearchEngine.WIKIPEDIA -> {
                val hasCjk = query.any { ch -> ch.code in 0x4E00..0x9FFF }
                val defaultEndpoint = if (hasCjk) {
                    "https://zh.wikipedia.org/w/api.php"
                } else {
                    "https://en.wikipedia.org/w/api.php"
                }
                val endpoint = config.baseUrl.trim().ifBlank { defaultEndpoint }
                val parsed = endpoint.toHttpUrlOrNull()
                    ?: error("Wikipedia API 地址格式无效")
                val url = parsed.newBuilder()
                    .addQueryParameter("action", "query")
                    .addQueryParameter("list", "search")
                    .addQueryParameter("srsearch", query)
                    .addQueryParameter("srlimit", limit.toString())
                    .addQueryParameter("utf8", "1")
                    .addQueryParameter("format", "json")
                    .build()
                Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                    .header("User-Agent", "OnlyChat/1.3 (https://github.com/pgntgz/only-chat-android)")
                    .build()
            }
            WebSearchEngine.REMOTE_MCP -> error("REMOTE_MCP uses RemoteResearchMcpClient directly")
            WebSearchEngine.SEARXNG -> {
                val base = config.effectiveEndpoint.trimEnd('/')
                val searchUrl = if (base.endsWith("/search")) base else "$base/search"
                val parsed = searchUrl.toHttpUrlOrNull()
                    ?: error("SearXNG 地址格式无效：$searchUrl")
                val url = parsed.newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("format", "json")
                    .addQueryParameter("pageno", "1")
                    .build()
                Request.Builder()
                    .url(url)
                    .get()
                    .header("Accept", "application/json")
                    .header("User-Agent", "OnlyChat/1.3")
                    .build()
            }
            WebSearchEngine.TAVILY -> {
                require(config.apiKey.isNotBlank()) { "请先配置 Tavily API Key" }
                val payload = buildJsonObject {
                    put("api_key", config.apiKey.trim())
                    put("query", query)
                    put("max_results", limit)
                    put("search_depth", "basic")
                    put("include_answer", false)
                }.toString()
                Request.Builder()
                    .url(config.effectiveEndpoint)
                    .post(payload.toRequestBody(jsonMedia))
                    .header("Accept", "application/json")
                    .build()
            }
            WebSearchEngine.EXA -> {
                require(config.apiKey.isNotBlank()) { "请先配置 Exa API Key" }
                val payload = buildJsonObject {
                    put("query", query)
                    put("numResults", limit)
                    put("type", "auto")
                    put("contents", buildJsonObject {
                        put("highlights", buildJsonObject {
                            put("numSentences", 3)
                        })
                    })
                }.toString()
                Request.Builder()
                    .url(config.effectiveEndpoint)
                    .post(payload.toRequestBody(jsonMedia))
                    .header("x-api-key", config.apiKey.trim())
                    .header("Accept", "application/json")
                    .build()
            }
            WebSearchEngine.BRAVE -> {
                require(config.apiKey.isNotBlank()) { "请先配置 Brave Search API Key" }
                val parsed = config.effectiveEndpoint.toHttpUrlOrNull()
                    ?: error("Brave Search 地址格式无效")
                val url = parsed.newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("count", limit.toString())
                    .build()
                Request.Builder()
                    .url(url)
                    .get()
                    .header("X-Subscription-Token", config.apiKey.trim())
                    .header("Accept", "application/json")
                    .build()
            }
            WebSearchEngine.BOCHA -> {
                require(config.apiKey.isNotBlank()) { "请先配置博查 (Bocha) API Key" }
                val payload = buildJsonObject {
                    put("query", query)
                    put("count", limit)
                    put("summary", true)
                }.toString()
                Request.Builder()
                    .url(config.effectiveEndpoint)
                    .post(payload.toRequestBody(jsonMedia))
                    .header("Authorization", "Bearer ${config.apiKey.trim()}")
                    .header("Accept", "application/json")
                    .build()
            }
        }
    }

    internal fun parseResponse(
        engine: WebSearchEngine,
        body: String,
        limit: Int,
        queryHint: String = ""
    ): List<CitationSource> {
        if (engine == WebSearchEngine.DUCKDUCKGO) {
            return parseDuckDuckGoHtml(body, limit)
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: error("搜索响应不是合法 JSON")
        return when (engine) {
            WebSearchEngine.WIKIPEDIA -> parseWikipedia(root, limit, queryHint)
            WebSearchEngine.SEARXNG -> parseSearxng(root, limit)
            WebSearchEngine.TAVILY -> parseTavily(root, limit)
            WebSearchEngine.EXA -> parseExa(root, limit)
            WebSearchEngine.BRAVE -> parseBrave(root, limit)
            WebSearchEngine.BOCHA -> parseBocha(root, limit)
            WebSearchEngine.DUCKDUCKGO,
            WebSearchEngine.REMOTE_MCP -> emptyList()
        }
    }

    internal fun parseDuckDuckGoHtml(html: String, limit: Int): List<CitationSource> {
        val linkRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            """<a[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</a>|<div[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</div>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { m ->
            stripHtmlTags(m.groupValues[1].ifBlank { m.groupValues[2] })
        }.toList()

        val out = linkedMapOf<String, CitationSource>()
        links.forEachIndexed { idx, match ->
            if (out.size >= limit) return@forEachIndexed
            val rawHref = decodeHtmlEntities(match.groupValues[1]).trim()
            val resolvedUrl = unwrapDuckDuckGoRedirect(rawHref)
            if (!resolvedUrl.startsWith("http://") && !resolvedUrl.startsWith("https://")) return@forEachIndexed
            val title = stripHtmlTags(match.groupValues[2]).ifBlank { resolvedUrl }
            val snippet = snippets.getOrNull(idx).orEmpty().take(500)
            out.putIfAbsent(resolvedUrl, CitationSource(title = title, url = resolvedUrl, snippet = snippet))
        }
        return out.values.toList()
    }

    private fun unwrapDuckDuckGoRedirect(rawHref: String): String {
        val uddgMatch = Regex("""[?&]uddg=([^&]+)""").find(rawHref)
        if (uddgMatch != null) {
            return runCatching { URLDecoder.decode(uddgMatch.groupValues[1], "UTF-8") }.getOrDefault(rawHref)
        }
        return if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
    }

    private fun parseWikipedia(root: JsonObject, limit: Int, queryHint: String): List<CitationSource> {
        val queryObj = root["query"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return emptyList()
        val arr = queryObj["search"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        val hasCjk = queryHint.any { ch -> ch.code in 0x4E00..0x9FFF }
        val host = if (hasCjk) "zh.wikipedia.org" else "en.wikipedia.org"
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val pageId = o["pageid"]?.jsonPrimitive?.contentOrNull
            val url = if (!pageId.isNullOrBlank()) {
                "https://$host/?curid=$pageId"
            } else {
                "https://$host/wiki/${title.replace(' ', '_')}"
            }
            val snippet = stripHtmlTags(o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty()).take(500)
            CitationSource(title = title, url = url, snippet = snippet)
        }.distinctBy { it.url }.take(limit)
    }

    private fun parseSearxng(root: JsonObject, limit: Int): List<CitationSource> {
        val arr = root["results"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(500)
            CitationSource(title = title, url = url, snippet = snippet)
        }.distinctBy { it.url }.take(limit)
    }

    private fun parseTavily(root: JsonObject, limit: Int): List<CitationSource> {
        val arr = root["results"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(600)
            CitationSource(title = title, url = url, snippet = snippet)
        }.distinctBy { it.url }.take(limit)
    }

    private fun parseExa(root: JsonObject, limit: Int): List<CitationSource> {
        val arr = root["results"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val highlights = o["highlights"]?.let { runCatching { it.jsonArray }.getOrNull() }
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.joinToString(" ")
                .orEmpty()
            val text = highlights.ifBlank { o["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }.trim().take(600)
            CitationSource(title = title, url = url, snippet = text)
        }.distinctBy { it.url }.take(limit)
    }

    private fun parseBrave(root: JsonObject, limit: Int): List<CitationSource> {
        val web = root["web"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return emptyList()
        val arr = web["results"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val snippet = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(500)
            CitationSource(title = title, url = url, snippet = snippet)
        }.distinctBy { it.url }.take(limit)
    }

    private fun parseBocha(root: JsonObject, limit: Int): List<CitationSource> {
        val data = root["data"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: root
        val webPages = data["webPages"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return emptyList()
        val arr = webPages["value"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val snippet = (o["summary"]?.jsonPrimitive?.contentOrNull
                ?: o["snippet"]?.jsonPrimitive?.contentOrNull).orEmpty().trim().take(600)
            CitationSource(title = title, url = url, snippet = snippet)
        }.distinctBy { it.url }.take(limit)
    }

    companion object {
        private val stripNonContentRegex = Regex(
            """<(script|style|noscript|svg|nav|header|footer|aside)\b[^>]*>.*?</\1>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val htmlTagRegex = Regex("""<[^>]+>""")
        private val multiSpaceRegex = Regex("""[ \t\r\n]+""")

        internal fun stripHtmlTags(raw: String): String {
            return decodeHtmlEntities(htmlTagRegex.replace(raw, " "))
                .replace(multiSpaceRegex, " ")
                .trim()
        }

        internal fun extractPlainTextFromHtml(html: String): String {
            val noChrome = stripNonContentRegex.replace(html, " ")
            return stripHtmlTags(noChrome)
        }

        private fun decodeHtmlEntities(s: String): String = s
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")

        fun formatReferenceBlock(
            queries: List<String>,
            sources: List<CitationSource>,
            pageExcerpts: Map<String, String> = emptyMap(),
            isDeepResearch: Boolean = false
        ): String {
            if (sources.isEmpty()) return ""
            return buildString {
                if (isDeepResearch) {
                    appendLine("【以下为深度研究模式经过多轮检索与交叉核验收集的参考资料，请综合分析、指出分歧或不确定处，并使用 [1]、[2] 标注对应来源】")
                } else {
                    appendLine("【以下为应用内置联网检索到的参考资料，请在回答中合理引用，并使用 [1]、[2] 等编号标注来源】")
                }
                if (queries.isNotEmpty()) {
                    appendLine("检索词：${queries.joinToString(" / ")}")
                }
                sources.forEachIndexed { idx, src ->
                    appendLine()
                    appendLine("[${idx + 1}] ${src.title}")
                    appendLine("URL: ${src.url}")
                    if (src.snippet.isNotBlank()) {
                        appendLine("摘要: ${src.snippet}")
                    }
                    pageExcerpts[src.url]?.takeIf { it.isNotBlank() }?.let { excerpt ->
                        appendLine("正文节选: $excerpt")
                    }
                }
            }.trim()
        }
    }
}

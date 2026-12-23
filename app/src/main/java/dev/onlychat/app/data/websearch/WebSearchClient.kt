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
import java.util.concurrent.TimeUnit

/**
 * Pure OkHttp lightweight web search client supporting SearXNG, Tavily, Exa, Brave, and Bocha.
 * Designed for Search-before-Generate (no MCP / agent loop) to stay simple and prompt-cache-friendly.
 */
class WebSearchClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun search(
        config: WebSearchConfig,
        query: String
    ): Result<List<CitationSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            require(cleanQuery.isNotEmpty()) { "检索词不能为空" }
            val limit = config.maxResults.coerceIn(1, 10)
            val request = buildRequest(config, cleanQuery, limit)
            httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("搜索服务返回 HTTP ${resp.code}: ${body.take(300).ifBlank { resp.message }}")
                }
                parseResponse(config.engine, body, limit)
            }
        }
    }

    internal fun buildRequest(config: WebSearchConfig, query: String, limit: Int): Request {
        return when (config.engine) {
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
                    .header("User-Agent", "OnlyChat/1.2")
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

    internal fun parseResponse(engine: WebSearchEngine, body: String, limit: Int): List<CitationSource> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: error("搜索响应不是合法 JSON")
        return when (engine) {
            WebSearchEngine.SEARXNG -> parseSearxng(root, limit)
            WebSearchEngine.TAVILY -> parseTavily(root, limit)
            WebSearchEngine.EXA -> parseExa(root, limit)
            WebSearchEngine.BRAVE -> parseBrave(root, limit)
            WebSearchEngine.BOCHA -> parseBocha(root, limit)
        }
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
        fun formatReferenceBlock(queries: List<String>, sources: List<CitationSource>): String {
            if (sources.isEmpty()) return ""
            return buildString {
                appendLine("【以下为应用内置联网检索到的参考资料，请在回答中合理引用，并使用 [1]、[2] 等编号标注来源】")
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
                }
            }.trim()
        }
    }
}

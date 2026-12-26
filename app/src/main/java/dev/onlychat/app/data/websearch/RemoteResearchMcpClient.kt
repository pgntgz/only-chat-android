package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Minimal, strictly read-only Remote Streamable HTTP MCP (JSON-RPC 2.0) client
 * locked exclusively for OnlyChat's Research Mode.
 *
 * Security & Scope Guarantees:
 * - HTTP/HTTPS remote endpoints ONLY (zero local stdio / shell / filesystem execution).
 * - Single user-configured research endpoint (e.g. `https://mcp.exa.ai/mcp` or self-hosted search MCP).
 * - Supports both JSON and SSE (`text/event-stream`) Streamable HTTP responses + `Mcp-Session-Id`.
 */
class RemoteResearchMcpClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val reqIdGen = AtomicInteger(1)

    data class McpSession(
        val endpointUrl: String,
        val authHeader: String,
        val sessionId: String?,
        val serverName: String
    )

    suspend fun connectAndListTools(
        endpointUrl: String,
        authHeader: String = ""
    ): Result<Pair<String, List<RemoteMcpTool>>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = initializeSession(endpointUrl, authHeader)
            val tools = listToolsInternal(session)
            session.serverName to tools
        }
    }

    suspend fun search(
        endpointUrl: String,
        authHeader: String,
        preferredToolName: String,
        query: String,
        maxResults: Int
    ): Result<List<CitationSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = endpointUrl.trim()
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "远程 MCP 地址必须以 http:// 或 https:// 开头"
            }
            val session = initializeSession(cleanUrl, authHeader)
            val tools = listToolsInternal(session)
            require(tools.isNotEmpty()) { "远程 MCP 服务未暴露任何可用工具" }

            val chosen = tools.firstOrNull {
                preferredToolName.isNotBlank() && it.name.equals(preferredToolName.trim(), ignoreCase = true)
            } ?: tools.firstOrNull {
                val n = it.name.lowercase()
                n.contains("web_search") || n.contains("search")
            } ?: tools.first()

            val argsObj = buildJsonObject {
                put(chosen.queryParamName, query)
                chosen.limitParamName?.let { limKey -> put(limKey, maxResults.coerceIn(1, 10)) }
            }
            val rpcParams = buildJsonObject {
                put("name", chosen.name)
                put("arguments", argsObj)
            }
            val (respObj, _) = postRpc(session.endpointUrl, session.authHeader, session.sessionId, "tools/call", rpcParams)
            val resultObj = respObj["result"] as? JsonObject
                ?: error("远程 MCP 工具调用未返回有效 result")
            if (resultObj["isError"]?.jsonPrimitive?.contentOrNull == "true") {
                val errTxt = extractTextBlocks(resultObj).joinToString(" ").take(240)
                error("远程 MCP 工具返回错误：${errTxt.ifBlank { "未知错误" }}")
            }
            parseToolResultToCitations(resultObj, chosen.name, maxResults.coerceIn(1, 10))
        }
    }

    private fun initializeSession(endpointUrl: String, authHeader: String): McpSession {
        val params = buildJsonObject {
            put("protocolVersion", "2025-03-26")
            put("capabilities", buildJsonObject {})
            put("clientInfo", buildJsonObject {
                put("name", "OnlyChat")
                put("version", "1.3.0")
            })
        }
        val (respObj, sessionId) = postRpc(endpointUrl.trim(), authHeader, null, "initialize", params)
        val resultObj = respObj["result"] as? JsonObject
        val serverName = (resultObj?.get("serverInfo") as? JsonObject)
            ?.get("name")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: "Remote MCP"

        // Send best-effort notifications/initialized per MCP spec
        runCatching {
            postNotification(endpointUrl.trim(), authHeader, sessionId, "notifications/initialized")
        }
        return McpSession(endpointUrl.trim(), authHeader, sessionId, serverName)
    }

    private fun listToolsInternal(session: McpSession): List<RemoteMcpTool> {
        val (respObj, _) = postRpc(session.endpointUrl, session.authHeader, session.sessionId, "tools/list", buildJsonObject {})
        val resultObj = respObj["result"] as? JsonObject ?: return emptyList()
        val toolsArr = resultObj["tools"] as? JsonArray ?: return emptyList()
        return toolsArr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val desc = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val schema = o["inputSchema"] as? JsonObject
            val props = schema?.get("properties") as? JsonObject
            val propKeys = props?.keys?.toList().orEmpty()
            val queryKey = propKeys.firstOrNull { k ->
                val l = k.lowercase()
                l == "query" || l == "q" || l == "search_query" || l == "search" || l == "keyword" || l == "keywords"
            } ?: propKeys.firstOrNull { k ->
                val pObj = props?.get(k) as? JsonObject
                pObj?.get("type")?.jsonPrimitive?.contentOrNull == "string"
            } ?: "query"
            val limitKey = propKeys.firstOrNull { k ->
                val l = k.lowercase()
                l == "numresults" || l == "num_results" || l == "max_results" || l == "maxresults" || l == "count" || l == "limit"
            }
            RemoteMcpTool(
                name = name,
                description = desc,
                queryParamName = queryKey,
                limitParamName = limitKey
            )
        }
    }

    private fun postNotification(url: String, authHeader: String, sessionId: String?, method: String) {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
        }.toString()
        val req = buildHttpRequest(url, authHeader, sessionId, body)
        httpClient.newCall(req).execute().use { /* ignore */ }
    }

    private fun postRpc(
        url: String,
        authHeader: String,
        sessionId: String?,
        method: String,
        params: JsonObject
    ): Pair<JsonObject, String?> {
        val id = reqIdGen.getAndIncrement()
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }.toString()
        val req = buildHttpRequest(url, authHeader, sessionId, payload)
        httpClient.newCall(req).execute().use { resp ->
            val newSessionId = resp.header("Mcp-Session-Id") ?: resp.header("mcp-session-id") ?: sessionId
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("远程 MCP 返回 HTTP ${resp.code}: ${rawBody.take(260).ifBlank { resp.message }}")
            }
            val parsedObj = extractRpcJsonObject(rawBody)
                ?: error("远程 MCP 响应无法解析为 JSON-RPC: ${rawBody.take(180)}")
            (parsedObj["error"] as? JsonObject)?.let { err ->
                val msg = err["message"]?.jsonPrimitive?.contentOrNull ?: err.toString()
                error("远程 MCP 错误: $msg")
            }
            return parsedObj to newSessionId
        }
    }

    private fun buildHttpRequest(url: String, authHeader: String, sessionId: String?, body: String): Request {
        val builder = Request.Builder()
            .url(url)
            .post(body.toRequestBody(jsonMedia))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .header("User-Agent", "OnlyChat/1.3")
        val cleanAuth = authHeader.trim()
        if (cleanAuth.isNotBlank()) {
            val value = if (cleanAuth.startsWith("Bearer ", ignoreCase = true) || cleanAuth.contains(' ')) {
                cleanAuth
            } else {
                "Bearer $cleanAuth"
            }
            builder.header("Authorization", value)
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }
        return builder.build()
    }

    /** Handles both plain JSON and SSE (`event: message\ndata: {...}`) Streamable HTTP responses. */
    internal fun extractRpcJsonObject(rawBody: String): JsonObject? {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{")) {
            return runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
        }
        // Parse SSE lines and pick the last JSON-RPC object with `result` or `error`
        var candidate: JsonObject? = null
        val dataBuf = StringBuilder()
        fun flushEvent() {
            val payload = dataBuf.toString().trim()
            dataBuf.setLength(0)
            if (payload.startsWith("{")) {
                val obj = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
                if (obj != null && (obj.containsKey("result") || obj.containsKey("error"))) {
                    candidate = obj
                }
            }
        }
        trimmed.lineSequence().forEach { line ->
            when {
                line.isBlank() -> flushEvent()
                line.startsWith("data:") -> {
                    val v = line.substring(5).removePrefix(" ")
                    if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                    dataBuf.append(v)
                }
            }
        }
        flushEvent()
        return candidate
    }

    private fun extractTextBlocks(resultObj: JsonObject): List<String> {
        val contentArr = resultObj["content"] as? JsonArray ?: return emptyList()
        return contentArr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            o["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
    }

    internal fun parseToolResultToCitations(
        resultObj: JsonObject,
        toolName: String,
        limit: Int
    ): List<CitationSource> {
        val out = linkedMapOf<String, CitationSource>()

        fun addIfValid(title: String, url: String, snippet: String) {
            val cleanUrl = url.trim().trimEnd(')', ']', '.', ',', ';')
            if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                out.putIfAbsent(
                    cleanUrl,
                    CitationSource(
                        title = title.trim().ifBlank { cleanUrl }.take(160),
                        url = cleanUrl,
                        snippet = snippet.trim().take(700)
                    )
                )
            }
        }

        fun extractFromJsonElement(el: JsonElement) {
            when (el) {
                is JsonArray -> el.forEach(::extractFromJsonElement)
                is JsonObject -> {
                    val url = el["url"]?.jsonPrimitive?.contentOrNull
                        ?: el["link"]?.jsonPrimitive?.contentOrNull
                        ?: el["uri"]?.jsonPrimitive?.contentOrNull
                    if (!url.isNullOrBlank()) {
                        val title = el["title"]?.jsonPrimitive?.contentOrNull
                            ?: el["name"]?.jsonPrimitive?.contentOrNull
                            ?: url
                        val snippet = el["text"]?.jsonPrimitive?.contentOrNull
                            ?: el["content"]?.jsonPrimitive?.contentOrNull
                            ?: el["snippet"]?.jsonPrimitive?.contentOrNull
                            ?: el["description"]?.jsonPrimitive?.contentOrNull
                            ?: (el["highlights"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.joinToString(" ")
                            ?: ""
                        addIfValid(title, url, snippet)
                    } else {
                        el.values.forEach(::extractFromJsonElement)
                    }
                }
                else -> Unit
            }
        }

        // 1. Check structuredContent if present
        resultObj["structuredContent"]?.let(::extractFromJsonElement)

        // 2. Check text blocks (may be JSON, or Exa-style Title/URL/Text blocks, or Markdown links)
        val texts = extractTextBlocks(resultObj)
        val blockRegex = Regex("""(?im)^(?:Title|标题)\s*:\s*(.+)$""")
        val urlLineRegex = Regex("""(?im)^(?:URL|Link|链接)\s*:\s*(https?://\S+)$""")
        val mdLinkRegex = Regex("""\[([^\]\n]{2,140})]\((https?://[^)\s]+)\)""")
        val bareUrlRegex = Regex("""https?://[^\s<>)\]]+""")

        for (txt in texts) {
            val trimmed = txt.trim()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                val parsed = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
                if (parsed != null) {
                    extractFromJsonElement(parsed)
                    if (out.size >= limit) break
                    continue
                }
            }

            // Try structured Exa-style multi-entry text blocks ("Title: ...\nURL: ...\nText: ...")
            val segments = trimmed.split(Regex("""\n(?=(?:Title|标题)\s*:)"""))
            var matchedStructured = false
            for (seg in segments) {
                val titleMatch = blockRegex.find(seg)
                val urlMatch = urlLineRegex.find(seg)
                if (titleMatch != null && urlMatch != null) {
                    matchedStructured = true
                    val title = titleMatch.groupValues[1].trim()
                    val url = urlMatch.groupValues[1].trim()
                    val body = seg
                        .replace(titleMatch.value, "")
                        .replace(urlMatch.value, "")
                        .replace(Regex("""(?im)^(?:Author|Published Date|Text|Summary|Content)\s*:\s*"""), "")
                        .trim()
                    addIfValid(title, url, body)
                }
            }
            if (matchedStructured) continue

            // Try Markdown links
            mdLinkRegex.findAll(trimmed).forEach { m ->
                val idx = m.range.last + 1
                val surrounding = trimmed.substring(idx, (idx + 320).coerceAtMost(trimmed.length)).trim()
                addIfValid(m.groupValues[1], m.groupValues[2], surrounding)
            }
            if (out.isNotEmpty()) continue

            // Fallback: bare URLs or single synthetic citation with full text
            val bareUrls = bareUrlRegex.findAll(trimmed).map { it.value }.distinct().toList()
            if (bareUrls.isNotEmpty()) {
                bareUrls.take(limit).forEach { u -> addIfValid(u, u, trimmed.take(400)) }
            } else if (trimmed.isNotBlank()) {
                out.putIfAbsent(
                    "mcp://$toolName",
                    CitationSource(
                        title = "远程 MCP ($toolName) 返回结果",
                        url = "https://mcp.local/$toolName",
                        snippet = trimmed.take(700)
                    )
                )
            }
        }
        return out.values.take(limit)
    }
}

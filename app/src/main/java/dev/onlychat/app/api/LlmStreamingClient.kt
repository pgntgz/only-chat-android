package dev.onlychat.app.api

import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.CitationSource
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.WireTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface StreamEvent {
    data class WirePrepared(val wireTrace: WireTrace) : StreamEvent
    data class TextDelta(val text: String, val metadataJson: String? = null) : StreamEvent
    data class ReasoningDelta(val text: String, val metadataJson: String? = null) : StreamEvent
    data class MetadataUpdate(val usage: MessageUsage? = null, val actualProvider: String? = null) : StreamEvent
    data class DiagnosticsUpdate(
        val finishReason: String? = null,
        val finishMessage: String? = null,
        val blockReason: String? = null,
        val blockReasonMessage: String? = null,
        val flaggedSafetyCategories: List<String> = emptyList(),
        val promptFeedbackJson: String? = null,
        val safetyRatingsJson: String? = null,
        val groundingSummaryJson: String? = null
    ) : StreamEvent
    data class CitationsUpdate(
        val queries: List<String> = emptyList(),
        val sources: List<CitationSource> = emptyList(),
        val engine: String = ""
    ) : StreamEvent
    data class Completed(
        val statusCode: Int,
        val responseHeaders: Map<String, String> = emptyMap(),
        val rawResponseTail: String? = null
    ) : StreamEvent
    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val responseHeaders: Map<String, String> = emptyMap(),
        val rawResponseTail: String? = null
    ) : StreamEvent
}

data class FetchedModel(
    val id: String,
    val displayName: String,
    val contextLength: Int? = null
)

/**
 * WHATWG Server-Sent Events (SSE) `data:` line accumulator.
 * Buffers consecutive `data:` lines joined with `\n` and dispatches on blank line or EOF.
 */
internal class SseEventAccumulator {
    private val dataLines = mutableListOf<String>()

    /** Feeds one line; returns a complete payload when a blank line terminates an event, or null otherwise. */
    fun feedLine(line: String): String? {
        if (line.isEmpty()) {
            return flush()
        }
        if (line.startsWith(":")) {
            return null
        }
        if (line.startsWith("data:")) {
            var value = line.substring(5)
            if (value.startsWith(" ")) {
                value = value.substring(1)
            }
            dataLines += value
        }
        return null
    }

    /** Flushes any trailing buffered payload at EOF. */
    fun flush(): String? {
        if (dataLines.isEmpty()) return null
        val payload = dataLines.joinToString("\n")
        dataLines.clear()
        return payload
    }
}

class LlmStreamingClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    fun stream(
        providerType: ProviderType,
        built: BuiltRequest
    ): Flow<StreamEvent> = flow {
        // Always redact API keys, URL query secrets, and sensitive headers before exposing WireTrace for persistence
        val wireTrace = WireTrace(
            url = PolicyMerger.redactUrlSecrets(built.url),
            method = built.method,
            requestHeaders = PolicyMerger.redactHeaders(built.headers),
            requestBody = PolicyMerger.stripBase64ForWireTrace(built.bodyJson)
        )
        emit(StreamEvent.WirePrepared(wireTrace))

        val reqBuilder = Request.Builder()
            .url(built.url)
            .post(built.bodyJson.toRequestBody(mediaType))
        built.headers.forEach { (k, v) -> reqBuilder.header(k, v) }

        val call = client.newCall(reqBuilder.build())
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                call.cancel()
            }
        }
        try {
            val response = call.execute()
            response.use { resp ->
                val code = resp.code
                val actualProviderHeader = resp.header("x-provider")
                    ?: resp.header("openrouter-provider")
                val respHeadersMap = linkedMapOf<String, String>().apply {
                    for (i in 0 until resp.headers.size) {
                        val name = resp.headers.name(i)
                        val value = resp.headers.value(i)
                        put(name, if (containsKey(name)) "${get(name)}, $value" else value)
                    }
                }
                val redactedRespHeaders = PolicyMerger.redactHeaders(respHeadersMap)

                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty().take(4000)
                    emit(
                        StreamEvent.Error(
                            message = "HTTP $code: ${errBody.ifBlank { resp.message }}",
                            statusCode = code,
                            responseHeaders = redactedRespHeaders,
                            rawResponseTail = errBody.ifBlank { null }
                        )
                    )
                    return@flow
                }

                if (!built.isStreaming) {
                    val raw = resp.body?.string().orEmpty()
                    val obj = PolicyMerger.parseJsonObjectOrNull(raw)
                    if (obj != null) {
                        if (providerType == ProviderType.GOOGLE_AI_STUDIO) {
                            parseGeminiChunk(obj, actualProviderHeader).forEach { emit(it) }
                        } else {
                            parseOpenAiNonStreaming(obj, actualProviderHeader).forEach { emit(it) }
                        }
                    }
                    emit(
                        StreamEvent.Completed(
                            statusCode = code,
                            responseHeaders = redactedRespHeaders,
                            rawResponseTail = raw.takeLast(6000).ifBlank { null }
                        )
                    )
                    return@flow
                }

                val source = resp.body?.source() ?: run {
                    emit(StreamEvent.Error("响应体为空", code, redactedRespHeaders))
                    return@flow
                }

                var detectedProvider = actualProviderHeader
                val sseAccumulator = SseEventAccumulator()
                val rawTailChunks = ArrayDeque<String>(6)
                var done = false

                fun recordRawTail(chunk: String) {
                    if (rawTailChunks.size >= 4) rawTailChunks.removeFirst()
                    rawTailChunks.addLast(chunk.take(2000))
                }

                suspend fun dispatchPayload(rawPayload: String) {
                    val trimmed = rawPayload.trim()
                    if (trimmed == "[DONE]") {
                        done = true
                        return
                    }
                    if (trimmed.isEmpty()) return
                    recordRawTail(trimmed)
                    val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: return
                    val events = if (providerType == ProviderType.GOOGLE_AI_STUDIO) {
                        parseGeminiChunk(obj, detectedProvider)
                    } else {
                        parseOpenAiSseChunk(obj, detectedProvider)
                    }
                    for (ev in events) {
                        if (ev is StreamEvent.MetadataUpdate && !ev.actualProvider.isNullOrBlank()) {
                            detectedProvider = ev.actualProvider
                        }
                        emit(ev)
                    }
                }

                while (!done && !source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    val payload = sseAccumulator.feedLine(line)
                    if (payload != null) {
                        dispatchPayload(payload)
                    }
                }
                if (!done) {
                    sseAccumulator.flush()?.let { dispatchPayload(it) }
                }
                val rawTailJoined = rawTailChunks.joinToString("\n---\n").takeLast(6000).ifBlank { null }
                emit(
                    StreamEvent.Completed(
                        statusCode = code,
                        responseHeaders = redactedRespHeaders,
                        rawResponseTail = rawTailJoined
                    )
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            call.cancel()
            throw e
        } catch (e: IOException) {
            emit(StreamEvent.Error(e.message ?: "网络请求失败"))
        } catch (e: Exception) {
            emit(StreamEvent.Error(e.message ?: e.javaClass.simpleName))
        } finally {
            cancelHandle.dispose()
        }
    }.flowOn(Dispatchers.IO)

    private fun parseOpenAiSseChunk(obj: JsonObject, fallbackProvider: String?): List<StreamEvent> {
        val out = mutableListOf<StreamEvent>()
        val errorObj = obj["error"]?.let { runCatching { it.jsonObject }.getOrNull() }
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: errorObj.toString()
            out += StreamEvent.Error(msg)
            return out
        }

        val providerName = obj["provider"]?.jsonPrimitive?.contentOrNull ?: fallbackProvider
        val choices = obj["choices"]?.let { runCatching { it.jsonArray }.getOrNull() }
        val firstChoice = choices?.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }
        val delta = firstChoice?.get("delta")?.let { runCatching { it.jsonObject }.getOrNull() }

        if (delta != null) {
            val reasoningText = delta["reasoning"]?.jsonPrimitive?.contentOrNull
                ?: delta["reasoning_content"]?.jsonPrimitive?.contentOrNull
            val details = delta["reasoning_details"]
            if (!reasoningText.isNullOrEmpty() || details != null) {
                val meta = if (details != null) {
                    buildJsonObject { put("openrouter_reasoning_details", details) }.toString()
                } else null
                out += StreamEvent.ReasoningDelta(reasoningText.orEmpty(), meta)
            }
            val content = delta["content"]?.jsonPrimitive?.contentOrNull
            if (!content.isNullOrEmpty()) {
                out += StreamEvent.TextDelta(content)
            }
            extractOpenAiAnnotations(delta, providerName)?.let { out += it }
        }

        val finishReason = firstChoice?.get("finish_reason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "null" }
        val nativeFinishReason = firstChoice?.get("native_finish_reason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "null" }
        if (finishReason != null || nativeFinishReason != null) {
            out += StreamEvent.DiagnosticsUpdate(
                finishReason = nativeFinishReason ?: finishReason
            )
        }

        val usage = parseOpenAiUsage(obj, providerName)
        if (usage != null || !providerName.isNullOrBlank()) {
            out += StreamEvent.MetadataUpdate(usage = usage, actualProvider = providerName)
        }
        return out
    }

    internal fun parseOpenAiNonStreaming(obj: JsonObject, fallbackProvider: String?): List<StreamEvent> {
        val out = mutableListOf<StreamEvent>()
        val errorObj = obj["error"]?.let { runCatching { it.jsonObject }.getOrNull() }
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: errorObj.toString()
            out += StreamEvent.Error(msg)
            return out
        }
        val providerName = obj["provider"]?.jsonPrimitive?.contentOrNull ?: fallbackProvider
        val choices = obj["choices"]?.let { runCatching { it.jsonArray }.getOrNull() }
        val firstChoice = choices?.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }
        val msg = firstChoice?.get("message")?.let { runCatching { it.jsonObject }.getOrNull() }
        if (msg != null) {
            val reasoningText = msg["reasoning"]?.jsonPrimitive?.contentOrNull
                ?: msg["reasoning_content"]?.jsonPrimitive?.contentOrNull
            val details = msg["reasoning_details"]
            if (!reasoningText.isNullOrEmpty() || details != null) {
                val meta = if (details != null) {
                    buildJsonObject { put("openrouter_reasoning_details", details) }.toString()
                } else null
                out += StreamEvent.ReasoningDelta(reasoningText.orEmpty(), meta)
            }
            val content = msg["content"]?.jsonPrimitive?.contentOrNull
            if (!content.isNullOrEmpty()) {
                out += StreamEvent.TextDelta(content)
            }
            extractOpenAiAnnotations(msg, providerName)?.let { out += it }
        }
        val finishReason = firstChoice?.get("finish_reason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "null" }
        val nativeFinishReason = firstChoice?.get("native_finish_reason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "null" }
        if (finishReason != null || nativeFinishReason != null) {
            out += StreamEvent.DiagnosticsUpdate(
                finishReason = nativeFinishReason ?: finishReason
            )
        }
        val usage = parseOpenAiUsage(obj, providerName)
        if (usage != null || !providerName.isNullOrBlank()) {
            out += StreamEvent.MetadataUpdate(usage = usage, actualProvider = providerName)
        }
        return out
    }

    private fun extractOpenAiAnnotations(container: JsonObject, providerName: String?): StreamEvent.CitationsUpdate? {
        val annArr = container["annotations"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val sources = mutableListOf<CitationSource>()
        for (el in annArr) {
            val ann = runCatching { el.jsonObject }.getOrNull() ?: continue
            val urlCit = ann["url_citation"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: ann
            val url = urlCit["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
            val title = urlCit["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: url
            val snippet = urlCit["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            sources += CitationSource(title = title, url = url, snippet = snippet)
        }
        if (sources.isEmpty()) return null
        return StreamEvent.CitationsUpdate(
            sources = sources,
            engine = providerName ?: "联网搜索"
        )
    }

    internal fun parseOpenAiUsage(obj: JsonObject, providerName: String?): MessageUsage? {
        val usageObj = obj["usage"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val promptDetails = usageObj["prompt_tokens_details"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val completionDetails = usageObj["completion_tokens_details"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val cachedRead = promptDetails?.get("cached_tokens")?.jsonPrimitive?.intOrNull
            ?: usageObj["cache_read_input_tokens"]?.jsonPrimitive?.intOrNull
            ?: usageObj["prompt_cache_hit_tokens"]?.jsonPrimitive?.intOrNull
        val cacheWrite = promptDetails?.get("cache_write_tokens")?.jsonPrimitive?.intOrNull
            ?: usageObj["cache_creation_input_tokens"]?.jsonPrimitive?.intOrNull
        return MessageUsage(
            promptTokens = usageObj["prompt_tokens"]?.jsonPrimitive?.intOrNull,
            completionTokens = usageObj["completion_tokens"]?.jsonPrimitive?.intOrNull,
            totalTokens = usageObj["total_tokens"]?.jsonPrimitive?.intOrNull,
            cachedTokens = cachedRead,
            cacheCreationTokens = cacheWrite,
            reasoningTokens = completionDetails?.get("reasoning_tokens")?.jsonPrimitive?.intOrNull,
            actualProvider = providerName
        )
    }

    internal fun parseGeminiChunk(obj: JsonObject, fallbackProvider: String?): List<StreamEvent> {
        val out = mutableListOf<StreamEvent>()
        val errorObj = obj["error"]?.let { runCatching { it.jsonObject }.getOrNull() }
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: errorObj.toString()
            val errCode = errorObj["code"]?.jsonPrimitive?.intOrNull
            out += StreamEvent.Error(msg, errCode)
            return out
        }

        // 1. Prompt-level content filtering (HTTP 200 with empty candidates!)
        val promptFeedback = obj["promptFeedback"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val blockReason = promptFeedback?.get("blockReason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "BLOCK_REASON_UNSPECIFIED" }
        val blockReasonMessage = promptFeedback?.get("blockReasonMessage")?.jsonPrimitive?.contentOrNull
        val promptSafetyRatings = promptFeedback?.get("safetyRatings")?.let { runCatching { it.jsonArray }.getOrNull() }

        val candidates = obj["candidates"]?.let { runCatching { it.jsonArray }.getOrNull() }
        val firstCandidate = candidates?.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }
        val parts = firstCandidate?.get("content")?.let { runCatching { it.jsonObject["parts"]?.jsonArray }.getOrNull() }
        if (parts != null) {
            for (el in parts) {
                val p = runCatching { el.jsonObject }.getOrNull() ?: continue
                val text = p["text"]?.jsonPrimitive?.contentOrNull
                val isThought = p["thought"]?.jsonPrimitive?.booleanOrNull == true
                val sig = p["thoughtSignature"]?.jsonPrimitive?.contentOrNull
                val meta = if (!sig.isNullOrBlank()) {
                    buildJsonObject { put("thoughtSignature", sig) }.toString()
                } else null
                if (isThought && (!text.isNullOrEmpty() || meta != null)) {
                    out += StreamEvent.ReasoningDelta(text.orEmpty(), meta)
                } else if (!text.isNullOrEmpty() || meta != null) {
                    out += StreamEvent.TextDelta(text.orEmpty(), meta)
                }
            }
        }

        // 2. Candidate finishReason, safetyRatings & groundingMetadata
        val finishReason = firstCandidate?.get("finishReason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && it != "FINISH_REASON_UNSPECIFIED" }
        val finishMessage = firstCandidate?.get("finishMessage")?.jsonPrimitive?.contentOrNull
        val candidateSafetyRatings = firstCandidate?.get("safetyRatings")?.let { runCatching { it.jsonArray }.getOrNull() }
        val groundingMeta = firstCandidate?.get("groundingMetadata")?.let { runCatching { it.jsonObject }.getOrNull() }

        val flaggedCategories = mutableListOf<String>()
        fun collectSafetyFlags(arr: kotlinx.serialization.json.JsonArray?) {
            if (arr == null) return
            for (el in arr) {
                val sr = runCatching { el.jsonObject }.getOrNull() ?: continue
                val blocked = sr["blocked"]?.jsonPrimitive?.booleanOrNull == true
                val prob = sr["probability"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val cat = sr["category"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (cat.isNotBlank() && (blocked || (prob.isNotBlank() && prob != "NEGLIGIBLE" && prob != "LOW"))) {
                    val label = cat.removePrefix("HARM_CATEGORY_")
                    val entry = if (blocked) "$label (BLOCKED)" else "$label ($prob)"
                    if (entry !in flaggedCategories) flaggedCategories += entry
                }
            }
        }
        collectSafetyFlags(promptSafetyRatings)
        collectSafetyFlags(candidateSafetyRatings)

        if (groundingMeta != null) {
            val queries = groundingMeta["webSearchQueries"]
                ?.let { runCatching { it.jsonArray }.getOrNull() }
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf { q -> q.isNotBlank() } }
                .orEmpty()
            val sources = groundingMeta["groundingChunks"]
                ?.let { runCatching { it.jsonArray }.getOrNull() }
                ?.mapNotNull { el ->
                    val web = runCatching { el.jsonObject["web"]?.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val uri = web["uri"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val title = web["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: uri
                    CitationSource(title = title, url = uri)
                }
                .orEmpty()
            if (queries.isNotEmpty() || sources.isNotEmpty()) {
                out += StreamEvent.CitationsUpdate(
                    queries = queries,
                    sources = sources,
                    engine = "Google Search"
                )
            }
        }

        if (blockReason != null || finishReason != null || promptFeedback != null || candidateSafetyRatings != null || groundingMeta != null) {
            out += StreamEvent.DiagnosticsUpdate(
                finishReason = finishReason,
                finishMessage = finishMessage,
                blockReason = blockReason,
                blockReasonMessage = blockReasonMessage,
                flaggedSafetyCategories = flaggedCategories,
                promptFeedbackJson = promptFeedback?.toString(),
                safetyRatingsJson = (candidateSafetyRatings ?: promptSafetyRatings)?.toString(),
                groundingSummaryJson = groundingMeta?.toString()
            )
        }

        val usageMeta = obj["usageMetadata"]?.let { runCatching { it.jsonObject }.getOrNull() }
        if (usageMeta != null) {
            out += StreamEvent.MetadataUpdate(
                usage = MessageUsage(
                    promptTokens = usageMeta["promptTokenCount"]?.jsonPrimitive?.intOrNull,
                    completionTokens = usageMeta["candidatesTokenCount"]?.jsonPrimitive?.intOrNull,
                    cachedTokens = usageMeta["cachedContentTokenCount"]?.jsonPrimitive?.intOrNull,
                    reasoningTokens = usageMeta["thoughtsTokenCount"]?.jsonPrimitive?.intOrNull,
                    totalTokens = usageMeta["totalTokenCount"]?.jsonPrimitive?.intOrNull,
                    actualProvider = fallbackProvider ?: "Google AI Studio"
                ),
                actualProvider = fallbackProvider ?: "Google AI Studio"
            )
        }
        return out
    }

    suspend fun fetchModels(provider: ProviderEntity): Result<List<FetchedModel>> = withContext(Dispatchers.IO) {
        runCatching {
            val type = runCatching { ProviderType.valueOf(provider.type) }.getOrDefault(ProviderType.OPENAI_COMPAT)
            val base = provider.baseUrl.trim().trimEnd('/')
            val reqBuilder = Request.Builder()

            if (type == ProviderType.GOOGLE_AI_STUDIO) {
                reqBuilder.url("$base/v1beta/models")
                if (provider.apiKey.isNotBlank()) {
                    reqBuilder.header("x-goog-api-key", provider.apiKey.trim())
                }
            } else {
                reqBuilder.url("$base/models")
                if (provider.apiKey.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${provider.apiKey.trim()}")
                }
            }

            client.newCall(reqBuilder.get().build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${resp.message}")
                }
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).jsonObject
                if (type == ProviderType.GOOGLE_AI_STUDIO) {
                    val arr = root["models"]?.jsonArray.orEmpty()
                    arr.mapNotNull { el ->
                        val o = el.jsonObject
                        val rawName = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val id = rawName.removePrefix("models/")
                        val display = o["displayName"]?.jsonPrimitive?.contentOrNull ?: id
                        val ctx = o["inputTokenLimit"]?.jsonPrimitive?.intOrNull
                        FetchedModel(id = id, displayName = display, contextLength = ctx)
                    }
                } else {
                    val arr = root["data"]?.jsonArray.orEmpty()
                    arr.mapNotNull { el ->
                        val o = el.jsonObject
                        val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val display = o["name"]?.jsonPrimitive?.contentOrNull ?: id
                        val ctx = o["context_length"]?.jsonPrimitive?.intOrNull
                        FetchedModel(id = id, displayName = display, contextLength = ctx)
                    }.sortedBy { it.id }
                }
            }
        }
    }
}

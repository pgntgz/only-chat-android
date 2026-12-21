package dev.onlychat.app.api

import dev.onlychat.app.data.db.ProviderEntity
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
    data class Completed(val statusCode: Int) : StreamEvent
    data class Error(val message: String, val statusCode: Int? = null) : StreamEvent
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
            requestBody = built.bodyJson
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

                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty().take(2000)
                    emit(StreamEvent.Error("HTTP $code: ${errBody.ifBlank { resp.message }}", code))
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
                    emit(StreamEvent.Completed(code))
                    return@flow
                }

                val source = resp.body?.source() ?: run {
                    emit(StreamEvent.Error("响应体为空", code))
                    return@flow
                }

                var detectedProvider = actualProviderHeader
                val sseAccumulator = SseEventAccumulator()
                var done = false

                suspend fun dispatchPayload(rawPayload: String) {
                    val trimmed = rawPayload.trim()
                    if (trimmed == "[DONE]") {
                        done = true
                        return
                    }
                    if (trimmed.isEmpty()) return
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
                emit(StreamEvent.Completed(code))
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
        val delta = choices?.firstOrNull()?.let { runCatching { it.jsonObject["delta"]?.jsonObject }.getOrNull() }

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
        }

        val usage = parseOpenAiUsage(obj, providerName)
        if (usage != null || !providerName.isNullOrBlank()) {
            out += StreamEvent.MetadataUpdate(usage = usage, actualProvider = providerName)
        }
        return out
    }

    private fun parseOpenAiNonStreaming(obj: JsonObject, fallbackProvider: String?): List<StreamEvent> {
        val out = mutableListOf<StreamEvent>()
        val providerName = obj["provider"]?.jsonPrimitive?.contentOrNull ?: fallbackProvider
        val choices = obj["choices"]?.let { runCatching { it.jsonArray }.getOrNull() }
        val msg = choices?.firstOrNull()?.let { runCatching { it.jsonObject["message"]?.jsonObject }.getOrNull() }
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
        }
        val usage = parseOpenAiUsage(obj, providerName)
        if (usage != null || !providerName.isNullOrBlank()) {
            out += StreamEvent.MetadataUpdate(usage = usage, actualProvider = providerName)
        }
        return out
    }

    private fun parseOpenAiUsage(obj: JsonObject, providerName: String?): MessageUsage? {
        val usageObj = obj["usage"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
        val promptDetails = usageObj["prompt_tokens_details"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val completionDetails = usageObj["completion_tokens_details"]?.let { runCatching { it.jsonObject }.getOrNull() }
        return MessageUsage(
            promptTokens = usageObj["prompt_tokens"]?.jsonPrimitive?.intOrNull,
            completionTokens = usageObj["completion_tokens"]?.jsonPrimitive?.intOrNull,
            totalTokens = usageObj["total_tokens"]?.jsonPrimitive?.intOrNull,
            cachedTokens = promptDetails?.get("cached_tokens")?.jsonPrimitive?.intOrNull,
            reasoningTokens = completionDetails?.get("reasoning_tokens")?.jsonPrimitive?.intOrNull,
            actualProvider = providerName
        )
    }

    private fun parseGeminiChunk(obj: JsonObject, fallbackProvider: String?): List<StreamEvent> {
        val out = mutableListOf<StreamEvent>()
        val candidates = obj["candidates"]?.let { runCatching { it.jsonArray }.getOrNull() }
        val parts = candidates?.firstOrNull()
            ?.let { runCatching { it.jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray }.getOrNull() }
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

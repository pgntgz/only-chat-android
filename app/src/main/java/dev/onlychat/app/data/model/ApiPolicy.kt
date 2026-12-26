package dev.onlychat.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
enum class ProviderType(val label: String, val defaultBaseUrl: String, val description: String) {
    OPENROUTER(
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        description = "聚合路由平台，支持 :floor / :nitro / :exacto 后缀与 provider 对象策略"
    ),
    NANOGPT(
        label = "NanoGPT",
        defaultBaseUrl = "https://api.nano-gpt.com/api/v1",
        description = "聚合平台，支持路由/思考后缀、X-Provider 头与多种推理端点"
    ),
    GOOGLE_AI_STUDIO(
        label = "Google AI Studio",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        description = "Gemini 原生 REST API，完整支持 thinkingConfig、安全阈值与原生搜索"
    ),
    OPENAI_COMPAT(
        label = "OpenAI 兼容",
        defaultBaseUrl = "https://api.openai.com/v1",
        description = "任意兼容 /chat/completions 的服务端点，支持自定义请求头与 extra_body"
    )
}

@Serializable
enum class OpenRouterSuffix(val wire: String, val label: String, val description: String) {
    NONE("", "默认", "按 OpenRouter 默认均衡策略路由"),
    FLOOR(":floor", "便宜优先", "路由到当前最低价的提供商 (:floor)"),
    NITRO(":nitro", "极速优先", "按吞吐量与低延迟排序 (:nitro)"),
    EXACTO(":exacto", "质量优先", "按工具调用可靠性与质量排序 (:exacto)")
}

@Serializable
enum class OpenRouterSort(val wire: String, val label: String, val description: String) {
    NONE("", "默认", "不强制指定 provider.sort"),
    PRICE("price", "价格", "优先最低单价 (price)"),
    THROUGHPUT("throughput", "吞吐量", "优先最高 tok/s (throughput)"),
    LATENCY("latency", "延迟", "优先最低首字延迟 (latency)")
}

@Serializable
enum class OpenRouterDataCollection(val wire: String, val label: String, val description: String) {
    DEFAULT("", "默认", "不限制提供商的数据留存策略"),
    DENY("deny", "禁止留存", "仅路由到承诺不存储用户数据的提供商 (deny)"),
    ALLOW("allow", "允许", "显式允许数据收集策略 (allow)")
}

@Serializable
data class OpenRouterPolicy(
    val suffix: OpenRouterSuffix = OpenRouterSuffix.NONE,
    val webSearch: Boolean = false,
    val order: List<String> = emptyList(),
    val only: List<String> = emptyList(),
    val ignore: List<String> = emptyList(),
    val allowFallbacks: Boolean? = null,
    val requireParameters: Boolean? = null,
    val zdr: Boolean? = null,
    val sort: OpenRouterSort = OpenRouterSort.NONE,
    val dataCollection: OpenRouterDataCollection = OpenRouterDataCollection.DEFAULT,
    val quantizations: List<String> = emptyList(),
    val reasoningEffort: String? = null, // "none" | "minimal" | "low" | "medium" | "high" | "xhigh" | "max"
    val reasoningMaxTokens: Int? = null,
    val reasoningExclude: Boolean? = null,
    val middleOutTransform: Boolean = false
)

@Serializable
enum class NanoGptRoutingSuffix(val wire: String, val label: String, val description: String) {
    NONE("", "默认", "使用 NanoGPT 默认路由"),
    FLOOR(":floor", "便宜优先", "路由到最便宜的可用提供商 (:floor)"),
    FAST(":fast", "快速优先", "路由到预计完成最快的提供商 (:fast)"),
    THROUGHPUT(":throughput", "高吞吐", "优先最高生成速度 TPS (:throughput)"),
    LATENCY(":latency", "低延迟", "优先最低首字延迟 TTFT (:latency)"),
    OFFICIAL(":official", "官方直连", "强制走模型官方提供商路线 (:official)"),
    TOOLS(":tools", "支持工具", "仅路由到支持工具调用的端点 (:tools)")
}

@Serializable
enum class NanoGptThinkingMode(val label: String, val description: String) {
    DEFAULT("默认", "不附加思考相关后缀"),
    THINKING("启用思考 (:thinking)", "显式路由到思考模式变体"),
    REASONING_EXCLUDE("隐藏思考 (:reasoning-exclude)", "服务端剥离思考内容不返回")
}

@Serializable
enum class NanoGptEndpointMode(val path: String, val label: String, val description: String) {
    STANDARD("/chat/completions", "标准 (/v1)", "标准分离字段 reasoning + content"),
    LEGACY("/v1legacy/chat/completions", "兼容 (/v1legacy)", "使用旧版 reasoning_content 字段"),
    THINKING_MERGED("/v1thinking/chat/completions", "合并 (/v1thinking)", "将思考过程合并进正文流")
}

@Serializable
data class NanoGptPolicy(
    val routingSuffix: NanoGptRoutingSuffix = NanoGptRoutingSuffix.NONE,
    val thinkingMode: NanoGptThinkingMode = NanoGptThinkingMode.DEFAULT,
    val reasoningEffort: String? = null, // "none" | "low" | "medium" | "high" | "xhigh" | "max"
    val online: Boolean = false,
    val xProvider: String? = null,
    val endpointMode: NanoGptEndpointMode = NanoGptEndpointMode.STANDARD
)

@Serializable
enum class GeminiThinkingMode(val label: String, val description: String) {
    AUTO("自动", "不发送 thinkingConfig，使用模型默认行为"),
    LEVEL("思考等级 (Gemini 3/4)", "使用 thinkingLevel（不可与 budget 同时传）"),
    BUDGET("思考预算 (Gemini 2.5)", "使用 thinkingBudget token 上限（不可与 level 同时传）")
}

@Serializable
enum class GeminiSafetyPreset(val label: String, val description: String) {
    DEFAULT("默认", "不覆写安全阈值，交由服务端决定"),
    OFF("全部关闭 (OFF)", "所有危害类别均设为 OFF（部分模型/区域可能限制）"),
    BLOCK_ONLY_HIGH("仅高危拦截", "所有危害类别设为 BLOCK_ONLY_HIGH")
}

@Serializable
data class GeminiPolicy(
    val thinkingMode: GeminiThinkingMode = GeminiThinkingMode.AUTO,
    val thinkingLevel: String = "medium", // "minimal" | "low" | "medium" | "high"
    val thinkingBudget: Int = 2048,
    val includeThoughts: Boolean = true,
    val safetyPreset: GeminiSafetyPreset = GeminiSafetyPreset.OFF,
    val googleSearch: Boolean = false,
    val urlContext: Boolean = false,
    val codeExecution: Boolean = false,
    val responseMimeType: String? = null
)

@Serializable
enum class AnthropicCacheMode(val label: String, val description: String) {
    OFF("关闭", "不注入显式 cache_control 断点"),
    SYSTEM_ONLY("仅系统提示词", "为 system 消息注入 ephemeral 缓存断点"),
    SYSTEM_AND_RECENT("系统 + 历史断点", "为 system 与倒数第二轮历史注入缓存断点，最大化多轮命中率")
}

@Serializable
data class PromptCachePolicy(
    val anthropicCacheMode: AnthropicCacheMode = AnthropicCacheMode.OFF,
    val anthropicExtendedTtl: Boolean = false,
    val openAiCacheKeyEnabled: Boolean = false,
    val openAiCacheRetention24h: Boolean = false
)

@Serializable
data class ApiPolicy(
    val stream: Boolean? = null,
    val temperature: Double? = null,
    val topP: Double? = null,
    val topK: Int? = null,
    val maxTokens: Int? = null,
    val presencePenalty: Double? = null,
    val frequencyPenalty: Double? = null,
    val seed: Int? = null,
    val stopSequences: List<String>? = null,
    val autoMinThinking: Boolean? = null,
    val openRouter: OpenRouterPolicy = OpenRouterPolicy(),
    val nanoGpt: NanoGptPolicy = NanoGptPolicy(),
    val gemini: GeminiPolicy = GeminiPolicy(),
    val promptCache: PromptCachePolicy = PromptCachePolicy(),
    val customHeaders: Map<String, String> = emptyMap(),
    val extraBodyJson: String = ""
) {
    fun summaryChips(providerType: ProviderType): List<String> {
        val chips = mutableListOf<String>()
        if (autoMinThinking == true) chips += "最低思考"
        when (providerType) {
            ProviderType.OPENROUTER -> {
                if (openRouter.suffix != OpenRouterSuffix.NONE) {
                    chips += "${openRouter.suffix.label} ${openRouter.suffix.wire}"
                }
                if (openRouter.only.isNotEmpty()) {
                    chips += "仅: ${openRouter.only.joinToString(",")}"
                } else if (openRouter.order.isNotEmpty()) {
                    chips += "顺序: ${openRouter.order.joinToString(">")}"
                }
                if (openRouter.webSearch) chips += "联网搜索"
                if (!openRouter.reasoningEffort.isNullOrBlank()) chips += "思考: ${openRouter.reasoningEffort}"
                if (openRouter.reasoningMaxTokens != null) chips += "思考≤${openRouter.reasoningMaxTokens}"
                if (openRouter.zdr == true) chips += "ZDR"
                if (openRouter.dataCollection == OpenRouterDataCollection.DENY) chips += "禁留存"
            }
            ProviderType.NANOGPT -> {
                if (nanoGpt.routingSuffix != NanoGptRoutingSuffix.NONE) {
                    chips += "${nanoGpt.routingSuffix.label} ${nanoGpt.routingSuffix.wire}"
                }
                if (nanoGpt.thinkingMode != NanoGptThinkingMode.DEFAULT) {
                    chips += nanoGpt.thinkingMode.label
                }
                if (!nanoGpt.reasoningEffort.isNullOrBlank()) chips += "思考: ${nanoGpt.reasoningEffort}"
                if (nanoGpt.online) chips += "联网 :online"
                if (!nanoGpt.xProvider.isNullOrBlank()) chips += "指定: ${nanoGpt.xProvider}"
            }
            ProviderType.GOOGLE_AI_STUDIO -> {
                when (gemini.thinkingMode) {
                    GeminiThinkingMode.LEVEL -> chips += "思考: ${gemini.thinkingLevel}"
                    GeminiThinkingMode.BUDGET -> chips += "预算: ${gemini.thinkingBudget}"
                    GeminiThinkingMode.AUTO -> Unit
                }
                if (gemini.safetyPreset != GeminiSafetyPreset.DEFAULT) chips += gemini.safetyPreset.label
                if (gemini.googleSearch) chips += "Google搜索"
                if (gemini.urlContext) chips += "URL上下文"
                if (gemini.codeExecution) chips += "代码执行"
            }
            ProviderType.OPENAI_COMPAT -> Unit
        }
        if (temperature != null) chips += "T=$temperature"
        if (maxTokens != null) chips += "Max=$maxTokens"
        if (promptCache.anthropicCacheMode != AnthropicCacheMode.OFF || promptCache.openAiCacheKeyEnabled) {
            chips += "缓存优化"
        }
        if (extraBodyJson.isNotBlank()) chips += "+JSON"
        if (customHeaders.isNotEmpty()) chips += "+${customHeaders.size}H"
        return chips
    }
}

object PolicyMerger {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun merge(vararg policies: ApiPolicy): ApiPolicy {
        var acc = ApiPolicy()
        for (p in policies) {
            acc = mergeTwo(acc, p)
        }
        return acc
    }

    private fun mergeTwo(base: ApiPolicy, overlay: ApiPolicy): ApiPolicy {
        val mergedExtra = mergeExtraBodyStrings(base.extraBodyJson, overlay.extraBodyJson)
        return ApiPolicy(
            stream = overlay.stream ?: base.stream,
            temperature = overlay.temperature ?: base.temperature,
            topP = overlay.topP ?: base.topP,
            topK = overlay.topK ?: base.topK,
            maxTokens = overlay.maxTokens ?: base.maxTokens,
            presencePenalty = overlay.presencePenalty ?: base.presencePenalty,
            frequencyPenalty = overlay.frequencyPenalty ?: base.frequencyPenalty,
            seed = overlay.seed ?: base.seed,
            stopSequences = overlay.stopSequences ?: base.stopSequences,
            autoMinThinking = overlay.autoMinThinking ?: base.autoMinThinking,
            openRouter = OpenRouterPolicy(
                suffix = if (overlay.openRouter.suffix != OpenRouterSuffix.NONE) overlay.openRouter.suffix else base.openRouter.suffix,
                webSearch = overlay.openRouter.webSearch || base.openRouter.webSearch,
                order = overlay.openRouter.order.ifEmpty { base.openRouter.order },
                only = overlay.openRouter.only.ifEmpty { base.openRouter.only },
                ignore = overlay.openRouter.ignore.ifEmpty { base.openRouter.ignore },
                allowFallbacks = overlay.openRouter.allowFallbacks ?: base.openRouter.allowFallbacks,
                requireParameters = overlay.openRouter.requireParameters ?: base.openRouter.requireParameters,
                zdr = overlay.openRouter.zdr ?: base.openRouter.zdr,
                sort = if (overlay.openRouter.sort != OpenRouterSort.NONE) overlay.openRouter.sort else base.openRouter.sort,
                dataCollection = if (overlay.openRouter.dataCollection != OpenRouterDataCollection.DEFAULT) overlay.openRouter.dataCollection else base.openRouter.dataCollection,
                quantizations = overlay.openRouter.quantizations.ifEmpty { base.openRouter.quantizations },
                reasoningEffort = overlay.openRouter.reasoningEffort ?: base.openRouter.reasoningEffort,
                reasoningMaxTokens = overlay.openRouter.reasoningMaxTokens ?: base.openRouter.reasoningMaxTokens,
                reasoningExclude = overlay.openRouter.reasoningExclude ?: base.openRouter.reasoningExclude,
                middleOutTransform = overlay.openRouter.middleOutTransform || base.openRouter.middleOutTransform
            ),
            nanoGpt = NanoGptPolicy(
                routingSuffix = if (overlay.nanoGpt.routingSuffix != NanoGptRoutingSuffix.NONE) overlay.nanoGpt.routingSuffix else base.nanoGpt.routingSuffix,
                thinkingMode = if (overlay.nanoGpt.thinkingMode != NanoGptThinkingMode.DEFAULT) overlay.nanoGpt.thinkingMode else base.nanoGpt.thinkingMode,
                reasoningEffort = overlay.nanoGpt.reasoningEffort ?: base.nanoGpt.reasoningEffort,
                online = overlay.nanoGpt.online || base.nanoGpt.online,
                xProvider = overlay.nanoGpt.xProvider?.takeIf { it.isNotBlank() } ?: base.nanoGpt.xProvider,
                endpointMode = if (overlay.nanoGpt.endpointMode != NanoGptEndpointMode.STANDARD) overlay.nanoGpt.endpointMode else base.nanoGpt.endpointMode
            ),
            gemini = GeminiPolicy(
                thinkingMode = if (overlay.gemini.thinkingMode != GeminiThinkingMode.AUTO) overlay.gemini.thinkingMode else base.gemini.thinkingMode,
                thinkingLevel = if (overlay.gemini.thinkingMode == GeminiThinkingMode.LEVEL) overlay.gemini.thinkingLevel else base.gemini.thinkingLevel,
                thinkingBudget = if (overlay.gemini.thinkingMode == GeminiThinkingMode.BUDGET) overlay.gemini.thinkingBudget else base.gemini.thinkingBudget,
                includeThoughts = overlay.gemini.includeThoughts,
                safetyPreset = if (overlay.gemini.safetyPreset != GeminiSafetyPreset.DEFAULT) overlay.gemini.safetyPreset else base.gemini.safetyPreset,
                googleSearch = overlay.gemini.googleSearch || base.gemini.googleSearch,
                urlContext = overlay.gemini.urlContext || base.gemini.urlContext,
                codeExecution = overlay.gemini.codeExecution || base.gemini.codeExecution,
                responseMimeType = overlay.gemini.responseMimeType?.takeIf { it.isNotBlank() } ?: base.gemini.responseMimeType
            ),
            promptCache = PromptCachePolicy(
                anthropicCacheMode = if (overlay.promptCache.anthropicCacheMode != AnthropicCacheMode.OFF) {
                    overlay.promptCache.anthropicCacheMode
                } else {
                    base.promptCache.anthropicCacheMode
                },
                anthropicExtendedTtl = overlay.promptCache.anthropicExtendedTtl || base.promptCache.anthropicExtendedTtl,
                openAiCacheKeyEnabled = overlay.promptCache.openAiCacheKeyEnabled || base.promptCache.openAiCacheKeyEnabled,
                openAiCacheRetention24h = overlay.promptCache.openAiCacheRetention24h || base.promptCache.openAiCacheRetention24h
            ),
            customHeaders = base.customHeaders + overlay.customHeaders,
            extraBodyJson = mergedExtra
        )
    }

    private fun mergeExtraBodyStrings(baseRaw: String, overlayRaw: String): String {
        val baseTrim = baseRaw.trim()
        val overTrim = overlayRaw.trim()
        if (baseTrim.isEmpty()) return overTrim
        if (overTrim.isEmpty()) return baseTrim
        val baseObj = parseJsonObjectOrNull(baseTrim) ?: return overTrim
        val overObj = parseJsonObjectOrNull(overTrim) ?: return baseTrim
        return deepMergeJson(baseObj, overObj).toString()
    }

    fun parseJsonObjectOrNull(raw: String): JsonObject? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
    }

    fun deepMergeJson(base: JsonObject, overlay: JsonObject): JsonObject {
        val result = base.toMutableMap()
        for ((key, value) in overlay) {
            val existing = result[key]
            result[key] = if (existing is JsonObject && value is JsonObject) {
                deepMergeJson(existing, value)
            } else {
                value
            }
        }
        return JsonObject(result)
    }

    fun parseCsv(raw: String): List<String> =
        raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun maskSecret(value: String): String {
        if (value.isBlank()) return ""
        return if (value.length <= 10) "••••••" else "${value.take(6)}••••${value.takeLast(4)}"
    }

    private val exactSensitiveHeaders = setOf(
        "authorization",
        "proxy-authorization",
        "x-goog-api-key",
        "api-key",
        "x-api-key",
        "cookie",
        "set-cookie"
    )

    private val sensitiveHeaderSubstrings = listOf(
        "auth", "key", "token", "secret", "cookie"
    )

    private val sensitiveUrlParamRegex = Regex(
        pattern = """([?&](?:key|api_key|apikey|token|access_token)=)([^&#]*)""",
        option = RegexOption.IGNORE_CASE
    )

    private val wireTraceJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; isLenient = true }

    fun redactHeaders(headers: Map<String, String>): Map<String, String> =
        headers.mapValues { (k, v) ->
            val lower = k.lowercase()
            val isSensitive = lower in exactSensitiveHeaders ||
                sensitiveHeaderSubstrings.any { lower.contains(it) }
            if (isSensitive) {
                if (v.startsWith("Bearer ", ignoreCase = true)) {
                    "Bearer ${maskSecret(v.substring(7))}"
                } else {
                    maskSecret(v)
                }
            } else {
                v
            }
        }

    fun redactUrlSecrets(url: String): String {
        if (url.isBlank() || !url.contains('=')) return url
        return sensitiveUrlParamRegex.replace(url) { match ->
            val prefix = match.groupValues[1]
            val value = match.groupValues[2]
            if (value.isBlank()) match.value else "$prefix${maskSecret(value)}"
        }
    }

    fun redactWireTraceJson(rawJson: String): String {
        if (rawJson.isBlank()) return rawJson
        runCatching {
            val trace = wireTraceJson.decodeFromString<WireTrace>(rawJson)
            val redacted = trace.copy(
                url = redactUrlSecrets(trace.url),
                requestHeaders = redactHeaders(trace.requestHeaders)
            )
            if (redacted == trace) return rawJson
            return wireTraceJson.encodeToString(WireTrace.serializer(), redacted)
        }
        return runCatching {
            val el = json.parseToJsonElement(rawJson)
            if (el !is JsonObject) return rawJson
            val map = el.toMutableMap()
            var changed = false

            val urlVal = map["url"]?.let { el -> runCatching { el.jsonPrimitive.content }.getOrNull() }
            if (urlVal != null) {
                val redactedUrl = redactUrlSecrets(urlVal)
                if (redactedUrl != urlVal) {
                    map["url"] = JsonPrimitive(redactedUrl)
                    changed = true
                }
            }

            val headersEl = map["requestHeaders"]
            if (headersEl is JsonObject) {
                val rawMap = headersEl.mapValues { (_, v) ->
                    runCatching { v.jsonPrimitive.content }.getOrDefault(v.toString())
                }
                val redactedMap = redactHeaders(rawMap)
                if (redactedMap != rawMap) {
                    map["requestHeaders"] = JsonObject(
                        redactedMap.mapValues { (_, v) -> JsonPrimitive(v) }
                    )
                    changed = true
                }
            }

            if (!changed) rawJson else JsonObject(map).toString()
        }.getOrDefault(rawJson)
    }

    private val dataUriBase64Regex = Regex("""data:([a-zA-Z0-9.+/-]+);base64,[A-Za-z0-9+/=]{256,}""")
    private val inlineDataFieldRegex = Regex("""("data"\s*:\s*")([A-Za-z0-9+/=]{512,})(")""")

    /**
     * Replaces huge inline Base64 attachment payloads in persisted WireTrace request bodies
     * with compact human-readable placeholders so DB size & Wire Inspector stay snappy.
     * Never mutates the actual HTTP request sent over the wire.
     */
    fun stripBase64ForWireTrace(rawBodyJson: String): String {
        if (rawBodyJson.length < 512) return rawBodyJson
        var out = dataUriBase64Regex.replace(rawBodyJson) { m ->
            val mime = m.groupValues[1]
            val approxKb = ((m.value.length * 3) / 4) / 1024
            "[Base64 $mime omitted, ~${approxKb.coerceAtLeast(1)} KB]"
        }
        out = inlineDataFieldRegex.replace(out) { m ->
            val approxKb = ((m.groupValues[2].length * 3) / 4) / 1024
            "${m.groupValues[1]}[Base64 binary omitted, ~${approxKb.coerceAtLeast(1)} KB]${m.groupValues[3]}"
        }
        return out
    }
}

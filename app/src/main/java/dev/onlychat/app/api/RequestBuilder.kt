package dev.onlychat.app.api

import dev.onlychat.app.data.model.AnthropicCacheMode
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.GeminiSafetyPreset
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.MinThinkingSpec
import dev.onlychat.app.data.model.NanoGptEndpointMode
import dev.onlychat.app.data.model.NanoGptRoutingSuffix
import dev.onlychat.app.data.model.NanoGptThinkingMode
import dev.onlychat.app.data.model.OpenRouterDataCollection
import dev.onlychat.app.data.model.OpenRouterSort
import dev.onlychat.app.data.model.OpenRouterSuffix
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.prefs.AttachmentStorage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class ChatTurn(
    val role: String,
    val parts: List<MessagePart>
)

data class BuiltRequest(
    val url: String,
    val method: String = "POST",
    val headers: Map<String, String>,
    val bodyJson: String,
    val effectiveModelId: String,
    val isStreaming: Boolean
)

object RequestBuilder {

    private val prettyJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    fun buildRequest(
        providerType: ProviderType,
        baseUrl: String,
        apiKey: String,
        baseModelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        policy: ApiPolicy,
        minThinkingOverride: MinThinkingSpec? = null,
        providerId: String = providerType.name,
        conversationId: String? = null
    ): BuiltRequest {
        return when (providerType) {
            ProviderType.GOOGLE_AI_STUDIO -> buildGeminiNativeRequest(
                baseUrl = baseUrl,
                apiKey = apiKey,
                baseModelId = baseModelId,
                systemPrompt = systemPrompt,
                turns = turns,
                policy = policy,
                minThinkingOverride = minThinkingOverride,
                providerId = providerId
            )
            ProviderType.OPENROUTER,
            ProviderType.NANOGPT,
            ProviderType.OPENAI_COMPAT -> buildOpenAiCompatRequest(
                providerType = providerType,
                baseUrl = baseUrl,
                apiKey = apiKey,
                baseModelId = baseModelId,
                systemPrompt = systemPrompt,
                turns = turns,
                policy = policy,
                minThinkingOverride = minThinkingOverride,
                providerId = providerId,
                conversationId = conversationId
            )
        }
    }

    fun computeEffectiveModelId(
        providerType: ProviderType,
        baseModelId: String,
        policy: ApiPolicy,
        minThinkingOverride: MinThinkingSpec? = null,
        providerId: String = providerType.name
    ): String {
        val cleanBase = baseModelId.trim()
        return when (providerType) {
            ProviderType.OPENROUTER -> buildString {
                append(cleanBase)
                val suffix = policy.openRouter.suffix
                if (suffix != OpenRouterSuffix.NONE && !cleanBase.endsWith(suffix.wire)) {
                    append(suffix.wire)
                }
            }
            ProviderType.NANOGPT -> buildString {
                append(cleanBase)
                val ng = policy.nanoGpt
                val hasExplicitProvider = !ng.xProvider.isNullOrBlank()
                // NanoGPT forbids combining routing suffixes (:floor/:fast/...) with X-Provider
                if (!hasExplicitProvider && ng.routingSuffix != NanoGptRoutingSuffix.NONE && !cleanBase.contains(ng.routingSuffix.wire)) {
                    append(ng.routingSuffix.wire)
                }
                if (policy.autoMinThinking == true) {
                    val spec = minThinkingOverride ?: ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.NANOGPT, cleanBase, providerId)
                    if (spec is MinThinkingSpec.NanoGptEffort) {
                        append(":reasoning-effort/${spec.effort}")
                    }
                } else {
                    when (ng.thinkingMode) {
                        NanoGptThinkingMode.THINKING -> if (!cleanBase.contains(":thinking")) append(":thinking")
                        NanoGptThinkingMode.REASONING_EXCLUDE -> if (!cleanBase.contains(":reasoning-exclude")) append(":reasoning-exclude")
                        NanoGptThinkingMode.DEFAULT -> Unit
                    }
                    if (!ng.reasoningEffort.isNullOrBlank()) {
                        append(":reasoning-effort/${ng.reasoningEffort.trim()}")
                    }
                }
                if (ng.online && !cleanBase.contains(":online")) {
                    append(":online")
                }
            }
            ProviderType.GOOGLE_AI_STUDIO,
            ProviderType.OPENAI_COMPAT -> cleanBase
        }
    }

    fun buildOpenAiCompatRequest(
        providerType: ProviderType,
        baseUrl: String,
        apiKey: String,
        baseModelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        policy: ApiPolicy,
        minThinkingOverride: MinThinkingSpec? = null,
        providerId: String = providerType.name,
        conversationId: String? = null
    ): BuiltRequest {
        val isStreaming = policy.stream ?: true
        val effectiveModelId = computeEffectiveModelId(providerType, baseModelId, policy, minThinkingOverride, providerId)

        val trimmedBase = baseUrl.trim().trimEnd('/')
        val url = when (providerType) {
            ProviderType.NANOGPT -> {
                val root = trimmedBase.removeSuffix("/v1")
                when (policy.nanoGpt.endpointMode) {
                    NanoGptEndpointMode.STANDARD -> "$trimmedBase/chat/completions"
                    NanoGptEndpointMode.LEGACY -> "$root/v1legacy/chat/completions"
                    NanoGptEndpointMode.THINKING_MERGED -> "$root/v1thinking/chat/completions"
                }
            }
            else -> "$trimmedBase/chat/completions"
        }

        val headers = linkedMapOf(
            "Content-Type" to "application/json",
            "Accept" to if (isStreaming) "text/event-stream" else "application/json"
        )
        if (apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer ${apiKey.trim()}"
        }
        if (providerType == ProviderType.OPENROUTER) {
            headers["X-Title"] = "OnlyChat"
        }
        if (providerType == ProviderType.NANOGPT && !policy.nanoGpt.xProvider.isNullOrBlank()) {
            headers["X-Provider"] = policy.nanoGpt.xProvider.trim()
        }
        policy.customHeaders.forEach { (k, v) ->
            if (k.isNotBlank()) headers[k.trim()] = v
        }

        val cachePolicy = policy.promptCache
        val cacheControlObj = if (cachePolicy.anthropicCacheMode != AnthropicCacheMode.OFF) {
            buildJsonObject {
                put("type", "ephemeral")
                if (cachePolicy.anthropicExtendedTtl) put("ttl", "1h")
            }
        } else null
        val recentCacheTurnIdx = if (cachePolicy.anthropicCacheMode == AnthropicCacheMode.SYSTEM_AND_RECENT && turns.size >= 2) {
            turns.lastIndex - 1
        } else -1

        val baseBody = buildJsonObject {
            put("model", effectiveModelId)
            put("stream", isStreaming)

            put("messages", buildJsonArray {
                if (systemPrompt.isNotBlank()) {
                    add(buildJsonObject {
                        put("role", MessageRole.SYSTEM)
                        if (cacheControlObj != null) {
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "text")
                                    put("text", systemPrompt)
                                    put("cache_control", cacheControlObj)
                                })
                            })
                        } else {
                            put("content", systemPrompt)
                        }
                    })
                }
                for ((turnIdx, turn) in turns.withIndex()) {
                    val baseText = turn.parts.filterIsInstance<MessagePart.Text>().joinToString("") { it.text }
                    val attachments = turn.parts.filterIsInstance<MessagePart.Attachment>()
                    if (baseText.isEmpty() && attachments.isEmpty() && turn.role != MessageRole.USER) continue
                    val attachCacheBreakpoint = cacheControlObj != null && turnIdx == recentCacheTurnIdx
                    add(buildJsonObject {
                        put("role", turn.role)
                        if (attachments.isEmpty()) {
                            if (attachCacheBreakpoint && baseText.isNotEmpty()) {
                                put("content", buildJsonArray {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", baseText)
                                        put("cache_control", cacheControlObj)
                                    })
                                })
                            } else {
                                put("content", baseText)
                            }
                        } else {
                            val textWithFiles = buildString {
                                if (baseText.isNotBlank()) append(baseText)
                                for (att in attachments) {
                                    if (AttachmentStorage.isTextAttachment(att)) {
                                        val content = AttachmentStorage.readTextContent(att.uriPath).orEmpty()
                                        if (isNotEmpty()) append("\n\n")
                                        append("【附件：").append(att.displayName).append("】\n```\n")
                                        append(content)
                                        append("\n```")
                                    } else if (!att.isImage && att.mimeType != "application/pdf") {
                                        if (isNotEmpty()) append("\n\n")
                                        append("[已附加文件：").append(att.displayName)
                                        append(" (").append(att.mimeType).append(")]")
                                    }
                                }
                            }
                            val binaryParts = attachments.filter { it.isImage || it.mimeType == "application/pdf" }
                            if (binaryParts.isEmpty()) {
                                if (attachCacheBreakpoint && textWithFiles.isNotEmpty()) {
                                    put("content", buildJsonArray {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", textWithFiles)
                                            put("cache_control", cacheControlObj)
                                        })
                                    })
                                } else {
                                    put("content", textWithFiles)
                                }
                            } else {
                                put("content", buildJsonArray {
                                    if (textWithFiles.isNotBlank()) {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", textWithFiles)
                                            if (attachCacheBreakpoint) put("cache_control", cacheControlObj)
                                        })
                                    }
                                    for (att in binaryParts) {
                                        val b64 = AttachmentStorage.readBase64(att.uriPath) ?: continue
                                        if (att.isImage) {
                                            add(buildJsonObject {
                                                put("type", "image_url")
                                                put("image_url", buildJsonObject {
                                                    put("url", "data:${att.mimeType};base64,$b64")
                                                })
                                            })
                                        } else {
                                            add(buildJsonObject {
                                                put("type", "file")
                                                put("file", buildJsonObject {
                                                    put("filename", att.displayName)
                                                    put("file_data", "data:${att.mimeType};base64,$b64")
                                                })
                                            })
                                        }
                                    }
                                })
                            }
                        }
                        if (providerType == ProviderType.OPENROUTER) {
                            val reasoningPart = turn.parts.filterIsInstance<MessagePart.Reasoning>().firstOrNull()
                            val meta = reasoningPart?.metadataJson?.let { PolicyMerger.parseJsonObjectOrNull(it) }
                            val details = meta?.get("openrouter_reasoning_details")
                            if (details != null) {
                                put("reasoning_details", details)
                            }
                        }
                    })
                }
            })

            policy.temperature?.let { put("temperature", it) }
            policy.topP?.let { put("top_p", it) }
            policy.topK?.let { put("top_k", it) }
            policy.maxTokens?.let { put("max_tokens", it) }
            policy.presencePenalty?.let { put("presence_penalty", it) }
            policy.frequencyPenalty?.let { put("frequency_penalty", it) }
            policy.seed?.let { put("seed", it) }
            policy.stopSequences?.takeIf { it.isNotEmpty() }?.let { stops ->
                put("stop", buildJsonArray { stops.forEach { add(JsonPrimitive(it)) } })
            }

            if (providerType == ProviderType.OPENROUTER) {
                val or = policy.openRouter
                val providerObj = buildJsonObject {
                    if (or.order.isNotEmpty()) put("order", buildJsonArray { or.order.forEach { add(JsonPrimitive(it)) } })
                    if (or.only.isNotEmpty()) put("only", buildJsonArray { or.only.forEach { add(JsonPrimitive(it)) } })
                    if (or.ignore.isNotEmpty()) put("ignore", buildJsonArray { or.ignore.forEach { add(JsonPrimitive(it)) } })
                    or.allowFallbacks?.let { put("allow_fallbacks", it) }
                    or.requireParameters?.let { put("require_parameters", it) }
                    or.zdr?.let { put("zdr", it) }
                    if (or.sort != OpenRouterSort.NONE) put("sort", or.sort.wire)
                    if (or.dataCollection != OpenRouterDataCollection.DEFAULT) put("data_collection", or.dataCollection.wire)
                    if (or.quantizations.isNotEmpty()) {
                        put("quantizations", buildJsonArray { or.quantizations.forEach { add(JsonPrimitive(it)) } })
                    }
                }
                if (providerObj.isNotEmpty()) put("provider", providerObj)

                val reasoningObj = buildJsonObject {
                    if (policy.autoMinThinking == true) {
                        val spec = minThinkingOverride ?: ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENROUTER, baseModelId, providerId)
                        if (spec is MinThinkingSpec.OpenRouterEffort) {
                            put("effort", spec.effort)
                        }
                    } else {
                        or.reasoningEffort?.takeIf { it.isNotBlank() }?.let { put("effort", it) }
                        or.reasoningMaxTokens?.let { put("max_tokens", it) }
                    }
                    or.reasoningExclude?.let { put("exclude", it) }
                }
                if (reasoningObj.isNotEmpty()) put("reasoning", reasoningObj)

                if (or.webSearch) {
                    put("plugins", buildJsonArray {
                        add(buildJsonObject { put("id", "web") })
                    })
                }
                if (or.middleOutTransform) {
                    put("transforms", buildJsonArray { add(JsonPrimitive("middle-out")) })
                }
            }

            if (providerType == ProviderType.NANOGPT) {
                val effort = if (policy.autoMinThinking == true) {
                    val spec = minThinkingOverride ?: ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.NANOGPT, baseModelId, providerId)
                    (spec as? MinThinkingSpec.NanoGptEffort)?.effort
                } else {
                    policy.nanoGpt.reasoningEffort
                }
                if (!effort.isNullOrBlank()) {
                    put("reasoning", buildJsonObject { put("effort", effort.trim()) })
                }
            }

            if (providerType == ProviderType.OPENAI_COMPAT) {
                val effort = if (policy.autoMinThinking == true) {
                    val spec = minThinkingOverride ?: ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.OPENAI_COMPAT, baseModelId, providerId)
                    (spec as? MinThinkingSpec.OpenRouterEffort)?.effort
                } else {
                    policy.openRouter.reasoningEffort
                }
                if (!effort.isNullOrBlank()) {
                    put("reasoning_effort", effort.trim())
                }
            }

            if (cachePolicy.openAiCacheKeyEnabled && !conversationId.isNullOrBlank()) {
                put("prompt_cache_key", "oc_${conversationId.take(28)}")
                if (cachePolicy.openAiCacheRetention24h) {
                    put("prompt_cache_retention", "24h")
                }
            }
        }

        val extraObj = PolicyMerger.parseJsonObjectOrNull(policy.extraBodyJson)
        val finalObj = if (extraObj != null) PolicyMerger.deepMergeJson(baseBody, extraObj) else baseBody

        return BuiltRequest(
            url = url,
            headers = headers,
            bodyJson = prettyJson.encodeToString(JsonObject.serializer(), finalObj),
            effectiveModelId = effectiveModelId,
            isStreaming = isStreaming
        )
    }

    fun buildGeminiNativeRequest(
        baseUrl: String,
        apiKey: String,
        baseModelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        policy: ApiPolicy,
        minThinkingOverride: MinThinkingSpec? = null,
        providerId: String = ProviderType.GOOGLE_AI_STUDIO.name
    ): BuiltRequest {
        val isStreaming = policy.stream ?: true
        val cleanModel = baseModelId.trim().removePrefix("models/")
        val trimmedBase = baseUrl.trim().trimEnd('/')
        val action = if (isStreaming) "streamGenerateContent?alt=sse" else "generateContent"
        val url = "$trimmedBase/v1beta/models/$cleanModel:$action"

        val headers = linkedMapOf(
            "Content-Type" to "application/json",
            "Accept" to if (isStreaming) "text/event-stream" else "application/json"
        )
        if (apiKey.isNotBlank()) {
            headers["x-goog-api-key"] = apiKey.trim()
        }
        policy.customHeaders.forEach { (k, v) ->
            if (k.isNotBlank()) headers[k.trim()] = v
        }

        val g = policy.gemini
        val baseBody = buildJsonObject {
            if (systemPrompt.isNotBlank()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemPrompt) })
                    })
                })
            }

            put("contents", buildJsonArray {
                for (turn in turns) {
                    val geminiRole = when (turn.role) {
                        MessageRole.ASSISTANT -> "model"
                        else -> "user"
                    }
                    val partsArr = buildJsonArray {
                        var lastSignature: String? = null
                        for (part in turn.parts) {
                            when (part) {
                                is MessagePart.Reasoning -> {
                                    val meta = part.metadataJson?.let { PolicyMerger.parseJsonObjectOrNull(it) }
                                    val sig = meta?.get("thoughtSignature")?.jsonPrimitive?.content
                                    if (!sig.isNullOrBlank()) lastSignature = sig
                                }
                                is MessagePart.Text -> {
                                    if (part.text.isNotEmpty() || geminiRole == "user") {
                                        add(buildJsonObject {
                                            put("text", part.text)
                                            val meta = part.metadataJson?.let { PolicyMerger.parseJsonObjectOrNull(it) }
                                            val sig = meta?.get("thoughtSignature")?.jsonPrimitive?.content ?: lastSignature
                                            if (!sig.isNullOrBlank() && geminiRole == "model") {
                                                put("thoughtSignature", sig)
                                                lastSignature = null
                                            }
                                        })
                                    }
                                }
                                is MessagePart.Attachment -> {
                                    if (part.isImage || part.mimeType == "application/pdf") {
                                        val b64 = AttachmentStorage.readBase64(part.uriPath)
                                        if (b64 != null) {
                                            add(buildJsonObject {
                                                put("inlineData", buildJsonObject {
                                                    put("mimeType", part.mimeType)
                                                    put("data", b64)
                                                })
                                            })
                                        }
                                    } else if (AttachmentStorage.isTextAttachment(part)) {
                                        val content = AttachmentStorage.readTextContent(part.uriPath).orEmpty()
                                        add(buildJsonObject {
                                            put("text", "【附件：${part.displayName}】\n$content")
                                        })
                                    } else {
                                        add(buildJsonObject {
                                            put("text", "[已附加文件：${part.displayName} (${part.mimeType})]")
                                        })
                                    }
                                }
                                is MessagePart.Error,
                                is MessagePart.Blocked,
                                is MessagePart.Citations,
                                is MessagePart.ResearchLog -> Unit
                            }
                        }
                    }
                    if (partsArr.isNotEmpty()) {
                        add(buildJsonObject {
                            put("role", geminiRole)
                            put("parts", partsArr)
                        })
                    }
                }
            })

            val genConfig = buildJsonObject {
                policy.temperature?.let { put("temperature", it) }
                policy.topP?.let { put("topP", it) }
                policy.topK?.let { put("topK", it) }
                policy.maxTokens?.let { put("maxOutputTokens", it) }
                policy.presencePenalty?.let { put("presencePenalty", it) }
                policy.frequencyPenalty?.let { put("frequencyPenalty", it) }
                policy.seed?.let { put("seed", it) }
                policy.stopSequences?.takeIf { it.isNotEmpty() }?.let { stops ->
                    put("stopSequences", buildJsonArray { stops.forEach { add(JsonPrimitive(it)) } })
                }
                g.responseMimeType?.takeIf { it.isNotBlank() }?.let { put("responseMimeType", it) }

                if (policy.autoMinThinking == true) {
                    val spec = minThinkingOverride ?: ThinkingCapabilityRegistry.resolveMinThinking(ProviderType.GOOGLE_AI_STUDIO, cleanModel, providerId)
                    when (spec) {
                        is MinThinkingSpec.GeminiBudget -> {
                            put("thinkingConfig", buildJsonObject {
                                put("thinkingBudget", spec.budget)
                                if (spec.budget > 0) put("includeThoughts", g.includeThoughts)
                            })
                        }
                        is MinThinkingSpec.GeminiLevel -> {
                            put("thinkingConfig", buildJsonObject {
                                put("thinkingLevel", spec.level)
                                put("includeThoughts", g.includeThoughts)
                            })
                        }
                        else -> Unit
                    }
                } else {
                    when (g.thinkingMode) {
                        GeminiThinkingMode.AUTO -> Unit
                        GeminiThinkingMode.LEVEL -> {
                            put("thinkingConfig", buildJsonObject {
                                put("thinkingLevel", g.thinkingLevel)
                                put("includeThoughts", g.includeThoughts)
                            })
                        }
                        GeminiThinkingMode.BUDGET -> {
                            put("thinkingConfig", buildJsonObject {
                                put("thinkingBudget", g.thinkingBudget)
                                put("includeThoughts", g.includeThoughts)
                            })
                        }
                    }
                }
            }
            if (genConfig.isNotEmpty()) put("generationConfig", genConfig)

            if (g.safetyPreset != GeminiSafetyPreset.DEFAULT) {
                val threshold = when (g.safetyPreset) {
                    GeminiSafetyPreset.OFF -> "OFF"
                    GeminiSafetyPreset.BLOCK_ONLY_HIGH -> "BLOCK_ONLY_HIGH"
                    GeminiSafetyPreset.DEFAULT -> ""
                }
                val categories = listOf(
                    "HARM_CATEGORY_HARASSMENT",
                    "HARM_CATEGORY_HATE_SPEECH",
                    "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                    "HARM_CATEGORY_DANGEROUS_CONTENT"
                )
                put("safetySettings", buildJsonArray {
                    for (cat in categories) {
                        add(buildJsonObject {
                            put("category", cat)
                            put("threshold", threshold)
                        })
                    }
                })
            }

            val toolsArr = buildJsonArray {
                if (g.googleSearch) add(buildJsonObject { put("googleSearch", buildJsonObject {}) })
                if (g.urlContext) add(buildJsonObject { put("urlContext", buildJsonObject {}) })
                if (g.codeExecution) add(buildJsonObject { put("codeExecution", buildJsonObject {}) })
            }
            if (toolsArr.isNotEmpty()) put("tools", toolsArr)
        }

        val extraObj = PolicyMerger.parseJsonObjectOrNull(policy.extraBodyJson)
        val finalObj = if (extraObj != null) PolicyMerger.deepMergeJson(baseBody, extraObj) else baseBody

        return BuiltRequest(
            url = url,
            headers = headers,
            bodyJson = prettyJson.encodeToString(JsonObject.serializer(), finalObj),
            effectiveModelId = cleanModel,
            isStreaming = isStreaming
        )
    }
}

package dev.onlychat.app.ui.inspector

import dev.onlychat.app.data.model.WireTrace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class PlainParamItem(
    val label: String,
    val value: String,
    val detail: String? = null,
    val expandableBody: String? = null,
    val badge: String? = null
)

data class PlainParamSection(
    val title: String,
    val items: List<PlainParamItem>
)

data class WireResponseFrame(
    val index: Int,
    val rawText: String,
    val parsedJson: JsonElement?,
    val prettyText: String
)

enum class JsonNodeKind {
    OBJECT, ARRAY, STRING, LONG_STRING, NUMBER, BOOLEAN, NULL
}

data class JsonTreeRow(
    val path: String,
    val depth: Int,
    val keyLabel: String?,
    val kind: JsonNodeKind,
    val summaryValue: String,
    val fullDecodedValue: String,
    val isExpandable: Boolean,
    val isExpanded: Boolean
)

object WireTraceFormatter {

    val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val knownTopRequestKeys = setOf(
        "model", "stream", "messages", "contents", "systemInstruction", "generationConfig",
        "safetySettings", "tools", "temperature", "top_p", "top_k", "max_tokens",
        "presence_penalty", "frequency_penalty", "seed", "stop", "provider",
        "reasoning", "reasoning_effort", "plugins", "transforms", "prompt_cache_key",
        "prompt_cache_retention"
    )

    fun parseJsonOrNull(raw: String?): JsonElement? {
        if (raw.isNullOrBlank()) return null
        return runCatching { prettyJson.parseToJsonElement(raw.trim()) }.getOrNull()
    }

    fun prettyPrintOrRaw(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val parsed = parseJsonOrNull(raw) ?: return raw
        return runCatching { prettyJson.encodeToString(JsonElement.serializer(), parsed) }.getOrDefault(raw)
    }

    /**
     * Splits rawResponseTail (which joins multiple SSE JSON payloads with "\n---\n")
     * and parses each frame independently so a left-truncated first frame never breaks later frames.
     */
    fun parseRawResponseFrames(rawTail: String?): List<WireResponseFrame> {
        if (rawTail.isNullOrBlank()) return emptyList()
        val chunks = rawTail.split("\n---\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return chunks.mapIndexed { idx, chunk ->
            val parsed = parseJsonOrNull(chunk)
            val pretty = if (parsed != null) {
                runCatching { prettyJson.encodeToString(JsonElement.serializer(), parsed) }.getOrDefault(chunk)
            } else {
                chunk
            }
            WireResponseFrame(
                index = idx + 1,
                rawText = chunk,
                parsedJson = parsed,
                prettyText = pretty
            )
        }
    }

    fun formatRawResponseSummaryPretty(trace: WireTrace): String {
        return buildString {
            appendLine("HTTP Status: ${trace.responseStatus ?: "N/A"}")
            if (!trace.actualProvider.isNullOrBlank()) appendLine("Actual Provider: ${trace.actualProvider}")
            if (!trace.finishReason.isNullOrBlank()) appendLine("Finish Reason: ${trace.finishReason}")
            trace.usage?.let { u ->
                appendLine()
                appendLine("=== Usage & Prompt Cache ===")
                u.promptTokens?.let { appendLine("Prompt Tokens: $it") }
                u.cachedTokens?.let { c ->
                    val pct = u.promptTokens?.takeIf { it > 0 }?.let { " (${(c * 100L / it).coerceIn(0, 100)}%)" }.orEmpty()
                    appendLine("Cache Read Tokens: $c$pct")
                }
                u.cacheCreationTokens?.let { appendLine("Cache Write Tokens: $it") }
                u.completionTokens?.let { appendLine("Completion Tokens: $it") }
                u.reasoningTokens?.let { appendLine("Reasoning Tokens: $it") }
                u.ttftMs?.let { appendLine("TTFT: $it ms") }
                u.totalMs?.let { appendLine("Total Time: ${String.format("%.2f", it / 1000.0)} s") }
            }
            if (!trace.errorMessage.isNullOrBlank()) {
                appendLine()
                appendLine("=== Error ===")
                appendLine(trace.errorMessage)
            }
            if (!trace.promptFeedbackJson.isNullOrBlank()) {
                appendLine()
                appendLine("=== Prompt Feedback ===")
                appendLine(prettyPrintOrRaw(trace.promptFeedbackJson))
            }
            if (!trace.safetyRatingsJson.isNullOrBlank()) {
                appendLine()
                appendLine("=== Safety Ratings ===")
                appendLine(prettyPrintOrRaw(trace.safetyRatingsJson))
            }
            if (!trace.groundingSummaryJson.isNullOrBlank()) {
                appendLine()
                appendLine("=== Grounding / Search Metadata ===")
                appendLine(prettyPrintOrRaw(trace.groundingSummaryJson))
            }
            if (!trace.responseHeaders.isNullOrEmpty()) {
                appendLine()
                appendLine("=== Response Headers ===")
                trace.responseHeaders.forEach { (k, v) -> appendLine("$k: $v") }
            }
            val frames = parseRawResponseFrames(trace.rawResponseTail)
            if (frames.isNotEmpty()) {
                appendLine()
                appendLine("=== Raw Response Frames (${frames.size}) ===")
                frames.forEach { f ->
                    appendLine("-- Frame #${f.index} --")
                    appendLine(f.prettyText)
                }
            }
        }.trim()
    }

    // -------------------------------------------------------------------------
    // Plain-Language Translator (Mode 1: 大白话解读)
    // -------------------------------------------------------------------------

    fun explainRequestPlainLanguage(trace: WireTrace): List<PlainParamSection> {
        val root = parseJsonOrNull(trace.requestBody) as? JsonObject
            ?: return listOf(
                PlainParamSection(
                    title = "原始请求",
                    items = listOf(PlainParamItem("内容", "非 JSON 请求体（${trace.requestBody.length} 字符）", expandableBody = trace.requestBody))
                )
            )

        val sections = mutableListOf<PlainParamSection>()
        val isGemini = root.containsKey("contents") || root.containsKey("generationConfig") || trace.url.contains("generateContent")

        // 1. Model & Routing
        val modelItems = mutableListOf<PlainParamItem>()
        val modelId = root["model"]?.jsonPrimitive?.contentOrNull
            ?: Regex("""/models/([^:?/]+)""").find(trace.url)?.groupValues?.getOrNull(1)
        if (!modelId.isNullOrBlank()) {
            val suffixHints = buildList {
                if (modelId.contains(":floor")) add("便宜优先路由 (:floor)")
                if (modelId.contains(":nitro")) add("极速吞吐路由 (:nitro)")
                if (modelId.contains(":exacto")) add("高质量路由 (:exacto)")
                if (modelId.contains(":fast")) add("快速响应路由 (:fast)")
                if (modelId.contains(":throughput")) add("高吞吐路由 (:throughput)")
                if (modelId.contains(":latency")) add("低首字延迟 (:latency)")
                if (modelId.contains(":official")) add("强制官方源 (:official)")
                if (modelId.contains(":online")) add("平台联网搜索 (:online)")
                if (modelId.contains(":thinking")) add("启用思考变体 (:thinking)")
                if (modelId.contains(":reasoning-exclude")) add("隐藏思考输出 (:reasoning-exclude)")
            }
            modelItems += PlainParamItem(
                label = "实际发送模型 ID",
                value = modelId,
                detail = suffixHints.takeIf { it.isNotEmpty() }?.joinToString(" · ")
            )
        }
        val streamVal = root["stream"]?.jsonPrimitive?.booleanOrNull
            ?: trace.url.contains("streamGenerateContent")
        modelItems += PlainParamItem(
            label = "传输模式",
            value = if (streamVal) "流式输出 (SSE)" else "一次性非流式返回"
        )
        trace.requestHeaders.entries.firstOrNull { it.key.equals("X-Provider", ignoreCase = true) }?.let {
            modelItems += PlainParamItem("指定上游提供商 (X-Provider)", it.value)
        }
        (root["provider"] as? JsonObject)?.let { prov ->
            prov["only"]?.asStringList()?.takeIf { it.isNotEmpty() }?.let {
                modelItems += PlainParamItem("仅允许提供商 (only)", it.joinToString(", "))
            }
            prov["order"]?.asStringList()?.takeIf { it.isNotEmpty() }?.let {
                modelItems += PlainParamItem("优先顺序 (order)", it.joinToString(" → "))
            }
            prov["ignore"]?.asStringList()?.takeIf { it.isNotEmpty() }?.let {
                modelItems += PlainParamItem("排除提供商 (ignore)", it.joinToString(", "))
            }
            prov["sort"]?.jsonPrimitive?.contentOrNull?.let { s ->
                val label = when (s) {
                    "price" -> "按最低价格优先 (price)"
                    "throughput" -> "按最高吞吐量优先 (throughput)"
                    "latency" -> "按最低延迟优先 (latency)"
                    else -> s
                }
                modelItems += PlainParamItem("路由排序策略", label)
            }
            prov["zdr"]?.jsonPrimitive?.booleanOrNull?.let { zdr ->
                modelItems += PlainParamItem("零数据留存 (ZDR)", if (zdr) "强制仅路由到零留存节点" else "未强制")
            }
            prov["data_collection"]?.jsonPrimitive?.contentOrNull?.let { dc ->
                modelItems += PlainParamItem(
                    "上游数据留存政策",
                    if (dc == "deny") "禁止收集/训练用户数据 (deny)" else "允许 (allow)"
                )
            }
            prov["allow_fallbacks"]?.jsonPrimitive?.booleanOrNull?.let { fb ->
                modelItems += PlainParamItem("允许自动降级回退", if (fb) "允许" else "禁止（失败不切换其他节点）")
            }
            prov["quantizations"]?.asStringList()?.takeIf { it.isNotEmpty() }?.let {
                modelItems += PlainParamItem("限定量化精度", it.joinToString(", "))
            }
        }
        root["transforms"]?.asStringList()?.takeIf { it.isNotEmpty() }?.let {
            modelItems += PlainParamItem("上下文变换", it.joinToString(", "))
        }
        if (modelItems.isNotEmpty()) sections += PlainParamSection("模型与路由策略", modelItems)

        // 2. Thinking & Reasoning
        val thinkItems = mutableListOf<PlainParamItem>()
        val genCfg = root["generationConfig"] as? JsonObject
        (genCfg?.get("thinkingConfig") as? JsonObject)?.let { tc ->
            tc["thinkingLevel"]?.jsonPrimitive?.contentOrNull?.let { lvl ->
                thinkItems += PlainParamItem("Gemini 思考等级", "${translateEffort(lvl)} ($lvl)")
            }
            tc["thinkingBudget"]?.jsonPrimitive?.intOrNull?.let { b ->
                thinkItems += PlainParamItem(
                    "Gemini 思考预算",
                    if (b <= 0) "关闭思考 (budget=0)" else "最多 $b tokens"
                )
            }
            tc["includeThoughts"]?.jsonPrimitive?.booleanOrNull?.let { inc ->
                thinkItems += PlainParamItem("返回思考过程", if (inc) "是（展示思维链）" else "否（隐藏思维链）")
            }
        }
        (root["reasoning"] as? JsonObject)?.let { r ->
            r["effort"]?.jsonPrimitive?.contentOrNull?.let { eff ->
                thinkItems += PlainParamItem("推理思考深度", "${translateEffort(eff)} ($eff)")
            }
            r["max_tokens"]?.jsonPrimitive?.intOrNull?.let { mt ->
                thinkItems += PlainParamItem("思考 Token 上限", "$mt tokens")
            }
            r["exclude"]?.jsonPrimitive?.booleanOrNull?.let { ex ->
                thinkItems += PlainParamItem("隐藏思考内容", if (ex) "是（服务端剥离）" else "否（正常返回）")
            }
        }
        root["reasoning_effort"]?.jsonPrimitive?.contentOrNull?.let { eff ->
            thinkItems += PlainParamItem("推理深度 (reasoning_effort)", "${translateEffort(eff)} ($eff)")
        }
        if (thinkItems.isNotEmpty()) sections += PlainParamSection("思考与推理参数", thinkItems)

        // 3. Sampling & Output Controls
        val sampleItems = mutableListOf<PlainParamItem>()
        val temp = (genCfg?.get("temperature") ?: root["temperature"])?.jsonPrimitive?.doubleOrNull
        if (temp != null) {
            val desc = when {
                temp <= 0.15 -> "极度保守确定"
                temp <= 0.5 -> "偏严谨准确"
                temp <= 0.9 -> "均衡自然"
                else -> "高创造/发散"
            }
            sampleItems += PlainParamItem("温度 (temperature)", "$temp · $desc")
        }
        val topP = (genCfg?.get("topP") ?: root["top_p"])?.jsonPrimitive?.doubleOrNull
        if (topP != null) sampleItems += PlainParamItem("核采样 (top_p)", "$topP")
        val topK = (genCfg?.get("topK") ?: root["top_k"])?.jsonPrimitive?.intOrNull
        if (topK != null) sampleItems += PlainParamItem("Top-K", "$topK")
        val maxTok = (genCfg?.get("maxOutputTokens") ?: root["max_tokens"])?.jsonPrimitive?.intOrNull
        if (maxTok != null) sampleItems += PlainParamItem("最大输出上限", "$maxTok tokens")
        val presPen = (genCfg?.get("presencePenalty") ?: root["presence_penalty"])?.jsonPrimitive?.doubleOrNull
        if (presPen != null) sampleItems += PlainParamItem("话题惩罚 (presence_penalty)", "$presPen")
        val freqPen = (genCfg?.get("frequencyPenalty") ?: root["frequency_penalty"])?.jsonPrimitive?.doubleOrNull
        if (freqPen != null) sampleItems += PlainParamItem("重复惩罚 (frequency_penalty)", "$freqPen")
        val seed = (genCfg?.get("seed") ?: root["seed"])?.jsonPrimitive?.intOrNull
        if (seed != null) sampleItems += PlainParamItem("随机种子 (seed)", "$seed")
        val mime = genCfg?.get("responseMimeType")?.jsonPrimitive?.contentOrNull
        if (!mime.isNullOrBlank()) sampleItems += PlainParamItem("期望响应格式", mime)
        if (sampleItems.isNotEmpty()) sections += PlainParamSection("采样与输出控制", sampleItems)

        // 4. Caching, Tools & Safety
        val policyItems = mutableListOf<PlainParamItem>()
        val cacheCount = countCacheControlBlocks(root)
        if (cacheCount.first > 0) {
            val ttlText = cacheCount.second?.let { "（有效期 $it）" } ?: "（默认 5 分钟）"
            policyItems += PlainParamItem("显式缓存断点 (cache_control)", "已注入 ${cacheCount.first} 处 ephemeral 断点$ttlText")
        }
        root["prompt_cache_key"]?.jsonPrimitive?.contentOrNull?.let { k ->
            val ret = root["prompt_cache_retention"]?.jsonPrimitive?.contentOrNull?.let { " · 保留 $it" }.orEmpty()
            policyItems += PlainParamItem("OpenAI 缓存路由键", "$k$ret")
        }
        (root["plugins"] as? JsonArray)?.let { plugins ->
            val ids = plugins.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }
            if (ids.isNotEmpty()) {
                policyItems += PlainParamItem(
                    "平台插件 (plugins)",
                    ids.joinToString(", ") { if (it == "web") "OpenRouter 联网搜索 (web)" else it }
                )
            }
        }
        (root["tools"] as? JsonArray)?.let { tools ->
            val toolLabels = tools.flatMap { el ->
                (el as? JsonObject)?.keys?.map { key ->
                    when (key) {
                        "googleSearch" -> "Google 原生搜索"
                        "urlContext" -> "URL 网页上下文"
                        "codeExecution" -> "服务端代码执行"
                        else -> key
                    }
                }.orEmpty()
            }
            if (toolLabels.isNotEmpty()) {
                policyItems += PlainParamItem("启用平台工具", toolLabels.joinToString(" · "))
            }
        }
        (root["safetySettings"] as? JsonArray)?.let { safety ->
            val thresholds = safety.mapNotNull { (it as? JsonObject)?.get("threshold")?.jsonPrimitive?.contentOrNull }.distinct()
            val label = when {
                thresholds.size == 1 && thresholds[0] == "OFF" -> "全部可调项已关闭 (OFF)"
                thresholds.size == 1 -> "全部设为 ${thresholds[0]}"
                else -> thresholds.joinToString(", ")
            }
            policyItems += PlainParamItem(
                label = "Gemini 安全阈值",
                value = label,
                detail = "注：服务端不可关闭的底层核心分类器（如 PROHIBITED_CONTENT）仍由 Google 强制执行"
            )
        }
        if (policyItems.isNotEmpty()) sections += PlainParamSection("缓存、工具与安全策略", policyItems)

        // 5. Messages / Context breakdown (expandable readable text!)
        val msgItems = mutableListOf<PlainParamItem>()
        if (isGemini) {
            val sysText = (root["systemInstruction"] as? JsonObject)
                ?.get("parts")?.let { it as? JsonArray }
                ?.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
                .orEmpty()
            if (sysText.isNotBlank()) {
                msgItems += PlainParamItem(
                    label = "系统提示词 (systemInstruction)",
                    value = "${sysText.length} 字 · ${sysText.lineSequence().firstOrNull().orEmpty().take(50)}",
                    expandableBody = sysText,
                    badge = "SYSTEM"
                )
            }
            val contents = root["contents"] as? JsonArray
            if (contents != null) {
                var totalChars = sysText.length
                var attCount = 0
                val turnItems = contents.mapIndexed { idx, el ->
                    val obj = el as? JsonObject
                    val role = obj?.get("role")?.jsonPrimitive?.contentOrNull ?: "user"
                    val parts = obj?.get("parts") as? JsonArray
                    val bodyText = buildString {
                        parts?.forEach { p ->
                            val po = p as? JsonObject ?: return@forEach
                            po["text"]?.jsonPrimitive?.contentOrNull?.let { t ->
                                if (isNotEmpty()) append("\n")
                                append(t)
                            }
                            if (po.containsKey("inlineData")) {
                                attCount++
                                val mimeType = (po["inlineData"] as? JsonObject)?.get("mimeType")?.jsonPrimitive?.contentOrNull ?: "binary"
                                if (isNotEmpty()) append("\n")
                                append("[内联附件: $mimeType]")
                            }
                        }
                    }
                    totalChars += bodyText.length
                    PlainParamItem(
                        label = "#${idx + 1} ${if (role == "model") "助手 (model)" else "用户 (user)"}",
                        value = "${bodyText.length} 字 · ${bodyText.replace('\n', ' ').take(56)}",
                        expandableBody = bodyText,
                        badge = role.uppercase()
                    )
                }
                msgItems.add(
                    0,
                    PlainParamItem(
                        label = "上下文总览",
                        value = "共 ${contents.size} 条消息 · 约 $totalChars 字" + if (attCount > 0) " · 含 $attCount 个附件" else ""
                    )
                )
                msgItems.addAll(turnItems)
            }
        } else {
            val messages = root["messages"] as? JsonArray
            if (messages != null) {
                var totalChars = 0
                var attCount = 0
                val turnItems = messages.mapIndexed { idx, el ->
                    val obj = el as? JsonObject
                    val role = obj?.get("role")?.jsonPrimitive?.contentOrNull ?: "user"
                    val contentEl = obj?.get("content")
                    var hasCacheBp = false
                    val bodyText = when (contentEl) {
                        is JsonPrimitive -> contentEl.contentOrNull.orEmpty()
                        is JsonArray -> buildString {
                            contentEl.forEach { part ->
                                val po = part as? JsonObject ?: return@forEach
                                if (po.containsKey("cache_control")) hasCacheBp = true
                                when (po["type"]?.jsonPrimitive?.contentOrNull) {
                                    "text" -> {
                                        if (isNotEmpty()) append("\n")
                                        append(po["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                                    }
                                    "image_url" -> {
                                        attCount++
                                        if (isNotEmpty()) append("\n")
                                        append("[图片附件]")
                                    }
                                    "file" -> {
                                        attCount++
                                        val fname = (po["file"] as? JsonObject)?.get("filename")?.jsonPrimitive?.contentOrNull ?: "file"
                                        if (isNotEmpty()) append("\n")
                                        append("[文件附件: $fname]")
                                    }
                                }
                            }
                        }
                        else -> contentEl?.toString().orEmpty()
                    }
                    totalChars += bodyText.length
                    val roleLabel = when (role) {
                        "system" -> "系统提示词 (system)"
                        "assistant" -> "助手 (assistant)"
                        else -> "用户 (user)"
                    }
                    PlainParamItem(
                        label = "#${idx + 1} $roleLabel",
                        value = "${bodyText.length} 字 · ${bodyText.replace('\n', ' ').take(56)}",
                        expandableBody = bodyText,
                        badge = if (hasCacheBp) "${role.uppercase()} · 缓存断点" else role.uppercase()
                    )
                }
                msgItems += PlainParamItem(
                    label = "上下文总览",
                    value = "共 ${messages.size} 条消息 · 约 $totalChars 字" + if (attCount > 0) " · 含 $attCount 个附件" else ""
                )
                msgItems.addAll(turnItems)
            }
        }
        if (msgItems.isNotEmpty()) sections += PlainParamSection("上下文与消息内容（点击展开全文）", msgItems)

        // 6. Extra custom keys
        val extraItems = root.entries
            .filterNot { it.key in knownTopRequestKeys }
            .map { (k, v) ->
                PlainParamItem(
                    label = k,
                    value = summarizeElement(v),
                    expandableBody = if (v is JsonObject || v is JsonArray) prettyPrintOrRaw(v.toString()) else null
                )
            }
        if (extraItems.isNotEmpty()) sections += PlainParamSection("扩展 / 自定义参数 (extra_body)", extraItems)

        return sections
    }

    fun explainResponsePlainLanguage(trace: WireTrace): List<PlainParamSection> {
        val sections = mutableListOf<PlainParamSection>()
        val statusItems = mutableListOf<PlainParamItem>()
        trace.responseStatus?.let { code ->
            val meaning = when (code) {
                in 200..299 -> "请求成功"
                400 -> "参数格式或模型能力不兼容"
                401 -> "API Key 无效或未授权"
                402 -> "账户余额不足"
                403 -> "无权限或地区受限"
                404 -> "模型 ID 或接口路径不存在"
                429 -> "触发速率限制或配额耗尽"
                in 500..599 -> "上游服务端内部错误"
                else -> "异常状态"
            }
            statusItems += PlainParamItem("HTTP 状态", "$code · $meaning")
        }
        trace.actualProvider?.takeIf { it.isNotBlank() }?.let {
            statusItems += PlainParamItem("实际命中提供商", it)
        }
        trace.finishReason?.takeIf { it.isNotBlank() }?.let { fr ->
            val meaning = when (fr.uppercase()) {
                "STOP", "END_TURN", "COMPLETE" -> "正常自然结束"
                "MAX_TOKENS", "LENGTH" -> "触达最大输出 Token 上限被截断"
                "SAFETY" -> "被模型安全分类器拦截"
                "CONTENT_FILTER" -> "被上游内容审查过滤器拦截"
                "PROHIBITED_CONTENT" -> "命中服务端核心禁止内容拦截器"
                "BLOCKLIST" -> "命中敏感词黑名单"
                "SPII" -> "命中个人隐私信息保护拦截"
                "RECITATION" -> "命中版权/原文复述保护拦截"
                "EMPTY_RESPONSE" -> "返回成功但正文为空"
                else -> fr
            }
            statusItems += PlainParamItem("结束原因", "$meaning ($fr)")
        }
        trace.errorMessage?.takeIf { it.isNotBlank() }?.let {
            statusItems += PlainParamItem("错误信息", it.take(120), expandableBody = it)
        }
        if (statusItems.isNotEmpty()) sections += PlainParamSection("响应状态解读", statusItems)

        val diagItems = mutableListOf<PlainParamItem>()
        trace.promptFeedbackJson?.takeIf { it.isNotBlank() }?.let { raw ->
            diagItems += PlainParamItem("输入审核反馈 (promptFeedback)", summarizeRawJson(raw), expandableBody = prettyPrintOrRaw(raw))
        }
        trace.safetyRatingsJson?.takeIf { it.isNotBlank() }?.let { raw ->
            diagItems += PlainParamItem("安全评级 (safetyRatings)", summarizeRawJson(raw), expandableBody = prettyPrintOrRaw(raw))
        }
        trace.groundingSummaryJson?.takeIf { it.isNotBlank() }?.let { raw ->
            diagItems += PlainParamItem("联网溯源信息 (grounding)", summarizeRawJson(raw), expandableBody = prettyPrintOrRaw(raw))
        }
        if (diagItems.isNotEmpty()) sections += PlainParamSection("过滤与溯源诊断", diagItems)

        val frames = parseRawResponseFrames(trace.rawResponseTail)
        if (frames.isNotEmpty()) {
            sections += PlainParamSection(
                title = "尾部原始响应帧（共 ${frames.size} 帧）",
                items = frames.map { f ->
                    PlainParamItem(
                        label = "SSE 帧 #${f.index}",
                        value = if (f.parsedJson != null) summarizeElement(f.parsedJson) else "片段（${f.rawText.length} 字符）",
                        expandableBody = f.prettyText
                    )
                }
            )
        }
        return sections
    }

    private fun translateEffort(raw: String): String = when (raw.lowercase()) {
        "none", "off" -> "关闭思考"
        "minimal" -> "极低思考"
        "low" -> "低思考"
        "medium" -> "中等思考"
        "high" -> "高思考"
        "xhigh", "max" -> "极高思考"
        else -> raw
    }

    private fun JsonElement.asStringList(): List<String> {
        return (this as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
    }

    private fun countCacheControlBlocks(el: JsonElement): Pair<Int, String?> {
        var count = 0
        var ttl: String? = null
        fun walk(node: JsonElement) {
            when (node) {
                is JsonObject -> {
                    val cc = node["cache_control"] as? JsonObject
                    if (cc != null) {
                        count++
                        if (ttl == null) ttl = cc["ttl"]?.jsonPrimitive?.contentOrNull
                    }
                    node.values.forEach(::walk)
                }
                is JsonArray -> node.forEach(::walk)
                else -> Unit
            }
        }
        walk(el)
        return count to ttl
    }

    private fun summarizeRawJson(raw: String): String {
        val parsed = parseJsonOrNull(raw) ?: return raw.take(80)
        return summarizeElement(parsed)
    }

    private fun summarizeElement(el: JsonElement): String = when (el) {
        is JsonObject -> "{ ${el.size} 个字段 }"
        is JsonArray -> "[ ${el.size} 项 ]"
        is JsonNull -> "null"
        is JsonPrimitive -> if (el.isString) {
            val s = el.content
            if (s.length > 72) "\"${s.replace('\n', ' ').take(72)}…\" (${s.length} 字)" else "\"$s\""
        } else {
            el.content
        }
    }

    // -------------------------------------------------------------------------
    // Collapsible JSON Tree Builder (Mode 2: 折叠树)
    // -------------------------------------------------------------------------

    private val defaultCollapsedKeys = setOf("messages", "contents", "safetySettings", "parts", "reasoning_details")

    fun computeCoreExpandedPaths(element: JsonElement, rootPath: String = "$"): Set<String> {
        val out = linkedSetOf(rootPath)
        if (element is JsonObject) {
            for ((k, v) in element) {
                val childPath = "$rootPath.$k"
                if (k !in defaultCollapsedKeys && v is JsonObject && v.size <= 12) {
                    out += childPath
                }
            }
        }
        return out
    }

    fun computeAllExpandedPaths(element: JsonElement, rootPath: String = "$"): Set<String> {
        val out = linkedSetOf<String>()
        fun walk(el: JsonElement, path: String) {
            when (el) {
                is JsonObject -> {
                    out += path
                    el.forEach { (k, v) -> walk(v, "$path.$k") }
                }
                is JsonArray -> {
                    out += path
                    el.forEachIndexed { i, v -> walk(v, "$path[$i]") }
                }
                is JsonPrimitive -> {
                    if (el.isString && (el.content.length > 90 || el.content.contains('\n'))) {
                        out += path
                    }
                }
            }
        }
        walk(element, rootPath)
        return out
    }

    fun flattenJsonTree(
        element: JsonElement,
        expandedPaths: Set<String>,
        rootPath: String = "$",
        rootLabel: String? = null
    ): List<JsonTreeRow> {
        val rows = ArrayList<JsonTreeRow>(64)

        fun emitNode(el: JsonElement, path: String, depth: Int, keyLabel: String?) {
            when (el) {
                is JsonObject -> {
                    val expanded = path in expandedPaths
                    val preview = buildObjectSummary(el)
                    rows += JsonTreeRow(
                        path = path,
                        depth = depth,
                        keyLabel = keyLabel,
                        kind = JsonNodeKind.OBJECT,
                        summaryValue = preview,
                        fullDecodedValue = prettyPrintOrRaw(el.toString()),
                        isExpandable = el.isNotEmpty(),
                        isExpanded = expanded
                    )
                    if (expanded) {
                        el.forEach { (k, v) ->
                            emitNode(v, "$path.$k", depth + 1, k)
                        }
                    }
                }
                is JsonArray -> {
                    val expanded = path in expandedPaths
                    rows += JsonTreeRow(
                        path = path,
                        depth = depth,
                        keyLabel = keyLabel,
                        kind = JsonNodeKind.ARRAY,
                        summaryValue = "[ ${el.size} 项 ]",
                        fullDecodedValue = prettyPrintOrRaw(el.toString()),
                        isExpandable = el.isNotEmpty(),
                        isExpanded = expanded
                    )
                    if (expanded) {
                        el.forEachIndexed { idx, v ->
                            emitNode(v, "$path[$idx]", depth + 1, "[$idx]")
                        }
                    }
                }
                is JsonNull -> {
                    rows += JsonTreeRow(
                        path = path,
                        depth = depth,
                        keyLabel = keyLabel,
                        kind = JsonNodeKind.NULL,
                        summaryValue = "null",
                        fullDecodedValue = "null",
                        isExpandable = false,
                        isExpanded = false
                    )
                }
                is JsonPrimitive -> {
                    if (el.isString) {
                        val content = el.content
                        val isLong = content.length > 90 || content.contains('\n')
                        val expanded = isLong && (path in expandedPaths)
                        val singleLine = content.replace('\n', ' ').replace('\r', ' ')
                        val summary = if (isLong) {
                            "\"${singleLine.take(68)}…\" (${content.length} 字)"
                        } else {
                            "\"$content\""
                        }
                        rows += JsonTreeRow(
                            path = path,
                            depth = depth,
                            keyLabel = keyLabel,
                            kind = if (isLong) JsonNodeKind.LONG_STRING else JsonNodeKind.STRING,
                            summaryValue = summary,
                            fullDecodedValue = content,
                            isExpandable = isLong,
                            isExpanded = expanded
                        )
                    } else if (el.booleanOrNull != null) {
                        rows += JsonTreeRow(
                            path = path,
                            depth = depth,
                            keyLabel = keyLabel,
                            kind = JsonNodeKind.BOOLEAN,
                            summaryValue = el.content,
                            fullDecodedValue = el.content,
                            isExpandable = false,
                            isExpanded = false
                        )
                    } else {
                        rows += JsonTreeRow(
                            path = path,
                            depth = depth,
                            keyLabel = keyLabel,
                            kind = JsonNodeKind.NUMBER,
                            summaryValue = el.content,
                            fullDecodedValue = el.content,
                            isExpandable = false,
                            isExpanded = false
                        )
                    }
                }
            }
        }

        // If root is a JsonObject without explicit label, emit its children directly at depth 0 for maximum space efficiency
        if (rootLabel == null && element is JsonObject) {
            element.forEach { (k, v) ->
                emitNode(v, "$rootPath.$k", 0, k)
            }
        } else {
            emitNode(element, rootPath, 0, rootLabel)
        }
        return rows
    }

    private fun buildObjectSummary(obj: JsonObject): String {
        val role = obj["role"]?.jsonPrimitive?.contentOrNull
        if (!role.isNullOrBlank()) {
            val content = obj["content"]?.let { c ->
                when (c) {
                    is JsonPrimitive -> c.contentOrNull.orEmpty()
                    is JsonArray -> "${c.size} 个分段"
                    else -> ""
                }
            } ?: (obj["parts"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.orEmpty()
            val snippet = content.replace('\n', ' ').take(34)
            return if (snippet.isNotBlank()) "{ $role: \"$snippet…\" }" else "{ $role · ${obj.size} 字段 }"
        }
        return "{ ${obj.size} 个字段 }"
    }
}

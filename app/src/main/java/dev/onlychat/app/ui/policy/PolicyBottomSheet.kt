package dev.onlychat.app.ui.policy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.GeminiSafetyPreset
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.NanoGptEndpointMode
import dev.onlychat.app.data.model.NanoGptRoutingSuffix
import dev.onlychat.app.data.model.NanoGptThinkingMode
import dev.onlychat.app.data.model.OpenRouterDataCollection
import dev.onlychat.app.data.model.OpenRouterSort
import dev.onlychat.app.data.model.OpenRouterSuffix
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.ProviderType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PolicyBottomSheet(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    activeProvider: ProviderEntity?,
    activeModel: ModelPresetEntity?,
    currentPolicy: ApiPolicy,
    systemPrompt: String,
    onSelectModel: (ProviderEntity, ModelPresetEntity) -> Unit,
    onSavePolicy: (ApiPolicy) -> Unit,
    onSaveSystemPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentPolicy) { mutableStateOf(currentPolicy) }
    var draftSystem by remember(systemPrompt) { mutableStateOf(systemPrompt) }

    var orOrderText by remember(currentPolicy) { mutableStateOf(currentPolicy.openRouter.order.joinToString(", ")) }
    var orOnlyText by remember(currentPolicy) { mutableStateOf(currentPolicy.openRouter.only.joinToString(", ")) }
    var orIgnoreText by remember(currentPolicy) { mutableStateOf(currentPolicy.openRouter.ignore.joinToString(", ")) }
    var orQuantText by remember(currentPolicy) { mutableStateOf(currentPolicy.openRouter.quantizations.joinToString(", ")) }
    var orMaxReasonText by remember(currentPolicy) { mutableStateOf(currentPolicy.openRouter.reasoningMaxTokens?.toString() ?: "") }

    var ngXProviderText by remember(currentPolicy) { mutableStateOf(currentPolicy.nanoGpt.xProvider ?: "") }
    var gemBudgetText by remember(currentPolicy) { mutableStateOf(currentPolicy.gemini.thinkingBudget.toString()) }

    var tempText by remember(currentPolicy) { mutableStateOf(currentPolicy.temperature?.toString() ?: "") }
    var topPText by remember(currentPolicy) { mutableStateOf(currentPolicy.topP?.toString() ?: "") }
    var topKText by remember(currentPolicy) { mutableStateOf(currentPolicy.topK?.toString() ?: "") }
    var maxTokText by remember(currentPolicy) { mutableStateOf(currentPolicy.maxTokens?.toString() ?: "") }
    var seedText by remember(currentPolicy) { mutableStateOf(currentPolicy.seed?.toString() ?: "") }
    var headersText by remember(currentPolicy) {
        mutableStateOf(currentPolicy.customHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }
    var extraJsonText by remember(currentPolicy) { mutableStateOf(currentPolicy.extraBodyJson) }

    val providerType = activeProvider?.let {
        runCatching { ProviderType.valueOf(it.type) }.getOrNull()
    } ?: ProviderType.OPENAI_COMPAT

    val jsonValid = extraJsonText.isBlank() || PolicyMerger.parseJsonObjectOrNull(extraJsonText) != null

    val previewModelId = activeModel?.let {
        RequestBuilder.computeEffectiveModelId(
            providerType = providerType,
            baseModelId = it.baseModelId,
            policy = draft.copy(
                nanoGpt = draft.nanoGpt.copy(xProvider = ngXProviderText.ifBlank { null })
            )
        )
    } ?: "未选择模型"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("模型与 API 策略", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "实际发送 ID: $previewModelId",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "关闭")
                }
            }

            // Quick model picker
            Text("切换模型", style = MaterialTheme.typography.titleMedium)
            providers.filter { it.enabled }.forEach { prov ->
                val provModels = models.filter { it.providerId == prov.id }
                if (provModels.isNotEmpty()) {
                    Text(
                        text = prov.name + if (prov.apiKey.isBlank()) "（未填 Key）" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        provModels.take(12).forEach { m ->
                            val selected = activeProvider?.id == prov.id && activeModel?.id == m.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectModel(prov, m) },
                                label = { Text(m.displayName, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Provider-specific Policy Section
            when (providerType) {
                ProviderType.OPENROUTER -> OpenRouterPolicySection(
                    draft = draft,
                    onDraftChange = { draft = it },
                    orderText = orOrderText,
                    onOrderChange = { orOrderText = it },
                    onlyText = orOnlyText,
                    onOnlyChange = { orOnlyText = it },
                    ignoreText = orIgnoreText,
                    onIgnoreChange = { orIgnoreText = it },
                    quantText = orQuantText,
                    onQuantChange = { orQuantText = it },
                    maxReasonText = orMaxReasonText,
                    onMaxReasonChange = { orMaxReasonText = it }
                )

                ProviderType.NANOGPT -> NanoGptPolicySection(
                    draft = draft,
                    onDraftChange = { draft = it },
                    xProviderText = ngXProviderText,
                    onXProviderChange = { ngXProviderText = it }
                )

                ProviderType.GOOGLE_AI_STUDIO -> GeminiPolicySection(
                    draft = draft,
                    onDraftChange = { draft = it },
                    budgetText = gemBudgetText,
                    onBudgetChange = { gemBudgetText = it }
                )

                ProviderType.OPENAI_COMPAT -> {
                    Text(
                        "通用 OpenAI 兼容接口：可在下方调整采样参数或直接填写自定义请求头与 extra_body。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // System prompt
            Text("系统提示词 (System Prompt)", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = draftSystem,
                onValueChange = { draftSystem = it },
                placeholder = { Text("留空则不发送 system 消息") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            // Common Sampling Parameters
            Text("通用采样参数（留空 = 不传，使用服务端默认）", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it },
                    label = { Text("Temperature") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = topPText,
                    onValueChange = { topPText = it },
                    label = { Text("Top P") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = maxTokText,
                    onValueChange = { maxTokText = it },
                    label = { Text("Max Tokens") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = topKText,
                    onValueChange = { topKText = it },
                    label = { Text("Top K") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = seedText,
                onValueChange = { seedText = it },
                label = { Text("Seed (固定随机种子，可选)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Escape Hatch: Raw JSON + Custom Headers
            Text("高级透传（Raw Escape Hatch）", style = MaterialTheme.typography.titleMedium)
            Text(
                "任意厂商新出的参数都可以直接写在这里，发送前会深度合并（deep-merge）到请求体，不会覆盖正常字段。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = extraJsonText,
                onValueChange = { extraJsonText = it },
                label = { Text("extra_body (JSON 对象)") },
                placeholder = { Text("""{"provider":{"allow_fallbacks":false}}""") },
                isError = !jsonValid,
                supportingText = { if (!jsonValid) Text("JSON 格式无效，请检查括号与引号") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = headersText,
                onValueChange = { headersText = it },
                label = { Text("自定义请求头 (每行 Key: Value)") },
                placeholder = { Text("HTTP-Referer: https://example.com") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    onClick = {
                        onSavePolicy(ApiPolicy())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("重置会话策略")
                }
                Button(
                    enabled = jsonValid,
                    onClick = {
                        val parsedHeaders = headersText.lines()
                            .mapNotNull { line ->
                                val idx = line.indexOf(':')
                                if (idx <= 0) null
                                else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
                            }
                            .filter { it.first.isNotEmpty() }
                            .toMap()

                        val finalPolicy = draft.copy(
                            temperature = tempText.toDoubleOrNull(),
                            topP = topPText.toDoubleOrNull(),
                            topK = topKText.toIntOrNull(),
                            maxTokens = maxTokText.toIntOrNull(),
                            seed = seedText.toIntOrNull(),
                            openRouter = draft.openRouter.copy(
                                order = PolicyMerger.parseCsv(orOrderText),
                                only = PolicyMerger.parseCsv(orOnlyText),
                                ignore = PolicyMerger.parseCsv(orIgnoreText),
                                quantizations = PolicyMerger.parseCsv(orQuantText),
                                reasoningMaxTokens = orMaxReasonText.toIntOrNull()
                            ),
                            nanoGpt = draft.nanoGpt.copy(
                                xProvider = ngXProviderText.trim().ifEmpty { null }
                            ),
                            gemini = draft.gemini.copy(
                                thinkingBudget = gemBudgetText.toIntOrNull() ?: draft.gemini.thinkingBudget
                            ),
                            customHeaders = parsedHeaders,
                            extraBodyJson = extraJsonText.trim()
                        )
                        onSaveSystemPrompt(draftSystem)
                        onSavePolicy(finalPolicy)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("应用策略")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenRouterPolicySection(
    draft: ApiPolicy,
    onDraftChange: (ApiPolicy) -> Unit,
    orderText: String,
    onOrderChange: (String) -> Unit,
    onlyText: String,
    onOnlyChange: (String) -> Unit,
    ignoreText: String,
    onIgnoreChange: (String) -> Unit,
    quantText: String,
    onQuantChange: (String) -> Unit,
    maxReasonText: String,
    onMaxReasonChange: (String) -> Unit
) {
    val or = draft.openRouter
    Text("OpenRouter 路由后缀", style = MaterialTheme.typography.titleMedium)
    Text(
        or.suffix.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenRouterSuffix.entries.forEach { s ->
            FilterChip(
                selected = or.suffix == s,
                onClick = { onDraftChange(draft.copy(openRouter = or.copy(suffix = s))) },
                label = { Text(if (s.wire.isEmpty()) s.label else "${s.label} (${s.wire})") }
            )
        }
    }

    Text("排序偏好 (provider.sort)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenRouterSort.entries.forEach { s ->
            FilterChip(
                selected = or.sort == s,
                onClick = { onDraftChange(draft.copy(openRouter = or.copy(sort = s))) },
                label = { Text(s.label) }
            )
        }
    }

    Text("指定提供商 (provider 对象，逗号分隔 slug)", style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = orderText,
        onValueChange = onOrderChange,
        label = { Text("优先顺序 order（如 anthropic, deepinfra）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = onlyText,
        onValueChange = onOnlyChange,
        label = { Text("仅允许 only（硬限制，不可用则报错）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = ignoreText,
        onValueChange = onIgnoreChange,
        label = { Text("拉黑排除 ignore") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = quantText,
        onValueChange = onQuantChange,
        label = { Text("量化筛选 quantizations（如 fp16, fp8, int8）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    ToggleRow(
        title = "禁止回退备用提供商",
        subtitle = "provider.allow_fallbacks = false",
        checked = or.allowFallbacks == false,
        onCheckedChange = {
            onDraftChange(draft.copy(openRouter = or.copy(allowFallbacks = if (it) false else null)))
        }
    )
    ToggleRow(
        title = "仅使用零数据留存 (ZDR)",
        subtitle = "provider.zdr = true，保护隐私",
        checked = or.zdr == true,
        onCheckedChange = {
            onDraftChange(draft.copy(openRouter = or.copy(zdr = if (it) true else null)))
        }
    )
    ToggleRow(
        title = "必须支持全部请求参数",
        subtitle = "provider.require_parameters = true",
        checked = or.requireParameters == true,
        onCheckedChange = {
            onDraftChange(draft.copy(openRouter = or.copy(requireParameters = if (it) true else null)))
        }
    )
    ToggleRow(
        title = "联网搜索插件",
        subtitle = "附加 plugins: [{id: \"web\"}]",
        checked = or.webSearch,
        onCheckedChange = { onDraftChange(draft.copy(openRouter = or.copy(webSearch = it))) }
    )
    ToggleRow(
        title = "超长上下文自动压缩 (middle-out)",
        subtitle = "transforms: [\"middle-out\"]",
        checked = or.middleOutTransform,
        onCheckedChange = { onDraftChange(draft.copy(openRouter = or.copy(middleOutTransform = it))) }
    )

    Text("数据收集策略 (data_collection)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenRouterDataCollection.entries.forEach { dc ->
            FilterChip(
                selected = or.dataCollection == dc,
                onClick = { onDraftChange(draft.copy(openRouter = or.copy(dataCollection = dc))) },
                label = { Text(dc.label) }
            )
        }
    }

    Text("思考强度 (reasoning.effort)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null to "默认", "low" to "low", "medium" to "medium", "high" to "high").forEach { (valStr, lbl) ->
            FilterChip(
                selected = or.reasoningEffort == valStr,
                onClick = { onDraftChange(draft.copy(openRouter = or.copy(reasoningEffort = valStr))) },
                label = { Text(lbl) }
            )
        }
    }
    OutlinedTextField(
        value = maxReasonText,
        onValueChange = onMaxReasonChange,
        label = { Text("思考 Token 上限 reasoning.max_tokens（可选）") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NanoGptPolicySection(
    draft: ApiPolicy,
    onDraftChange: (ApiPolicy) -> Unit,
    xProviderText: String,
    onXProviderChange: (String) -> Unit
) {
    val ng = draft.nanoGpt
    Text("NanoGPT 路由后缀", style = MaterialTheme.typography.titleMedium)
    Text(
        ng.routingSuffix.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NanoGptRoutingSuffix.entries.forEach { s ->
            FilterChip(
                selected = ng.routingSuffix == s,
                onClick = { onDraftChange(draft.copy(nanoGpt = ng.copy(routingSuffix = s))) },
                label = { Text(if (s.wire.isEmpty()) s.label else "${s.label} (${s.wire})") }
            )
        }
    }

    Text("思考模式后缀", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NanoGptThinkingMode.entries.forEach { m ->
            FilterChip(
                selected = ng.thinkingMode == m,
                onClick = { onDraftChange(draft.copy(nanoGpt = ng.copy(thinkingMode = m))) },
                label = { Text(m.label) }
            )
        }
    }

    Text("推理强度 (:reasoning-effort & body)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null to "默认", "low" to "low", "medium" to "medium", "high" to "high", "max" to "max").forEach { (v, lbl) ->
            FilterChip(
                selected = ng.reasoningEffort == v,
                onClick = { onDraftChange(draft.copy(nanoGpt = ng.copy(reasoningEffort = v))) },
                label = { Text(lbl) }
            )
        }
    }

    ToggleRow(
        title = "联网搜索 (:online)",
        subtitle = "在模型 ID 后追加 :online 开启联网",
        checked = ng.online,
        onCheckedChange = { onDraftChange(draft.copy(nanoGpt = ng.copy(online = it))) }
    )

    OutlinedTextField(
        value = xProviderText,
        onValueChange = onXProviderChange,
        label = { Text("指定提供商 Header: X-Provider") },
        supportingText = { Text("注意：强制指定提供商可能绕过订阅额度，按该提供商单价按量计费") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Text("端点路径", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NanoGptEndpointMode.entries.forEach { ep ->
            FilterChip(
                selected = ng.endpointMode == ep,
                onClick = { onDraftChange(draft.copy(nanoGpt = ng.copy(endpointMode = ep))) },
                label = { Text(ep.label) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiPolicySection(
    draft: ApiPolicy,
    onDraftChange: (ApiPolicy) -> Unit,
    budgetText: String,
    onBudgetChange: (String) -> Unit
) {
    val g = draft.gemini
    Text("Google AI Studio 原生策略", style = MaterialTheme.typography.titleMedium)
    Text(
        "直连 Gemini v1beta 原生 REST 接口，thinkingLevel 与 thinkingBudget 自动互斥防报错。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Text("思考配置 (thinkingConfig)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GeminiThinkingMode.entries.forEach { mode ->
            FilterChip(
                selected = g.thinkingMode == mode,
                onClick = { onDraftChange(draft.copy(gemini = g.copy(thinkingMode = mode))) },
                label = { Text(mode.label) }
            )
        }
    }

    when (g.thinkingMode) {
        GeminiThinkingMode.LEVEL -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("minimal", "low", "medium", "high").forEach { lvl ->
                    FilterChip(
                        selected = g.thinkingLevel == lvl,
                        onClick = { onDraftChange(draft.copy(gemini = g.copy(thinkingLevel = lvl))) },
                        label = { Text(lvl) }
                    )
                }
            }
        }
        GeminiThinkingMode.BUDGET -> {
            OutlinedTextField(
                value = budgetText,
                onValueChange = onBudgetChange,
                label = { Text("thinkingBudget (Token 数，如 2048 / 8192)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        GeminiThinkingMode.AUTO -> Unit
    }

    if (g.thinkingMode != GeminiThinkingMode.AUTO) {
        ToggleRow(
            title = "返回思考摘要 (includeThoughts)",
            subtitle = "开启后可展开查看模型推理过程",
            checked = g.includeThoughts,
            onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(includeThoughts = it))) }
        )
    }

    Text("安全过滤阈值 (safetySettings)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GeminiSafetyPreset.entries.forEach { preset ->
            FilterChip(
                selected = g.safetyPreset == preset,
                onClick = { onDraftChange(draft.copy(gemini = g.copy(safetyPreset = preset))) },
                label = { Text(preset.label) }
            )
        }
    }

    Text("服务端原生工具（非本地 Agent）", style = MaterialTheme.typography.titleSmall)
    ToggleRow(
        title = "Google 搜索联网 (googleSearch)",
        subtitle = "由 Google 服务端执行检索并返回 grounding",
        checked = g.googleSearch,
        onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(googleSearch = it))) }
    )
    ToggleRow(
        title = "URL 上下文抓取 (urlContext)",
        subtitle = "自动解析消息中的网页链接正文",
        checked = g.urlContext,
        onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(urlContext = it))) }
    )
    ToggleRow(
        title = "云端代码执行 (codeExecution)",
        subtitle = "允许模型在 Google 沙盒运行代码验算",
        checked = g.codeExecution,
        onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(codeExecution = it))) }
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

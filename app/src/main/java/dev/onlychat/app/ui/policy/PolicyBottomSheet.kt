package dev.onlychat.app.ui.policy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.AnthropicCacheMode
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
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.ui.common.ChoiceItem
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.SliderItem
import dev.onlychat.app.ui.common.SwitchItem
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import dev.onlychat.app.ui.theme.Motion
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyBottomSheet(
    activeProvider: ProviderEntity?,
    activeModel: ModelPresetEntity?,
    currentPolicy: ApiPolicy,
    onSavePolicy: (ApiPolicy) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    var draft by remember(currentPolicy) { mutableStateOf(currentPolicy) }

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

    // Count non-default overrides per tab for badges
    val routingCount = when (providerType) {
        ProviderType.OPENROUTER -> {
            val or = draft.openRouter
            listOf(
                or.suffix != OpenRouterSuffix.NONE,
                or.sort != OpenRouterSort.NONE,
                orOrderText.isNotBlank(),
                orOnlyText.isNotBlank(),
                orIgnoreText.isNotBlank(),
                orQuantText.isNotBlank(),
                or.allowFallbacks == false,
                or.zdr == true,
                or.requireParameters == true,
                or.webSearch,
                or.middleOutTransform,
                or.dataCollection != OpenRouterDataCollection.DEFAULT
            ).count { it }
        }
        ProviderType.NANOGPT -> {
            val ng = draft.nanoGpt
            listOf(
                ng.routingSuffix != NanoGptRoutingSuffix.NONE,
                ng.thinkingMode != NanoGptThinkingMode.DEFAULT,
                ng.online,
                ngXProviderText.isNotBlank(),
                ng.endpointMode != NanoGptEndpointMode.STANDARD
            ).count { it }
        }
        ProviderType.GOOGLE_AI_STUDIO -> {
            val g = draft.gemini
            listOf(
                g.thinkingMode != GeminiThinkingMode.AUTO,
                draft.autoMinThinking == true,
                g.safetyPreset != GeminiSafetyPreset.DEFAULT,
                g.googleSearch,
                g.urlContext,
                g.codeExecution
            ).count { it }
        }
        ProviderType.OPENAI_COMPAT -> 0
    }

    val genCount = listOf(
        tempText.isNotBlank(),
        topPText.isNotBlank(),
        topKText.isNotBlank(),
        maxTokText.isNotBlank(),
        seedText.isNotBlank(),
        draft.autoMinThinking == true,
        providerType == ProviderType.OPENROUTER && (draft.openRouter.reasoningEffort != null || orMaxReasonText.isNotBlank()),
        providerType == ProviderType.NANOGPT && draft.nanoGpt.reasoningEffort != null
    ).count { it }

    val advCount = listOf(
        extraJsonText.isNotBlank(),
        headersText.isNotBlank()
    ).count { it }

    val tabs = listOf("路由" to routingCount, "生成" to genCount, "高级" to advCount)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
        ) {
            // Fixed header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "请求策略",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "关闭",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_route),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        AnimatedContent(
                            targetState = previewModelId,
                            transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                            label = "previewModelId",
                            modifier = Modifier.weight(1f)
                        ) { modelId ->
                            Text(
                                text = modelId,
                                style = rememberCodeTextStyle(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Tab row
            PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                tabs.forEachIndexed { index, (label, count) ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            if (pagerState.currentPage != index) {
                                haptics.tick()
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                        },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(label)
                                if (count > 0) {
                                    Badge { Text("$count") }
                                }
                            }
                        }
                    )
                }
            }

            // Pager body
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) { page ->
                when (page) {
                    0 -> RoutingTabContent(
                        providerType = providerType,
                        baseModelId = activeModel?.baseModelId.orEmpty(),
                        draft = draft,
                        onDraftChange = { draft = it },
                        orOrderText = orOrderText,
                        onOrderChange = { orOrderText = it },
                        orOnlyText = orOnlyText,
                        onOnlyChange = { orOnlyText = it },
                        orIgnoreText = orIgnoreText,
                        onIgnoreChange = { orIgnoreText = it },
                        orQuantText = orQuantText,
                        onQuantChange = { orQuantText = it },
                        ngXProviderText = ngXProviderText,
                        onXProviderChange = { ngXProviderText = it },
                        gemBudgetText = gemBudgetText,
                        onBudgetChange = { gemBudgetText = it }
                    )

                    1 -> GenerationTabContent(
                        providerType = providerType,
                        baseModelId = activeModel?.baseModelId.orEmpty(),
                        draft = draft,
                        onDraftChange = { draft = it },
                        tempText = tempText,
                        onTempChange = { tempText = it },
                        topPText = topPText,
                        onTopPChange = { topPText = it },
                        topKText = topKText,
                        onTopKChange = { topKText = it },
                        maxTokText = maxTokText,
                        onMaxTokChange = { maxTokText = it },
                        seedText = seedText,
                        onSeedChange = { seedText = it },
                        orMaxReasonText = orMaxReasonText,
                        onOrMaxReasonChange = { orMaxReasonText = it }
                    )

                    else -> AdvancedTabContent(
                        extraJsonText = extraJsonText,
                        onExtraJsonChange = { extraJsonText = it },
                        jsonValid = jsonValid,
                        headersText = headersText,
                        onHeadersChange = { headersText = it }
                    )
                }
            }

            // Fixed bottom bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        haptics.reject()
                        onSavePolicy(ApiPolicy())
                        onDismiss()
                    }
                ) {
                    Text("重置")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = jsonValid,
                    onClick = {
                        haptics.confirm()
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
                        onSavePolicy(finalPolicy)
                        onDismiss()
                    }
                ) {
                    Text("应用策略")
                }
            }
        }
    }
}

@Composable
private fun RoutingTabContent(
    providerType: ProviderType,
    baseModelId: String,
    draft: ApiPolicy,
    onDraftChange: (ApiPolicy) -> Unit,
    orOrderText: String,
    onOrderChange: (String) -> Unit,
    orOnlyText: String,
    onOnlyChange: (String) -> Unit,
    orIgnoreText: String,
    onIgnoreChange: (String) -> Unit,
    orQuantText: String,
    onQuantChange: (String) -> Unit,
    ngXProviderText: String,
    onXProviderChange: (String) -> Unit,
    gemBudgetText: String,
    onBudgetChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp)
    ) {
        when (providerType) {
            ProviderType.OPENROUTER -> {
                val or = draft.openRouter
                SettingsGroup(title = "路由后缀") {
                    OpenRouterSuffix.entries.forEach { s ->
                        item {
                            ChoiceItem(
                                title = s.label,
                                subtitle = s.description,
                                wireBadge = s.wire.ifEmpty { null },
                                selected = or.suffix == s,
                                onClick = { onDraftChange(draft.copy(openRouter = or.copy(suffix = s))) }
                            )
                        }
                    }
                }

                SettingsGroup(title = "提供商选择") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("排序偏好", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = OpenRouterSort.entries.map { it to it.label },
                                selected = or.sort,
                                onSelect = { onDraftChange(draft.copy(openRouter = or.copy(sort = it))) }
                            )
                            Text(
                                text = "provider.sort",
                                style = rememberCodeTextStyle().copy(color = MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = orOrderText,
                                onValueChange = onOrderChange,
                                label = { Text("优先顺序") },
                                supportingText = { Text("逗号分隔 slug，如 anthropic, deepinfra · provider.order") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = orOnlyText,
                                onValueChange = onOnlyChange,
                                label = { Text("仅允许") },
                                supportingText = { Text("硬限制，不可用则报错 · provider.only") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = orIgnoreText,
                                onValueChange = onIgnoreChange,
                                label = { Text("拉黑排除") },
                                supportingText = { Text("跳过指定提供商 · provider.ignore") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = orQuantText,
                                onValueChange = onQuantChange,
                                label = { Text("量化筛选") },
                                supportingText = { Text("如 fp16, fp8, int8 · provider.quantizations") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                SettingsGroup(title = "行为") {
                    item {
                        SwitchItem(
                            title = "禁止回退备用提供商",
                            wireName = "provider.allow_fallbacks = false",
                            checked = or.allowFallbacks == false,
                            onCheckedChange = {
                                onDraftChange(draft.copy(openRouter = or.copy(allowFallbacks = if (it) false else null)))
                            }
                        )
                    }
                    item {
                        SwitchItem(
                            title = "仅使用零数据留存 (ZDR)",
                            subtitle = "仅路由至不保存请求内容的提供商",
                            wireName = "provider.zdr = true",
                            checked = or.zdr == true,
                            onCheckedChange = {
                                onDraftChange(draft.copy(openRouter = or.copy(zdr = if (it) true else null)))
                            }
                        )
                    }
                    item {
                        SwitchItem(
                            title = "必须支持全部请求参数",
                            wireName = "provider.require_parameters = true",
                            checked = or.requireParameters == true,
                            onCheckedChange = {
                                onDraftChange(draft.copy(openRouter = or.copy(requireParameters = if (it) true else null)))
                            }
                        )
                    }
                    item {
                        SwitchItem(
                            title = "超长上下文自动压缩",
                            wireName = "transforms: [\"middle-out\"]",
                            checked = or.middleOutTransform,
                            onCheckedChange = {
                                onDraftChange(draft.copy(openRouter = or.copy(middleOutTransform = it)))
                            }
                        )
                    }
                }

                SettingsGroup(title = "隐私") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("数据收集策略", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = OpenRouterDataCollection.entries.map { it to it.label },
                                selected = or.dataCollection,
                                onSelect = { onDraftChange(draft.copy(openRouter = or.copy(dataCollection = it))) }
                            )
                            Text(
                                text = "provider.data_collection",
                                style = rememberCodeTextStyle().copy(color = MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                }

                SettingsGroup(title = "联网") {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_public,
                            title = "联网搜索插件",
                            wireName = "plugins: [{id: \"web\"}]",
                            checked = or.webSearch,
                            onCheckedChange = { onDraftChange(draft.copy(openRouter = or.copy(webSearch = it))) }
                        )
                    }
                }
            }

            ProviderType.NANOGPT -> {
                val ng = draft.nanoGpt
                SettingsGroup(title = "路由后缀") {
                    NanoGptRoutingSuffix.entries.forEach { s ->
                        item {
                            ChoiceItem(
                                title = s.label,
                                subtitle = s.description,
                                wireBadge = s.wire.ifEmpty { null },
                                selected = ng.routingSuffix == s,
                                onClick = { onDraftChange(draft.copy(nanoGpt = ng.copy(routingSuffix = s))) }
                            )
                        }
                    }
                }

                SettingsGroup(title = "思考与联网") {
                    item {
                        Text(
                            text = if (ngXProviderText.isNotBlank()) {
                                "提示：已填写 X-Provider，NanoGPT 禁止同时拼装路由后缀，将自动忽略上方后缀。"
                            } else {
                                "路由后缀与 X-Provider 不可混用，填写 X-Provider 后会自动禁用后缀。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ngXProviderText.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("思考模式后缀", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = NanoGptThinkingMode.entries.map { it to it.label },
                                selected = ng.thinkingMode,
                                onSelect = { onDraftChange(draft.copy(nanoGpt = ng.copy(thinkingMode = it))) }
                            )
                        }
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_public,
                            title = "联网搜索",
                            subtitle = "在模型 ID 后追加 :online",
                            wireName = ":online",
                            checked = ng.online,
                            onCheckedChange = { onDraftChange(draft.copy(nanoGpt = ng.copy(online = it))) }
                        )
                    }
                }

                SettingsGroup(title = "提供商与端点") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = ngXProviderText,
                                onValueChange = onXProviderChange,
                                label = { Text("指定提供商 (X-Provider)") },
                                supportingText = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_error),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "可能绕过订阅额度，按该提供商单价按量计费",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("端点路径", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = NanoGptEndpointMode.entries.map { it to it.label },
                                selected = ng.endpointMode,
                                onSelect = { onDraftChange(draft.copy(nanoGpt = ng.copy(endpointMode = it))) }
                            )
                        }
                    }
                }
            }

            ProviderType.GOOGLE_AI_STUDIO -> {
                val g = draft.gemini
                SettingsGroup(title = "思考配置") {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_psychology,
                            title = "自动选择最低思考",
                            subtitle = ThinkingCapabilityRegistry.describeMinThinking(providerType, baseModelId),
                            checked = draft.autoMinThinking == true,
                            onCheckedChange = { onDraftChange(draft.copy(autoMinThinking = it)) }
                        )
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("thinkingConfig 模式", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = GeminiThinkingMode.entries.map { it to it.label },
                                selected = g.thinkingMode,
                                onSelect = { onDraftChange(draft.copy(gemini = g.copy(thinkingMode = it))) }
                            )
                            AnimatedContent(
                                targetState = g.thinkingMode,
                                transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                                label = "geminiThinking"
                            ) { mode ->
                                when (mode) {
                                    GeminiThinkingMode.LEVEL -> {
                                        SegmentedChoice(
                                            options = listOf("minimal", "low", "medium", "high").map { it to it },
                                            selected = g.thinkingLevel,
                                            onSelect = { onDraftChange(draft.copy(gemini = g.copy(thinkingLevel = it))) }
                                        )
                                    }
                                    GeminiThinkingMode.BUDGET -> {
                                        OutlinedTextField(
                                            value = gemBudgetText,
                                            onValueChange = onBudgetChange,
                                            label = { Text("thinkingBudget (Token)") },
                                            supportingText = { Text("例如 2048 / 8192") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    GeminiThinkingMode.AUTO -> {
                                        Text(
                                            "自动模式下由服务端决定思考强度，thinkingLevel 与 thinkingBudget 自动互斥防报错。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (g.thinkingMode != GeminiThinkingMode.AUTO) {
                        item {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_psychology,
                                title = "返回思考摘要",
                                subtitle = "开启后可展开查看模型推理过程",
                                wireName = "includeThoughts",
                                checked = g.includeThoughts,
                                onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(includeThoughts = it))) }
                            )
                        }
                    }
                }

                SettingsGroup(title = "安全") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("安全过滤阈值", style = MaterialTheme.typography.bodyLarge)
                            SegmentedChoice(
                                options = GeminiSafetyPreset.entries.map { it to it.label },
                                selected = g.safetyPreset,
                                onSelect = { onDraftChange(draft.copy(gemini = g.copy(safetyPreset = it))) }
                            )
                            Text(
                                text = "safetySettings",
                                style = rememberCodeTextStyle().copy(color = MaterialTheme.colorScheme.outline)
                            )
                        }
                    }
                }

                SettingsGroup(title = "服务端原生工具") {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_public,
                            title = "Google 搜索联网",
                            subtitle = "由 Google 服务端执行检索并返回 grounding",
                            wireName = "googleSearch",
                            checked = g.googleSearch,
                            onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(googleSearch = it))) }
                        )
                    }
                    item {
                        SwitchItem(
                            title = "URL 上下文抓取",
                            subtitle = "自动解析消息中的网页链接正文",
                            wireName = "urlContext",
                            checked = g.urlContext,
                            onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(urlContext = it))) }
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_code,
                            title = "云端代码执行",
                            subtitle = "允许模型在 Google 沙盒运行代码验算",
                            wireName = "codeExecution",
                            checked = g.codeExecution,
                            onCheckedChange = { onDraftChange(draft.copy(gemini = g.copy(codeExecution = it))) }
                        )
                    }
                }
            }

            ProviderType.OPENAI_COMPAT -> {
                SettingsGroup(title = "通用接口") {
                    item {
                        Text(
                            text = "通用 OpenAI 兼容接口无专属路由字段，可前往「生成」标签调整采样参数，或在「高级」标签透传自定义字段与请求头。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenerationTabContent(
    providerType: ProviderType,
    baseModelId: String,
    draft: ApiPolicy,
    onDraftChange: (ApiPolicy) -> Unit,
    tempText: String,
    onTempChange: (String) -> Unit,
    topPText: String,
    onTopPChange: (String) -> Unit,
    topKText: String,
    onTopKChange: (String) -> Unit,
    maxTokText: String,
    onMaxTokChange: (String) -> Unit,
    seedText: String,
    onSeedChange: (String) -> Unit,
    orMaxReasonText: String,
    onOrMaxReasonChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp)
    ) {
        SettingsGroup(title = "采样参数") {
            item {
                SliderItem(
                    title = "Temperature",
                    value = tempText.toFloatOrNull(),
                    valueRange = 0f..2f,
                    step = 0.05f,
                    onValueChange = { v -> onTempChange(v?.let { "%.2f".format(it) } ?: "") }
                )
            }
            item {
                SliderItem(
                    title = "Top P",
                    value = topPText.toFloatOrNull(),
                    valueRange = 0f..1f,
                    step = 0.01f,
                    onValueChange = { v -> onTopPChange(v?.let { "%.2f".format(it) } ?: "") }
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = maxTokText,
                            onValueChange = onMaxTokChange,
                            label = { Text("Max Tokens") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = topKText,
                            onValueChange = onTopKChange,
                            label = { Text("Top K") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = seedText,
                        onValueChange = onSeedChange,
                        label = { Text("Seed (固定随机种子，可选)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (providerType == ProviderType.OPENROUTER) {
            val or = draft.openRouter
            SettingsGroup(title = "推理强度") {
                item {
                    SwitchItem(
                        leadingIconRes = R.drawable.ic_psychology,
                        title = "自动选择最低思考",
                        subtitle = ThinkingCapabilityRegistry.describeMinThinking(providerType, baseModelId),
                        checked = draft.autoMinThinking == true,
                        onCheckedChange = { onDraftChange(draft.copy(autoMinThinking = it)) }
                    )
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SegmentedChoice(
                            options = listOf(
                                null to "默认",
                                "none" to "none",
                                "minimal" to "minimal",
                                "low" to "low",
                                "medium" to "medium",
                                "high" to "high",
                                "xhigh" to "xhigh",
                                "max" to "max"
                            ),
                            selected = or.reasoningEffort,
                            onSelect = { onDraftChange(draft.copy(autoMinThinking = false, openRouter = or.copy(reasoningEffort = it))) }
                        )
                        OutlinedTextField(
                            value = orMaxReasonText,
                            onValueChange = onOrMaxReasonChange,
                            label = { Text("思考 Token 上限") },
                            supportingText = { Text("reasoning.max_tokens，留空为默认") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else if (providerType == ProviderType.NANOGPT) {
            val ng = draft.nanoGpt
            SettingsGroup(title = "推理强度") {
                item {
                    SwitchItem(
                        leadingIconRes = R.drawable.ic_psychology,
                        title = "自动选择最低思考",
                        subtitle = ThinkingCapabilityRegistry.describeMinThinking(providerType, baseModelId),
                        checked = draft.autoMinThinking == true,
                        onCheckedChange = { onDraftChange(draft.copy(autoMinThinking = it)) }
                    )
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SegmentedChoice(
                            options = listOf(
                                null to "默认",
                                "none" to "none",
                                "low" to "low",
                                "medium" to "medium",
                                "high" to "high",
                                "xhigh" to "xhigh",
                                "max" to "max"
                            ),
                            selected = ng.reasoningEffort,
                            onSelect = { onDraftChange(draft.copy(autoMinThinking = false, nanoGpt = ng.copy(reasoningEffort = it))) }
                        )
                        Text(
                            text = ":reasoning-effort & body",
                            style = rememberCodeTextStyle().copy(color = MaterialTheme.colorScheme.outline)
                        )
                    }
                }
            }
        }

        if (providerType != ProviderType.GOOGLE_AI_STUDIO) {
            val pc = draft.promptCache
            SettingsGroup(title = "Prompt 缓存效率优化") {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Anthropic / OpenRouter 显式缓存断点 (cache_control)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SegmentedChoice(
                            options = AnthropicCacheMode.entries.map { it to it.label },
                            selected = pc.anthropicCacheMode,
                            onSelect = { mode ->
                                onDraftChange(draft.copy(promptCache = pc.copy(anthropicCacheMode = mode)))
                            }
                        )
                        Text(
                            text = pc.anthropicCacheMode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (pc.anthropicCacheMode != AnthropicCacheMode.OFF) {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_bolt,
                            title = "使用 1 小时扩展缓存 TTL",
                            subtitle = "附加 ttl: \"1h\"（写入费率略高，适合长时间断续深聊）",
                            checked = pc.anthropicExtendedTtl,
                            onCheckedChange = {
                                onDraftChange(draft.copy(promptCache = pc.copy(anthropicExtendedTtl = it)))
                            }
                        )
                    }
                }
                item {
                    SwitchItem(
                        leadingIconRes = R.drawable.ic_layers,
                        title = "OpenAI 稳定缓存路由键 (prompt_cache_key)",
                        subtitle = "按当前对话 ID 绑定 KV Cache 节点，提升多轮缓存命中率",
                        checked = pc.openAiCacheKeyEnabled,
                        onCheckedChange = {
                            onDraftChange(draft.copy(promptCache = pc.copy(openAiCacheKeyEnabled = it)))
                        }
                    )
                }
                if (pc.openAiCacheKeyEnabled) {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_bolt,
                            title = "24 小时扩展缓存保留 (prompt_cache_retention)",
                            subtitle = "发送 prompt_cache_retention: \"24h\"（支持该参数的 OpenAI 模型生效）",
                            checked = pc.openAiCacheRetention24h,
                            onCheckedChange = {
                                onDraftChange(draft.copy(promptCache = pc.copy(openAiCacheRetention24h = it)))
                            }
                        )
                    }
                }
                if (providerType == ProviderType.OPENROUTER &&
                    (pc.anthropicCacheMode != AnthropicCacheMode.OFF || pc.openAiCacheKeyEnabled) &&
                    draft.openRouter.only.isEmpty() && draft.openRouter.order.isEmpty()
                ) {
                    item {
                        Text(
                            text = "提示：OpenRouter 若未固定上游提供商（only / order），负载均衡切换节点可能导致缓存失效。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvancedTabContent(
    extraJsonText: String,
    onExtraJsonChange: (String) -> Unit,
    jsonValid: Boolean,
    headersText: String,
    onHeadersChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp)
    ) {
        SettingsGroup(title = "原始透传 (Escape Hatch)") {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "任意厂商新出的参数都可以直接写在这里，发送前会深度合并（deep-merge）到请求体，不会覆盖正常字段。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = extraJsonText,
                        onValueChange = onExtraJsonChange,
                        label = { Text("extra_body (JSON 对象)") },
                        placeholder = { Text("""{"provider":{"allow_fallbacks":false}}""") },
                        isError = !jsonValid,
                        supportingText = {
                            if (extraJsonText.isBlank()) {
                                Text("留空表示不额外合并")
                            } else if (jsonValid) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check_circle),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("JSON 格式有效", color = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                Text("JSON 格式无效，请检查括号与引号")
                            }
                        },
                        textStyle = rememberCodeTextStyle(),
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = headersText,
                        onValueChange = onHeadersChange,
                        label = { Text("自定义请求头 (每行 Key: Value)") },
                        placeholder = { Text("HTTP-Referer: https://example.com") },
                        textStyle = rememberCodeTextStyle(),
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

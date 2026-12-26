package dev.onlychat.app.ui.inspector

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.onlychat.app.R
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.WireTrace
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class WireViewMode(val label: String) {
    PLAIN("大白话"),
    TREE("折叠树"),
    RAW("原始")
}

/**
 * Full-screen Wire Inspector dialog (replaces cramped ModalBottomSheet + non-functional DragHandle).
 * Keeps header chrome ultra-compact with a collapsible metrics/URL summary strip so 75%+ of the
 * screen height is dedicated to reading requests, responses, and headers with zero gesture conflicts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WireInspectorSheet(
    trace: WireTrace,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val codeStyle = rememberCodeTextStyle()
    val haptics = rememberHaptics()
    var showSecrets by remember { mutableStateOf(false) }
    var selectedTab by remember(trace, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var viewMode by remember(trace) { mutableStateOf(WireViewMode.PLAIN) }
    var rawWordWrap by remember { mutableStateOf(true) }
    var showMetaDetails by remember(trace) { mutableStateOf(false) }
    var showSearchBar by remember(trace) { mutableStateOf(false) }
    var filterQuery by remember(trace) { mutableStateOf("") }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedLabel) {
        if (copiedLabel != null) {
            delay(1500)
            copiedLabel = null
        }
    }

    val copyToClipboard: (String, String) -> Unit = { label, text ->
        haptics.confirm()
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("OnlyChat Wire", text)))
        }
        copiedLabel = label
    }

    val displayHeaders = remember(trace.requestHeaders, showSecrets) {
        if (showSecrets) trace.requestHeaders else PolicyMerger.redactHeaders(trace.requestHeaders)
    }
    val headersText = remember(displayHeaders) {
        displayHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
    }

    val parsedRequestJson = remember(trace.requestBody) {
        WireTraceFormatter.parseJsonOrNull(trace.requestBody)
    }
    val formattedBody = remember(trace.requestBody) {
        WireTraceFormatter.prettyPrintOrRaw(trace.requestBody)
    }
    val plainRequestSections = remember(trace) {
        WireTraceFormatter.explainRequestPlainLanguage(trace)
    }

    val responseSummary = remember(trace) {
        WireTraceFormatter.formatRawResponseSummaryPretty(trace)
    }
    val plainResponseSections = remember(trace) {
        WireTraceFormatter.explainResponsePlainLanguage(trace)
    }
    val responseTreeRoot = remember(trace) {
        buildResponseTreeJson(trace)
    }

    var reqExpandedPaths by remember(parsedRequestJson) {
        mutableStateOf(
            parsedRequestJson?.let { WireTraceFormatter.computeCoreExpandedPaths(it) } ?: emptySet()
        )
    }
    var respExpandedPaths by remember(responseTreeRoot) {
        mutableStateOf(
            WireTraceFormatter.computeCoreExpandedPaths(responseTreeRoot)
        )
    }

    val currentCopyText = when (selectedTab) {
        0 -> formattedBody
        1 -> responseSummary
        else -> headersText
    }
    val tabs = listOf("请求", "响应", "请求头")

    val compactMetricsSummary = remember(trace) {
        val parts = mutableListOf<String>()
        trace.usage?.let { u ->
            val prompt = (u.promptTokens ?: 0).coerceAtLeast(0)
            val cached = (u.cachedTokens ?: 0).coerceAtLeast(0)
            if (cached > 0 && prompt > 0) {
                val pct = ((cached * 100L) / prompt).toInt().coerceIn(1, 100)
                parts += "缓存 $pct%"
            } else if (prompt > 0) {
                parts += "输入 $prompt"
            }
            u.completionTokens?.takeIf { it > 0 }?.let { parts += "输出 $it" }
            u.totalMs?.let { parts += String.format("%.1fs", it / 1000.0) }
        }
        trace.actualProvider?.takeIf { it.isNotBlank() }?.let { parts += it }
        parts.joinToString(" · ")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar (full-screen, no useless bottom-sheet drag handle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "请求检视器",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                        if (compactMetricsSummary.isNotBlank()) {
                            Text(
                                text = compactMetricsSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) filterQuery = ""
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = "页内筛选",
                            tint = if (showSearchBar || filterQuery.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { copyToClipboard("tab:$selectedTab", currentCopyText) }
                    ) {
                        val isCopied = copiedLabel == "tab:$selectedTab"
                        AnimatedContent(
                            targetState = isCopied,
                            transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                            label = "copyAllIcon"
                        ) { done ->
                            Icon(
                                painter = painterResource(if (done) R.drawable.ic_check else R.drawable.ic_copy),
                                contentDescription = "复制当前页全文",
                                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Compact collapsible status & metrics strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            haptics.tick()
                            showMetaDetails = !showMetaDetails
                        }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = trace.method,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            trace.responseStatus?.let { code ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (code in 200..299) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "HTTP $code",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (code in 200..299) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            trace.finishReason?.takeIf { it.isNotBlank() }?.let { fr ->
                                val abnormal = fr.uppercase() !in setOf("STOP", "END_TURN", "COMPLETE")
                                Text(
                                    text = fr.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (abnormal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = if (showMetaDetails) "收起概览" else "URL 与图表",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                painter = painterResource(
                                    if (showMetaDetails) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                                ),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        AnimatedVisibility(
                            visible = showMetaDetails,
                            enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                            exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = trace.url,
                                        style = codeStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                trace.usage?.let { usage ->
                                    WireUsageMiniChart(usage = usage)
                                }
                            }
                        }
                    }
                }

                // Optional in-body search bar
                AnimatedVisibility(
                    visible = showSearchBar,
                    enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                    exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                ) {
                    TextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("筛选字段名或关键词…", maxLines = 1) },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = "清除",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                if (selectedTab != index) haptics.tick()
                                selectedTab = index
                            },
                            text = { Text(title) }
                        )
                    }
                }

                // Single compact control strip (mode chips + contextual actions on one row)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedTab == 0 || selectedTab == 1) {
                        WireViewMode.entries.forEach { mode ->
                            FilterChip(
                                selected = viewMode == mode,
                                onClick = {
                                    haptics.tick()
                                    viewMode = mode
                                },
                                label = { Text(mode.label) }
                            )
                        }
                        if (viewMode == WireViewMode.TREE) {
                            val activeRoot = if (selectedTab == 0) parsedRequestJson else responseTreeRoot
                            if (activeRoot != null) {
                                Spacer(Modifier.width(4.dp))
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        if (selectedTab == 0) reqExpandedPaths = emptySet()
                                        else respExpandedPaths = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) { Text("全折", style = MaterialTheme.typography.labelMedium) }
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        val core = WireTraceFormatter.computeCoreExpandedPaths(activeRoot)
                                        if (selectedTab == 0) reqExpandedPaths = core
                                        else respExpandedPaths = core
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) { Text("核心", style = MaterialTheme.typography.labelMedium) }
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        val all = WireTraceFormatter.computeAllExpandedPaths(activeRoot)
                                        if (selectedTab == 0) reqExpandedPaths = all
                                        else respExpandedPaths = all
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) { Text("全展", style = MaterialTheme.typography.labelMedium) }
                            }
                        } else if (viewMode == WireViewMode.RAW) {
                            Spacer(Modifier.width(4.dp))
                            FilterChip(
                                selected = rawWordWrap,
                                onClick = {
                                    haptics.tick()
                                    rawWordWrap = !rawWordWrap
                                },
                                label = { Text(if (rawWordWrap) "自动换行" else "单行横滑") }
                            )
                        }
                    } else {
                        FilterChip(
                            selected = showSecrets,
                            onClick = {
                                haptics.tick()
                                showSecrets = !showSecrets
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(if (showSecrets) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (showSecrets) "已显示明文密钥" else "显示密钥") }
                        )
                    }
                    if (copiedLabel != null) {
                        Text(
                            text = "已复制",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                // Main Content Area (takes 75%+ of the entire screen!)
                val q = filterQuery.trim().lowercase()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    when (selectedTab) {
                        0 -> when (viewMode) {
                            WireViewMode.PLAIN -> PlainLanguageList(
                                sections = filterPlainSections(plainRequestSections, q),
                                onCopyValue = { label, text -> copyToClipboard(label, text) }
                            )
                            WireViewMode.TREE -> if (parsedRequestJson != null) {
                                JsonTreeViewer(
                                    element = parsedRequestJson,
                                    expandedPaths = reqExpandedPaths,
                                    filterQuery = q,
                                    onTogglePath = { path ->
                                        reqExpandedPaths = if (path in reqExpandedPaths) reqExpandedPaths - path else reqExpandedPaths + path
                                    },
                                    onCopyValue = { path, text -> copyToClipboard(path, text) }
                                )
                            } else {
                                RawCodePanel(text = filterRawLines(formattedBody, q), wordWrap = rawWordWrap)
                            }
                            WireViewMode.RAW -> RawCodePanel(text = filterRawLines(formattedBody, q), wordWrap = rawWordWrap)
                        }
                        1 -> when (viewMode) {
                            WireViewMode.PLAIN -> PlainLanguageList(
                                sections = filterPlainSections(plainResponseSections, q),
                                onCopyValue = { label, text -> copyToClipboard(label, text) }
                            )
                            WireViewMode.TREE -> JsonTreeViewer(
                                element = responseTreeRoot,
                                expandedPaths = respExpandedPaths,
                                filterQuery = q,
                                onTogglePath = { path ->
                                    respExpandedPaths = if (path in respExpandedPaths) respExpandedPaths - path else respExpandedPaths + path
                                },
                                onCopyValue = { path, text -> copyToClipboard(path, text) }
                            )
                            WireViewMode.RAW -> RawCodePanel(text = filterRawLines(responseSummary, q), wordWrap = rawWordWrap)
                        }
                        else -> {
                            val entries = remember(displayHeaders, q) {
                                val list = displayHeaders.entries.toList()
                                if (q.isEmpty()) list
                                else list.filter { it.key.lowercase().contains(q) || it.value.lowercase().contains(q) }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (entries.isEmpty()) {
                                    item {
                                        Text(
                                            text = if (q.isNotEmpty()) "没有匹配的请求头" else "（无请求头）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    items(entries, key = { it.key }) { (k, v) ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = k,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                SelectionContainer {
                                                    Text(
                                                        text = v,
                                                        style = codeStyle,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun filterPlainSections(sections: List<PlainParamSection>, q: String): List<PlainParamSection> {
    if (q.isEmpty()) return sections
    return sections.mapNotNull { sec ->
        if (sec.title.lowercase().contains(q)) return@mapNotNull sec
        val matched = sec.items.filter { item ->
            item.label.lowercase().contains(q) ||
                item.value.lowercase().contains(q) ||
                item.detail?.lowercase()?.contains(q) == true ||
                item.expandableBody?.lowercase()?.contains(q) == true
        }
        if (matched.isEmpty()) null else sec.copy(items = matched)
    }
}

private fun filterRawLines(raw: String, q: String): String {
    if (q.isEmpty()) return raw
    val lines = raw.lines()
    val hits = lines.withIndex().filter { it.value.lowercase().contains(q) }
    if (hits.isEmpty()) return "（未找到包含「$q」的行）"
    return hits.joinToString("\n") { (idx, line) -> "${idx + 1}: $line" }
}

private fun buildResponseTreeJson(trace: WireTrace): JsonObject {
    return buildJsonObject {
        trace.responseStatus?.let { put("httpStatus", it) }
        trace.actualProvider?.takeIf { it.isNotBlank() }?.let { put("actualProvider", it) }
        trace.finishReason?.takeIf { it.isNotBlank() }?.let { put("finishReason", it) }
        trace.errorMessage?.takeIf { it.isNotBlank() }?.let { put("errorMessage", it) }
        trace.promptFeedbackJson?.let { raw ->
            WireTraceFormatter.parseJsonOrNull(raw)?.let { put("promptFeedback", it) } ?: put("promptFeedback", raw)
        }
        trace.safetyRatingsJson?.let { raw ->
            WireTraceFormatter.parseJsonOrNull(raw)?.let { put("safetyRatings", it) } ?: put("safetyRatings", raw)
        }
        trace.groundingSummaryJson?.let { raw ->
            WireTraceFormatter.parseJsonOrNull(raw)?.let { put("groundingMetadata", it) } ?: put("groundingMetadata", raw)
        }
        if (!trace.responseHeaders.isNullOrEmpty()) {
            put("responseHeaders", buildJsonObject {
                trace.responseHeaders.forEach { (k, v) -> put(k, v) }
            })
        }
        val frames = WireTraceFormatter.parseRawResponseFrames(trace.rawResponseTail)
        if (frames.isNotEmpty()) {
            put("rawResponseFrames", buildJsonObject {
                frames.forEach { f ->
                    val key = "frame_${f.index}"
                    if (f.parsedJson != null) put(key, f.parsedJson) else put(key, f.rawText)
                }
            })
        }
    }
}

@Composable
private fun PlainLanguageList(
    sections: List<PlainParamSection>,
    onCopyValue: (String, String) -> Unit
) {
    val haptics = rememberHaptics()
    var expandedKeys by remember(sections) { mutableStateOf(setOf<String>()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (sections.isEmpty()) {
            item {
                Text(
                    text = "（无可解读的参数内容）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        sections.forEachIndexed { sIdx, section ->
            item(key = "sec_$sIdx") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        section.items.forEachIndexed { iIdx, item ->
                            val itemKey = "$sIdx:$iIdx"
                            val hasExpandable = !item.expandableBody.isNullOrBlank()
                            val expanded = itemKey in expandedKeys
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = hasExpandable) {
                                        haptics.tick()
                                        expandedKeys = if (expanded) expandedKeys - itemKey else expandedKeys + itemKey
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!item.badge.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = item.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        if (hasExpandable) {
                                            Icon(
                                                painter = painterResource(
                                                    if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                                                ),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    SelectionContainer {
                                        Text(
                                            text = item.value,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (!item.detail.isNullOrBlank()) {
                                        Text(
                                            text = item.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = expanded && hasExpandable,
                                        enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                                        exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceContainerLowest,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(
                                                    onClick = { onCopyValue(itemKey, item.expandableBody.orEmpty()) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                ) {
                                                    Text("复制此段", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            SelectionContainer {
                                                Text(
                                                    text = item.expandableBody.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JsonTreeViewer(
    element: JsonElement,
    expandedPaths: Set<String>,
    filterQuery: String,
    onTogglePath: (String) -> Unit,
    onCopyValue: (String, String) -> Unit
) {
    val haptics = rememberHaptics()
    val codeStyle = rememberCodeTextStyle()
    val effectiveExpanded = remember(element, expandedPaths, filterQuery) {
        if (filterQuery.isNotEmpty()) WireTraceFormatter.computeAllExpandedPaths(element) else expandedPaths
    }
    val allRows = remember(element, effectiveExpanded) {
        WireTraceFormatter.flattenJsonTree(element, effectiveExpanded)
    }
    val rows = remember(allRows, filterQuery) {
        if (filterQuery.isEmpty()) allRows
        else allRows.filter { row ->
            row.keyLabel?.lowercase()?.contains(filterQuery) == true ||
                row.summaryValue.lowercase().contains(filterQuery) ||
                row.fullDecodedValue.lowercase().contains(filterQuery)
        }
    }

    val keyColor = MaterialTheme.colorScheme.primary
    val stringColor = MaterialTheme.colorScheme.tertiary
    val numberColor = MaterialTheme.colorScheme.secondary
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (rows.isEmpty()) {
            item {
                Text(
                    text = "没有匹配的 JSON 节点",
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        items(rows, key = { it.path }) { row ->
            val indentDp = (if (filterQuery.isNotEmpty()) 0 else row.depth.coerceAtMost(8) * 14).dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = row.isExpandable) {
                        haptics.tick()
                        onTogglePath(row.path)
                    }
                    .padding(start = indentDp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (row.isExpandable) {
                        Icon(
                            painter = painterResource(
                                if (row.isExpanded) R.drawable.ic_expand_more else R.drawable.ic_chevron_right
                            ),
                            contentDescription = null,
                            tint = metaColor,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(16.dp)
                        )
                    } else {
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (row.keyLabel != null) {
                                Text(
                                    text = "${row.keyLabel}:",
                                    style = codeStyle.copy(fontWeight = FontWeight.Medium),
                                    color = keyColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!(row.kind == JsonNodeKind.LONG_STRING && row.isExpanded)) {
                                val valColor = when (row.kind) {
                                    JsonNodeKind.STRING, JsonNodeKind.LONG_STRING -> stringColor
                                    JsonNodeKind.NUMBER, JsonNodeKind.BOOLEAN -> numberColor
                                    JsonNodeKind.NULL, JsonNodeKind.OBJECT, JsonNodeKind.ARRAY -> metaColor
                                }
                                Text(
                                    text = row.summaryValue,
                                    style = codeStyle,
                                    color = valColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                        if (row.kind == JsonNodeKind.LONG_STRING && row.isExpanded) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 2.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = row.fullDecodedValue,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { onCopyValue(row.path, row.fullDecodedValue) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = "复制字段值",
                            tint = metaColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RawCodePanel(
    text: String,
    wordWrap: Boolean
) {
    val codeStyle = rememberCodeTextStyle()
    val scrollMod = if (wordWrap) {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    } else {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(14.dp)
    }
    Box(modifier = scrollMod) {
        SelectionContainer {
            Text(
                text = text.ifEmpty { "（空）" },
                style = codeStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun WireUsageMiniChart(usage: MessageUsage) {
    val prompt = (usage.promptTokens ?: 0).coerceAtLeast(0)
    val cached = (usage.cachedTokens ?: 0).coerceAtLeast(0)
    val cacheWrite = (usage.cacheCreationTokens ?: 0).coerceAtLeast(0)
    val completion = (usage.completionTokens ?: 0).coerceAtLeast(0)
    val reasoning = (usage.reasoningTokens ?: 0).coerceAtLeast(0)
    val hasTokenData = prompt > 0 || completion > 0 || cached > 0 || cacheWrite > 0
    val hasTiming = usage.ttftMs != null || usage.totalMs != null
    if (!hasTokenData && !hasTiming) return

    val cacheHitColor = MaterialTheme.colorScheme.tertiary
    val cacheWriteColor = MaterialTheme.colorScheme.secondary
    val freshPromptColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val outputColor = MaterialTheme.colorScheme.primary
    val reasoningColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val cacheHeadline = when {
            cached > 0 && prompt > 0 -> {
                val pct = ((cached * 100L) / prompt).toInt().coerceIn(1, 100)
                val writeExtra = if (cacheWrite > 0) " · 写入 $cacheWrite" else ""
                "缓存命中：$cached / $prompt ($pct%)$writeExtra"
            }
            cached > 0 -> "缓存命中：$cached tokens"
            cacheWrite > 0 -> "缓存写入：$cacheWrite tokens（可供后续轮次复用）"
            prompt > 0 && usage.cachedTokens != null -> "未命中缓存（0% · 输入 $prompt）"
            prompt > 0 -> "服务端未上报缓存字段（输入 $prompt）"
            else -> null
        }
        if (cacheHeadline != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(if (cached > 0) R.drawable.ic_bolt else R.drawable.ic_layers),
                    contentDescription = null,
                    tint = if (cached > 0) cacheHitColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = cacheHeadline,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (cached > 0) cacheHitColor else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (prompt > 0) {
            val hitPart = cached.coerceAtMost(prompt)
            val writePart = cacheWrite.coerceAtMost((prompt - hitPart).coerceAtLeast(0))
            val freshPart = (prompt - hitPart - writePart).coerceAtLeast(0)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (hitPart > 0) {
                    Box(modifier = Modifier.weight(hitPart.toFloat()).fillMaxHeight().background(cacheHitColor))
                }
                if (writePart > 0) {
                    Box(modifier = Modifier.weight(writePart.toFloat()).fillMaxHeight().background(cacheWriteColor))
                }
                if (freshPart > 0) {
                    Box(modifier = Modifier.weight(freshPart.toFloat()).fillMaxHeight().background(freshPromptColor))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hitPart > 0) LegendDot(cacheHitColor, "缓存读 $hitPart")
                if (writePart > 0) LegendDot(cacheWriteColor, "缓存写 $writePart")
                if (freshPart > 0) LegendDot(freshPromptColor, "新输入 $freshPart")
            }
        }

        if (completion > 0 || reasoning > 0) {
            val totalOut = (completion + reasoning).coerceAtLeast(1)
            val bodyOut = if (completion >= reasoning && reasoning > 0) completion - reasoning else completion
            val reasonPart = reasoning
            if (reasonPart > 0 && bodyOut > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(modifier = Modifier.weight(reasonPart.toFloat() / totalOut).fillMaxHeight().background(reasoningColor))
                    Box(modifier = Modifier.weight(bodyOut.toFloat() / totalOut).fillMaxHeight().background(outputColor))
                }
            }
        }

        val metricsLine = buildList {
            if (completion > 0) add("输出 $completion")
            if (reasoning > 0) add("思考 $reasoning")
            usage.ttftMs?.let { add("首字 ${it}ms") }
            usage.totalMs?.let { ms ->
                add(String.format("总耗时 %.1fs", ms / 1000.0))
                if (completion > 0 && ms > 200L) {
                    val tps = completion / (ms / 1000.0)
                    add(String.format("%.1f tok/s", tps))
                }
            }
        }.joinToString(" · ")
        if (metricsLine.isNotBlank()) {
            Text(
                text = metricsLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

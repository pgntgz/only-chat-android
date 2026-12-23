package dev.onlychat.app.ui.inspector

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.onlychat.app.data.model.MessageUsage
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.ClipData
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.WireTrace
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WireInspectorSheet(
    trace: WireTrace,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val codeStyle = rememberCodeTextStyle()
    val haptics = rememberHaptics()
    var showSecrets by remember { mutableStateOf(false) }
    var selectedTab by remember(trace, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var copiedTab by remember { mutableIntStateOf(-1) }

    LaunchedEffect(copiedTab) {
        if (copiedTab >= 0) {
            delay(1500)
            copiedTab = -1
        }
    }

    val displayHeaders = remember(trace.requestHeaders, showSecrets) {
        if (showSecrets) trace.requestHeaders else PolicyMerger.redactHeaders(trace.requestHeaders)
    }

    val formattedBody = remember(trace.requestBody) {
        runCatching {
            val el = prettyJson.parseToJsonElement(trace.requestBody)
            prettyJson.encodeToString(JsonElement.serializer(), el)
        }.getOrDefault(trace.requestBody)
    }

    val headersText = remember(displayHeaders) {
        displayHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }
    }

    val responseSummary = remember(trace) {
        fun prettyOrRaw(raw: String): String = runCatching {
            val el = prettyJson.parseToJsonElement(raw)
            prettyJson.encodeToString(JsonElement.serializer(), el)
        }.getOrDefault(raw)

        buildString {
            appendLine("HTTP Status: ${trace.responseStatus ?: "N/A"}")
            if (!trace.actualProvider.isNullOrBlank()) {
                appendLine("Actual Provider: ${trace.actualProvider}")
            }
            if (!trace.finishReason.isNullOrBlank()) {
                appendLine("Finish Reason: ${trace.finishReason}")
            }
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
                u.ttftMs?.let { appendLine("TTFT: ${it} ms") }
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
                appendLine(prettyOrRaw(trace.promptFeedbackJson))
            }
            if (!trace.safetyRatingsJson.isNullOrBlank()) {
                appendLine()
                appendLine("=== Safety Ratings ===")
                appendLine(prettyOrRaw(trace.safetyRatingsJson))
            }
            if (!trace.groundingSummaryJson.isNullOrBlank()) {
                appendLine()
                appendLine("=== Grounding / Search Metadata ===")
                appendLine(prettyOrRaw(trace.groundingSummaryJson))
            }
            if (!trace.responseHeaders.isNullOrEmpty()) {
                appendLine()
                appendLine("=== Response Headers ===")
                trace.responseHeaders.forEach { (k, v) ->
                    appendLine("$k: $v")
                }
            }
            if (!trace.rawResponseTail.isNullOrBlank()) {
                appendLine()
                appendLine("=== Raw Response Tail ===")
                appendLine(prettyOrRaw(trace.rawResponseTail))
            }
        }.trim()
    }

    val tabs = listOf("请求", "响应", "请求头")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "请求检视器",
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

            // Status, cache & token mini-chart banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(trace.method, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        trace.responseStatus?.let { code ->
                            Text(
                                text = "HTTP $code",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (code in 200..299) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                        trace.actualProvider?.takeIf { it.isNotBlank() }?.let { prov ->
                            Text(
                                text = "命中: $prov",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        trace.finishReason?.takeIf { it.isNotBlank() }?.let { fr ->
                            val abnormal = fr.uppercase() !in setOf("STOP", "END_TURN", "COMPLETE")
                            Text(
                                text = fr.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (abnormal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SelectionContainer {
                        Text(
                            text = trace.url,
                            style = codeStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2
                        )
                    }
                    trace.usage?.let { usage ->
                        WireUsageMiniChart(usage = usage)
                    }
                }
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

            val currentText = when (selectedTab) {
                0 -> formattedBody
                1 -> responseSummary
                else -> headersText
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (selectedTab == 2) {
                    TextButton(onClick = {
                        haptics.tick()
                        showSecrets = !showSecrets
                    }) {
                        Icon(
                            painter = painterResource(if (showSecrets) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(if (showSecrets) " 隐藏密钥" else " 显示密钥")
                    }
                }
                TextButton(
                    onClick = {
                        haptics.confirm()
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("OnlyChat Wire", currentText)))
                        }
                        copiedTab = selectedTab
                    }
                ) {
                    AnimatedContent(
                        targetState = copiedTab == selectedTab,
                        transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                        label = "copyIcon"
                    ) { isCopied ->
                        Icon(
                            painter = painterResource(if (isCopied) R.drawable.ic_check else R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(if (copiedTab == selectedTab) " 已复制" else " 复制")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(horizontal = 16.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = currentText.ifEmpty { "（空）" },
                        style = codeStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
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
        // 1. Explicit cache status headline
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

        // 2. Stacked horizontal bar chart for Prompt/Cache distribution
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
                    Box(
                        modifier = Modifier
                            .weight(hitPart.toFloat())
                            .fillMaxHeight()
                            .background(cacheHitColor)
                    )
                }
                if (writePart > 0) {
                    Box(
                        modifier = Modifier
                            .weight(writePart.toFloat())
                            .fillMaxHeight()
                            .background(cacheWriteColor)
                    )
                }
                if (freshPart > 0) {
                    Box(
                        modifier = Modifier
                            .weight(freshPart.toFloat())
                            .fillMaxHeight()
                            .background(freshPromptColor)
                    )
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

        // 3. Output / Reasoning bar & timing metrics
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
                    Box(
                        modifier = Modifier
                            .weight(reasonPart.toFloat() / totalOut)
                            .fillMaxHeight()
                            .background(reasoningColor)
                    )
                    Box(
                        modifier = Modifier
                            .weight(bodyOut.toFloat() / totalOut)
                            .fillMaxHeight()
                            .background(outputColor)
                    )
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

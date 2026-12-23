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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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

            // Status & endpoint banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    }
                    SelectionContainer {
                        Text(
                            text = trace.url,
                            style = codeStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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

package dev.onlychat.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.R
import dev.onlychat.app.data.repository.StatsTimeRange
import dev.onlychat.app.data.repository.UsageStatsLoader
import dev.onlychat.app.data.repository.UsageStatsSnapshot
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.SemanticIconMedallion
import dev.onlychat.app.ui.theme.withTabularNumerals
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StatsRangePreset(val label: String) {
    TODAY("今天"),
    DAYS_7("近7天"),
    DAYS_30("近30天"),
    ALL("全部")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UsageStatsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as OnlyChatApplication }
    val haptics = rememberHaptics()
    var selectedRange by remember { mutableStateOf<StatsTimeRange>(StatsTimeRange.Last7Days) }
    var stats by remember { mutableStateOf<UsageStatsSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()) }

    LaunchedEffect(selectedRange) {
        isLoading = true
        stats = UsageStatsLoader.load(app.database, selectedRange)
        isLoading = false
    }

    val activePreset: StatsRangePreset? = when (selectedRange) {
        StatsTimeRange.Today -> StatsRangePreset.TODAY
        StatsTimeRange.Last7Days -> StatsRangePreset.DAYS_7
        StatsTimeRange.Last30Days -> StatsRangePreset.DAYS_30
        StatsTimeRange.AllTime -> StatsRangePreset.ALL
        is StatsTimeRange.Custom -> null
    }

    SettingsSubScaffold(
        title = "使用统计",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Time Range Selector (M3E Connected Buttons + Custom Date Range Picker)
            item(key = "time_range_selector") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SegmentedChoice(
                        options = StatsRangePreset.entries.map { it to it.label },
                        selected = activePreset,
                        onSelect = { preset ->
                            selectedRange = when (preset) {
                                StatsRangePreset.TODAY -> StatsTimeRange.Today
                                StatsRangePreset.DAYS_7 -> StatsTimeRange.Last7Days
                                StatsRangePreset.DAYS_30 -> StatsTimeRange.Last30Days
                                StatsRangePreset.ALL -> StatsTimeRange.AllTime
                                null -> StatsTimeRange.Last7Days
                            }
                        }
                    )
                    val customRange = selectedRange as? StatsTimeRange.Custom
                    Surface(
                        onClick = {
                            haptics.tick()
                            showDateRangeDialog = true
                        },
                        shape = CircleShape,
                        color = if (customRange != null) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_history),
                                contentDescription = null,
                                tint = if (customRange != null) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (customRange != null) {
                                    "自定义区间：${dateFmt.format(Date(customRange.startMillis))} ~ ${dateFmt.format(Date(customRange.endMillis))}"
                                } else {
                                    "选择自定义日期区间…"
                                },
                                style = MaterialTheme.typography.labelLarge.withTabularNumerals(),
                                color = if (customRange != null) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = if (customRange != null) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            val snap = stats
            if (snap == null || isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator()
                    }
                }
            } else {
                // 2x2 KPI Summary Grid (clean borderless tonal cards)
                item(key = "kpi_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatMetricCard(
                                iconRes = R.drawable.ic_forum,
                                shapePreset = M3EShapePreset.PILL,
                                badgeContainer = MaterialTheme.colorScheme.primaryContainer,
                                badgeContent = MaterialTheme.colorScheme.onPrimaryContainer,
                                label = "涉及对话",
                                value = formatCompactCount(snap.totalConversations.toLong()),
                                sub = "区间活跃 ${snap.activeDaysInRange} 天",
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                iconRes = R.drawable.ic_auto_awesome,
                                shapePreset = M3EShapePreset.CLOVER_4,
                                badgeContainer = MaterialTheme.colorScheme.secondaryContainer,
                                badgeContent = MaterialTheme.colorScheme.onSecondaryContainer,
                                label = "消息总数",
                                value = formatCompactCount(snap.totalMessages.toLong()),
                                sub = "问 ${snap.totalUserMessages} · 答 ${snap.totalAssistantReplies}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatMetricCard(
                                iconRes = R.drawable.ic_data_usage,
                                shapePreset = M3EShapePreset.SOFT_BURST,
                                badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
                                label = "消耗 Token",
                                value = formatCompactCount(snap.totalTokens),
                                sub = "↑${formatCompactCount(snap.totalPromptTokens)} · ↓${formatCompactCount(snap.totalCompletionTokens)}",
                                modifier = Modifier.weight(1f)
                            )
                            val cacheRateText = if (snap.totalPromptTokens > 0L && snap.totalCachedTokens > 0L) {
                                val pct = ((snap.totalCachedTokens * 100.0) / snap.totalPromptTokens.toDouble()).coerceIn(0.0, 100.0)
                                String.format("命中 %.1f%% · 思考 %s", pct, formatCompactCount(snap.totalReasoningTokens))
                            } else {
                                "思考消耗 ${formatCompactCount(snap.totalReasoningTokens)}"
                            }
                            StatMetricCard(
                                iconRes = R.drawable.ic_layers,
                                shapePreset = M3EShapePreset.ARCH,
                                badgeContainer = MaterialTheme.colorScheme.primaryFixed,
                                badgeContent = MaterialTheme.colorScheme.onPrimaryFixed,
                                label = "缓存命中",
                                value = formatCompactCount(snap.totalCachedTokens),
                                sub = cacheRateText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Adaptive trend bar chart
                item(key = "daily_chart") {
                    SettingsGroup(title = "${snap.chartTitle}（共 ${snap.totalMessages} 条消息）") {
                        item {
                            val maxCount = (snap.dailyActivity.maxOfOrNull { it.messageCount } ?: 0).coerceAtLeast(1)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                snap.dailyActivity.forEach { day ->
                                    val ratio = (day.messageCount.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (day.messageCount > 0) formatCompactCount(day.messageCount.toLong()) else "",
                                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(92.dp)
                                                .width(18.dp),
                                            contentAlignment = Alignment.BottomCenter
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height((ratio * 84f).coerceAtLeast(if (day.messageCount > 0) 6f else 3f).dp)
                                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                                    .background(
                                                        if (day.messageCount > 0) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                                    )
                                            )
                                        }
                                        Text(
                                            text = day.dayLabel,
                                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Models in selected range
                if (snap.topModels.isNotEmpty()) {
                    item(key = "top_models") {
                        val maxReplies = snap.topModels.maxOf { it.replyCount }.coerceAtLeast(1)
                        SettingsGroup(title = "区间常用模型 Top ${snap.topModels.size}") {
                            snap.topModels.forEach { m ->
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            BrandBadge(
                                                modelId = m.baseModelId,
                                                providerType = m.providerType,
                                                providerName = m.providerName,
                                                size = 22.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = m.modelName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = m.providerName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${m.replyCount} 次回复",
                                                    style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (m.totalTokens > 0L) {
                                                    Text(
                                                        text = "${formatCompactCount(m.totalTokens)} tok",
                                                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        LinearWavyProgressIndicator(
                                            progress = { (m.replyCount.toFloat() / maxReplies.toFloat()).coerceIn(0.05f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Roles in selected range
                if (snap.topRoles.isNotEmpty()) {
                    item(key = "top_roles") {
                        SettingsGroup(title = "区间常聊角色 Top ${snap.topRoles.size}") {
                            snap.topRoles.forEach { r ->
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        RoleAvatar(
                                            name = r.name,
                                            avatarPath = r.avatarPath,
                                            assistantId = r.assistantId,
                                            size = 32.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = r.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${r.conversationCount} 个对话",
                                                style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "${r.messageCount} 条消息",
                                            style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (snap.totalMessages == 0) {
                    item(key = "empty_range") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "该时间区间内暂无聊天记录，试试切换更长的时间范围。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showDateRangeDialog) {
        val currentCustom = selectedRange as? StatsTimeRange.Custom
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = currentCustom?.startMillis,
            initialSelectedEndDateMillis = currentCustom?.endMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        val s = pickerState.selectedStartDateMillis ?: return@TextButton
                        val e = pickerState.selectedEndDateMillis ?: s
                        haptics.confirm()
                        selectedRange = StatsTimeRange.Custom(s, e)
                        showDateRangeDialog = false
                    }
                ) { Text("应用区间") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("取消") }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        text = "选择统计时间区间",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)
                    )
                },
                modifier = Modifier.height(480.dp)
            )
        }
    }
}

@Composable
private fun StatMetricCard(
    iconRes: Int,
    shapePreset: M3EShapePreset,
    badgeContainer: Color,
    badgeContent: Color,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SemanticIconMedallion(
                    iconRes = iconRes,
                    shapePreset = shapePreset,
                    containerColor = badgeContainer,
                    contentColor = badgeContent,
                    size = 30.dp,
                    iconSize = 15.dp
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmallEmphasized.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatCompactCount(n: Long): String = when {
    n >= 1_000_000L -> String.format("%.2fM", n / 1_000_000.0)
    n >= 10_000L -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}

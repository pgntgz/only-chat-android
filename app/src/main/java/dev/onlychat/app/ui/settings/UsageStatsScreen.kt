package dev.onlychat.app.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.data.repository.UsageStatsLoader
import dev.onlychat.app.data.repository.UsageStatsSnapshot
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.theme.withTabularNumerals

@Composable
fun UsageStatsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as OnlyChatApplication }
    var stats by remember { mutableStateOf<UsageStatsSnapshot?>(null) }

    LaunchedEffect(Unit) {
        stats = UsageStatsLoader.load(app.database)
    }

    SettingsSubScaffold(
        title = "使用统计",
        onBack = onBack
    ) { innerPadding ->
        val snap = stats
        if (snap == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@SettingsSubScaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 2x2 KPI Summary Grid
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricCard(
                            label = "累计对话",
                            value = formatCompactCount(snap.totalConversations.toLong()),
                            sub = "近 7 天活跃 ${snap.activeDaysLast7} 天",
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = "总消息数",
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
                            label = "累计 Token",
                            value = formatCompactCount(snap.totalTokens),
                            sub = "↑${formatCompactCount(snap.totalPromptTokens)} · ↓${formatCompactCount(snap.totalCompletionTokens)}",
                            modifier = Modifier.weight(1f)
                        )
                        val cacheRateText = if (snap.totalPromptTokens > 0L && snap.totalCachedTokens > 0L) {
                            val pct = ((snap.totalCachedTokens * 100.0) / snap.totalPromptTokens.toDouble()).coerceIn(0.0, 100.0)
                            String.format("命中率 %.1f%% · 思考 %s", pct, formatCompactCount(snap.totalReasoningTokens))
                        } else {
                            "思考消耗 ${formatCompactCount(snap.totalReasoningTokens)}"
                        }
                        StatMetricCard(
                            label = "缓存命中",
                            value = formatCompactCount(snap.totalCachedTokens),
                            sub = cacheRateText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 7-day activity bar chart
            item(key = "daily_chart") {
                SettingsGroup(title = "近 7 日活跃（共 ${snap.messagesLast7Days} 条消息）") {
                    item {
                        val maxCount = (snap.dailyActivity.maxOfOrNull { it.messageCount } ?: 0).coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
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
                                        text = if (day.messageCount > 0) "${day.messageCount}" else "",
                                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .height(92.dp)
                                            .width(20.dp),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height((ratio * 84f).coerceAtLeast(if (day.messageCount > 0) 6f else 3f).dp)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                                .background(
                                                    if (day.messageCount > 0) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                                )
                                        )
                                    }
                                    Text(
                                        text = day.dayLabel,
                                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top Models
            if (snap.topModels.isNotEmpty()) {
                item(key = "top_models") {
                    val maxReplies = snap.topModels.maxOf { it.replyCount }.coerceAtLeast(1)
                    SettingsGroup(title = "常用模型 Top ${snap.topModels.size}") {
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
                                    LinearProgressIndicator(
                                        progress = { (m.replyCount.toFloat() / maxReplies.toFloat()).coerceIn(0.05f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top Roles
            if (snap.topRoles.isNotEmpty()) {
                item(key = "top_roles") {
                    SettingsGroup(title = "常聊角色 Top ${snap.topRoles.size}") {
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

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold).withTabularNumerals(),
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

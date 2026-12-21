package dev.onlychat.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.pressScale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun greetingForHour(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "早上好"
        in 12..13 -> "中午好"
        in 14..18 -> "下午好"
        in 19..23 -> "晚上好"
        else -> "夜深了"
    }
}

private fun taglinesForHour(): List<String> {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val timeLine = when (hour) {
        in 5..8 -> "早安，今天的第一杯咖啡和第一行提示词准备好了吗"
        in 9..11 -> "上午精力最好，适合啃掉那个拖了很久的难题"
        in 12..13 -> "午休时间，吃点好的再回来继续聊"
        in 14..17 -> "下午茶时段，记得起来活动一下肩膀"
        in 18..21 -> "傍晚好，卸下一天的噪声，安静聊聊吧"
        in 22..23 -> "夜深了，记得早点休息，明天接着折腾"
        else -> "凌晨还在调试吗？喝口水，别熬太晚"
    }
    return listOf(
        timeLine,
        "少点 Agent 喧嚣，多点干净对话",
        "所有 API 参数，都摆在明面上",
        "不替你做决定，也不把你当新手",
        "好模型配好提示词，其余交给网络",
        "聊太长了？试试右滑时间轴压一下上下文",
        "简洁、透明、可控——就该是这个样子"
    )
}

@Composable
fun HomeScreen(
    assistants: List<AssistantEntity>,
    activeAssistant: AssistantEntity?,
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    recentSummaries: List<ConversationSummary>,
    colorPreset: AppColorPreset,
    auxModelName: String?,
    onStartNewChatWithAssistant: (String?) -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenUsageStats: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptics = rememberHaptics()
    val greeting = remember { greetingForHour() }
    val taglines = remember { taglinesForHour() }
    var taglineIndex by remember { mutableIntStateOf(0) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    LaunchedEffect(taglines) {
        while (true) {
            delay(4500L)
            taglineIndex = (taglineIndex + 1) % taglines.size
        }
    }

    val configuredProviders = remember(providers) { providers.count { it.apiKey.isNotBlank() } }
    val assistantById = remember(assistants) { assistants.associateBy { it.id } }
    val topRecents = remember(recentSummaries) {
        recentSummaries.filter { it.preview.isNotBlank() || it.title != "新对话" }.take(2)
    }
    val lastConversation = topRecents.getOrNull(0)
    val secondLastConversation = topRecents.getOrNull(1)
    val lastRole = remember(lastConversation, assistantById, activeAssistant, assistants) {
        lastConversation?.let { assistantById[it.assistantId] }
            ?: activeAssistant
            ?: assistants.firstOrNull()
    }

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
            // Minimal Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OnlyChat",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        haptics.tick()
                        onOpenSearch()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = "搜索对话",
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptics.tick()
                        onOpenSettings()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = "设置",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Hero section: KISS Logo + calm greeting
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_app_glyph),
                                contentDescription = "OnlyChat",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AnimatedContent(
                                targetState = taglines[taglineIndex % taglines.size],
                                transitionSpec = {
                                    (slideInVertically { it / 2 } + fadeIn()) togetherWith
                                        (slideOutVertically { -it / 2 } + fadeOut())
                                },
                                label = "homeTagline",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptics.tick()
                                        taglineIndex = (taglineIndex + 1) % taglines.size
                                    }
                                    .padding(vertical = 2.dp)
                            ) { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Bento Grid: Left 1x2 Last Role card + Right stacked 1x1 Last & Second-Last conversation cards
                item(key = "bento_recent") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Left 1x2 tall tile: Last used role -> start new chat with that role
                        val roleInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                haptics.confirm()
                                onStartNewChatWithAssistant(lastRole?.id)
                            },
                            interactionSource = roleInteraction,
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .weight(0.92f)
                                .fillMaxHeight()
                                .pressScale(roleInteraction, targetScale = 0.97f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    RoleAvatar(
                                        name = lastRole?.name ?: "默认助手",
                                        avatarPath = lastRole?.avatarPath,
                                        size = 44.dp
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "上次角色",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = lastRole?.name ?: "默认助手",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = lastRole?.description?.takeIf { it.isNotBlank() } ?: "点击开启该角色新对话",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit_square),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "新对话",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Right column: two stacked 1x1 cards (Last + Second-Last conversation)
                        Column(
                            modifier = Modifier
                                .weight(1.08f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RecentBentoTile(
                                badge = "上次对话",
                                summary = lastConversation,
                                role = lastConversation?.let { assistantById[it.assistantId] },
                                dateFmt = dateFmt,
                                emptyTitle = "暂无最近对话",
                                emptySubtitle = "点击左侧角色开始聊",
                                onClick = {
                                    if (lastConversation != null) {
                                        haptics.tick()
                                        onOpenConversation(lastConversation.id)
                                    } else {
                                        haptics.confirm()
                                        onStartNewChatWithAssistant(lastRole?.id)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )

                            RecentBentoTile(
                                badge = "上上次",
                                summary = secondLastConversation,
                                role = secondLastConversation?.let { assistantById[it.assistantId] },
                                dateFmt = dateFmt,
                                emptyTitle = "搜索历史记录",
                                emptySubtitle = "FTS5 秒级检索",
                                onClick = {
                                    haptics.tick()
                                    if (secondLastConversation != null) {
                                        onOpenConversation(secondLastConversation.id)
                                    } else {
                                        onOpenSearch()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }

                // Recommended settings / shortcuts grid
                item(key = "shortcuts_header") {
                    Text(
                        text = "快捷入口",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                item(key = "shortcuts_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HomeShortcutCard(
                                iconRes = R.drawable.ic_dns,
                                title = "服务商与模型",
                                subtitle = "$configuredProviders / ${providers.size} 已配置 · ${models.size} 模型",
                                onClick = {
                                    haptics.tick()
                                    onOpenProviders()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HomeShortcutCard(
                                iconRes = R.drawable.ic_person,
                                title = "角色与提示词",
                                subtitle = "${assistants.size} 个角色预设",
                                onClick = {
                                    haptics.tick()
                                    onOpenAssistants()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HomeShortcutCard(
                                iconRes = R.drawable.ic_data_usage,
                                title = "使用统计",
                                subtitle = "${recentSummaries.size} 个对话 · Token 与趋势",
                                onClick = {
                                    haptics.tick()
                                    onOpenUsageStats()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HomeShortcutCard(
                                iconRes = R.drawable.ic_palette,
                                title = "外观与设置",
                                subtitle = "${colorPreset.label} · ${auxModelName ?: "更多选项"}",
                                onClick = {
                                    haptics.tick()
                                    onOpenSettings()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun RecentBentoTile(
    badge: String,
    summary: ConversationSummary?,
    role: AssistantEntity?,
    dateFmt: SimpleDateFormat,
    emptyTitle: String,
    emptySubtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val timeText = remember(summary?.updatedAt) {
        val ts = summary?.updatedAt ?: 0L
        if (ts > 0L) dateFmt.format(Date(ts)) else ""
    }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier.pressScale(interaction, targetScale = 0.98f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (timeText.isNotEmpty()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary?.title?.ifBlank { "新对话" } ?: emptyTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = if (summary != null) {
                    summary.preview.ifBlank { role?.name.orEmpty() }
                } else emptySubtitle
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HomeShortcutCard(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

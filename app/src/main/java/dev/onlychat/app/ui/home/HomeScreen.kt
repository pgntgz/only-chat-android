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
import androidx.compose.foundation.shape.CircleShape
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
    onStartNewChat: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenAssistants: () -> Unit,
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
        recentSummaries.filter { it.preview.isNotBlank() || it.title != "新对话" }.take(4)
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
                            .padding(top = 12.dp, bottom = 4.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_app_glyph),
                                contentDescription = "OnlyChat",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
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

                // Primary Action Row
                item(key = "actions", contentType = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val newChatInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                haptics.confirm()
                                onStartNewChat()
                            },
                            interactionSource = newChatInteraction,
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(newChatInteraction, targetScale = 0.97f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit_square),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "开始新对话",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = activeAssistant?.name ?: "默认助手",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        val searchInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenSearch()
                            },
                            interactionSource = searchInteraction,
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .width(116.dp)
                                .pressScale(searchInteraction, targetScale = 0.97f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "搜索",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Continue last / recent conversations
                if (topRecents.isNotEmpty()) {
                    item(key = "recents_header") {
                        Text(
                            text = "继续上次",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(
                        items = topRecents,
                        key = { "recent:${it.id}" }
                    ) { summary ->
                        val role = assistantById[summary.assistantId]
                        val roleName = role?.name
                        val timeText = remember(summary.updatedAt) {
                            if (summary.updatedAt > 0L) dateFmt.format(Date(summary.updatedAt)) else "更早"
                        }
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenConversation(summary.id)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RoleAvatar(
                                    name = roleName ?: "对",
                                    avatarPath = role?.avatarPath,
                                    size = 34.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = summary.title.ifBlank { "新对话" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOfNotNull(
                                        roleName?.takeIf { it.isNotBlank() },
                                        timeText
                                    ).joinToString(" · ")
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Recommended settings / shortcuts grid
                item(key = "shortcuts_header") {
                    Text(
                        text = "推荐与快捷设置",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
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
                                iconRes = R.drawable.ic_palette,
                                title = "外观与字体",
                                subtitle = "${colorPreset.label} · 字体自定义",
                                onClick = {
                                    haptics.tick()
                                    onOpenSettings()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            HomeShortcutCard(
                                iconRes = R.drawable.ic_auto_awesome,
                                title = "辅助快速模型",
                                subtitle = auxModelName ?: "未指定（跟随当前）",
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

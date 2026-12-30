package dev.onlychat.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.prefs.HomeShortcutId
import dev.onlychat.app.data.prefs.HomeShortcutLayout
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.groupItemShape
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.markdown.FormattedTitleText
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.pressScale
import dev.onlychat.app.ui.theme.rememberAnimatedMorphShape
import dev.onlychat.app.ui.theme.withTabularNumerals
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
        in 5..8 -> "早安，今天打算聊点什么？"
        in 9..11 -> "上午精神不错，先处理难的那个。"
        in 12..13 -> "午休时间，记得吃饭。"
        in 14..17 -> "下午了，喝口水歇一会儿。"
        in 18..21 -> "傍晚好，安静聊会儿吧。"
        in 22..23 -> "夜深了，早点休息。"
        else -> "这么晚还没睡？注意休息。"
    }
    return listOf(
        timeLine,
        "只聊天，不折腾。",
        "参数摆在明面上。",
        "长对话记得偶尔压一下上下文。"
    )
}

private data class HomeShortcutSpec(
    val id: HomeShortcutId,
    val title: String,
    val stat: String,
    val iconRes: Int,
    val containerColor: Color,
    val contentColor: Color,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    assistants: List<AssistantEntity>,
    activeAssistant: AssistantEntity?,
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    recentSummaries: List<ConversationSummary>,
    colorPreset: AppColorPreset,
    auxModelName: String?,
    enabledShortcuts: List<HomeShortcutId> = listOf(
        HomeShortcutId.PROVIDERS,
        HomeShortcutId.ASSISTANTS,
        HomeShortcutId.STATS,
        HomeShortcutId.SETTINGS
    ),
    shortcutLayout: HomeShortcutLayout = HomeShortcutLayout.ROW_4,
    shortcutShapeMap: Map<HomeShortcutId, M3EShapePreset> = emptyMap(),
    onCycleShortcutShape: (HomeShortcutId) -> Unit = {},
    onStartNewChatWithAssistant: (String?) -> Unit,
    onStartNewResearch: () -> Unit = {},
    onOpenConversation: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenUsageStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRemoteSync: () -> Unit = {},
    onOpenBackupData: () -> Unit = {},
    onOpenSearchSettings: () -> Unit = {},
    onOpenFontSettings: () -> Unit = {}
) {
    val haptics = rememberHaptics()
    val greeting = remember { greetingForHour() }
    val taglines = remember { taglinesForHour() }
    var taglineIndex by remember { mutableIntStateOf(0) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    LaunchedEffect(taglines) {
        while (true) {
            delay(5000L)
            taglineIndex = (taglineIndex + 1) % taglines.size
        }
    }

    val configuredProviders = remember(providers) { providers.count { it.apiKey.isNotBlank() } }
    val assistantById = remember(assistants) { assistants.associateBy { it.id } }
    val topRecents = remember(recentSummaries) {
        recentSummaries.filter { it.preview.isNotBlank() || it.title != "新对话" }.take(4)
    }

    // Top role row: 1x2 primary (most recently used role) + 2 secondary 1x1 role tiles
    val recentRoles = remember(recentSummaries, assistantById, activeAssistant, assistants) {
        val ordered = LinkedHashMap<String, AssistantEntity>()
        for (s in recentSummaries) {
            assistantById[s.assistantId]?.let { ordered.putIfAbsent(it.id, it) }
            if (ordered.size >= 3) break
        }
        activeAssistant?.let { ordered.putIfAbsent(it.id, it) }
        for (a in assistants) {
            if (ordered.size >= 3) break
            ordered.putIfAbsent(a.id, a)
        }
        ordered.values.take(3)
    }
    val primaryRole = recentRoles.getOrNull(0)
    val secondaryRole1 = recentRoles.getOrNull(1)
    val secondaryRole2 = recentRoles.getOrNull(2)

    val cs = MaterialTheme.colorScheme
    val shortcutCatalog = mapOf(
        HomeShortcutId.PROVIDERS to HomeShortcutSpec(
            id = HomeShortcutId.PROVIDERS,
            title = "服务商",
            stat = "$configuredProviders/${providers.size} · ${models.size}",
            iconRes = R.drawable.ic_dns,
            containerColor = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            onClick = { haptics.tick(); onOpenProviders() }
        ),
        HomeShortcutId.ASSISTANTS to HomeShortcutSpec(
            id = HomeShortcutId.ASSISTANTS,
            title = "角色",
            stat = "${assistants.size} 个",
            iconRes = R.drawable.ic_person,
            containerColor = cs.tertiaryContainer,
            contentColor = cs.onTertiaryContainer,
            onClick = { haptics.tick(); onOpenAssistants() }
        ),
        HomeShortcutId.STATS to HomeShortcutSpec(
            id = HomeShortcutId.STATS,
            title = "统计",
            stat = "${recentSummaries.size} 条",
            iconRes = R.drawable.ic_data_usage,
            containerColor = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer,
            onClick = { haptics.tick(); onOpenUsageStats() }
        ),
        HomeShortcutId.SETTINGS to HomeShortcutSpec(
            id = HomeShortcutId.SETTINGS,
            title = "设置",
            stat = colorPreset.label,
            iconRes = R.drawable.ic_palette,
            containerColor = cs.primaryFixed,
            contentColor = cs.onPrimaryFixed,
            onClick = { haptics.tick(); onOpenSettings() }
        ),
        HomeShortcutId.SEARCH to HomeShortcutSpec(
            id = HomeShortcutId.SEARCH,
            title = "搜索",
            stat = "全文检索",
            iconRes = R.drawable.ic_search,
            containerColor = cs.secondaryFixed,
            contentColor = cs.onSecondaryFixed,
            onClick = { haptics.tick(); onOpenSearch() }
        ),
        HomeShortcutId.RESEARCH to HomeShortcutSpec(
            id = HomeShortcutId.RESEARCH,
            title = "研究",
            stat = "新研究",
            iconRes = R.drawable.ic_public,
            containerColor = cs.tertiaryFixed,
            contentColor = cs.onTertiaryFixed,
            onClick = { haptics.confirm(); onStartNewResearch() }
        ),
        HomeShortcutId.SYNC to HomeShortcutSpec(
            id = HomeShortcutId.SYNC,
            title = "同步",
            stat = "远端同步",
            iconRes = R.drawable.ic_swap_horiz,
            containerColor = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            onClick = { haptics.tick(); onOpenRemoteSync() }
        ),
        HomeShortcutId.BACKUP to HomeShortcutSpec(
            id = HomeShortcutId.BACKUP,
            title = "备份",
            stat = "导入恢复",
            iconRes = R.drawable.ic_history,
            containerColor = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer,
            onClick = { haptics.tick(); onOpenBackupData() }
        ),
        HomeShortcutId.SEARCH_SETTINGS to HomeShortcutSpec(
            id = HomeShortcutId.SEARCH_SETTINGS,
            title = "联网",
            stat = "检索设置",
            iconRes = R.drawable.ic_tune,
            containerColor = cs.tertiaryContainer,
            contentColor = cs.onTertiaryContainer,
            onClick = { haptics.tick(); onOpenSearchSettings() }
        ),
        HomeShortcutId.FONTS to HomeShortcutSpec(
            id = HomeShortcutId.FONTS,
            title = "字体",
            stat = "排版设置",
            iconRes = R.drawable.ic_text_fields,
            containerColor = cs.primaryFixed,
            contentColor = cs.onPrimaryFixed,
            onClick = { haptics.tick(); onOpenFontSettings() }
        )
    )
    val activeSpecs = enabledShortcuts.mapNotNull { shortcutCatalog[it] }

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
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Hero section
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val emblemInteraction = remember { MutableInteractionSource() }
                        val emblemPressed by emblemInteraction.collectIsPressedAsState()
                        val emblemShape = rememberAnimatedMorphShape(
                            start = M3EShapePreset.SOFT_BURST.toPolygon(),
                            end = M3EShapePreset.COOKIE_9.toPolygon(),
                            morphed = emblemPressed,
                            label = "homeEmblemMorph"
                        )
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(emblemShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable(
                                    interactionSource = emblemInteraction,
                                    indication = null
                                ) {
                                    haptics.tick()
                                    taglineIndex = (taglineIndex + 1) % taglines.size
                                }
                                .pressScale(emblemInteraction, targetScale = 0.92f),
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
                                style = MaterialTheme.typography.headlineLargeEmphasized,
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

                // Top Role Quick-Start Row: [ 1x2 Last Role ] [ 1x1 Role 2 ] [ 1x1 Role 3 ]
                item(key = "role_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val primaryInteraction = remember { MutableInteractionSource() }
                        val primaryPressed by primaryInteraction.collectIsPressedAsState()
                        Surface(
                            onClick = {
                                haptics.confirm()
                                onStartNewChatWithAssistant(primaryRole?.id)
                            },
                            interactionSource = primaryInteraction,
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier
                                .weight(2f)
                                .fillMaxHeight()
                                .pressScale(primaryInteraction, targetScale = 0.97f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                RoleAvatar(
                                    name = primaryRole?.name ?: "默认助手",
                                    avatarPath = primaryRole?.avatarPath,
                                    assistantId = primaryRole?.id,
                                    morphed = primaryPressed,
                                    morphTarget = M3EShapePreset.SOFT_BURST,
                                    size = 44.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = primaryRole?.name ?: "默认助手",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit_square),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "新对话",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        SecondaryRoleTile(
                            role = secondaryRole1,
                            fallbackLabel = "角色",
                            onClick = {
                                haptics.tick()
                                if (secondaryRole1 != null) {
                                    onStartNewChatWithAssistant(secondaryRole1.id)
                                } else {
                                    onOpenAssistants()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        SecondaryRoleTile(
                            role = secondaryRole2,
                            fallbackLabel = "全部",
                            onClick = {
                                haptics.tick()
                                if (secondaryRole2 != null) {
                                    onStartNewChatWithAssistant(secondaryRole2.id)
                                } else {
                                    onOpenAssistants()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                // Recent conversations
                if (topRecents.isNotEmpty()) {
                    item(key = "recents_header") {
                        Text(
                            text = "继续上次",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item(key = "recents_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            topRecents.forEachIndexed { idx, summary ->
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
                                    shape = groupItemShape(idx, topRecents.size),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                            assistantId = role?.id,
                                            size = 36.dp
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            FormattedTitleText(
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
                                                style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            painter = painterResource(R.drawable.ic_chevron_right),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Customizable Expressive Shortcuts (long-press directly cycles shape, no hint text)
                if (activeSpecs.isNotEmpty()) {
                    item(key = "shortcuts_header") {
                        Text(
                            text = "快捷入口",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    item(key = "shortcuts_grid") {
                        val cols = shortcutLayout.columns
                        val iconSize = when (cols) {
                            2 -> 38.dp
                            3 -> 32.dp
                            else -> 28.dp
                        }
                        val spacing = if (cols == 2) 14.dp else 12.dp
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            activeSpecs.chunked(cols).forEach { rowSpecs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing)
                                ) {
                                    rowSpecs.forEach { spec ->
                                        val shapePreset = shortcutShapeMap[spec.id] ?: spec.id.defaultShape
                                        HomeExpressiveSquareShortcut(
                                            spec = spec,
                                            shapePreset = shapePreset,
                                            iconSize = iconSize,
                                            isLargeTile = cols == 2,
                                            onLongPress = {
                                                haptics.longPress()
                                                onCycleShortcutShape(spec.id)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(cols - rowSpecs.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeExpressiveSquareShortcut(
    spec: HomeShortcutSpec,
    shapePreset: M3EShapePreset,
    iconSize: Dp,
    isLargeTile: Boolean,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val morphEnd = remember(shapePreset) {
        if (shapePreset == M3EShapePreset.CIRCLE) M3EShapePreset.SOFT_BURST else M3EShapePreset.CIRCLE
    }
    val liveShape = rememberAnimatedMorphShape(
        start = shapePreset.toPolygon(),
        end = morphEnd.toPolygon(),
        morphed = pressed,
        label = "homeShortcutMorph_${spec.id.name}"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .pressScale(interaction, targetScale = 0.92f)
                .clip(liveShape)
                .background(spec.containerColor)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = spec.onClick,
                    onLongClick = onLongPress
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isLargeTile) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        painter = painterResource(spec.iconRes),
                        contentDescription = spec.title,
                        tint = spec.contentColor,
                        modifier = Modifier.size(iconSize)
                    )
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = spec.contentColor,
                        maxLines = 1
                    )
                    Text(
                        text = spec.stat,
                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                        color = spec.contentColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Icon(
                    painter = painterResource(spec.iconRes),
                    contentDescription = spec.title,
                    tint = spec.contentColor,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        if (!isLargeTile) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = spec.stat,
                    style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SecondaryRoleTile(
    role: AssistantEntity?,
    fallbackLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.pressScale(interaction, targetScale = 0.96f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (role != null) {
                RoleAvatar(
                    name = role.name,
                    avatarPath = role.avatarPath,
                    assistantId = role.id,
                    size = 36.dp
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = role?.name ?: fallbackLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.ui.common.OnlyChatDropdownMenu
import dev.onlychat.app.ui.common.OnlyChatMenuItem
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.markdown.FormattedTitleText
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.SemanticIconMedallion
import java.util.Calendar

private enum class DateBucket(val label: String) {
    PINNED("已置顶"),
    TODAY("今天"),
    YESTERDAY("昨天"),
    LAST_7_DAYS("7 天内"),
    OLDER("更早")
}

private fun bucketFor(summary: ConversationSummary, startOfToday: Long): DateBucket {
    if (summary.isPinned) return DateBucket.PINNED
    if (summary.updatedAt <= 0L) return DateBucket.OLDER
    val dayMs = 86_400_000L
    return when {
        summary.updatedAt >= startOfToday -> DateBucket.TODAY
        summary.updatedAt >= startOfToday - dayMs -> DateBucket.YESTERDAY
        summary.updatedAt >= startOfToday - 6 * dayMs -> DateBucket.LAST_7_DAYS
        else -> DateBucket.OLDER
    }
}

private fun startOfTodayMillis(): Long {
    return Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationDrawerContent(
    assistants: List<AssistantEntity>,
    selectedAssistantId: String,
    summaries: List<ConversationSummary>,
    searchQuery: String,
    searchResults: List<ConversationSummary>,
    activeConversationId: String?,
    onSelectAssistant: (String) -> Unit,
    onEditAssistant: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onNewConversation: () -> Unit,
    onNewResearchConversation: () -> Unit = {},
    onSelectConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onRegenerateTitle: (String) -> Unit,
    onMoveConversation: (String, String) -> Unit,
    onCopyConversation: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onRequestDelete: (ConversationSummary) -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptics = rememberHaptics()
    var movingSummary by remember { mutableStateOf<ConversationSummary?>(null) }
    var renamingSummary by remember { mutableStateOf<ConversationSummary?>(null) }
    var showRolePicker by remember { mutableStateOf(false) }

    val activeAssistant = remember(assistants, selectedAssistantId) {
        assistants.firstOrNull { it.id == selectedAssistantId }
            ?: assistants.firstOrNull()
    }
    val effectiveAssistantId = activeAssistant?.id ?: selectedAssistantId

    // Primary list ONLY shows conversations belonging to the active assistant.
    // Never leak SearchScreen's global searchQuery into the drawer list.
    val listToShow = remember(summaries, effectiveAssistantId) {
        summaries.filter { it.assistantId == effectiveAssistantId }
    }
    val convCountByAssistant = remember(summaries) {
        summaries.groupingBy { it.assistantId }.eachCount()
    }

    val startOfToday = remember { startOfTodayMillis() }
    val grouped = remember(listToShow, startOfToday) {
        DateBucket.entries.mapNotNull { bucket ->
            val items = listToShow.filter { bucketFor(it, startOfToday) == bucket }
            if (items.isEmpty()) null else bucket to items
        }
    }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    ModalDrawerSheet(modifier = Modifier.width(312.dp)) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .imePadding()
        ) {
            // Top header: current role (clickable to open role picker) + edit + New chat + Search
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoleAvatar(
                            name = activeAssistant?.name ?: "默认助手",
                            avatarPath = activeAssistant?.avatarPath,
                            assistantId = activeAssistant?.id,
                            size = 30.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = activeAssistant?.name ?: "默认助手",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    activeAssistant?.let { a ->
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onEditAssistant(a.id)
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = "配置当前角色",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                var newChatMenuExpanded by remember { mutableStateOf(false) }
                val chevronRotation by animateFloatAsState(
                    targetValue = if (newChatMenuExpanded) 180f else 0f,
                    animationSpec = Motion.expressiveFast(),
                    label = "newChatChevron"
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                    SplitButtonLayout(
                        modifier = Modifier.fillMaxWidth(),
                        leadingButton = {
                            SplitButtonDefaults.TonalLeadingButton(
                                onClick = {
                                    newChatMenuExpanded = false
                                    haptics.confirm()
                                    onNewConversation()
                                },
                                modifier = Modifier.width(214.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit_square),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "新对话",
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    maxLines = 1
                                )
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TonalTrailingButton(
                                checked = newChatMenuExpanded,
                                onCheckedChange = {
                                    haptics.tick()
                                    newChatMenuExpanded = it
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_expand_more),
                                    contentDescription = "更多新建方式",
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer { rotationZ = chevronRotation }
                                )
                            }
                        }
                    )
                    // Smooth inline spring-animated M3E action capsule (replaces sharp jutting square DropdownMenu)
                    AnimatedVisibility(
                        visible = newChatMenuExpanded,
                        enter = expandVertically(Motion.expressiveFast()) + fadeIn(Motion.effectsFast()),
                        exit = shrinkVertically(Motion.expressiveFast()) + fadeOut(Motion.effectsFast())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    newChatMenuExpanded = false
                                    haptics.confirm()
                                    onNewResearchConversation()
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SemanticIconMedallion(
                                        iconRes = R.drawable.ic_public,
                                        shapePreset = M3EShapePreset.SUNNY,
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        contentColor = MaterialTheme.colorScheme.onTertiary,
                                        size = 28.dp,
                                        iconSize = 15.dp
                                    )
                                    Column {
                                        Text(
                                            text = "深度研究",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "多步联网查证",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = {
                                    newChatMenuExpanded = false
                                    haptics.confirm()
                                    onNewConversation()
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SemanticIconMedallion(
                                        iconRes = R.drawable.ic_edit_square,
                                        shapePreset = M3EShapePreset.CLOVER_4,
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                        size = 28.dp,
                                        iconSize = 15.dp
                                    )
                                    Column {
                                        Text(
                                            text = "普通空白",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "标准纯粹对话",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Clean clickable trigger to dedicated full-page SearchScreen
                Surface(
                    onClick = {
                        haptics.tick()
                        onOpenSearch()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "搜索对话…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )

            // Primary conversation list for current assistant
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (grouped.isEmpty()) {
                    item {
                        Text(
                            text = "该角色下暂无对话",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                        )
                    }
                }
                grouped.forEach { (bucket, items) ->
                    item(key = "bucket:${bucket.name}") {
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }
                    items(items, key = { it.id }) { summary ->
                        DrawerConversationRow(
                            summary = summary,
                            selected = activeConversationId == summary.id,
                            onClick = { onSelectConversation(summary.id) },
                            onTogglePin = { onTogglePin(summary.id, summary.isPinned) },
                            onRename = { renamingSummary = summary },
                            onRegenerateTitle = { onRegenerateTitle(summary.id) },
                            onMove = { movingSummary = summary },
                            onDelete = { onRequestDelete(summary) }
                        )
                    }
                }
            }

            // Bottom role switcher trigger card (opens RolePickerSheet) + Settings entry
            // Hide when IME is open so search results stay roomy and crisp
            if (!isImeVisible) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                val activeCount = convCountByAssistant[effectiveAssistantId] ?: 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.tick()
                            showRolePicker = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_swap_horiz),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAssistant?.name ?: "默认助手",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "共 ${assistants.size} 个角色 · 当前 $activeCount 条对话",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_expand_less),
                            contentDescription = "展开角色面板",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            haptics.tick()
                            onOpenSettings()
                        },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = { Text("设置") },
                        modifier = Modifier.weight(1f)
                    )
                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            haptics.tick()
                            onOpenHome()
                        },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_app_glyph),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        label = { Text("首页") },
                        modifier = Modifier.weight(1f)
                    )
                }
                }
            }
        }
    }

    if (showRolePicker) {
        RolePickerSheet(
            assistants = assistants,
            selectedAssistantId = effectiveAssistantId,
            convCountByAssistant = convCountByAssistant,
            onSelectAssistant = { id ->
                onSelectAssistant(id)
                showRolePicker = false
            },
            onEditAssistant = { id ->
                showRolePicker = false
                onEditAssistant(id)
            },
            onManageAssistants = {
                showRolePicker = false
                onOpenAssistants()
            },
            onDismiss = { showRolePicker = false }
        )
    }

    renamingSummary?.let { summary ->
        var draftTitle by remember(summary.id) { mutableStateOf(summary.title) }
        AlertDialog(
            onDismissRequest = { renamingSummary = null },
            title = { Text("重命名对话") },
            text = {
                TextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    placeholder = { Text("输入对话标题…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { renamingSummary = null }) {
                    Text("取消")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = draftTitle.isNotBlank(),
                    onClick = {
                        haptics.confirm()
                        onRenameConversation(summary.id, draftTitle)
                        renamingSummary = null
                    }
                ) {
                    Text("保存")
                }
            }
        )
    }

    movingSummary?.let { summary ->
        TransferConversationSheet(
            conversationTitle = summary.title,
            currentAssistantId = summary.assistantId,
            assistants = assistants,
            convCountByAssistant = convCountByAssistant,
            onConfirmMove = { targetAssistantId ->
                onMoveConversation(summary.id, targetAssistantId)
            },
            onConfirmCopy = { targetAssistantId, keepPromptOverride ->
                onCopyConversation(summary.id, targetAssistantId, keepPromptOverride)
            },
            onDismiss = { movingSummary = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RolePickerSheet(
    assistants: List<AssistantEntity>,
    selectedAssistantId: String,
    convCountByAssistant: Map<String, Int>,
    onSelectAssistant: (String) -> Unit,
    onEditAssistant: (String) -> Unit,
    onManageAssistants: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(assistants, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) assistants
        else assistants.filter {
            it.name.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.corePrompt.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "切换角色 (${assistants.size})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        haptics.tick()
                        onManageAssistants()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("管理 / 新建")
                }
            }

            if (assistants.size > 5) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索角色名称或简介…") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "清除",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { assistant ->
                    val selected = assistant.id == selectedAssistantId
                    val count = convCountByAssistant[assistant.id] ?: 0
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!selected) haptics.confirm() else haptics.tick()
                                onSelectAssistant(assistant.id)
                            }
                    ) {
                        ListItem(
                            leadingContent = {
                                Box(contentAlignment = Alignment.Center) {
                                    RoleAvatar(
                                        name = assistant.name,
                                        avatarPath = assistant.avatarPath,
                                        size = 36.dp
                                    )
                                }
                            },
                            headlineContent = {
                                Text(
                                    text = assistant.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            supportingContent = {
                                val desc = assistant.description.ifBlank {
                                    assistant.corePrompt.lineSequence().firstOrNull().orEmpty()
                                }
                                Text(
                                    text = if (desc.isNotBlank()) "$count 条对话 · $desc" else "$count 条对话",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onEditAssistant(assistant.id)
                                    }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit),
                                        contentDescription = "编辑角色",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerConversationRow(
    summary: ConversationSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onRegenerateTitle: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = rememberHaptics()
    var menuExpanded by remember { mutableStateOf(false) }

    val rowShape = RoundedCornerShape(14.dp)
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = rowShape,
            color = if (selected) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                Color.Transparent
            },
            border = if (selected) {
                BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptics.longPress()
                        menuExpanded = true
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                if (summary.isPinned) {
                    Icon(
                        painter = painterResource(R.drawable.ic_push_pin_filled),
                        contentDescription = "已置顶",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FormattedTitleText(
                            text = summary.title.ifBlank { "新对话" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (summary.isResearchMode) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "研究",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (summary.preview.isNotBlank()) {
                        Text(
                            text = summary.preview,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        OnlyChatDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            OnlyChatMenuItem(
                leadingIconRes = if (summary.isPinned) R.drawable.ic_push_pin_filled else R.drawable.ic_push_pin,
                text = if (summary.isPinned) "取消置顶" else "置顶",
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onTogglePin()
                }
            )
            OnlyChatMenuItem(
                leadingIconRes = R.drawable.ic_edit,
                text = "重命名标题",
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onRename()
                }
            )
            OnlyChatMenuItem(
                leadingIconRes = R.drawable.ic_auto_awesome,
                text = "重新生成标题",
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onRegenerateTitle()
                }
            )
            OnlyChatMenuItem(
                leadingIconRes = R.drawable.ic_folder_open,
                text = "转移 / 复制到角色",
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onMove()
                }
            )
            OnlyChatMenuItem(
                leadingIconRes = R.drawable.ic_delete,
                iconTint = MaterialTheme.colorScheme.error,
                textColor = MaterialTheme.colorScheme.error,
                text = "删除",
                onClick = {
                    menuExpanded = false
                    haptics.reject()
                    onDelete()
                }
            )
        }
    }
}

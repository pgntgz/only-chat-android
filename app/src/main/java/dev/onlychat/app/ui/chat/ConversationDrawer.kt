package dev.onlychat.app.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.ui.common.rememberHaptics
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
    onSelectConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onMoveConversation: (String, String) -> Unit,
    onRequestDelete: (ConversationSummary) -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptics = rememberHaptics()
    var movingSummary by remember { mutableStateOf<ConversationSummary?>(null) }

    val activeAssistant = remember(assistants, selectedAssistantId) {
        assistants.firstOrNull { it.id == selectedAssistantId }
            ?: assistants.firstOrNull()
    }
    val effectiveAssistantId = activeAssistant?.id ?: selectedAssistantId

    // Primary list ONLY shows conversations belonging to the active assistant
    val baseList = if (searchQuery.isBlank()) summaries else searchResults
    val listToShow = remember(baseList, effectiveAssistantId) {
        baseList.filter { it.assistantId == effectiveAssistantId }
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

    ModalDrawerSheet(modifier = Modifier.width(312.dp)) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Top header: current role + edit button + New chat + Search
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = activeAssistant?.name ?: "默认助手",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    activeAssistant?.let { a ->
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onEditAssistant(a.id)
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = "编辑当前角色",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                ExtendedFloatingActionButton(
                    onClick = {
                        haptics.confirm()
                        onNewConversation()
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit_square),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    text = { Text("新对话") },
                    modifier = Modifier.fillMaxWidth()
                )

                TextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("搜索当前角色对话…") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "清除",
                                    modifier = Modifier.size(24.dp)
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

            // Primary conversation list for current assistant
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (grouped.isEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isBlank()) "该角色下暂无对话" else "没有匹配的记录",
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
                            onMove = { movingSummary = summary },
                            onDelete = { onRequestDelete(summary) }
                        )
                    }
                }
            }

            // Bottom role switcher strip (primary navigation between roles)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
            ) {
                Text(
                    text = "切换角色",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    assistants.forEach { assistant ->
                        val count = convCountByAssistant[assistant.id] ?: 0
                        val selected = effectiveAssistantId == assistant.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!selected) haptics.tick()
                                onSelectAssistant(assistant.id)
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check_circle_filled),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = "${assistant.name} · $count",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                    AssistChip(
                        onClick = {
                            haptics.tick()
                            onOpenAssistants()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("管理") }
                    )
                }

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
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text("服务商与设置") },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .padding(bottom = 6.dp)
                )
            }
        }
    }

    movingSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { movingSummary = null },
            title = { Text("移动到角色") },
            text = {
                Column {
                    assistants.forEach { assistant ->
                        ListItem(
                            leadingContent = {
                                RadioButton(
                                    selected = summary.assistantId == assistant.id,
                                    onClick = null
                                )
                            },
                            headlineContent = { Text(assistant.name) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.confirm()
                                    onMoveConversation(summary.id, assistant.id)
                                    movingSummary = null
                                }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { movingSummary = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerConversationRow(
    summary: ConversationSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = rememberHaptics()
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        NavigationDrawerItem(
            selected = selected,
            onClick = onClick,
            icon = if (summary.isPinned) {
                {
                    Icon(
                        painter = painterResource(R.drawable.ic_push_pin_filled),
                        contentDescription = "已置顶",
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else null,
            label = {
                Column {
                    Text(
                        text = summary.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge
                    )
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
            },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptics.longPress()
                        menuExpanded = true
                    }
                )
        )
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        painter = painterResource(
                            if (summary.isPinned) R.drawable.ic_push_pin_filled else R.drawable.ic_push_pin
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                text = { Text(if (summary.isPinned) "取消置顶" else "置顶") },
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onTogglePin()
                }
            )
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_folder_open),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                text = { Text("移动到其他角色") },
                onClick = {
                    menuExpanded = false
                    haptics.tick()
                    onMove()
                }
            )
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                },
                text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuExpanded = false
                    haptics.reject()
                    onDelete()
                }
            )
        }
    }
}

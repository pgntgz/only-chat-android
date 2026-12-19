package dev.onlychat.app.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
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
    summaries: List<ConversationSummary>,
    searchQuery: String,
    searchResults: List<ConversationSummary>,
    activeConversationId: String?,
    onSearchQueryChange: (String) -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRequestDelete: (ConversationSummary) -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptics = rememberHaptics()
    val listToShow = if (searchQuery.isBlank()) summaries else searchResults
    val startOfToday = remember { startOfTodayMillis() }

    val grouped = remember(listToShow, startOfToday) {
        DateBucket.entries.mapNotNull { bucket ->
            val items = listToShow.filter { bucketFor(it, startOfToday) == bucket }
            if (items.isEmpty()) null else bucket to items
        }
    }

    ModalDrawerSheet(modifier = Modifier.width(308.dp)) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "OnlyChat",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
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
                    placeholder = { Text("搜索会话或全文…") },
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

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (grouped.isEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isBlank()) "暂无会话" else "没有匹配的记录",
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
                            onDelete = { onRequestDelete(summary) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavigationDrawerItem(
                selected = false,
                onClick = onOpenSettings,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                label = { Text("服务商与设置") },
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).padding(vertical = 8.dp)
            )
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
        // Transparent overlay for long-press menu without breaking drawer selection visuals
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

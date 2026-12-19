package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class TimelineEntry(
    val nodeId: String,
    val turnNumber: Int,
    val isCompaction: Boolean,
    val isBookmarked: Boolean = false,
    val preview: String,
    val assistantModel: String?,
    val timestamp: Long
)

/**
 * Right-side slide-in timeline overlay panel.
 * Triggered by swiping left on the chat area or from the overflow menu.
 * Swiping right on the panel (or tapping the scrim / close button) dismisses it.
 */
@Composable
fun RightTimelineOverlay(
    visible: Boolean,
    entries: List<TimelineEntry>,
    onJumpToNode: (String) -> Unit,
    onJumpTop: () -> Unit,
    onJumpBottom: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var onlyBookmarked by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    val bookmarkCount = remember(entries) { entries.count { it.isBookmarked } }
    val filtered = remember(entries, query, onlyBookmarked) {
        val base = if (onlyBookmarked) entries.filter { it.isBookmarked } else entries
        val q = query.trim().lowercase()
        if (q.isBlank()) base
        else base.filter {
            it.preview.lowercase().contains(q) ||
                "#${it.turnNumber}".contains(q) ||
                it.assistantModel?.lowercase()?.contains(q) == true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dim scrim
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(Motion.effectsFast()),
            exit = fadeOut(Motion.effectsFast())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Right-aligned panel
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(animationSpec = Motion.spatialDefault()) { it } + fadeIn(Motion.effectsFast()),
            exit = slideOutHorizontally(animationSpec = Motion.spatialDefault()) { it } + fadeOut(Motion.effectsFast()),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            var dragAccumulator by remember { mutableFloatStateOf(0f) }
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(308.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumulator = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                if (dragAmount > 0f) {
                                    dragAccumulator += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (dragAccumulator > 90f) {
                                    haptics.tick()
                                    onDismiss()
                                }
                                dragAccumulator = 0f
                            }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_toc),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "对话时间轴",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${entries.count { !it.isCompaction }} 轮 · 左滑打开 / 右滑收起",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onDismiss()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "关闭",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistChip(
                            onClick = {
                                haptics.tick()
                                onJumpTop()
                                onDismiss()
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_upward),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("顶部") }
                        )
                        AssistChip(
                            onClick = {
                                haptics.tick()
                                onJumpBottom()
                                onDismiss()
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_downward),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("最新") }
                        )
                        if (bookmarkCount > 0 || onlyBookmarked) {
                            FilterChip(
                                selected = onlyBookmarked,
                                onClick = {
                                    haptics.toggle(!onlyBookmarked)
                                    onlyBookmarked = !onlyBookmarked
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(
                                            if (onlyBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text("收藏 $bookmarkCount") }
                            )
                        }
                    }

                    if (entries.size > 6) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("搜索关键词或 #轮次…") },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = "清除",
                                            modifier = Modifier.size(18.dp)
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
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            item {
                                Text(
                                    text = if (onlyBookmarked) "还没有收藏的消息节点" else "没有匹配的对话节点",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                        items(filtered, key = { it.nodeId }) { entry ->
                            Surface(
                                onClick = {
                                    haptics.tick()
                                    onJumpToNode(entry.nodeId)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (entry.isCompaction) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (entry.isCompaction) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (entry.isCompaction) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_compress),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = "${entry.turnNumber}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (entry.isCompaction) "上下文压缩检查点" else entry.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (entry.isBookmarked) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_bookmark_filled),
                                                    contentDescription = "已收藏",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        val meta = buildString {
                                            if (entry.timestamp > 0L) append(timeFmt.format(Date(entry.timestamp)))
                                            entry.assistantModel?.takeIf { it.isNotBlank() }?.let {
                                                if (isNotEmpty()) append(" · ")
                                                append(it.substringAfterLast('/'))
                                            }
                                        }
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

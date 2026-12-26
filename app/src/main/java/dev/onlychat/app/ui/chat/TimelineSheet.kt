package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Immutable
data class TimelineEntry(
    val nodeId: String,
    val assistantNodeId: String? = null,
    val turnNumber: Int,
    val isCompaction: Boolean,
    val isBookmarked: Boolean = false,
    val preview: String,
    val assistantPreview: String? = null,
    val assistantModel: String?,
    val timestamp: Long
)

private enum class TimelineFilter {
    ALL, BOOKMARKED, COMPACTION
}

/**
 * Full-page slide-in timeline overlay.
 * Triggered by swiping left on the chat area or from the overflow menu.
 * Swiping right (or tapping close) dismisses it.
 */
@Composable
fun RightTimelineOverlay(
    visible: Boolean,
    entries: List<TimelineEntry>,
    currentEntryNodeId: String? = null,
    onJumpToNode: (String) -> Unit,
    onJumpTop: () -> Unit,
    onJumpBottom: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(TimelineFilter.ALL) }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val timelineListState = rememberLazyListState()

    val turnCount = remember(entries) { entries.count { !it.isCompaction } }
    val bookmarkCount = remember(entries) { entries.count { it.isBookmarked } }
    val compactionCount = remember(entries) { entries.count { it.isCompaction } }

    val filtered = remember(entries, query, activeFilter) {
        val base = when (activeFilter) {
            TimelineFilter.ALL -> entries
            TimelineFilter.BOOKMARKED -> entries.filter { it.isBookmarked }
            TimelineFilter.COMPACTION -> entries.filter { it.isCompaction }
        }
        val q = query.trim().lowercase()
        if (q.isBlank()) base
        else base.filter {
            it.preview.lowercase().contains(q) ||
                it.assistantPreview?.lowercase()?.contains(q) == true ||
                "#${it.turnNumber}".contains(q) ||
                it.assistantModel?.lowercase()?.contains(q) == true
        }
    }

    val density = LocalDensity.current
    val slopPx = with(density) { 14.dp.toPx() }
    val dismissThresholdPx = with(density) { 80.dp.toPx() }
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }

    LaunchedEffect(visible, currentEntryNodeId) {
        if (visible) {
            dragOffsetX.snapTo(0f)
            if (currentEntryNodeId != null && query.isBlank() && activeFilter == TimelineFilter.ALL) {
                val targetIdx = filtered.indexOfFirst { it.nodeId == currentEntryNodeId }
                if (targetIdx >= 0) {
                    timelineListState.scrollToItem(index = (targetIdx - 1).coerceAtLeast(0))
                }
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = Motion.spatialDefault()) { it } + fadeIn(Motion.effectsFast()),
        exit = slideOutHorizontally(animationSpec = Motion.spatialDefault()) { it } + fadeOut(Motion.effectsFast()),
        modifier = Modifier.fillMaxSize()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragOffsetX.value.coerceAtLeast(0f)
                }
                .pointerInput(onDismiss) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedRight = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                if (lockedRight) {
                                    if (totalDx > dismissThresholdPx) {
                                        haptics.tick()
                                        onDismiss()
                                    } else {
                                        scope.launch {
                                            dragOffsetX.animateTo(0f, animationSpec = Motion.spatialDefault())
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            totalDx += dx
                            totalDy += dy

                            if (!lockedRight) {
                                if (abs(totalDy) > slopPx && abs(totalDy) >= abs(totalDx)) {
                                    // Vertical scroll inside LazyColumn
                                    return@awaitEachGesture
                                }
                                if (totalDx < -slopPx) {
                                    return@awaitEachGesture
                                }
                                if (totalDx > slopPx && abs(totalDx) > abs(totalDy) * 1.25f) {
                                    lockedRight = true
                                    change.consume()
                                    val target = totalDx.coerceAtLeast(0f)
                                    scope.launch { dragOffsetX.snapTo(target) }
                                }
                            } else {
                                change.consume()
                                val target = totalDx.coerceAtLeast(0f)
                                scope.launch { dragOffsetX.snapTo(target) }
                            }
                        }
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Full-page Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回对话",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "对话时间轴",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$turnCount 轮对话 · 右滑返回",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (currentEntryNodeId != null) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                activeFilter = TimelineFilter.ALL
                                query = ""
                                val targetIdx = entries.indexOfFirst { it.nodeId == currentEntryNodeId }
                                if (targetIdx >= 0) {
                                    scope.launch {
                                        timelineListState.animateScrollToItem((targetIdx - 1).coerceAtLeast(0))
                                    }
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_my_location),
                                contentDescription = "定位当前位置",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onJumpTop()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_upward),
                            contentDescription = "跳到顶部",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onJumpBottom()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_downward),
                            contentDescription = "跳到最新",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Search bar + filter chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (entries.size > 4) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    text = "搜索消息、模型或 #轮次…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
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

                    if (bookmarkCount > 0 || compactionCount > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = activeFilter == TimelineFilter.ALL,
                                onClick = {
                                    haptics.tick()
                                    activeFilter = TimelineFilter.ALL
                                },
                                label = { Text("全部 ($turnCount)") }
                            )
                            if (bookmarkCount > 0 || activeFilter == TimelineFilter.BOOKMARKED) {
                                FilterChip(
                                    selected = activeFilter == TimelineFilter.BOOKMARKED,
                                    onClick = {
                                        haptics.tick()
                                        activeFilter = if (activeFilter == TimelineFilter.BOOKMARKED) TimelineFilter.ALL else TimelineFilter.BOOKMARKED
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(
                                                if (activeFilter == TimelineFilter.BOOKMARKED) R.drawable.ic_bookmark_filled
                                                else R.drawable.ic_bookmark
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("收藏 ($bookmarkCount)") }
                                )
                            }
                            if (compactionCount > 0 || activeFilter == TimelineFilter.COMPACTION) {
                                FilterChip(
                                    selected = activeFilter == TimelineFilter.COMPACTION,
                                    onClick = {
                                        haptics.tick()
                                        activeFilter = if (activeFilter == TimelineFilter.COMPACTION) TimelineFilter.ALL else TimelineFilter.COMPACTION
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_compress),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("压缩点 ($compactionCount)") }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))

                // Fast LazyColumn list
                LazyColumn(
                    state = timelineListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item(key = "empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (activeFilter) {
                                        TimelineFilter.BOOKMARKED -> "还没有收藏的消息节点"
                                        TimelineFilter.COMPACTION -> "还没有上下文压缩点"
                                        TimelineFilter.ALL -> "没有匹配的对话节点"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    items(
                        items = filtered,
                        key = { it.nodeId },
                        contentType = { if (it.isCompaction) "compaction" else "turn" }
                    ) { entry ->
                        val isCurrent = currentEntryNodeId != null && entry.nodeId == currentEntryNodeId
                        if (entry.isCompaction) {
                            CompactionTimelineCard(
                                entry = entry,
                                isCurrent = isCurrent,
                                timeFmt = timeFmt,
                                onClick = {
                                    haptics.tick()
                                    onJumpToNode(entry.nodeId)
                                    onDismiss()
                                }
                            )
                        } else {
                            TurnTimelineCard(
                                entry = entry,
                                isCurrent = isCurrent,
                                timeFmt = timeFmt,
                                onClick = {
                                    haptics.tick()
                                    onJumpToNode(entry.nodeId)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactionTimelineCard(
    entry: TimelineEntry,
    isCurrent: Boolean,
    timeFmt: SimpleDateFormat,
    onClick: () -> Unit
) {
    val timeText = remember(entry.timestamp) {
        if (entry.timestamp > 0L) timeFmt.format(Date(entry.timestamp)) else ""
    }
    val accentColor = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 0.5.dp,
            color = if (isCurrent) accentColor.copy(alpha = 0.8f) else accentColor.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, 10.dp.toPx()),
                            size = Size(3.5.dp.toPx(), (size.height - 20.dp.toPx()).coerceAtLeast(8.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                } else Modifier
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_compress),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "上下文压缩检查点",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isCurrent) {
                        CurrentPositionBadge()
                    }
                }
                if (entry.preview.isNotBlank()) {
                    Text(
                        text = entry.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TurnTimelineCard(
    entry: TimelineEntry,
    isCurrent: Boolean,
    timeFmt: SimpleDateFormat,
    onClick: () -> Unit
) {
    val timeText = remember(entry.timestamp) {
        if (entry.timestamp > 0L) timeFmt.format(Date(entry.timestamp)) else ""
    }
    val shortModel = remember(entry.assistantModel) {
        entry.assistantModel?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 0.5.dp,
            color = if (isCurrent) accentColor.copy(alpha = 0.78f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, 12.dp.toPx()),
                            size = Size(3.5.dp.toPx(), (size.height - 24.dp.toPx()).coerceAtLeast(10.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Turn metadata header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "#${entry.turnNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (isCurrent) {
                    CurrentPositionBadge()
                }
                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (entry.isBookmarked) {
                    Icon(
                        painter = painterResource(R.drawable.ic_bookmark_filled),
                        contentDescription = "已收藏",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // User message section (distinct bright foreground + "你" marker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "你",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = entry.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // Assistant reply section (visually indented with subtle vertical rail & muted tone)
            if (!entry.assistantPreview.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(34.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = shortModel ?: "助手回复",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = entry.assistantPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentPositionBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Text(
                text = "当前位置",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

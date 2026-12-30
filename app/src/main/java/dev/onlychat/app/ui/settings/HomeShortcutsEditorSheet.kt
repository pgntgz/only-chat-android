package dev.onlychat.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.onlychat.app.R
import dev.onlychat.app.data.prefs.HomeShortcutId
import dev.onlychat.app.data.prefs.HomeShortcutLayout
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EShapePreset

private fun shortcutIconRes(id: HomeShortcutId): Int = when (id) {
    HomeShortcutId.PROVIDERS -> R.drawable.ic_dns
    HomeShortcutId.ASSISTANTS -> R.drawable.ic_person
    HomeShortcutId.STATS -> R.drawable.ic_data_usage
    HomeShortcutId.SETTINGS -> R.drawable.ic_palette
    HomeShortcutId.SEARCH -> R.drawable.ic_search
    HomeShortcutId.RESEARCH -> R.drawable.ic_public
    HomeShortcutId.SYNC -> R.drawable.ic_swap_horiz
    HomeShortcutId.BACKUP -> R.drawable.ic_history
    HomeShortcutId.SEARCH_SETTINGS -> R.drawable.ic_tune
    HomeShortcutId.FONTS -> R.drawable.ic_text_fields
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeShortcutsEditorDialog(
    enabledShortcuts: List<HomeShortcutId>,
    layout: HomeShortcutLayout,
    shapeMap: Map<HomeShortcutId, M3EShapePreset>,
    onShortcutsChange: (List<HomeShortcutId>) -> Unit,
    onLayoutChange: (HomeShortcutLayout) -> Unit,
    onShapeChange: (HomeShortcutId, M3EShapePreset) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var expandingShapeFor by remember { mutableStateOf<HomeShortcutId?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "首页快捷入口",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            haptics.tick()
                            val defaults = listOf(
                                HomeShortcutId.PROVIDERS,
                                HomeShortcutId.ASSISTANTS,
                                HomeShortcutId.STATS,
                                HomeShortcutId.SETTINGS
                            )
                            onShortcutsChange(defaults)
                            onLayoutChange(HomeShortcutLayout.ROW_4)
                            HomeShortcutId.entries.forEach { onShapeChange(it, it.defaultShape) }
                            expandingShapeFor = null
                        }
                    ) {
                        Text("重置")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "layout_picker") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "排列方式",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = MaterialTheme.colorScheme.primary
                            )
                            SegmentedChoice(
                                options = HomeShortcutLayout.entries.map { it to it.label },
                                selected = layout,
                                onSelect = onLayoutChange
                            )
                        }
                    }

                    item(key = "active_header") {
                        Text(
                            text = "已启用（${enabledShortcuts.size} / 8）· 点图标选形状",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    itemsIndexed(
                        items = enabledShortcuts,
                        key = { _, id -> id.name }
                    ) { idx, id ->
                        val shape = shapeMap[id] ?: id.defaultShape
                        val expanded = expandingShapeFor == id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(shape.toComposeShape())
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .clickable {
                                                haptics.tick()
                                                expandingShapeFor = if (expanded) null else id
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(shortcutIconRes(id)),
                                            contentDescription = id.label,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = id.label,
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = shape.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            haptics.tick()
                                            val list = enabledShortcuts.toMutableList()
                                            val prev = list[idx - 1]
                                            list[idx - 1] = id
                                            list[idx] = prev
                                            onShortcutsChange(list)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_expand_less),
                                            contentDescription = "上移",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        enabled = idx < enabledShortcuts.lastIndex,
                                        onClick = {
                                            haptics.tick()
                                            val list = enabledShortcuts.toMutableList()
                                            val next = list[idx + 1]
                                            list[idx + 1] = id
                                            list[idx] = next
                                            onShortcutsChange(list)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_expand_more),
                                            contentDescription = "下移",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        enabled = enabledShortcuts.size > 1,
                                        onClick = {
                                            haptics.tick()
                                            onShortcutsChange(enabledShortcuts.filterNot { it == id })
                                            if (expandingShapeFor == id) expandingShapeFor = null
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = "移除",
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                if (expanded) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        M3EShapePreset.entries.forEach { preset ->
                                            val selected = preset == shape
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .width(56.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        haptics.tick()
                                                        onShapeChange(id, preset)
                                                    }
                                                    .padding(vertical = 4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(preset.toComposeShape())
                                                        .background(
                                                            if (selected) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.secondaryContainer
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(
                                                            if (selected) R.drawable.ic_check else shortcutIconRes(id)
                                                        ),
                                                        contentDescription = preset.label,
                                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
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

                    val available = HomeShortcutId.entries.filter { it !in enabledShortcuts }
                    if (available.isNotEmpty()) {
                        item(key = "add_more") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "添加更多入口",
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    available.forEach { id ->
                                        FilterChip(
                                            selected = false,
                                            enabled = enabledShortcuts.size < 8,
                                            onClick = {
                                                haptics.tick()
                                                onShortcutsChange(enabledShortcuts + id)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    painter = painterResource(shortcutIconRes(id)),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text(id.label) }
                                        )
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
}

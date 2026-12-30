package dev.onlychat.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.BuildConfig
import dev.onlychat.app.R
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.prefs.ChatBackgroundStyle
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.data.search.SearchIndexState
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EPaletteStyle
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.SettingsCategoryIcon
import dev.onlychat.app.ui.theme.SettingsIconStyle
import dev.onlychat.app.ui.theme.withTabularNumerals

/**
 * Reorganized Settings Hub with crDroid-inspired customizable icon styles and
 * clean 3-group balanced information architecture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    providerCount: Int,
    configuredProviderCount: Int,
    modelCount: Int,
    assistantCount: Int,
    themeMode: ThemeMode,
    colorPreset: AppColorPreset,
    paletteStyle: M3EPaletteStyle = M3EPaletteStyle.EXPRESSIVE,
    chatBackgroundStyle: ChatBackgroundStyle,
    uiFontLabel: String,
    panguSpacingEnabled: Boolean,
    settingsIconStyle: SettingsIconStyle = SettingsIconStyle.UNIFIED_TONAL,
    settingsUnifiedShape: M3EShapePreset = M3EShapePreset.CIRCLE,
    webSearchEngine: WebSearchEngine = WebSearchEngine.GOOGLE_GROUNDING,
    contextTurnLimit: Int,
    contextTokenLimit: Int,
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    searchIndexState: SearchIndexState,
    onNavigateRoute: (route: String, focusKey: String?) -> Unit,
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    val searchMatches = remember(query) { SettingsRegistry.filter(query) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                title = { Text("设置") },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Instant persistent Settings search bar
            item(key = "settings_search_bar") {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            text = "搜索设置（中英 / 拼音首字母）",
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
                        AnimatedVisibility(
                            visible = query.isNotEmpty(),
                            enter = fadeIn(Motion.effectsFast()),
                            exit = fadeOut(Motion.effectsFast())
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    query = ""
                                }
                            ) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                )
            }

            if (query.isNotBlank()) {
                if (searchMatches.isEmpty()) {
                    item(key = "search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "未找到与「${query.trim()}」匹配的设置项",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(items = searchMatches, key = { it.id }) { entry ->
                        Surface(
                            onClick = {
                                haptics.tick()
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onNavigateRoute(entry.route, entry.focusKey.ifBlank { null })
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = entry.categoryTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Group 1: Core AI & Search
                item(key = "group_core") {
                    SettingsGroup(title = "核心能力") {
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_dns,
                                variedShape = M3EShapePreset.CLOVER_4,
                                variedContainer = MaterialTheme.colorScheme.primaryContainer,
                                variedContent = MaterialTheme.colorScheme.onPrimaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "模型与服务商",
                                subtitle = "$configuredProviderCount / $providerCount 已配 · $modelCount 模型",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.MODELS, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_person,
                                variedShape = M3EShapePreset.COOKIE_9,
                                variedContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                variedContent = MaterialTheme.colorScheme.onTertiaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "角色与提示词",
                                subtitle = "$assistantCount 个角色 · 提示词模块",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.ASSISTANTS, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_public,
                                variedShape = M3EShapePreset.SUNNY,
                                variedContainer = MaterialTheme.colorScheme.secondaryContainer,
                                variedContent = MaterialTheme.colorScheme.onSecondaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "联网与深度研究",
                                subtitle = webSearchEngine.label,
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.SEARCH_RESEARCH, null)
                                }
                            )
                        }
                    }
                }

                // Group 2: Look, Style & Chat Experience
                item(key = "group_experience") {
                    val panguLabel = if (panguSpacingEnabled) "盘古之白开" else "盘古之白关"
                    val contextSummary = when {
                        contextTurnLimit == 0 && contextTokenLimit == 0 -> "不限上下文"
                        contextTurnLimit > 0 && contextTokenLimit > 0 -> "$contextTurnLimit 轮 / ${contextTokenLimit}t"
                        contextTurnLimit > 0 -> "最近 $contextTurnLimit 轮"
                        else -> "上限 $contextTokenLimit tokens"
                    }
                    val metricsLabel = when {
                        !showUsageBar -> "隐藏用量栏"
                        showDetailedMetrics -> "完整指标"
                        else -> "精简用量"
                    }
                    SettingsGroup(title = "外观与体验") {
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_palette,
                                variedShape = M3EShapePreset.SOFT_BURST,
                                variedContainer = MaterialTheme.colorScheme.primaryFixed,
                                variedContent = MaterialTheme.colorScheme.onPrimaryFixed,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "主题与色彩",
                                subtitle = "${themeMode.label} · ${paletteStyle.label} · ${chatBackgroundStyle.label}",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.APPEARANCE, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_text_fields,
                                variedShape = M3EShapePreset.SLANTED,
                                variedContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                variedContent = MaterialTheme.colorScheme.onTertiaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "形状、图标与排版",
                                subtitle = "${settingsIconStyle.label} · $uiFontLabel · $panguLabel",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.STYLE_TYPOGRAPHY, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_forum,
                                variedShape = M3EShapePreset.PILL,
                                variedContainer = MaterialTheme.colorScheme.secondaryContainer,
                                variedContent = MaterialTheme.colorScheme.onSecondaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "对话、流式与显示",
                                subtitle = "$contextSummary · $metricsLabel",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.CHAT_CONTEXT, null)
                                }
                            )
                        }
                    }
                }

                // Group 3: Data, Sync & About
                item(key = "group_system") {
                    val indexStatus = when {
                        searchIndexState.isIndexing -> "索引构建中（${searchIndexState.indexedCount}/${searchIndexState.totalCount}）"
                        searchIndexState.isReady -> "FTS5 就绪（${searchIndexState.indexedCount} 条）"
                        else -> "等待建索引"
                    }
                    SettingsGroup(title = "数据与系统") {
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_data_usage,
                                variedShape = M3EShapePreset.ARCH,
                                variedContainer = MaterialTheme.colorScheme.secondaryContainer,
                                variedContent = MaterialTheme.colorScheme.onSecondaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "使用统计",
                                subtitle = "按时间查看用量与排行",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.USAGE_STATS, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_swap_horiz,
                                variedShape = M3EShapePreset.GEM,
                                variedContainer = MaterialTheme.colorScheme.primaryContainer,
                                variedContent = MaterialTheme.colorScheme.onPrimaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "远端同步",
                                subtitle = "WebDAV · S3 / R2 · Syncthing",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.REMOTE_SYNC, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_history,
                                variedShape = M3EShapePreset.COOKIE_6,
                                variedContainer = MaterialTheme.colorScheme.tertiaryContainer,
                                variedContent = MaterialTheme.colorScheme.onTertiaryContainer,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "备份、导入与索引",
                                subtitle = "备份恢复 · 导入记录 · $indexStatus",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.DATA_INDEX, null)
                                }
                            )
                        }
                        item {
                            SettingsHubRow(
                                iconRes = R.drawable.ic_info,
                                variedShape = M3EShapePreset.HEART,
                                variedContainer = MaterialTheme.colorScheme.secondaryFixed,
                                variedContent = MaterialTheme.colorScheme.onSecondaryFixed,
                                iconStyle = settingsIconStyle,
                                unifiedShape = settingsUnifiedShape,
                                title = "关于与许可",
                                subtitle = "v${BuildConfig.VERSION_NAME} · GNU AGPL-3.0",
                                onClick = {
                                    haptics.tick()
                                    onNavigateRoute(SettingsRoutes.ABOUT, null)
                                }
                            )
                        }
                    }
                }

                item(key = "footer_space") {
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsHubRow(
    iconRes: Int,
    variedShape: M3EShapePreset,
    variedContainer: Color,
    variedContent: Color,
    iconStyle: SettingsIconStyle,
    unifiedShape: M3EShapePreset,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    ListItem(
        leadingContent = {
            SettingsCategoryIcon(
                iconRes = iconRes,
                variedShape = variedShape,
                unifiedShape = unifiedShape,
                iconStyle = iconStyle,
                variedContainerColor = variedContainer,
                variedContentColor = variedContent,
                size = 38.dp,
                iconSize = 19.dp
            )
        },
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    )
}

@Composable
internal fun SettingsNavRow(
    iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ListItem(
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        },
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    )
}

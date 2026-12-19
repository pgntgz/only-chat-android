package dev.onlychat.app.ui.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.BuildConfig
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.prefs.CompactPromptPresets
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.SwitchItem
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.CodeTextStyle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    assistants: List<AssistantEntity>,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    pureBlack: Boolean,
    hapticsEnabled: Boolean,
    fontScale: Float,
    enterToSend: Boolean,
    autoScrollStreaming: Boolean,
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    contextTurnLimit: Int,
    compactPrompt: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onEnterToSendChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onShowUsageBarChange: (Boolean) -> Unit,
    onShowDetailedMetricsChange: (Boolean) -> Unit,
    onContextTurnLimitChange: (Int) -> Unit,
    onCompactPromptChange: (String) -> Unit,
    onOpenProviders: () -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenImport: () -> Unit,
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showCompactPromptDialog by remember { mutableStateOf(false) }

    val configuredProviders = remember(providers) { providers.count { it.apiKey.isNotBlank() } }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 1. Providers & Roles (collapsed cleanly into dedicated sub-screens)
            item(key = "core") {
                SettingsGroup(title = "模型与角色") {
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_dns,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "服务商与模型",
                            subtitle = "已配置 $configuredProviders / ${providers.size} 个服务商 · ${models.size} 个模型",
                            onClick = {
                                haptics.tick()
                                onOpenProviders()
                            }
                        )
                    }
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_person,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "角色与提示词模块",
                            subtitle = "共 ${assistants.size} 个角色 · 管理提示词预设与可复用模块",
                            onClick = {
                                haptics.tick()
                                onOpenAssistants()
                            }
                        )
                    }
                }
            }

            // 2. Appearance & Typography
            item(key = "appearance") {
                SettingsGroup(title = "外观与排版") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_palette),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text("主题模式", style = MaterialTheme.typography.bodyLarge)
                            }
                            SegmentedChoice(
                                options = ThemeMode.entries.map { it to it.label },
                                selected = themeMode,
                                onSelect = onThemeModeChange
                            )
                        }
                    }
                    item {
                        val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_auto_awesome,
                            title = "动态取色",
                            subtitle = if (dynamicSupported) "跟随系统壁纸生成 Material You 配色" else "需要 Android 12 及以上版本",
                            checked = dynamicSupported && dynamicColor,
                            enabled = dynamicSupported,
                            onCheckedChange = onDynamicColorChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_contrast,
                            title = "纯黑背景",
                            subtitle = "深色模式下使用 OLED 纯黑底色",
                            checked = pureBlack,
                            onCheckedChange = onPureBlackChange
                        )
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_text_fields),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "全局字体大小",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(fontScale * 100).roundToInt()}%",
                                    style = CodeTextStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = fontScale,
                                onValueChange = { raw ->
                                    val snapped = (raw * 20f).roundToInt() / 20f
                                    if (snapped != fontScale) {
                                        haptics.tick()
                                        onFontScaleChange(snapped)
                                    }
                                },
                                valueRange = 0.85f..1.30f,
                                steps = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_vibration,
                            title = "触感反馈",
                            subtitle = "发送、滑块、切换与长按操作提供细腻震动",
                            checked = hapticsEnabled,
                            onCheckedChange = onHapticsChange
                        )
                    }
                }
            }

            // 3. Chat & Interaction
            item(key = "interaction") {
                SettingsGroup(title = "对话与交互") {
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_keyboard_return,
                            title = "回车直接发送",
                            subtitle = "开启后按键盘发送键立即发出消息（适合外接键盘）",
                            checked = enterToSend,
                            onCheckedChange = onEnterToSendChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_vertical_align_bottom,
                            title = "流式输出自动跟随",
                            subtitle = "生成回复时自动滚动到最底部（手动上滑时自动暂停）",
                            checked = autoScrollStreaming,
                            onCheckedChange = onAutoScrollChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_data_usage,
                            title = "显示用量与缓存栏",
                            subtitle = "默认仅展示精简的上传 ↑ / 缓存 ⚡ / 下载 ↓ Token 数",
                            checked = showUsageBar,
                            onCheckedChange = onShowUsageBarChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_info,
                            title = "显示扩展指标",
                            subtitle = "在用量栏下方额外显示实际路由节点与首字/总耗时",
                            checked = showDetailedMetrics,
                            enabled = showUsageBar,
                            onCheckedChange = onShowDetailedMetricsChange
                        )
                    }
                }
            }

            // 4. Context & Compaction
            item(key = "context") {
                SettingsGroup(title = "上下文与压缩") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_layers),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text("默认历史轮数上限", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = if (contextTurnLimit == 0) "不限制（携带全部历史，遇到压缩检查点则从检查点起算）"
                                        else "每次请求最多携带最近 $contextTurnLimit 轮消息",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0 to "不限", 10 to "10 轮", 20 to "20 轮", 40 to "40 轮", 80 to "80 轮").forEach { (limit, label) ->
                                    FilterChip(
                                        selected = contextTurnLimit == limit,
                                        onClick = {
                                            haptics.tick()
                                            onContextTurnLimitChange(limit)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_compress,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = "上下文压缩提示词",
                            subtitle = compactPrompt.lineSequence().firstOrNull().orEmpty(),
                            onClick = {
                                haptics.tick()
                                showCompactPromptDialog = true
                            }
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_restart_alt),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            headlineContent = { Text("重置自动最低思考缓存") },
                            supportingContent = { Text("清除各模型已自动探测的最低思考档位记录") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.confirm()
                                    ThinkingCapabilityRegistry.clearLearnedCache()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已清除最低思考自动探测缓存")
                                    }
                                }
                        )
                    }
                }
            }

            // 5. Data
            item(key = "data") {
                SettingsGroup(title = "数据") {
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_history,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "导入历史记录",
                            subtitle = "流式导入 Cherry Studio (.zip/.json) 与 RikkaHub (.zip/.db)",
                            onClick = {
                                haptics.tick()
                                onOpenImport()
                            }
                        )
                    }
                }
            }

            // 6. About
            item(key = "about") {
                SettingsGroup(title = "关于") {
                    item {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_info),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            headlineContent = { Text("版本") },
                            trailingContent = {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = CodeTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_description),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            headlineContent = { Text("开源许可") },
                            supportingContent = { Text("100% FOSS 依赖 · 纯粹 API 策略优先聊天客户端") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showCompactPromptDialog) {
        var draft by remember(compactPrompt) { mutableStateOf(compactPrompt) }
        AlertDialog(
            onDismissRequest = { showCompactPromptDialog = false },
            title = { Text("上下文压缩提示词") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "快捷预设：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactPromptPresets.ALL.forEach { preset ->
                            FilterChip(
                                selected = draft.trim() == preset.prompt.trim(),
                                onClick = {
                                    haptics.tick()
                                    draft = preset.prompt
                                },
                                label = { Text(preset.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("自定义压缩指令") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onCompactPromptChange(draft.trim())
                        showCompactPromptDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompactPromptDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SettingsNavRow(
    iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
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
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    )
}

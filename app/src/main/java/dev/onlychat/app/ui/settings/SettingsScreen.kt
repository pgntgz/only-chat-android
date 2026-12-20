package dev.onlychat.app.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.BuildConfig
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.prefs.AuxThinkingMode
import dev.onlychat.app.data.prefs.BackgroundStorage
import dev.onlychat.app.data.prefs.ChatBackgroundStyle
import dev.onlychat.app.data.prefs.CompactPromptPresets
import dev.onlychat.app.data.prefs.DownloadableFont
import dev.onlychat.app.data.prefs.DownloadableFonts
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.SwitchItem
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.CodeTextStyle
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.resolveDarkTheme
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
    colorPreset: AppColorPreset,
    pureBlack: Boolean,
    chatBackgroundStyle: ChatBackgroundStyle,
    chatBackgroundImagePath: String,
    chatBackgroundDim: Float,
    chatBackgroundBlur: Float,
    hapticsEnabled: Boolean,
    fontScale: Float,
    customFontFile: String,
    customFontLabel: String,
    enterToSend: Boolean,
    autoScrollStreaming: Boolean,
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    contextTurnLimit: Int,
    contextTokenLimit: Int,
    compactPrompt: String,
    auxModelId: String,
    auxThinkingMode: AuxThinkingMode,
    autoTitleEnabled: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onColorPresetChange: (AppColorPreset) -> Unit,
    onCustomFontChange: (String, String) -> Unit,
    onClearCustomFont: () -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onChatBackgroundStyleChange: (ChatBackgroundStyle) -> Unit,
    onChatBackgroundImageChange: (String) -> Unit,
    onChatBackgroundDimChange: (Float) -> Unit,
    onChatBackgroundBlurChange: (Float) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onEnterToSendChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onShowUsageBarChange: (Boolean) -> Unit,
    onShowDetailedMetricsChange: (Boolean) -> Unit,
    onContextTurnLimitChange: (Int) -> Unit,
    onContextTokenLimitChange: (Int) -> Unit,
    onCompactPromptChange: (String) -> Unit,
    onAuxModelIdChange: (String) -> Unit,
    onAuxThinkingModeChange: (AuxThinkingMode) -> Unit,
    onTestAuxModel: suspend () -> Result<String>,
    onAutoTitleEnabledChange: (Boolean) -> Unit,
    onOpenProviders: () -> Unit,
    onOpenAssistants: () -> Unit,
    onOpenImport: () -> Unit,
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val isDark = resolveDarkTheme(themeMode)
    var showCompactPromptDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showAuxModelDialog by remember { mutableStateOf(false) }
    var showCustomTokenLimitDialog by remember { mutableStateOf(false) }
    var isTestingAux by remember { mutableStateOf(false) }
    var downloadingFontId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                FontManager.importFontFromUri(context, uri)
                    .onSuccess { (fileName, label) ->
                        if (customFontFile.isNotBlank() && customFontFile != fileName) {
                            FontManager.deleteFontFile(context, customFontFile)
                        }
                        onCustomFontChange(fileName, label)
                        haptics.confirm()
                        snackbarHostState.showSnackbar("已应用字体：$label")
                    }
                    .onFailure { e ->
                        snackbarHostState.showSnackbar("导入字体失败：${e.message}")
                    }
            }
        }
    }

    val bgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                BackgroundStorage.importBackground(context, uri)
                    .onSuccess { path ->
                        onChatBackgroundImageChange(path)
                        onChatBackgroundStyleChange(ChatBackgroundStyle.CUSTOM_IMAGE)
                        haptics.confirm()
                        snackbarHostState.showSnackbar("已应用自定义聊天背景")
                    }
                    .onFailure { e ->
                        snackbarHostState.showSnackbar("导入背景图片失败：${e.message}")
                    }
            }
        }
    }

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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_auto_awesome),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text("配色方案", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = "当前：${colorPreset.label} · ${colorPreset.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppColorPreset.entries.forEach { preset ->
                                    if (preset == AppColorPreset.DYNAMIC && !dynamicSupported) return@forEach
                                    val selected = colorPreset == preset
                                    val bgPreview = Color(if (isDark) preset.swatchSurfaceDark else preset.swatchSurfaceLight)
                                    val accentPreview = Color(preset.swatchPrimary)
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onColorPresetChange(preset)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 0.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .width(86.dp)
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(bgPreview),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                        .background(accentPreview)
                                                )
                                                if (selected) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_check),
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_image),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text("聊天阅读背景", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = "当前：${chatBackgroundStyle.label} · ${chatBackgroundStyle.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChatBackgroundStyle.entries.forEach { style ->
                                    val selected = chatBackgroundStyle == style
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            if (style == ChatBackgroundStyle.CUSTOM_IMAGE && chatBackgroundImagePath.isBlank()) {
                                                bgPickerLauncher.launch(arrayOf("image/*"))
                                            } else {
                                                onChatBackgroundStyleChange(style)
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 0.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .width(92.dp)
                                                .padding(horizontal = 8.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(style.previewBg)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(0.6f)
                                                            .height(5.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(style.previewFg).copy(alpha = 0.85f))
                                                            .align(Alignment.Start)
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(0.45f)
                                                            .height(8.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(Color(style.previewBubble))
                                                            .align(Alignment.End)
                                                    )
                                                }
                                                if (style == ChatBackgroundStyle.CUSTOM_IMAGE) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_image),
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = style.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = chatBackgroundStyle == ChatBackgroundStyle.CUSTOM_IMAGE,
                                enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                                exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                haptics.tick()
                                                bgPickerLauncher.launch(arrayOf("image/*"))
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_image),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (chatBackgroundImagePath.isBlank()) "选择背景图片" else "更换背景图片")
                                        }
                                        if (chatBackgroundImagePath.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    haptics.tick()
                                                    BackgroundStorage.clearBackground(context, chatBackgroundImagePath)
                                                    onChatBackgroundImageChange("")
                                                    onChatBackgroundStyleChange(ChatBackgroundStyle.FOLLOW_THEME)
                                                }
                                            ) {
                                                Text("清除")
                                            }
                                        }
                                    }
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("背景遮罩浓度", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = "${(chatBackgroundDim * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Slider(
                                            value = chatBackgroundDim,
                                            onValueChange = onChatBackgroundDimChange,
                                            valueRange = 0.15f..0.85f
                                        )
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("背景模糊度", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    text = "${chatBackgroundBlur.roundToInt()} dp",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Slider(
                                                value = chatBackgroundBlur,
                                                onValueChange = onChatBackgroundBlurChange,
                                                valueRange = 0f..20f
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_text_fields,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = "界面与阅读字体",
                            subtitle = if (customFontFile.isBlank()) {
                                "系统默认 · 支持一键下载思源等宽黑体或导入本地字体"
                            } else {
                                "当前：$customFontLabel"
                            },
                            onClick = {
                                haptics.tick()
                                showFontDialog = true
                            }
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
                            subtitle = "默认仅展示精简的上传 ↑ / 缓存 / 下载 ↓ Token 数",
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
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_auto_awesome,
                            title = "自动生成对话标题",
                            subtitle = "新对话首轮回复完成后，自动总结简短中文标题",
                            checked = autoTitleEnabled,
                            onCheckedChange = onAutoTitleEnabledChange
                        )
                    }
                    item {
                        val auxModel = remember(models, auxModelId) {
                            if (auxModelId.isBlank()) null else models.firstOrNull { it.id == auxModelId }
                        }
                        val auxProvider = remember(providers, auxModel) {
                            auxModel?.let { m -> providers.firstOrNull { it.id == m.providerId } }
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_bolt,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                title = "辅助快速模型",
                                subtitle = if (auxModel != null) {
                                    "${auxModel.displayName} (${auxProvider?.name ?: "未知服务商"})"
                                } else {
                                    "未指定（跟随当前对话模型）· 用于自动标题与角色简介"
                                },
                                onClick = {
                                    haptics.tick()
                                    showAuxModelDialog = true
                                }
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp, end = 16.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "辅助模型思考档位",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        enabled = !isTestingAux,
                                        onClick = {
                                            haptics.tick()
                                            isTestingAux = true
                                            scope.launch {
                                                onTestAuxModel()
                                                    .onSuccess { reply ->
                                                        haptics.confirm()
                                                        snackbarHostState.showSnackbar("辅助模型可用，回复：$reply")
                                                    }
                                                    .onFailure { err ->
                                                        snackbarHostState.showSnackbar("测试失败：${err.message ?: "未知错误"}")
                                                    }
                                                isTestingAux = false
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(if (isTestingAux) "测试中…" else "测试连接")
                                    }
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AuxThinkingMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = auxThinkingMode == mode,
                                            onClick = {
                                                haptics.tick()
                                                onAuxThinkingModeChange(mode)
                                            },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                }
                            }
                        }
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
                        val presetTokens = listOf(0 to "不限", 8000 to "8k", 16000 to "16k", 32000 to "32k", 64000 to "64k", 128000 to "128k")
                        val isCustomToken = presetTokens.none { it.first == contextTokenLimit }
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
                                    painter = painterResource(R.drawable.ic_data_usage),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text("上下文大小上限（估算 Token）", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = if (contextTokenLimit == 0) "不限制上下文大小"
                                        else "每次请求最多携带约 $contextTokenLimit tokens（始终保留最新消息与压缩摘要）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presetTokens.forEach { (limit, label) ->
                                    FilterChip(
                                        selected = contextTokenLimit == limit,
                                        onClick = {
                                            haptics.tick()
                                            onContextTokenLimitChange(limit)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                                FilterChip(
                                    selected = isCustomToken,
                                    onClick = {
                                        haptics.tick()
                                        showCustomTokenLimitDialog = true
                                    },
                                    label = { Text(if (isCustomToken) "$contextTokenLimit" else "自定义") }
                                )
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
                            supportingContent = { Text("GNU AGPLv3 · 100% FOSS 依赖 · 纯粹 API 策略优先聊天客户端") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showCustomTokenLimitDialog) {
        var draft by remember(contextTokenLimit) {
            mutableStateOf(if (contextTokenLimit > 0) contextTokenLimit.toString() else "32000")
        }
        AlertDialog(
            onDismissRequest = { showCustomTokenLimitDialog = false },
            title = { Text("自定义上下文 Token 上限") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { raw -> draft = raw.filter { it.isDigit() } },
                    label = { Text("估算 Token 上限（0 表示不限）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onContextTokenLimitChange(draft.toIntOrNull()?.coerceAtLeast(0) ?: 0)
                        showCustomTokenLimitDialog = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTokenLimitDialog = false }) {
                    Text("取消")
                }
            }
        )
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

    if (showFontDialog) {
        AlertDialog(
            onDismissRequest = {
                if (downloadingFontId == null) showFontDialog = false
            },
            title = { Text("界面与阅读字体") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Live preview sample
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "当前：${if (customFontFile.isBlank()) "系统默认" else customFontLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "你好，OnlyChat 2026。敏捷的棕狐跳过懒狗。",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "val ratio = 16f / 9f // 0O1lI",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // One-click downloadable fonts (no APK bloat!)
                    DownloadableFonts.ALL.forEach { font: DownloadableFont ->
                        val isDownloading = downloadingFontId == font.id
                        val isActive = customFontFile == font.fileName
                        val cachedFile = remember(font.fileName, customFontFile) {
                            FontManager.resolveFontFile(context, font.fileName)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isActive) 1.dp else 0.5.dp,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            ),
                            onClick = {
                                if (downloadingFontId != null) return@Surface
                                if (cachedFile != null) {
                                    onCustomFontChange(font.fileName, font.displayName)
                                    haptics.confirm()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已切换至：${font.displayName}")
                                    }
                                    showFontDialog = false
                                } else {
                                    downloadingFontId = font.id
                                    downloadProgress = 0f
                                    scope.launch {
                                        FontManager.downloadFont(
                                            context = context,
                                            font = font,
                                            onProgress = { downloadProgress = it }
                                        ).onSuccess { (fileName, label) ->
                                            downloadingFontId = null
                                            onCustomFontChange(fileName, label)
                                            haptics.confirm()
                                            snackbarHostState.showSnackbar("已下载并应用：$label")
                                            showFontDialog = false
                                        }.onFailure { e ->
                                            downloadingFontId = null
                                            snackbarHostState.showSnackbar("下载失败：${e.message}")
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            when {
                                                isActive -> R.drawable.ic_check_circle_filled
                                                cachedFile != null -> R.drawable.ic_text_fields
                                                else -> R.drawable.ic_cloud_download
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = font.displayName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${font.subtitle} · ${if (cachedFile != null) "已下载" else font.approxSizeLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isDownloading) {
                                    if (downloadProgress > 0f) {
                                        LinearProgressIndicator(
                                            progress = { downloadProgress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    Text(
                                        text = "正在下载… ${(downloadProgress * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Local file import button
                    OutlinedButton(
                        onClick = {
                            if (downloadingFontId == null) {
                                fontPickerLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        enabled = downloadingFontId == null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_folder_open),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("从本地导入 .ttf / .otf 字体")
                    }
                }
            },
            dismissButton = {
                if (customFontFile.isNotBlank() && downloadingFontId == null) {
                    TextButton(
                        onClick = {
                            onClearCustomFont()
                            haptics.tick()
                            showFontDialog = false
                            scope.launch {
                                snackbarHostState.showSnackbar("已恢复系统默认字体")
                            }
                        }
                    ) {
                        Text("恢复默认")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showFontDialog = false },
                    enabled = downloadingFontId == null
                ) {
                    Text("完成")
                }
            }
        )
    }

    if (showAuxModelDialog) {
        var filter by remember { mutableStateOf("") }
        val providerById = remember(providers) { providers.associateBy { it.id } }
        val filteredModels = remember(models, filter) {
            val q = filter.trim().lowercase()
            if (q.isBlank()) models
            else models.filter {
                it.displayName.lowercase().contains(q) ||
                    it.baseModelId.lowercase().contains(q) ||
                    providerById[it.providerId]?.name?.lowercase()?.contains(q) == true
            }
        }
        AlertDialog(
            onDismissRequest = { showAuxModelDialog = false },
            title = { Text("选择辅助快速模型") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "推荐指定一个低成本、高速度的模型（如 Flash / Mini 系列），用于自动生成对话标题与轻量辅助任务。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = { Text("筛选模型…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item(key = "follow_active") {
                            Surface(
                                onClick = {
                                    haptics.confirm()
                                    onAuxModelIdChange("")
                                    showAuxModelDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (auxModelId.isBlank()) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("跟随当前对话模型", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "不额外指定专用辅助模型",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (auxModelId.isBlank()) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        items(filteredModels.size, key = { filteredModels[it].id }) { idx ->
                            val m = filteredModels[idx]
                            val pName = providerById[m.providerId]?.name.orEmpty()
                            val selected = auxModelId == m.id
                            Surface(
                                onClick = {
                                    haptics.confirm()
                                    onAuxModelIdChange(m.id)
                                    showAuxModelDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (m.isFavorite) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_star_filled),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = m.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = pName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuxModelDialog = false }) {
                    Text("关闭")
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

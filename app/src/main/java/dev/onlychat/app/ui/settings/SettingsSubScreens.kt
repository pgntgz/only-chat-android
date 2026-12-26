package dev.onlychat.app.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.onlychat.app.BuildConfig
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.R
import dev.onlychat.app.data.backup.OcbBackupExporter
import dev.onlychat.app.data.backup.OcbBackupImporter
import dev.onlychat.app.data.backup.OcbCryptoException
import dev.onlychat.app.data.backup.OcbExportOptions
import dev.onlychat.app.data.backup.OcbScanResult
import dev.onlychat.app.data.backup.OcbStagedBackup
import dev.onlychat.app.service.TransferProgressUpdate
import dev.onlychat.app.service.TransferTaskState
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.model.CitationSource
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.websearch.RemoteMcpTool
import dev.onlychat.app.data.websearch.WebSearchConfig
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.data.prefs.AuxThinkingMode
import dev.onlychat.app.data.prefs.BackgroundStorage
import dev.onlychat.app.data.prefs.ChatBackgroundStyle
import dev.onlychat.app.data.prefs.CompactPromptPresets
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontPackCatalog
import dev.onlychat.app.data.prefs.PostStreamScrollMode
import dev.onlychat.app.data.prefs.StreamingAnimationStyle
import dev.onlychat.app.data.prefs.StreamingIndicatorSkin
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.ui.chat.StreamingSkinIndicator
import dev.onlychat.app.data.search.SearchIndexState
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.SwitchItem
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import dev.onlychat.app.ui.theme.resolveDarkTheme
import dev.onlychat.app.ui.theme.withTabularNumerals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** Pulse-highlights a setting block when navigated directly from Settings Search. */
@Composable
internal fun HighlightableSettingBox(
    focusKey: String,
    activeFocusKey: String?,
    content: @Composable () -> Unit
) {
    var pulsed by remember(activeFocusKey) { mutableStateOf(activeFocusKey == focusKey) }
    LaunchedEffect(activeFocusKey) {
        if (activeFocusKey == focusKey) {
            pulsed = true
            delay(1500)
            pulsed = false
        }
    }
    val bg by animateColorAsState(
        targetValue = if (pulsed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
        animationSpec = Motion.effectsDefault(),
        label = "settingFocusPulse"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    content: @Composable (PaddingValues) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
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
                title = { Text(title) },
                scrollBehavior = scrollBehavior
            )
        },
        content = content
    )
}

// =============================================================================
// 1. 模型与服务商
// =============================================================================
@Composable
fun ModelsSettingsScreen(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    auxModelId: String,
    auxThinkingMode: AuxThinkingMode,
    focusKey: String?,
    onAuxModelIdChange: (String) -> Unit,
    onAuxThinkingModeChange: (AuxThinkingMode) -> Unit,
    onTestAuxModel: suspend () -> Result<String>,
    onOpenProviders: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAuxModelDialog by remember { mutableStateOf(false) }
    var isTestingAux by remember { mutableStateOf(false) }
    val configuredProviders = remember(providers) { providers.count { it.apiKey.isNotBlank() } }

    SettingsSubScaffold(
        title = "模型与服务商",
        onBack = onBack,
        snackbarHostState = snackbarHostState
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "providers_nav") {
                SettingsGroup(title = "服务商配置") {
                    item {
                        HighlightableSettingBox("providers", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_dns,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "服务商与模型",
                                subtitle = "已配置 ${configuredProviderText(configuredProviders, providers.size)} · ${models.size} 个模型",
                                onClick = {
                                    haptics.tick()
                                    onOpenProviders()
                                }
                            )
                        }
                    }
                }
            }

            item(key = "aux_group") {
                val auxModel = remember(models, auxModelId) {
                    if (auxModelId.isBlank()) null else models.firstOrNull { it.id == auxModelId }
                }
                val auxProvider = remember(providers, auxModel) {
                    auxModel?.let { m -> providers.firstOrNull { it.id == m.providerId } }
                }
                SettingsGroup(title = "辅助快速模型") {
                    item {
                        HighlightableSettingBox("aux_model", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_bolt,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                title = "指定辅助模型",
                                subtitle = if (auxModel != null) {
                                    "${auxModel.displayName}（${auxProvider?.name ?: "未知服务商"}）"
                                } else {
                                    "未指定（跟随当前对话模型）· 用于自动标题与角色简介"
                                },
                                onClick = {
                                    haptics.tick()
                                    showAuxModelDialog = true
                                }
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("aux_thinking", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                                        }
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
                    item {
                        HighlightableSettingBox("reset_min_thinking", focusKey) {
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
            }
        }
    }

    if (showAuxModelDialog) {
        AlertDialog(
            onDismissRequest = { showAuxModelDialog = false },
            title = { Text("选择辅助快速模型") },
            text = {
                val provById = remember(providers) { providers.associateBy { it.id } }
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item {
                        ListItem(
                            leadingContent = {
                                RadioButton(selected = auxModelId.isBlank(), onClick = null)
                            },
                            headlineContent = { Text("跟随当前对话模型") },
                            supportingContent = { Text("未指定时自动复用正在聊天的模型") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                haptics.tick()
                                onAuxModelIdChange("")
                                showAuxModelDialog = false
                            }
                        )
                    }
                    items(models.size) { idx ->
                        val model = models[idx]
                        val prov = provById[model.providerId]
                        ListItem(
                            leadingContent = {
                                RadioButton(selected = auxModelId == model.id, onClick = null)
                            },
                            headlineContent = {
                                Text(
                                    text = model.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = "${prov?.name ?: "未知"} · ${model.baseModelId}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                haptics.tick()
                                onAuxModelIdChange(model.id)
                                showAuxModelDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuxModelDialog = false }) { Text("关闭") }
            }
        )
    }
}

private fun configuredProviderText(configured: Int, total: Int): String =
    "$configured / $total 个服务商"

// =============================================================================
// 3. 外观与排版
// =============================================================================
@Composable
fun AppearanceSettingsScreen(
    themeMode: ThemeMode,
    colorPreset: AppColorPreset,
    pureBlack: Boolean,
    chatBackgroundStyle: ChatBackgroundStyle,
    chatBackgroundImagePath: String,
    chatBackgroundDim: Float,
    chatBackgroundBlur: Float,
    uiFontId: String,
    uiFontLabel: String,
    codeFontId: String,
    codeFontLabel: String,
    fontScale: Float,
    panguSpacingEnabled: Boolean,
    punctuationCompressionEnabled: Boolean,
    codeLigaturesEnabled: Boolean,
    hapticsEnabled: Boolean,
    focusKey: String?,
    onThemeModeChange: (ThemeMode) -> Unit,
    onColorPresetChange: (AppColorPreset) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onChatBackgroundStyleChange: (ChatBackgroundStyle) -> Unit,
    onChatBackgroundImageChange: (String) -> Unit,
    onChatBackgroundDimChange: (Float) -> Unit,
    onChatBackgroundBlurChange: (Float) -> Unit,
    onUiFontChange: (id: String, label: String) -> Unit,
    onCodeFontChange: (id: String, label: String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onPanguSpacingChange: (Boolean) -> Unit,
    onPunctuationCompressionChange: (Boolean) -> Unit,
    onCodeLigaturesChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onOpenFontOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isDark = resolveDarkTheme(themeMode)
    val listState = rememberLazyListState()

    var showUiFontDialog by remember { mutableStateOf(false) }
    var showCodeFontDialog by remember { mutableStateOf(false) }
    var downloadingPackId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadStatus by remember { mutableStateOf("") }

    val uiFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                FontManager.importFontFromUri(context, uri)
                    .onSuccess { (file, label) ->
                        onUiFontChange("custom:$file", label)
                        haptics.confirm()
                        snackbarHostState.showSnackbar("已导入正文字体：$label")
                    }
                    .onFailure { e ->
                        snackbarHostState.showSnackbar("导入字体失败：${e.message}")
                    }
            }
        }
    }

    val codeFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                FontManager.importFontFromUri(context, uri)
                    .onSuccess { (file, label) ->
                        onCodeFontChange("custom:$file", label)
                        haptics.confirm()
                        snackbarHostState.showSnackbar("已导入代码字体：$label")
                    }
                    .onFailure { e ->
                        snackbarHostState.showSnackbar("导入字体失败：${e.message}")
                    }
            }
        }
    }

    val bgPicker = rememberLauncherForActivityResult(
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

    // Scroll straight to target section when entered via Settings Search
    LaunchedEffect(focusKey) {
        val targetIdx = when (focusKey) {
            "theme_mode", "color_preset", "chat_bg", "pure_black" -> 0
            "fonts", "font_onboarding", "font_scale", "pangu_spacing", "punct_compression", "code_ligatures" -> 1
            "haptics" -> 2
            else -> -1
        }
        if (targetIdx >= 0) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    SettingsSubScaffold(
        title = "外观与排版",
        onBack = onBack,
        snackbarHostState = snackbarHostState
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Theme, colors & chat background
            item(key = "theme_section") {
                SettingsGroup(title = "主题与背景") {
                    item {
                        HighlightableSettingBox("theme_mode", focusKey) {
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
                    }
                    item {
                        HighlightableSettingBox("color_preset", focusKey) {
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
                                                    .width(88.dp)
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
                    }
                    item {
                        HighlightableSettingBox("chat_bg", focusKey) {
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
                                                    bgPicker.launch(arrayOf("image/*"))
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
                                                    // Widened 92.dp -> 100.dp so "纸墨高对比" never truncates
                                                    .width(100.dp)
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
                                                    bgPicker.launch(arrayOf("image/*"))
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("背景遮罩浓度", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = "${(chatBackgroundDim * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Slider(
                                            value = chatBackgroundDim,
                                            onValueChange = onChatBackgroundDimChange,
                                            valueRange = 0.15f..0.85f
                                        )
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("背景模糊度", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    text = "${chatBackgroundBlur.roundToInt()} dp",
                                                    style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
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
                        HighlightableSettingBox("pure_black", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_contrast,
                                title = "纯黑背景（OLED）",
                                subtitle = "深色模式下使用纯粹黑色界面底色",
                                checked = pureBlack,
                                onCheckedChange = onPureBlackChange
                            )
                        }
                    }
                }
            }

            // Dual-track fonts & modern Chinese typography
            item(key = "typography_section") {
                SettingsGroup(title = "双轨字体与中文排版") {
                    item {
                        HighlightableSettingBox("fonts", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_text_fields,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "界面与正文字体轨",
                                subtitle = "当前：$uiFontLabel · 支持更纱 / 思源 / 文泉驿 / 本地导入",
                                onClick = {
                                    haptics.tick()
                                    showUiFontDialog = true
                                }
                            )
                        }
                    }
                    item {
                        SettingsNavRow(
                            iconRes = R.drawable.ic_code,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "代码与指标字体轨",
                            subtitle = "当前：$codeFontLabel · 独立应用于代码块、行内代码与检视器",
                            onClick = {
                                haptics.tick()
                                showCodeFontDialog = true
                            }
                        )
                    }
                    item {
                        HighlightableSettingBox("font_onboarding", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_auto_awesome,
                                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                title = "打开字体与排版引导页",
                                subtitle = "查看实时排版预览并一键下载推荐套装",
                                onClick = {
                                    haptics.tick()
                                    onOpenFontOnboarding()
                                }
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("font_scale", focusKey) {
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
                                        style = rememberCodeTextStyle().withTabularNumerals(),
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
                    }
                    item {
                        HighlightableSettingBox("pangu_spacing", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_text_fields,
                                title = "盘古之白（纯视觉留白）",
                                subtitle = "中西文自动留白，绝不污染复制文本",
                                checked = panguSpacingEnabled,
                                onCheckedChange = onPanguSpacingChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("punct_compression", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_tune,
                                title = "标点挤压（OpenType chws）",
                                subtitle = "优化连续全角标点间距",
                                checked = punctuationCompressionEnabled,
                                onCheckedChange = onPunctuationCompressionChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("code_ligatures", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_code,
                                title = "代码连字（calt / liga）",
                                subtitle = "Sarasa Mono 等字体编程连字",
                                checked = codeLigaturesEnabled,
                                onCheckedChange = onCodeLigaturesChange
                            )
                        }
                    }
                }
            }

            item(key = "haptics_section") {
                SettingsGroup(title = "反馈") {
                    item {
                        HighlightableSettingBox("haptics", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_vibration,
                                title = "触感反馈",
                                subtitle = "操作时提供细腻震动反馈",
                                checked = hapticsEnabled,
                                onCheckedChange = onHapticsChange
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showUiFontDialog) {
        val options = FontPackCatalog.UI_PACKS + listOf(FontPackCatalog.SARASA_MONO_SC_CODE)
        FontTrackPickerDialog(
            title = "选择界面与正文字体",
            systemLabel = "系统默认字体",
            systemId = "system",
            activeId = uiFontId,
            packs = options,
            downloadingPackId = downloadingPackId,
            downloadProgress = downloadProgress,
            downloadStatus = downloadStatus,
            onSelectSystem = {
                onUiFontChange("system", "系统默认")
                showUiFontDialog = false
            },
            onSelectPack = { pack ->
                if (FontManager.isPackInstalled(context, pack)) {
                    onUiFontChange(pack.id, pack.displayName)
                    showUiFontDialog = false
                } else {
                    downloadingPackId = pack.id
                    downloadProgress = 0f
                    downloadStatus = "准备连接官方 GitHub 仓库…"
                    scope.launch {
                        FontManager.downloadPack(context, pack) { p ->
                            downloadProgress = p.fraction
                            downloadStatus = p.statusText
                        }.onSuccess {
                            onUiFontChange(pack.id, pack.displayName)
                            haptics.confirm()
                            snackbarHostState.showSnackbar("已应用正文字体：${pack.displayName}")
                            showUiFontDialog = false
                        }.onFailure { err ->
                            haptics.reject()
                            snackbarHostState.showSnackbar("下载失败：${err.message}")
                        }
                        downloadingPackId = null
                    }
                }
            },
            onImportLocal = {
                showUiFontDialog = false
                uiFontPicker.launch(arrayOf("*/*"))
            },
            onDismiss = { showUiFontDialog = false }
        )
    }

    if (showCodeFontDialog) {
        FontTrackPickerDialog(
            title = "选择代码与指标字体",
            systemLabel = "系统等宽字体",
            systemId = "system_mono",
            activeId = codeFontId,
            packs = FontPackCatalog.CODE_PACKS,
            downloadingPackId = downloadingPackId,
            downloadProgress = downloadProgress,
            downloadStatus = downloadStatus,
            onSelectSystem = {
                onCodeFontChange("system_mono", "系统等宽")
                showCodeFontDialog = false
            },
            onSelectPack = { pack ->
                if (FontManager.isPackInstalled(context, pack)) {
                    onCodeFontChange(pack.id, pack.displayName)
                    showCodeFontDialog = false
                } else {
                    downloadingPackId = pack.id
                    downloadProgress = 0f
                    downloadStatus = "准备连接官方 GitHub 仓库…"
                    scope.launch {
                        FontManager.downloadPack(context, pack) { p ->
                            downloadProgress = p.fraction
                            downloadStatus = p.statusText
                        }.onSuccess {
                            onCodeFontChange(pack.id, pack.displayName)
                            haptics.confirm()
                            snackbarHostState.showSnackbar("已应用代码字体：${pack.displayName}")
                            showCodeFontDialog = false
                        }.onFailure { err ->
                            haptics.reject()
                            snackbarHostState.showSnackbar("下载失败：${err.message}")
                        }
                        downloadingPackId = null
                    }
                }
            },
            onImportLocal = {
                showCodeFontDialog = false
                codeFontPicker.launch(arrayOf("*/*"))
            },
            onDismiss = { showCodeFontDialog = false }
        )
    }
}

@Composable
private fun FontTrackPickerDialog(
    title: String,
    systemLabel: String,
    systemId: String,
    activeId: String,
    packs: List<dev.onlychat.app.data.prefs.FontPack>,
    downloadingPackId: String?,
    downloadProgress: Float,
    downloadStatus: String,
    onSelectSystem: () -> Unit,
    onSelectPack: (dev.onlychat.app.data.prefs.FontPack) -> Unit,
    onImportLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    AlertDialog(
        onDismissRequest = { if (downloadingPackId == null) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ListItem(
                    leadingContent = { RadioButton(selected = activeId == systemId, onClick = null) },
                    headlineContent = { Text(systemLabel) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = downloadingPackId == null) {
                        haptics.tick()
                        onSelectSystem()
                    }
                )
                packs.forEach { pack ->
                    val installed = FontManager.isPackInstalled(context, pack)
                    val isDownloading = downloadingPackId == pack.id
                    Column {
                        ListItem(
                            leadingContent = { RadioButton(selected = activeId == pack.id, onClick = null) },
                            headlineContent = { Text(pack.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    text = if (installed) "已下载 · ${pack.subtitle}" else "${pack.approxSizeLabel} · ${pack.subtitle}",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable(enabled = downloadingPackId == null) {
                                haptics.tick()
                                onSelectPack(pack)
                            }
                        )
                        if (isDownloading) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(downloadStatus, style = MaterialTheme.typography.labelSmall)
                                LinearProgressIndicator(
                                    progress = { downloadProgress },
                                    modifier = Modifier.fillMaxWidth().height(3.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(
                    onClick = onImportLocal,
                    enabled = downloadingPackId == null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("导入本地字体（.ttf / .otf / .ttc）")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = downloadingPackId == null
            ) {
                Text("关闭")
            }
        }
    )
}

// =============================================================================
// 4. 对话与上下文
// =============================================================================
@Composable
fun ChatContextSettingsScreen(
    enterToSend: Boolean,
    autoScrollStreaming: Boolean,
    streamingAnimStyle: StreamingAnimationStyle = StreamingAnimationStyle.TYPEWRITER,
    streamingIndicatorSkin: StreamingIndicatorSkin = StreamingIndicatorSkin.BRAND_SPIN,
    postStreamScrollMode: PostStreamScrollMode = PostStreamScrollMode.STAY_BOTTOM,
    autoTitleEnabled: Boolean,
    contextTurnLimit: Int,
    contextTokenLimit: Int,
    cacheFriendlyTrimming: Boolean = true,
    compactPrompt: String,
    webSearchEngine: WebSearchEngine = WebSearchEngine.GOOGLE_GROUNDING,
    webSearchBaseUrl: String = "",
    webSearchApiKey: String = "",
    webSearchGoogleCx: String = "",
    hasGoogleStudioProvider: Boolean = false,
    webSearchMaxResults: Int = 5,
    webSearchRewriteQuery: Boolean = true,
    researchMaxRounds: Int = 3,
    researchFetchPages: Boolean = true,
    researchUseAuxPlanner: Boolean = true,
    remoteMcpUrl: String = WebSearchEngine.REMOTE_MCP.defaultBaseUrl,
    remoteMcpAuthHeader: String = "",
    remoteMcpToolName: String = "",
    focusKey: String?,
    onEnterToSendChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onStreamingAnimStyleChange: (StreamingAnimationStyle) -> Unit = {},
    onStreamingIndicatorSkinChange: (StreamingIndicatorSkin) -> Unit = {},
    onPostStreamScrollModeChange: (PostStreamScrollMode) -> Unit = {},
    onAutoTitleEnabledChange: (Boolean) -> Unit,
    onContextTurnLimitChange: (Int) -> Unit,
    onContextTokenLimitChange: (Int) -> Unit,
    onCacheFriendlyTrimmingChange: (Boolean) -> Unit = {},
    onCompactPromptChange: (String) -> Unit,
    onWebSearchEngineChange: (WebSearchEngine) -> Unit = {},
    onWebSearchBaseUrlChange: (String) -> Unit = {},
    onWebSearchApiKeyChange: (String) -> Unit = {},
    onWebSearchGoogleCxChange: (String) -> Unit = {},
    onWebSearchMaxResultsChange: (Int) -> Unit = {},
    onWebSearchRewriteQueryChange: (Boolean) -> Unit = {},
    onResearchMaxRoundsChange: (Int) -> Unit = {},
    onResearchFetchPagesChange: (Boolean) -> Unit = {},
    onResearchUseAuxPlannerChange: (Boolean) -> Unit = {},
    onRemoteMcpUrlChange: (String) -> Unit = {},
    onRemoteMcpAuthHeaderChange: (String) -> Unit = {},
    onRemoteMcpToolNameChange: (String) -> Unit = {},
    onTestWebSearch: (suspend (WebSearchConfig, String) -> Result<List<CitationSource>>)? = null,
    onTestRemoteMcp: (suspend (String, String) -> Result<Pair<String, List<RemoteMcpTool>>>)? = null,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showCompactPromptDialog by remember { mutableStateOf(false) }
    var showCustomTokenLimitDialog by remember { mutableStateOf(false) }
    var testingSearch by remember { mutableStateOf(false) }
    var searchTestResult by remember { mutableStateOf<String?>(null) }
    var testingMcp by remember { mutableStateOf(false) }
    var mcpTestResult by remember { mutableStateOf<String?>(null) }
    var discoveredMcpTools by remember { mutableStateOf<List<RemoteMcpTool>>(emptyList()) }

    LaunchedEffect(focusKey) {
        val targetIdx = when (focusKey) {
            "enter_to_send", "auto_scroll", "auto_title" -> 0
            "streaming_skin", "streaming_anim", "post_stream_scroll" -> 1
            "context_turn_limit", "context_token_limit", "cache_friendly_trimming", "compact_prompt" -> 2
            "web_search_config" -> 3
            else -> -1
        }
        if (targetIdx >= 0) {
            delay(50)
            listState.animateScrollToItem(targetIdx)
        }
    }

    SettingsSubScaffold(
        title = "对话与上下文",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "chat_interaction") {
                SettingsGroup(title = "交互行为") {
                    item {
                        HighlightableSettingBox("enter_to_send", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_keyboard_return,
                                title = "回车直接发送",
                                subtitle = "开启后按键盘发送键立即发出消息（适合外接键盘）",
                                checked = enterToSend,
                                onCheckedChange = onEnterToSendChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("auto_scroll", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_vertical_align_bottom,
                                title = "流式输出自动跟随",
                                subtitle = "生成回复时贴底跟随，触碰或上滑立即交还控制权",
                                checked = autoScrollStreaming,
                                onCheckedChange = onAutoScrollChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("auto_title", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_auto_awesome,
                                title = "自动生成对话标题",
                                subtitle = "新对话首轮回复完成后，自动总结简短中文标题",
                                checked = autoTitleEnabled,
                                onCheckedChange = onAutoTitleEnabledChange
                            )
                        }
                    }
                }
            }

            item(key = "streaming_visuals_group") {
                SettingsGroup(title = "流式输出与动效皮肤") {
                    item {
                        HighlightableSettingBox("streaming_skin", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("思考与流式指示器小皮肤", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "独立应用于思考中、回复头部与流式输出最前沿，不与吐字方式绑定",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StreamingIndicatorSkin.entries.chunked(2).forEach { rowSkins ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowSkins.forEach { skin ->
                                            val selected = streamingIndicatorSkin == skin
                                            Surface(
                                                onClick = {
                                                    haptics.tick()
                                                    onStreamingIndicatorSkinChange(skin)
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                                                else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 0.5.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 96.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            StreamingSkinIndicator(
                                                                skin = skin,
                                                                modelId = "google/gemini-2.5-pro",
                                                                isActive = true,
                                                                size = 18.dp,
                                                                showOrbitRing = skin == StreamingIndicatorSkin.BRAND_SPIN,
                                                                durationMillis = 2000
                                                            )
                                                        }
                                                        if (selected) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.ic_check_circle_filled),
                                                                contentDescription = "已选中",
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = skin.label,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = skin.description,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (rowSkins.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        HighlightableSettingBox("streaming_anim", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("正文流式吐字方式", style = MaterialTheme.typography.titleSmall)
                                StreamingAnimationStyle.entries.forEach { style ->
                                    val selected = streamingAnimStyle == style
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onStreamingAnimStyleChange(style)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 0.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = style.label,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = style.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check_circle_filled),
                                                    contentDescription = "已选中",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        HighlightableSettingBox("post_stream_scroll", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("输出完成后滚动行为", style = MaterialTheme.typography.titleSmall)
                                PostStreamScrollMode.entries.forEach { mode ->
                                    val selected = postStreamScrollMode == mode
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onPostStreamScrollModeChange(mode)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 0.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = mode.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check_circle_filled),
                                                    contentDescription = "已选中",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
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

            item(key = "context_group") {
                SettingsGroup(title = "上下文限制与压缩") {
                    item {
                        HighlightableSettingBox("context_turn_limit", focusKey) {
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
                                            text = if (contextTurnLimit == 0) "不限制（遇到压缩检查点则从检查点起算）"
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
                    }
                    item {
                        HighlightableSettingBox("context_token_limit", focusKey) {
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
                                            else "每次请求最多携带约 $contextTokenLimit tokens",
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
                    }
                    item {
                        HighlightableSettingBox("cache_friendly_trimming", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_bolt,
                                title = "缓存友好阶梯裁剪",
                                subtitle = "触发轮数上限时按 4 轮批量裁剪而非每轮滑动，保持 KV 缓存前缀稳定",
                                checked = cacheFriendlyTrimming,
                                onCheckedChange = onCacheFriendlyTrimmingChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("compact_prompt", focusKey) {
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
                    }
                }
            }

            item(key = "web_search_group") {
                HighlightableSettingBox("web_search_config", focusKey) {
                    SettingsGroup(title = "联网搜索与深度研究（含远程研究 MCP）") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "检索后端（Google 检索 / 远程研究 MCP / 百科 / 自建）",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WebSearchEngine.entries.forEach { eng ->
                                        FilterChip(
                                            selected = webSearchEngine == eng,
                                            onClick = {
                                                haptics.tick()
                                                onWebSearchEngineChange(eng)
                                                searchTestResult = null
                                            },
                                            label = { Text(eng.label) }
                                        )
                                    }
                                }
                                Text(
                                    text = webSearchEngine.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (webSearchEngine == WebSearchEngine.REMOTE_MCP) {
                                    OutlinedTextField(
                                        value = remoteMcpUrl,
                                        onValueChange = onRemoteMcpUrlChange,
                                        label = { Text("远程 Streamable HTTP MCP 端点 URL") },
                                        placeholder = { Text("https://mcp.exa.ai/mcp") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = remoteMcpAuthHeader,
                                        onValueChange = onRemoteMcpAuthHeaderChange,
                                        label = { Text("Authorization / Bearer Token（公共端点可留空）") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (onTestRemoteMcp != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            FilledTonalButton(
                                                enabled = !testingMcp && remoteMcpUrl.isNotBlank(),
                                                onClick = {
                                                    haptics.tick()
                                                    testingMcp = true
                                                    mcpTestResult = null
                                                    scope.launch {
                                                        val res = onTestRemoteMcp(remoteMcpUrl, remoteMcpAuthHeader)
                                                        testingMcp = false
                                                        res.onSuccess { (serverName, tools) ->
                                                            discoveredMcpTools = tools
                                                            mcpTestResult = "已连接「$serverName」，发现 ${tools.size} 个只读工具"
                                                        }.onFailure { err ->
                                                            mcpTestResult = "连接失败：${err.message ?: "未知错误"}"
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text(if (testingMcp) "握手中…" else "测试 MCP 并拉取工具")
                                            }
                                            mcpTestResult?.let { msg ->
                                                Text(
                                                    text = msg,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (msg.startsWith("已连接")) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                    if (discoveredMcpTools.isNotEmpty()) {
                                        Text(
                                            text = "指定优先调用的工具（不选则自动匹配 search 类工具）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FilterChip(
                                                selected = remoteMcpToolName.isBlank(),
                                                onClick = {
                                                    haptics.tick()
                                                    onRemoteMcpToolNameChange("")
                                                },
                                                label = { Text("自动匹配") }
                                            )
                                            discoveredMcpTools.forEach { t ->
                                                FilterChip(
                                                    selected = remoteMcpToolName == t.name,
                                                    onClick = {
                                                        haptics.tick()
                                                        onRemoteMcpToolNameChange(t.name)
                                                    },
                                                    label = { Text(t.name) }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    if (webSearchEngine == WebSearchEngine.GOOGLE_GROUNDING) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (hasGoogleStudioProvider || webSearchApiKey.isNotBlank())
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = when {
                                                    webSearchApiKey.isNotBlank() -> "将使用下方单独填写的 Google API Key 执行 Grounding 检索"
                                                    hasGoogleStudioProvider -> "已自动复用你配置的 Google AI Studio 密钥（无需重复填写）"
                                                    else -> "未检测到已配置的 Google AI Studio 服务商，请在服务商页填写密钥或在下方填入临时 Key"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hasGoogleStudioProvider || webSearchApiKey.isNotBlank())
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = webSearchBaseUrl,
                                        onValueChange = onWebSearchBaseUrlChange,
                                        label = {
                                            Text(
                                                when (webSearchEngine) {
                                                    WebSearchEngine.SEARXNG -> "SearXNG 实例地址（必填）"
                                                    WebSearchEngine.GOOGLE_GROUNDING -> "自定义反代 / 端点（留空自动复用 Google 服务商地址）"
                                                    else -> "自定义端点（留空用默认）"
                                                }
                                            )
                                        },
                                        placeholder = { Text(webSearchEngine.defaultBaseUrl) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (webSearchEngine.requiresApiKey || webSearchEngine == WebSearchEngine.GOOGLE_GROUNDING) {
                                        OutlinedTextField(
                                            value = webSearchApiKey,
                                            onValueChange = onWebSearchApiKeyChange,
                                            label = {
                                                Text(
                                                    if (webSearchEngine == WebSearchEngine.GOOGLE_GROUNDING)
                                                        "独立 Google API Key（留空自动复用 Google AI Studio）"
                                                    else "${webSearchEngine.label} API Key"
                                                )
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (webSearchEngine == WebSearchEngine.GOOGLE_CSE) {
                                        OutlinedTextField(
                                            value = webSearchGoogleCx,
                                            onValueChange = onWebSearchGoogleCxChange,
                                            label = { Text("Google 搜索引擎 ID (cx，必填)") },
                                            placeholder = { Text("例如 0123456789abcdef0") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "单次检索条数",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    listOf(3, 5, 8, 10).forEach { n ->
                                        FilterChip(
                                            selected = webSearchMaxResults == n,
                                            onClick = {
                                                haptics.tick()
                                                onWebSearchMaxResultsChange(n)
                                            },
                                            label = { Text("$n") }
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "深度研究最大轮数",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    listOf(2, 3, 4, 5).forEach { r ->
                                        FilterChip(
                                            selected = researchMaxRounds == r,
                                            onClick = {
                                                haptics.tick()
                                                onResearchMaxRoundsChange(r)
                                            },
                                            label = { Text("${r} 轮") }
                                        )
                                    }
                                }
                                if (onTestWebSearch != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FilledTonalButton(
                                            enabled = !testingSearch,
                                            onClick = {
                                                haptics.tick()
                                                testingSearch = true
                                                searchTestResult = null
                                                val cfg = WebSearchConfig(
                                                    engine = webSearchEngine,
                                                    baseUrl = webSearchBaseUrl,
                                                    apiKey = webSearchApiKey,
                                                    maxResults = webSearchMaxResults,
                                                    rewriteQueryWithAux = webSearchRewriteQuery,
                                                    googleCx = webSearchGoogleCx,
                                                    mcpUrl = remoteMcpUrl,
                                                    mcpAuthHeader = remoteMcpAuthHeader,
                                                    mcpToolName = remoteMcpToolName
                                                )
                                                scope.launch {
                                                    val res = onTestWebSearch(cfg, "Kotlin Coroutines")
                                                    testingSearch = false
                                                    searchTestResult = res.fold(
                                                        onSuccess = { list -> "连通成功，返回 ${list.size} 条结果" },
                                                        onFailure = { err -> "测试失败：${err.message ?: "未知错误"}" }
                                                    )
                                                }
                                            }
                                        ) {
                                            Text(if (testingSearch) "测试中…" else "测试检索")
                                        }
                                        searchTestResult?.let { msg ->
                                            Text(
                                                text = msg,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (msg.startsWith("连通成功")) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.error,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_description,
                                title = "深度研究时读取网页正文",
                                subtitle = "纯本地轻量 HTML 提取高相关页面正文（不绕过反爬，失败自动回退摘要）",
                                checked = researchFetchPages,
                                onCheckedChange = onResearchFetchPagesChange
                            )
                        }
                        item {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_bolt,
                                title = "研究规划与补搜优先用辅助模型",
                                subtitle = "拆解搜索词与评估资料缺口走廉价快速模型，最终报告仍由主模型流式撰写",
                                checked = researchUseAuxPlanner,
                                onCheckedChange = onResearchUseAuxPlannerChange
                            )
                        }
                        item {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_auto_awesome,
                                title = "单次搜索时用辅助模型改写词条",
                                subtitle = "若已配置辅助快速模型，先结合上下文提炼精准关键词再搜索",
                                checked = webSearchRewriteQuery,
                                onCheckedChange = onWebSearchRewriteQueryChange
                            )
                        }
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
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTokenLimitDialog = false }) { Text("取消") }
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
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onCompactPromptChange(draft)
                        showCompactPromptDialog = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCompactPromptDialog = false }) { Text("取消") }
            }
        )
    }
}

// =============================================================================
// 5. 信息与调试显示
// =============================================================================
@Composable
fun DisplayDebugSettingsScreen(
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    focusKey: String?,
    onShowUsageBarChange: (Boolean) -> Unit,
    onShowDetailedMetricsChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    SettingsSubScaffold(
        title = "信息与调试显示",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "metrics_group") {
                SettingsGroup(title = "消息底栏指标") {
                    item {
                        HighlightableSettingBox("usage_bar", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_data_usage,
                                title = "显示用量与缓存栏",
                                subtitle = "默认仅展示精简的上传 ↑ / 缓存 / 下载 ↓ Token 数",
                                checked = showUsageBar,
                                onCheckedChange = onShowUsageBarChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("detailed_metrics", focusKey) {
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
            }
        }
    }
}

// =============================================================================
// 6. 数据与搜索索引
// =============================================================================
@Composable
fun DataIndexSettingsScreen(
    searchIndexState: SearchIndexState,
    maintenanceState: dev.onlychat.app.data.db.MaintenanceState = dev.onlychat.app.data.db.MaintenanceState.Idle,
    activeUiFontId: String,
    activeCodeFontId: String,
    focusKey: String?,
    onRebuildSearchIndex: (onComplete: (Result<Int>) -> Unit) -> Unit,
    onRunVacuumMaintenance: (onComplete: (Result<Boolean>) -> Unit) -> Unit = {},
    onOpenImport: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as OnlyChatApplication }
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val transferState by app.transferCoordinator.state.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportForm by remember { mutableStateOf<OcbExportFormState?>(null) }

    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingRestoreName by remember { mutableStateOf("") }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    var passphraseError by remember { mutableStateOf<String?>(null) }
    var stagedBackup by remember { mutableStateOf<OcbStagedBackup?>(null) }
    var scanResult by remember { mutableStateOf<OcbScanResult?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val form = pendingExportForm ?: return@rememberLauncherForActivityResult
        pendingExportForm = null
        if (uri == null) return@rememberLauncherForActivityResult
        val passChars = if (form.encrypted) form.passphrase.toCharArray() else null
        val started = app.transferCoordinator.startForegroundTask(
            taskId = "ocb_export_${System.currentTimeMillis()}",
            title = if (form.encrypted) "正在导出加密备份" else "正在导出备份",
            initialMessage = "准备写入 OCB v2 备份…"
        ) { onProgress ->
            try {
                val manifest = context.contentResolver.openOutputStream(uri)?.use { out ->
                    OcbBackupExporter.exportDatabase(
                        database = app.database,
                        output = out,
                        options = OcbExportOptions(
                            includeSecrets = form.includeSecrets,
                            includeWireTraces = form.includeWireTraces,
                            includeAttachments = form.includeAttachments,
                            includeAvatars = form.includeAvatars,
                            encrypted = form.encrypted,
                            passphrase = passChars,
                            appVersion = BuildConfig.VERSION_NAME,
                            prefs = app.uiPrefs.snapshotOcbPrefs()
                        ),
                        onProgress = { p -> onProgress(TransferProgressUpdate(p.phase, p.current, p.total)) }
                    )
                } ?: error("无法打开目标文件进行写入")
                "已导出 ${manifest.counts.conversations} 个对话、${manifest.counts.messageNodes} 个消息节点"
            } finally {
                passChars?.fill('\u0000')
            }
        }
        if (!started) {
            scope.launch { snackbarHostState.showSnackbar("当前已有数据传输任务正在运行") }
        }
    }

    fun stageAndPreview(uri: android.net.Uri, passphrase: String?) {
        val passChars = passphrase?.toCharArray()
        app.transferCoordinator.startForegroundTask(
            taskId = "ocb_verify_${System.currentTimeMillis()}",
            title = "正在校验备份",
            initialMessage = "流式解包并校验 SHA-256…"
        ) { onProgress ->
            try {
                val stagingRoot = File(context.cacheDir, "ocb_staging").apply { mkdirs() }
                val staged = context.contentResolver.openInputStream(uri)?.use { input ->
                    OcbBackupImporter.stageAndVerify(
                        input = input,
                        stagingRoot = stagingRoot,
                        passphrase = passChars,
                        onProgress = { p -> onProgress(TransferProgressUpdate(p.phase, p.current, p.total)) }
                    )
                } ?: error("无法读取所选备份文件")
                val scan = OcbBackupImporter.dryRunScan(app.database, staged)
                stagedBackup?.cleanup()
                stagedBackup = staged
                scanResult = scan
                showPassphraseDialog = false
                passphraseError = null
                "校验通过：${scan.manifest.counts.conversations} 个对话"
            } catch (e: OcbCryptoException) {
                if (passphrase != null) {
                    passphraseError = e.message ?: "口令错误或文件已损坏"
                    showPassphraseDialog = true
                }
                throw e
            } finally {
                passChars?.fill('\u0000')
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pendingRestoreUri = uri
        pendingRestoreName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        passphraseError = null
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val isEnc = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    OcbBackupImporter.isEncryptedStream(input).first
                } ?: false
            }.getOrDefault(false)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (isEnc) {
                    showPassphraseDialog = true
                } else {
                    stageAndPreview(uri, null)
                }
            }
        }
    }

    if (showExportDialog) {
        OcbExportDialog(
            onDismiss = { showExportDialog = false },
            onConfirm = { form ->
                showExportDialog = false
                pendingExportForm = form
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
                    .format(java.util.Date())
                val ext = if (form.encrypted) "onlychat.ocbe" else "onlychat.zip"
                exportLauncher.launch("onlychat-backup-$stamp.$ext")
            }
        )
    }

    val restoreUriForPass = pendingRestoreUri
    if (showPassphraseDialog && restoreUriForPass != null) {
        OcbPassphraseDialog(
            fileName = pendingRestoreName.ifBlank { "加密备份" },
            errorMessage = passphraseError,
            onDismiss = {
                showPassphraseDialog = false
                passphraseError = null
            },
            onConfirm = { pass ->
                showPassphraseDialog = false
                stageAndPreview(restoreUriForPass, pass)
            }
        )
    }

    val currentScan = scanResult
    val currentStaged = stagedBackup
    if (currentScan != null && currentStaged != null) {
        OcbRestorePreviewDialog(
            scan = currentScan,
            onDismiss = {
                currentStaged.cleanup()
                stagedBackup = null
                scanResult = null
            },
            onConfirm = { strategy, restorePrefs ->
                val toCommit = currentStaged
                stagedBackup = null
                scanResult = null
                app.transferCoordinator.startForegroundTask(
                    taskId = "ocb_commit_${System.currentTimeMillis()}",
                    title = "正在恢复 OCB v2 备份",
                    initialMessage = "准备单事务原子写入…"
                ) { onProgress ->
                    val summary = OcbBackupImporter.commitImport(
                        database = app.database,
                        staged = toCommit,
                        strategy = strategy,
                        filesDir = context.filesDir,
                        onProgress = { p -> onProgress(TransferProgressUpdate(p.phase, p.current, p.total)) },
                        cleanupStaging = false
                    )
                    if (restorePrefs) {
                        OcbBackupImporter.readPrefs(toCommit)?.let { app.uiPrefs.applyOcbPrefs(it) }
                    }
                    toCommit.cleanup()
                    app.uiPrefs.setFtsIndexVersion(0)
                    onRebuildSearchIndex {}
                    "已恢复 ${summary.conversationsImported} 个对话、${summary.nodesImported} 个节点（跳过 ${summary.conversationsSkipped}）"
                }
            }
        )
    }

    var fontBytes by remember { mutableStateOf(0L) }
    var attachmentBytes by remember { mutableStateOf(0L) }

    fun refreshCacheSizes() {
        fontBytes = FontManager.totalFontsCacheBytes(context)
        val attachDir = File(context.filesDir, "attachments")
        attachmentBytes = if (attachDir.exists()) attachDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
    }

    LaunchedEffect(Unit) { refreshCacheSizes() }

    SettingsSubScaffold(
        title = "数据与搜索索引",
        onBack = onBack,
        snackbarHostState = snackbarHostState
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val activeTransfer = transferState
            if (activeTransfer !is TransferTaskState.Idle) {
                item(key = "transfer_status") {
                    SettingsGroup(title = "传输任务状态") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when (activeTransfer) {
                                    is TransferTaskState.Running -> {
                                        Text(activeTransfer.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = activeTransfer.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (activeTransfer.total > 0) {
                                            LinearProgressIndicator(
                                                progress = { (activeTransfer.current.toFloat() / activeTransfer.total.toFloat()).coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth().height(4.dp)
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
                                        }
                                        OutlinedButton(
                                            onClick = { app.transferCoordinator.cancelActiveTask() },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("取消任务")
                                        }
                                    }
                                    is TransferTaskState.Completed -> {
                                        Text(activeTransfer.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(activeTransfer.summary, style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { app.transferCoordinator.clearFinishedState() }) { Text("知道了") }
                                    }
                                    is TransferTaskState.Failed -> {
                                        Text("${activeTransfer.title}失败", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                                        Text(activeTransfer.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                        TextButton(onClick = { app.transferCoordinator.clearFinishedState() }) { Text("关闭") }
                                    }
                                    is TransferTaskState.Cancelled -> {
                                        Text("${activeTransfer.title}已取消", style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { app.transferCoordinator.clearFinishedState() }) { Text("关闭") }
                                    }
                                    TransferTaskState.Idle -> Unit
                                }
                            }
                        }
                    }
                }
            }

            item(key = "import_group") {
                SettingsGroup(title = "备份与导入") {
                    item {
                        HighlightableSettingBox("ocb_export", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_upload_file,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "导出 OnlyChat 备份（OCB v2）",
                                subtitle = "流式导出 .onlychat.ocbe 加密（Argon2id + AES-256-GCM）或 .onlychat.zip",
                                onClick = {
                                    haptics.tick()
                                    showExportDialog = true
                                }
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("ocb_restore", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_cloud_download,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "恢复 OnlyChat 备份",
                                subtitle = "校验 SHA-256 并单事务原子恢复 .onlychat.ocbe / .onlychat.zip",
                                onClick = {
                                    haptics.tick()
                                    restoreLauncher.launch(arrayOf("*/*"))
                                }
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("import_history", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_history,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "导入历史记录",
                                subtitle = "流式导入 Cherry Studio（.zip / .json）与 RikkaHub（.zip / .db）",
                                onClick = {
                                    haptics.tick()
                                    onOpenImport()
                                }
                            )
                        }
                    }
                }
            }

            item(key = "fts_group") {
                SettingsGroup(title = "原生 SQLite FTS5 检索引擎") {
                    item {
                        HighlightableSettingBox("fts_index", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_search),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "FTS5 索引状态",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        val statusText = when {
                                            searchIndexState.isIndexing ->
                                                "正在构建索引：${searchIndexState.indexedCount} / ${searchIndexState.totalCount}"
                                            searchIndexState.lastError != null ->
                                                "索引异常：${searchIndexState.lastError}"
                                            else ->
                                                "已索引 ${searchIndexState.indexedCount} 条记录 · 支持短语防伪命中与 2-gram 模糊兜底"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (searchIndexState.isIndexing) {
                                    val progress = if (searchIndexState.totalCount > 0) {
                                        (searchIndexState.indexedCount.toFloat() / searchIndexState.totalCount.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().height(4.dp)
                                    )
                                }
                                FilledTonalButton(
                                    enabled = !searchIndexState.isIndexing,
                                    onClick = {
                                        haptics.tick()
                                        onRebuildSearchIndex { res ->
                                            scope.launch {
                                                res.onSuccess { count ->
                                                    haptics.confirm()
                                                    snackbarHostState.showSnackbar("FTS5 索引重建完成（共 $count 条）")
                                                }.onFailure { err ->
                                                    haptics.reject()
                                                    snackbarHostState.showSnackbar("索引重建失败：${err.message}")
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (searchIndexState.isIndexing) "正在重建索引…" else "一键重建搜索索引")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "cache_group") {
                SettingsGroup(title = "存储与缓存") {
                    item {
                        HighlightableSettingBox("cache_manage", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("已下载字体缓存", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = formatBytes(fontBytes),
                                        style = MaterialTheme.typography.bodyMedium.withTabularNumerals(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("本地附件缓存", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = formatBytes(attachmentBytes),
                                        style = MaterialTheme.typography.bodyMedium.withTabularNumerals(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.tick()
                                        FontManager.clearUnusedFontCache(context, setOf(activeUiFontId, activeCodeFontId))
                                        refreshCacheSizes()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("已清理未使用的字体文件")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("清理未使用的字体缓存")
                                }
                            }
                        }
                    }
                    item {
                        HighlightableSettingBox("db_vacuum", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "数据库空闲页物理擦除 (VACUUM)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                val desc = when (maintenanceState) {
                                    is dev.onlychat.app.data.db.MaintenanceState.NeedsFreeSpace ->
                                        "可用空间不足：需要约 ${formatBytes(maintenanceState.requiredBytes)}，当前可用 ${formatBytes(maintenanceState.availableBytes)}"
                                    is dev.onlychat.app.data.db.MaintenanceState.Running ->
                                        maintenanceState.message
                                    is dev.onlychat.app.data.db.MaintenanceState.Failed ->
                                        "上次整理失败：${maintenanceState.message}"
                                    dev.onlychat.app.data.db.MaintenanceState.Idle ->
                                        "执行 wal_checkpoint(TRUNCATE) + VACUUM，物理擦除旧版请求日志残留并回收碎片空间"
                                }
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (maintenanceState is dev.onlychat.app.data.db.MaintenanceState.NeedsFreeSpace ||
                                        maintenanceState is dev.onlychat.app.data.db.MaintenanceState.Failed
                                    ) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    enabled = maintenanceState !is dev.onlychat.app.data.db.MaintenanceState.Running,
                                    onClick = {
                                        haptics.tick()
                                        onRunVacuumMaintenance { res ->
                                            scope.launch {
                                                res.onSuccess { ran ->
                                                    if (ran) {
                                                        haptics.confirm()
                                                        snackbarHostState.showSnackbar("数据库清理与残留页擦除完成")
                                                    } else {
                                                        snackbarHostState.showSnackbar("当前已有维护任务在运行")
                                                    }
                                                }.onFailure { err ->
                                                    haptics.reject()
                                                    snackbarHostState.showSnackbar(err.message ?: "数据库整理失败")
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (maintenanceState is dev.onlychat.app.data.db.MaintenanceState.Running)
                                            "正在整理数据库…" else "清理数据库残留页 (VACUUM)"
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.1f MB", mb)
}

// =============================================================================
// 7. 关于与许可 (QuietFlow-family layout + OnlyChat FOSS tech stack)
// =============================================================================
@Composable
fun AboutSettingsScreen(
    focusKey: String?,
    onBack: () -> Unit
) {
    AboutLicenseScreen(
        focusKey = focusKey,
        onBack = onBack
    )
}

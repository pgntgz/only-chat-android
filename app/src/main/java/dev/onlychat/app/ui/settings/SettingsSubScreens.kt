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
import androidx.compose.material3.LinearWavyProgressIndicator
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
import dev.onlychat.app.data.prefs.HomeShortcutId
import dev.onlychat.app.data.prefs.HomeShortcutLayout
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
import dev.onlychat.app.ui.theme.ExpressiveSeedCatalog
import dev.onlychat.app.ui.theme.M3EColorEngine
import dev.onlychat.app.ui.theme.M3EPaletteStyle
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.SettingsCategoryIcon
import dev.onlychat.app.ui.theme.SettingsIconStyle
import dev.onlychat.app.ui.theme.UiContrastLevel
import dev.onlychat.app.ui.theme.UiShapeStyle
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
// 3. 主题与色彩
// =============================================================================
@Composable
fun AppearanceSettingsScreen(
    themeMode: ThemeMode,
    colorPreset: AppColorPreset,
    pureBlack: Boolean,
    paletteStyle: M3EPaletteStyle = M3EPaletteStyle.EXPRESSIVE,
    contrastLevel: UiContrastLevel = UiContrastLevel.STANDARD,
    customSeedArgb: Long = 0L,
    defaultAvatarShape: M3EShapePreset = M3EShapePreset.COOKIE_9,
    assistantDynamicColor: Boolean = false,
    chatBackgroundStyle: ChatBackgroundStyle,
    chatBackgroundImagePath: String,
    chatBackgroundDim: Float,
    chatBackgroundBlur: Float,
    focusKey: String?,
    onThemeModeChange: (ThemeMode) -> Unit,
    onColorPresetChange: (AppColorPreset) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onPaletteStyleChange: (M3EPaletteStyle) -> Unit = {},
    onContrastLevelChange: (UiContrastLevel) -> Unit = {},
    onCustomSeedArgbChange: (Long) -> Unit = {},
    onAssistantDynamicColorChange: (Boolean) -> Unit = {},
    onChatBackgroundStyleChange: (ChatBackgroundStyle) -> Unit,
    onChatBackgroundImageChange: (String) -> Unit,
    onChatBackgroundDimChange: (Float) -> Unit,
    onChatBackgroundBlurChange: (Float) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isDark = resolveDarkTheme(themeMode)
    val listState = rememberLazyListState()

    var showCustomHexDialog by remember { mutableStateOf(false) }
    var customHexInput by remember(customSeedArgb) {
        mutableStateOf(
            if (customSeedArgb != 0L) String.format("#%06X", (customSeedArgb and 0xFFFFFFL)) else "#635BFF"
        )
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

    LaunchedEffect(focusKey) {
        val targetIdx = when (focusKey) {
            "theme_mode", "color_preset", "pure_black" -> 0
            "chat_bg" -> 1
            else -> -1
        }
        if (targetIdx >= 0) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    SettingsSubScaffold(
        title = "主题与色彩",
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
            // Theme & Color Engine
            item(key = "theme_section") {
                SettingsGroup(title = "主题与色彩") {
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
                            val currentThemePrimary = MaterialTheme.colorScheme.primary
                            val activePreviewSeed = remember(customSeedArgb, colorPreset, currentThemePrimary) {
                                when {
                                    customSeedArgb != 0L -> Color(customSeedArgb)
                                    colorPreset == AppColorPreset.DYNAMIC -> currentThemePrimary
                                    else -> ExpressiveSeedCatalog.seedForPreset(colorPreset)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Live Mini Chat & Color Hierarchy Preview
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(M3EShapePreset.SOFT_BURST.toComposeShape())
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(M3EShapePreset.CLOVER_4.toComposeShape())
                                                    .background(MaterialTheme.colorScheme.secondary)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(M3EShapePreset.COOKIE_9.toComposeShape())
                                                    .background(MaterialTheme.colorScheme.tertiary)
                                            )
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                text = "${paletteStyle.label} · ${contrastLevel.label}对比",
                                                style = MaterialTheme.typography.labelSmallEmphasized,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "晚上吃什么好？",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(defaultAvatarShape.toComposeShape())
                                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "助",
                                                    style = MaterialTheme.typography.labelSmallEmphasized,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = "煮碗面吧，顺便清一下冰箱。",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Seed Color Picker (Dynamic Wallpaper + 12 Swatches + Custom Hex)
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "种子色",
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showCustomHexDialog = true }) {
                                        Text("自定义 Hex")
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
                                    if (dynamicSupported) {
                                        val isDynamicSelected = customSeedArgb == 0L && colorPreset == AppColorPreset.DYNAMIC
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                onCustomSeedArgbChange(0L)
                                                onColorPresetChange(AppColorPreset.DYNAMIC)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isDynamicSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(
                                                if (isDynamicSelected) 1.5.dp else 0.5.dp,
                                                if (isDynamicSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.width(74.dp).padding(vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(M3EShapePreset.SOFT_BURST.toComposeShape())
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(if (isDynamicSelected) R.drawable.ic_check else R.drawable.ic_auto_awesome),
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "动态壁纸",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isDynamicSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    ExpressiveSeedCatalog.SWATCHES.forEach { swatch ->
                                        val selected = customSeedArgb == swatch.argb
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                onCustomSeedArgbChange(swatch.argb)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest
                                            else MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(
                                                if (selected) 1.5.dp else 0.5.dp,
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.width(68.dp).padding(vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(M3EShapePreset.COOKIE_9.toComposeShape())
                                                        .background(swatch.color),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_check),
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = swatch.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // 8 Palette Styles
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("配色风格", style = MaterialTheme.typography.titleSmallEmphasized)
                                    Text(
                                        text = paletteStyle.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    M3EPaletteStyle.entries.forEach { style ->
                                        val selected = paletteStyle == style
                                        val previewScheme = remember(activePreviewSeed, isDark, style, contrastLevel) {
                                            M3EColorEngine.buildColorScheme(
                                                seedColor = activePreviewSeed,
                                                isDark = isDark,
                                                style = style,
                                                contrast = contrastLevel,
                                                pureBlack = false
                                            )
                                        }
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                onPaletteStyleChange(style)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(
                                                if (selected) 1.5.dp else 0.5.dp,
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(22.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(previewScheme.surfaceContainerHigh)
                                                        .padding(3.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Box(Modifier.weight(1.4f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(previewScheme.primary))
                                                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(previewScheme.secondary))
                                                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(previewScheme.tertiary))
                                                }
                                                Text(
                                                    text = style.label,
                                                    style = if (selected) MaterialTheme.typography.labelMediumEmphasized
                                                    else MaterialTheme.typography.labelMedium,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // Contrast Level
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("对比度", style = MaterialTheme.typography.titleSmallEmphasized)
                                    SegmentedChoice(
                                        options = UiContrastLevel.entries.map { it to it.label },
                                        selected = contrastLevel,
                                        onSelect = onContrastLevelChange
                                    )
                                }

                                SwitchItem(
                                    leadingIconRes = R.drawable.ic_person,
                                    title = "角色主题色",
                                    subtitle = "聊天时按当前角色头像取色",
                                    checked = assistantDynamicColor,
                                    onCheckedChange = onAssistantDynamicColorChange
                                )
                            }
                        }
                    }
                    item {
                        HighlightableSettingBox("pure_black", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_contrast,
                                title = "纯黑深色界面",
                                subtitle = "深色模式下使用纯黑底色",
                                checked = pureBlack,
                                onCheckedChange = onPureBlackChange
                            )
                        }
                    }
                }
            }

            item(key = "chat_bg_section") {
                SettingsGroup(title = "聊天背景") {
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
                                        Text("背景样式", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            text = chatBackgroundStyle.label,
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
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showCustomHexDialog) {
        val parsedColor = remember(customHexInput) {
            val clean = customHexInput.trim().removePrefix("#")
            if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                runCatching { 0xFF000000L or clean.toLong(16) }.getOrNull()
            } else null
        }
        AlertDialog(
            onDismissRequest = { showCustomHexDialog = false },
            title = { Text("自定义种子色 (Hex)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(M3EShapePreset.COOKIE_9.toComposeShape())
                                .background(parsedColor?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                        OutlinedTextField(
                            value = customHexInput,
                            onValueChange = { customHexInput = it },
                            label = { Text("例如 #635BFF") },
                            singleLine = true,
                            isError = parsedColor == null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "输入任意 6 位十六进制颜色，将结合你选择的 M3E 算法自动生成完整 48 角色配色。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = parsedColor != null,
                    onClick = {
                        parsedColor?.let {
                            haptics.confirm()
                            onCustomSeedArgbChange(it)
                        }
                        showCustomHexDialog = false
                    }
                ) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomHexDialog = false }) { Text("取消") }
            }
        )
    }
}

// =============================================================================
// 3b. 形状、图标与排版（crDroid 设置图标自定义 + M3E 形状动效 + 双轨字体工作台）
// =============================================================================
@Composable
fun StyleTypographySettingsScreen(
    settingsIconStyle: SettingsIconStyle,
    settingsUnifiedShape: M3EShapePreset,
    homeShortcuts: List<HomeShortcutId> = listOf(
        HomeShortcutId.PROVIDERS,
        HomeShortcutId.ASSISTANTS,
        HomeShortcutId.STATS,
        HomeShortcutId.SETTINGS
    ),
    homeShortcutLayout: HomeShortcutLayout = HomeShortcutLayout.ROW_4,
    homeShortcutShapeMap: Map<HomeShortcutId, M3EShapePreset> = emptyMap(),
    defaultAvatarShape: M3EShapePreset,
    uiShapeStyle: UiShapeStyle,
    expressiveMotion: Boolean,
    hapticsEnabled: Boolean,
    uiFontId: String,
    uiFontLabel: String,
    codeFontId: String,
    codeFontLabel: String,
    fontScale: Float,
    panguSpacingEnabled: Boolean,
    punctuationCompressionEnabled: Boolean,
    codeLigaturesEnabled: Boolean,
    focusKey: String?,
    onSettingsIconStyleChange: (SettingsIconStyle) -> Unit,
    onSettingsUnifiedShapeChange: (M3EShapePreset) -> Unit,
    onHomeShortcutsChange: (List<HomeShortcutId>) -> Unit = {},
    onHomeShortcutLayoutChange: (HomeShortcutLayout) -> Unit = {},
    onHomeShortcutShapeChange: (HomeShortcutId, M3EShapePreset) -> Unit = { _, _ -> },
    onDefaultAvatarShapeChange: (M3EShapePreset) -> Unit,
    onUiShapeStyleChange: (UiShapeStyle) -> Unit,
    onExpressiveMotionChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onUiFontChange: (id: String, label: String) -> Unit,
    onCodeFontChange: (id: String, label: String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onPanguSpacingChange: (Boolean) -> Unit,
    onPunctuationCompressionChange: (Boolean) -> Unit,
    onCodeLigaturesChange: (Boolean) -> Unit,
    onOpenFontOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var showFontStudioTrack by remember { mutableStateOf<Int?>(null) }
    var showHomeShortcutsEditor by remember { mutableStateOf(false) }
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

    LaunchedEffect(focusKey) {
        val targetIdx = when (focusKey) {
            "settings_icon_style", "home_shortcuts" -> 0
            "m3e_shapes_motion", "haptics" -> 1
            "fonts", "font_onboarding", "font_scale", "pangu_spacing", "punct_compression", "code_ligatures" -> 2
            else -> -1
        }
        if (targetIdx >= 0) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    SettingsSubScaffold(
        title = "形状、图标与排版",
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
            // 1. Settings Icon Style + Home Shortcuts Editor
            item(key = "settings_icon_style_section") {
                SettingsGroup(title = "图标与首页入口") {
                    item {
                        HighlightableSettingBox("home_shortcuts", focusKey) {
                            SettingsNavRow(
                                iconRes = R.drawable.ic_home,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "首页快捷入口",
                                subtitle = "已选 ${homeShortcuts.size} 项 · ${homeShortcutLayout.label}",
                                onClick = {
                                    haptics.tick()
                                    showHomeShortcutsEditor = true
                                }
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("settings_icon_style", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Live preview strip of 4 sample icons
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            Triple(R.drawable.ic_dns, M3EShapePreset.CLOVER_4, MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer),
                                            Triple(R.drawable.ic_person, M3EShapePreset.COOKIE_9, MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer),
                                            Triple(R.drawable.ic_palette, M3EShapePreset.SOFT_BURST, MaterialTheme.colorScheme.primaryFixed to MaterialTheme.colorScheme.onPrimaryFixed),
                                            Triple(R.drawable.ic_data_usage, M3EShapePreset.ARCH, MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer)
                                        ).forEach { (iconRes, variedShape, colors) ->
                                            SettingsCategoryIcon(
                                                iconRes = iconRes,
                                                variedShape = variedShape,
                                                unifiedShape = settingsUnifiedShape,
                                                iconStyle = settingsIconStyle,
                                                variedContainerColor = colors.first,
                                                variedContentColor = colors.second,
                                                size = 42.dp,
                                                iconSize = 21.dp
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "设置图标风格",
                                        style = MaterialTheme.typography.titleSmallEmphasized
                                    )
                                    Text(
                                        text = settingsIconStyle.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SettingsIconStyle.entries.forEach { style ->
                                        val selected = settingsIconStyle == style
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                haptics.tick()
                                                onSettingsIconStyleChange(style)
                                            },
                                            label = { Text(style.label) }
                                        )
                                    }
                                }

                                val usesUnifiedShape = settingsIconStyle == SettingsIconStyle.UNIFIED_TONAL ||
                                    settingsIconStyle == SettingsIconStyle.COLORFUL_UNIFIED ||
                                    settingsIconStyle == SettingsIconStyle.OUTLINED_FRAME

                                AnimatedVisibility(
                                    visible = usesUnifiedShape,
                                    enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                                    exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "统一图标形状（${settingsUnifiedShape.label}）",
                                            style = MaterialTheme.typography.labelMediumEmphasized,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(
                                                M3EShapePreset.CIRCLE,
                                                M3EShapePreset.SQUARE,
                                                M3EShapePreset.CLOVER_4,
                                                M3EShapePreset.COOKIE_9,
                                                M3EShapePreset.SOFT_BURST,
                                                M3EShapePreset.ARCH,
                                                M3EShapePreset.SLANTED,
                                                M3EShapePreset.GEM,
                                                M3EShapePreset.PILL
                                            ).forEach { preset ->
                                                val selected = settingsUnifiedShape == preset
                                                Surface(
                                                    onClick = {
                                                        haptics.tick()
                                                        onSettingsUnifiedShapeChange(preset)
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .width(64.dp)
                                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(preset.toComposeShape())
                                                                .background(
                                                                    if (selected) MaterialTheme.colorScheme.primary
                                                                    else MaterialTheme.colorScheme.secondaryContainer
                                                                )
                                                        )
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
                        }
                    }
                }
            }

            // 2. Geometric Shapes, Corner Style, Motion & Haptics
            item(key = "shapes_motion_section") {
                SettingsGroup(title = "头像形状、圆角与动效") {
                    item {
                        HighlightableSettingBox("m3e_shapes_motion", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("默认头像形状", style = MaterialTheme.typography.titleSmallEmphasized)
                                    Text(
                                        text = defaultAvatarShape.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    M3EShapePreset.entries.forEach { preset ->
                                        val selected = defaultAvatarShape == preset
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                onDefaultAvatarShapeChange(preset)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .width(70.dp)
                                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                                    Text(
                                                        text = "角",
                                                        style = MaterialTheme.typography.labelMediumEmphasized,
                                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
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

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("卡片圆角", style = MaterialTheme.typography.titleSmallEmphasized)
                                    SegmentedChoice(
                                        options = UiShapeStyle.entries.map { it to it.label },
                                        selected = uiShapeStyle,
                                        onSelect = onUiShapeStyleChange
                                    )
                                }

                                SwitchItem(
                                    leadingIconRes = R.drawable.ic_auto_awesome,
                                    title = "弹簧动效",
                                    subtitle = null,
                                    checked = expressiveMotion,
                                    onCheckedChange = onExpressiveMotionChange
                                )
                            }
                        }
                    }
                    item {
                        HighlightableSettingBox("haptics", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_vibration,
                                title = "触感反馈",
                                subtitle = null,
                                checked = hapticsEnabled,
                                onCheckedChange = onHapticsChange
                            )
                        }
                    }
                }
            }

            // 3. Consolidated Dual-Track Fonts & Chinese Typography
            item(key = "typography_section") {
                SettingsGroup(title = "字体与排版") {
                    item {
                        HighlightableSettingBox("fonts", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "字体工作台",
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            haptics.tick()
                                            onOpenFontOnboarding()
                                        }
                                    ) {
                                        Text("初次设置引导")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            showFontStudioTrack = 0
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "正文字体",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = uiFontLabel,
                                                style = MaterialTheme.typography.titleSmallEmphasized,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            showFontStudioTrack = 1
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "代码等宽字体",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(
                                                text = codeFontLabel,
                                                style = MaterialTheme.typography.titleSmallEmphasized,
                                                color = MaterialTheme.colorScheme.onSurface,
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
                                title = "盘古之白",
                                subtitle = "中西文间自动留白",
                                checked = panguSpacingEnabled,
                                onCheckedChange = onPanguSpacingChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("punct_compression", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_tune,
                                title = "标点挤压",
                                subtitle = "收紧连续全角标点间距",
                                checked = punctuationCompressionEnabled,
                                onCheckedChange = onPunctuationCompressionChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("code_ligatures", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_code,
                                title = "代码连字",
                                subtitle = "合并代码块中的编程符号",
                                checked = codeLigaturesEnabled,
                                onCheckedChange = onCodeLigaturesChange
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showHomeShortcutsEditor) {
        HomeShortcutsEditorDialog(
            enabledShortcuts = homeShortcuts,
            layout = homeShortcutLayout,
            shapeMap = homeShortcutShapeMap,
            onShortcutsChange = onHomeShortcutsChange,
            onLayoutChange = onHomeShortcutLayoutChange,
            onShapeChange = onHomeShortcutShapeChange,
            onDismiss = { showHomeShortcutsEditor = false }
        )
    }

    showFontStudioTrack?.let { initialTrack ->
        FontStudioDialog(
            initialTrackIndex = initialTrack,
            uiFontId = uiFontId,
            uiFontLabel = uiFontLabel,
            codeFontId = codeFontId,
            codeFontLabel = codeFontLabel,
            downloadingPackId = downloadingPackId,
            downloadProgress = downloadProgress,
            downloadStatus = downloadStatus,
            onSelectUiSystem = {
                onUiFontChange("system", "系统默认")
            },
            onSelectUiPack = { pack ->
                if (FontManager.isPackInstalled(context, pack)) {
                    onUiFontChange(pack.id, pack.displayName)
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
                        }.onFailure { err ->
                            haptics.reject()
                            snackbarHostState.showSnackbar("下载失败：${err.message}")
                        }
                        downloadingPackId = null
                    }
                }
            },
            onImportUiLocal = {
                showFontStudioTrack = null
                uiFontPicker.launch(arrayOf("*/*"))
            },
            onSelectCodeSystem = {
                onCodeFontChange("system_mono", "系统等宽")
            },
            onSelectCodePack = { pack ->
                if (FontManager.isPackInstalled(context, pack)) {
                    onCodeFontChange(pack.id, pack.displayName)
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
                        }.onFailure { err ->
                            haptics.reject()
                            snackbarHostState.showSnackbar("下载失败：${err.message}")
                        }
                        downloadingPackId = null
                    }
                }
            },
            onImportCodeLocal = {
                showFontStudioTrack = null
                codeFontPicker.launch(arrayOf("*/*"))
            },
            onDismiss = { showFontStudioTrack = null }
        )
    }
}

// =============================================================================
// 3c. 联网与深度研究（从对话页独立拆出，修复按钮换行与不对称）
// =============================================================================
@Composable
fun SearchResearchSettingsScreen(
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
    var testingSearch by remember { mutableStateOf(false) }
    var searchTestResult by remember { mutableStateOf<String?>(null) }
    var testingMcp by remember { mutableStateOf(false) }
    var mcpTestResult by remember { mutableStateOf<String?>(null) }
    var discoveredMcpTools by remember { mutableStateOf<List<RemoteMcpTool>>(emptyList()) }

    SettingsSubScaffold(
        title = "联网与深度研究",
        onBack = onBack
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "engine_group") {
                HighlightableSettingBox("web_search_config", focusKey) {
                    SettingsGroup(title = "检索后端与凭据") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "检索后端",
                                    style = MaterialTheme.typography.titleSmallEmphasized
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
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (hasGoogleStudioProvider || webSearchApiKey.isNotBlank())
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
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
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
                                                    WebSearchEngine.GOOGLE_GROUNDING -> "自定义反代 / 端点（留空自动复用）"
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
                                                        "独立 Google API Key（留空自动复用）"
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
                                            Text(if (testingSearch) "测试中…" else "测试检索连通性")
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
                    }
                }
            }

            item(key = "research_behavior_group") {
                SettingsGroup(title = "检索深度与策略") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("单次检索返回条数", style = MaterialTheme.typography.titleSmallEmphasized)
                                SegmentedChoice(
                                    options = listOf(3 to "3 条", 5 to "5 条", 8 to "8 条", 10 to "10 条"),
                                    selected = webSearchMaxResults,
                                    onSelect = onWebSearchMaxResultsChange
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("深度研究最大补搜轮数", style = MaterialTheme.typography.titleSmallEmphasized)
                                SegmentedChoice(
                                    options = listOf(2 to "2 轮", 3 to "3 轮", 4 to "4 轮", 5 to "5 轮"),
                                    selected = researchMaxRounds,
                                    onSelect = onResearchMaxRoundsChange
                                )
                            }
                        }
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_description,
                            title = "深度研究读取网页正文",
                            subtitle = "提取高相关页面正文，失败自动回退摘要",
                            checked = researchFetchPages,
                            onCheckedChange = onResearchFetchPagesChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_bolt,
                            title = "研究规划使用辅助模型",
                            subtitle = "拆解搜索词走辅助模型，正文仍由主模型输出",
                            checked = researchUseAuxPlanner,
                            onCheckedChange = onResearchUseAuxPlannerChange
                        )
                    }
                    item {
                        SwitchItem(
                            leadingIconRes = R.drawable.ic_auto_awesome,
                            title = "搜索前改写关键词",
                            subtitle = "用辅助模型结合上下文提炼搜索词",
                            checked = webSearchRewriteQuery,
                            onCheckedChange = onWebSearchRewriteQueryChange
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// =============================================================================
// 4. 对话、流式与显示（合并消息底栏指标 + 2x3 对称皮肤网格）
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
    showUsageBar: Boolean = true,
    showDetailedMetrics: Boolean = false,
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
    onShowUsageBarChange: (Boolean) -> Unit = {},
    onShowDetailedMetricsChange: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val listState = rememberLazyListState()
    var showCompactPromptDialog by remember { mutableStateOf(false) }
    var showCustomTokenLimitDialog by remember { mutableStateOf(false) }
    var lastActiveSkin by remember {
        mutableStateOf(
            if (streamingIndicatorSkin == StreamingIndicatorSkin.NONE) StreamingIndicatorSkin.M3E_MORPH
            else streamingIndicatorSkin
        )
    }
    if (streamingIndicatorSkin != StreamingIndicatorSkin.NONE) {
        lastActiveSkin = streamingIndicatorSkin
    }

    LaunchedEffect(focusKey) {
        val targetIdx = when (focusKey) {
            "enter_to_send", "auto_title" -> 0
            "auto_scroll", "post_stream_scroll", "streaming_skin", "streaming_anim" -> 1
            "context_turn_limit", "context_token_limit", "cache_friendly_trimming", "compact_prompt" -> 2
            "usage_bar", "detailed_metrics" -> 3
            else -> -1
        }
        if (targetIdx >= 0) {
            delay(50)
            listState.animateScrollToItem(targetIdx)
        }
    }

    SettingsSubScaffold(
        title = "对话、流式与显示",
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
                SettingsGroup(title = "交互") {
                    item {
                        HighlightableSettingBox("enter_to_send", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_keyboard_return,
                                title = "回车直接发送",
                                subtitle = null,
                                checked = enterToSend,
                                onCheckedChange = onEnterToSendChange
                            )
                        }
                    }
                    item {
                        HighlightableSettingBox("auto_title", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_auto_awesome,
                                title = "自动生成标题",
                                subtitle = "首轮对话后自动命名",
                                checked = autoTitleEnabled,
                                onCheckedChange = onAutoTitleEnabledChange
                            )
                        }
                    }
                }
            }

            item(key = "streaming_visuals_group") {
                SettingsGroup(title = "流式与滚动") {
                    item {
                        HighlightableSettingBox("auto_scroll", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_vertical_align_bottom,
                                title = "流式自动跟随",
                                subtitle = "关闭后生成期间不自动滚动",
                                checked = autoScrollStreaming,
                                onCheckedChange = onAutoScrollChange
                            )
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
                    item {
                        HighlightableSettingBox("streaming_skin", focusKey) {
                            val skinEnabled = streamingIndicatorSkin != StreamingIndicatorSkin.NONE
                            val visualSkins = remember {
                                StreamingIndicatorSkin.entries.filter { it != StreamingIndicatorSkin.NONE }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SwitchItem(
                                    leadingIconRes = R.drawable.ic_auto_awesome,
                                    title = "思考与流式指示器",
                                    subtitle = if (skinEnabled) streamingIndicatorSkin.label else "已关闭",
                                    checked = skinEnabled,
                                    onCheckedChange = { enabled ->
                                        onStreamingIndicatorSkinChange(
                                            if (enabled) lastActiveSkin else StreamingIndicatorSkin.NONE
                                        )
                                    }
                                )
                                AnimatedVisibility(
                                    visible = skinEnabled,
                                    enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                                    exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                                ) {
                                    // Symmetrical 2x3 = 6 grid (no orphan half-row!)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        visualSkins.chunked(2).forEach { rowSkins ->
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
                                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                        else MaterialTheme.colorScheme.surfaceContainerLow,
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
                                            }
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
                                title = "缓存友好裁剪",
                                subtitle = "按批次裁剪历史以保护缓存前缀",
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

            item(key = "metrics_display_group") {
                SettingsGroup(title = "消息底栏") {
                    item {
                        HighlightableSettingBox("usage_bar", focusKey) {
                            SwitchItem(
                                leadingIconRes = R.drawable.ic_data_usage,
                                title = "显示用量栏",
                                subtitle = "显示输入、缓存与输出 Token",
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
                                subtitle = "额外显示路由节点与耗时",
                                checked = showDetailedMetrics,
                                enabled = showUsageBar,
                                onCheckedChange = onShowDetailedMetricsChange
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

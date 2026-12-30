package dev.onlychat.app.ui.onboarding

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ProviderPreset
import dev.onlychat.app.data.model.ProviderPresetCatalog
import dev.onlychat.app.data.model.ProviderPresetCategory
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.prefs.AppColorPreset
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontPack
import dev.onlychat.app.data.prefs.FontPackCatalog
import dev.onlychat.app.data.prefs.ThemeMode
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.ExpressiveSeedCatalog
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.SemanticIconMedallion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Clean 4-step first-run onboarding flow:
 * 0. Welcome
 * 1. Neutral full provider selector / Import old history
 * 2. Fonts & Typography (with clear Stallman specimen & Sarasa vs Noto comparison)
 * 3. Theme & Seed Color
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontOnboardingScreen(
    uiFontId: String,
    uiFontLabel: String,
    codeFontId: String,
    canNavigateBack: Boolean,
    providers: List<ProviderEntity> = emptyList(),
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    colorPreset: AppColorPreset = AppColorPreset.DYNAMIC,
    customSeedArgb: Long = 0L,
    onSaveProvider: (ProviderEntity) -> Unit = {},
    onOpenImport: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onColorPresetChange: (AppColorPreset) -> Unit = {},
    onCustomSeedArgbChange: (Long) -> Unit = {},
    onApplyUiFont: (id: String, label: String) -> Unit,
    onApplyCodeFont: (id: String, label: String) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    // Step 1 state: neutral full provider selector (no pre-pushed favorites)
    var showProviderPickerSheet by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf<ProviderPreset?>(null) }
    var draftName by remember { mutableStateOf("") }
    var draftBaseUrl by remember { mutableStateOf("") }
    var draftApiKey by remember { mutableStateOf("") }

    val existingForPreset = remember(providers, selectedPreset) {
        val preset = selectedPreset ?: return@remember null
        providers.firstOrNull {
            it.name.equals(preset.name, ignoreCase = true) ||
                it.baseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true)
        }
    }

    // Step 2 state (Fonts)
    var downloadingGroup by remember { mutableStateOf<String?>(null) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    val vfInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SOURCE_HAN_SANS_SC_VF) }
    val sarasaUiInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SARASA_UI_SC) }
    val sarasaMonoInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SARASA_MONO_SC_CODE) }

    fun downloadAndApplySuite(groupId: String, uiPack: FontPack, codePack: FontPack?) {
        if (downloadingGroup != null) return
        downloadingGroup = groupId
        progressFraction = 0f
        progressText = "连接中…"
        scope.launch {
            val uiRes = if (FontManager.isPackInstalled(context, uiPack)) {
                Result.success(uiPack)
            } else {
                FontManager.downloadPack(context, uiPack) { p ->
                    val span = if (codePack != null && !FontManager.isPackInstalled(context, codePack)) 0.5f else 1f
                    progressFraction = p.fraction * span
                    progressText = p.statusText
                }
            }
            if (uiRes.isFailure) {
                downloadingGroup = null
                haptics.reject()
                snackbarHostState.showSnackbar("下载失败：${uiRes.exceptionOrNull()?.message ?: "请检查网络"}")
                return@launch
            }
            onApplyUiFont(uiPack.id, uiPack.displayName)
            refreshTick++

            if (codePack != null) {
                val codeRes = if (FontManager.isPackInstalled(context, codePack)) {
                    Result.success(codePack)
                } else {
                    FontManager.downloadPack(context, codePack) { p ->
                        progressFraction = 0.5f + p.fraction * 0.5f
                        progressText = p.statusText
                    }
                }
                if (codeRes.isFailure) {
                    downloadingGroup = null
                    haptics.reject()
                    snackbarHostState.showSnackbar("正文字体已应用，代码字体下载失败")
                    return@launch
                }
                onApplyCodeFont(codePack.id, codePack.displayName)
                refreshTick++
            }
            downloadingGroup = null
            haptics.confirm()
            snackbarHostState.showSnackbar("已应用 ${uiPack.displayName}")
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top progress bar & skip/back controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0 || canNavigateBack) {
                        IconButton(
                            enabled = downloadingGroup == null,
                            onClick = {
                                haptics.tick()
                                if (step > 0) step-- else onComplete()
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "返回",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(48.dp))
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(totalSteps) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx <= step) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                            )
                        }
                    }

                    TextButton(
                        enabled = downloadingGroup == null,
                        onClick = {
                            haptics.tick()
                            onComplete()
                        }
                    ) {
                        Text(if (step == totalSteps - 1) "完成" else "跳过")
                    }
                }

                // Step content
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(Motion.spatialFast()) { if (forward) it / 4 else -it / 4 } + fadeIn(Motion.effectsFast())) togetherWith
                            (slideOutHorizontally(Motion.spatialFast()) { if (forward) -it / 4 else it / 4 } + fadeOut(Motion.effectsFast()))
                    },
                    label = "onboardingStep",
                    modifier = Modifier.weight(1f)
                ) { currentStep ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (currentStep) {
                            // Step 0: Welcome
                            0 -> {
                                item {
                                    Spacer(Modifier.height(16.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(M3EShapePreset.SOFT_BURST.toComposeShape())
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_app_glyph),
                                                contentDescription = "OnlyChat",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(38.dp)
                                            )
                                        }
                                        Text(
                                            text = "欢迎使用 OnlyChat",
                                            style = MaterialTheme.typography.headlineMediumEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "只用来聊天的 API 客户端。花半分钟做完基础设置，或者直接跳过开始用。",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OnboardingFeatureRow(
                                            iconRes = R.drawable.ic_dns,
                                            shape = M3EShapePreset.CLOVER_4,
                                            container = MaterialTheme.colorScheme.primaryContainer,
                                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                                            title = "自带密钥直连",
                                            subtitle = "支持常见海外官方接口、聚合中转、本地自托管与任意 OpenAI 兼容地址"
                                        )
                                        OnboardingFeatureRow(
                                            iconRes = R.drawable.ic_tune,
                                            shape = M3EShapePreset.COOKIE_9,
                                            container = MaterialTheme.colorScheme.tertiaryContainer,
                                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                                            title = "参数全部透明",
                                            subtitle = "思考档位、路由偏好与实际发出的请求体都可以随时查看和修改"
                                        )
                                        OnboardingFeatureRow(
                                            iconRes = R.drawable.ic_history,
                                            shape = M3EShapePreset.ARCH,
                                            container = MaterialTheme.colorScheme.secondaryContainer,
                                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                                            title = "记录留在本地",
                                            subtitle = "支持导入 Cherry Studio / RikkaHub 历史记录，以及加密备份与多端同步"
                                        )
                                    }
                                }
                            }

                            // Step 1: Neutral Full Provider Picker + Import History
                            1 -> {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "接入服务商",
                                            style = MaterialTheme.typography.headlineSmallEmphasized
                                        )
                                        Text(
                                            text = "选择你正在使用的服务商并填好密钥，也可以稍后再配。",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                item {
                                    val configuredCount = providers.count { it.apiKey.isNotBlank() }
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            showProviderPickerSheet = true
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            val preset = selectedPreset
                                            if (preset != null) {
                                                BrandBadge(
                                                    modelId = null,
                                                    providerType = preset.type,
                                                    providerName = preset.name,
                                                    size = 24.dp
                                                )
                                            } else {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_dns),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = preset?.name ?: "选择服务商…",
                                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = preset?.tag ?: if (configuredCount > 0) {
                                                        "当前已配置 $configuredCount 个服务商，点此添加或修改"
                                                    } else {
                                                        "支持官方 API、聚合中转、本地 Ollama 与自定义兼容地址"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                painter = painterResource(R.drawable.ic_expand_more),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                if (selectedPreset != null) {
                                    item(key = "provider_form_${selectedPreset?.id}") {
                                        val preset = selectedPreset!!
                                        val hasSaved = existingForPreset?.apiKey?.isNotBlank() == true
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                if (preset.id == "custom") {
                                                    OutlinedTextField(
                                                        value = draftName,
                                                        onValueChange = { draftName = it },
                                                        label = { Text("服务商名称") },
                                                        singleLine = true,
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }
                                                OutlinedTextField(
                                                    value = draftBaseUrl,
                                                    onValueChange = { draftBaseUrl = it },
                                                    label = { Text("接口地址 (Base URL)") },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = draftApiKey,
                                                    onValueChange = { draftApiKey = it },
                                                    label = {
                                                        Text(
                                                            if (preset.category == ProviderPresetCategory.LOCAL) "API Key（本地服务可留空）"
                                                            else "API Key"
                                                        )
                                                    },
                                                    singleLine = true,
                                                    visualTransformation = PasswordVisualTransformation(),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                val canSave = draftBaseUrl.isNotBlank() &&
                                                    (draftApiKey.isNotBlank() || preset.category == ProviderPresetCategory.LOCAL)
                                                FilledTonalButton(
                                                    enabled = canSave,
                                                    onClick = {
                                                        haptics.confirm()
                                                        val existing = existingForPreset
                                                        val entity = if (existing != null) {
                                                            existing.copy(
                                                                name = draftName.trim().ifBlank { existing.name },
                                                                baseUrl = draftBaseUrl.trim(),
                                                                apiKey = draftApiKey.trim()
                                                            )
                                                        } else {
                                                            ProviderEntity(
                                                                id = UUID.randomUUID().toString(),
                                                                name = draftName.trim().ifBlank { preset.name },
                                                                type = preset.type.name,
                                                                baseUrl = draftBaseUrl.trim(),
                                                                apiKey = draftApiKey.trim(),
                                                                sortOrder = providers.size
                                                            )
                                                        }
                                                        onSaveProvider(entity)
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("已保存 ${entity.name}")
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(if (hasSaved) "更新配置" else "保存服务商")
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onOpenImport()
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            SemanticIconMedallion(
                                                iconRes = R.drawable.ic_history,
                                                shapePreset = M3EShapePreset.COOKIE_6,
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                size = 38.dp,
                                                iconSize = 19.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "导入已有聊天记录",
                                                    style = MaterialTheme.typography.titleSmallEmphasized
                                                )
                                                Text(
                                                    text = "从 Cherry Studio 或 RikkaHub 备份迁入",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(
                                                painter = painterResource(R.drawable.ic_chevron_right),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Step 2: Fonts with clear natural specimen & Sarasa vs Noto explanation
                            2 -> {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "选择字体",
                                            style = MaterialTheme.typography.headlineSmallEmphasized
                                        )
                                        Text(
                                            text = "系统字体往往缺少真正的粗体层级、标点挤压或严格等宽的中文代码字形，下载一套开源字体能让长文和代码块更清晰。",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "当前：${FontPackCatalog.findById(uiFontId)?.displayName ?: uiFontLabel.ifBlank { "系统默认" }}",
                                                style = MaterialTheme.typography.labelMediumEmphasized,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "自由软件关乎自由，而非价格。要理解这个概念，你应该考虑 free 是 “言论自由（free speech）”中的“自由”；而不是 “免费啤酒（free beer）”中的“免费”。",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState())
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    val monoStyle = rememberCodeTextStyle(fontSizeSp = 12.5f, lineHeightSp = 19f)
                                                    Text("0123456789", style = monoStyle, color = MaterialTheme.colorScheme.onSurface)
                                                    Text("ABCDEFGHIJKLMNOPQRSTUVWXYZ", style = monoStyle, color = MaterialTheme.colorScheme.onSurface)
                                                    Text("abcdefghijklmnopqrstuvwxyz", style = monoStyle, color = MaterialTheme.colorScheme.onSurface)
                                                    Text("Il1  O0  8B  Z2  S5", style = monoStyle, color = MaterialTheme.colorScheme.primary)
                                                    Text("`~!@#\$%^&*()_+-=[]{};':\",./<>?", style = monoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    AnimatedVisibility(visible = downloadingGroup != null) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = progressText.ifBlank { "下载中…" },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                LinearWavyProgressIndicator(
                                                    progress = { progressFraction },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OnboardingFontCard(
                                            title = "思源黑体 SC 可变版 (VF) · 约 18 MB",
                                            subtitle = "单文件体积小，支持从细到粗连续字重，字形偏经典印刷风，适合日常阅读与长文。",
                                            active = uiFontId == FontPackCatalog.SOURCE_HAN_SANS_SC_VF.id,
                                            installed = vfInstalled,
                                            busy = downloadingGroup != null,
                                            onClick = {
                                                downloadAndApplySuite("noto_vf", FontPackCatalog.SOURCE_HAN_SANS_SC_VF, null)
                                            }
                                        )
                                        OnboardingFontCard(
                                            title = "更纱黑体套装 (Sarasa) · 约 46 MB / 轨",
                                            subtitle = "专为屏幕和编程打磨，全角标点更紧凑；代码轨严格保持中英文 2:1 对齐并支持连字，适合看代码与技术讨论。",
                                            active = uiFontId == FontPackCatalog.SARASA_UI_SC.id && codeFontId == FontPackCatalog.SARASA_MONO_SC_CODE.id,
                                            installed = sarasaUiInstalled && sarasaMonoInstalled,
                                            busy = downloadingGroup != null,
                                            onClick = {
                                                downloadAndApplySuite("sarasa", FontPackCatalog.SARASA_UI_SC, FontPackCatalog.SARASA_MONO_SC_CODE)
                                            }
                                        )
                                        OnboardingFontCard(
                                            title = "继续使用系统默认字体",
                                            subtitle = "不额外占用空间，之后随时可以在设置里更换或导入本地字体文件。",
                                            active = uiFontId == "system",
                                            installed = true,
                                            busy = downloadingGroup != null,
                                            onClick = {
                                                haptics.tick()
                                                onApplyUiFont("system", "系统默认")
                                                onApplyCodeFont("system_mono", "系统等宽")
                                            }
                                        )
                                    }
                                }
                            }

                            // Step 3: Theme & Color
                            else -> {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "挑个顺眼的外观",
                                            style = MaterialTheme.typography.headlineSmallEmphasized
                                        )
                                        Text(
                                            text = "选完立即生效，之后还能在设置里细调配色风格、对比度与聊天背景。",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("主题模式", style = MaterialTheme.typography.titleSmallEmphasized)
                                        SegmentedChoice(
                                            options = ThemeMode.entries.map { it to it.label },
                                            selected = themeMode,
                                            onSelect = onThemeModeChange
                                        )
                                    }
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("主题色", style = MaterialTheme.typography.titleSmallEmphasized)
                                        val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                        val picks = ExpressiveSeedCatalog.SWATCHES.take(if (dynamicSupported) 7 else 8)
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            val allTiles = buildList<Triple<String, Color, () -> Unit>> {
                                                if (dynamicSupported) {
                                                    add(
                                                        Triple("动态壁纸", MaterialTheme.colorScheme.primary) {
                                                            onCustomSeedArgbChange(0L)
                                                            onColorPresetChange(AppColorPreset.DYNAMIC)
                                                        }
                                                    )
                                                }
                                                picks.forEach { sw ->
                                                    add(
                                                        Triple(sw.label, sw.color) {
                                                            onCustomSeedArgbChange(sw.argb)
                                                        }
                                                    )
                                                }
                                            }
                                            allTiles.chunked(4).forEachIndexed { rowIdx, row ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    row.forEachIndexed { colIdx, (label, swatchColor, onPick) ->
                                                        val isDynamicTile = dynamicSupported && rowIdx == 0 && colIdx == 0
                                                        val selected = if (isDynamicTile) {
                                                            customSeedArgb == 0L && colorPreset == AppColorPreset.DYNAMIC
                                                        } else {
                                                            val sw = picks.firstOrNull { it.label == label }
                                                            sw != null && customSeedArgb == sw.argb
                                                        }
                                                        Surface(
                                                            onClick = {
                                                                haptics.tick()
                                                                onPick()
                                                            },
                                                            shape = RoundedCornerShape(18.dp),
                                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                                            else MaterialTheme.colorScheme.surfaceContainerLow,
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(34.dp)
                                                                        .clip(
                                                                            if (isDynamicTile) M3EShapePreset.SOFT_BURST.toComposeShape()
                                                                            else M3EShapePreset.COOKIE_9.toComposeShape()
                                                                        )
                                                                        .background(swatchColor),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    if (selected) {
                                                                        Icon(
                                                                            painter = painterResource(R.drawable.ic_check),
                                                                            contentDescription = null,
                                                                            tint = Color.White,
                                                                            modifier = Modifier.size(16.dp)
                                                                        )
                                                                    }
                                                                }
                                                                Text(
                                                                    text = label,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                                    else MaterialTheme.colorScheme.onSurface,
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
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            enabled = downloadingGroup == null,
                            onClick = {
                                haptics.tick()
                                step--
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("上一步")
                        }
                    } else {
                        TextButton(
                            onClick = {
                                haptics.tick()
                                onComplete()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("直接进入")
                        }
                    }
                    Button(
                        enabled = downloadingGroup == null,
                        onClick = {
                            if (step < totalSteps - 1) {
                                haptics.tick()
                                step++
                            } else {
                                haptics.confirm()
                                onComplete()
                            }
                        },
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(
                            when (step) {
                                0 -> "开始设置"
                                totalSteps - 1 -> if (canNavigateBack) "完成" else "开始聊天"
                                else -> "下一步"
                            }
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 72.dp)
            )
        }
    }

    if (showProviderPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProviderPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "选择服务商",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderPresetCategory.entries.forEach { cat ->
                        val catItems = ProviderPresetCatalog.ALL.filter { it.category == cat }
                        if (catItems.isNotEmpty()) {
                            item(key = "cat_${cat.name}") {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMediumEmphasized,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(catItems, key = { it.id }) { preset ->
                                val existing = providers.firstOrNull {
                                    it.name.equals(preset.name, ignoreCase = true) ||
                                        it.baseUrl.trimEnd('/').equals(preset.baseUrl.trimEnd('/'), ignoreCase = true)
                                }
                                val configured = existing?.apiKey?.isNotBlank() == true
                                Surface(
                                    onClick = {
                                        haptics.tick()
                                        selectedPreset = preset
                                        draftName = existing?.name ?: preset.name
                                        draftBaseUrl = existing?.baseUrl ?: preset.baseUrl
                                        draftApiKey = existing?.apiKey.orEmpty()
                                        showProviderPickerSheet = false
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        BrandBadge(
                                            modelId = null,
                                            providerType = preset.type,
                                            providerName = preset.name,
                                            size = 22.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = preset.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = preset.tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (configured) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "已配",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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
}

@Composable
private fun OnboardingFeatureRow(
    iconRes: Int,
    shape: M3EShapePreset,
    container: Color,
    content: Color,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SemanticIconMedallion(
                iconRes = iconRes,
                shapePreset = shape,
                containerColor = container,
                contentColor = content,
                size = 42.dp,
                iconSize = 20.dp
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OnboardingFontCard(
    title: String,
    subtitle: String,
    active: Boolean,
    installed: Boolean,
    busy: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = RoundedCornerShape(20.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (active) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle_filled),
                    contentDescription = "已选中",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            } else if (!installed) {
                Icon(
                    painter = painterResource(R.drawable.ic_cloud_download),
                    contentDescription = "下载",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

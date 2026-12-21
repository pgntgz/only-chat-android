package dev.onlychat.app.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.onlychat.app.R
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontPack
import dev.onlychat.app.data.prefs.FontPackCatalog
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import dev.onlychat.app.ui.theme.withTabularNumerals
import kotlinx.coroutines.launch

@Composable
fun FontOnboardingScreen(
    uiFontId: String,
    uiFontLabel: String,
    codeFontId: String,
    canNavigateBack: Boolean,
    onApplyUiFont: (id: String, label: String) -> Unit,
    onApplyCodeFont: (id: String, label: String) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var downloadingGroup by remember { mutableStateOf<String?>(null) }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var sarasaAllMono by remember { mutableStateOf(uiFontId == FontPackCatalog.SARASA_MONO_SC_CODE.id) }
    var refreshTick by remember { mutableStateOf(0) }

    val sarasaUiInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SARASA_UI_SC) }
    val sarasaMonoInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SARASA_MONO_SC_CODE) }
    val notoUiInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SOURCE_HAN_SANS_SC) }
    val notoMonoInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.SOURCE_HAN_MONO_SC) }
    val wqyMicroInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.WQY_MICROHEI) }
    val wqyZenInstalled = remember(refreshTick) { FontManager.isPackInstalled(context, FontPackCatalog.WQY_ZENHEI) }

    fun downloadAndApplySuite(
        groupId: String,
        uiPack: FontPack,
        codePack: FontPack?
    ) {
        if (downloadingGroup != null) return
        downloadingGroup = groupId
        progressFraction = 0f
        progressText = "正在连接官方 GitHub 仓库…"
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
                    snackbarHostState.showSnackbar("正文字体已应用，代码字体下载失败：${codeRes.exceptionOrNull()?.message}")
                    return@launch
                }
                onApplyCodeFont(codePack.id, codePack.displayName)
                refreshTick++
            }
            downloadingGroup = null
            haptics.confirm()
            snackbarHostState.showSnackbar("已应用「${uiPack.displayName}」排版套装")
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
                if (canNavigateBack) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onComplete) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "返回",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "字体与排版引导",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = if (canNavigateBack) 8.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "hero") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_text_fields),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "为现代中文阅读挑选字体",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "OnlyChat 内置了真粗体字阶、OpenType 标点挤压（chws）、避头尾换行、等宽数字（tnum）与纯视觉「盘古之白」。使用更纱黑体或思源系列等现代字体可获得最佳体验；字体均从官方 GitHub 仓库下载，不会塞入安装包。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Live typography preview card
                    item(key = "preview") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "实时排版预览",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "当前：${FontPackCatalog.findById(uiFontId)?.displayName ?: uiFontLabel.ifBlank { "系统默认" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                            append("真粗体标题")
                                        }
                                        append(" · 告别发虚描边")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildAnnotatedString {
                                        append("调用")
                                        withStyle(SpanStyle(letterSpacing = 0.16.em)) { append(" ") }
                                        append("OpenRouter")
                                        withStyle(SpanStyle(letterSpacing = 0.16.em)) { append(" ") }
                                        append("API 耗时 ")
                                        append("128ms，连续标点「“（测试）”」自动挤压更舒展。")
                                    },
                                    style = MaterialTheme.typography.bodyMedium.withTabularNumerals(),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "val route = \"openrouter\" // -> != 2:1",
                                        style = rememberCodeTextStyle(fontSizeSp = 12.5f, lineHeightSp = 19f),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Active download indicator
                    item(key = "progress") {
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
                                        text = progressText.ifBlank { "准备下载…" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    LinearProgressIndicator(
                                        progress = { progressFraction },
                                        modifier = Modifier.fillMaxWidth().height(4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 1. Sarasa Gothic recommended suite
                    item(key = "sarasa") {
                        val isActive = uiFontId == (if (sarasaAllMono) FontPackCatalog.SARASA_MONO_SC_CODE.id else FontPackCatalog.SARASA_UI_SC.id) &&
                            codeFontId == FontPackCatalog.SARASA_MONO_SC_CODE.id
                        FontSuiteCard(
                            badge = "推荐",
                            title = "更纱黑体套装（Sarasa Gothic）",
                            subtitle = "UI 正文轨 Sarasa UI SC + 代码轨 Sarasa Mono SC · 均含 Regular 与 Bold 真字重、chws 标点挤压与编程连字（SIL OFL-1.1）。",
                            sizeNote = "约 46~48 MB / 轨（官方 GitHub .7z，自动解压并清理）",
                            installed = (if (sarasaAllMono) sarasaMonoInstalled else sarasaUiInstalled) && sarasaMonoInstalled,
                            active = isActive,
                            busy = downloadingGroup != null,
                            extraContent = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "全等宽模式",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = "界面与正文也使用 Sarasa Mono SC",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = sarasaAllMono,
                                        onCheckedChange = { checked ->
                                            haptics.tick()
                                            sarasaAllMono = checked
                                            if (checked && sarasaMonoInstalled) {
                                                onApplyUiFont(FontPackCatalog.SARASA_MONO_SC_CODE.id, FontPackCatalog.SARASA_MONO_SC_CODE.displayName)
                                            } else if (!checked && sarasaUiInstalled) {
                                                onApplyUiFont(FontPackCatalog.SARASA_UI_SC.id, FontPackCatalog.SARASA_UI_SC.displayName)
                                            }
                                        }
                                    )
                                }
                            },
                            onAction = {
                                haptics.tick()
                                val targetUi = if (sarasaAllMono) FontPackCatalog.SARASA_MONO_SC_CODE else FontPackCatalog.SARASA_UI_SC
                                downloadAndApplySuite(
                                    groupId = "sarasa",
                                    uiPack = targetUi,
                                    codePack = FontPackCatalog.SARASA_MONO_SC_CODE
                                )
                            }
                        )
                    }

                    // 2. Source Han / Noto CJK suite
                    item(key = "noto") {
                        val isActive = uiFontId == FontPackCatalog.SOURCE_HAN_SANS_SC.id &&
                            codeFontId == FontPackCatalog.SOURCE_HAN_MONO_SC.id
                        FontSuiteCard(
                            badge = null,
                            title = "思源系列（Source Han / Noto CJK）",
                            subtitle = "思源黑体 SC + 思源等宽黑体 SC · 成对 Regular + Bold 真粗体与完整 OpenType 中文排版特性（SIL OFL-1.1）。",
                            sizeNote = "约 33 MB / 轨（官方 notofonts/noto-cjk 仓库直下 .otf）",
                            installed = notoUiInstalled && notoMonoInstalled,
                            active = isActive,
                            busy = downloadingGroup != null,
                            onAction = {
                                haptics.tick()
                                downloadAndApplySuite(
                                    groupId = "noto",
                                    uiPack = FontPackCatalog.SOURCE_HAN_SANS_SC,
                                    codePack = FontPackCatalog.SOURCE_HAN_MONO_SC
                                )
                            }
                        )
                    }

                    // 3. WenQuanYi lightweight options
                    item(key = "wqy") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "文泉驿系列（轻量怀旧）",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "单字重 .ttc 文件，体积小，但缺乏原生 Bold 字重与 OpenType 标点挤压，代码轨仍保留等宽字体。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tick()
                                            downloadAndApplySuite("wqy_micro", FontPackCatalog.WQY_MICROHEI, null)
                                        },
                                        enabled = downloadingGroup == null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = when {
                                                uiFontId == FontPackCatalog.WQY_MICROHEI.id -> "微米黑 · 使用中"
                                                wqyMicroInstalled -> "应用微米黑"
                                                else -> "微米黑 (~5MB)"
                                            },
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tick()
                                            downloadAndApplySuite("wqy_zen", FontPackCatalog.WQY_ZENHEI, null)
                                        },
                                        enabled = downloadingGroup == null,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = when {
                                                uiFontId == FontPackCatalog.WQY_ZENHEI.id -> "正黑 · 使用中"
                                                wqyZenInstalled -> "应用正黑"
                                                else -> "正黑 (~16MB)"
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "bottom_note") {
                        Text(
                            text = "提示：所有下载均直连 GitHub 官方仓库，可在系统代理 / sing-box 下高速完成。后续随时可在「设置 → 外观与排版」重新进入本页面或导入本地 .ttf / .otf / .ttc 字体。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            haptics.tick()
                            onApplyUiFont("system", "系统默认")
                            onApplyCodeFont("system_mono", "系统等宽")
                            onComplete()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("继续使用系统字体")
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onComplete()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (canNavigateBack) "完成" else "开始使用")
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
}

@Composable
private fun FontSuiteCard(
    badge: String?,
    title: String,
    subtitle: String,
    sizeNote: String,
    installed: Boolean,
    active: Boolean,
    busy: Boolean,
    extraContent: (@Composable () -> Unit)? = null,
    onAction: () -> Unit
) {
    val borderColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (active) 1.5.dp else 0.5.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                if (badge != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = sizeNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
            if (extraContent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                extraContent()
            }
            FilledTonalButton(
                onClick = onAction,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(
                        when {
                            active -> R.drawable.ic_check_circle
                            installed -> R.drawable.ic_check
                            else -> R.drawable.ic_cloud_download
                        }
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        active -> "当前已应用"
                        installed -> "立即应用已下载套装"
                        else -> "一键下载并应用"
                    }
                )
            }
        }
    }
}

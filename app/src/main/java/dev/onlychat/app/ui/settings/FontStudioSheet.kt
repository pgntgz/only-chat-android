package dev.onlychat.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.onlychat.app.R
import dev.onlychat.app.data.prefs.FontManager
import dev.onlychat.app.data.prefs.FontPack
import dev.onlychat.app.data.prefs.FontPackCatalog
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.rememberCodeTextStyle

/**
 * Full-screen Material 3 Expressive Font Studio replacing the legacy AlertDialog font picker.
 * Offers live Chinese/English/Code typography specimen preview, connected track switcher,
 * visual capability chips, wavy download progress, and local file import.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontStudioDialog(
    initialTrackIndex: Int = 0, // 0 = UI, 1 = CODE
    uiFontId: String,
    uiFontLabel: String,
    codeFontId: String,
    codeFontLabel: String,
    downloadingPackId: String?,
    downloadProgress: Float,
    downloadStatus: String,
    onSelectUiSystem: () -> Unit,
    onSelectUiPack: (FontPack) -> Unit,
    onImportUiLocal: () -> Unit,
    onSelectCodeSystem: () -> Unit,
    onSelectCodePack: (FontPack) -> Unit,
    onImportCodeLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var activeTrack by remember(initialTrackIndex) { mutableIntStateOf(initialTrackIndex.coerceIn(0, 1)) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    val uiPacks = remember { FontPackCatalog.UI_PACKS + listOf(FontPackCatalog.SARASA_MONO_SC_CODE) }
    val codePacks = remember { FontPackCatalog.CODE_PACKS }
    val currentPacks = if (activeTrack == 0) uiPacks else codePacks
    val activeId = if (activeTrack == 0) uiFontId else codeFontId
    val systemId = if (activeTrack == 0) "system" else "system_mono"

    Dialog(
        onDismissRequest = { if (downloadingPackId == null) onDismiss() },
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
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = downloadingPackId == null,
                        onClick = {
                            haptics.tick()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "关闭",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "字体与排版工作台",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "正文：$uiFontLabel · 代码：$codeFontLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        enabled = downloadingPackId == null,
                        onClick = {
                            haptics.tick()
                            if (activeTrack == 0) onImportUiLocal() else onImportCodeLocal()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_upload_file),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("本地导入", style = MaterialTheme.typography.labelMediumEmphasized)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live Specimen Preview Card
                    item(key = "live_specimen") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = M3EShapePreset.SOFT_BURST.toComposeShape(),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "永",
                                                style = MaterialTheme.typography.labelLargeEmphasized,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Text(
                                        text = "实时预览",
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "自由软件关乎自由，而非价格。要理解这个概念，你应该考虑 free 是 “言论自由（free speech）”中的“自由”；而不是 “免费啤酒（free beer）”中的“免费”。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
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

                    // Connected Track Switcher
                    item(key = "track_switcher") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            ToggleButton(
                                checked = activeTrack == 0,
                                enabled = downloadingPackId == null,
                                onCheckedChange = { checked ->
                                    if (checked && activeTrack != 0) {
                                        haptics.tick()
                                        activeTrack = 0
                                    }
                                },
                                shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "界面与正文字体",
                                    style = if (activeTrack == 0) MaterialTheme.typography.labelLargeEmphasized
                                    else MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                            ToggleButton(
                                checked = activeTrack == 1,
                                enabled = downloadingPackId == null,
                                onCheckedChange = { checked ->
                                    if (checked && activeTrack != 1) {
                                        haptics.tick()
                                        activeTrack = 1
                                    }
                                },
                                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "代码与等宽字体",
                                    style = if (activeTrack == 1) MaterialTheme.typography.labelLargeEmphasized
                                    else MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // System Default Font Card
                    item(key = "system_font_$activeTrack") {
                        val selected = activeId == systemId
                        FontSpecimenCard(
                            specimen = if (activeTrack == 0) "系" else "{}",
                            specimenShape = if (activeTrack == 0) M3EShapePreset.ARCH else M3EShapePreset.SQUARE,
                            title = if (activeTrack == 0) "系统默认" else "系统等宽",
                            subtitle = if (activeTrack == 0) "使用系统默认字体" else "使用系统等宽字体",
                            badges = listOf("内置"),
                            statusLabel = "内置",
                            selected = selected,
                            enabled = downloadingPackId == null,
                            isDownloading = false,
                            downloadProgress = 0f,
                            downloadStatus = "",
                            canDelete = false,
                            onDelete = {},
                            onClick = {
                                haptics.tick()
                                if (activeTrack == 0) onSelectUiSystem() else onSelectCodeSystem()
                            }
                        )
                    }

                    // Official Downloadable Packs
                    items(
                        items = currentPacks,
                        key = { "${activeTrack}:${it.id}:$refreshNonce" }
                    ) { pack ->
                        val installed = remember(pack.id, refreshNonce, downloadingPackId) {
                            FontManager.isPackInstalled(context, pack)
                        }
                        val selected = activeId == pack.id
                        val isDownloading = downloadingPackId == pack.id
                        val badges = buildList {
                            if (pack.isVariableFont) add("可变字体 VF")
                            else if (pack.supportsNativeBold) add("多档真字重")
                            if (pack.supportsOpenTypeChws) add("标点挤压")
                            if (pack.supportsLigatures) add("代码连字")
                            add(pack.licenseLabel)
                        }
                        FontSpecimenCard(
                            specimen = when {
                                pack.isVariableFont -> "变"
                                pack.supportsLigatures -> "<>"
                                else -> "永"
                            },
                            specimenShape = when {
                                pack.isVariableFont -> M3EShapePreset.COOKIE_9
                                pack.supportsLigatures -> M3EShapePreset.SLANTED
                                pack.recommended -> M3EShapePreset.CLOVER_4
                                else -> M3EShapePreset.SQUARE
                            },
                            title = pack.displayName,
                            subtitle = pack.subtitle,
                            badges = badges,
                            statusLabel = if (installed) "已下载" else pack.approxSizeLabel,
                            selected = selected,
                            enabled = downloadingPackId == null,
                            isDownloading = isDownloading,
                            downloadProgress = downloadProgress,
                            downloadStatus = downloadStatus,
                            canDelete = installed && !selected && downloadingPackId == null,
                            onDelete = {
                                haptics.reject()
                                FontManager.deleteFontFile(context, pack.regularFileName)
                                pack.semiBoldFileName?.let { FontManager.deleteFontFile(context, it) }
                                pack.boldFileName?.let { FontManager.deleteFontFile(context, it) }
                                refreshNonce++
                            },
                            onClick = {
                                haptics.tick()
                                if (activeTrack == 0) onSelectUiPack(pack) else onSelectCodePack(pack)
                            }
                        )
                    }

                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontSpecimenCard(
    specimen: String,
    specimenShape: M3EShapePreset,
    title: String,
    subtitle: String,
    badges: List<String>,
    statusLabel: String,
    selected: Boolean,
    enabled: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float,
    downloadStatus: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.5.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(specimenShape.toComposeShape())
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = specimen,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (statusLabel == "已下载" || statusLabel == "内置") {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (statusLabel == "已下载" || statusLabel == "内置") {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle_filled),
                        contentDescription = "已选用",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                } else if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = "删除本地缓存",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                badges.forEach { badge ->
                    val isVf = badge.contains("VF")
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isVf) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = badge,
                            style = if (isVf) MaterialTheme.typography.labelSmallEmphasized
                            else MaterialTheme.typography.labelSmall,
                            color = if (isVf) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = downloadStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearWavyProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

package dev.onlychat.app.ui.importer

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.R
import dev.onlychat.app.data.importer.BackupSource
import dev.onlychat.app.data.importer.CherryStudioImporter
import dev.onlychat.app.data.importer.ConflictStrategy
import dev.onlychat.app.data.importer.ImportProgress
import dev.onlychat.app.data.importer.ImportScanResult
import dev.onlychat.app.data.importer.ImportSummary
import dev.onlychat.app.data.importer.RikkaHubImporter
import dev.onlychat.app.ui.common.ChoiceItem
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as OnlyChatApplication
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var selectedSource by remember { mutableStateOf(BackupSource.CHERRY_STUDIO) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var stagedFile by remember { mutableStateOf<File?>(null) }
    var stagedSize by remember { mutableStateOf(0L) }
    var conflictStrategy by remember { mutableStateOf(ConflictStrategy.SKIP) }
    var restoreProviders by remember { mutableStateOf(true) }

    var isScanning by remember { mutableStateOf(false) }
    var scanResult by remember { mutableStateOf<ImportScanResult?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }

    var isImporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    var summary by remember { mutableStateOf<ImportSummary?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }

    fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "backup"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
            }
        }
        return name to size
    }

    fun detectSource(name: String): BackupSource {
        val lower = name.lowercase()
        return when {
            lower.contains("rikka") || lower.endsWith(".db") -> BackupSource.RIKKAHUB
            else -> BackupSource.CHERRY_STUDIO
        }
    }

    fun runScan(file: File, name: String, size: Long, source: BackupSource) {
        isScanning = true
        scanResult = null
        scanError = null
        summary = null
        importError = null
        scope.launch {
            val res = runCatching {
                when (source) {
                    BackupSource.CHERRY_STUDIO ->
                        CherryStudioImporter(app.database, context.cacheDir).scan(file, name, size)
                    BackupSource.RIKKAHUB ->
                        RikkaHubImporter(app.database, context.cacheDir).scan(file, name, size)
                }
            }
            isScanning = false
            res.onSuccess {
                haptics.tick()
                scanResult = it
            }.onFailure { err ->
                haptics.reject()
                scanError = err.message ?: "扫描失败，请确认文件格式是否与所选来源匹配"
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isScanning = true
            scanError = null
            scanResult = null
            summary = null
            importError = null
            val copyRes = withContext(Dispatchers.IO) {
                runCatching {
                    val (name, reportedSize) = queryFileMeta(uri)
                    val ext = name.substringAfterLast('.', "bin")
                    val dest = File(context.cacheDir, "import_src_${UUID.randomUUID()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().buffered().use { out -> input.copyTo(out) }
                    } ?: error("无法读取所选文件")
                    Triple(dest, name, if (reportedSize > 0) reportedSize else dest.length())
                }
            }
            copyRes.onSuccess { (file, name, size) ->
                val lowerName = name.lowercase()
                if (lowerName.endsWith(".onlychat.ocbe") || lowerName.endsWith(".onlychat.zip")) {
                    file.delete()
                    isScanning = false
                    haptics.reject()
                    scanError = "检测到 OnlyChat 原生备份（OCB v2），请返回「设置 → 数据与搜索索引 → 恢复 OnlyChat 备份」进行完整性校验与恢复。"
                    return@launch
                }
                stagedFile?.delete()
                stagedFile = file
                selectedFileName = name
                stagedSize = size
                val guessed = detectSource(name)
                selectedSource = guessed
                runScan(file, name, size, guessed)
            }.onFailure { err ->
                isScanning = false
                haptics.reject()
                scanError = err.message ?: "读取文件失败"
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                navigationIcon = {
                    IconButton(
                        enabled = !isImporting,
                        onClick = onBack
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                title = { Text("导入历史记录") },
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
            item(key = "source_and_file") {
                SettingsGroup(title = "选择备份文件") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SegmentedChoice(
                                options = BackupSource.entries.map { it to it.label },
                                selected = selectedSource,
                                onSelect = { src ->
                                    selectedSource = src
                                    val file = stagedFile
                                    val name = selectedFileName
                                    if (file != null && name != null && !isImporting && !isScanning) {
                                        runScan(file, name, stagedSize, src)
                                    }
                                }
                            )
                            Text(
                                text = when (selectedSource) {
                                    BackupSource.CHERRY_STUDIO -> "支持 Cherry Studio 导出的 .zip 或 data.json，流式索引不爆内存。"
                                    BackupSource.RIKKAHUB -> "支持 RikkaHub 导出的 .zip 或 rikka_hub.db，完整保留所有历史变体与思考元数据。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                enabled = !isImporting && !isScanning,
                                onClick = {
                                    haptics.tick()
                                    filePicker.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_upload_file),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(selectedFileName ?: "选择备份文件 (.zip / .json / .db)")
                            }
                            if (isScanning) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = "正在预扫描备份结构…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            scanError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            scanResult?.let { scan ->
                item(key = "scan_summary") {
                    SettingsGroup(title = "预扫描结果（Dry-Run）") {
                        item {
                            ListItem(
                                headlineContent = { Text("可还原服务商") },
                                supportingContent = { Text("仅提取已填写 API Key 或已启用的服务商及其模型") },
                                trailingContent = {
                                    Text("${scan.providerCount}", style = rememberCodeTextStyle())
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                        item {
                            ListItem(
                                headlineContent = { Text("角色 / 助手") },
                                trailingContent = {
                                    Text("${scan.assistantCount}", style = rememberCodeTextStyle())
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                        item {
                            ListItem(
                                headlineContent = { Text("对话数") },
                                supportingContent = if (scan.orphanTopicCount > 0) {
                                    { Text("含 ${scan.orphanTopicCount} 个未归属角色的历史 Topic（将自动归档）") }
                                } else null,
                                trailingContent = {
                                    Text("${scan.conversationCount}", style = rememberCodeTextStyle())
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                        item {
                            ListItem(
                                headlineContent = { Text("消息节点 / 变体") },
                                trailingContent = {
                                    Text("${scan.nodeCount} / ${scan.variantCount}", style = rememberCodeTextStyle())
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                        item {
                            ListItem(
                                headlineContent = { Text("检测到 ID 冲突") },
                                trailingContent = {
                                    Text(
                                        text = "${scan.conflictCount}",
                                        style = rememberCodeTextStyle(),
                                        color = if (scan.conflictCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }

                item(key = "restore_providers") {
                    SettingsGroup(title = "还原选项") {
                        item {
                            dev.onlychat.app.ui.common.SwitchItem(
                                leadingIconRes = R.drawable.ic_key,
                                title = "同时还原服务商与 API Key",
                                subtitle = "自动合并到已有模板或新增服务商，并导入对应模型列表",
                                checked = restoreProviders,
                                onCheckedChange = { restoreProviders = it }
                            )
                        }
                    }
                }

                item(key = "strategy") {
                    SettingsGroup(title = "冲突处理策略") {
                        ConflictStrategy.entries.forEach { st ->
                            item {
                                ChoiceItem(
                                    title = st.label,
                                    subtitle = st.description,
                                    selected = conflictStrategy == st,
                                    onClick = { conflictStrategy = st }
                                )
                            }
                        }
                    }
                }

                item(key = "action") {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !isImporting && scan.conversationCount > 0,
                        onClick = {
                            val file = stagedFile ?: return@Button
                            haptics.confirm()
                            isImporting = true
                            summary = null
                            importError = null
                            progress = ImportProgress("准备导入", 0, scan.conversationCount)
                            scope.launch {
                                val res = runCatching {
                                    when (scan.source) {
                                        BackupSource.CHERRY_STUDIO ->
                                            CherryStudioImporter(app.database, context.cacheDir, app.searchIndexManager)
                                                .import(file, conflictStrategy, restoreProviders) { p -> progress = p }
                                        BackupSource.RIKKAHUB ->
                                            RikkaHubImporter(app.database, context.cacheDir, app.searchIndexManager)
                                                .import(file, conflictStrategy, restoreProviders) { p -> progress = p }
                                    }
                                }
                                isImporting = false
                                progress = null
                                res.onSuccess {
                                    haptics.confirm()
                                    summary = it
                                }.onFailure { err ->
                                    haptics.reject()
                                    importError = err.message ?: "导入失败"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(if (isImporting) "正在导入…" else "开始导入 (${scan.conversationCount} 段对话)")
                    }
                }
            }

            item(key = "progress") {
                AnimatedVisibility(visible = isImporting && progress != null) {
                    progress?.let { p ->
                        SettingsGroup(title = "导入进度 · ${p.phase}") {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (p.total > 0 && p.current <= p.total) {
                                        LinearProgressIndicator(
                                            progress = { (p.current.toFloat() / p.total.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    Text(
                                        text = p.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            importError?.let { err ->
                item(key = "import_error") {
                    SettingsGroup(title = "导入出错") {
                        item {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }

            summary?.let { sum ->
                item(key = "done_summary") {
                    SettingsGroup(title = "导入完成（耗时 %.1f 秒）".format(sum.elapsedMs / 1000.0)) {
                        item {
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check_circle_filled),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                headlineContent = {
                                    Text("成功导入 ${sum.conversationsImported} 段对话、${sum.assistantsImported} 个角色")
                                },
                                supportingContent = {
                                    Text(
                                        "节点 ${sum.nodesImported} · 变体 ${sum.variantsImported}" +
                                            (if (sum.providersImported > 0) " · 服务商 ${sum.providersImported} · 模型 ${sum.modelsImported}" else "") +
                                            " · 跳过 ${sum.conversationsSkipped} · 覆盖 ${sum.conversationsOverwritten}"
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

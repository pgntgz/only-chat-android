package dev.onlychat.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.data.sync.SyncAdapterFactory
import dev.onlychat.app.data.sync.SyncAuthState
import dev.onlychat.app.data.sync.SyncBackendType
import dev.onlychat.app.data.sync.SyncConfig
import dev.onlychat.app.data.sync.SyncCryptoEnvelope
import dev.onlychat.app.data.sync.SyncEngine
import dev.onlychat.app.data.sync.SyncSecrets
import dev.onlychat.app.data.sync.SyncVaultLayout
import dev.onlychat.app.data.sync.SyncVaultManifest
import dev.onlychat.app.service.SyncAutoScheduler
import dev.onlychat.app.service.TransferProgressUpdate
import dev.onlychat.app.service.TransferTaskState
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.SwitchItem
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Arrays

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteSyncScreen(
    focusKey: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as OnlyChatApplication }
    val keyManager = app.syncKeyManager
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val savedConfig by keyManager.config.collectAsStateWithLifecycle()
    val authState by keyManager.authState.collectAsStateWithLifecycle()
    val lastSummary by keyManager.lastSyncSummary.collectAsStateWithLifecycle()
    val transferState by app.transferCoordinator.state.collectAsStateWithLifecycle()

    var backendType by remember(savedConfig) { mutableStateOf(savedConfig.backendType) }
    var webDavUrl by remember(savedConfig) { mutableStateOf(savedConfig.webDavUrl) }
    var webDavUsername by remember(savedConfig) { mutableStateOf(savedConfig.webDavUsername) }
    var webDavPassword by remember { mutableStateOf("") }

    var s3Endpoint by remember(savedConfig) { mutableStateOf(savedConfig.s3Endpoint) }
    var s3Bucket by remember(savedConfig) { mutableStateOf(savedConfig.s3Bucket) }
    var s3Region by remember(savedConfig) { mutableStateOf(savedConfig.s3Region.ifBlank { "auto" }) }
    var s3Prefix by remember(savedConfig) { mutableStateOf(savedConfig.s3Prefix.ifBlank { "onlychat-sync" }) }
    var s3UsePathStyle by remember(savedConfig) { mutableStateOf(savedConfig.s3UsePathStyle) }
    var s3AccessKey by remember { mutableStateOf("") }
    var s3SecretKey by remember { mutableStateOf("") }

    var safTreeUri by remember(savedConfig) { mutableStateOf(savedConfig.safTreeUri) }
    var e2eeEnabled by remember(savedConfig) { mutableStateOf(savedConfig.e2eeEnabled) }
    var includeApiKeys by remember(savedConfig) { mutableStateOf(savedConfig.includeProviderApiKeys) }
    var autoSyncEnabled by remember(savedConfig) { mutableStateOf(savedConfig.autoSyncEnabled) }
    var autoSyncWifiOnly by remember(savedConfig) { mutableStateOf(savedConfig.autoSyncWifiOnly) }
    var autoSyncCooldown by remember(savedConfig) { mutableStateOf(savedConfig.autoSyncCooldownMinutes) }

    var showPassphraseDialog by remember { mutableStateOf(false) }
    var passphraseError by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        keyManager.loadSecretsOrNull()?.let { sec ->
            webDavPassword = sec.webDavPassword
            s3AccessKey = sec.s3AccessKeyId
            s3SecretKey = sec.s3SecretAccessKey
        }
    }

    fun currentDraftConfig(): SyncConfig = savedConfig.copy(
        backendType = backendType,
        webDavUrl = webDavUrl.trim(),
        webDavUsername = webDavUsername.trim(),
        s3Endpoint = s3Endpoint.trim(),
        s3Bucket = s3Bucket.trim(),
        s3Region = s3Region.trim().ifBlank { "auto" },
        s3Prefix = s3Prefix.trim().trim('/'),
        s3UsePathStyle = s3UsePathStyle,
        safTreeUri = safTreeUri,
        e2eeEnabled = e2eeEnabled,
        includeProviderApiKeys = includeApiKeys,
        autoSyncEnabled = autoSyncEnabled,
        autoSyncWifiOnly = autoSyncWifiOnly,
        autoSyncCooldownMinutes = autoSyncCooldown
    )

    fun currentDraftSecrets(): SyncSecrets = SyncSecrets(
        webDavPassword = webDavPassword,
        s3AccessKeyId = s3AccessKey.trim(),
        s3SecretAccessKey = s3SecretKey
    )

    fun persistDraft() {
        keyManager.saveSecrets(currentDraftSecrets())
        keyManager.saveConfig(currentDraftConfig())
        if (autoSyncEnabled) {
            SyncAutoScheduler.scheduleDebouncedSync(context)
        } else {
            SyncAutoScheduler.cancel(context)
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        safTreeUri = uri.toString()
        persistDraft()
        scope.launch { snackbarHostState.showSnackbar("已绑定 Syncthing 同步目录") }
    }

    fun unlockOrInitVault(passphrase: String) {
        val cfg = currentDraftConfig()
        val sec = currentDraftSecrets()
        persistDraft()
        scope.launch {
            val passChars = passphrase.toCharArray()
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val adapter = SyncAdapterFactory.create(context, cfg, sec)
                    adapter.ensureRoot()
                    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
                    val dek = if (adapter.exists(SyncVaultLayout.VAULT_FILE)) {
                        val raw = adapter.get(SyncVaultLayout.VAULT_FILE)
                        val manifest = json.decodeFromString<SyncVaultManifest>(String(raw, StandardCharsets.UTF_8))
                        SyncCryptoEnvelope.unwrapDek(manifest, passChars)
                    } else {
                        val freshDek = SyncCryptoEnvelope.generateDek()
                        val manifest = SyncCryptoEnvelope.wrapDek(freshDek, passChars)
                        adapter.putBytes(
                            SyncVaultLayout.VAULT_FILE,
                            json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8)
                        )
                        freshDek
                    }
                    try {
                        keyManager.cacheUnlockedDek(dek)
                    } finally {
                        Arrays.fill(dek, 0.toByte())
                    }
                }
            }
            Arrays.fill(passChars, '\u0000')
            res.onSuccess {
                haptics.confirm()
                showPassphraseDialog = false
                passphraseError = null
                snackbarHostState.showSnackbar("加密仓库已解锁并缓存至本机 Keystore")
            }.onFailure { err ->
                haptics.reject()
                passphraseError = err.message ?: "口令错误或远端连接失败"
            }
        }
    }

    fun startManualSync() {
        val cfg = currentDraftConfig()
        val sec = currentDraftSecrets()
        persistDraft()
        val dek = if (cfg.e2eeEnabled) keyManager.readCachedDekOrDegrade() else null
        if (cfg.e2eeEnabled && dek == null) {
            showPassphraseDialog = true
            return
        }
        val started = app.transferCoordinator.startForegroundTask(
            taskId = "sync_now_${System.currentTimeMillis()}",
            title = "正在执行远端同步",
            initialMessage = "准备连接远端仓库…"
        ) { onProgress ->
            try {
                val adapter = SyncAdapterFactory.create(context, cfg, sec)
                val stateFile = File(context.filesDir, "sync/local_sync_state.json")
                val report = SyncEngine.syncDatabase(
                    adapter = adapter,
                    database = app.database,
                    filesDir = context.filesDir,
                    config = cfg,
                    dek = dek,
                    localStateFile = stateFile,
                    onProgress = { p -> onProgress(TransferProgressUpdate(p.message, p.current, p.total)) }
                )
                val text = report.summaryText()
                keyManager.recordLastSummary(text)
                if (report.pulledConversations > 0) {
                    app.uiPrefs.setFtsIndexVersion(0)
                    app.appScope.launch { app.searchIndexManager.ensureIndexUpToDate() }
                }
                text
            } finally {
                dek?.let { Arrays.fill(it, 0.toByte()) }
            }
        }
        if (!started) {
            scope.launch { snackbarHostState.showSnackbar("当前已有数据传输任务正在运行") }
        }
    }

    if (showPassphraseDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showPassphraseDialog = false
                passphraseError = null
            },
            title = { Text("初始化 / 解锁同步口令") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "若远端已存在 vault.json，将使用该口令解封 DEK；否则将在远端创建新的零知识加密仓库。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("同步加密口令（至少 6 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = !passphraseError.isNullOrBlank(),
                        supportingText = passphraseError?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false; passphraseError = null }) {
                    Text("取消")
                }
            },
            confirmButton = {
                Button(
                    enabled = pass.length >= 6,
                    onClick = { unlockOrInitVault(pass) }
                ) {
                    Text("解锁并保存")
                }
            }
        )
    }

    SettingsSubScaffold(
        title = "远端同步",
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
            if (authState == SyncAuthState.LOCKED_NEEDS_PASSPHRASE && backendType != SyncBackendType.NONE) {
                item(key = "keystore_unlock_card") {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "需要重新输入同步口令",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "本机密钥缓存已失效（例如刷机或更换 ROM），你的远端地址与云端数据均完好无损。重新输入一次同步口令即可恢复。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Button(onClick = { showPassphraseDialog = true }) {
                                Text("重新输入口令解锁")
                            }
                        }
                    }
                }
            }

            item(key = "backend_group") {
                SettingsGroup(title = "同步后端") {
                    item {
                        HighlightableSettingBox("remote_sync", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        SyncBackendType.WEBDAV to "WebDAV",
                                        SyncBackendType.S3 to "S3 / R2",
                                        SyncBackendType.SYNCTHING_SAF to "Syncthing"
                                    ).forEach { (t, label) ->
                                        FilterChip(
                                            selected = backendType == t,
                                            onClick = {
                                                haptics.tick()
                                                backendType = t
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }

                                when (backendType) {
                                    SyncBackendType.WEBDAV -> {
                                        OutlinedTextField(
                                            value = webDavUrl,
                                            onValueChange = { webDavUrl = it },
                                            label = { Text("WebDAV 目录地址") },
                                            placeholder = { Text("https://dav.example.com/onlychat-sync") },
                                            singleLine = true,
                                            textStyle = rememberCodeTextStyle(fontSizeSp = 12.5f, lineHeightSp = 18f),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = webDavUsername,
                                            onValueChange = { webDavUsername = it },
                                            label = { Text("用户名") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = webDavPassword,
                                            onValueChange = { webDavPassword = it },
                                            label = { Text("密码 / 应用专用密码") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    SyncBackendType.S3 -> {
                                        OutlinedTextField(
                                            value = s3Endpoint,
                                            onValueChange = { s3Endpoint = it },
                                            label = { Text("Endpoint URL") },
                                            placeholder = { Text("https://<account>.r2.cloudflarestorage.com") },
                                            singleLine = true,
                                            textStyle = rememberCodeTextStyle(fontSizeSp = 12.5f, lineHeightSp = 18f),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = s3Bucket,
                                            onValueChange = { s3Bucket = it },
                                            label = { Text("Bucket") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = s3Region,
                                                onValueChange = { s3Region = it },
                                                label = { Text("Region") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = s3Prefix,
                                                onValueChange = { s3Prefix = it },
                                                label = { Text("前缀目录") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        OutlinedTextField(
                                            value = s3AccessKey,
                                            onValueChange = { s3AccessKey = it },
                                            label = { Text("Access Key ID") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = s3SecretKey,
                                            onValueChange = { s3SecretKey = it },
                                            label = { Text("Secret Access Key") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        SwitchItem(
                                            title = "使用 Path-style 地址",
                                            subtitle = "MinIO / R2 推荐开启；AWS S3 可按需关闭",
                                            checked = s3UsePathStyle,
                                            onCheckedChange = { s3UsePathStyle = it }
                                        )
                                    }
                                    SyncBackendType.SYNCTHING_SAF -> {
                                        Text(
                                            text = if (safTreeUri.isBlank()) "尚未绑定文件夹" else "已绑定：$safTreeUri",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = { safFolderLauncher.launch(null) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("选择 Syncthing 同步目录")
                                        }
                                    }
                                    SyncBackendType.NONE -> {
                                        Text(
                                            text = "请选择上方的 WebDAV、S3/R2 或 Syncthing 作为同步后端。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "security_group") {
                SettingsGroup(title = "零知识加密与密钥策略") {
                    item {
                        SwitchItem(
                            title = "启用端到端加密（Argon2id + HKDF）",
                            subtitle = "云端仅存放密文分片；Syncthing 局域网可按需关闭",
                            checked = e2eeEnabled,
                            onCheckedChange = { e2eeEnabled = it }
                        )
                    }
                    item {
                        SwitchItem(
                            title = "同时同步服务商 API 密钥",
                            subtitle = if (e2eeEnabled) "受端到端加密保护" else "明文模式下建议关闭",
                            checked = includeApiKeys,
                            onCheckedChange = { includeApiKeys = it }
                        )
                    }
                    if (e2eeEnabled && backendType != SyncBackendType.NONE) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showPassphraseDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (authState == SyncAuthState.UNLOCKED) "重新解锁 / 切换同步口令" else "初始化 / 解锁同步口令")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "action_group") {
                SettingsGroup(title = "连接与同步") {
                    item {
                        HighlightableSettingBox("sync_now", focusKey) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val active = transferState
                                if (active is TransferTaskState.Running) {
                                    Text(active.message, style = MaterialTheme.typography.bodySmall)
                                    if (active.total > 0) {
                                        LinearProgressIndicator(
                                            progress = { (active.current.toFloat() / active.total.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(4.dp)
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        enabled = backendType != SyncBackendType.NONE && !isTesting,
                                        onClick = {
                                            persistDraft()
                                            isTesting = true
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        SyncAdapterFactory.create(context, currentDraftConfig(), currentDraftSecrets())
                                                            .testConnection().getOrThrow()
                                                    }
                                                }
                                                isTesting = false
                                                res.onSuccess { msg ->
                                                    haptics.confirm()
                                                    snackbarHostState.showSnackbar(msg)
                                                }.onFailure { err ->
                                                    haptics.reject()
                                                    snackbarHostState.showSnackbar("连接失败：${err.message}")
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (isTesting) "测试中…" else "测试连接")
                                    }
                                    Button(
                                        enabled = backendType != SyncBackendType.NONE && active !is TransferTaskState.Running,
                                        onClick = {
                                            haptics.tick()
                                            startManualSync()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("立即同步")
                                    }
                                }
                                if (lastSummary.isNotBlank()) {
                                    Text(
                                        text = "最近同步：$lastSummary",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "auto_sync_group") {
                SettingsGroup(title = "后台自动增量同步（WorkManager）") {
                    item {
                        HighlightableSettingBox("sync_auto", focusKey) {
                            Column {
                                SwitchItem(
                                    title = "退到后台后自动增量同步",
                                    subtitle = "严格走 WorkManager 约束任务，含 2 分钟防抖与冷却窗口",
                                    checked = autoSyncEnabled,
                                    onCheckedChange = {
                                        autoSyncEnabled = it
                                        persistDraft()
                                    }
                                )
                                SwitchItem(
                                    title = "仅在 Wi-Fi 下自动同步",
                                    enabled = autoSyncEnabled,
                                    checked = autoSyncWifiOnly,
                                    onCheckedChange = {
                                        autoSyncWifiOnly = it
                                        persistDraft()
                                    }
                                )
                                if (autoSyncEnabled) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                        Text("自动同步冷却周期", style = MaterialTheme.typography.bodySmall)
                                        Spacer(Modifier.height(6.dp))
                                        SegmentedChoice(
                                            options = listOf(15 to "15m", 20 to "20m", 30 to "30m", 60 to "60m"),
                                            selected = autoSyncCooldown,
                                            onSelect = {
                                                autoSyncCooldown = it
                                                persistDraft()
                                            }
                                        )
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
}

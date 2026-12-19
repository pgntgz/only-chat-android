package dev.onlychat.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.api.FetchedModel
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.ProviderType
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    onSaveProvider: (ProviderEntity) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onSaveModel: (ModelPresetEntity) -> Unit,
    onDeleteModel: (String) -> Unit,
    onFetchModels: suspend (ProviderEntity) -> Result<List<FetchedModel>>,
    onImportFetchedModels: (String, List<FetchedModel>) -> Unit,
    onBack: () -> Unit
) {
    var editingProvider by remember { mutableStateOf<ProviderEntity?>(null) }
    var addingNewProvider by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "返回")
                    }
                },
                title = { Text("服务商与设置") },
                actions = {
                    IconButton(onClick = { addingNewProvider = true }) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = "添加服务商")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "主力服务商（点击配置 API Key 与拉取模型）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(providers, key = { it.id }) { provider ->
                val count = models.count { it.providerId == provider.id }
                val type = runCatching { ProviderType.valueOf(provider.type) }.getOrDefault(ProviderType.OPENAI_COMPAT)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingProvider = provider }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(provider.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${type.label} · $count 个模型",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (provider.apiKey.isBlank()) "未填写 API Key" else "Key: ${PolicyMerger.maskSecret(provider.apiKey)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (provider.apiKey.isBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    "数据与迁移",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_upload_file),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("导入历史记录（Phase 2 规划中）", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "将支持流式导入 Cherry Studio (.zip/.json) 与 RikkaHub (.zip/.db)，含多版本节点保留与冲突预扫描合并。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (addingNewProvider) {
        ProviderEditorDialog(
            initial = ProviderEntity(
                id = UUID.randomUUID().toString(),
                name = "自定义服务商",
                type = ProviderType.OPENAI_COMPAT.name,
                baseUrl = ProviderType.OPENAI_COMPAT.defaultBaseUrl,
                sortOrder = providers.size
            ),
            isNew = true,
            providerModels = emptyList(),
            onSave = {
                onSaveProvider(it)
                addingNewProvider = false
            },
            onDelete = { addingNewProvider = false },
            onSaveModel = onSaveModel,
            onDeleteModel = onDeleteModel,
            onFetchModels = onFetchModels,
            onImportFetchedModels = onImportFetchedModels,
            onDismiss = { addingNewProvider = false }
        )
    }

    editingProvider?.let { prov ->
        ProviderEditorDialog(
            initial = prov,
            isNew = false,
            providerModels = models.filter { it.providerId == prov.id },
            onSave = {
                onSaveProvider(it)
                editingProvider = null
            },
            onDelete = {
                onDeleteProvider(prov.id)
                editingProvider = null
            },
            onSaveModel = onSaveModel,
            onDeleteModel = onDeleteModel,
            onFetchModels = onFetchModels,
            onImportFetchedModels = onImportFetchedModels,
            onDismiss = { editingProvider = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderEntity,
    isNew: Boolean,
    providerModels: List<ModelPresetEntity>,
    onSave: (ProviderEntity) -> Unit,
    onDelete: () -> Unit,
    onSaveModel: (ModelPresetEntity) -> Unit,
    onDeleteModel: (String) -> Unit,
    onFetchModels: suspend (ProviderEntity) -> Result<List<FetchedModel>>,
    onImportFetchedModels: (String, List<FetchedModel>) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial) { mutableStateOf(initial.name) }
    var type by remember(initial) {
        mutableStateOf(runCatching { ProviderType.valueOf(initial.type) }.getOrDefault(ProviderType.OPENAI_COMPAT))
    }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var apiKey by remember(initial) { mutableStateOf(initial.apiKey) }
    var showKey by remember { mutableStateOf(false) }

    var newModelId by remember { mutableStateOf("") }
    var fetchState by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "添加服务商" else "编辑 ${initial.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("显示名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProviderType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (isNew) baseUrl = t.defaultBaseUrl
                            },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(
                    type.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                painterResource(if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                                contentDescription = "显示/隐藏"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isNew) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("模型管理（共 ${providerModels.size} 个）", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        enabled = !fetching && apiKey.isNotBlank(),
                        onClick = {
                            fetching = true
                            fetchState = null
                            scope.launch {
                                val currentProv = initial.copy(
                                    name = name.trim(),
                                    type = type.name,
                                    baseUrl = baseUrl.trim(),
                                    apiKey = apiKey.trim()
                                )
                                onSave(currentProv)
                                val res = onFetchModels(currentProv)
                                fetching = false
                                res.onSuccess { list ->
                                    onImportFetchedModels(currentProv.id, list.take(150))
                                    fetchState = "成功拉取 ${list.size} 个模型（已保存前 ${minOf(150, list.size)} 个）"
                                }.onFailure { err ->
                                    fetchState = "拉取失败: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (fetching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_cloud_download), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("从服务端拉取模型列表")
                    }
                    fetchState?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newModelId,
                            onValueChange = { newModelId = it },
                            label = { Text("手动添加 Base Model ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = newModelId.isNotBlank(),
                            onClick = {
                                val clean = newModelId.trim()
                                onSaveModel(
                                    ModelPresetEntity(
                                        id = "model-${initial.id}-${clean.hashCode()}",
                                        providerId = initial.id,
                                        baseModelId = clean,
                                        displayName = clean.substringAfterLast('/')
                                    )
                                )
                                newModelId = ""
                            }
                        ) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = "添加模型")
                        }
                    }

                    providerModels.take(12).forEach { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = m.baseModelId,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteModel(m.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(painterResource(R.drawable.ic_close), contentDescription = "移除", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim().ifEmpty { type.label },
                            type = type.name,
                            baseUrl = baseUrl.trim().ifEmpty { type.defaultBaseUrl },
                            apiKey = apiKey.trim()
                        )
                    )
                }
            ) {
                Text("保存")
            }
        }
    )
}

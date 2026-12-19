package dev.onlychat.app.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.api.FetchedModel
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.CodeTextStyle
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderDetailScreen(
    provider: ProviderEntity?,
    models: List<ModelPresetEntity>,
    sortOrderForNew: Int,
    onSaveProvider: (ProviderEntity) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onSaveModel: (ModelPresetEntity) -> Unit,
    onDeleteModel: (String) -> Unit,
    onFetchModels: suspend (ProviderEntity) -> Result<List<FetchedModel>>,
    onImportFetchedModels: (String, List<FetchedModel>) -> Unit,
    onBack: () -> Unit
) {
    val isNew = provider == null
    val initial = remember(provider?.id) {
        provider ?: ProviderEntity(
            id = UUID.randomUUID().toString(),
            name = "自定义服务商",
            type = ProviderType.OPENAI_COMPAT.name,
            baseUrl = ProviderType.OPENAI_COMPAT.defaultBaseUrl,
            sortOrder = sortOrderForNew
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var type by remember(initial.id) {
        mutableStateOf(runCatching { ProviderType.valueOf(initial.type) }.getOrDefault(ProviderType.OPENAI_COMPAT))
    }
    var baseUrl by remember(initial.id) { mutableStateOf(initial.baseUrl) }
    var apiKey by remember(initial.id) { mutableStateOf(initial.apiKey) }
    var showKey by remember { mutableStateOf(false) }

    var newModelId by remember { mutableStateOf("") }
    var fetchState by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val providerModels = remember(models, initial.id) {
        models.filter { it.providerId == initial.id }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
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
                title = {
                    Text(
                        text = if (isNew) "添加服务商" else name.ifBlank { initial.name },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onSaveProvider(
                                initial.copy(
                                    name = name.trim().ifEmpty { type.label },
                                    type = type.name,
                                    baseUrl = baseUrl.trim().ifEmpty { type.defaultBaseUrl },
                                    apiKey = apiKey.trim()
                                )
                            )
                            onBack()
                        }
                    ) {
                        Text("保存")
                    }
                },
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
            item(key = "connection") {
                SettingsGroup(title = "连接") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("显示名称") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SegmentedChoice(
                                options = ProviderType.entries.map { it to it.label },
                                selected = type,
                                onSelect = { chosen ->
                                    type = chosen
                                    if (isNew) baseUrl = chosen.defaultBaseUrl
                                }
                            )
                            Text(
                                text = type.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it },
                                label = { Text("Base URL") },
                                singleLine = true,
                                textStyle = CodeTextStyle,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = { Text("API Key") },
                                singleLine = true,
                                textStyle = CodeTextStyle,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            painter = painterResource(
                                                if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility
                                            ),
                                            contentDescription = "显示/隐藏",
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (!isNew) {
                item(key = "models") {
                    SettingsGroup(title = "模型（共 ${providerModels.size} 个）") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    enabled = !fetching && apiKey.isNotBlank(),
                                    onClick = {
                                        haptics.tick()
                                        fetching = true
                                        fetchState = null
                                        scope.launch {
                                            val currentProv = initial.copy(
                                                name = name.trim().ifEmpty { type.label },
                                                type = type.name,
                                                baseUrl = baseUrl.trim().ifEmpty { type.defaultBaseUrl },
                                                apiKey = apiKey.trim()
                                            )
                                            onSaveProvider(currentProv)
                                            val res = onFetchModels(currentProv)
                                            fetching = false
                                            res.onSuccess { list ->
                                                haptics.confirm()
                                                onImportFetchedModels(currentProv.id, list.take(150))
                                                fetchState = "成功拉取 ${list.size} 个模型（已保存前 ${minOf(150, list.size)} 个）"
                                            }.onFailure { err ->
                                                haptics.reject()
                                                fetchState = "拉取失败: ${err.message}"
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (fetching) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_cloud_download),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text("从服务端拉取模型列表")
                                }
                                fetchState?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newModelId,
                                        onValueChange = { newModelId = it },
                                        label = { Text("手动添加 Base Model ID") },
                                        singleLine = true,
                                        textStyle = CodeTextStyle,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        enabled = newModelId.isNotBlank(),
                                        onClick = {
                                            haptics.confirm()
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
                                        Icon(
                                            painter = painterResource(R.drawable.ic_add),
                                            contentDescription = "添加模型",
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }

                        providerModels.forEach { m ->
                            item {
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            text = m.baseModelId,
                                            style = CodeTextStyle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    supportingContent = if (m.displayName != m.baseModelId) {
                                        { Text(m.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    } else null,
                                    trailingContent = {
                                        IconButton(onClick = {
                                            haptics.tick()
                                            onDeleteModel(m.id)
                                        }) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_close),
                                                contentDescription = "移除模型",
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                                )
                            }
                        }
                    }
                }

                item(key = "danger") {
                    SettingsGroup(title = "危险操作") {
                        item {
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                headlineContent = {
                                    Text("删除服务商", color = MaterialTheme.colorScheme.error)
                                },
                                supportingContent = {
                                    Text("将同时移除该服务商下的模型预设")
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        showDeleteConfirm = true
                                    }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除「${initial.name}」？") },
            text = { Text("此操作会移除该服务商及其关联的模型预设，无法撤销。") },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        haptics.reject()
                        onDeleteProvider(initial.id)
                        onBack()
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

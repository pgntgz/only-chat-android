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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.onlychat.app.data.model.ModelIdGenerator
import dev.onlychat.app.data.model.ProviderPreset
import dev.onlychat.app.data.model.ProviderPresetCatalog
import dev.onlychat.app.data.model.ProviderPresetCategory
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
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
    onToggleModelFavorite: (String, Boolean) -> Unit,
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
    var presetDropdownExpanded by remember { mutableStateOf(false) }
    var selectedPreset by remember(initial.id) { mutableStateOf<ProviderPreset?>(null) }

    var newModelId by remember { mutableStateOf("") }
    var fetchState by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var fetchedPickerList by remember { mutableStateOf<List<FetchedModel>?>(null) }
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
                            if (isNew) {
                                ExposedDropdownMenuBox(
                                    expanded = presetDropdownExpanded,
                                    onExpandedChange = {
                                        haptics.tick()
                                        presetDropdownExpanded = it
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = selectedPreset?.name ?: "选择常用服务商预设（自动填充地址）",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("快速选择服务商") },
                                        leadingIcon = {
                                            selectedPreset?.let { preset ->
                                                BrandBadge(
                                                    modelId = null,
                                                    providerType = preset.type,
                                                    providerName = preset.name,
                                                    size = 20.dp
                                                )
                                            } ?: Icon(
                                                painter = painterResource(R.drawable.ic_dns),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = presetDropdownExpanded)
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                    )
                                    ExposedDropdownMenu(
                                        expanded = presetDropdownExpanded,
                                        onDismissRequest = { presetDropdownExpanded = false },
                                        modifier = Modifier.heightIn(max = 420.dp)
                                    ) {
                                        ProviderPresetCategory.entries.forEach { category ->
                                            val itemsInCat = ProviderPresetCatalog.ALL.filter { it.category == category }
                                            if (itemsInCat.isEmpty()) return@forEach
                                            DropdownMenuItem(
                                                enabled = false,
                                                text = {
                                                    Text(
                                                        text = category.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {}
                                            )
                                            itemsInCat.forEach { preset ->
                                                DropdownMenuItem(
                                                    leadingIcon = {
                                                        BrandBadge(
                                                            modelId = null,
                                                            providerType = preset.type,
                                                            providerName = preset.name,
                                                            size = 22.dp
                                                        )
                                                    },
                                                    text = {
                                                        Column {
                                                            Text(
                                                                text = preset.name,
                                                                style = MaterialTheme.typography.bodyMedium,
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
                                                    },
                                                    onClick = {
                                                        haptics.confirm()
                                                        selectedPreset = preset
                                                        name = preset.name
                                                        type = preset.type
                                                        baseUrl = preset.baseUrl
                                                        presetDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
                                textStyle = rememberCodeTextStyle(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = { Text("API Key") },
                                singleLine = true,
                                textStyle = rememberCodeTextStyle(),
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
                                                fetchedPickerList = list
                                                fetchState = "已拉取 ${list.size} 个模型，请勾选需要添加的模型"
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
                                        textStyle = rememberCodeTextStyle(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        enabled = newModelId.isNotBlank(),
                                        onClick = {
                                            haptics.confirm()
                                            val clean = newModelId.trim()
                                            onSaveModel(
                                                ModelPresetEntity(
                                                    id = ModelIdGenerator.deterministicModelId(initial.id, clean),
                                                    providerId = initial.id,
                                                    baseModelId = clean,
                                                    displayName = clean.substringAfterLast('/'),
                                                    updatedAt = System.currentTimeMillis()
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
                                    leadingContent = {
                                        BrandBadge(
                                            modelId = m.baseModelId,
                                            providerType = type,
                                            providerName = name,
                                            size = 24.dp
                                        )
                                    },
                                    headlineContent = {
                                        Text(
                                            text = m.baseModelId,
                                            style = rememberCodeTextStyle(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    supportingContent = if (m.displayName != m.baseModelId) {
                                        { Text(m.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    } else null,
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                haptics.tick()
                                                onToggleModelFavorite(m.id, !m.isFavorite)
                                            }) {
                                                Icon(
                                                    painter = painterResource(
                                                        if (m.isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star
                                                    ),
                                                    contentDescription = if (m.isFavorite) "取消收藏" else "收藏模型",
                                                    tint = if (m.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(onClick = {
                                                haptics.tick()
                                                onDeleteModel(m.id)
                                            }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_close),
                                                    contentDescription = "移除模型",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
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

    fetchedPickerList?.let { remoteModels ->
        FetchedModelsPickerSheet(
            providerType = type,
            providerName = name.ifBlank { type.label },
            fetchedModels = remoteModels,
            existingModelIds = providerModels.map { it.baseModelId }.toSet(),
            onConfirmAdd = { selected ->
                onImportFetchedModels(initial.id, selected)
                fetchState = "已添加 ${selected.size} 个模型"
                fetchedPickerList = null
            },
            onDismiss = { fetchedPickerList = null }
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FetchedModelsPickerSheet(
    providerType: ProviderType,
    providerName: String,
    fetchedModels: List<FetchedModel>,
    existingModelIds: Set<String>,
    onConfirmAdd: (List<FetchedModel>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    val filtered = remember(fetchedModels, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) fetchedModels
        else fetchedModels.filter {
            it.id.lowercase().contains(q) || it.displayName.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "筛选并添加模型",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "关闭",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索模型 ID 或名称（如 gemini-4 / opus）…") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "清除",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "共 ${filtered.size} 个匹配 · 已选 ${selectedIds.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        haptics.tick()
                        selectedIds = selectedIds + filtered.map { it.id }
                    }
                ) { Text("全选当前") }
                TextButton(
                    enabled = selectedIds.isNotEmpty(),
                    onClick = {
                        haptics.tick()
                        selectedIds = emptySet()
                    }
                ) { Text("清空") }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                items(filtered, key = { it.id }) { m ->
                    val alreadyAdded = m.id in existingModelIds
                    val checked = m.id in selectedIds
                    ListItem(
                        leadingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null
                                )
                                Spacer(Modifier.width(4.dp))
                                BrandBadge(
                                    modelId = m.id,
                                    providerType = providerType,
                                    providerName = providerName,
                                    size = 22.dp
                                )
                            }
                        },
                        headlineContent = {
                            Text(
                                text = m.displayName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                text = m.id,
                                style = rememberCodeTextStyle(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = if (alreadyAdded) {
                            {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "已添加",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                selectedIds = if (checked) selectedIds - m.id else selectedIds + m.id
                            }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = selectedIds.isNotEmpty(),
                    onClick = {
                        haptics.confirm()
                        val toAdd = fetchedModels.filter { it.id in selectedIds }
                        onConfirmAdd(toAdd)
                    }
                ) {
                    Text("确认添加 (${selectedIds.size})")
                }
            }
        }
    }
}

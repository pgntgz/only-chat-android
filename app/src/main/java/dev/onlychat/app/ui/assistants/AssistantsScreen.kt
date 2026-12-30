package dev.onlychat.app.ui.assistants

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.importer.TavernCardParser
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.RoleAvatarStorage
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID

private val moduleJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun decodeIds(raw: String): List<String> =
    if (raw.isBlank() || raw == "[]") emptyList()
    else runCatching { moduleJson.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantsScreen(
    assistants: List<AssistantEntity>,
    promptModules: List<PromptModuleEntity>,
    summaries: List<ConversationSummary>,
    onOpenAssistant: (String) -> Unit,
    onAddAssistant: () -> Unit,
    onSaveAssistant: (AssistantEntity) -> Unit,
    onMergeDuplicates: () -> Unit,
    onSaveModule: (PromptModuleEntity) -> Unit,
    onDeleteModule: (String) -> Unit,
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val tavernCardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                snackbarHostState.showSnackbar("无法读取所选角色卡文件")
                return@launch
            }
            TavernCardParser.parseFromBytes(bytes, fileName)
                .onSuccess { card ->
                    val newId = "ast-${UUID.randomUUID()}"
                    val savedAvatar = if (card.isPng) {
                        RoleAvatarStorage.importAvatarFromBytes(context, bytes, newId).getOrNull()
                    } else null
                    val now = System.currentTimeMillis()
                    val entity = AssistantEntity(
                        id = newId,
                        name = card.name,
                        description = card.description,
                        corePrompt = card.corePrompt,
                        moduleIdsJson = "[]",
                        avatarPath = savedAvatar,
                        sourceApp = "tavern_card",
                        sortOrder = assistants.size,
                        createdAt = now,
                        updatedAt = now
                    )
                    onSaveAssistant(entity)
                    haptics.confirm()
                    val msg = if (card.ignoredLorebookCount > 0) {
                        "已导入「${card.name}」（已忽略世界书 ${card.ignoredLorebookCount} 条）"
                    } else {
                        "已导入角色卡「${card.name}」"
                    }
                    snackbarHostState.showSnackbar(msg)
                    onOpenAssistant(newId)
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar("导入角色卡失败：${err.message ?: "格式不支持"}")
                }
        }
    }

    var editingModule by remember { mutableStateOf<PromptModuleEntity?>(null) }
    var creatingModule by remember { mutableStateOf(false) }
    var fabMenuExpanded by remember { mutableStateOf(false) }

    val convCountByAssistant = remember(summaries) {
        summaries.groupingBy { it.assistantId }.eachCount()
    }
    val duplicateGroupCount = remember(assistants) {
        assistants
            .filter { it.name.trim().isNotBlank() }
            .groupBy { it.name.trim().lowercase() }
            .count { (_, list) -> list.size > 1 }
    }
    val moduleUsageCount = remember(assistants) {
        val map = mutableMapOf<String, Int>()
        assistants.forEach { a ->
            decodeIds(a.moduleIdsJson).distinct().forEach { id ->
                map[id] = (map[id] ?: 0) + 1
            }
        }
        map
    }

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
                title = { Text("角色与提示词") },
                actions = {
                    TextButton(
                        onClick = {
                            haptics.tick()
                            tavernCardLauncher.launch(arrayOf("image/png", "application/json", "*/*"))
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_upload_file),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("导入角色卡")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            FloatingActionButtonMenu(
                expanded = fabMenuExpanded,
                button = {
                    val iconRotation by animateFloatAsState(
                        targetValue = if (fabMenuExpanded) 45f else 0f,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "fabMenuRot"
                    )
                    ToggleFloatingActionButton(
                        checked = fabMenuExpanded,
                        onCheckedChange = {
                            haptics.tick()
                            fabMenuExpanded = it
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = if (fabMenuExpanded) "收起新建菜单" else "展开新建菜单",
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(iconRotation)
                        )
                    }
                }
            ) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        haptics.tick()
                        fabMenuExpanded = false
                        onAddAssistant()
                    },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_person),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = { Text("新建空白角色") }
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        haptics.tick()
                        fabMenuExpanded = false
                        tavernCardLauncher.launch(arrayOf("image/png", "application/json", "*/*"))
                    },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_upload_file),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = { Text("导入酒馆角色卡") }
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        haptics.tick()
                        fabMenuExpanded = false
                        creatingModule = true
                    },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_awesome),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = { Text("新建提示词模块") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                Tab(
                    selected = pagerState.currentPage == 0,
                    onClick = {
                        if (pagerState.currentPage != 0) {
                            haptics.tick()
                            scope.launch { pagerState.animateScrollToPage(0) }
                        }
                    },
                    text = { Text("角色 (${assistants.size})") }
                )
                Tab(
                    selected = pagerState.currentPage == 1,
                    onClick = {
                        if (pagerState.currentPage != 1) {
                            haptics.tick()
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    },
                    text = { Text("提示词模块 (${promptModules.size})") }
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (duplicateGroupCount > 0) {
                            item(key = "dup_merge_banner") {
                                Surface(
                                    onClick = {
                                        haptics.confirm()
                                        onMergeDuplicates()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_swap_horiz),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "发现 $duplicateGroupCount 组同名重复角色",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "点击一键合并对话记录并保留提示词最完整的一个",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                            )
                                        }
                                        Text(
                                            text = "合并",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "assistants_list") {
                            SettingsGroup(title = "所有角色") {
                                assistants.forEach { assistant ->
                                    item {
                                        val modCount = decodeIds(assistant.moduleIdsJson).size
                                        val convCount = convCountByAssistant[assistant.id] ?: 0
                                        val subtitle = assistant.description.ifBlank {
                                            assistant.corePrompt.lineSequence().firstOrNull().orEmpty()
                                        }.ifBlank { "无核心提示词" }

                                        ListItem(
                                            leadingContent = {
                                                RoleAvatar(
                                                    name = assistant.name,
                                                    avatarPath = assistant.avatarPath,
                                                    size = 40.dp
                                                )
                                            },
                                            headlineContent = {
                                                Text(
                                                    text = assistant.name,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            supportingContent = {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = subtitle,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                        ) {
                                                            Text(
                                                                text = "$convCount 段对话",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                        if (modCount > 0) {
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = MaterialTheme.colorScheme.secondaryContainer
                                                            ) {
                                                                Text(
                                                                    text = "$modCount 个模块",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            trailingContent = {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_chevron_right),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            },
                                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    haptics.tick()
                                                    onOpenAssistant(assistant.id)
                                                }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(80.dp))
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        if (promptModules.isEmpty()) {
                            item {
                                Text(
                                    text = "暂无提示词模块。点击右下角 + 创建一个常用规则（如「仅用简体中文」），即可在多个角色间复用。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        } else {
                            item(key = "modules_list") {
                                SettingsGroup(title = "可复用提示词模块") {
                                    promptModules.forEach { mod ->
                                        item {
                                            val usedBy = moduleUsageCount[mod.id] ?: 0
                                            ListItem(
                                                leadingContent = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_widgets),
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            modifier = Modifier.size(24.dp)
                                                        )
                                                    }
                                                },
                                                headlineContent = {
                                                    Text(
                                                        text = mod.name,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                supportingContent = {
                                                    Text(
                                                        text = mod.content,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                trailingContent = {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ) {
                                                        Text(
                                                            text = if (usedBy > 0) "$usedBy 角色" else "未使用",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                },
                                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        haptics.tick()
                                                        editingModule = mod
                                                    }
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(80.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingModule) {
        PromptModuleEditorDialog(
            initial = null,
            onSave = { mod ->
                onSaveModule(mod)
                creatingModule = false
            },
            onDelete = { creatingModule = false },
            onDismiss = { creatingModule = false }
        )
    }

    editingModule?.let { mod ->
        PromptModuleEditorDialog(
            initial = mod,
            onSave = { updated ->
                onSaveModule(updated)
                editingModule = null
            },
            onDelete = {
                onDeleteModule(mod.id)
                editingModule = null
            },
            onDismiss = { editingModule = null }
        )
    }
}

@Composable
fun PromptModuleEditorDialog(
    initial: PromptModuleEntity?,
    onSave: (PromptModuleEntity) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val isNew = initial == null
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var content by remember(initial?.id) { mutableStateOf(initial?.content.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "新建提示词模块" else "编辑模块") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("模块名称") },
                    placeholder = { Text("例如：仅用简体中文") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("简短说明（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("提示词内容") },
                    placeholder = { Text("你只能使用标准简体中文进行回复。") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            Row {
                if (!isNew && onDelete != null) {
                    TextButton(
                        onClick = {
                            haptics.reject()
                            onDelete()
                        }
                    ) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && content.isNotBlank(),
                onClick = {
                    haptics.confirm()
                    val now = System.currentTimeMillis()
                    onSave(
                        (initial ?: PromptModuleEntity(
                            id = "mod-${UUID.randomUUID()}",
                            name = "",
                            content = "",
                            createdAt = now
                        )).copy(
                            name = name.trim(),
                            description = description.trim(),
                            content = content.trim(),
                            updatedAt = now
                        )
                    )
                }
            ) {
                Text("保存")
            }
        }
    )
}

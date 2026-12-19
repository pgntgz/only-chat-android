package dev.onlychat.app.ui.assistants

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipDescription
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.RoleAvatarStorage
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val assistantJson = Json { ignoreUnknownKeys = true; isLenient = true }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AssistantDetailScreen(
    assistant: AssistantEntity?,
    allModules: List<PromptModuleEntity>,
    sortOrderForNew: Int,
    onSaveAssistant: (AssistantEntity) -> Unit,
    onDeleteAssistant: (String) -> Unit,
    onSaveNewModule: (PromptModuleEntity) -> Unit,
    onBack: () -> Unit
) {
    val isNew = assistant == null
    val initial = remember(assistant?.id) {
        val now = System.currentTimeMillis()
        assistant ?: AssistantEntity(
            id = "ast-${UUID.randomUUID()}",
            name = "",
            description = "",
            corePrompt = "",
            moduleIdsJson = "[]",
            sortOrder = sortOrderForNew,
            createdAt = now,
            updatedAt = now
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var description by remember(initial.id) { mutableStateOf(initial.description) }
    var corePrompt by remember(initial.id) { mutableStateOf(initial.corePrompt) }
    var avatarPath by remember(initial.id) { mutableStateOf(initial.avatarPath) }
    var attachedIds by remember(initial.id) {
        mutableStateOf(
            runCatching { assistantJson.decodeFromString<List<String>>(initial.moduleIdsJson) }
                .getOrDefault(emptyList())
        )
    }
    var isDraggingOverStack by remember { mutableStateOf(false) }
    var showCreateModule by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                RoleAvatarStorage.importAvatar(context, uri, initial.id)
                    .onSuccess { savedPath ->
                        if (avatarPath != null && avatarPath != savedPath) {
                            RoleAvatarStorage.deleteAvatar(avatarPath)
                        }
                        avatarPath = savedPath
                        haptics.confirm()
                    }
            }
        }
    }

    val moduleMap = remember(allModules) { allModules.associateBy { it.id } }
    val orderedAttachedModules = remember(attachedIds, moduleMap) {
        attachedIds.mapNotNull { moduleMap[it] }
    }
    val unattachedModules = remember(allModules, attachedIds) {
        val attachedSet = attachedIds.toSet()
        allModules.filterNot { it.id in attachedSet }
    }
    val assembledPreview = remember(corePrompt, orderedAttachedModules) {
        PromptAssembler.assemble(corePrompt, orderedAttachedModules)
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
                        text = if (isNew) "新建角色" else name.ifBlank { initial.name },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank(),
                        onClick = {
                            haptics.confirm()
                            val cleanIds = attachedIds.filter { it in moduleMap }
                            onSaveAssistant(
                                initial.copy(
                                    name = name.trim(),
                                    description = description.trim(),
                                    corePrompt = corePrompt.trim(),
                                    avatarPath = avatarPath,
                                    moduleIdsJson = assistantJson.encodeToString(cleanIds),
                                    updatedAt = System.currentTimeMillis()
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
            item(key = "basic") {
                SettingsGroup(title = "基本信息") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(28.dp))
                                        .clickable {
                                            haptics.tick()
                                            avatarPickerLauncher.launch(arrayOf("image/*"))
                                        }
                                ) {
                                    RoleAvatar(
                                        name = name.ifBlank { "助" },
                                        avatarPath = avatarPath,
                                        size = 56.dp
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "角色头像",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = {
                                                haptics.tick()
                                                avatarPickerLauncher.launch(arrayOf("image/*"))
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text("选择图片")
                                        }
                                        if (!avatarPath.isNullOrBlank()) {
                                            TextButton(
                                                onClick = {
                                                    haptics.tick()
                                                    RoleAvatarStorage.deleteAvatar(avatarPath)
                                                    avatarPath = null
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Text("恢复首字")
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("角色名称") },
                                placeholder = { Text("例如：技术翻译 / 代码审阅") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text("简介（可选）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            item(key = "core_prompt") {
                SettingsGroup(title = "核心提示词") {
                    item {
                        OutlinedTextField(
                            value = corePrompt,
                            onValueChange = { corePrompt = it },
                            placeholder = { Text("填写该角色专属的系统设定…（留空则仅使用下方挂载的模块）") },
                            minLines = 4,
                            maxLines = 12,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                    }
                }
            }

            item(key = "modules") {
                val dropCallback = remember(attachedIds) {
                    object : DragAndDropTarget {
                        override fun onEntered(event: DragAndDropEvent) {
                            isDraggingOverStack = true
                        }
                        override fun onExited(event: DragAndDropEvent) {
                            isDraggingOverStack = false
                        }
                        override fun onEnded(event: DragAndDropEvent) {
                            isDraggingOverStack = false
                        }
                        override fun onDrop(event: DragAndDropEvent): Boolean {
                            isDraggingOverStack = false
                            val clipData = event.toAndroidDragEvent().clipData ?: return false
                            if (clipData.itemCount <= 0) return false
                            val moduleId = clipData.getItemAt(0).text?.toString() ?: return false
                            if (moduleId.isNotBlank() && moduleId !in attachedIds) {
                                haptics.confirm()
                                attachedIds = attachedIds + moduleId
                            }
                            return true
                        }
                    }
                }
                SettingsGroup(title = "提示词模块（拖拽添加 · 长按移除）") {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDraggingOverStack) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isDraggingOverStack) 1.5.dp else 0.75.dp,
                                color = if (isDraggingOverStack) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .dragAndDropTarget(
                                    shouldStartDragAndDrop = { event ->
                                        event.mimeTypes().contains(ClipDescription.MIMETYPE_TEXT_PLAIN)
                                    },
                                    target = dropCallback
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (orderedAttachedModules.isEmpty()) {
                                    Text(
                                        text = if (isDraggingOverStack) "松手即可挂载到该角色"
                                        else "将下方模块拖入此区域，或轻点添加",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isDraggingOverStack) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                                    )
                                } else {
                                    orderedAttachedModules.forEachIndexed { idx, mod ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClick = {
                                                        haptics.reject()
                                                        attachedIds = attachedIds.filterNot { it == mod.id }
                                                    }
                                                )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${idx + 1}. ${mod.name}",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = mod.content,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    enabled = idx > 0,
                                                    onClick = {
                                                        haptics.tick()
                                                        val mutable = attachedIds.toMutableList()
                                                        val cur = mutable.indexOf(mod.id)
                                                        if (cur > 0) {
                                                            val tmp = mutable[cur - 1]
                                                            mutable[cur - 1] = mutable[cur]
                                                            mutable[cur] = tmp
                                                            attachedIds = mutable
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_arrow_upward),
                                                        contentDescription = "上移",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    enabled = idx < orderedAttachedModules.lastIndex,
                                                    onClick = {
                                                        haptics.tick()
                                                        val mutable = attachedIds.toMutableList()
                                                        val cur = mutable.indexOf(mod.id)
                                                        if (cur in 0 until mutable.lastIndex) {
                                                            val tmp = mutable[cur + 1]
                                                            mutable[cur + 1] = mutable[cur]
                                                            mutable[cur] = tmp
                                                            attachedIds = mutable
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_arrow_downward),
                                                        contentDescription = "下移",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "长按任意已挂载模块即可移除",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "按住拖入上方区域（或轻点添加）",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                unattachedModules.forEach { mod ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .dragAndDropSource(
                                                block = {
                                                    detectTapGestures(
                                                        onTap = {
                                                            haptics.confirm()
                                                            attachedIds = attachedIds + mod.id
                                                        },
                                                        onLongPress = {
                                                            haptics.longPress()
                                                            startTransfer(
                                                                DragAndDropTransferData(
                                                                    clipData = ClipData.newPlainText("module_id", mod.id)
                                                                )
                                                            )
                                                        }
                                                    )
                                                }
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_add),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = mod.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                AssistChip(
                                    onClick = {
                                        haptics.tick()
                                        showCreateModule = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_widgets),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text("新建模块") }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "preview") {
                SettingsGroup(title = "最终合成预览（${assembledPreview.length} 字符）") {
                    item {
                        Text(
                            text = assembledPreview.ifBlank { "当前未设置系统提示词" },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (assembledPreview.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                    }
                }
            }

            if (!isNew && initial.id != DEFAULT_ASSISTANT_ID && !initial.isDefault) {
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
                                    Text("删除角色", color = MaterialTheme.colorScheme.error)
                                },
                                supportingContent = {
                                    Text("该角色下的历史对话会安全保留并移至默认助手")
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
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCreateModule) {
        PromptModuleEditorDialog(
            initial = null,
            onSave = { newMod ->
                onSaveNewModule(newMod)
                attachedIds = attachedIds + newMod.id
                showCreateModule = false
            },
            onDismiss = { showCreateModule = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除「${initial.name}」？") },
            text = { Text("该角色下的所有历史对话不会被删除，而是自动归档回「默认助手」。") },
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
                        onDeleteAssistant(initial.id)
                        onBack()
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

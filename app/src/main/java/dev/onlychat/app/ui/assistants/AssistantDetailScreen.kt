package dev.onlychat.app.ui.assistants

import android.content.ClipData
import android.content.ClipDescription
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.chat.ModelPickerSheet
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.RoleAvatarStorage
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.policy.PolicyBottomSheet
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val assistantJson = Json { ignoreUnknownKeys = true; isLenient = true }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AssistantDetailScreen(
    assistant: AssistantEntity?,
    allModules: List<PromptModuleEntity>,
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    currentProvider: ProviderEntity?,
    currentModel: ModelPresetEntity?,
    currentSessionPolicy: ApiPolicy,
    sortOrderForNew: Int,
    avatarShapeOverride: M3EShapePreset? = null,
    onAvatarShapeChange: (assistantId: String, M3EShapePreset?) -> Unit = { _, _ -> },
    onToggleModelFavorite: (String, Boolean) -> Unit,
    onGenerateDescription: suspend (name: String, corePrompt: String) -> Result<String>,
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
    val snackbarHostState = remember { SnackbarHostState() }

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var description by remember(initial.id) { mutableStateOf(initial.description) }
    var corePrompt by remember(initial.id) { mutableStateOf(initial.corePrompt) }
    var corePromptExpanded by remember(initial.id) { mutableStateOf(false) }
    var avatarPath by remember(initial.id) { mutableStateOf(initial.avatarPath) }
    var selectedShape by remember(initial.id, avatarShapeOverride) { mutableStateOf(avatarShapeOverride) }
    var defaultProviderId by remember(initial.id) { mutableStateOf(initial.defaultProviderId) }
    var defaultModelId by remember(initial.id) { mutableStateOf(initial.defaultModelId) }
    var defaultPolicy by remember(initial.id) {
        mutableStateOf(
            if (initial.defaultPolicyJson.isBlank() || initial.defaultPolicyJson == "{}") {
                ApiPolicy()
            } else {
                runCatching { assistantJson.decodeFromString<ApiPolicy>(initial.defaultPolicyJson) }
                    .getOrDefault(ApiPolicy())
            }
        )
    }
    var attachedIds by remember(initial.id) {
        mutableStateOf(
            runCatching { assistantJson.decodeFromString<List<String>>(initial.moduleIdsJson) }
                .getOrDefault(emptyList())
        )
    }
    var isDraggingOverStack by remember { mutableStateOf(false) }
    var isGeneratingDesc by remember { mutableStateOf(false) }
    var showCreateModule by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showPolicySheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectedDefaultModel = remember(models, defaultModelId) {
        defaultModelId?.let { id -> models.firstOrNull { it.id == id } }
    }
    val selectedDefaultProvider = remember(providers, defaultProviderId, selectedDefaultModel) {
        defaultProviderId?.let { id -> providers.firstOrNull { it.id == id } }
            ?: selectedDefaultModel?.let { m -> providers.firstOrNull { it.id == m.providerId } }
    }
    val selectedDefaultProviderType = remember(selectedDefaultProvider?.type) {
        selectedDefaultProvider?.let {
            runCatching { ProviderType.valueOf(it.type) }.getOrNull()
        } ?: ProviderType.OPENAI_COMPAT
    }
    val defaultPolicyChips = remember(defaultPolicy, selectedDefaultProviderType) {
        defaultPolicy.summaryChips(selectedDefaultProviderType)
    }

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
                            onAvatarShapeChange(initial.id, selectedShape)
                            onSaveAssistant(
                                initial.copy(
                                    name = name.trim(),
                                    description = description.trim(),
                                    corePrompt = corePrompt.trim(),
                                    avatarPath = avatarPath,
                                    defaultProviderId = defaultProviderId,
                                    defaultModelId = defaultModelId,
                                    defaultPolicyJson = assistantJson.encodeToString(defaultPolicy),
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
                                        assistantId = initial.id,
                                        shapeOverride = selectedShape,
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
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "头像几何轮廓（当前：${selectedShape?.label ?: "跟随全局默认"}）",
                                    style = MaterialTheme.typography.labelMediumEmphasized,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            selectedShape = null
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selectedShape == null) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(
                                            if (selectedShape == null) 1.5.dp else 0.5.dp,
                                            if (selectedShape == null) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Text(
                                            text = "默认",
                                            style = MaterialTheme.typography.labelSmallEmphasized,
                                            color = if (selectedShape == null) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                    M3EShapePreset.entries.forEach { preset ->
                                        val isPicked = selectedShape == preset
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                selectedShape = preset
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isPicked) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(
                                                if (isPicked) 1.5.dp else 0.5.dp,
                                                if (isPicked) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(preset.toComposeShape())
                                                        .background(
                                                            if (isPicked) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.secondaryContainer
                                                        )
                                                )
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isPicked) MaterialTheme.colorScheme.onPrimaryContainer
                                                    else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = description,
                                    onValueChange = { description = it },
                                    label = { Text("简介（可选）") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    enabled = !isGeneratingDesc && (assembledPreview.isNotBlank() || corePrompt.isNotBlank()),
                                    onClick = {
                                        haptics.tick()
                                        isGeneratingDesc = true
                                        scope.launch {
                                            onGenerateDescription(name, assembledPreview.ifBlank { corePrompt })
                                                .onSuccess { generated ->
                                                    description = generated
                                                    haptics.confirm()
                                                }
                                                .onFailure { err ->
                                                    snackbarHostState.showSnackbar("生成简介失败：${err.message ?: "未知错误"}")
                                                }
                                            isGeneratingDesc = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    if (isGeneratingDesc) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_auto_awesome),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text("生成")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "preset") {
                SettingsGroup(title = "默认模型与策略预设") {
                    item {
                        ListItem(
                            leadingContent = {
                                if (selectedDefaultModel != null) {
                                    BrandBadge(
                                        modelId = selectedDefaultModel.baseModelId,
                                        providerType = selectedDefaultProviderType,
                                        providerName = selectedDefaultProvider?.name,
                                        size = 24.dp
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_smart_toy),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            },
                            headlineContent = { Text("默认模型") },
                            supportingContent = {
                                Text(
                                    text = if (selectedDefaultModel != null) {
                                        "${selectedDefaultModel.displayName} (${selectedDefaultProvider?.name ?: "未知服务商"})"
                                    } else {
                                        "未指定（跟随当前对话模型）"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                if (selectedDefaultModel != null) {
                                    IconButton(
                                        onClick = {
                                            haptics.tick()
                                            defaultProviderId = null
                                            defaultModelId = null
                                        }
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = "清除默认模型",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_chevron_right),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick()
                                    showModelPicker = true
                                }
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tune),
                                    contentDescription = null,
                                    tint = if (defaultPolicyChips.isNotEmpty()) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            headlineContent = { Text("默认 API 策略") },
                            supportingContent = {
                                Text(
                                    text = if (defaultPolicyChips.isNotEmpty()) {
                                        defaultPolicyChips.joinToString(" · ")
                                    } else {
                                        "未覆盖（继承服务商与模型默认）"
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick()
                                    showPolicySheet = true
                                }
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_bolt),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            headlineContent = {
                                Text("一键套用当前对话预设", color = MaterialTheme.colorScheme.primary)
                            },
                            supportingContent = {
                                val modelLabel = currentModel?.displayName ?: "未选模型"
                                Text("复制当前模型（$modelLabel）与会话策略到此角色")
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.confirm()
                                    defaultProviderId = currentProvider?.id
                                    defaultModelId = currentModel?.id
                                    defaultPolicy = currentSessionPolicy
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已套用当前对话预设，点击右上角「保存」生效")
                                    }
                                }
                        )
                    }
                }
            }

            item(key = "core_prompt") {
                val chevronRotation by animateFloatAsState(
                    targetValue = if (corePromptExpanded) 180f else 0f,
                    animationSpec = Motion.spatialDefault(),
                    label = "corePromptChevron"
                )
                SettingsGroup(title = "核心提示词") {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(Motion.spatialDefault())
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        corePromptExpanded = !corePromptExpanded
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (corePromptExpanded) "点击收起编辑区" else "点击展开编辑",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = "${corePrompt.length} 字",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (!corePromptExpanded) {
                                        Text(
                                            text = corePrompt.trim().ifBlank { "留空则仅使用下方挂载的提示词模块" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_expand_more),
                                    contentDescription = if (corePromptExpanded) "收起" else "展开",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                            AnimatedVisibility(
                                visible = corePromptExpanded,
                                enter = expandVertically(Motion.expressiveDefault()) + fadeIn(Motion.effectsDefault()),
                                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
                            ) {
                                OutlinedTextField(
                                    value = corePrompt,
                                    onValueChange = { corePrompt = it },
                                    placeholder = { Text("填写该角色专属的系统设定…（留空则仅使用下方挂载的模块）") },
                                    minLines = 5,
                                    maxLines = 14,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                                )
                            }
                        }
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
                val stackBg by animateColorAsState(
                    targetValue = if (isDraggingOverStack) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = Motion.effectsFast(),
                    label = "moduleStackBg"
                )
                val stackBorderColor by animateColorAsState(
                    targetValue = if (isDraggingOverStack) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    },
                    animationSpec = Motion.effectsFast(),
                    label = "moduleStackBorder"
                )
                val stackBorderWidth by animateDpAsState(
                    targetValue = if (isDraggingOverStack) 2.dp else 0.75.dp,
                    animationSpec = Motion.spatialFast(),
                    label = "moduleStackBorderW"
                )
                val stackScale by animateFloatAsState(
                    targetValue = if (isDraggingOverStack) 1.015f else 1f,
                    animationSpec = Motion.expressiveFast(),
                    label = "moduleStackScale"
                )
                SettingsGroup(title = "提示词模块（拖拽添加 · 长按移除）") {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = stackBg,
                            border = BorderStroke(width = stackBorderWidth, color = stackBorderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .graphicsLayer {
                                    scaleX = stackScale
                                    scaleY = stackScale
                                }
                                .animateContentSize(Motion.expressiveDefault())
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
                                    .padding(10.dp)
                                    .animateContentSize(Motion.expressiveDefault()),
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
                                        key(mod.id) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .animateContentSize(Motion.spatialDefault())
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
                                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        AnimatedContent(
                                                            targetState = idx + 1,
                                                            transitionSpec = {
                                                                (slideInVertically(Motion.spatialFast()) { it / 2 } + fadeIn(Motion.effectsFast())) togetherWith
                                                                    (slideOutVertically(Motion.spatialFast()) { -it / 2 } + fadeOut(Motion.effectsFast()))
                                                            },
                                                            label = "modIndex"
                                                        ) { num ->
                                                            Text(
                                                                text = "$num",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = mod.name,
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
                                            .clickable {
                                                haptics.confirm()
                                                attachedIds = attachedIds + mod.id
                                            }
                                            .dragAndDropSource(
                                                transferData = {
                                                    DragAndDropTransferData(
                                                        clipData = ClipData.newPlainText("module_id", mod.id)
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

    if (showModelPicker) {
        ModelPickerSheet(
            providers = providers,
            models = models,
            activeProvider = selectedDefaultProvider,
            activeModel = selectedDefaultModel,
            onSelectModel = { prov, mod ->
                defaultProviderId = prov.id
                defaultModelId = mod.id
            },
            onToggleFavorite = onToggleModelFavorite,
            onManageProviders = {},
            onDismiss = { showModelPicker = false }
        )
    }

    if (showPolicySheet) {
        PolicyBottomSheet(
            activeProvider = selectedDefaultProvider ?: currentProvider,
            activeModel = selectedDefaultModel ?: currentModel,
            currentPolicy = defaultPolicy,
            onSavePolicy = { defaultPolicy = it },
            onDismiss = { showPolicySheet = false }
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

package dev.onlychat.app.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.prefs.CompactPromptPresets
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.OnlyChatDropdownMenu
import dev.onlychat.app.ui.common.rememberHaptics

enum class CompactionVerbosity(
    val label: String,
    val instruction: String
) {
    BRIEF("极简", "篇幅要求：极度精简，控制在 250 字以内，仅列出最关键的结论、事实与待办要点。"),
    STANDARD("标准", "篇幅要求：适中详略得当，控制在 600 字左右，保留重要上下文、约定与进展。"),
    DETAILED("详细", "篇幅要求：尽可能完整保留细节、设定、关键原话、代码路径与因果关系，可分段详述。")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompactionSheet(
    defaultPrompt: String,
    activeTurnsCount: Int,
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    initialProvider: ProviderEntity?,
    initialModel: ModelPresetEntity?,
    onStartCompact: (
        prompt: String,
        saveAsDefault: Boolean,
        verbosity: CompactionVerbosity,
        providerId: String?,
        modelId: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var promptDraft by remember(defaultPrompt) { mutableStateOf(defaultPrompt) }
    var saveAsDefault by remember { mutableStateOf(false) }
    var verbosity by remember { mutableStateOf(CompactionVerbosity.STANDARD) }
    var selectedProviderId by remember(initialProvider?.id) { mutableStateOf(initialProvider?.id) }
    var selectedModelId by remember(initialModel?.id) { mutableStateOf(initialModel?.id) }
    var showModelMenu by remember { mutableStateOf(false) }

    val configuredProviders = remember(providers) {
        providers.filter { it.enabled && it.apiKey.isNotBlank() }.ifEmpty { providers }
    }
    val providerMap = remember(providers) { providers.associateBy { it.id } }
    val selectableModels = remember(models, configuredProviders) {
        val allowedIds = configuredProviders.map { it.id }.toSet()
        models.filter { it.providerId in allowedIds }.ifEmpty { models }
    }
    val selectedModel = remember(selectedModelId, selectableModels) {
        selectableModels.firstOrNull { it.id == selectedModelId } ?: initialModel
    }
    val selectedProvider = remember(selectedProviderId, selectedModel, providerMap) {
        selectedModel?.let { providerMap[it.providerId] }
            ?: selectedProviderId?.let { providerMap[it] }
            ?: initialProvider
    }
    val selectedProviderType = remember(selectedProvider?.type) {
        selectedProvider?.let { runCatching { ProviderType.valueOf(it.type) }.getOrNull() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_compress),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "压缩当前上下文",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "将当前有效上下文（约 $activeTurnsCount 条消息）生成摘要检查点；原历史完整保留，生成后可随时查看、编辑或删除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Model picker for compaction
            Text(
                text = "压缩所用模型",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                Surface(
                    onClick = {
                        haptics.tick()
                        showModelMenu = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BrandBadge(
                            modelId = selectedModel?.baseModelId,
                            providerType = selectedProviderType,
                            providerName = selectedProvider?.name,
                            size = 20.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedModel?.displayName ?: "使用当前对话模型",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedProvider?.name ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_expand_more),
                            contentDescription = "选择模型",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                OnlyChatDropdownMenu(
                    expanded = showModelMenu,
                    onDismissRequest = { showModelMenu = false }
                ) {
                    selectableModels.forEach { m ->
                        val p = providerMap[m.providerId]
                        val pType = p?.let { runCatching { ProviderType.valueOf(it.type) }.getOrNull() }
                        DropdownMenuItem(
                            leadingIcon = {
                                BrandBadge(
                                    modelId = m.baseModelId,
                                    providerType = pType,
                                    providerName = p?.name,
                                    size = 18.dp
                                )
                            },
                            text = {
                                Column {
                                    Text(m.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (p != null) {
                                        Text(
                                            p.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            onClick = {
                                haptics.tick()
                                selectedProviderId = m.providerId
                                selectedModelId = m.id
                                showModelMenu = false
                            }
                        )
                    }
                }
            }

            // Verbosity selector
            Text(
                text = "压缩详略程度",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactionVerbosity.entries.forEach { level ->
                    FilterChip(
                        selected = verbosity == level,
                        onClick = {
                            haptics.tick()
                            verbosity = level
                        },
                        label = { Text(level.label) }
                    )
                }
            }

            Text(
                text = "压缩提示词预设（可自由修改）",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactPromptPresets.ALL.forEach { preset ->
                    FilterChip(
                        selected = promptDraft.trim() == preset.prompt.trim(),
                        onClick = {
                            haptics.tick()
                            promptDraft = preset.prompt
                        },
                        label = { Text(preset.name) }
                    )
                }
            }

            OutlinedTextField(
                value = promptDraft,
                onValueChange = { promptDraft = it },
                label = { Text("本次压缩提示词") },
                minLines = 4,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = saveAsDefault,
                    onCheckedChange = {
                        haptics.tick()
                        saveAsDefault = it
                    }
                )
                Text(
                    text = "同时保存为默认压缩提示词",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    haptics.confirm()
                    onStartCompact(
                        promptDraft.trim(),
                        saveAsDefault,
                        verbosity,
                        selectedProvider?.id,
                        selectedModel?.id
                    )
                    onDismiss()
                },
                enabled = promptDraft.isNotBlank() && activeTurnsCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_compress),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("生成上下文压缩摘要")
            }
        }
    }
}

@Composable
fun EditCompactionDialog(
    initialText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var text by remember(initialText) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("查看与编辑压缩摘要") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 6,
                maxLines = 16,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    haptics.confirm()
                    onSave(text.trim())
                    onDismiss()
                },
                enabled = text.isNotBlank()
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.model.ConversationPromptOverride
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.ui.common.SettingsGroup
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SystemPromptDialog(
    initialPrompt: String,
    initialOverride: ConversationPromptOverride = ConversationPromptOverride(),
    assistant: AssistantEntity? = null,
    allModules: List<PromptModuleEntity> = emptyList(),
    assistantModuleIds: List<String> = emptyList(),
    onSave: (legacyPrompt: String, override: ConversationPromptOverride) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var legacyPrompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var disabledIds by remember(initialOverride) { mutableStateOf(initialOverride.disabledModuleIds) }
    var addedIds by remember(initialOverride) { mutableStateOf(initialOverride.addedModuleIds) }
    var extraPrompt by remember(initialOverride) { mutableStateOf(initialOverride.extraPrompt) }
    var disableAssistantCore by remember(initialOverride) { mutableStateOf(initialOverride.disableAssistantCore) }
    var previewExpanded by remember { mutableStateOf(false) }

    val moduleMap = remember(allModules) { allModules.associateBy { it.id } }
    val inheritedModules = remember(assistantModuleIds, moduleMap) {
        assistantModuleIds.mapNotNull { moduleMap[it] }
    }
    val addedModules = remember(addedIds, moduleMap) {
        addedIds.mapNotNull { moduleMap[it] }
    }
    val availableToAdd = remember(allModules, assistantModuleIds, addedIds) {
        val occupied = (assistantModuleIds + addedIds).toSet()
        allModules.filterNot { it.id in occupied }
    }

    val currentOverride = remember(disabledIds, addedIds, extraPrompt, disableAssistantCore) {
        ConversationPromptOverride(
            disabledModuleIds = disabledIds,
            addedModuleIds = addedIds,
            extraPrompt = extraPrompt.trim(),
            disableAssistantCore = disableAssistantCore
        )
    }

    val assembledPreview = remember(legacyPrompt, assistant, moduleMap, assistantModuleIds, currentOverride) {
        PromptAssembler.resolveEffectivePrompt(
            conversationOverride = legacyPrompt,
            assistant = assistant,
            moduleMap = moduleMap,
            moduleIds = assistantModuleIds,
            promptOverride = currentOverride
        )
    }

    val hasAnyCustomization = legacyPrompt.isNotBlank() || currentOverride.isCustomized

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "关闭",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    title = { Text("本对话系统提示词") },
                    actions = {
                        if (hasAnyCustomization) {
                            TextButton(
                                onClick = {
                                    haptics.reject()
                                    legacyPrompt = ""
                                    disabledIds = emptyList()
                                    addedIds = emptyList()
                                    extraPrompt = ""
                                    disableAssistantCore = false
                                }
                            ) {
                                Text("恢复继承")
                            }
                        }
                        TextButton(
                            onClick = {
                                haptics.confirm()
                                onSave(legacyPrompt, currentOverride)
                                onDismiss()
                            }
                        ) {
                            Text("保存")
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Info banner
                item(key = "banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (assistant != null) {
                                "归属角色「${assistant.name}」。这里的模块增删与补充指令仅对本对话生效，不会修改角色本身。"
                            } else {
                                "在这里可以自由增减本对话挂载的提示词模块或补充临时指令。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Legacy full-override warning if present
                if (legacyPrompt.isNotBlank()) {
                    item(key = "legacy_override") {
                        SettingsGroup(title = "旧版全量覆写提示词") {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "该对话此前设置了整段覆写提示词，会替代角色核心提示词。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = legacyPrompt,
                                        onValueChange = { legacyPrompt = it },
                                        minLines = 3,
                                        maxLines = 8,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    TextButton(
                                        onClick = {
                                            haptics.tick()
                                            legacyPrompt = ""
                                        }
                                    ) {
                                        Text("清除全量覆写，恢复继承角色核心")
                                    }
                                }
                            }
                        }
                    }
                } else if (assistant != null && assistant.corePrompt.isNotBlank()) {
                    // Toggle assistant core prompt
                    item(key = "assistant_core") {
                        SettingsGroup(title = "角色核心提示词") {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.tick()
                                            disableAssistantCore = !disableAssistantCore
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (!disableAssistantCore) "已启用角色核心设定" else "已在本对话禁用角色核心",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (!disableAssistantCore) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = assistant.corePrompt.trim(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textDecoration = if (disableAssistantCore) TextDecoration.LineThrough else null
                                        )
                                    }
                                    Switch(
                                        checked = !disableAssistantCore,
                                        onCheckedChange = { enabled ->
                                            haptics.tick()
                                            disableAssistantCore = !enabled
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Inherited assistant modules (can be quickly toggled OFF/ON for this conversation!)
                if (inheritedModules.isNotEmpty()) {
                    item(key = "inherited_modules") {
                        SettingsGroup(title = "角色自带模块（点击可在本对话临时关闭）") {
                            inheritedModules.forEach { mod ->
                                item {
                                    val isDisabled = mod.id in disabledIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                haptics.tick()
                                                disabledIds = if (isDisabled) {
                                                    disabledIds.filterNot { it == mod.id }
                                                } else {
                                                    disabledIds + mod.id
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = mod.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                else MaterialTheme.colorScheme.onSurface,
                                                textDecoration = if (isDisabled) TextDecoration.LineThrough else null,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = mod.description.ifBlank { mod.content },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = !isDisabled,
                                            onCheckedChange = { enabled ->
                                                haptics.tick()
                                                disabledIds = if (enabled) {
                                                    disabledIds.filterNot { it == mod.id }
                                                } else if (mod.id !in disabledIds) {
                                                    disabledIds + mod.id
                                                } else disabledIds
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Conversation-specific added modules + quick add from library
                item(key = "extra_modules") {
                    SettingsGroup(title = "本对话额外模块（快速增减）") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (addedModules.isNotEmpty()) {
                                    Text(
                                        text = "已为本对话追加（点 × 移除）",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        addedModules.forEach { mod ->
                                            FilterChip(
                                                selected = true,
                                                onClick = {
                                                    haptics.reject()
                                                    addedIds = addedIds.filterNot { it == mod.id }
                                                },
                                                label = { Text(mod.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                trailingIcon = {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_close),
                                                        contentDescription = "移除",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }

                                if (availableToAdd.isNotEmpty()) {
                                    Text(
                                        text = "点击快速挂载到本对话",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        availableToAdd.forEach { mod ->
                                            AssistChip(
                                                onClick = {
                                                    haptics.confirm()
                                                    addedIds = addedIds + mod.id
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_add),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(mod.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            )
                                        }
                                    }
                                } else if (addedModules.isEmpty()) {
                                    Text(
                                        text = "暂无更多可挂载的提示词模块（可在「角色与提示词」中新建模块）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Conversation extra prompt instruction (appended)
                item(key = "extra_prompt") {
                    SettingsGroup(title = "本对话临时补充指令（追加在末尾）") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = extraPrompt,
                                    onValueChange = { extraPrompt = it },
                                    placeholder = { Text("例如：本次讨论聚焦 Linux 6.12 内核驱动，请用要点列出…") },
                                    minLines = 3,
                                    maxLines = 8,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "不会覆盖角色原有设定，自动拼接在生效模块之后。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Collapsible final assembled preview
                item(key = "preview") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        previewExpanded = !previewExpanded
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_visibility),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "最终发送的系统提示词预览",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${assembledPreview.length} 字",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(
                                visible = previewExpanded,
                                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
                            ) {
                                Text(
                                    text = assembledPreview.ifBlank { "（空：本次请求不发送 system prompt）" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

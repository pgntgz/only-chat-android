package dev.onlychat.app.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.SegmentedChoice
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.markdown.FormattedTitleText

enum class ConversationTransferAction(val label: String, val description: String) {
    MOVE("移动到角色", "保留当前对话，仅变更其所属角色与默认提示词归属"),
    COPY("复制到角色", "保留原对话不动，在目标角色下创建一份完整副本")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferConversationSheet(
    conversationTitle: String,
    currentAssistantId: String,
    assistants: List<AssistantEntity>,
    convCountByAssistant: Map<String, Int>,
    initialAction: ConversationTransferAction = ConversationTransferAction.MOVE,
    onConfirmMove: (targetAssistantId: String) -> Unit,
    onConfirmCopy: (targetAssistantId: String, keepPromptOverride: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var action by remember { mutableStateOf(initialAction) }
    var keepPromptOverride by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(assistants, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) assistants
        else assistants.filter {
            it.name.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.corePrompt.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "转移 / 复制对话",
                        style = MaterialTheme.typography.titleLarge
                    )
                    FormattedTitleText(
                        text = conversationTitle.ifBlank { "未命名对话" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "关闭",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            SegmentedChoice(
                options = ConversationTransferAction.entries.map { it to it.label },
                selected = action,
                onSelect = {
                    haptics.tick()
                    action = it
                }
            )
            Text(
                text = action.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            if (action == ConversationTransferAction.COPY) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                keepPromptOverride = !keepPromptOverride
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "保留原对话提示词覆写",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (keepPromptOverride) "复制后保留本对话原有模块增删与自定义提示词"
                                else "复制后自动继承目标角色的系统提示词与模块",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = keepPromptOverride,
                            onCheckedChange = {
                                haptics.tick()
                                keepPromptOverride = it
                            }
                        )
                    }
                }
            }

            if (assistants.size > 4) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索目标角色名称或简介…") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "清除",
                                    modifier = Modifier.size(20.dp)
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { assistant ->
                    val isCurrent = assistant.id == currentAssistantId
                    val count = convCountByAssistant[assistant.id] ?: 0
                    val enabled = action == ConversationTransferAction.COPY || !isCurrent
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabled) {
                                haptics.confirm()
                                when (action) {
                                    ConversationTransferAction.MOVE -> onConfirmMove(assistant.id)
                                    ConversationTransferAction.COPY -> onConfirmCopy(assistant.id, keepPromptOverride)
                                }
                                onDismiss()
                            }
                    ) {
                        ListItem(
                            leadingContent = {
                                RoleAvatar(
                                    name = assistant.name,
                                    avatarPath = assistant.avatarPath,
                                    size = 36.dp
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
                                val desc = assistant.description.ifBlank {
                                    assistant.corePrompt.lineSequence().firstOrNull().orEmpty()
                                }
                                Text(
                                    text = if (desc.isNotBlank()) "$count 条对话 · $desc" else "$count 条对话",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (action == ConversationTransferAction.COPY) "当前 · 可复制" else "当前角色",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        painter = painterResource(
                                            if (action == ConversationTransferAction.COPY) R.drawable.ic_copy
                                            else R.drawable.ic_chevron_right
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "没有匹配的角色",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.size(2.dp))
        }
    }
}

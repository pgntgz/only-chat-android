package dev.onlychat.app.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import dev.onlychat.app.ui.common.rememberHaptics

@Immutable
data class MessageActionTarget(
    val nodeId: String,
    val variantId: String,
    val isUser: Boolean,
    val text: String,
    val isBookmarked: Boolean,
    val attachmentCount: Int = 0,
    val wireTraceJson: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    target: MessageActionTarget,
    isAnyStreaming: Boolean,
    onEdit: () -> Unit,
    onRegenerate: (() -> Unit)?,
    onBranch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onInspectWire: (() -> Unit)?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (target.isUser) "用户消息" else "AI 回复",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Text(
                text = target.text.replace('\n', ' ').ifBlank {
                    if (target.attachmentCount > 0) "（含 ${target.attachmentCount} 个附件）" else "（空消息）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )

            Spacer(Modifier.height(4.dp))

            ActionRow(
                iconRes = R.drawable.ic_edit,
                label = if (target.isUser) "编辑 / 重发" else "编辑回复内容",
                onClick = {
                    haptics.tick()
                    onDismiss()
                    onEdit()
                }
            )
            if (onRegenerate != null) {
                ActionRow(
                    iconRes = R.drawable.ic_refresh,
                    label = "重新生成",
                    enabled = !isAnyStreaming,
                    onClick = {
                        haptics.tick()
                        onDismiss()
                        onRegenerate()
                    }
                )
            }
            ActionRow(
                iconRes = R.drawable.ic_branch,
                label = "从此处建立分支",
                enabled = !isAnyStreaming,
                onClick = {
                    haptics.tick()
                    onDismiss()
                    onBranch()
                }
            )
            ActionRow(
                iconRes = if (target.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                label = if (target.isBookmarked) "取消收藏" else "加入收藏",
                tintPrimary = target.isBookmarked,
                onClick = {
                    haptics.toggle(!target.isBookmarked)
                    onDismiss()
                    onToggleBookmark()
                }
            )
            ActionRow(
                iconRes = R.drawable.ic_copy,
                label = "复制全文",
                onClick = {
                    haptics.confirm()
                    onDismiss()
                    onCopy()
                }
            )
            ActionRow(
                iconRes = R.drawable.ic_share,
                label = "分享",
                onClick = {
                    haptics.tick()
                    onDismiss()
                    onShare()
                }
            )
            if (onInspectWire != null) {
                ActionRow(
                    iconRes = R.drawable.ic_info,
                    label = "查看实际请求",
                    onClick = {
                        haptics.tick()
                        onDismiss()
                        onInspectWire()
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            ActionRow(
                iconRes = R.drawable.ic_delete,
                label = "删除此消息",
                destructive = true,
                enabled = !isAnyStreaming,
                onClick = {
                    haptics.reject()
                    onDismiss()
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun ActionRow(
    iconRes: Int,
    label: String,
    enabled: Boolean = true,
    tintPrimary: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        destructive -> MaterialTheme.colorScheme.error
        tintPrimary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.0f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor
            )
        }
    }
}

/**
 * Full-width, IME-aware bottom sheet editor replacing the cramped AlertDialog.
 * For user messages, offers safe non-destructive "分支并重发（推荐）" alongside
 * "仅保存" and "覆盖并重发", and preserves attached images/files cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditMessageDialog(
    target: MessageActionTarget,
    isAnyStreaming: Boolean,
    onSaveOnly: (String) -> Unit,
    onSaveAndResend: (String) -> Unit,
    onBranchAndResend: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember(target.variantId) { mutableStateOf(target.text) }
    val canSubmit = text.isNotBlank() || target.attachmentCount > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (target.isUser) "编辑用户消息" else "编辑 AI 回复",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }

            if (target.attachmentCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_description),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "包含 ${target.attachmentCount} 个附件（保存与重发均会自动保留）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("输入消息内容…") },
                minLines = 5,
                maxLines = 12,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (target.isUser) {
                Button(
                    enabled = canSubmit && !isAnyStreaming,
                    onClick = {
                        haptics.confirm()
                        onBranchAndResend(text.trim())
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_branch),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("分支并重发（保留原对话）")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = canSubmit,
                        onClick = {
                            haptics.confirm()
                            onSaveOnly(text.trim())
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("仅保存")
                    }
                    OutlinedButton(
                        enabled = canSubmit && !isAnyStreaming,
                        onClick = {
                            haptics.confirm()
                            onSaveAndResend(text.trim())
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("覆盖并重发")
                    }
                }
                Text(
                    text = "提示：「覆盖并重发」会删除本条消息之后的所有楼层；不确定时建议使用「分支并重发」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Button(
                    enabled = canSubmit,
                    onClick = {
                        haptics.confirm()
                        onSaveOnly(text.trim())
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存修改")
                }
            }
        }
    }
}

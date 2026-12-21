package dev.onlychat.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.onlychat.app.data.backup.OcbConflictStrategy
import dev.onlychat.app.data.backup.OcbScanResult
import dev.onlychat.app.ui.theme.rememberCodeTextStyle

data class OcbExportFormState(
    val includeSecrets: Boolean = false,
    val includeWireTraces: Boolean = false,
    val includeAttachments: Boolean = true,
    val includeAvatars: Boolean = true,
    val encrypted: Boolean = false,
    val passphrase: String = ""
)

@Composable
fun OcbExportDialog(
    onDismiss: () -> Unit,
    onConfirm: (OcbExportFormState) -> Unit
) {
    var includeSecrets by remember { mutableStateOf(false) }
    var includeWireTraces by remember { mutableStateOf(false) }
    var includeAttachments by remember { mutableStateOf(true) }
    var includeAvatars by remember { mutableStateOf(true) }
    var encrypted by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    val effectiveEncrypted = encrypted || includeSecrets
    val passValid = !effectiveEncrypted || (passphrase.length >= 6 && passphrase == confirmPass)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出 OnlyChat 备份（OCB v2）") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ToggleRow(
                    title = "包含 API 密钥与敏感配置",
                    subtitle = "开启后将自动启用 OCBE 强加密（Argon2id + AES-256-GCM）",
                    checked = includeSecrets,
                    onCheckedChange = {
                        includeSecrets = it
                        if (it) encrypted = true
                    }
                )
                ToggleRow(
                    title = "启用 OCBE 文件加密",
                    subtitle = if (includeSecrets) "包含密钥时强制加密" else "生成 .onlychat.ocbe 流式加密备份",
                    checked = effectiveEncrypted,
                    enabled = !includeSecrets,
                    onCheckedChange = { encrypted = it }
                )
                if (effectiveEncrypted) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("加密口令（至少 6 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("再次确认口令") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = confirmPass.isNotEmpty() && passphrase != confirmPass,
                        supportingText = if (confirmPass.isNotEmpty() && passphrase != confirmPass) {
                            { Text("两次输入的口令不一致") }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ToggleRow(
                    title = "包含聊天附件",
                    subtitle = "按 SHA-256 内容寻址去重打包",
                    checked = includeAttachments,
                    onCheckedChange = { includeAttachments = it }
                )
                ToggleRow(
                    title = "包含角色头像",
                    subtitle = "打包自定义头像文件",
                    checked = includeAvatars,
                    onCheckedChange = { includeAvatars = it }
                )
                ToggleRow(
                    title = "包含原始请求日志（wireTrace）",
                    subtitle = "默认关闭以减小体积；开启后仍会强制二次脱敏",
                    checked = includeWireTraces,
                    onCheckedChange = { includeWireTraces = it }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(
                enabled = passValid,
                onClick = {
                    onConfirm(
                        OcbExportFormState(
                            includeSecrets = includeSecrets,
                            includeWireTraces = includeWireTraces,
                            includeAttachments = includeAttachments,
                            includeAvatars = includeAvatars,
                            encrypted = effectiveEncrypted,
                            passphrase = if (effectiveEncrypted) passphrase else ""
                        )
                    )
                }
            ) {
                Text(if (effectiveEncrypted) "选择保存位置（.ocbe）" else "选择保存位置（.zip）")
            }
        }
    )
}

@Composable
fun OcbPassphraseDialog(
    fileName: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解密 OCBE 备份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "文件：$fileName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("请输入备份口令") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = !errorMessage.isNullOrBlank(),
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(
                enabled = passphrase.isNotEmpty(),
                onClick = { onConfirm(passphrase) }
            ) {
                Text("解密并预扫描")
            }
        }
    )
}

@Composable
fun OcbRestorePreviewDialog(
    scan: OcbScanResult,
    onDismiss: () -> Unit,
    onConfirm: (strategy: OcbConflictStrategy, restorePrefs: Boolean) -> Unit
) {
    var strategy by remember { mutableStateOf(OcbConflictStrategy.SKIP_EXISTING) }
    var restorePrefs by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认恢复 OCB v2 备份") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SHA-256 完整性校验已通过（format v${scan.manifest.formatVersion}，DB v${scan.manifest.dbSchemaVersion}）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                StatLine("对话（新增 / 冲突）", "${scan.newConversations} / ${scan.conflictConversations}")
                StatLine("消息节点 / 变体", "${scan.manifest.counts.messageNodes} / ${scan.manifest.counts.messageVariants}")
                StatLine("角色（新增 / 冲突）", "${scan.newAssistants} / ${scan.conflictAssistants}")
                StatLine("服务商 / 模型", "${scan.manifest.counts.providers} / ${scan.manifest.counts.models}")
                StatLine("附件 / 头像", "${scan.manifest.counts.attachments} / ${scan.manifest.counts.avatars}")
                if (scan.missingMediaCount > 0) {
                    Text(
                        text = "提示：有 ${scan.missingMediaCount} 个媒体引用在归档中缺失。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Text(
                    text = "冲突处理策略",
                    style = MaterialTheme.typography.labelLarge
                )
                OcbConflictStrategy.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = strategy == option,
                            onClick = { strategy = option }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ToggleRow(
                    title = "同时恢复外观与排版偏好设置",
                    subtitle = "覆盖主题、配色、字体与阅读参数",
                    checked = restorePrefs,
                    onCheckedChange = { restorePrefs = it }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(onClick = { onConfirm(strategy, restorePrefs) }) {
                Text("开始单事务恢复")
            }
        }
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = rememberCodeTextStyle(fontSizeSp = 12f, lineHeightSp = 16f)
        )
    }
}

package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale

@Composable
fun ChatComposer(
    inputText: String,
    onInputChange: (String) -> Unit,
    isStreaming: Boolean,
    thinkingLabel: String,
    thinkingActive: Boolean,
    onCycleThinking: () -> Unit,
    webSearchActive: Boolean,
    onToggleWebSearch: () -> Unit,
    routingLabel: String?,
    routingActive: Boolean,
    onCycleRouting: (() -> Unit)?,
    hasSystemPromptOverride: Boolean,
    onOpenSystemPrompt: () -> Unit,
    onOpenPolicy: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val sendInteraction = remember { MutableInteractionSource() }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 2.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        placeholder = { Text("发消息…") },
                        maxLines = 6,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    AnimatedContent(
                        targetState = isStreaming,
                        transitionSpec = {
                            (scaleIn(Motion.expressiveFast()) + fadeIn(Motion.effectsFast())) togetherWith
                                (scaleOut(Motion.expressiveFast()) + fadeOut(Motion.effectsFast()))
                        },
                        label = "sendStopToggle",
                        modifier = Modifier.padding(end = 2.dp, bottom = 4.dp)
                    ) { streaming ->
                        if (streaming) {
                            FilledIconButton(
                                onClick = {
                                    haptics.reject()
                                    onStop()
                                },
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .pressScale(sendInteraction)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_stop_filled),
                                    contentDescription = "停止生成",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = {
                                    if (inputText.isNotBlank()) {
                                        haptics.confirm()
                                        onSend()
                                    }
                                },
                                enabled = inputText.isNotBlank(),
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                ),
                                interactionSource = sendInteraction,
                                modifier = Modifier
                                    .size(44.dp)
                                    .pressScale(sendInteraction)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_upward),
                                    contentDescription = "发送",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Compact quick-action bar tucked directly under input
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ComposerQuickPill(
                        iconRes = if (thinkingActive) R.drawable.ic_psychology_filled else R.drawable.ic_psychology,
                        label = thinkingLabel,
                        active = thinkingActive,
                        onClick = {
                            haptics.tick()
                            onCycleThinking()
                        }
                    )
                    ComposerQuickPill(
                        iconRes = R.drawable.ic_public,
                        label = "联网",
                        active = webSearchActive,
                        onClick = {
                            haptics.toggle(!webSearchActive)
                            onToggleWebSearch()
                        }
                    )
                    if (routingLabel != null && onCycleRouting != null) {
                        ComposerQuickPill(
                            iconRes = when {
                                routingLabel.contains("便宜") || routingLabel.contains("floor") -> R.drawable.ic_savings
                                routingLabel.contains("极速") || routingLabel.contains("快") -> R.drawable.ic_bolt
                                else -> R.drawable.ic_route
                            },
                            label = routingLabel,
                            active = routingActive,
                            onClick = {
                                haptics.tick()
                                onCycleRouting()
                            }
                        )
                    }
                    ComposerQuickPill(
                        iconRes = R.drawable.ic_edit,
                        label = "提示词",
                        active = hasSystemPromptOverride,
                        onClick = {
                            haptics.tick()
                            onOpenSystemPrompt()
                        }
                    )
                    ComposerQuickPill(
                        iconRes = R.drawable.ic_tune,
                        label = "策略",
                        active = false,
                        onClick = {
                            haptics.tick()
                            onOpenPolicy()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerQuickPill(
    iconRes: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val container = if (active) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
    }
    val content = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = container,
        modifier = Modifier
            .height(28.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1
            )
        }
    }
}

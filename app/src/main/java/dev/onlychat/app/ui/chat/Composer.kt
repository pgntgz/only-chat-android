package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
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

private fun policyChipIconRes(label: String): Int? {
    val l = label.lowercase()
    return when {
        l.contains("floor") || l.contains("便宜") || l.contains("price") -> R.drawable.ic_savings
        l.contains("nitro") || l.contains("fast") || l.contains("快") || l.contains("speed") || l.contains("latency") -> R.drawable.ic_bolt
        l.contains("web") || l.contains("online") || l.contains("联网") || l.contains("搜索") -> R.drawable.ic_public
        l.contains("think") || l.contains("reason") || l.contains("思考") -> R.drawable.ic_psychology
        l.contains("json") || l.contains("extra") -> R.drawable.ic_data_object
        else -> null
    }
}

@Composable
fun ChatComposer(
    inputText: String,
    onInputChange: (String) -> Unit,
    isStreaming: Boolean,
    policyChips: List<String>,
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
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = policyChips.isNotEmpty(),
                    enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                    exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        policyChips.forEach { chipText ->
                            val iconRes = policyChipIconRes(chipText)
                            SuggestionChip(
                                onClick = {
                                    haptics.tick()
                                    onOpenPolicy()
                                },
                                icon = iconRes?.let { res ->
                                    {
                                        Icon(
                                            painter = painterResource(res),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = chipText,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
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
                        modifier = Modifier.padding(end = 2.dp, bottom = 2.dp)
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
                                    .size(48.dp)
                                    .pressScale(sendInteraction)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_stop_filled),
                                    contentDescription = "停止生成",
                                    modifier = Modifier.size(24.dp)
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
                                    .size(48.dp)
                                    .pressScale(sendInteraction)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_upward),
                                    contentDescription = "发送",
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

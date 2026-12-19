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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale
import kotlin.math.roundToInt

/**
 * Unified thinking-depth steps for the composer slider.
 */
enum class ThinkingSliderLevel(
    val shortLabel: String,
    val title: String,
    val detail: String
) {
    DEFAULT("默认", "模型默认", "不显式传参，交给模型或服务端默认决定"),
    AUTO_MIN("自动最低", "自动选择最低", "按 关闭 → minimal → low 自动试探并记住可用最低档"),
    OFF("关闭", "关闭思考", "发送 none / budget=0（不支持关闭的模型可能报错）"),
    MINIMAL("极低", "极低思考 (minimal)", "仅消耗极少量思考 token，接近关闭"),
    LOW("低", "低思考 (low)", "轻量推理，兼顾响应速度与基础逻辑"),
    MEDIUM("中", "中等思考 (medium)", "通用平衡档位，适合多数日常与编码任务"),
    HIGH("高", "高思考 (high)", "深度推理，适合复杂架构与难题"),
    XHIGH("极高", "极高思考 (xhigh)", "旗舰级最大思考深度（部分模型支持）");

    companion object {
        fun fromPolicy(policy: ApiPolicy, providerType: ProviderType): ThinkingSliderLevel {
            if (policy.autoMinThinking == true) return AUTO_MIN
            return when (providerType) {
                ProviderType.GOOGLE_AI_STUDIO -> when (policy.gemini.thinkingMode) {
                    GeminiThinkingMode.AUTO -> DEFAULT
                    GeminiThinkingMode.BUDGET -> when {
                        policy.gemini.thinkingBudget <= 0 -> OFF
                        policy.gemini.thinkingBudget <= 512 -> LOW
                        policy.gemini.thinkingBudget <= 4096 -> MEDIUM
                        else -> HIGH
                    }
                    GeminiThinkingMode.LEVEL -> when (policy.gemini.thinkingLevel.lowercase()) {
                        "minimal" -> MINIMAL
                        "low" -> LOW
                        "medium" -> MEDIUM
                        "high" -> HIGH
                        "xhigh", "max" -> XHIGH
                        else -> DEFAULT
                    }
                }
                ProviderType.OPENROUTER,
                ProviderType.OPENAI_COMPAT -> when (policy.openRouter.reasoningEffort?.lowercase()) {
                    null, "" -> DEFAULT
                    "none" -> OFF
                    "minimal" -> MINIMAL
                    "low" -> LOW
                    "medium" -> MEDIUM
                    "high" -> HIGH
                    "xhigh", "max" -> XHIGH
                    else -> DEFAULT
                }
                ProviderType.NANOGPT -> when (policy.nanoGpt.reasoningEffort?.lowercase()) {
                    null, "" -> DEFAULT
                    "none" -> OFF
                    "minimal" -> MINIMAL
                    "low" -> LOW
                    "medium" -> MEDIUM
                    "high" -> HIGH
                    "xhigh", "max" -> XHIGH
                    else -> DEFAULT
                }
            }
        }

        fun applyToPolicy(
            base: ApiPolicy,
            level: ThinkingSliderLevel,
            providerType: ProviderType
        ): ApiPolicy {
            if (level == AUTO_MIN) {
                return base.copy(autoMinThinking = true)
            }
            val cleared = base.copy(autoMinThinking = false)
            return when (providerType) {
                ProviderType.GOOGLE_AI_STUDIO -> when (level) {
                    DEFAULT -> base.copy(
                        autoMinThinking = null,
                        gemini = base.gemini.copy(thinkingMode = GeminiThinkingMode.AUTO)
                    )
                    OFF -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.BUDGET,
                            thinkingBudget = 0
                        )
                    )
                    MINIMAL -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.LEVEL,
                            thinkingLevel = "minimal"
                        )
                    )
                    LOW -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.LEVEL,
                            thinkingLevel = "low"
                        )
                    )
                    MEDIUM -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.LEVEL,
                            thinkingLevel = "medium"
                        )
                    )
                    HIGH -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.LEVEL,
                            thinkingLevel = "high"
                        )
                    )
                    XHIGH -> cleared.copy(
                        gemini = cleared.gemini.copy(
                            thinkingMode = GeminiThinkingMode.LEVEL,
                            thinkingLevel = "xhigh"
                        )
                    )
                    AUTO_MIN -> base.copy(autoMinThinking = true)
                }
                ProviderType.OPENROUTER,
                ProviderType.OPENAI_COMPAT -> {
                    val effort = when (level) {
                        DEFAULT -> null
                        OFF -> "none"
                        MINIMAL -> "minimal"
                        LOW -> "low"
                        MEDIUM -> "medium"
                        HIGH -> "high"
                        XHIGH -> "xhigh"
                        AUTO_MIN -> null
                    }
                    if (level == DEFAULT) {
                        base.copy(
                            autoMinThinking = null,
                            openRouter = base.openRouter.copy(reasoningEffort = null)
                        )
                    } else {
                        cleared.copy(
                            openRouter = cleared.openRouter.copy(reasoningEffort = effort)
                        )
                    }
                }
                ProviderType.NANOGPT -> {
                    val effort = when (level) {
                        DEFAULT -> null
                        OFF -> "none"
                        MINIMAL -> "low" // NanoGPT uses none/low/medium/high/xhigh
                        LOW -> "low"
                        MEDIUM -> "medium"
                        HIGH -> "high"
                        XHIGH -> "xhigh"
                        AUTO_MIN -> null
                    }
                    if (level == DEFAULT) {
                        base.copy(
                            autoMinThinking = null,
                            nanoGpt = base.nanoGpt.copy(reasoningEffort = null)
                        )
                    } else {
                        cleared.copy(
                            nanoGpt = cleared.nanoGpt.copy(reasoningEffort = effort)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatComposer(
    inputText: String,
    onInputChange: (String) -> Unit,
    isStreaming: Boolean,
    enterToSend: Boolean,
    modelName: String,
    modelId: String?,
    providerType: ProviderType,
    providerName: String?,
    thinkingLevel: ThinkingSliderLevel,
    onSelectThinkingLevel: (ThinkingSliderLevel) -> Unit,
    webSearchActive: Boolean,
    onToggleWebSearch: () -> Unit,
    routingLabel: String?,
    routingActive: Boolean,
    onCycleRouting: (() -> Unit)?,
    canCompact: Boolean,
    onOpenModelPicker: () -> Unit,
    onOpenPolicy: () -> Unit,
    onOpenCompact: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val sendInteraction = remember { MutableInteractionSource() }
    var showThinkingSlider by remember { mutableStateOf(false) }
    var showQuickMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Expandable MD3 Thinking Slider panel directly above composer
            AnimatedVisibility(
                visible = showThinkingSlider,
                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
            ) {
                ThinkingSliderPanel(
                    level = thinkingLevel,
                    providerType = providerType,
                    modelId = modelId,
                    onSelectLevel = onSelectThinkingLevel,
                    onClose = { showThinkingSlider = false }
                )
            }

            // Main spacious composer container
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Input row: tall, comfortable expansion up to 8 lines
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        TextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            placeholder = {
                                Text(
                                    text = "发消息…",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            },
                            minLines = 1,
                            maxLines = 8,
                            keyboardOptions = KeyboardOptions(
                                imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (enterToSend && !isStreaming && inputText.isNotBlank()) {
                                        haptics.confirm()
                                        onSend()
                                    }
                                }
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp, max = 220.dp)
                        )

                        Spacer(Modifier.width(4.dp))

                        AnimatedContent(
                            targetState = isStreaming,
                            transitionSpec = {
                                (scaleIn(Motion.expressiveFast()) + fadeIn(Motion.effectsFast())) togetherWith
                                    (scaleOut(Motion.expressiveFast()) + fadeOut(Motion.effectsFast()))
                            },
                            label = "sendStopToggle",
                            modifier = Modifier.padding(bottom = 4.dp)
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

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )

                    // Bottom toolbar: Left = Model picker + clean secondary menu, Right = Thinking slider trigger
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Model selector pill (brand logo + concise model name)
                        val shortModelName = remember(modelName) {
                            if (modelName.contains('/')) modelName.substringAfter('/') else modelName
                        }
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenModelPicker()
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.58f),
                            modifier = Modifier
                                .height(34.dp)
                                .widthIn(max = 204.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BrandBadge(
                                    modelId = modelId,
                                    providerType = providerType,
                                    providerName = providerName,
                                    size = 17.dp
                                )
                                Text(
                                    text = shortModelName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_expand_more),
                                    contentDescription = "切换模型",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        // Secondary tools menu (clean, subtle icon button with indicator dot)
                        val anyQuickActive = webSearchActive || routingActive
                        Box {
                            Surface(
                                onClick = {
                                    haptics.tick()
                                    showQuickMenu = true
                                },
                                shape = CircleShape,
                                color = if (anyQuickActive) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    BadgedBox(
                                        badge = {
                                            if (anyQuickActive) {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(6.dp)
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_more_horiz),
                                            contentDescription = "快捷选项",
                                            tint = if (anyQuickActive) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showQuickMenu,
                                onDismissRequest = { showQuickMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_public),
                                            contentDescription = null,
                                            tint = if (webSearchActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = {
                                        Column {
                                            Text("联网搜索")
                                            Text(
                                                text = if (webSearchActive) "已开启" else "已关闭",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (webSearchActive) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        showQuickMenu = false
                                        haptics.toggle(!webSearchActive)
                                        onToggleWebSearch()
                                    }
                                )

                                if (routingLabel != null && onCycleRouting != null) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_route),
                                                contentDescription = null,
                                                tint = if (routingActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        text = {
                                            Column {
                                                Text("路由偏好")
                                                Text(
                                                    text = routingLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            showQuickMenu = false
                                            haptics.tick()
                                            onCycleRouting()
                                        }
                                    )
                                }

                                if (canCompact) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_compress),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        text = { Text("压缩上下文") },
                                        onClick = {
                                            showQuickMenu = false
                                            haptics.tick()
                                            onOpenCompact()
                                        }
                                    )
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_tune),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = { Text("完整 API 策略与参数") },
                                    onClick = {
                                        showQuickMenu = false
                                        haptics.tick()
                                        onOpenPolicy()
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // Right: Thinking depth selector (opens slider panel)
                        val thinkingActive = thinkingLevel != ThinkingSliderLevel.DEFAULT
                        Surface(
                            onClick = {
                                haptics.tick()
                                showThinkingSlider = !showThinkingSlider
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                showThinkingSlider -> MaterialTheme.colorScheme.primaryContainer
                                thinkingActive -> MaterialTheme.colorScheme.secondaryContainer
                                else -> Color.Transparent
                            },
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val fg = when {
                                    showThinkingSlider -> MaterialTheme.colorScheme.onPrimaryContainer
                                    thinkingActive -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Icon(
                                    painter = painterResource(
                                        if (thinkingActive || showThinkingSlider) R.drawable.ic_psychology_filled
                                        else R.drawable.ic_psychology
                                    ),
                                    contentDescription = "思考程度",
                                    tint = fg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = thinkingLevel.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingSliderPanel(
    level: ThinkingSliderLevel,
    providerType: ProviderType,
    modelId: String?,
    onSelectLevel: (ThinkingSliderLevel) -> Unit,
    onClose: () -> Unit
) {
    val haptics = rememberHaptics()
    val levels = ThinkingSliderLevel.entries
    val currentIndex = levels.indexOf(level).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_psychology_filled),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "思考程度 · ${level.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.tick()
                        onClose()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "收起",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            val hint = if (level == ThinkingSliderLevel.AUTO_MIN && !modelId.isNullOrBlank()) {
                ThinkingCapabilityRegistry.describeMinThinking(providerType, modelId)
            } else {
                level.detail
            }
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Slider(
                value = currentIndex.toFloat(),
                onValueChange = { raw ->
                    val nextIdx = raw.roundToInt().coerceIn(0, levels.lastIndex)
                    if (nextIdx != currentIndex) {
                        haptics.tick()
                        onSelectLevel(levels[nextIdx])
                    }
                },
                valueRange = 0f..levels.lastIndex.toFloat(),
                steps = levels.size - 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(
                    ThinkingSliderLevel.DEFAULT,
                    ThinkingSliderLevel.AUTO_MIN,
                    ThinkingSliderLevel.OFF,
                    ThinkingSliderLevel.LOW,
                    ThinkingSliderLevel.MEDIUM,
                    ThinkingSliderLevel.HIGH,
                    ThinkingSliderLevel.XHIGH
                ).forEach { tick ->
                    val selected = tick == level
                    Text(
                        text = when (tick) {
                            ThinkingSliderLevel.AUTO_MIN -> "最低"
                            else -> tick.shortLabel
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptics.tick()
                                onSelectLevel(tick)
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

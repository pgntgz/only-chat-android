package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.prefs.AttachmentStorage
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.websearch.WebSearchMode
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.SemanticIconMedallion
import dev.onlychat.app.ui.theme.pressScale
import dev.onlychat.app.ui.theme.rememberAnimatedMorphShape
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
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

@OptIn(ExperimentalMaterial3Api::class)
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
    onApplyCustomThinking: (String) -> Unit,
    webSearchActive: Boolean,
    webSearchMode: WebSearchMode = WebSearchMode.OFF,
    webSearchEngineLabel: String = "",
    onSelectWebSearchMode: (WebSearchMode) -> Unit = {},
    onOpenWebSearchSettings: () -> Unit = {},
    onToggleWebSearch: () -> Unit,
    routingLabel: String?,
    routingActive: Boolean,
    onCycleRouting: (() -> Unit)?,
    canCompact: Boolean,
    pendingAttachments: List<MessagePart.Attachment> = emptyList(),
    onPickImages: () -> Unit = {},
    onPickFiles: () -> Unit = {},
    onRemoveAttachment: (MessagePart.Attachment) -> Unit = {},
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
    var showAttachSheet by remember { mutableStateOf(false) }
    val plusRotation by animateFloatAsState(
        targetValue = if (showAttachSheet) 45f else 0f,
        animationSpec = Motion.expressiveFast(),
        label = "attachPlusRotation"
    )
    val canSend = inputText.isNotBlank() || pendingAttachments.isNotEmpty()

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
                    onApplyCustomThinking = onApplyCustomThinking,
                    onClose = { showThinkingSlider = false }
                )
            }

            // Main sculpted floating M3E composer dock (no stiff grey box outline)
            val dockAccentColor by animateColorAsState(
                targetValue = when {
                    isStreaming -> MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                    webSearchMode == WebSearchMode.DEEP_RESEARCH -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                    webSearchActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                    else -> Color.Transparent
                },
                animationSpec = Motion.effectsDefault(),
                label = "composerDockAccent"
            )
            val sendPressed by sendInteraction.collectIsPressedAsState()
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            val readyMorphShape = rememberAnimatedMorphShape(
                start = M3EShapePreset.CIRCLE.toPolygon(),
                end = M3EShapePreset.CLOVER_4.toPolygon(),
                morphed = canSend && !isStreaming,
                label = "sendReadyMorph"
            )
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            val pressMorphShape = rememberAnimatedMorphShape(
                start = M3EShapePreset.CLOVER_4.toPolygon(),
                end = M3EShapePreset.SOFT_BURST.toPolygon(),
                morphed = sendPressed,
                label = "sendPressMorph"
            )
            val stopSpinAngle = if (isStreaming) {
                val inf = rememberInfiniteTransition(label = "stopSunnySpin")
                inf.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 12000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "stopAngle"
                ).value
            } else 0f

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (dockAccentColor != Color.Transparent) BorderStroke(1.2.dp, dockAccentColor) else null,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = Motion.spatialDefault())
                ) {
                    // Pending attachment preview strip
                    AnimatedVisibility(
                        visible = pendingAttachments.isNotEmpty(),
                        enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                        exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            pendingAttachments.forEach { att ->
                                if (att.isImage) {
                                    val cached = remember(att.uriPath) { AttachmentStorage.getCachedThumbnail(att.uriPath) }
                                    val thumb = cached ?: produceState<ImageBitmap?>(null, att.uriPath) {
                                        value = AttachmentStorage.loadThumbnail(att.uriPath)
                                    }.value
                                    Box(modifier = Modifier.size(60.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier.size(60.dp)
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = att.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(60.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = {
                                                haptics.tick()
                                                onRemoveAttachment(att)
                                            },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(20.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_close),
                                                    contentDescription = "移除",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_description),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = att.displayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.width(110.dp)
                                                )
                                                val sz = AttachmentStorage.formatSize(att.sizeBytes)
                                                if (sz.isNotEmpty()) {
                                                    Text(
                                                        text = sz,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.tick()
                                                    onRemoveAttachment(att)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_close),
                                                    contentDescription = "移除",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Input row: tall, comfortable expansion up to 8 lines + expressive M3E morphing action button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        TextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            placeholder = {
                                Text(
                                    text = if (webSearchMode == WebSearchMode.DEEP_RESEARCH) "输入要深度研究的问题…" else "说点什么…",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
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

                        Spacer(Modifier.width(6.dp))

                        // Playful M3E geometric Send / Stop morphing button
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
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .pressScale(sendInteraction, targetScale = 0.9f)
                                        .clickable(
                                            interactionSource = sendInteraction,
                                            indication = null
                                        ) {
                                            haptics.reject()
                                            onStop()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .graphicsLayer { rotationZ = stopSpinAngle }
                                            .clip(M3EShapePreset.SUNNY.toComposeShape())
                                            .background(MaterialTheme.colorScheme.errorContainer)
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.ic_stop_filled),
                                        contentDescription = "停止生成",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                val bgColor by animateColorAsState(
                                    targetValue = if (canSend) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    animationSpec = Motion.effectsFast(),
                                    label = "sendBtnBg"
                                )
                                val fgColor by animateColorAsState(
                                    targetValue = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    animationSpec = Motion.effectsFast(),
                                    label = "sendBtnFg"
                                )
                                val btnShape = if (canSend && sendPressed) pressMorphShape else readyMorphShape
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .pressScale(sendInteraction, targetScale = 0.9f)
                                        .clip(btnShape)
                                        .background(bgColor)
                                        .clickable(
                                            enabled = canSend,
                                            interactionSource = sendInteraction,
                                            indication = null
                                        ) {
                                            haptics.confirm()
                                            onSend()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_upward),
                                        contentDescription = "发送",
                                        tint = fgColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Expressive tonal bottom action rail
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 1. Model brand badge pill
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenModelPicker()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BrandBadge(
                                    modelId = modelId,
                                    providerType = providerType,
                                    providerName = providerName,
                                    size = 20.dp
                                )
                            }
                        }

                        // 2. Rotating '+' Attach button
                        Surface(
                            onClick = {
                                haptics.tick()
                                showAttachSheet = true
                            },
                            shape = CircleShape,
                            color = if (showAttachSheet || pendingAttachments.isNotEmpty()) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_add),
                                    contentDescription = "添加附件",
                                    tint = if (showAttachSheet || pendingAttachments.isNotEmpty()) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer { rotationZ = plusRotation }
                                )
                            }
                        }

                        // 3. Direct Web Search / Research quick status pill
                        val isDeepResearch = webSearchMode == WebSearchMode.DEEP_RESEARCH
                        Surface(
                            onClick = {
                                haptics.tick()
                                onToggleWebSearch()
                            },
                            shape = CircleShape,
                            color = when {
                                isDeepResearch -> MaterialTheme.colorScheme.tertiaryContainer
                                webSearchActive -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = if (webSearchActive) 11.dp else 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val searchTint = when {
                                    isDeepResearch -> MaterialTheme.colorScheme.onTertiaryContainer
                                    webSearchActive -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_public),
                                    contentDescription = "联网搜索",
                                    tint = searchTint,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (webSearchActive) {
                                    Text(
                                        text = if (isDeepResearch) "研究" else "联网",
                                        style = MaterialTheme.typography.labelMediumEmphasized,
                                        color = searchTint,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // 4. Secondary tools pill (routing, compact, full API policy)
                        Surface(
                            onClick = {
                                haptics.tick()
                                showQuickMenu = true
                            },
                            shape = CircleShape,
                            color = if (routingActive) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tune),
                                    contentDescription = "快捷工具与策略",
                                    tint = if (routingActive) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // 5. Right: Mood-tinted Thinking depth pill (opens slider studio)
                        val thinkingActive = thinkingLevel != ThinkingSliderLevel.DEFAULT
                        val isDeepThinking = thinkingLevel == ThinkingSliderLevel.HIGH || thinkingLevel == ThinkingSliderLevel.XHIGH
                        val thinkingBg by animateColorAsState(
                            targetValue = when {
                                showThinkingSlider -> MaterialTheme.colorScheme.primaryContainer
                                isDeepThinking -> MaterialTheme.colorScheme.tertiaryContainer
                                thinkingActive -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                            },
                            animationSpec = Motion.effectsFast(),
                            label = "thinkingPillBg"
                        )
                        val thinkingFg by animateColorAsState(
                            targetValue = when {
                                showThinkingSlider -> MaterialTheme.colorScheme.onPrimaryContainer
                                isDeepThinking -> MaterialTheme.colorScheme.onTertiaryContainer
                                thinkingActive -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = Motion.effectsFast(),
                            label = "thinkingPillFg"
                        )
                        Surface(
                            onClick = {
                                haptics.tick()
                                showThinkingSlider = !showThinkingSlider
                            },
                            shape = CircleShape,
                            color = thinkingBg,
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (thinkingActive || showThinkingSlider) R.drawable.ic_psychology_filled
                                        else R.drawable.ic_psychology
                                    ),
                                    contentDescription = "思考程度",
                                    tint = thinkingFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = thinkingLevel.shortLabel,
                                    style = if (thinkingActive || showThinkingSlider) {
                                        MaterialTheme.typography.labelMediumEmphasized
                                    } else {
                                        MaterialTheme.typography.labelMedium
                                    },
                                    color = thinkingFg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modern MD3 attachment popup sheet
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "添加附件",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val imgInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptics.tick()
                            showAttachSheet = false
                            onPickImages()
                        },
                        interactionSource = imgInteraction,
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(1f)
                            .pressScale(imgInteraction, targetScale = 0.96f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SemanticIconMedallion(
                                iconRes = R.drawable.ic_image,
                                shapePreset = M3EShapePreset.CLOVER_4,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                size = 54.dp,
                                iconSize = 26.dp
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "选择图片",
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "PNG / JPG / WebP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val fileInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            haptics.tick()
                            showAttachSheet = false
                            onPickFiles()
                        },
                        interactionSource = fileInteraction,
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(1f)
                            .pressScale(fileInteraction, targetScale = 0.96f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SemanticIconMedallion(
                                iconRes = R.drawable.ic_upload_file,
                                shapePreset = M3EShapePreset.ARCH,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                size = 54.dp,
                                iconSize = 26.dp
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "选择文件",
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "PDF / 文档 / 代码",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuickMenu) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQuickMenu = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "快捷工具",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                // Web Search Mode Selector Card (OFF / Provider Native / App Built-in)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SemanticIconMedallion(
                                iconRes = R.drawable.ic_public,
                                shapePreset = M3EShapePreset.SUNNY,
                                containerColor = if (webSearchActive) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (webSearchActive) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "联网搜索",
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when (webSearchMode) {
                                        WebSearchMode.OFF -> "仅使用模型自身知识"
                                        WebSearchMode.PROVIDER_NATIVE -> "已启用平台原生联网搜索"
                                        WebSearchMode.APP_BUILTIN -> "应用前置单次检索 · ${webSearchEngineLabel.ifBlank { "内置引擎" }}"
                                        WebSearchMode.DEEP_RESEARCH -> "隔离的多步研究流水线 · ${webSearchEngineLabel.ifBlank { "内置引擎" }}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (webSearchMode == WebSearchMode.APP_BUILTIN || webSearchMode == WebSearchMode.DEEP_RESEARCH) {
                                TextButton(
                                    onClick = {
                                        showQuickMenu = false
                                        haptics.tick()
                                        onOpenWebSearchSettings()
                                    }
                                ) {
                                    Text("配置")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            val entries = WebSearchMode.entries
                            entries.forEachIndexed { idx, mode ->
                                val selected = webSearchMode == mode
                                val nativeSupported = providerType != ProviderType.OPENAI_COMPAT
                                val enabled = mode != WebSearchMode.PROVIDER_NATIVE || nativeSupported
                                val shapes = when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                                ToggleButton(
                                    checked = selected,
                                    enabled = enabled,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            haptics.tick()
                                            onSelectWebSearchMode(mode)
                                        }
                                    },
                                    shapes = shapes,
                                    colors = ToggleButtonDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        checkedContainerColor = if (mode == WebSearchMode.DEEP_RESEARCH) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        checkedContentColor = if (mode == WebSearchMode.DEEP_RESEARCH) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    ),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = if (selected) MaterialTheme.typography.labelSmallEmphasized
                                        else MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Routing Preference Row
                if (routingLabel != null && onCycleRouting != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = {
                            haptics.tick()
                            onCycleRouting()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SemanticIconMedallion(
                                iconRes = R.drawable.ic_route,
                                shapePreset = M3EShapePreset.GEM,
                                containerColor = if (routingActive) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (routingActive) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "路由偏好",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "轻点切换 · 当前：$routingLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = routingLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (routingActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Action Row: Compact Context & Full API Policy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canCompact) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            onClick = {
                                showQuickMenu = false
                                haptics.tick()
                                onOpenCompact()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_compress),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "压缩上下文",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        onClick = {
                            showQuickMenu = false
                            haptics.tick()
                            onOpenPolicy()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tune),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "API 策略",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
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
    onApplyCustomThinking: (String) -> Unit,
    onClose: () -> Unit
) {
    val haptics = rememberHaptics()
    val levels = ThinkingSliderLevel.entries
    val currentIndex = levels.indexOf(level).coerceAtLeast(0)
    var showParamInfoDialog by remember { mutableStateOf(false) }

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
                        showParamInfoDialog = true
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = "查看参数映射与自定义",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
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

    if (showParamInfoDialog) {
        var customParam by remember { mutableStateOf("") }
        val mappings = remember(providerType) {
            when (providerType) {
                ProviderType.GOOGLE_AI_STUDIO -> listOf(
                    "默认" to "省略 thinkingConfig（交给模型）",
                    "自动最低" to "按模型自动选择最低档并降级",
                    "关闭" to "thinkingBudget: 0",
                    "极低" to "thinkingLevel: \"minimal\"",
                    "低" to "thinkingLevel: \"low\"",
                    "中" to "thinkingLevel: \"medium\"",
                    "高" to "thinkingLevel: \"high\"",
                    "极高" to "thinkingLevel: \"xhigh\""
                )
                ProviderType.NANOGPT -> listOf(
                    "默认" to "省略 reasoning_effort",
                    "自动最低" to "none → low → 省略",
                    "关闭" to "reasoning_effort: \"none\"",
                    "极低 / 低" to "reasoning_effort: \"low\"",
                    "中" to "reasoning_effort: \"medium\"",
                    "高" to "reasoning_effort: \"high\"",
                    "极高" to "reasoning_effort: \"xhigh\""
                )
                ProviderType.OPENROUTER,
                ProviderType.OPENAI_COMPAT -> listOf(
                    "默认" to "省略 reasoning.effort",
                    "自动最低" to "none → minimal → low → 省略",
                    "关闭" to "reasoning.effort: \"none\"",
                    "极低" to "reasoning.effort: \"minimal\"",
                    "低" to "reasoning.effort: \"low\"",
                    "中" to "reasoning.effort: \"medium\"",
                    "高" to "reasoning.effort: \"high\"",
                    "极高" to "reasoning.effort: \"xhigh\""
                )
            }
        }
        val inputHint = if (providerType == ProviderType.GOOGLE_AI_STUDIO) {
            "例如 2048（budget）或 low / high"
        } else {
            "例如 max / ultra / xhigh / medium"
        }

        AlertDialog(
            onDismissRequest = { showParamInfoDialog = false },
            title = { Text("思考参数说明 · ${providerType.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "当前每个中文档位实际发送的接口参数：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        mappings.forEach { (label, wire) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = wire,
                                    style = rememberCodeTextStyle(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    OutlinedTextField(
                        value = customParam,
                        onValueChange = { customParam = it },
                        label = { Text("自定义参数值") },
                        placeholder = { Text(inputHint) },
                        singleLine = true,
                        textStyle = rememberCodeTextStyle(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showParamInfoDialog = false }) {
                    Text("关闭")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = customParam.isNotBlank(),
                    onClick = {
                        haptics.confirm()
                        onApplyCustomThinking(customParam.trim())
                        showParamInfoDialog = false
                    }
                ) {
                    Text("应用自定义")
                }
            }
        )
    }
}

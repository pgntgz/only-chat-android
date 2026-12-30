package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import dev.onlychat.app.data.prefs.StreamingAnimationStyle
import dev.onlychat.app.data.prefs.StreamingIndicatorSkin
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.onlychat.app.data.model.CitationSource
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.ResearchLogStep
import dev.onlychat.app.data.prefs.AttachmentStorage
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import android.content.ClipData
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale
import dev.onlychat.app.ui.theme.rememberAnimatedMorphShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TypingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typingDots")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 550, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .alpha(alpha)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

@Composable
fun EmptyChatState(
    modifier: Modifier,
    assistantName: String = "默认助手",
    assistantDescription: String = "",
    assistantAvatarPath: String? = null,
    modelName: String,
    modelId: String?,
    providerType: ProviderType?,
    providerName: String,
    policyChips: List<String>,
    hasApiKey: Boolean,
    onOpenModelPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPolicy: () -> Unit
) {
    val haptics = rememberHaptics()
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fade.animateTo(1f, animationSpec = Motion.effectsDefault())
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp)
            .graphicsLayer {
                alpha = fade.value
                translationY = (1f - fade.value) * 14f
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RoleAvatar(
            name = assistantName,
            avatarPath = assistantAvatarPath,
            size = 52.dp
        )

        Spacer(Modifier.height(12.dp))

        Text(
            text = assistantName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (assistantDescription.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = assistantDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        Spacer(Modifier.height(16.dp))

        val pillInteraction = remember { MutableInteractionSource() }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier
                .pressScale(pillInteraction)
                .clickable(
                    interactionSource = pillInteraction,
                    indication = null,
                    onClick = {
                        haptics.tick()
                        onOpenModelPicker()
                    }
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrandBadge(
                    modelId = modelId,
                    providerType = providerType,
                    providerName = providerName,
                    size = 18.dp
                )
                Text(
                    text = modelName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (policyChips.isNotEmpty()) {
                    Text(
                        text = "· ${policyChips.first()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!hasApiKey) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onOpenSettings) {
                Icon(
                    painter = painterResource(R.drawable.ic_key),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("配置 API Key")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserBubbleView(
    text: String,
    attachments: List<MessagePart.Attachment> = emptyList(),
    isBookmarked: Boolean = false,
    highlighted: Boolean = false,
    showQuickEdit: Boolean = false,
    onQuickEdit: () -> Unit = {},
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val maxWidth = (LocalConfiguration.current.screenWidthDp * 0.85f).dp
    val bubbleShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
    val bubbleColor = if (highlighted) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val textColor = if (highlighted) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderStroke = if (highlighted) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
    } else {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        if (showQuickEdit) {
            IconButton(
                onClick = {
                    haptics.tick()
                    onQuickEdit()
                },
                modifier = Modifier
                    .padding(end = 2.dp, bottom = 2.dp)
                    .size(30.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = "编辑 / 重发",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (isBookmarked) {
            Icon(
                painter = painterResource(R.drawable.ic_bookmark_filled),
                contentDescription = "已收藏",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 6.dp, bottom = 6.dp)
                    .size(16.dp)
            )
        }
        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            border = borderStroke,
            modifier = Modifier
                .widthIn(max = maxWidth)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptics.confirm()
                        onLongClick()
                    }
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (attachments.isNotEmpty()) {
                    val images = attachments.filter { it.isImage }
                    val files = attachments.filterNot { it.isImage }
                    if (images.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            images.forEach { att ->
                                val cached = remember(att.uriPath) { AttachmentStorage.getCachedThumbnail(att.uriPath) }
                                val thumb = cached ?: produceState<ImageBitmap?>(null, att.uriPath) {
                                    value = AttachmentStorage.loadThumbnail(att.uriPath)
                                }.value
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.size(if (images.size == 1) 180.dp else 112.dp)
                                ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb,
                                            contentDescription = att.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(if (images.size == 1) 180.dp else 112.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (files.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            files.forEach { att ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_description),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = att.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 190.dp)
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
                                }
                            }
                        }
                    }
                }
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StreamingSkinIndicator(
    skin: StreamingIndicatorSkin,
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null,
    isActive: Boolean,
    size: Dp = 20.dp,
    showOrbitRing: Boolean = false,
    durationMillis: Int = 2100,
    modifier: Modifier = Modifier
) {
    val ringColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary
    if (!isActive || skin == StreamingIndicatorSkin.NONE) {
        BrandBadge(
            modelId = modelId,
            providerType = providerType,
            providerName = providerName,
            size = size,
            modifier = modifier
        )
        return
    }
    when (skin) {
        StreamingIndicatorSkin.M3E_MORPH -> {
            if (showOrbitRing) {
                ContainedLoadingIndicator(
                    modifier = modifier.size(size + 8.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                LoadingIndicator(
                    modifier = modifier.size((size + 4.dp).coerceAtLeast(22.dp)),
                    color = ringColor
                )
            }
        }
        StreamingIndicatorSkin.BRAND_SPIN -> {
            val transition = rememberInfiniteTransition(label = "brandSpin")
            val angle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = durationMillis, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "brandAngle"
            )
            val pulse by transition.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.05f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 900),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "brandPulse"
            )
            val boxSize = if (showOrbitRing) size + 6.dp else size
            Box(
                modifier = modifier.size(boxSize),
                contentAlignment = Alignment.Center
            ) {
                if (showOrbitRing) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawArc(
                            color = ringColor.copy(alpha = 0.18f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -angle * 1.35f,
                            sweepAngle = 115f,
                            useCenter = false,
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                BrandBadge(
                    modelId = modelId,
                    providerType = providerType,
                    providerName = providerName,
                    size = size,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = angle
                        scaleX = pulse
                        scaleY = pulse
                    }
                )
            }
        }
        StreamingIndicatorSkin.BRAND_PULSE -> {
            val transition = rememberInfiniteTransition(label = "brandPulseSkin")
            val scale by transition.animateFloat(
                initialValue = 0.88f,
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 850),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulseScale"
            )
            val haloAlpha by transition.animateFloat(
                initialValue = 0.42f,
                targetValue = 0.06f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Restart
                ),
                label = "haloAlpha"
            )
            val haloRadius by transition.animateFloat(
                initialValue = 0.55f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Restart
                ),
                label = "haloRadius"
            )
            val boxSize = size + 8.dp
            Box(modifier = modifier.size(boxSize), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = ringColor.copy(alpha = haloAlpha),
                        radius = (this.size.minDimension / 2f) * haloRadius
                    )
                }
                BrandBadge(
                    modelId = modelId,
                    providerType = providerType,
                    providerName = providerName,
                    size = size,
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                )
            }
        }
        StreamingIndicatorSkin.ORBIT_RING -> {
            val transition = rememberInfiniteTransition(label = "orbitSkin")
            val angle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1350, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "orbitAngle"
            )
            Canvas(modifier = modifier.size(size)) {
                val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = ringColor.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = ringColor,
                    startAngle = angle,
                    sweepAngle = 110f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = secondaryColor,
                    startAngle = angle + 180f,
                    sweepAngle = 75f,
                    useCenter = false,
                    style = stroke
                )
            }
        }
        StreamingIndicatorSkin.MINIMAL_DOTS -> {
            TypingDots(modifier = modifier)
        }
        StreamingIndicatorSkin.TERMINAL_CURSOR -> {
            val transition = rememberInfiniteTransition(label = "termCursor")
            val alpha by transition.animateFloat(
                initialValue = 0.18f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 480),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "cursorAlpha"
            )
            Box(
                modifier = modifier
                    .size(width = (size * 0.42f).coerceAtLeast(7.dp), height = (size * 0.85f).coerceAtLeast(15.dp))
                    .alpha(alpha)
                    .background(ringColor, RoundedCornerShape(2.dp))
            )
        }
        StreamingIndicatorSkin.NONE -> Unit
    }
}

/**
 * Compact live streaming indicator rendered directly at the leading edge of streaming output
 * so the user's eye tracking new lines always sees the active skin (e.g. rotating model/provider logo).
 */
@Composable
fun StreamingLiveFrontierRow(
    skin: StreamingIndicatorSkin,
    modelId: String?,
    providerType: ProviderType? = null,
    providerName: String? = null,
    label: String = "生成中",
    modifier: Modifier = Modifier
) {
    if (skin == StreamingIndicatorSkin.NONE) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StreamingSkinIndicator(
            skin = skin,
            modelId = modelId,
            providerType = providerType,
            providerName = providerName,
            isActive = true,
            size = 18.dp,
            showOrbitRing = false,
            durationMillis = 1900
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssistantHeaderView(
    modelLabel: String,
    isStreaming: Boolean,
    isBookmarked: Boolean = false,
    providerType: ProviderType? = null,
    providerName: String? = null,
    indicatorSkin: StreamingIndicatorSkin = StreamingIndicatorSkin.BRAND_SPIN,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val headerShouldAnimateBrand = isStreaming &&
        (indicatorSkin == StreamingIndicatorSkin.BRAND_SPIN || indicatorSkin == StreamingIndicatorSkin.BRAND_PULSE)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    haptics.confirm()
                    onLongClick()
                }
            )
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StreamingSkinIndicator(
            skin = if (headerShouldAnimateBrand) indicatorSkin else StreamingIndicatorSkin.NONE,
            modelId = modelLabel,
            providerType = providerType,
            providerName = providerName,
            isActive = headerShouldAnimateBrand,
            size = 20.dp,
            showOrbitRing = false,
            durationMillis = 2400
        )
        Text(
            text = modelLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isBookmarked) {
            Icon(
                painter = painterResource(R.drawable.ic_bookmark_filled),
                contentDescription = "已收藏",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
        }
        if (isStreaming && !headerShouldAnimateBrand && indicatorSkin != StreamingIndicatorSkin.NONE) {
            StreamingSkinIndicator(
                skin = indicatorSkin,
                modelId = modelLabel,
                providerType = providerType,
                providerName = providerName,
                isActive = true,
                size = 16.dp
            )
        }
    }
}

@Composable
fun ThinkingCardView(
    text: String,
    isStreaming: Boolean,
    modelId: String? = null,
    providerType: ProviderType? = null,
    providerName: String? = null,
    indicatorSkin: StreamingIndicatorSkin = StreamingIndicatorSkin.BRAND_SPIN,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    // Keyed only by LazyColumn item identity (th:$variantId), NEVER by text.hashCode()!
    // Otherwise every incoming streaming token resets the user's manual collapse choice.
    var expanded by rememberSaveable { mutableStateOf(isStreaming) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialDefault(),
        label = "thinkingChevron"
    )
    val shimmerAlpha = if (isStreaming) {
        val t = rememberInfiniteTransition(label = "thinkingShimmer")
        t.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shimmerAlpha"
        ).value
    } else 1f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isStreaming && indicatorSkin != StreamingIndicatorSkin.NONE) {
                    StreamingSkinIndicator(
                        skin = indicatorSkin,
                        modelId = modelId,
                        providerType = providerType,
                        providerName = providerName,
                        isActive = true,
                        size = 20.dp,
                        showOrbitRing = indicatorSkin == StreamingIndicatorSkin.BRAND_SPIN,
                        durationMillis = 1900
                    )
                } else {
                    Icon(
                        painter = painterResource(
                            if (expanded) R.drawable.ic_psychology_filled else R.drawable.ic_psychology
                        ),
                        contentDescription = null,
                        tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(24.dp)
                            .alpha(shimmerAlpha)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isStreaming) "正在思考…" else "思考过程 · ${text.length} 字",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .alpha(shimmerAlpha)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(chevronRotation)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorBannerView(
    message: String,
    isAnyStreaming: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "请求失败",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                SelectionContainer {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            TextButton(
                enabled = !isAnyStreaming,
                onClick = {
                    haptics.tick()
                    onRetry()
                }
            ) {
                Text("重试", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

private data class BlockedStyleSpec(
    val title: String,
    val advice: String,
    val iconRes: Int,
    val isWarningTone: Boolean
)

private fun translateSafetyCategory(raw: String): String {
    return raw
        .replace("DANGEROUS_CONTENT", "危险内容")
        .replace("HARASSMENT", "骚扰内容")
        .replace("HATE_SPEECH", "仇恨言论")
        .replace("SEXUALLY_EXPLICIT", "色情内容")
        .replace("CIVIC_INTEGRITY", "公民诚信")
        .replace("(BLOCKED)", "(已拦截)")
        .replace("(HIGH)", "(高风险)")
        .replace("(MEDIUM)", "(中风险)")
}

private fun resolveBlockedSpec(
    reasonCode: String,
    stage: String,
    categories: List<String>
): BlockedStyleSpec {
    val stagePrefix = if (stage.isNotBlank()) "${stage}触发" else "触发"
    val primaryCat = categories.firstOrNull()?.let(::translateSafetyCategory)
    return when (reasonCode.uppercase()) {
        "SAFETY" -> BlockedStyleSpec(
            title = if (primaryCat != null) "${stagePrefix}「安全过滤器 · $primaryCat」"
            else "${stagePrefix}「安全内容过滤器」",
            advice = "模型安全分类器拦截了本次内容。可尝试调整措辞、挂载工程师语境模块或换用其他服务商/模型。",
            iconRes = R.drawable.ic_shield_alert,
            isWarningTone = false
        )
        "CONTENT_FILTER" -> BlockedStyleSpec(
            title = "${stagePrefix}「上游内容审查过滤器」",
            advice = "上游 API / 聚合商的内容审查过滤器中止了输出，可尝试切换其他提供商节点或模型。",
            iconRes = R.drawable.ic_shield_alert,
            isWarningTone = false
        )
        "PROHIBITED_CONTENT" -> BlockedStyleSpec(
            title = "${stagePrefix}「服务端核心禁止内容拦截器」",
            advice = "命中服务端不可关闭的底层核心拦截器（safetySettings 设为 OFF 依然会触发），建议改用其他服务商/模型。",
            iconRes = R.drawable.ic_shield_alert,
            isWarningTone = false
        )
        "BLOCKLIST" -> BlockedStyleSpec(
            title = "${stagePrefix}「服务端敏感词黑名单拦截器」",
            advice = "内容命中服务端固定词汇黑名单而中止输出，建议改写关键词或更换模型。",
            iconRes = R.drawable.ic_shield_alert,
            isWarningTone = false
        )
        "SPII" -> BlockedStyleSpec(
            title = "${stagePrefix}「个人隐私信息 (SPII) 拦截器」",
            advice = "服务端检测到敏感个人身份信息并拦截了输出。",
            iconRes = R.drawable.ic_shield_alert,
            isWarningTone = false
        )
        "RECITATION" -> BlockedStyleSpec(
            title = "${stagePrefix}「版权 / 原文复述保护拦截器」",
            advice = "服务端检测到输出与受版权保护的原文高度重合而中止，可要求模型用自己的话概括。",
            iconRes = R.drawable.ic_warning,
            isWarningTone = true
        )
        "MAX_TOKENS", "LENGTH" -> BlockedStyleSpec(
            title = "触达「最大输出 Token 上限」",
            advice = "回复已被截断。可在策略面板调大 max_tokens 或发送「继续」。",
            iconRes = R.drawable.ic_warning,
            isWarningTone = true
        )
        "MALFORMED_FUNCTION_CALL", "UNEXPECTED_TOOL_CALL" -> BlockedStyleSpec(
            title = "${stagePrefix}「工具 / 搜索调用格式拦截」",
            advice = "模型生成的原生工具调用格式异常导致中止，建议重试或改用应用内置联网搜索。",
            iconRes = R.drawable.ic_warning,
            isWarningTone = true
        )
        else -> BlockedStyleSpec(
            title = "服务端返回空内容（未附带具体拦截器标识）",
            advice = "HTTP 请求成功但未产出有效正文，请点击「查看原始响应」检查服务端返回字段。",
            iconRes = R.drawable.ic_info,
            isWarningTone = true
        )
    }
}

@Composable
fun BlockedNoticeCardView(
    reasonCode: String,
    providerLabel: String,
    stage: String = "",
    detail: String?,
    categories: List<String>,
    hasWireTrace: Boolean,
    isAnyStreaming: Boolean,
    onInspectResponse: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val spec = remember(reasonCode, stage, categories) { resolveBlockedSpec(reasonCode, stage, categories) }
    val translatedCategories = remember(categories) { categories.map(::translateSafetyCategory) }
    val containerColor = if (spec.isWarningTone) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
    }
    val contentColor = if (spec.isWarningTone) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val badgeBg = if (spec.isWarningTone) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(0.5.dp, contentColor.copy(alpha = 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(spec.iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = reasonCode.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = spec.advice,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.9f)
            )
            if (!detail.isNullOrBlank()) {
                SelectionContainer {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
            }
            if (translatedCategories.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    translatedCategories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBg
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (providerLabel.isNotBlank()) {
                    Text(
                        text = providerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (hasWireTrace) {
                    TextButton(
                        onClick = {
                            haptics.tick()
                            onInspectResponse()
                        }
                    ) {
                        Text("查看原始响应", color = contentColor)
                    }
                }
                TextButton(
                    enabled = !isAnyStreaming,
                    onClick = {
                        haptics.tick()
                        onRetry()
                    }
                ) {
                    Text("重试", color = contentColor)
                }
            }
        }
    }
}

@Composable
fun ResearchLogCardView(
    rounds: Int,
    backendLabel: String,
    steps: List<ResearchLogStep>,
    totalSources: Int,
    liveStatus: String?,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val isLive = !liveStatus.isNullOrBlank()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialDefault(),
        label = "researchLogChevron"
    )
    val headline = if (isLive) {
        liveStatus.orEmpty()
    } else {
        buildString {
            append("深度研究 · $rounds 轮检索")
            if (totalSources > 0) append(" · $totalSources 篇来源")
            if (backendLabel.isNotBlank()) append(" · $backendLabel")
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isLive) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            0.5.dp,
            if (isLive) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isLive && steps.isNotEmpty()) {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_public),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = headline,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isLive) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isLive) {
                    TypingDots()
                } else if (steps.isNotEmpty()) {
                    Icon(
                        painter = painterResource(R.drawable.ic_expand_more),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
            if (isLive) {
                LinearWavyProgressIndicator(
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded && !isLive && steps.isNotEmpty(),
                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    steps.forEach { st ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "第 ${st.round} 轮 · ${st.action}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                if (st.detail.isNotBlank()) {
                                    Text(
                                        text = st.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CitationsCardView(
    queries: List<String>,
    sources: List<CitationSource>,
    engine: String,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val uriHandler = LocalUriHandler.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialDefault(),
        label = "citationsChevron"
    )
    val label = buildString {
        append(if (engine.isNotBlank()) engine else "联网参考")
        if (sources.isNotEmpty()) append(" · ${sources.size} 条来源")
        else if (queries.isNotEmpty()) append(" · ${queries.size} 条检索")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_public),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (queries.isNotEmpty()) {
                        Text(
                            text = "检索词：${queries.joinToString(" / ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    sources.forEachIndexed { idx, src ->
                        val domain = remember(src.url) {
                            runCatching { java.net.URI(src.url).host?.removePrefix("www.") ?: src.url }.getOrDefault(src.url)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.tick()
                                    runCatching { uriHandler.openUri(src.url) }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "[${idx + 1}] ${src.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = domain,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
fun CompactionCardView(
    text: String,
    isStreaming: Boolean,
    highlighted: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    var expanded by rememberSaveable { mutableStateOf(isStreaming) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialDefault(),
        label = "compactChevron"
    )
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.tick()
                        expanded = !expanded
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_compress),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isStreaming) "正在压缩上下文…" else "上下文压缩检查点",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isStreaming) "正在总结历史对话" else "后续请求将从此摘要继续 · ${text.length} 字",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isStreaming) {
                    TypingDots()
                } else {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onEdit()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = "编辑摘要",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.reject()
                            onDelete()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = "删除压缩节点",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_expand_more),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
            if (isStreaming) {
                LinearWavyProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(Motion.spatialDefault()) + fadeIn(Motion.effectsDefault()),
                exit = shrinkVertically(Motion.spatialDefault()) + fadeOut(Motion.effectsFast())
            ) {
                SelectionContainer {
                    Text(
                        text = text.ifBlank { "…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                    )
                }
            }
        }
    }
}

private fun formatCompactCount(n: Int): String {
    return when {
        n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
        n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
        else -> n.toString()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssistantFooterView(
    item: ChatListItem.AssistantFooter,
    isAnyStreaming: Boolean,
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    onRegenerate: () -> Unit,
    onSwitchVariant: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenActions: () -> Unit,
    onInspectWire: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf(false) }
    var lastVariantIdx by remember(item.nodeId) { mutableIntStateOf(item.variantIndex) }
    val slideForward = item.variantIndex >= lastVariantIdx

    LaunchedEffect(item.variantIndex) {
        lastVariantIdx = item.variantIndex
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.variantCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onSwitchVariant((item.variantIndex - 1).coerceAtLeast(0))
                            },
                            enabled = item.variantIndex > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_left),
                                contentDescription = "上一版本",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedContent(
                            targetState = item.variantIndex,
                            transitionSpec = {
                                val dir = if (slideForward) 1 else -1
                                (slideInVertically(Motion.spatialFast()) { dir * it } + fadeIn(Motion.effectsFast())) togetherWith
                                    (slideOutVertically(Motion.spatialFast()) { -dir * it } + fadeOut(Motion.effectsFast()))
                            },
                            label = "variantIndex"
                        ) { idx ->
                            Text(
                                text = "${idx + 1}/${item.variantCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onSwitchVariant((item.variantIndex + 1).coerceAtMost(item.variantCount - 1))
                            },
                            enabled = item.variantIndex < item.variantCount - 1,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "下一版本",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
            }

            IconButton(
                onClick = {
                    haptics.confirm()
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("OnlyChat", item.plainText)))
                    }
                    copied = true
                },
                modifier = Modifier.size(34.dp)
            ) {
                AnimatedContent(
                    targetState = copied,
                    transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                    label = "copyFooter"
                ) { isCopied ->
                    Icon(
                        painter = painterResource(if (isCopied) R.drawable.ic_check else R.drawable.ic_copy),
                        contentDescription = "复制",
                        tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    onRegenerate()
                },
                enabled = !isAnyStreaming,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = "重新生成",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            val bookmarkShape = rememberAnimatedMorphShape(
                start = M3EShapePreset.CIRCLE.toPolygon(),
                end = M3EShapePreset.SOFT_BURST.toPolygon(),
                morphed = item.isBookmarked,
                label = "bookmarkMorph"
            )
            val bookmarkScale by animateFloatAsState(
                targetValue = if (item.isBookmarked) 1.08f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "bookmarkScale"
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .graphicsLayer {
                        scaleX = bookmarkScale
                        scaleY = bookmarkScale
                    }
                    .clip(bookmarkShape)
                    .background(
                        if (item.isBookmarked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        else androidx.compose.ui.graphics.Color.Transparent
                    )
                    .clickable {
                        haptics.toggle(!item.isBookmarked)
                        onToggleBookmark()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (item.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark
                    ),
                    contentDescription = if (item.isBookmarked) "取消收藏" else "收藏",
                    tint = if (item.isBookmarked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    onOpenActions()
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_horiz),
                    contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Right side: concise upload / cache / download token metrics + direct Wire Inspector button
            if (showUsageBar) {
                val up = item.promptTokens
                val down = item.completionTokens
                val cached = item.cachedTokens ?: 0
                if (up != null || down != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !item.wireTraceJson.isNullOrBlank()) {
                                haptics.tick()
                                onInspectWire()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End)
                    ) {
                        if (up != null) {
                            Text(
                                text = "↑${formatCompactCount(up)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val cacheWrite = item.cacheCreationTokens ?: 0
                        if (cached > 0) {
                            val hitPct = if (up != null && up > 0) {
                                ((cached * 100L) / up).toInt().coerceIn(1, 100)
                            } else null
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_bolt),
                                        contentDescription = "缓存命中",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (hitPct != null) "${formatCompactCount(cached)} · $hitPct%" else formatCompactCount(cached),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else if (cacheWrite > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_layers),
                                        contentDescription = "缓存写入",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "写 ${formatCompactCount(cacheWrite)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (down != null) {
                            Text(
                                text = "↓${formatCompactCount(down)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (!item.wireTraceJson.isNullOrBlank()) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        onInspectWire()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_data_object),
                        contentDescription = "查看请求详情 (Wire Inspector)",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        if (showUsageBar && showDetailedMetrics && !item.detailedMetricsSummary.isNullOrBlank()) {
            Text(
                text = item.detailedMetricsSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

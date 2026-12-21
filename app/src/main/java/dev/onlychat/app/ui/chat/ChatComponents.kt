package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.prefs.AttachmentStorage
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale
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
    val anims = remember { List(4) { Animatable(0f) } }
    LaunchedEffect(Unit) {
        anims.forEachIndexed { idx, anim ->
            launch {
                delay(idx * 60L)
                anim.animateTo(1f, animationSpec = Motion.expressiveDefault())
            }
        }
    }

    fun Modifier.stagger(index: Int): Modifier = graphicsLayer {
        val p = anims[index].value
        alpha = p
        translationY = (1f - p) * 28f
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .stagger(0)
                .size(96.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_app_glyph),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp)
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "开始新对话",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.stagger(1)
        )

        Spacer(Modifier.height(20.dp))

        val cardInteraction = remember { MutableInteractionSource() }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .stagger(2)
                .fillMaxWidth()
                .pressScale(cardInteraction)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {
                        haptics.tick()
                        onOpenModelPicker()
                    }
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandBadge(
                    modelId = modelId,
                    providerType = providerType,
                    providerName = providerName,
                    size = 28.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = modelName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = providerName + if (policyChips.isNotEmpty()) {
                            " · " + policyChips.take(2).joinToString(" · ")
                        } else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = "切换模型",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Column(
            modifier = Modifier.stagger(3),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!hasApiKey) {
                FilledTonalButton(onClick = onOpenSettings) {
                    Icon(
                        painter = painterResource(R.drawable.ic_key),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("配置 API Key")
                }
            }
            OutlinedButton(
                onClick = {
                    haptics.tick()
                    onOpenPolicy()
                }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tune),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("调整路由策略")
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssistantHeaderView(
    modelLabel: String,
    isStreaming: Boolean,
    isBookmarked: Boolean = false,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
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
        BrandBadge(
            modelId = modelLabel,
            size = 20.dp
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
        if (isStreaming) {
            TypingDots()
        }
    }
}

@Composable
fun ThinkingCardView(
    text: String,
    isStreaming: Boolean,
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
            initialValue = 0.45f,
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
            IconButton(
                onClick = {
                    haptics.toggle(!item.isBookmarked)
                    onToggleBookmark()
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (item.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark
                    ),
                    contentDescription = if (item.isBookmarked) "取消收藏" else "收藏",
                    tint = if (item.isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        if (cached > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_layers),
                                        contentDescription = "缓存命中",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = formatCompactCount(cached),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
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

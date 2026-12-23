package dev.onlychat.app.ui.markdown

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.LocalCodeFontFamily
import dev.onlychat.app.ui.theme.LocalTypographyOptions
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import dev.onlychat.app.ui.theme.withTabularNumerals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MarkdownBlockView(
    block: MarkdownBlock,
    modifier: Modifier = Modifier
) {
    when (block) {
        is MarkdownBlock.Heading -> HeadingView(block, modifier)
        is MarkdownBlock.Paragraph -> ParagraphView(block, modifier)
        is MarkdownBlock.CodeBlock -> CodeBlockView(block, modifier)
        is MarkdownBlock.MathBlock -> MathBlockView(block, modifier)
        is MarkdownBlock.QuoteBlock -> QuoteBlockView(block, modifier)
        is MarkdownBlock.CalloutBlock -> CalloutBlockView(block, modifier)
        is MarkdownBlock.DetailsBlock -> DetailsBlockView(block, modifier)
        is MarkdownBlock.ListBlock -> ListBlockView(block, depth = 0, modifier = modifier)
        is MarkdownBlock.TableBlock -> TableBlockView(block, modifier)
        MarkdownBlock.Divider -> HorizontalDivider(
            modifier = modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    }
}

/**
 * Builds an [AnnotatedString] from [InlineSpan]s, binding inline code to the user's
 * selected CODE font track and optionally applying purely visual Pangu spacing
 * (zero characters inserted — 100% clipboard copy purity).
 */
internal data class BuiltInlineText(
    val annotated: AnnotatedString,
    val mathSpans: List<Pair<String, String>>
)

internal fun buildInlineText(
    spans: List<InlineSpan>,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    codeFontFamily: FontFamily,
    panguEnabled: Boolean,
    codeLigatures: Boolean
): BuiltInlineText {
    val protectedRanges = ArrayList<IntRange>()
    val mathSpans = ArrayList<Pair<String, String>>()
    val annotated = buildAnnotatedString {
        fun appendSpans(list: List<InlineSpan>) {
            for (span in list) {
                when (span) {
                    is InlineSpan.Text -> append(span.text)
                    is InlineSpan.Strong -> {
                        val start = length
                        appendSpans(span.children)
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                    }
                    is InlineSpan.Emphasis -> {
                        val start = length
                        appendSpans(span.children)
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                    }
                    is InlineSpan.Strike -> {
                        val start = length
                        appendSpans(span.children)
                        addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
                    }
                    is InlineSpan.Code -> {
                        val start = length
                        append(span.code)
                        val end = length
                        if (end > start) {
                            protectedRanges.add(start until end)
                            addStyle(
                                SpanStyle(
                                    fontFamily = codeFontFamily,
                                    background = codeBg,
                                    color = codeFg,
                                    fontSize = 13.5.sp,
                                    fontFeatureSettings = if (codeLigatures) "calt, liga" else "calt 0, liga 0"
                                ),
                                start,
                                end
                            )
                        }
                    }
                    is InlineSpan.Math -> {
                        val start = length
                        val id = "m_${mathSpans.size}"
                        mathSpans += id to span.latex
                        appendInlineContent(id = id, alternateText = "$${span.latex}$")
                        if (length > start) {
                            protectedRanges.add(start until length)
                        }
                    }
                    is InlineSpan.Link -> {
                        val url = span.url.trim()
                        val start = length
                        val linkStyle = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
                            withLink(LinkAnnotation.Url(url = url, styles = linkStyle)) {
                                appendSpans(span.children)
                            }
                        } else {
                            appendSpans(span.children)
                            addStyle(
                                SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                ),
                                start,
                                length
                            )
                        }
                        if (length > start) {
                            protectedRanges.add(start until length)
                        }
                    }
                }
            }
        }
        appendSpans(spans)

        if (panguEnabled) {
            val raw = toAnnotatedString().text
            val boundaries = PanguVisualSpacing.findVisualSpacingIndices(raw, protectedRanges)
            for (idx in boundaries) {
                addStyle(SpanStyle(letterSpacing = 0.16.em), idx, idx + 1)
            }
        }
    }
    return BuiltInlineText(annotated = annotated, mathSpans = mathSpans)
}

internal fun buildInlineAnnotatedString(
    spans: List<InlineSpan>,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    codeFontFamily: FontFamily,
    panguEnabled: Boolean,
    codeLigatures: Boolean
): AnnotatedString = buildInlineText(
    spans = spans,
    codeBg = codeBg,
    codeFg = codeFg,
    linkColor = linkColor,
    codeFontFamily = codeFontFamily,
    panguEnabled = panguEnabled,
    codeLigatures = codeLigatures
).annotated

@Composable
private fun RichInlineText(
    spans: List<InlineSpan>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null
) {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val linkColor = MaterialTheme.colorScheme.primary
    val codeFont = LocalCodeFontFamily.current
    val typoOptions = LocalTypographyOptions.current
    val density = LocalDensity.current

    val built = remember(spans, codeBg, codeFg, linkColor, codeFont, typoOptions.panguSpacing, typoOptions.codeLigatures) {
        buildInlineText(
            spans = spans,
            codeBg = codeBg,
            codeFg = codeFg,
            linkColor = linkColor,
            codeFontFamily = codeFont,
            panguEnabled = typoOptions.panguSpacing,
            codeLigatures = typoOptions.codeLigatures
        )
    }

    val fontSizeSp = if (style.fontSize.isSp) style.fontSize else 15.sp
    val mathPx = with(density) { (fontSizeSp * 1.05f).toPx() }
    val colorArgb = color.toArgb()

    val inlineContent = remember(built.mathSpans, mathPx, colorArgb, codeFont, codeBg, codeFg) {
        if (built.mathSpans.isEmpty()) {
            emptyMap()
        } else {
            built.mathSpans.associate { (id, latex) ->
                val rendered = MathRenderer.render(
                    latex = latex,
                    textSizePx = mathPx,
                    colorArgb = colorArgb,
                    isDisplay = false
                )
                if (rendered != null) {
                    val widthSp = with(density) { rendered.widthPx.toSp() }
                    val heightSp = with(density) { rendered.heightPx.toSp() }
                    id to InlineTextContent(
                        placeholder = Placeholder(
                            width = widthSp,
                            height = heightSp,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                        )
                    ) {
                        Image(
                            bitmap = rendered.bitmap,
                            contentDescription = latex,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                } else {
                    val fallbackLen = (latex.length.coerceIn(2, 24) * 0.62f).em
                    id to InlineTextContent(
                        placeholder = Placeholder(
                            width = fallbackLen,
                            height = 1.25.em,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                        )
                    ) {
                        Text(
                            text = latex,
                            fontFamily = codeFont,
                            fontSize = 12.5.sp,
                            color = codeFg,
                            maxLines = 1,
                            modifier = Modifier
                                .background(codeBg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 3.dp)
                        )
                    }
                }
            }
        }
    }

    Text(
        text = built.annotated,
        inlineContent = inlineContent,
        style = style,
        color = color,
        textAlign = textAlign,
        modifier = modifier
    )
}

@Composable
private fun MathBlockView(block: MarkdownBlock.MathBlock, modifier: Modifier) {
    val density = LocalDensity.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val codeStyle = rememberCodeTextStyle()
    val fgColor = MaterialTheme.colorScheme.onSurface
    val colorArgb = fgColor.toArgb()
    val mathPx = with(density) { 18.sp.toPx() }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    val rendered = remember(block.latex, block.isClosed, mathPx, colorArgb) {
        if (!block.isClosed) null
        else MathRenderer.render(
            latex = block.latex,
            textSizePx = mathPx,
            colorArgb = colorArgb,
            isDisplay = true
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (block.isClosed) "LaTeX" else "LaTeX（输入中…）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.confirm()
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("LaTeX", block.latex)))
                        }
                        copied = true
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        painter = painterResource(if (copied) R.drawable.ic_check else R.drawable.ic_copy),
                        contentDescription = "复制 LaTeX",
                        tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (rendered != null) {
                val widthDp = with(density) { rendered.widthPx.toDp() }
                val heightDp = with(density) { rendered.heightPx.toDp() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = rendered.bitmap,
                        contentDescription = block.latex,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = widthDp, height = heightDp)
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        text = block.latex,
                        style = codeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeadingView(block: MarkdownBlock.Heading, modifier: Modifier) {
    // Heading proximity spacing per docs/TYPOGRAPHY_SPEC.md (far from above, close to below)
    val style = when (block.level) {
        1 -> MaterialTheme.typography.titleLarge
        2 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }
    val topPad = when (block.level) {
        1 -> 16.dp
        2 -> 14.dp
        else -> 10.dp
    }
    val bottomPad = when (block.level) {
        1 -> 4.dp
        2 -> 3.dp
        else -> 2.dp
    }
    RichInlineText(
        spans = block.spans,
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = topPad, bottom = bottomPad)
    )
}

@Composable
private fun ParagraphView(block: MarkdownBlock.Paragraph, modifier: Modifier) {
    RichInlineText(
        spans = block.spans,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(vertical = 2.dp)
    )
}

@Composable
private fun QuoteBlockView(block: MarkdownBlock.QuoteBlock, modifier: Modifier) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .drawBehind {
                drawLine(
                    color = barColor,
                    start = Offset(4.dp.toPx(), 2.dp.toPx()),
                    end = Offset(4.dp.toPx(), size.height - 2.dp.toPx()),
                    strokeWidth = 3.dp.toPx()
                )
            }
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        block.blocks.forEach { inner ->
            MarkdownBlockView(inner)
        }
    }
}

private data class CalloutPalette(
    val accent: Color,
    val container: Color,
    val iconRes: Int
)

@Composable
private fun rememberCalloutPalette(type: CalloutType): CalloutPalette {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val outline = MaterialTheme.colorScheme.outline
    val neutralText = MaterialTheme.colorScheme.onSurfaceVariant
    val containerBase = MaterialTheme.colorScheme.surfaceContainerHigh
    return remember(type, isDark, outline, neutralText, containerBase) {
        val (accent, iconRes) = when (type) {
            CalloutType.NOTE -> (if (isDark) Color(0xFF93C5FD) else Color(0xFF2563EB)) to R.drawable.ic_edit
            CalloutType.ABSTRACT -> (if (isDark) Color(0xFF67E8F9) else Color(0xFF0891B2)) to R.drawable.ic_description
            CalloutType.INFO -> (if (isDark) Color(0xFFA5B4FC) else Color(0xFF4F46E5)) to R.drawable.ic_info
            CalloutType.TODO -> (if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7)) to R.drawable.ic_check_circle
            CalloutType.TIP -> (if (isDark) Color(0xFF5EEAD4) else Color(0xFF0D9488)) to R.drawable.ic_lightbulb
            CalloutType.SUCCESS -> (if (isDark) Color(0xFF86EFAC) else Color(0xFF16A34A)) to R.drawable.ic_check_circle_filled
            CalloutType.QUESTION -> (if (isDark) Color(0xFFFCD34D) else Color(0xFFD97706)) to R.drawable.ic_help
            CalloutType.WARNING -> (if (isDark) Color(0xFFFDBA74) else Color(0xFFEA580C)) to R.drawable.ic_warning
            CalloutType.FAILURE -> (if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)) to R.drawable.ic_error
            CalloutType.DANGER -> (if (isDark) Color(0xFFFDA4AF) else Color(0xFFBE123C)) to R.drawable.ic_bolt
            CalloutType.BUG -> (if (isDark) Color(0xFFFDA4AF) else Color(0xFFE11D48)) to R.drawable.ic_bug_report
            CalloutType.EXAMPLE -> (if (isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)) to R.drawable.ic_code
            CalloutType.QUOTE -> (if (isDark) neutralText else outline) to R.drawable.ic_format_quote
        }
        val bgAlpha = if (isDark) 0.14f else 0.09f
        val container = if (type == CalloutType.QUOTE) {
            containerBase.copy(alpha = 0.7f)
        } else {
            accent.copy(alpha = bgAlpha)
        }
        CalloutPalette(accent = accent, container = container, iconRes = iconRes)
    }
}

@Composable
private fun CalloutBlockView(block: MarkdownBlock.CalloutBlock, modifier: Modifier) {
    val palette = rememberCalloutPalette(block.type)
    val haptics = rememberHaptics()
    var expanded by remember(block.type, block.defaultExpanded, block.title.hashCode()) {
        mutableStateOf(if (block.collapsible) block.defaultExpanded else true)
    }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialFast(),
        label = "calloutChevron"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = palette.container,
        border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = palette.accent,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(3.5.dp.toPx(), size.height)
                    )
                }
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { m ->
                            if (block.collapsible) {
                                m.clickable {
                                    haptics.tick()
                                    expanded = !expanded
                                }
                            } else m
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(palette.iconRes),
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    RichInlineText(
                        spans = block.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accent,
                        modifier = Modifier.weight(1f)
                    )
                    if (block.collapsible) {
                        Icon(
                            painter = painterResource(R.drawable.ic_expand_more),
                            contentDescription = if (expanded) "收起" else "展开",
                            tint = palette.accent,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(chevronRot)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = expanded && block.blocks.isNotEmpty(),
                    enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                    exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        block.blocks.forEach { inner ->
                            MarkdownBlockView(inner)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsBlockView(block: MarkdownBlock.DetailsBlock, modifier: Modifier) {
    val haptics = rememberHaptics()
    var expanded by remember(block.defaultOpen, block.summary.hashCode()) { mutableStateOf(block.defaultOpen) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spatialFast(),
        label = "detailsChevron"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRot)
                )
                RichInlineText(
                    spans = block.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            AnimatedVisibility(
                visible = expanded && block.blocks.isNotEmpty(),
                enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    block.blocks.forEach { inner ->
                        MarkdownBlockView(inner)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListBlockView(
    block: MarkdownBlock.ListBlock,
    depth: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (depth > 0) 14.dp else 0.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        block.items.forEachIndexed { idx, item ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                when {
                    item.taskChecked != null -> {
                        Icon(
                            painter = painterResource(
                                if (item.taskChecked) R.drawable.ic_check_box
                                else R.drawable.ic_check_box_outline_blank
                            ),
                            contentDescription = if (item.taskChecked) "已完成" else "未完成",
                            tint = if (item.taskChecked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(top = 4.dp, end = 8.dp)
                                .size(19.dp)
                        )
                    }
                    block.ordered -> {
                        Text(
                            text = "${block.startIndex + idx}.",
                            style = MaterialTheme.typography.bodyLarge.withTabularNumerals(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    else -> {
                        val marker = when (depth % 3) {
                            0 -> "•"
                            1 -> "◦"
                            else -> "▪"
                        }
                        Text(
                            text = marker,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item.blocks.forEach { child ->
                        when (child) {
                            is MarkdownBlock.ListBlock -> ListBlockView(child, depth = depth + 1)
                            else -> MarkdownBlockView(child)
                        }
                    }
                }
            }
        }
    }
}

private fun estimateSpansDisplayLen(spans: List<InlineSpan>): Int {
    var total = 0
    for (s in spans) {
        total += when (s) {
            is InlineSpan.Text -> s.text.sumOf { if (it.code > 127) 2L else 1L }.toInt()
            is InlineSpan.Code -> s.code.length + 2
            is InlineSpan.Math -> s.latex.length.coerceIn(4, 24)
            is InlineSpan.Strong -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Emphasis -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Strike -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Link -> estimateSpansDisplayLen(s.children)
        }
    }
    return total
}

private fun TableAlignment.toTextAlign(): TextAlign = when (this) {
    TableAlignment.LEFT -> TextAlign.Start
    TableAlignment.CENTER -> TextAlign.Center
    TableAlignment.RIGHT -> TextAlign.End
}

@Composable
private fun TableBlockView(block: MarkdownBlock.TableBlock, modifier: Modifier) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val headerBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceFadeColor = MaterialTheme.colorScheme.surface
    val scroll = rememberScrollState()
    val colCount = remember(block) {
        maxOf(block.headers.size, block.rows.maxOfOrNull { it.size } ?: 0)
    }
    val colWidths = remember(block, colCount) {
        List(colCount) { cIdx ->
            var maxLen = block.headers.getOrNull(cIdx)?.let(::estimateSpansDisplayLen) ?: 4
            for (row in block.rows) {
                val len = row.getOrNull(cIdx)?.let(::estimateSpansDisplayLen) ?: 0
                if (len > maxLen) maxLen = len
            }
            (maxLen * 8.5f + 28f).coerceIn(76f, 240f).dp
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Box(modifier = Modifier.horizontalScroll(scroll)) {
            Column {
                if (block.headers.isNotEmpty()) {
                    Row(modifier = Modifier.background(headerBg)) {
                        for (cIdx in 0 until colCount) {
                            val cell = block.headers.getOrNull(cIdx).orEmpty()
                            val align = block.alignments.getOrElse(cIdx) { TableAlignment.LEFT }.toTextAlign()
                            RichInlineText(
                                spans = cell,
                                style = MaterialTheme.typography.labelLarge.withTabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = align,
                                modifier = Modifier
                                    .width(colWidths[cIdx])
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = borderColor)
                }
                block.rows.forEachIndexed { rIdx, row ->
                    Row {
                        for (cIdx in 0 until colCount) {
                            val cell = row.getOrNull(cIdx).orEmpty()
                            val align = block.alignments.getOrElse(cIdx) { TableAlignment.LEFT }.toTextAlign()
                            RichInlineText(
                                spans = cell,
                                style = MaterialTheme.typography.bodyMedium.withTabularNumerals(),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = align,
                                modifier = Modifier
                                    .width(colWidths[cIdx])
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    if (rIdx < block.rows.lastIndex) {
                        HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
                    }
                }
            }
        }
        // Subtle right-edge scroll cue when wide tables overflow horizontally
        if (scroll.canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(20.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, surfaceFadeColor.copy(alpha = 0.72f))
                        )
                    )
            )
        }
    }
}

@Composable
private fun CodeBlockView(block: MarkdownBlock.CodeBlock, modifier: Modifier) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val codeStyle = rememberCodeTextStyle()
    val lineCount = remember(block.code) { block.code.count { it == '\n' } + 1 }
    val isCollapsible = block.isClosed && lineCount > 30
    var expanded by remember(block.code.hashCode()) { mutableStateOf(!isCollapsible) }
    var copied by remember { mutableStateOf(false) }

    var highlighted by remember(block.code, block.language, block.isClosed, isDark) {
        mutableStateOf(AnnotatedString(block.code))
    }

    LaunchedEffect(block.code, block.language, block.isClosed, isDark) {
        if (block.isClosed) {
            val result = withContext(Dispatchers.Default) {
                CodeHighlighter.highlight(block.code, block.language, isDark)
            }
            highlighted = result
        } else {
            highlighted = AnnotatedString(block.code)
        }
    }

    val displayText = if (expanded || !isCollapsible) {
        highlighted
    } else {
        remember(highlighted) {
            val text = highlighted.text
            var nl = 0
            var cut = text.length
            for (i in text.indices) {
                if (text[i] == '\n') {
                    nl++
                    if (nl >= 18) {
                        cut = i
                        break
                    }
                }
            }
            highlighted.subSequence(0, cut)
        }
    }

    val haptics = rememberHaptics()
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_code),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = block.language.ifBlank { "code" } + if (!block.isClosed) " · 生成中" else " · $lineCount 行",
                    style = MaterialTheme.typography.labelMedium.withTabularNumerals(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.confirm()
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("OnlyChat Code", block.code)))
                        }
                        copied = true
                    }
                ) {
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = { fadeIn(Motion.effectsFast()) togetherWith fadeOut(Motion.effectsFast()) },
                        label = "codeCopy"
                    ) { isCopied ->
                        Icon(
                            painter = painterResource(if (isCopied) R.drawable.ic_check else R.drawable.ic_copy),
                            contentDescription = "复制代码",
                            tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = displayText,
                        style = codeStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                    )
                }
            }

            if (isCollapsible) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(
                    onClick = {
                        haptics.tick()
                        expanded = !expanded
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (expanded) "收起代码" else "展开全部 $lineCount 行",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

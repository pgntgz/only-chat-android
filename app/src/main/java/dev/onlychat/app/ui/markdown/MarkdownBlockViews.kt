package dev.onlychat.app.ui.markdown

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.CodeTextStyle
import dev.onlychat.app.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
        is MarkdownBlock.QuoteBlock -> QuoteBlockView(block, modifier)
        is MarkdownBlock.ListBlock -> ListBlockView(block, modifier)
        is MarkdownBlock.TableBlock -> TableBlockView(block, modifier)
        MarkdownBlock.Divider -> HorizontalDivider(
            modifier = modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun rememberInlineAnnotated(spans: List<InlineSpan>): AnnotatedString {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(spans, codeBg, codeFg, linkColor) {
        buildAnnotatedString {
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
                            append(" ${span.code} ")
                            addStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    background = codeBg,
                                    color = codeFg,
                                    fontSize = 13.sp
                                ),
                                start,
                                length
                            )
                        }
                        is InlineSpan.Link -> {
                            val url = span.url.trim()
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
                                val start = length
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
                        }
                    }
                }
            }
            appendSpans(spans)
        }
    }
}

@Composable
private fun HeadingView(block: MarkdownBlock.Heading, modifier: Modifier) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.titleLarge
        2 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }
    Text(
        text = rememberInlineAnnotated(block.spans),
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun ParagraphView(block: MarkdownBlock.Paragraph, modifier: Modifier) {
    Text(
        text = rememberInlineAnnotated(block.spans),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

@Composable
private fun QuoteBlockView(block: MarkdownBlock.QuoteBlock, modifier: Modifier) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = barColor,
                    start = Offset(4.dp.toPx(), 2.dp.toPx()),
                    end = Offset(4.dp.toPx(), size.height - 2.dp.toPx()),
                    strokeWidth = 3.dp.toPx()
                )
            }
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        block.blocks.forEach { inner ->
            MarkdownBlockView(inner)
        }
    }
}

@Composable
private fun ListBlockView(block: MarkdownBlock.ListBlock, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        block.items.forEachIndexed { idx, spans ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (block.ordered) "${block.startIndex + idx}." else "•",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = rememberInlineAnnotated(spans),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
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
            is InlineSpan.Strong -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Emphasis -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Strike -> estimateSpansDisplayLen(s.children)
            is InlineSpan.Link -> estimateSpansDisplayLen(s.children)
        }
    }
    return total
}

@Composable
private fun TableBlockView(block: MarkdownBlock.TableBlock, modifier: Modifier) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val headerBg = MaterialTheme.colorScheme.surfaceContainerHigh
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
            (maxLen * 9 + 28).coerceIn(84, 220).dp
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .horizontalScroll(scroll)
    ) {
        Column {
            if (block.headers.isNotEmpty()) {
                Row(
                    modifier = Modifier.background(headerBg)
                ) {
                    for (cIdx in 0 until colCount) {
                        val cell = block.headers.getOrNull(cIdx).orEmpty()
                        Text(
                            text = rememberInlineAnnotated(cell),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .width(colWidths[cIdx])
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                HorizontalDivider(color = borderColor)
            }
            block.rows.forEachIndexed { rIdx, row ->
                Row {
                    for (cIdx in 0 until colCount) {
                        val cell = row.getOrNull(cIdx).orEmpty()
                        Text(
                            text = rememberInlineAnnotated(cell),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .width(colWidths[cIdx])
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                if (rIdx < block.rows.lastIndex) {
                    HorizontalDivider(color = borderColor)
                }
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MarkdownBlock.CodeBlock, modifier: Modifier) {
    val clipboard = LocalClipboardManager.current
    val isDark = isSystemInDarkTheme()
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
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.confirm()
                        clipboard.setText(AnnotatedString(block.code))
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
                        style = CodeTextStyle.copy(color = MaterialTheme.colorScheme.onSurface)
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

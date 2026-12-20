package dev.onlychat.app.ui.markdown

import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock as CmTableBlock
import org.commonmark.ext.gfm.tables.TableBody
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

object MarkdownParser {

    private val parser: Parser = Parser.builder()
        .extensions(
            listOf(
                TablesExtension.create(),
                StrikethroughExtension.create()
            )
        )
        .build()

    fun parse(markdown: String, isStreaming: Boolean = false): List<MarkdownBlock> {
        if (markdown.isEmpty()) return emptyList()

        val hasUnclosedFence = isStreaming && hasUnclosedFencedCodeBlock(markdown)
        val normalized = normalizeCjkEmphasis(markdown)
        val doc = parser.parse(normalized)
        val rawBlocks = convertContainer(doc)

        if (!hasUnclosedFence || rawBlocks.isEmpty()) return rawBlocks

        val lastIndex = rawBlocks.lastIndex
        val last = rawBlocks[lastIndex]
        return if (last is MarkdownBlock.CodeBlock) {
            rawBlocks.toMutableList().apply {
                this[lastIndex] = last.copy(isClosed = false)
            }
        } else {
            rawBlocks
        }
    }

    /**
     * CommonMark's strict left/right flanking delimiter rules fail when `**`, `*`, or `~~`
     * touches CJK punctuation (e.g. `你好**“世界”**吗`, `**（重点）**说明`, `**标题：**正文`).
     * This inserts zero-width spaces around delimiter boundaries outside code blocks/spans
     * so CommonMark parses them reliably; any remaining ZWSPs are stripped from Text spans.
     */
    internal fun normalizeCjkEmphasis(markdown: String): String {
        if (markdown.indexOf('*') < 0 && markdown.indexOf('~') < 0) return markdown
        val lines = markdown.split('\n')
        val out = StringBuilder(markdown.length + 16)
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0

        for (i in lines.indices) {
            val line = lines[i]
            if (i > 0) out.append('\n')
            val trimmed = line.trimStart()
            if (!inFence) {
                val marker = when {
                    trimmed.startsWith("```") -> '`'
                    trimmed.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = trimmed.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                        out.append(line)
                        continue
                    }
                }
            } else {
                val count = trimmed.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && trimmed.drop(count).isBlank()) {
                    inFence = false
                }
                out.append(line)
                continue
            }
            out.append(normalizeInlineCjkEmphasis(line))
        }
        return out.toString()
    }

    private fun normalizeInlineCjkEmphasis(line: String): String {
        if (line.indexOf('*') < 0 && line.indexOf('~') < 0) return line
        val sb = StringBuilder(line.length + 8)
        var i = 0
        val n = line.length
        while (i < n) {
            val c = line[i]
            // Skip inline code spans untouched
            if (c == '`') {
                var ticks = 0
                while (i + ticks < n && line[i + ticks] == '`') ticks++
                val closeIdx = findClosingBackticks(line, i + ticks, ticks)
                if (closeIdx >= 0) {
                    sb.append(line, i, closeIdx + ticks)
                    i = closeIdx + ticks
                    continue
                } else {
                    sb.append(line, i, i + ticks)
                    i += ticks
                    continue
                }
            }
            if ((c == '*' || c == '~') && (i + 1 < n && line[i + 1] == c || c == '*')) {
                var run = 0
                while (i + run < n && line[i + run] == c) run++
                val prev = if (i > 0) line[i - 1] else '\n'
                val next = if (i + run < n) line[i + run] else '\n'
                val prevIsCjkOrWord = !prev.isWhitespace() && prev != '\u200B'
                val nextIsCjkOrWord = !next.isWhitespace() && next != '\u200B'
                val prevIsPunct = isUnicodePunctuation(prev)
                val nextIsPunct = isUnicodePunctuation(next)

                val needBefore = prevIsPunct && nextIsCjkOrWord && nextIsPunct
                val needAfter = prevIsPunct && prevIsCjkOrWord && nextIsCjkOrWord
                val insertBeforeZwsp = needBefore || (isCjkPunctuation(prev) && nextIsCjkOrWord)
                val insertAfterZwsp = (prevIsCjkOrWord && isCjkPunctuation(next)) || (needAfter && isCjkPunctuation(prev))

                if (insertBeforeZwsp && sb.isNotEmpty() && sb[sb.length - 1] != '\u200B') {
                    sb.append('\u200B')
                }
                sb.append(line, i, i + run)
                if (insertAfterZwsp) {
                    sb.append('\u200B')
                }
                i += run
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun findClosingBackticks(line: String, start: Int, count: Int): Int {
        var idx = start
        val n = line.length
        while (idx < n) {
            if (line[idx] == '`') {
                var run = 0
                while (idx + run < n && line[idx + run] == '`') run++
                if (run == count) return idx
                idx += run
            } else {
                idx++
            }
        }
        return -1
    }

    private fun isUnicodePunctuation(c: Char): Boolean {
        val t = Character.getType(c)
        return t == Character.CONNECTOR_PUNCTUATION.toInt() ||
            t == Character.DASH_PUNCTUATION.toInt() ||
            t == Character.START_PUNCTUATION.toInt() ||
            t == Character.END_PUNCTUATION.toInt() ||
            t == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
            t == Character.FINAL_QUOTE_PUNCTUATION.toInt() ||
            t == Character.OTHER_PUNCTUATION.toInt()
    }

    private fun isCjkPunctuation(c: Char): Boolean {
        if (c.code < 0x2000) return false
        return isUnicodePunctuation(c)
    }

    internal fun hasUnclosedFencedCodeBlock(text: String): Boolean {
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            if (!inFence) {
                val marker = when {
                    trimmed.startsWith("```") -> '`'
                    trimmed.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = trimmed.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                    }
                }
            } else {
                val count = trimmed.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && trimmed.drop(count).isBlank()) {
                    inFence = false
                }
            }
        }
        return inFence
    }

    private fun convertContainer(container: Node): List<MarkdownBlock> {
        val result = mutableListOf<MarkdownBlock>()
        var node = container.firstChild
        while (node != null) {
            convertBlock(node)?.let { result += it }
            node = node.next
        }
        return result
    }

    private fun convertBlock(node: Node): MarkdownBlock? = when (node) {
        is Heading -> MarkdownBlock.Heading(node.level, collectInline(node))
        is Paragraph -> MarkdownBlock.Paragraph(collectInline(node))
        is FencedCodeBlock -> MarkdownBlock.CodeBlock(
            language = node.info.orEmpty().trim().substringBefore(' '),
            code = node.literal.removeSuffix("\n"),
            isClosed = true
        )
        is IndentedCodeBlock -> MarkdownBlock.CodeBlock(
            language = "",
            code = node.literal.removeSuffix("\n"),
            isClosed = true
        )
        is BlockQuote -> MarkdownBlock.QuoteBlock(convertContainer(node))
        is BulletList -> MarkdownBlock.ListBlock(
            ordered = false,
            startIndex = 1,
            items = collectListItems(node)
        )
        is OrderedList -> MarkdownBlock.ListBlock(
            ordered = true,
            startIndex = node.markerStartNumber ?: 1,
            items = collectListItems(node)
        )
        is CmTableBlock -> convertTable(node)
        is ThematicBreak -> MarkdownBlock.Divider
        else -> {
            val inline = collectInline(node)
            if (inline.isNotEmpty()) MarkdownBlock.Paragraph(inline) else null
        }
    }

    private fun collectListItems(listNode: Node): List<List<InlineSpan>> {
        val items = mutableListOf<List<InlineSpan>>()
        var child = listNode.firstChild
        while (child != null) {
            if (child is ListItem) {
                val spans = mutableListOf<InlineSpan>()
                var itemChild = child.firstChild
                var first = true
                while (itemChild != null) {
                    if (!first) spans += InlineSpan.Text("\n")
                    when (itemChild) {
                        is Paragraph -> spans += collectInline(itemChild)
                        is BulletList -> {
                            collectListItems(itemChild).forEach { sub ->
                                spans += InlineSpan.Text("  • ")
                                spans += sub
                                spans += InlineSpan.Text("\n")
                            }
                        }
                        is OrderedList -> {
                            collectListItems(itemChild).forEachIndexed { idx, sub ->
                                spans += InlineSpan.Text("  ${(itemChild.markerStartNumber ?: 1) + idx}. ")
                                spans += sub
                                spans += InlineSpan.Text("\n")
                            }
                        }
                        else -> spans += collectInline(itemChild)
                    }
                    first = false
                    itemChild = itemChild.next
                }
                items += normalizeTaskListMarker(spans)
            }
            child = child.next
        }
        return items
    }

    private fun normalizeTaskListMarker(spans: List<InlineSpan>): List<InlineSpan> {
        val first = spans.firstOrNull() as? InlineSpan.Text ?: return spans
        return when {
            first.text.startsWith("[x] ") || first.text.startsWith("[X] ") -> {
                listOf(InlineSpan.Text("☑ " + first.text.drop(4))) + spans.drop(1)
            }
            first.text.startsWith("[ ] ") -> {
                listOf(InlineSpan.Text("☐ " + first.text.drop(4))) + spans.drop(1)
            }
            else -> spans
        }
    }

    private fun convertTable(table: CmTableBlock): MarkdownBlock.TableBlock {
        val headers = mutableListOf<List<InlineSpan>>()
        val rows = mutableListOf<List<List<InlineSpan>>>()
        var child = table.firstChild
        while (child != null) {
            when (child) {
                is TableHead -> {
                    val row = child.firstChild as? TableRow
                    if (row != null) {
                        var cell = row.firstChild
                        while (cell != null) {
                            if (cell is TableCell) headers += collectInline(cell)
                            cell = cell.next
                        }
                    }
                }
                is TableBody -> {
                    var row = child.firstChild
                    while (row != null) {
                        if (row is TableRow) {
                            val rowCells = mutableListOf<List<InlineSpan>>()
                            var cell = row.firstChild
                            while (cell != null) {
                                if (cell is TableCell) rowCells += collectInline(cell)
                                cell = cell.next
                            }
                            rows += rowCells
                        }
                        row = row.next
                    }
                }
            }
            child = child.next
        }
        return MarkdownBlock.TableBlock(headers, rows)
    }

    private fun collectInline(parent: Node): List<InlineSpan> {
        val out = mutableListOf<InlineSpan>()
        var node = parent.firstChild
        while (node != null) {
            when (node) {
                is Text -> {
                    val cleaned = node.literal.replace("\u200B", "")
                    if (cleaned.isNotEmpty()) out += InlineSpan.Text(cleaned)
                }
                is Code -> out += InlineSpan.Code(node.literal)
                is StrongEmphasis -> out += InlineSpan.Strong(collectInline(node))
                is Emphasis -> out += InlineSpan.Emphasis(collectInline(node))
                is Strikethrough -> out += InlineSpan.Strike(collectInline(node))
                is Link -> out += InlineSpan.Link(node.destination, collectInline(node))
                is Image -> {
                    val alt = collectInline(node).joinToString("") { span ->
                        when (span) {
                            is InlineSpan.Text -> span.text
                            else -> ""
                        }
                    }.ifBlank { "图片" }
                    if (node.destination.isNotBlank()) {
                        out += InlineSpan.Link(node.destination, listOf(InlineSpan.Text("[图片: $alt]")))
                    } else {
                        out += InlineSpan.Text("[图片: $alt]")
                    }
                }
                is HtmlInline -> {
                    val tag = node.literal.trim().lowercase()
                    when {
                        tag == "<br>" || tag == "<br/>" || tag == "<br />" -> out += InlineSpan.Text("\n")
                    }
                }
                is SoftLineBreak -> out += InlineSpan.Text("\n")
                is HardLineBreak -> out += InlineSpan.Text("\n")
                else -> out += collectInline(node)
            }
            node = node.next
        }
        return out
    }
}

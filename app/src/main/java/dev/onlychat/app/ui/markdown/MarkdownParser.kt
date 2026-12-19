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
        val doc = parser.parse(markdown)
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
                items += spans
            }
            child = child.next
        }
        return items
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
                is Text -> out += InlineSpan.Text(node.literal)
                is Code -> out += InlineSpan.Code(node.literal)
                is StrongEmphasis -> out += InlineSpan.Strong(collectInline(node))
                is Emphasis -> out += InlineSpan.Emphasis(collectInline(node))
                is Strikethrough -> out += InlineSpan.Strike(collectInline(node))
                is Link -> out += InlineSpan.Link(node.destination, collectInline(node))
                is SoftLineBreak -> out += InlineSpan.Text("\n")
                is HardLineBreak -> out += InlineSpan.Text("\n")
                else -> out += collectInline(node)
            }
            node = node.next
        }
        return out
    }
}

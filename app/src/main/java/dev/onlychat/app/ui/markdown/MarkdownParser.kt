package dev.onlychat.app.ui.markdown

import org.commonmark.ext.autolink.AutolinkExtension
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
import org.commonmark.node.HtmlBlock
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
                StrikethroughExtension.create(),
                AutolinkExtension.create()
            )
        )
        .build()

    private val CALLOUT_HEADER_REGEX = Regex("^\\[!([a-zA-Z]+)]([+-])?(?:[ \\t]+(.*))?$")
    private val DETAILS_OPEN_REGEX = Regex("^<details(\\s+open(?:=[\"']?true[\"']?)?)?\\s*>\\s*$", RegexOption.IGNORE_CASE)
    private val DETAILS_CLOSE_REGEX = Regex("^</details\\s*>\\s*$", RegexOption.IGNORE_CASE)
    private val SUMMARY_INLINE_REGEX = Regex("^<summary\\s*>(.*?)</summary\\s*>\\s*$", RegexOption.IGNORE_CASE)
    private val DETAILS_FULL_SINGLE_BLOCK = Regex(
        "<details(\\s+open(?:=[\"']?true[\"']?)?)?\\s*>\\s*(?:<summary\\s*>(.*?)</summary\\s*>)?([\\s\\S]*?)</details\\s*>",
        RegexOption.IGNORE_CASE
    )

    fun parse(markdown: String, isStreaming: Boolean = false): List<MarkdownBlock> {
        if (markdown.isEmpty()) return emptyList()

        val hasUnclosedFence = isStreaming && hasUnclosedFencedCodeBlock(markdown)
        val rawBlocks = parseWithDetails(markdown)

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
     * Extracts top-level `<details>...</details>` blocks outside fenced code blocks
     * and parses inner Markdown recursively, keeping CommonMark parsing pure everywhere else.
     */
    private fun parseWithDetails(markdown: String): List<MarkdownBlock> {
        if (!markdown.contains("<details", ignoreCase = true)) {
            return parsePureMarkdown(markdown)
        }
        val lines = markdown.split('\n')
        val result = ArrayList<MarkdownBlock>()
        val buffer = StringBuilder()

        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0
        var i = 0

        fun flushBuffer() {
            val chunk = buffer.toString()
            if (chunk.isNotBlank()) {
                result.addAll(parsePureMarkdown(chunk))
            }
            buffer.setLength(0)
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Track fenced code blocks so literal `<details>` inside code is never hijacked
            val startTrim = line.trimStart()
            if (!inFence) {
                val marker = when {
                    startTrim.startsWith("```") -> '`'
                    startTrim.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = startTrim.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                        buffer.append(line).append('\n')
                        i++
                        continue
                    }
                }
            } else {
                val count = startTrim.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && startTrim.drop(count).isBlank()) {
                    inFence = false
                }
                buffer.append(line).append('\n')
                i++
                continue
            }

            // Detect `<details>` opening line
            val openMatch = DETAILS_OPEN_REGEX.matchEntire(trimmed)
            if (openMatch != null) {
                val isOpen = !openMatch.groupValues[1].isBlank()
                var depth = 1
                var closeIdx = -1
                var j = i + 1
                var innerFence = false
                var innerFenceChar = '`'
                var innerFenceLen = 0
                while (j < lines.size) {
                    val innerLine = lines[j]
                    val innerStart = innerLine.trimStart()
                    if (!innerFence) {
                        val m = when {
                            innerStart.startsWith("```") -> '`'
                            innerStart.startsWith("~~~") -> '~'
                            else -> null
                        }
                        if (m != null) {
                            val c = innerStart.takeWhile { it == m }.length
                            if (c >= 3) {
                                innerFence = true
                                innerFenceChar = m
                                innerFenceLen = c
                                j++
                                continue
                            }
                        }
                    } else {
                        val c = innerStart.takeWhile { it == innerFenceChar }.length
                        if (c >= innerFenceLen && innerStart.drop(c).isBlank()) innerFence = false
                        j++
                        continue
                    }

                    val innerTrim = innerLine.trim()
                    if (DETAILS_OPEN_REGEX.matches(innerTrim)) {
                        depth++
                    } else if (DETAILS_CLOSE_REGEX.matches(innerTrim)) {
                        depth--
                        if (depth == 0) {
                            closeIdx = j
                            break
                        }
                    }
                    j++
                }

                if (closeIdx > i) {
                    flushBuffer()
                    val innerLines = lines.subList(i + 1, closeIdx)
                    var summarySpans: List<InlineSpan> = listOf(InlineSpan.Text("展开详情"))
                    var bodyStart = 0
                    val firstNonBlank = innerLines.indexOfFirst { it.isNotBlank() }
                    if (firstNonBlank >= 0) {
                        val sm = SUMMARY_INLINE_REGEX.matchEntire(innerLines[firstNonBlank].trim())
                        if (sm != null) {
                            summarySpans = parseInlineFragment(sm.groupValues[1].trim())
                                .ifEmpty { listOf(InlineSpan.Text("展开详情")) }
                            bodyStart = firstNonBlank + 1
                        }
                    }
                    val bodyMd = if (bodyStart < innerLines.size) {
                        innerLines.subList(bodyStart, innerLines.size).joinToString("\n").trim('\n')
                    } else ""
                    val bodyBlocks = if (bodyMd.isNotBlank()) parseWithDetails(bodyMd) else emptyList()
                    result.add(
                        MarkdownBlock.DetailsBlock(
                            summary = summarySpans,
                            blocks = bodyBlocks,
                            defaultOpen = isOpen
                        )
                    )
                    i = closeIdx + 1
                    continue
                }
            }

            buffer.append(line).append('\n')
            i++
        }

        flushBuffer()
        return result
    }

    private fun parsePureMarkdown(markdown: String): List<MarkdownBlock> {
        val normalized = normalizeCjkEmphasis(markdown)
        val doc = parser.parse(normalized)
        return convertContainer(doc)
    }

    private fun parseInlineFragment(fragment: String): List<InlineSpan> {
        if (fragment.isBlank()) return emptyList()
        val blocks = parsePureMarkdown(fragment)
        val firstPara = blocks.firstOrNull() as? MarkdownBlock.Paragraph
        return firstPara?.spans ?: listOf(InlineSpan.Text(fragment))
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
                val prevIsWord = !prev.isWhitespace() && prev != '\u200B'
                val nextIsWord = !next.isWhitespace() && next != '\u200B'
                val prevIsPunct = isUnicodePunctuation(prev)
                val nextIsPunct = isUnicodePunctuation(next)

                val needBefore = prevIsPunct && nextIsWord && nextIsPunct
                val needAfter = prevIsPunct && prevIsWord && nextIsWord
                val insertBeforeZwsp = needBefore || (isCjkPunctuation(prev) && nextIsWord)
                val insertAfterZwsp = (prevIsWord && isCjkPunctuation(next)) || (needAfter && isCjkPunctuation(prev))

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
        is BlockQuote -> convertBlockQuoteOrCallout(node)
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
        is HtmlBlock -> convertHtmlBlock(node)
        else -> {
            val inline = collectInline(node)
            if (inline.isNotEmpty()) MarkdownBlock.Paragraph(inline) else null
        }
    }

    private fun convertHtmlBlock(node: HtmlBlock): MarkdownBlock? {
        val raw = node.literal.trim()
        val singleMatch = DETAILS_FULL_SINGLE_BLOCK.matchEntire(raw)
        if (singleMatch != null) {
            val isOpen = !singleMatch.groupValues[1].isBlank()
            val summaryRaw = singleMatch.groupValues[2].trim()
            val bodyRaw = singleMatch.groupValues[3].trim()
            val summary = if (summaryRaw.isNotEmpty()) parseInlineFragment(summaryRaw) else listOf(InlineSpan.Text("展开详情"))
            val body = if (bodyRaw.isNotEmpty()) parsePureMarkdown(bodyRaw) else emptyList()
            return MarkdownBlock.DetailsBlock(summary = summary, blocks = body, defaultOpen = isOpen)
        }
        return null
    }

    /**
     * Parses Obsidian Callout syntax inside blockquotes:
     * `> [!type]` / `> [!type] Custom Title` / `> [!type]+ Expanded` / `> [!type]- Collapsed`
     */
    private fun convertBlockQuoteOrCallout(quote: BlockQuote): MarkdownBlock {
        val innerBlocks = convertContainer(quote)
        val firstPara = innerBlocks.firstOrNull() as? MarkdownBlock.Paragraph
            ?: return MarkdownBlock.QuoteBlock(innerBlocks)
        val firstSpans = firstPara.spans
        val firstTextSpan = firstSpans.firstOrNull() as? InlineSpan.Text
            ?: return MarkdownBlock.QuoteBlock(innerBlocks)

        val newlineIdx = firstTextSpan.text.indexOf('\n')
        val firstLineRaw = if (newlineIdx >= 0) firstTextSpan.text.substring(0, newlineIdx) else firstTextSpan.text
        val headerMatch = CALLOUT_HEADER_REGEX.matchEntire(firstLineRaw.trim())
            ?: return MarkdownBlock.QuoteBlock(innerBlocks)

        val calloutType = CalloutType.fromRaw(headerMatch.groupValues[1])
            ?: return MarkdownBlock.QuoteBlock(innerBlocks)
        val foldMarker = headerMatch.groupValues[2]
        val customTitleText = headerMatch.groupValues[3].trim()

        val collapsible = foldMarker == "+" || foldMarker == "-"
        val defaultExpanded = foldMarker != "-"

        // Build title spans: if there is inline markup after the header on the first line
        // (e.g. `> [!tip] 使用 **Bold** 标题`), include trailing spans up to the first newline.
        val titleSpans = ArrayList<InlineSpan>()
        if (customTitleText.isNotEmpty()) {
            titleSpans.addAll(parseInlineFragment(customTitleText))
        }
        val bodyFromFirstPara = ArrayList<InlineSpan>()
        if (newlineIdx >= 0) {
            val remainder = firstTextSpan.text.substring(newlineIdx + 1)
            if (remainder.isNotEmpty()) {
                bodyFromFirstPara.add(InlineSpan.Text(remainder))
            }
            bodyFromFirstPara.addAll(firstSpans.drop(1))
        } else {
            // Collect any remaining inline spans on the title line vs after a SoftLineBreak
            var pastTitleLine = false
            for (span in firstSpans.drop(1)) {
                if (!pastTitleLine && span is InlineSpan.Text) {
                    val nl = span.text.indexOf('\n')
                    if (nl >= 0) {
                        val before = span.text.substring(0, nl)
                        val after = span.text.substring(nl + 1)
                        if (before.isNotEmpty()) titleSpans.add(InlineSpan.Text(before))
                        if (after.isNotEmpty()) bodyFromFirstPara.add(InlineSpan.Text(after))
                        pastTitleLine = true
                    } else {
                        titleSpans.add(span)
                    }
                } else if (!pastTitleLine) {
                    titleSpans.add(span)
                } else {
                    bodyFromFirstPara.add(span)
                }
            }
        }

        val resolvedTitle = titleSpans.ifEmpty { listOf(InlineSpan.Text(calloutType.defaultTitle)) }
        val bodyBlocks = ArrayList<MarkdownBlock>()
        if (bodyFromFirstPara.isNotEmpty()) {
            bodyBlocks.add(MarkdownBlock.Paragraph(bodyFromFirstPara))
        }
        bodyBlocks.addAll(innerBlocks.drop(1))

        return MarkdownBlock.CalloutBlock(
            type = calloutType,
            title = resolvedTitle,
            blocks = bodyBlocks,
            collapsible = collapsible,
            defaultExpanded = defaultExpanded
        )
    }

    /**
     * Collects list items while preserving TRUE nested block structures (sub-lists, code blocks,
     * quotes, callouts, tables) and extracting GFM task checkbox states.
     */
    private fun collectListItems(listNode: Node): List<ListItemBlock> {
        val items = mutableListOf<ListItemBlock>()
        var child = listNode.firstChild
        while (child != null) {
            if (child is ListItem) {
                val rawBlocks = convertContainer(child)
                val (blocks, taskChecked) = extractTaskListState(rawBlocks)
                items += ListItemBlock(blocks = blocks, taskChecked = taskChecked)
            }
            child = child.next
        }
        return items
    }

    private fun extractTaskListState(blocks: List<MarkdownBlock>): Pair<List<MarkdownBlock>, Boolean?> {
        val firstPara = blocks.firstOrNull() as? MarkdownBlock.Paragraph ?: return blocks to null
        val firstSpan = firstPara.spans.firstOrNull() as? InlineSpan.Text ?: return blocks to null
        val txt = firstSpan.text
        val checked: Boolean?
        val dropLen: Int
        when {
            txt.startsWith("[x] ") || txt.startsWith("[X] ") -> {
                checked = true
                dropLen = 4
            }
            txt.startsWith("[ ] ") -> {
                checked = false
                dropLen = 4
            }
            txt == "[x]" || txt == "[X]" -> {
                checked = true
                dropLen = 3
            }
            txt == "[ ]" -> {
                checked = false
                dropLen = 3
            }
            else -> return blocks to null
        }
        val strippedText = txt.drop(dropLen)
        val newSpans = if (strippedText.isNotEmpty()) {
            listOf(InlineSpan.Text(strippedText)) + firstPara.spans.drop(1)
        } else {
            firstPara.spans.drop(1)
        }
        val newBlocks = if (newSpans.isNotEmpty()) {
            listOf(MarkdownBlock.Paragraph(newSpans)) + blocks.drop(1)
        } else {
            blocks.drop(1)
        }
        return newBlocks to checked
    }

    private fun convertTable(table: CmTableBlock): MarkdownBlock.TableBlock {
        val headers = mutableListOf<List<InlineSpan>>()
        val alignments = mutableListOf<TableAlignment>()
        val rows = mutableListOf<List<List<InlineSpan>>>()
        var child = table.firstChild
        while (child != null) {
            when (child) {
                is TableHead -> {
                    val row = child.firstChild as? TableRow
                    if (row != null) {
                        var cell = row.firstChild
                        while (cell != null) {
                            if (cell is TableCell) {
                                headers += collectInline(cell)
                                alignments += when (cell.alignment) {
                                    TableCell.Alignment.CENTER -> TableAlignment.CENTER
                                    TableCell.Alignment.RIGHT -> TableAlignment.RIGHT
                                    else -> TableAlignment.LEFT
                                }
                            }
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
        return MarkdownBlock.TableBlock(headers = headers, rows = rows, alignments = alignments)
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

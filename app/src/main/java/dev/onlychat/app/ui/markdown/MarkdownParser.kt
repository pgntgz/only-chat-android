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
        val rawBlocks = parseWithDetails(markdown, isStreaming)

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
    private fun parseWithDetails(markdown: String, isStreaming: Boolean = false): List<MarkdownBlock> {
        if (!markdown.contains("<details", ignoreCase = true)) {
            return parseWithMathBlocks(markdown, isStreaming)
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
                result.addAll(parseWithMathBlocks(chunk, isStreaming))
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
                    val bodyBlocks = if (bodyMd.isNotBlank()) parseWithDetails(bodyMd, isStreaming) else emptyList()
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

    /**
     * Extracts display math blocks (`$$...$$` and `\[...\]`) outside fenced code blocks
     * before CommonMark runs so underscores and backslashes inside LaTeX are never mangled.
     */
    private fun parseWithMathBlocks(markdown: String, isStreaming: Boolean): List<MarkdownBlock> {
        if (!markdown.contains("$$") && !markdown.contains("\\[")) {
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
            val startTrim = line.trimStart()
            val trimmed = line.trim()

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

            // Single-line display math: `$$...$$`
            if (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) {
                val inner = trimmed.substring(2, trimmed.length - 2).trim()
                if (inner.isNotEmpty()) {
                    flushBuffer()
                    result.add(MarkdownBlock.MathBlock(latex = inner, isClosed = true))
                    i++
                    continue
                }
            }
            // Single-line display math: `\[...\]`
            if (trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4) {
                val inner = trimmed.substring(2, trimmed.length - 2).trim()
                if (inner.isNotEmpty()) {
                    flushBuffer()
                    result.add(MarkdownBlock.MathBlock(latex = inner, isClosed = true))
                    i++
                    continue
                }
            }
            // Multi-line display math starting with `$$` or `\[`
            val isDollarOpen = trimmed.startsWith("$$")
            val isBracketOpen = !isDollarOpen && trimmed.startsWith("\\[")
            if (isDollarOpen || isBracketOpen) {
                val closeToken = if (isDollarOpen) "$$" else "\\]"
                val firstLineRest = trimmed.drop(2).trim()
                var closeIdx = -1
                var closingPrefix = ""
                var j = i + 1
                while (j < lines.size) {
                    val cand = lines[j].trim()
                    if (cand == closeToken) {
                        closeIdx = j
                        break
                    }
                    if (cand.endsWith(closeToken)) {
                        closeIdx = j
                        closingPrefix = cand.dropLast(closeToken.length).trim()
                        break
                    }
                    j++
                }
                if (closeIdx > i) {
                    flushBuffer()
                    val mathLines = ArrayList<String>()
                    if (firstLineRest.isNotEmpty()) mathLines += firstLineRest
                    for (k in (i + 1) until closeIdx) mathLines += lines[k]
                    if (closingPrefix.isNotEmpty()) mathLines += closingPrefix
                    val latex = mathLines.joinToString("\n").trim()
                    if (latex.isNotEmpty()) {
                        result.add(MarkdownBlock.MathBlock(latex = latex, isClosed = true))
                    }
                    i = closeIdx + 1
                    continue
                } else if (isStreaming && isDollarOpen) {
                    // Unclosed display math while streaming
                    flushBuffer()
                    val mathLines = ArrayList<String>()
                    if (firstLineRest.isNotEmpty()) mathLines += firstLineRest
                    for (k in (i + 1) until lines.size) mathLines += lines[k]
                    result.add(MarkdownBlock.MathBlock(latex = mathLines.joinToString("\n").trim(), isClosed = false))
                    i = lines.size
                    continue
                }
            }

            buffer.append(line).append('\n')
            i++
        }
        flushBuffer()
        return result
    }

    private const val MATH_TOKEN_PREFIX = "\uE000OCMATH"
    private const val MATH_TOKEN_SUFFIX = "\uE001"
    private val MATH_TOKEN_REGEX = Regex("\uE000OCMATH(\\d+)\uE001")

    private fun parsePureMarkdown(markdown: String): List<MarkdownBlock> {
        val inlineMaths = ArrayList<String>()
        val protected = protectInlineMath(markdown, inlineMaths)
        val headingsNormalized = normalizeHeadings(protected)
        val normalized = normalizeCjkEmphasis(headingsNormalized)
        val doc = parser.parse(normalized)
        val blocks = convertContainer(doc)
        return if (inlineMaths.isEmpty()) blocks else restoreInlineMathInBlocks(blocks, inlineMaths)
    }

    /**
     * Normalizes common LLM malformed ATX headings outside fenced code blocks:
     * - `##标题` / `###**重点**` (missing space after 2..6 `#` or `#` followed by emphasis/code/CJK brackets)
     * - `####### 七级标题` (7+ `#` clamped to level 6 so raw `#` never leaks)
     */
    internal fun normalizeHeadings(markdown: String): String {
        if (markdown.indexOf('#') < 0) return markdown
        val lines = markdown.split('\n')
        val out = StringBuilder(markdown.length + 16)
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0
        for (i in lines.indices) {
            val line = lines[i]
            if (i > 0) out.append('\n')
            val trimStart = line.trimStart()
            if (!inFence) {
                val marker = when {
                    trimStart.startsWith("```") -> '`'
                    trimStart.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = trimStart.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                        out.append(line)
                        continue
                    }
                }
            } else {
                val count = trimStart.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && trimStart.drop(count).isBlank()) inFence = false
                out.append(line)
                continue
            }

            if (trimStart.startsWith("#")) {
                val leadingSpaces = line.length - trimStart.length
                if (leadingSpaces <= 3) {
                    val hashes = trimStart.takeWhile { it == '#' }.length
                    val rest = trimStart.drop(hashes)
                    val isLikelyHeading = when {
                        hashes >= 7 -> rest.isNotBlank()
                        hashes in 2..6 -> rest.isNotEmpty() && !rest[0].isWhitespace()
                        hashes == 1 -> rest.isNotEmpty() && rest[0] in charArrayOf('*', '_', '~', '`', '【', '《', '「')
                        else -> false
                    }
                    if (isLikelyHeading) {
                        val effectiveHashes = hashes.coerceAtMost(6)
                        out.append(line, 0, leadingSpaces)
                        repeat(effectiveHashes) { out.append('#') }
                        out.append(' ')
                        out.append(rest.trimStart())
                        continue
                    }
                }
            }
            out.append(line)
        }
        return out.toString()
    }

    /**
     * Replaces inline LaTeX (`$...$` and `\(...\)`) outside fenced code blocks and inline code spans
     * with private-use placeholders before CommonMark parses the text, protecting `_`, `*`, and `\`.
     * Uses strict currency-safe heuristics so `$100` or `$5 to $10` are never misparsed as math.
     */
    internal fun protectInlineMath(markdown: String, outMaths: MutableList<String>): String {
        if (markdown.indexOf('$') < 0 && !markdown.contains("\\(")) return markdown
        val lines = markdown.split('\n')
        val out = StringBuilder(markdown.length + 16)
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0

        for (lineIdx in lines.indices) {
            val line = lines[lineIdx]
            if (lineIdx > 0) out.append('\n')
            val trim = line.trimStart()
            if (!inFence) {
                val marker = when {
                    trim.startsWith("```") -> '`'
                    trim.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = trim.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                        out.append(line)
                        continue
                    }
                }
            } else {
                val count = trim.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && trim.drop(count).isBlank()) inFence = false
                out.append(line)
                continue
            }
            out.append(protectInlineMathInLine(line, outMaths))
        }
        return out.toString()
    }

    private fun protectInlineMathInLine(line: String, outMaths: MutableList<String>): String {
        if (line.indexOf('$') < 0 && !line.contains("\\(")) return line
        val sb = StringBuilder(line.length)
        val n = line.length
        var i = 0
        while (i < n) {
            val c = line[i]
            // Preserve inline code spans verbatim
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
            // Match `\(...\)`
            if (c == '\\' && i + 1 < n && line[i + 1] == '(' && (i == 0 || line[i - 1] != '\\')) {
                val closeIdx = findClosingParenMath(line, i + 2)
                if (closeIdx > i + 2) {
                    val latex = line.substring(i + 2, closeIdx).trim()
                    if (latex.isNotEmpty()) {
                        val id = outMaths.size
                        outMaths += latex
                        sb.append(MATH_TOKEN_PREFIX).append(id).append(MATH_TOKEN_SUFFIX)
                        i = closeIdx + 2
                        continue
                    }
                }
            }
            // Match currency-safe `$...$` (not `$$`, not `\$`)
            if (c == '$' && (i == 0 || line[i - 1] != '\\')) {
                val isDouble = i + 1 < n && line[i + 1] == '$'
                if (!isDouble && i + 1 < n && !line[i + 1].isWhitespace()) {
                    val closeIdx = findClosingDollarMath(line, i + 1)
                    if (closeIdx > i + 1) {
                        val latex = line.substring(i + 1, closeIdx)
                        if (latex.isNotBlank() && !isLikelyCurrencyFragment(latex, line, i, closeIdx)) {
                            val id = outMaths.size
                            outMaths += latex.trim()
                            sb.append(MATH_TOKEN_PREFIX).append(id).append(MATH_TOKEN_SUFFIX)
                            i = closeIdx + 1
                            continue
                        }
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun findClosingParenMath(line: String, start: Int): Int {
        var i = start
        val n = line.length
        while (i + 1 < n) {
            if (line[i] == '\\' && line[i + 1] == ')') return i
            if (line[i] == '\\') {
                i += 2
                continue
            }
            i++
        }
        return -1
    }

    private fun findClosingDollarMath(line: String, start: Int): Int {
        var i = start
        val n = line.length
        while (i < n) {
            val c = line[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == '`') return -1
            if (c == '$') {
                val prevIsWs = i > start && line[i - 1].isWhitespace()
                val nextIsDigit = i + 1 < n && line[i + 1].isDigit()
                val nextIsDollar = i + 1 < n && line[i + 1] == '$'
                if (!prevIsWs && !nextIsDigit && !nextIsDollar) {
                    return i
                }
                return -1
            }
            i++
        }
        return -1
    }

    private fun isLikelyCurrencyFragment(inner: String, line: String, openIdx: Int, closeIdx: Int): Boolean {
        // e.g. `$5 to $10` -> inner starts with digits and contains spaces + plain words without math operators
        val trimmed = inner.trim()
        if (trimmed.isEmpty()) return true
        val hasMathSignal = trimmed.any { it in "\\^_{}=+-*/<>|()[]" } ||
            trimmed.all { it.isLetter() && trimmed.length <= 3 }
        if (!hasMathSignal && trimmed.first().isDigit() && trimmed.contains(' ')) {
            return true
        }
        // e.g. `$100` followed by another `$200` on same line: inner = "100 ... "
        val afterClose = if (closeIdx + 1 < line.length) line[closeIdx + 1] else ' '
        if (!hasMathSignal && trimmed.first().isDigit() && afterClose.isDigit()) return true
        return false
    }

    private fun restoreInlineMathInBlocks(blocks: List<MarkdownBlock>, maths: List<String>): List<MarkdownBlock> {
        return blocks.map { b ->
            when (b) {
                is MarkdownBlock.Heading -> b.copy(spans = restoreInlineMathInSpans(b.spans, maths))
                is MarkdownBlock.Paragraph -> b.copy(spans = restoreInlineMathInSpans(b.spans, maths))
                is MarkdownBlock.QuoteBlock -> b.copy(blocks = restoreInlineMathInBlocks(b.blocks, maths))
                is MarkdownBlock.CalloutBlock -> b.copy(
                    title = restoreInlineMathInSpans(b.title, maths),
                    blocks = restoreInlineMathInBlocks(b.blocks, maths)
                )
                is MarkdownBlock.DetailsBlock -> b.copy(
                    summary = restoreInlineMathInSpans(b.summary, maths),
                    blocks = restoreInlineMathInBlocks(b.blocks, maths)
                )
                is MarkdownBlock.ListBlock -> b.copy(
                    items = b.items.map { it.copy(blocks = restoreInlineMathInBlocks(it.blocks, maths)) }
                )
                is MarkdownBlock.TableBlock -> b.copy(
                    headers = b.headers.map { restoreInlineMathInSpans(it, maths) },
                    rows = b.rows.map { row -> row.map { restoreInlineMathInSpans(it, maths) } }
                )
                is MarkdownBlock.CodeBlock,
                is MarkdownBlock.MathBlock,
                MarkdownBlock.Divider -> b
            }
        }
    }

    private fun restoreInlineMathInSpans(spans: List<InlineSpan>, maths: List<String>): List<InlineSpan> {
        val out = ArrayList<InlineSpan>(spans.size)
        for (span in spans) {
            when (span) {
                is InlineSpan.Text -> {
                    if (!span.text.contains(MATH_TOKEN_PREFIX)) {
                        out += span
                    } else {
                        var cursor = 0
                        for (m in MATH_TOKEN_REGEX.findAll(span.text)) {
                            if (m.range.first > cursor) {
                                out += InlineSpan.Text(span.text.substring(cursor, m.range.first))
                            }
                            val idx = m.groupValues[1].toIntOrNull()
                            val latex = idx?.let { maths.getOrNull(it) }
                            if (latex != null) {
                                out += InlineSpan.Math(latex)
                            }
                            cursor = m.range.last + 1
                        }
                        if (cursor < span.text.length) {
                            out += InlineSpan.Text(span.text.substring(cursor))
                        }
                    }
                }
                is InlineSpan.Strong -> out += InlineSpan.Strong(restoreInlineMathInSpans(span.children, maths))
                is InlineSpan.Emphasis -> out += InlineSpan.Emphasis(restoreInlineMathInSpans(span.children, maths))
                is InlineSpan.Strike -> out += InlineSpan.Strike(restoreInlineMathInSpans(span.children, maths))
                is InlineSpan.Link -> out += InlineSpan.Link(span.url, restoreInlineMathInSpans(span.children, maths))
                is InlineSpan.Code,
                is InlineSpan.Math -> out += span
            }
        }
        return out
    }

    private fun parseInlineFragment(fragment: String): List<InlineSpan> {
        if (fragment.isBlank()) return emptyList()
        val blocks = parsePureMarkdown(fragment)
        val firstPara = blocks.firstOrNull() as? MarkdownBlock.Paragraph
        return firstPara?.spans ?: listOf(InlineSpan.Text(fragment))
    }

    internal fun parseInlineFragmentForTitle(fragment: String): List<InlineSpan> {
        if (fragment.isBlank()) return emptyList()
        val normalized = normalizeCjkEmphasis(fragment)
        val doc = parser.parse(normalized)
        val blocks = convertContainer(doc)
        return when (val first = blocks.firstOrNull()) {
            is MarkdownBlock.Paragraph -> first.spans
            is MarkdownBlock.Heading -> first.spans
            else -> listOf(InlineSpan.Text(fragment))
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
        is Heading -> MarkdownBlock.Heading(node.level, cleanHeadingSpans(collectInline(node)))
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

    private val HEADING_LEFTOVER_SYNTAX = Regex("""\*{2,3}|~~|__|</?[a-zA-Z][a-zA-Z0-9-]*(?:\s+[^<>]*)?/?>""")

    /**
     * Keeps all successfully rendered inline spans inside a Markdown Heading (bold, italic, code,
     * strikethrough, math, links) while stripping leftover unrenderable raw Markdown/HTML markers
     * (unclosed `**`/`~~`/`__`, stray `#` prefix/suffix, raw HTML tags) from plain text runs.
     */
    private fun cleanHeadingSpans(spans: List<InlineSpan>): List<InlineSpan> {
        val out = ArrayList<InlineSpan>(spans.size)
        for (span in spans) {
            when (span) {
                is InlineSpan.Text -> {
                    var cleaned = HEADING_LEFTOVER_SYNTAX.replace(span.text, "")
                    if (out.isEmpty()) cleaned = cleaned.trimStart('#').trimStart()
                    if (cleaned.isNotEmpty()) out += InlineSpan.Text(cleaned)
                }
                is InlineSpan.Strong -> {
                    val children = cleanHeadingSpans(span.children)
                    if (children.isNotEmpty()) out += InlineSpan.Strong(children)
                }
                is InlineSpan.Emphasis -> {
                    val children = cleanHeadingSpans(span.children)
                    if (children.isNotEmpty()) out += InlineSpan.Emphasis(children)
                }
                is InlineSpan.Strike -> {
                    val children = cleanHeadingSpans(span.children)
                    if (children.isNotEmpty()) out += InlineSpan.Strike(children)
                }
                is InlineSpan.Link -> {
                    val children = cleanHeadingSpans(span.children)
                    if (children.isNotEmpty()) out += InlineSpan.Link(span.url, children)
                }
                is InlineSpan.Code,
                is InlineSpan.Math -> out += span
            }
        }
        return out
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

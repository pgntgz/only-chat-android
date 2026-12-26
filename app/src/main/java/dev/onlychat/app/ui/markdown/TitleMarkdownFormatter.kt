package dev.onlychat.app.ui.markdown

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import dev.onlychat.app.ui.theme.LocalCodeFontFamily

/**
 * Renders valid inline Markdown in conversation titles (`**bold**`, `*italic*`, `~~strike~~`, `` `code` ``)
 * and strips unrenderable/block-level/unclosed Markdown syntax symbols (`###`, `>`, `- `, dangling `**`,
 * raw HTML tags, link URLs) so raw syntax symbols never clutter title bars or lists.
 */
object TitleMarkdownFormatter {

    private val BLOCK_PREFIX_REGEX = Regex("""^\s*(?:#{1,6}\s*|>\s*|[-*+•]\s+)""")
    private val TRAILING_ATX_HASH_REGEX = Regex("""\s+#+\s*$""")
    private val MD_IMAGE_REGEX = Regex("""!\[([^]]*)]\([^)]*\)""")
    private val MD_LINK_REGEX = Regex("""\[([^]]+)]\([^)]*\)""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][a-zA-Z0-9-]*(?:\s+[^<>]*)?/?>""")
    private val UNMATCHED_SYNTAX_REGEX = Regex("""\*{1,3}|~~|__|`|^\s*#+\s*""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    /**
     * Cleans raw LLM-generated or imported conversation titles into plain readable text
     * (strips block markers, quotes, markdown wrappers, and dangling syntax symbols).
     */
    fun sanitizeTitlePlain(raw: String): String {
        val firstLine = raw.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        if (firstLine.isEmpty()) return ""
        val pre = stripBlockAndNonInlineSyntax(firstLine)
        val spans = MarkdownParser.parseInlineFragmentForTitle(pre)
        val plain = flattenSpansToPlainText(spans)
        return stripDanglingSyntax(plain)
            .trim('"', '“', '”', '《', '》', '「', '」', '`', '.', '。', '：', ':')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Strips unrenderable block/HTML/link wrappers while keeping renderable inline emphasis/code.
     */
    internal fun stripBlockAndNonInlineSyntax(raw: String): String {
        var s = raw.replace('\r', ' ').replace('\n', ' ').trim()
        // Repeatedly strip stacked block prefixes such as `> ### Title`
        var prev: String
        do {
            prev = s
            s = BLOCK_PREFIX_REGEX.replace(s, "").trimStart()
        } while (s != prev && s.isNotEmpty())
        s = TRAILING_ATX_HASH_REGEX.replace(s, "")
        s = MD_IMAGE_REGEX.replace(s) { m -> m.groupValues[1].trim() }
        s = MD_LINK_REGEX.replace(s) { m -> m.groupValues[1].trim() }
        s = HTML_TAG_REGEX.replace(s, "")
        return s.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    internal fun stripDanglingSyntax(text: String): String {
        if (text.isEmpty()) return text
        return UNMATCHED_SYNTAX_REGEX.replace(text, "")
            .replace(MULTI_SPACE_REGEX, " ")
    }

    private fun flattenSpansToPlainText(spans: List<InlineSpan>): String = buildString {
        fun visit(list: List<InlineSpan>) {
            for (span in list) {
                when (span) {
                    is InlineSpan.Text -> append(stripDanglingSyntax(span.text))
                    is InlineSpan.Code -> append(span.code)
                    is InlineSpan.Math -> append(span.latex)
                    is InlineSpan.Strong -> visit(span.children)
                    is InlineSpan.Emphasis -> visit(span.children)
                    is InlineSpan.Strike -> visit(span.children)
                    is InlineSpan.Link -> visit(span.children)
                }
            }
        }
        visit(spans)
    }

    fun formatTitleAnnotated(
        raw: String,
        codeBg: Color,
        codeFg: Color,
        codeFontFamily: FontFamily
    ): AnnotatedString {
        val cleaned = stripBlockAndNonInlineSyntax(raw)
        if (cleaned.isEmpty()) return AnnotatedString("")
        val spans = MarkdownParser.parseInlineFragmentForTitle(cleaned)
        return buildAnnotatedString {
            fun appendSpans(list: List<InlineSpan>) {
                for (span in list) {
                    when (span) {
                        is InlineSpan.Text -> {
                            val cleanText = stripDanglingSyntax(span.text)
                            if (cleanText.isNotEmpty()) append(cleanText)
                        }
                        is InlineSpan.Strong -> {
                            val start = length
                            appendSpans(span.children)
                            if (length > start) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                        }
                        is InlineSpan.Emphasis -> {
                            val start = length
                            appendSpans(span.children)
                            if (length > start) addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                        }
                        is InlineSpan.Strike -> {
                            val start = length
                            appendSpans(span.children)
                            if (length > start) addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
                        }
                        is InlineSpan.Code -> {
                            val start = length
                            append(span.code)
                            if (length > start) {
                                addStyle(
                                    SpanStyle(
                                        fontFamily = codeFontFamily,
                                        background = codeBg,
                                        color = codeFg,
                                        fontSize = 0.92.em
                                    ),
                                    start,
                                    length
                                )
                            }
                        }
                        is InlineSpan.Math -> {
                            append(span.latex)
                        }
                        is InlineSpan.Link -> {
                            appendSpans(span.children)
                        }
                    }
                }
            }
            appendSpans(spans)
        }
    }
}

@Composable
fun FormattedTitleText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val codeFont = LocalCodeFontFamily.current
    val annotated = remember(text, codeBg, codeFg, codeFont) {
        TitleMarkdownFormatter.formatTitleAnnotated(
            raw = text,
            codeBg = codeBg,
            codeFg = codeFg,
            codeFontFamily = codeFont
        )
    }
    Text(
        text = if (annotated.isEmpty()) AnnotatedString(text.trim()) else annotated,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

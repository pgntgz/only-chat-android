package dev.onlychat.app.ui.markdown

import androidx.compose.runtime.Immutable

@Immutable
sealed interface InlineSpan {
    @Immutable data class Text(val text: String) : InlineSpan
    @Immutable data class Strong(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Emphasis(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Strike(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Code(val code: String) : InlineSpan
    @Immutable data class Link(val url: String, val children: List<InlineSpan>) : InlineSpan
}

@Immutable
sealed interface MarkdownBlock {
    @Immutable
    data class Heading(val level: Int, val spans: List<InlineSpan>) : MarkdownBlock

    @Immutable
    data class Paragraph(val spans: List<InlineSpan>) : MarkdownBlock

    @Immutable
    data class CodeBlock(
        val language: String,
        val code: String,
        val isClosed: Boolean
    ) : MarkdownBlock

    @Immutable
    data class QuoteBlock(val blocks: List<MarkdownBlock>) : MarkdownBlock

    @Immutable
    data class ListBlock(
        val ordered: Boolean,
        val startIndex: Int,
        val items: List<List<InlineSpan>>
    ) : MarkdownBlock

    @Immutable
    data class TableBlock(
        val headers: List<List<InlineSpan>>,
        val rows: List<List<List<InlineSpan>>>
    ) : MarkdownBlock

    @Immutable
    data object Divider : MarkdownBlock
}

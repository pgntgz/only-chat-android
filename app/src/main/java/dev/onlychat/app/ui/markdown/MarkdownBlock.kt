package dev.onlychat.app.ui.markdown

import androidx.compose.runtime.Immutable

@Immutable
sealed interface InlineSpan {
    @Immutable data class Text(val text: String) : InlineSpan
    @Immutable data class Strong(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Emphasis(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Strike(val children: List<InlineSpan>) : InlineSpan
    @Immutable data class Code(val code: String) : InlineSpan
    @Immutable data class Math(val latex: String) : InlineSpan
    @Immutable data class Link(val url: String, val children: List<InlineSpan>) : InlineSpan
}

enum class TableAlignment {
    LEFT,
    CENTER,
    RIGHT
}

enum class CalloutType(val defaultTitle: String) {
    NOTE("笔记"),
    ABSTRACT("摘要"),
    INFO("信息"),
    TODO("待办"),
    TIP("提示"),
    SUCCESS("完成"),
    QUESTION("问题"),
    WARNING("注意"),
    FAILURE("失败"),
    DANGER("危险"),
    BUG("缺陷"),
    EXAMPLE("示例"),
    QUOTE("引用");

    companion object {
        fun fromRaw(raw: String): CalloutType? = when (raw.trim().lowercase()) {
            "note" -> NOTE
            "abstract", "summary", "tldr" -> ABSTRACT
            "info" -> INFO
            "todo" -> TODO
            "tip", "hint", "important" -> TIP
            "success", "check", "done" -> SUCCESS
            "question", "help", "faq" -> QUESTION
            "warning", "caution", "attention" -> WARNING
            "failure", "fail", "missing" -> FAILURE
            "danger", "error" -> DANGER
            "bug" -> BUG
            "example" -> EXAMPLE
            "quote", "cite" -> QUOTE
            else -> null
        }
    }
}

@Immutable
data class ListItemBlock(
    val blocks: List<MarkdownBlock>,
    val taskChecked: Boolean? = null
)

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
    data class MathBlock(
        val latex: String,
        val isClosed: Boolean = true
    ) : MarkdownBlock

    @Immutable
    data class QuoteBlock(val blocks: List<MarkdownBlock>) : MarkdownBlock

    @Immutable
    data class CalloutBlock(
        val type: CalloutType,
        val title: List<InlineSpan>,
        val blocks: List<MarkdownBlock>,
        val collapsible: Boolean = false,
        val defaultExpanded: Boolean = true
    ) : MarkdownBlock

    @Immutable
    data class DetailsBlock(
        val summary: List<InlineSpan>,
        val blocks: List<MarkdownBlock>,
        val defaultOpen: Boolean = false
    ) : MarkdownBlock

    @Immutable
    data class ListBlock(
        val ordered: Boolean,
        val startIndex: Int,
        val items: List<ListItemBlock>
    ) : MarkdownBlock {
        constructor(
            ordered: Boolean,
            startIndex: Int,
            legacySpans: List<List<InlineSpan>>,
            @Suppress("UNUSED_PARAMETER") legacyMarker: Boolean
        ) : this(
            ordered = ordered,
            startIndex = startIndex,
            items = legacySpans.map { ListItemBlock(listOf(Paragraph(it))) }
        )
    }

    @Immutable
    data class TableBlock(
        val headers: List<List<InlineSpan>>,
        val rows: List<List<List<InlineSpan>>>,
        val alignments: List<TableAlignment> = emptyList()
    ) : MarkdownBlock

    @Immutable
    data object Divider : MarkdownBlock
}

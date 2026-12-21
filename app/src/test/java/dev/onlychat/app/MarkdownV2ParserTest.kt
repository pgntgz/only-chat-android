package dev.onlychat.app

import dev.onlychat.app.ui.markdown.CalloutType
import dev.onlychat.app.ui.markdown.InlineSpan
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import dev.onlychat.app.ui.markdown.PanguVisualSpacing
import dev.onlychat.app.ui.markdown.TableAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownV2ParserTest {

    @Test
    fun parsesGfmTableAlignments() {
        val md = """
            | 左对齐 | 居中 | 右对齐 |
            | :--- | :---: | ---: |
            | a | b | 123 |
        """.trimIndent()
        val table = MarkdownParser.parse(md).single() as MarkdownBlock.TableBlock
        assertEquals(listOf(TableAlignment.LEFT, TableAlignment.CENTER, TableAlignment.RIGHT), table.alignments)
        assertEquals(3, table.headers.size)
        assertEquals(1, table.rows.size)
    }

    @Test
    fun parsesGfmAutolinks() {
        val md = "访问 https://github.com/pgntgz/only-chat-android 或联系 test@example.com"
        val para = MarkdownParser.parse(md).single() as MarkdownBlock.Paragraph
        val links = para.spans.filterIsInstance<InlineSpan.Link>()
        assertEquals(2, links.size)
        assertEquals("https://github.com/pgntgz/only-chat-android", links[0].url)
        assertEquals("mailto:test@example.com", links[1].url)
    }

    @Test
    fun parsesTrueNestedListsAndCodeBlockInsideListItem() {
        val md = """
            - 一级条目
              - 二级子项
                - 三级子项
              ```kotlin
              val x = 1
              ```
            - [x] 已完成任务
            - [ ] 待办任务
        """.trimIndent()
        val list = MarkdownParser.parse(md).single() as MarkdownBlock.ListBlock
        assertEquals(3, list.items.size)

        val firstItem = list.items[0]
        assertTrue("First item should contain nested ListBlock", firstItem.blocks.any { it is MarkdownBlock.ListBlock })
        assertTrue("First item should contain nested CodeBlock", firstItem.blocks.any { it is MarkdownBlock.CodeBlock })
        val level2 = firstItem.blocks.filterIsInstance<MarkdownBlock.ListBlock>().single()
        assertTrue("Level 2 should contain level 3 ListBlock", level2.items[0].blocks.any { it is MarkdownBlock.ListBlock })

        assertEquals(true, list.items[1].taskChecked)
        assertEquals(false, list.items[2].taskChecked)
    }

    @Test
    fun parsesObsidianCalloutsAliasesAndFolding() {
        val md = """
            > [!tip]- 进阶折叠提示
            > 第一段内容 **加粗**
            >
            > - 列表项 1

            > [!caution]+ 默认展开警告
            > 注意检查参数

            > [!faq]
            > 什么是 FTS5？
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)

        val tip = blocks[0] as MarkdownBlock.CalloutBlock
        assertEquals(CalloutType.TIP, tip.type)
        assertTrue(tip.collapsible)
        assertFalse(tip.defaultExpanded)
        assertEquals("进阶折叠提示", (tip.title.first() as InlineSpan.Text).text)
        assertTrue(tip.blocks.any { it is MarkdownBlock.Paragraph })
        assertTrue(tip.blocks.any { it is MarkdownBlock.ListBlock })

        val warn = blocks[1] as MarkdownBlock.CalloutBlock
        assertEquals(CalloutType.WARNING, warn.type)
        assertTrue(warn.collapsible)
        assertTrue(warn.defaultExpanded)

        val faq = blocks[2] as MarkdownBlock.CalloutBlock
        assertEquals(CalloutType.QUESTION, faq.type)
        assertFalse(faq.collapsible)
        assertEquals("问题", (faq.title.first() as InlineSpan.Text).text)
    }

    @Test
    fun parsesDetailsSummaryAndIgnoresDetailsInsideCodeFence() {
        val md = """
            <details>
            <summary>查看技术细节</summary>

            内部 **Markdown** 段落
            </details>

            ```html
            <details><summary>代码示例</summary></details>
            ```
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(2, blocks.size)
        val details = blocks[0] as MarkdownBlock.DetailsBlock
        assertFalse(details.defaultOpen)
        assertEquals("查看技术细节", (details.summary.first() as InlineSpan.Text).text)
        assertTrue(details.blocks.single() is MarkdownBlock.Paragraph)

        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("html", code.language)
        assertTrue(code.code.contains("<details>"))
    }

    @Test
    fun panguVisualSpacingNeverMutatesTextAndSkipsProtectedRanges() {
        val raw = "调用OpenRouter的API耗时128ms"
        val boundaries = PanguVisualSpacing.findVisualSpacingIndices(raw)
        // Expected transitions: 用|O, r|的, 的|A, I|耗, 时|1
        assertEquals(5, boundaries.size)

        // When "OpenRouter" (2..11) is protected as inline code or URL, transitions touching it are skipped
        val protected = listOf(2 until 12)
        val filtered = PanguVisualSpacing.findVisualSpacingIndices(raw, protected)
        assertNotNull(filtered)
        assertFalse("Boundary before protected range must be skipped", 1 in filtered)
        assertFalse("Boundary after protected range must be skipped", 11 in filtered)
        // Only 的|A, I|耗, 时|1 remain
        assertEquals(3, filtered.size)
    }
}

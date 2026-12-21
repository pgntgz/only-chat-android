package dev.onlychat.app

import dev.onlychat.app.ui.markdown.InlineSpan
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun splitsBlocksCorrectly() {
        val md = """
            # Title

            Hello **bold** and `code`.

            ```kotlin
            fun main() = println("hi")
            ```

            - item 1
            - item 2
        """.trimIndent()

        val blocks = MarkdownParser.parse(md, isStreaming = false)
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        val code = blocks[2] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertTrue(code.isClosed)
        assertTrue(blocks[3] is MarkdownBlock.ListBlock)
    }

    @Test
    fun detectsUnclosedCodeBlockWhileStreaming() {
        val partial = """
            Here is code:

            ```python
            def fib(n):
                return n
        """.trimIndent()

        val blocks = MarkdownParser.parse(partial, isStreaming = true)
        assertEquals(2, blocks.size)
        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("python", code.language)
        assertFalse(code.isClosed)
    }

    @Test
    fun parsesGfmTable() {
        val md = """
            | Key | Value |
            | --- | --- |
            | a | 1 |
            | b | 2 |
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(1, blocks.size)
        val table = blocks[0] as MarkdownBlock.TableBlock
        assertEquals(2, table.headers.size)
        assertEquals(2, table.rows.size)
    }

    @Test
    fun parsesCjkBoldWithPunctuation() {
        val cases = listOf(
            "你好**“世界”**吗",
            "**（重点）**说明",
            "**标题：**正文",
            "这是**加粗**文本"
        )
        for (c in cases) {
            val blocks = MarkdownParser.parse(c)
            val para = blocks.single() as MarkdownBlock.Paragraph
            assertTrue("Expected Strong span in: $c -> ${para.spans}", para.spans.any { it is InlineSpan.Strong })
            val allText = para.spans.joinToString("") { span ->
                when (span) {
                    is InlineSpan.Text -> span.text
                    is InlineSpan.Strong -> span.children.filterIsInstance<InlineSpan.Text>().joinToString("") { it.text }
                    else -> ""
                }
            }
            assertFalse("No ZWSP should leak in: $c", allText.contains('\u200B'))
        }
    }

    @Test
    fun parsesBrAndTaskListAndKeepsCodeUntouched() {
        val md = """
            第一行<br/>第二行

            - [x] 已完成
            - [ ] 待办

            ```kotlin
            val s = "**（不要改）**"
            ```
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)
        val para = blocks[0] as MarkdownBlock.Paragraph
        assertTrue(para.spans.any { it is InlineSpan.Text && it.text == "\n" })
        val list = blocks[1] as MarkdownBlock.ListBlock
        assertEquals(true, list.items[0].taskChecked)
        assertEquals(false, list.items[1].taskChecked)
        val firstItemText = ((list.items[0].blocks.first() as MarkdownBlock.Paragraph).spans.first() as InlineSpan.Text).text
        val secondItemText = ((list.items[1].blocks.first() as MarkdownBlock.Paragraph).spans.first() as InlineSpan.Text).text
        assertEquals("已完成", firstItemText)
        assertEquals("待办", secondItemText)
        val code = blocks[2] as MarkdownBlock.CodeBlock
        assertEquals("val s = \"**（不要改）**\"", code.code)
    }
}

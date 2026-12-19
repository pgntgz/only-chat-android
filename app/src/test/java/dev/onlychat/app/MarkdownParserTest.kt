package dev.onlychat.app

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
}

package dev.onlychat.app

import dev.onlychat.app.api.SseEventAccumulator
import org.junit.Assert.assertEquals
import org.junit.Test

class SseParserTest {

    private fun parseLines(lines: List<String>): List<String> {
        val acc = SseEventAccumulator()
        val out = mutableListOf<String>()
        for (line in lines) {
            val payload = acc.feedLine(line)
            if (payload != null) {
                out += payload
            }
        }
        acc.flush()?.let { out += it }
        return out
    }

    @Test
    fun parsesSingleLineJsonAndIgnoresComments() {
        val events = parseLines(
            listOf(
                ": OPENROUTER PROCESSING",
                "data: {\"id\":\"1\",\"choices\":[]}",
                "",
                ": keep-alive",
                "data: [DONE]",
                ""
            )
        )
        assertEquals(
            listOf("{\"id\":\"1\",\"choices\":[]}", "[DONE]"),
            events
        )
    }

    @Test
    fun joinsMultiLineDataEventsPerWhatwgSpec() {
        val events = parseLines(
            listOf(
                "data: {\"id\":\"2\",",
                "data: \"choices\":[{\"delta\":{\"content\":\"hi\"}}]}",
                "",
                "data:{\"id\":\"3\"}",
                ""
            )
        )
        assertEquals(
            listOf(
                "{\"id\":\"2\",\n\"choices\":[{\"delta\":{\"content\":\"hi\"}}]}",
                "{\"id\":\"3\"}"
            ),
            events
        )
    }

    @Test
    fun flushesTrailingEventWithoutBlankLineAtEof() {
        val events = parseLines(
            listOf(
                "data: {\"eof\":true}"
            )
        )
        assertEquals(listOf("{\"eof\":true}"), events)
    }

    @Test
    fun ignoresEmptyEventsAndNonDataFields() {
        val events = parseLines(
            listOf(
                "",
                "event: message",
                "id: 42",
                "retry: 1000",
                "",
                "data: hello",
                ""
            )
        )
        assertEquals(listOf("hello"), events)
    }
}

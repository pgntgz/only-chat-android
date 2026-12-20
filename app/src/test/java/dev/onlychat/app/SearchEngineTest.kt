package dev.onlychat.app

import dev.onlychat.app.data.repository.SearchQueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {

    @Test
    fun tokenize_splitsDeduplicatesAndCaps() {
        val tokens = SearchQueryParser.tokenize("  Kotlin   kotlin  compose  room  api  extra1  extra2  extra3 ")
        assertEquals(listOf("Kotlin", "compose", "room", "api", "extra1", "extra2"), tokens)
    }

    @Test
    fun tokenize_blankReturnsEmpty() {
        assertTrue(SearchQueryParser.tokenize("   \t\n  ").isEmpty())
    }

    @Test
    fun escapeLike_escapesSpecialChars() {
        assertEquals("""a\%b\_c\\d""", SearchQueryParser.escapeLike("""a%b_c\d"""))
    }

    @Test
    fun buildRawSearchSql_multiTermUsesParameterizedAnd() {
        val (sql, args) = SearchQueryParser.buildRawSearchSql(listOf("go", "openrouter"), assistantId = "role-1")
        assertTrue(sql.contains("c.assistantId = ?"))
        assertTrue(sql.contains("LIMIT 150"))
        assertTrue(sql.contains("ORDER BY c.isPinned DESC, c.updatedAt DESC"))
        // Matched subquery prefers both terms in one variant, then falls back to longest term
        assertEquals("role-1", args[3])
        assertEquals("%openrouter%", args[0])
        assertEquals("%go%", args[1])
    }

    @Test
    fun findHighlightRanges_mergesOverlaps() {
        val text = "Hello OpenRouter router world"
        val ranges = SearchQueryParser.findHighlightRanges(text, listOf("openrouter", "router", "world"))
        assertEquals(listOf(6..15, 17..22, 24..28), ranges)
    }

    @Test
    fun buildCenteredSnippet_centersEarliestMatch() {
        val prefix = "a".repeat(60)
        val suffix = "b".repeat(120)
        val text = "$prefix keyword $suffix"
        val snippet = SearchQueryParser.buildCenteredSnippet(text, listOf("keyword", "nonexistent"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertTrue(snippet.contains("keyword"))
    }
}

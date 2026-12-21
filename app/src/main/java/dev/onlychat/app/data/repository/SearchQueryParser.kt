package dev.onlychat.app.data.repository

import dev.onlychat.app.data.search.CjkSearchNormalizer

/**
 * Pure Kotlin helper for multi-keyword search query tokenization,
 * snippet windowing, and Trad/Simp-aware highlight interval merging.
 */
object SearchQueryParser {
    private const val MAX_TERMS = 6
    private val WHITESPACE = Regex("\\s+")

    /**
     * Splits a query string on whitespace, trims, drops blanks, deduplicates
     * case-insensitively while preserving order, and caps at [MAX_TERMS].
     */
    fun tokenize(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<String>(4)
        for (part in trimmed.split(WHITESPACE)) {
            if (part.isEmpty()) continue
            val key = part.lowercase()
            if (seen.add(key)) {
                out.add(part)
                if (out.size >= MAX_TERMS) break
            }
        }
        return out
    }

    /** Escapes SQLite LIKE special characters using '\' as the escape char. */
    fun escapeLike(term: String): String {
        return term
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }

    /**
     * Builds parameterized SQL + bind args for Room `@RawQuery` multi-term AND search.
     * Orders terms by descending length so the most selective term narrows candidates first.
     */
    fun buildRawSearchSql(terms: List<String>, assistantId: String?): Pair<String, Array<Any>> {
        val ordered = terms.sortedByDescending { it.length }
        val args = ArrayList<Any>(ordered.size * 6 + 2)

        val matchedSubquery = if (ordered.size == 1) {
            val p = "%${escapeLike(ordered[0])}%"
            args.add(p)
            "(SELECT v.plainText FROM message_variants v WHERE v.conversationId = c.id AND v.plainText LIKE ? ESCAPE '\\' LIMIT 1)"
        } else {
            val allInOne = ordered.joinToString(" AND ") { "v.plainText LIKE ? ESCAPE '\\'" }
            for (t in ordered) args.add("%${escapeLike(t)}%")
            args.add("%${escapeLike(ordered[0])}%")
            "COALESCE(" +
                "(SELECT v.plainText FROM message_variants v WHERE v.conversationId = c.id AND $allInOne LIMIT 1), " +
                "(SELECT v.plainText FROM message_variants v WHERE v.conversationId = c.id AND v.plainText LIKE ? ESCAPE '\\' LIMIT 1)" +
                ")"
        }

        val whereClauses = ArrayList<String>(ordered.size + 1)
        if (!assistantId.isNullOrBlank()) {
            whereClauses.add("c.assistantId = ?")
            args.add(assistantId)
        }

        ordered.forEachIndexed { idx, term ->
            val p = "%${escapeLike(term)}%"
            if (idx == 0) {
                whereClauses.add(
                    "(c.title LIKE ? ESCAPE '\\' OR c.preview LIKE ? ESCAPE '\\' OR c.id IN (" +
                        "SELECT DISTINCT v0.conversationId FROM message_variants v0 WHERE v0.plainText LIKE ? ESCAPE '\\'" +
                        "))"
                )
            } else {
                whereClauses.add(
                    "(c.title LIKE ? ESCAPE '\\' OR c.preview LIKE ? ESCAPE '\\' OR EXISTS (" +
                        "SELECT 1 FROM message_variants v$idx WHERE v$idx.conversationId = c.id AND v$idx.plainText LIKE ? ESCAPE '\\'" +
                        "))"
                )
            }
            args.add(p)
            args.add(p)
            args.add(p)
        }

        val sql = buildString {
            append("SELECT c.id, c.title, c.preview, c.isPinned, c.updatedAt, c.assistantId, c.activeProviderId, c.activeModelId, ")
            append(matchedSubquery)
            append(" AS matchedText ")
            append("FROM conversations c ")
            if (whereClauses.isNotEmpty()) {
                append("WHERE ")
                append(whereClauses.joinToString(" AND "))
                append(' ')
            }
            append("ORDER BY c.isPinned DESC, c.updatedAt DESC LIMIT 150")
        }
        return sql to args.toTypedArray()
    }

    /**
     * Finds all case-insensitive occurrences of [terms] in [text], returning sorted,
     * merged non-overlapping half-open intervals `[start, end)`.
     */
    fun findHighlightRanges(text: String, terms: List<String>): List<IntRange> {
        if (text.isEmpty() || terms.isEmpty()) return emptyList()
        val foldedText = CjkSearchNormalizer.foldForMatching(text)
        val raw = ArrayList<IntRange>()
        for (term in terms) {
            if (term.isEmpty()) continue
            val foldedTerm = CjkSearchNormalizer.foldForMatching(term)
            var idx = foldedText.indexOf(foldedTerm)
            while (idx >= 0) {
                raw.add(idx until (idx + foldedTerm.length).coerceAtMost(text.length))
                idx = foldedText.indexOf(foldedTerm, idx + foldedTerm.length)
            }
        }
        if (raw.isEmpty()) return emptyList()
        raw.sortWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
        val merged = ArrayList<IntRange>(raw.size)
        var curStart = raw[0].first
        var curEnd = raw[0].last
        for (i in 1 until raw.size) {
            val r = raw[i]
            if (r.first <= curEnd + 1) {
                if (r.last > curEnd) curEnd = r.last
            } else {
                merged.add(curStart..curEnd)
                curStart = r.first
                curEnd = r.last
            }
        }
        merged.add(curStart..curEnd)
        return merged
    }

    /**
     * Builds a compact single-line snippet centered around the earliest match of any term.
     */
    fun buildCenteredSnippet(text: String, terms: List<String>): String {
        val flat = text.replace('\n', ' ').replace(WHITESPACE, " ").trim()
        if (flat.isEmpty()) return ""
        val folded = CjkSearchNormalizer.foldForMatching(flat)
        var bestIdx = -1
        var bestLen = 0
        for (term in terms) {
            val foldedTerm = CjkSearchNormalizer.foldForMatching(term)
            val i = folded.indexOf(foldedTerm)
            if (i >= 0 && (bestIdx < 0 || i < bestIdx)) {
                bestIdx = i
                bestLen = foldedTerm.length
            }
        }
        if (bestIdx < 0) return flat.take(100)
        val start = (bestIdx - 24).coerceAtLeast(0)
        val end = (bestIdx + bestLen + 72).coerceAtMost(flat.length)
        return buildString {
            if (start > 0) append('…')
            append(flat, start, end)
            if (end < flat.length) append('…')
        }
    }
}

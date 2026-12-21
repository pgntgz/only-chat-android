package dev.onlychat.app.data.search

/**
 * Compiles user queries into SQLite FTS5 `MATCH` expressions.
 *
 * Key anti-false-positive guarantee:
 * - Every multi-character CJK term is compiled to an adjacent **Phrase Query** (`"中 国"`),
 *   requiring exact consecutive offset +1 inside FTS5. So searching `中国` NEVER falsely
 *   matches `中午去国际会议`.
 * - Overlapping **2-gram** fuzzy fallback is only invoked when exact L1+L2 results are scarce,
 *   and minimum CJK fuzzy granularity is strictly locked at 2-gram (never bare single-char OR).
 */
object FtsQueryCompiler {

    const val MAX_TERMS = 6
    private val WHITESPACE = Regex("\\s+")

    data class CompiledTerm(
        val rawTerm: String,
        val tokens: List<String>,
        val ftsExpr: String
    )

    data class FuzzyProbe(
        val displayText: String,
        val ftsExpr: String
    )

    data class FuzzyQueryPlan(
        val ftsMatchExpr: String,
        val probes: List<FuzzyProbe>
    )

    fun splitRawTerms(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<String>(4)
        for (part in trimmed.split(WHITESPACE)) {
            if (part.isEmpty()) continue
            val key = CjkSearchNormalizer.normalizeForIndex(part)
            if (key.isEmpty()) continue
            if (seen.add(key)) {
                out.add(part)
                if (out.size >= MAX_TERMS) break
            }
        }
        return out
    }

    private fun sanitizeToken(token: String): String {
        val sb = StringBuilder(token.length)
        for (c in token) {
            if (c.isLetterOrDigit() || c == '_' || CjkSearchNormalizer.isCjkChar(c)) {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun isSingleCjkToken(token: String): Boolean =
        token.length == 1 && CjkSearchNormalizer.isCjkChar(token[0])

    fun compileTerm(rawTerm: String): CompiledTerm? {
        val tokens = CjkSearchNormalizer.tokenizeTerm(rawTerm)
            .map(::sanitizeToken)
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val expr = when {
            tokens.size == 1 -> {
                val tok = tokens[0]
                if (isSingleCjkToken(tok) || tok.length < 2) {
                    "\"$tok\""
                } else {
                    // Prefix match for ASCII/Latin/numeric words (e.g. "openr" -> "openrouter")
                    "\"$tok\"*"
                }
            }
            else -> {
                // Multi-token phrase query forces exact adjacent positional offset +1
                val joined = tokens.joinToString(" ")
                "\"$joined\""
            }
        }
        return CompiledTerm(rawTerm = rawTerm, tokens = tokens, ftsExpr = expr)
    }

    fun compileTerms(rawQuery: String): List<CompiledTerm> {
        return splitRawTerms(rawQuery).mapNotNull(::compileTerm)
    }

    /** Implicit FTS5 AND across all compiled terms. */
    fun compileExactAnd(terms: List<CompiledTerm>): String {
        return terms.joinToString(" ") { it.ftsExpr }
    }

    /**
     * Generates overlapping 2-gram fuzzy probes for CJK runs of length >= 3,
     * preserving 2-char CJK phrases and Latin tokens untouched.
     * Returns null if there are fewer than 2 probes (no meaningful fuzzy relaxation).
     */
    fun compileFuzzyBigrams(terms: List<CompiledTerm>): FuzzyQueryPlan? {
        val seenExpr = LinkedHashSet<String>()
        val probes = ArrayList<FuzzyProbe>()

        fun addProbe(display: String, ftsExpr: String) {
            if (seenExpr.add(ftsExpr)) {
                probes.add(FuzzyProbe(displayText = display, ftsExpr = ftsExpr))
            }
        }

        for (term in terms) {
            val tokens = term.tokens
            if (tokens.isEmpty()) continue

            // Collect contiguous CJK token runs
            var i = 0
            while (i < tokens.size) {
                if (isSingleCjkToken(tokens[i])) {
                    val runStart = i
                    while (i < tokens.size && isSingleCjkToken(tokens[i])) i++
                    val runLen = i - runStart
                    when {
                        runLen >= 3 -> {
                            for (j in runStart until (i - 1)) {
                                val a = tokens[j]
                                val b = tokens[j + 1]
                                addProbe("$a$b", "\"$a $b\"")
                            }
                        }
                        runLen == 2 -> {
                            val a = tokens[runStart]
                            val b = tokens[runStart + 1]
                            addProbe("$a$b", "\"$a $b\"")
                        }
                        // Deliberately skip bare single-char CJK in fuzzy fallback to prevent noise
                    }
                } else {
                    val tok = tokens[i]
                    if (tok.length >= 2) {
                        addProbe(tok, "\"$tok\"*")
                    }
                    i++
                }
            }
        }

        if (probes.size < 2) return null
        val capped = probes.take(16)
        val expr = capped.joinToString(" OR ") { it.ftsExpr }
        return FuzzyQueryPlan(ftsMatchExpr = expr, probes = capped)
    }

    /** Minimum required probe matches for a fuzzy candidate to avoid garbage recall. */
    fun minFuzzyMatches(totalProbes: Int): Int {
        return when {
            totalProbes <= 2 -> 2
            totalProbes <= 4 -> 2
            else -> kotlin.math.max(2, kotlin.math.ceil(totalProbes * 0.4).toInt())
        }
    }
}

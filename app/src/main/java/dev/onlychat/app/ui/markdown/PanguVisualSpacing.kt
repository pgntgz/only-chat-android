package dev.onlychat.app.ui.markdown

/**
 * Pure-visual "Pangu spacing" (盘古之白) boundary detector.
 *
 * CRITICAL COPY-SAFETY GUARANTEE:
 * This object NEVER inserts any space or invisible Unicode character into the text string.
 * It only computes character indices where CJK meets ASCII Latin/digits outside protected
 * ranges (inline code, code blocks, URLs). The Compose renderer then attaches a purely visual
 * `SpanStyle(letterSpacing = 0.16.em)` to that single boundary character so that
 * `SelectionContainer` copies the exact original text untouched.
 */
object PanguVisualSpacing {

    /**
     * Returns indices `i` (where `0 <= i < text.lastIndex`) such that the boundary between
     * `text[i]` and `text[i + 1]` deserves subtle visual CJK<->Latin/digit spacing and
     * neither `i` nor `i + 1` falls inside any protected range.
     */
    fun findVisualSpacingIndices(
        text: String,
        protectedRanges: List<IntRange> = emptyList()
    ): List<Int> {
        if (text.length < 2) return emptyList()
        val out = ArrayList<Int>()
        for (i in 0 until text.lastIndex) {
            if (isProtected(i, protectedRanges) || isProtected(i + 1, protectedRanges)) continue
            val left = text[i]
            val right = text[i + 1]
            if ((isCjk(left) && isLatinOrDigit(right)) || (isLatinOrDigit(left) && isCjk(right))) {
                out.add(i)
            }
        }
        return out
    }

    private fun isProtected(index: Int, ranges: List<IntRange>): Boolean {
        for (r in ranges) {
            if (index in r) return true
        }
        return false
    }

    fun isCjk(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) || // CJK Unified Ideographs
            (code in 0x3400..0x4DBF) ||    // CJK Extension A
            (code in 0xF900..0xFAFF) ||    // CJK Compatibility Ideographs
            (code in 0x3040..0x309F) ||    // Hiragana
            (code in 0x30A0..0x30FF)       // Katakana
    }

    fun isLatinOrDigit(c: Char): Boolean {
        return (c in 'A'..'Z') || (c in 'a'..'z') || (c in '0'..'9')
    }
}

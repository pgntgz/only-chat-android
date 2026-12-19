package dev.onlychat.app.ui.markdown

import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

object CodeHighlighter {

    private val cache = LruCache<String, AnnotatedString>(256)

    private val genericKeywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum",
        "override", "private", "public", "internal", "protected", "open", "abstract",
        "return", "if", "else", "when", "for", "while", "do", "break", "continue", "in",
        "is", "as", "try", "catch", "finally", "throw", "null", "true", "false", "this",
        "super", "import", "package", "suspend", "inline", "companion", "lateinit",
        "def", "lambda", "from", "with", "yield", "async", "await", "pass", "None", "True", "False",
        "elif", "and", "or", "not", "except", "raise", "global", "nonlocal", "assert",
        "function", "const", "let", "export", "default", "new", "typeof", "instanceof", "void",
        "undefined", "switch", "case", "extends", "implements", "static", "readonly", "type",
        "fn", "mut", "pub", "struct", "impl", "trait", "match", "use", "mod", "crate", "ref",
        "func", "defer", "go", "chan", "select", "range", "map", "int", "string", "bool", "float",
        "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "CREATE", "TABLE", "JOIN",
        "ON", "AND", "OR", "NOT", "ORDER", "BY", "GROUP", "LIMIT", "INTO", "VALUES", "SET",
        "select", "from", "where", "insert", "update", "delete", "create", "table", "join"
    )

    private val tokenRegex = Regex(
        """(//[^\n]*|/\*[\s\S]*?\*/|#[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`[^`]*`|\b\d+(?:\.\d+)?\b|@[A-Za-z_]\w*|\b[A-Za-z_]\w*\b)"""
    )

    fun highlight(code: String, language: String, isDark: Boolean): AnnotatedString {
        if (code.length > 20_000) return AnnotatedString(code)
        val normLang = language.lowercase().trim()
        val key = "$normLang:${code.hashCode()}:$isDark:${code.length}"
        cache.get(key)?.let { return it }

        val keywordColor = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
        val stringColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
        val commentColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
        val numberColor = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
        val annotationColor = if (isDark) Color(0xFFD8B4FE) else Color(0xFF7E22CE)

        val supportsHashComment = normLang in setOf("py", "python", "sh", "bash", "zsh", "yaml", "yml", "toml", "ruby", "rb", "r", "")

        val annotated = buildAnnotatedString {
            append(code)
            for (match in tokenRegex.findAll(code)) {
                val tok = match.value
                val range = match.range
                val style = when {
                    tok.startsWith("//") || tok.startsWith("/*") -> SpanStyle(color = commentColor)
                    tok.startsWith("#") && supportsHashComment -> SpanStyle(color = commentColor)
                    tok.startsWith("\"") || tok.startsWith("'") || tok.startsWith("`") -> SpanStyle(color = stringColor)
                    tok.startsWith("@") -> SpanStyle(color = annotationColor)
                    tok[0].isDigit() -> SpanStyle(color = numberColor)
                    tok in genericKeywords -> SpanStyle(color = keywordColor)
                    else -> null
                }
                if (style != null) {
                    addStyle(style, range.first, range.last + 1)
                }
            }
        }
        cache.put(key, annotated)
        return annotated
    }
}

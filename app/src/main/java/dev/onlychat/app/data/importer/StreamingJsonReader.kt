package dev.onlychat.app.data.importer

import java.io.Closeable
import java.io.EOFException
import java.io.Reader

enum class JsonToken {
    BEGIN_OBJECT,
    END_OBJECT,
    BEGIN_ARRAY,
    END_ARRAY,
    STRING,
    NUMBER,
    BOOLEAN,
    NULL,
    EOF
}

/**
 * Lightweight, zero-dependency streaming JSON reader operating on a buffered [Reader].
 * Keeps memory usage flat when scanning 50MB+ backup archives (e.g., Cherry Studio data.json).
 */
class StreamingJsonReader(private val reader: Reader) : Closeable {
    private val buf = CharArray(8192)
    private var pos = 0
    private var limit = 0
    private var peekedChar: Int = -2 // -2 = unpeeked

    private fun readChar(): Int {
        if (peekedChar != -2) {
            val c = peekedChar
            peekedChar = -2
            return c
        }
        if (pos >= limit) {
            limit = reader.read(buf)
            pos = 0
            if (limit <= 0) return -1
        }
        return buf[pos++].code
    }

    private fun peekChar(): Int {
        if (peekedChar == -2) {
            peekedChar = readChar()
        }
        return peekedChar
    }

    private fun skipWhitespaceAndSeparators(skipCommaColon: Boolean = true) {
        while (true) {
            val c = peekChar()
            if (c == -1) return
            val ch = c.toChar()
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n' ||
                (skipCommaColon && (ch == ',' || ch == ':'))
            ) {
                readChar()
            } else {
                return
            }
        }
    }

    fun peek(): JsonToken {
        skipWhitespaceAndSeparators()
        val c = peekChar()
        if (c == -1) return JsonToken.EOF
        return when (c.toChar()) {
            '{' -> JsonToken.BEGIN_OBJECT
            '}' -> JsonToken.END_OBJECT
            '[' -> JsonToken.BEGIN_ARRAY
            ']' -> JsonToken.END_ARRAY
            '"' -> JsonToken.STRING
            't', 'f' -> JsonToken.BOOLEAN
            'n' -> JsonToken.NULL
            '-', in '0'..'9' -> JsonToken.NUMBER
            else -> error("Unexpected JSON char '${c.toChar()}' ($c)")
        }
    }

    fun beginObject() {
        expect('{')
    }

    fun endObject() {
        expect('}')
    }

    fun beginArray() {
        expect('[')
    }

    fun endArray() {
        expect(']')
    }

    fun hasNext(): Boolean {
        skipWhitespaceAndSeparators(skipCommaColon = true)
        val c = peekChar()
        if (c == -1) return false
        val ch = c.toChar()
        return ch != '}' && ch != ']'
    }

    fun nextName(): String = nextString()

    fun nextString(): String {
        expect('"')
        val sb = StringBuilder()
        while (true) {
            val c = readChar()
            if (c == -1) throw EOFException("Unterminated JSON string")
            val ch = c.toChar()
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    val esc = readChar()
                    if (esc == -1) throw EOFException("Unterminated escape sequence")
                    when (val e = esc.toChar()) {
                        '"', '\\', '/' -> sb.append(e)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = CharArray(4) {
                                val h = readChar()
                                if (h == -1) throw EOFException("Unterminated unicode escape")
                                h.toChar()
                            }
                            sb.append(String(hex).toInt(16).toChar())
                        }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(ch)
            }
        }
    }

    fun nextNumberString(): String {
        skipWhitespaceAndSeparators()
        val sb = StringBuilder()
        while (true) {
            val c = peekChar()
            if (c == -1) break
            val ch = c.toChar()
            if (ch in '0'..'9' || ch == '-' || ch == '+' || ch == '.' || ch == 'e' || ch == 'E') {
                readChar()
                sb.append(ch)
            } else {
                break
            }
        }
        return sb.toString()
    }

    fun nextLongOrNull(): Long? {
        val t = peek()
        return when (t) {
            JsonToken.NUMBER -> nextNumberString().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
            JsonToken.STRING -> nextString().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
            JsonToken.NULL -> { nextNull(); null }
            else -> { skipValue(); null }
        }
    }

    fun nextBoolean(): Boolean {
        skipWhitespaceAndSeparators()
        val c = peekChar()
        return when (c.toChar()) {
            't' -> { consumeLiteral("true"); true }
            'f' -> { consumeLiteral("false"); false }
            else -> error("Expected boolean, got '${c.toChar()}'")
        }
    }

    fun nextNull() {
        skipWhitespaceAndSeparators()
        consumeLiteral("null")
    }

    fun skipValue() {
        when (peek()) {
            JsonToken.BEGIN_OBJECT -> {
                beginObject()
                while (hasNext()) {
                    nextName()
                    skipValue()
                }
                endObject()
            }
            JsonToken.BEGIN_ARRAY -> {
                beginArray()
                while (hasNext()) {
                    skipValue()
                }
                endArray()
            }
            JsonToken.STRING -> nextString()
            JsonToken.NUMBER -> nextNumberString()
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.NULL -> nextNull()
            JsonToken.EOF -> Unit
            else -> Unit
        }
    }

    /**
     * Reads the next JSON value and re-serializes it compactly as a raw JSON string.
     * Useful for small nested objects like `usage`, `model`, or `assistant` metadata.
     */
    fun readRawJson(): String {
        val sb = StringBuilder()
        appendRawValue(sb)
        return sb.toString()
    }

    private fun appendRawValue(sb: StringBuilder) {
        when (peek()) {
            JsonToken.BEGIN_OBJECT -> {
                beginObject()
                sb.append('{')
                var first = true
                while (hasNext()) {
                    if (!first) sb.append(',')
                    first = false
                    appendEscapedString(sb, nextName())
                    sb.append(':')
                    appendRawValue(sb)
                }
                endObject()
                sb.append('}')
            }
            JsonToken.BEGIN_ARRAY -> {
                beginArray()
                sb.append('[')
                var first = true
                while (hasNext()) {
                    if (!first) sb.append(',')
                    first = false
                    appendRawValue(sb)
                }
                endArray()
                sb.append(']')
            }
            JsonToken.STRING -> appendEscapedString(sb, nextString())
            JsonToken.NUMBER -> sb.append(nextNumberString())
            JsonToken.BOOLEAN -> sb.append(if (nextBoolean()) "true" else "false")
            JsonToken.NULL -> { nextNull(); sb.append("null") }
            else -> Unit
        }
    }

    private fun appendEscapedString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private fun expect(expected: Char) {
        skipWhitespaceAndSeparators()
        val c = readChar()
        if (c == -1) throw EOFException("Expected '$expected', got EOF")
        if (c.toChar() != expected) {
            error("Expected '$expected', got '${c.toChar()}' ($c)")
        }
    }

    private fun consumeLiteral(literal: String) {
        for (expected in literal) {
            val c = readChar()
            if (c == -1 || c.toChar() != expected) {
                error("Expected literal '$literal'")
            }
        }
    }

    override fun close() {
        reader.close()
    }
}

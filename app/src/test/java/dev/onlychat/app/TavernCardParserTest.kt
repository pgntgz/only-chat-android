package dev.onlychat.app

import dev.onlychat.app.data.importer.TavernCardParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64

class TavernCardParserTest {

    private fun buildSyntheticPng(vararg textChunks: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        // PNG magic
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        for ((key, value) in textChunks) {
            val payload = ByteArrayOutputStream()
            payload.write(key.toByteArray(StandardCharsets.ISO_8859_1))
            payload.write(0)
            payload.write(value.toByteArray(StandardCharsets.ISO_8859_1))
            val data = payload.toByteArray()
            writeIntBE(out, data.size)
            out.write("tEXt".toByteArray(StandardCharsets.US_ASCII))
            out.write(data)
            writeIntBE(out, 0) // dummy CRC
        }
        writeIntBE(out, 0)
        out.write("IEND".toByteArray(StandardCharsets.US_ASCII))
        writeIntBE(out, 0)
        return out.toByteArray()
    }

    private fun writeIntBE(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    @Test
    fun parsesPngV2AndIgnoresLorebook() {
        val v2Json = """
            {
              "spec": "chara_card_v2",
              "spec_version": "2.0",
              "data": {
                "name": "Alice",
                "system_prompt": "Always stay concise.",
                "description": "A curious librarian.",
                "personality": "Calm and sharp.",
                "scenario": "Midnight archive.",
                "creator_notes": "First note line\nSecond line",
                "character_book": {
                  "entries": [
                    { "keys": ["foo"], "content": "SECRET_LOREBOOK_SHOULD_NOT_BE_IMPORTED" },
                    { "keys": ["bar"], "content": "ANOTHER_SECRET" }
                  ]
                }
              }
            }
        """.trimIndent()
        val b64 = Base64.getEncoder().encodeToString(v2Json.toByteArray(StandardCharsets.UTF_8))
        val png = buildSyntheticPng("chara" to b64)

        val result = TavernCardParser.parseFromBytes(png, "alice.png").getOrThrow()
        assertTrue(result.isPng)
        assertEquals("Alice", result.name)
        assertEquals("First note line", result.description)
        assertEquals(2, result.ignoredLorebookCount)
        assertTrue(result.corePrompt.contains("Always stay concise."))
        assertTrue(result.corePrompt.contains("A curious librarian."))
        assertTrue(result.corePrompt.contains("Calm and sharp."))
        assertTrue(result.corePrompt.contains("Midnight archive."))
        assertFalse(result.corePrompt.contains("SECRET_LOREBOOK_SHOULD_NOT_BE_IMPORTED"))
    }

    @Test
    fun prefersCcv3OverCharaInPng() {
        val v2 = """{"data":{"name":"OldV2","description":"v2 desc"}}"""
        val v3 = """{"spec":"chara_card_v3","data":{"name":"NewV3","description":"v3 desc"}}"""
        val png = buildSyntheticPng(
            "chara" to Base64.getEncoder().encodeToString(v2.toByteArray(StandardCharsets.UTF_8)),
            "ccv3" to Base64.getEncoder().encodeToString(v3.toByteArray(StandardCharsets.UTF_8))
        )
        val result = TavernCardParser.parseFromBytes(png).getOrThrow()
        assertEquals("NewV3", result.name)
        assertTrue(result.corePrompt.contains("v3 desc"))
    }

    @Test
    fun parsesRawV1Json() {
        val v1 = """{"name":"Bob","description":"Helpful engineer","personality":"Direct"}"""
        val result = TavernCardParser.parseFromBytes(v1.toByteArray(StandardCharsets.UTF_8)).getOrThrow()
        assertFalse(result.isPng)
        assertEquals("Bob", result.name)
        assertTrue(result.corePrompt.contains("Helpful engineer"))
        assertTrue(result.corePrompt.contains("Direct"))
    }
}

package dev.onlychat.app.data.model

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object ModelIdGenerator {
    fun deterministicModelId(providerId: String, baseModelId: String): String {
        val canonical = "${providerId.trim()}\u0000${baseModelId.trim()}"
        return "mdl-" + sha256Hex(canonical).take(16)
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }
}
